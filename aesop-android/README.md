# Photo Story (Aesop)

A privacy-first Android bedtime story maker that turns 3–5 everyday family photos into personalized, narrated children's stories.

**Core privacy promise:** Original photos, exact GPS coordinates, and exact timestamps never leave your phone. On-device **Gemini Nano** (via Android AICore) describes each photo locally, a local PII scrubber removes identifying details, and parents review and edit every word before anything is sent to the cloud to write and narrate the story.

---

## Download Pre-built Android APKs

Signed production APKs are published on the [GitHub Releases](https://github.com/forkedroads/aesop/releases/latest) page:

> **Testing after December 1, 2026? Use the Blaze APK (`app-release-blaze.apk`).**
> Both builds are provided below, but **only the Blaze build will continue working beyond December 1st** (the Spark free-tier backend is subject to daily free-tier limits and is not intended for post–Dec 1st testing).

| Variant | Download | Notes |
| :--- | :--- | :--- |
| **Blaze (Recommended after Dec 1)** | [app-release-blaze.apk](https://github.com/forkedroads/aesop/releases/latest/download/app-release-blaze.apk) | Uses the Blaze (pay-as-you-go) Firebase backend. **Use this APK if testing after December 1, 2026.** |
| **Spark (Free tier)** | [app-release-spark.apk](https://github.com/forkedroads/aesop/releases/latest/download/app-release-spark.apk) | Uses the Spark (free-tier) Firebase backend (`photo-story-5bff5`). |
| **Checksums** | [SHA256SUMS.txt](https://github.com/forkedroads/aesop/releases/latest/download/SHA256SUMS.txt) | SHA-256 verification hashes for both APKs. |

**Installing on Android (Android 8.0+ / API 26+, Gemini Nano photo analysis requires an AICore-supported device or manual scene fallback):**
```bash
# Install via adb (or open the downloaded APK directly on your Android phone)
adb install app-release-blaze.apk
```
*(If switching between the Spark and Blaze APKs on the same device, uninstall the previous app first with `adb uninstall com.forkedroads.photostory`, since each variant is signed with a separate release certificate.)*

---

## Features

- **On-Device Photo Understanding (`ONLY_ON_DEVICE`)**
  - Uses Firebase AI Logic On-Device (`firebase-ai-ondevice`) with `InferenceMode.ONLY_ON_DEVICE` and a runtime `InferenceSource.ON_DEVICE` check so photos are never routed to cloud vision models.
  - Supports `STABLE`, `PREVIEW`, and `PREVIEW_FAST` AICore tiers, in-app model download, AICore diagnostics & self-test, and manual scene entry fallback.
- **Privacy Guardrails & Parent Review Gate**
  - `LocalExifReader` coarsens timestamps to month/year (opt-in) and rounds GPS coordinates to 3 decimal places (~110 m).
  - `LocalPiiScrubber` redacts emails, phone numbers, URLs, street addresses, license plates, and self-introduced names from on-device descriptions.
  - Parents review, reorder, and edit scene descriptions and place names before tapping **Make My Story**.
  - Each story stores a **Privacy Receipt** recording what text was sent vs. what stayed on-device.
- **Kid-Safe Cloud Story Generation & Narration**
  - Generates structured stories (`title`, `summary`, `chapters`, `body`) using cloud Gemini (`gemini-3.5-flash-lite`) via Firebase AI Logic, with optional Google Maps place grounding (off by default for free-tier compatibility; toggleable in **Models & Prompts** settings).
  - Runs `KidSafetyFilter` to verify child-appropriate content and check against PII leakage, automatically regenerating if flagged.
  - Synthesizes expressive read-aloud WAV audio via Gemini TTS (`gemini-3.8-flash-tts` / `gemini-3.8-flash-lite-tts`) in the background with `WorkManager` (`NarrationWorker`) and notifies when ready.
- **Customizable Storytelling, Settings & Bedtime Playback**
  - Age bands (`3–5`, `6–7`, `8–10`), tones (Exciting, Bedtime, Silly, Brave, Calm, Light Spooky), lengths (2, 3, or 5 min), narrator voices (`Sulafat`, `Aoede`, `Zephyr`, `Fenrir`), and accents (`en-US`, `en-GB`, `en-IN`).
  - In-app **Models & Prompts** settings dialog (top-right gear icon on Home) to switch Gemini story/TTS models, toggle Maps grounding, and customize prompt templates.
  - Offline local audio player with seek/skip controls, playback speed (`1.0x`, `0.82x`), and sleep timer.
- **Guest Mode & Optional Cloud Sync**
  - **Guest mode** stores scripts and WAV audio locally on the device.
  - **Sign in with Google** (Android Credential Manager + Firebase Auth) syncs story scripts and preferences via Cloud Firestore, with automatic migration of existing guest stories. Generated `.wav` audio stays strictly local on the device.

---

## Tech Stack & Project Structure

- **UI**: Kotlin, Jetpack Compose, Material 3, Navigation Compose, Coil
- **AI & Backend**: Firebase AI Logic (On-Device Gemini Nano + Cloud Gemini + Gemini TTS), Firebase Auth, Cloud Firestore, Firebase App Check (reCAPTCHA Enterprise in release, Debug provider in debug)
- **Background & Storage**: WorkManager, DataStore Preferences, ExifInterface, local WAV storage
- **Android Config**: `applicationId = "com.forkedroads.photostory"`, `minSdk = 26`, `compileSdk = 36.1`, `targetSdk = 36`, AGP `9.1.1`, Gradle `9.3.1`

```text
├── scripts/
│   └── build-release.sh         # Automated spark / blaze production APK build script
└── app/src/main/java/com/example/
    ├── MainActivity.kt          # Compose navigation & app shell
    ├── ai/
    │   ├── AppCheckInit.kt      # Firebase App Check & token refresh recovery
    │   ├── PhotoDescriber.kt    # Strictly on-device Gemini Nano photo analysis
    │   ├── StoryGenerator.kt    # Cloud Gemini story generation + safety retry
    │   └── NarrationGenerator.kt# Cloud Gemini TTS -> local WAV synthesis
    ├── auth/                    # Google Sign-In via Credential Manager
    ├── config/                  # Model defaults, in-app overrides, prompt loader
    ├── data/                    # Local store, Firestore repository & sync coordinator
    ├── model/                   # Domain models, settings, Firestore records
    ├── playback/                # Offline WAV audio player
    ├── privacy/                 # LocalExifReader, LocalPiiScrubber, KidSafetyFilter
    ├── ui/                      # Compose screens, components & theme
    ├── viewmodel/               # Session, Library, StoryCreation & Playback ViewModels
    └── work/                    # NarrationWorker for background TTS & notifications
```

---

## Prerequisites

- **Android Studio** (includes bundled JetBrains Runtime / JDK)
- **Android SDK** with:
  - Platform `android-36.1`
  - Build-Tools `36.0.0`
  - Platform-Tools (`adb`)
- **Gradle 9.3.1** (via `gradle` on `PATH` or Android Studio's cached Gradle 9.3.1 distribution)
- A **Firebase project** with:
  - Android app registered for package `com.forkedroads.photostory` with your release keystore SHA-1 & SHA-256
  - **Firebase AI Logic** (Gemini Developer API backend) enabled
  - **Authentication** (Google Sign-In provider) enabled
  - **Cloud Firestore** database configured with `firestore.rules`
  - **App Check** configured with an Android **reCAPTCHA Enterprise** site key for release builds (and Debug tokens for debug builds)

---

## Local Setup

1. **Clone the repository**
   ```bash
   git clone https://github.com/forkedroads/aesop.git
   cd aesop/aesop-android
   ```

2. **Configure `local.properties`** *(not committed to Git)*
   ```properties
   sdk.dir=/Users/<your-user>/Library/Android/sdk
   ```
   *(Android Studio creates this automatically when opening the project.)*

3. **Place Firebase configs and signing files** *(all git-ignored)*

   The release build script supports two Firebase environments — **Spark** (free tier) and **Blaze** (pay-as-you-go) — each with its own Firebase config pair and release keystore:

   | Plan | Config directory (`google-services.json` + `firebase_applet_config.xml`) | Release keystore (`alias=upload`) | Signing env file (`keys_pems/`) |
   | :--- | :--- | :--- | :--- |
   | `spark` | `backup/fr_gcp/` | `my-upload-key.jks` | `keys_pems/photo-story-ver-2-upload-key.env` |
   | `blaze` | `backup/devpost_gcp/` | `my-blaze-upload-key.jks` | `keys_pems/photo-story-ver-2-blaze-key.env` |

   *(The build script automatically looks for `keys_pems/` in `../keys_pems` or `../../keys_pems`, or you can set `KEYS_DIR` explicitly.)*

   Each `.env` file (`chmod 600`) contains:
   ```bash
   KEYSTORE_PATH=/path/to/keystore.jks
   KEY_ALIAS=upload
   STORE_PASSWORD=<store-password>
   KEY_PASSWORD=<key-password>
   ```

   *(To generate a new release keystore once: `keytool -genkeypair -v -keystore my-upload-key.jks -storetype JKS -keyalg RSA -keysize 2048 -validity 10000 -alias upload`, then add its SHA-1 & SHA-256 from `keytool -list -v` to Firebase Console before downloading `google-services.json`.)*

---

## Build Instructions

### Automated Production Release Build (`spark` vs `blaze`)

Use [`scripts/build-release.sh`](scripts/build-release.sh) to copy the right Firebase configs into place (`app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml`), load the matching keystore credentials, run `:app:assembleRelease`, and verify the APK signature:

```bash
# Build Spark (free-tier) production APK
./scripts/build-release.sh spark

# Build Blaze (pay-as-you-go) production APK
./scripts/build-release.sh blaze

# Build and install directly onto a connected device (uninstalls previous cert first)
./scripts/build-release.sh spark --install
./scripts/build-release.sh blaze --install
```

**Outputs:**
- `app/build/outputs/apk/release/app-release.apk` (latest Gradle build output)
- `dist/app-release-spark.apk` or `dist/app-release-blaze.apk` (plan-specific copies stored outside Gradle's build dir so Spark and Blaze builds never overwrite each other)

> **Switching between `spark` and `blaze` on a phone:** Because each plan uses a different signing certificate and Firebase project, pass `--install` (or run `adb uninstall com.forkedroads.photostory` before `adb install`) to avoid `INSTALL_FAILED_UPDATE_INCOMPATIBLE` and stale Firebase/App Check caches.

### Optional Script Environment Overrides
- `KEYS_DIR` — directory containing the signing `.env` files (defaults to `../keys_pems`)
- `JAVA_HOME` — defaults to Android Studio's bundled JBR on macOS
- `ANDROID_HOME` — defaults to `$HOME/Library/Android/sdk`
- `GRADLE_BIN` — auto-detects `gradle` on `PATH` or cached Gradle `9.3.1`

### Debug Build & Unit Tests
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"

gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```
*(Or open the project in **Android Studio** and click **Run**.)*

---

## Security & Secrets Hygiene

The following files and folders are excluded via `.gitignore` and must never be committed:
- `backup/` (per-environment `google-services.json` and `firebase_applet_config.xml` backups)
- `app/google-services.json` and any `google-services*.json`
- `.env` and `.env.*` (except `.env.example`)
- Signing keystores and certificates (`*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.key`, `*.cer`, `*.crt`)
- `local.properties`, `dist/`, and local IDE / build directories
