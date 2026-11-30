#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'EOF'
Usage: ./scripts/build-release.sh <spark|blaze> [--install]

Switches Firebase config files, signs with the matching release keystore,
and builds a production release APK (:app:assembleRelease).

Plans:
  spark   Uses backup/fr_gcp/ configs + my-upload-key.jks
  blaze   Uses backup/devpost_gcp/ configs + my-blaze-upload-key.jks

Options:
  --install   Uninstall existing app (handles cert change) and install the built APK via adb
  -h, --help  Show this help message

Optional environment overrides:
  KEYS_DIR      Directory containing signing .env files (default: ../keys_pems)
  JAVA_HOME     JDK / Android Studio JBR path
  ANDROID_HOME  Android SDK path (default: $HOME/Library/Android/sdk)
  GRADLE_BIN    Path to gradle executable (auto-detected if omitted)
EOF
}

if [[ $# -lt 1 ]]; then
  usage
  exit 1
fi

PLAN=""
DO_INSTALL=false

for arg in "$@"; do
  case "$arg" in
    spark|blaze)
      if [[ -n "$PLAN" ]]; then
        echo "Error: multiple plans specified ('$PLAN' and '$arg')." >&2
        usage
        exit 1
      fi
      PLAN="$arg"
      ;;
    --install)
      DO_INSTALL=true
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Error: unknown argument '$arg'." >&2
      usage
      exit 1
      ;;
  esac
done

if [[ -z "$PLAN" ]]; then
  echo "Error: plan argument ('spark' or 'blaze') is required." >&2
  usage
  exit 1
fi

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [[ -z "${KEYS_DIR:-}" ]]; then
  if [[ -d "$ROOT_DIR/../keys_pems" ]]; then
    KEYS_DIR="$(cd "$ROOT_DIR/../keys_pems" && pwd)"
  elif [[ -d "$ROOT_DIR/../../keys_pems" ]]; then
    KEYS_DIR="$(cd "$ROOT_DIR/../../keys_pems" && pwd)"
  else
    KEYS_DIR="$(cd "$ROOT_DIR/.." && pwd)/keys_pems"
  fi
fi

if [[ "$PLAN" == "spark" ]]; then
  CONFIG_DIR="$ROOT_DIR/backup/fr_gcp"
  EXPECTED_KEYSTORE="$ROOT_DIR/my-upload-key.jks"
  KEY_ENV_FILE="$KEYS_DIR/photo-story-ver-2-upload-key.env"
else
  CONFIG_DIR="$ROOT_DIR/backup/devpost_gcp"
  EXPECTED_KEYSTORE="$ROOT_DIR/my-blaze-upload-key.jks"
  KEY_ENV_FILE="$KEYS_DIR/photo-story-ver-2-blaze-key.env"
fi

SRC_GOOGLE_SERVICES="$CONFIG_DIR/google-services.json"
SRC_APPLET_CONFIG="$CONFIG_DIR/firebase_applet_config.xml"
DST_GOOGLE_SERVICES="$ROOT_DIR/app/google-services.json"
DST_APPLET_CONFIG="$ROOT_DIR/app/src/main/res/values/firebase_applet_config.xml"

for required in "$SRC_GOOGLE_SERVICES" "$SRC_APPLET_CONFIG" "$EXPECTED_KEYSTORE" "$KEY_ENV_FILE"; do
  if [[ ! -f "$required" ]]; then
    echo "Error: required file not found: $required" >&2
    exit 1
  fi
done

# Resolve JAVA_HOME (prefer existing JAVA_HOME, fallback to Android Studio JBR on macOS)
if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/java" ]]; then
  STUDIO_JBR="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  if [[ -x "$STUDIO_JBR/bin/java" ]]; then
    export JAVA_HOME="$STUDIO_JBR"
  else
    echo "Error: JAVA_HOME is not set and Android Studio JBR was not found at $STUDIO_JBR" >&2
    exit 1
  fi
fi

# Resolve ANDROID_HOME
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [[ ! -d "$ANDROID_HOME" ]]; then
  echo "Error: Android SDK not found at $ANDROID_HOME (set ANDROID_HOME)." >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

# Resolve Gradle executable
if [[ -z "${GRADLE_BIN:-}" ]]; then
  if command -v gradle >/dev/null 2>&1; then
    GRADLE_BIN="$(command -v gradle)"
  else
    GRADLE_BIN="$(find "$HOME/.gradle/wrapper/dists/gradle-9.3.1-bin" -maxdepth 4 -type f -path '*/bin/gradle' 2>/dev/null | head -n 1 || true)"
  fi
fi
if [[ -z "${GRADLE_BIN:-}" || ! -x "$GRADLE_BIN" ]]; then
  echo "Error: Gradle 9.3.1 binary not found. Add gradle to PATH or set GRADLE_BIN." >&2
  exit 1
fi

echo "==> Preparing '$PLAN' production build"
echo "    Configs:  $CONFIG_DIR"
echo "    Keystore: $EXPECTED_KEYSTORE"
echo "    Key env:  $KEY_ENV_FILE"

cp "$SRC_GOOGLE_SERVICES" "$DST_GOOGLE_SERVICES"
cp "$SRC_APPLET_CONFIG" "$DST_APPLET_CONFIG"

# Load signing credentials and pin KEYSTORE_PATH to the selected plan's keystore
set -a
# shellcheck source=/dev/null
source "$KEY_ENV_FILE"
set +a
export KEYSTORE_PATH="$EXPECTED_KEYSTORE"

if [[ -z "${STORE_PASSWORD:-}" || -z "${KEY_PASSWORD:-}" ]]; then
  echo "Error: STORE_PASSWORD and KEY_PASSWORD must be set in $KEY_ENV_FILE" >&2
  exit 1
fi

echo "==> Running Gradle :app:assembleRelease"
cd "$ROOT_DIR"
"$GRADLE_BIN" :app:assembleRelease

BUILT_APK="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
DIST_DIR="$ROOT_DIR/dist"
mkdir -p "$DIST_DIR"
PLAN_APK="$DIST_DIR/app-release-${PLAN}.apk"
cp "$BUILT_APK" "$PLAN_APK"

APKSIGNER="$ANDROID_HOME/build-tools/36.0.0/apksigner"
if [[ -x "$APKSIGNER" ]]; then
  echo "==> Verifying APK signature"
  "$APKSIGNER" verify --print-certs "$PLAN_APK" | grep -E "Signer #1 certificate (DN|SHA-1|SHA-256)" || true
fi

echo "==> Build complete ($PLAN):"
echo "    $BUILT_APK"
echo "    $PLAN_APK"

if [[ "$DO_INSTALL" == true ]]; then
  echo "==> Installing $PLAN_APK on connected device (uninstalling previous build first)"
  adb uninstall com.forkedroads.photostory >/dev/null 2>&1 || true
  adb install "$PLAN_APK"
  echo "==> Installed successfully."
fi
