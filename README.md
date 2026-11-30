# Aesop

A privacy-first bedtime story maker for parents and caregivers. Aesop turns 1–5 everyday family photos into a personalised, narrated, multi-chapter bedtime story — without the original photos ever leaving the device.

This monorepo contains the two client implementations of the same product, sharing one Firebase backend and one Firestore story schema:

| Folder | Project | Description |
| :--- | :--- | :--- |
| [`aesop-android/`](aesop-android/) | **Photo Story (Aesop) — Android app** | Native Android app (Kotlin / Jetpack Compose). See [`aesop-android/README.md`](aesop-android/README.md) or [Download APKs](#download-pre-built-android-apks). |
| [`aesop-web/`](aesop-web/) | **Aesop — Web PWA** | Installable Progressive Web App (React / TypeScript / Vite + Express). **Live app:** [aesop-photo-story.ai.studio](https://aesop-photo-story.ai.studio/) · See [`aesop-web/README.md`](aesop-web/README.md). |

---

## App Walkthrough

<table align="center">
  <tr>
    <th align="center">Android App (<code>aesop-android</code>)</th>
    <th align="center">Web PWA (<code>aesop-web</code>)</th>
  </tr>
  <tr>
    <td align="center" valign="middle">
      <img src="docs/assets/photo-story-screenshots.gif" alt="Aesop Android App Walkthrough" height="480" />
    </td>
    <td align="center" valign="middle">
      <img src="https://github.com/user-attachments/assets/d7172708-0787-44a4-846e-f669413299e7" alt="Aesop Web PWA" height="480" />
    </td>
  </tr>
</table>

---

## High-Level Architecture (Hybrid On-Device + Cloud AI)

Both `aesop-android/` and `aesop-web/` follow the same privacy-first **hybrid AI** pattern powered by **on-device Gemini Nano** and **Firebase AI Logic / Cloud Gemini**:

- **On-device vision first:** Raw family photos are analyzed strictly on-device (`InferenceMode.ONLY_ON_DEVICE` via Android AICore in `aesop-android/`, and Chrome Built-in AI `LanguageModel` multimodal API in `aesop-web/`).
- **Parent review & privacy boundary:** Local EXIF coarsening + PII scrubbing run on-device, and parents edit and approve every scene description before any text crosses to the cloud.
- **Cloud story writing & narration + shared sync:** Only parent-approved text is sent to cloud Gemini for story writing and neural TTS narration. Both clients share one Firebase Auth & Cloud Firestore `StoryRecord` schema while keeping generated WAV narration audio local to each device.

```mermaid
flowchart TB
    subgraph ANDROID["Android Client — aesop-android (Kotlin / Compose)"]
        A1["1. Pick 3–5 Photos\n(Local Storage Only)"]
        A2["2. On-Device AI & Privacy\nFirebase AI Logic Hybrid SDK\nONLY_ON_DEVICE -> Android AICore (Gemini Nano)\n+ LocalExifReader & LocalPiiScrubber"]
        A3["3. Parent Review & Approval Gate\n(Edit scenes, tone, age, voice)"]
        A4["6. Offline Audio Playback\nWorkManager -> Local WAV File\n+ Bedtime Sleep Timer"]
        A1 --> A2 --> A3
    end

    subgraph WEB["Web PWA Client — aesop-web (React / Vite / Express)"]
        W1["1. Pick 1–5 Photos\n(Browser Memory Only)"]
        W2["2. On-Device AI\nChrome Built-in AI\nLanguageModel Multimodal API (Gemini Nano)"]
        W3["3. Parent Review & Personalize\n(Edit chapters, theme, voice)"]
        W4["6. Dream Room Playback\nIndexedDB WAV Cache\n+ Web Audio Lullaby Mixer"]
        W1 --> W2 --> W3
    end

    GATE["PRIVACY BOUNDARY — Photos, exact GPS, exact timestamps & PII NEVER leave the device\nOnly parent-approved text descriptions cross to the cloud"]

    A3 -->|"Approved text only"| GATE
    W3 -->|"Approved text only"| GATE

    subgraph CLOUD["Shared Cloud Layer — Firebase Hybrid AI & Sync Backend"]
        AUTH["Firebase Auth (Google / Guest)\n+ Firebase App Check (reCAPTCHA Enterprise)"]
        FAILOGIC["Firebase AI Logic (Cloud Backend)\nStory: gemini-3.5-flash-lite + KidSafetyFilter\nTTS: gemini-3.8-flash-tts"]
        WEBAPI["Express API (apiRoutes.ts)\n/api/story/generate & /api/story/tts\n@google/genai (gemini-3.5-flash-lite)"]
        FS["Shared Cloud Firestore\n/users/{uid}/stories & /preferences\n(Unified StoryRecord schema; no raw photos or audio)"]
    end

    GATE -->|"Android (attested via App Check)"| AUTH
    AUTH --> FAILOGIC
    GATE -->|"Web PWA"| WEBAPI

    FAILOGIC -->|"Story text + WAV narration"| A4
    FAILOGIC -->|"Story metadata & script"| FS
    WEBAPI -->|"Story text + WAV narration"| W4
    WEBAPI -->|"Story metadata & script"| FS

    FS <-->|"Cross-device story sync"| A4
    FS <-->|"Cross-device story sync"| W4
```

---

## Download Pre-built Android APKs

Signed Android production APKs are published on this repository's [GitHub Releases](https://github.com/forkedroads/aesop/releases/latest) page:

> **Testing after December 1, 2026? Use the Blaze APK (`app-release-blaze.apk`).**
> Both builds are available below, but **only the Blaze build will continue working beyond December 1st** (the Spark free-tier backend is subject to daily free-tier limits and is not intended for post–Dec 1st testing).

| Variant | Download | Notes |
| :--- | :--- | :--- |
| **Blaze (Use before Dec 1)** | [app-release-blaze.apk](https://github.com/forkedroads/aesop/releases/latest/download/app-release-blaze.apk) | Uses the Blaze (pay-as-you-go) Firebase backend. **Use this APK if testing before December 1, 2026.** |
| **Spark (Free tier)** | [app-release-spark.apk](https://github.com/forkedroads/aesop/releases/latest/download/app-release-spark.apk) | Uses the Spark (free-tier) Firebase backend (`photo-story-5bff5`). |
| **Checksums** | [SHA256SUMS.txt](https://github.com/forkedroads/aesop/releases/latest/download/SHA256SUMS.txt) | SHA-256 verification hashes for both APKs. |

```bash
# Install on Android (Android 8.0+ / API 26+) via adb, or open the APK directly on your device
adb install app-release-blaze.apk
```
*(If switching between Spark and Blaze APKs on the same device, uninstall the previous app first with `adb uninstall com.forkedroads.photostory`, since each variant is signed with a separate release certificate.)*

---

## The two projects

### `aesop-android/` — Android app

- **What it is:** A native Android bedtime story maker that turns 3–5 family photos into personalised, narrated children's stories.
- **Privacy model:** Original photos, exact GPS coordinates, and exact timestamps never leave the phone. On-device **Gemini Nano** via Android AICore (`InferenceMode.ONLY_ON_DEVICE`) describes each photo locally, a local PII scrubber redacts identifying details, and parents review and edit every word before any text is sent to the cloud.
- **Stack:** Kotlin, Jetpack Compose, Material 3, Firebase AI Logic (on-device Gemini Nano + cloud Gemini + Gemini TTS), Firebase Auth, Cloud Firestore, WorkManager. `applicationId = "com.forkedroads.photostory"`, `minSdk = 26`, `targetSdk = 36`.
- **Run it:** Open `aesop-android/` in Android Studio, or see the build and Firebase setup instructions in [`aesop-android/README.md`](aesop-android/README.md) (including the `scripts/build-release.sh` Spark/Blaze release flow).
- **Pre-built APKs:** See [Download Pre-built Android APKs](#download-pre-built-android-apks) above or the [GitHub Releases](https://github.com/forkedroads/aesop/releases/latest) page.

### `aesop-web/` — Web PWA

- **Live Web App:** [https://aesop-photo-story.ai.studio/](https://aesop-photo-story.ai.studio/) *(open directly in Chrome with Built-in AI enabled for on-device photo analysis)*
- **What it is:** A privacy-first Progressive Web App that turns 1–5 family photos into a calm, multi-chapter bedtime audio story with a gentle Web Audio lullaby accompaniment.
- **Privacy model:** Raw photos never leave the device. Scene descriptions are extracted locally with Chrome's Built-in AI (`LanguageModel` multimodal Prompt API), reviewed by the parent, and only the resulting text is sent to the backend for story writing and narration.
- **Stack:** React 19, TypeScript, Tailwind CSS v4, Vite + `vite-plugin-pwa`, Node/Express backend (`server.ts`, `apiRoutes.ts`), Gemini (`gemini-3.5-flash-lite`), Firebase Auth & Firestore.
- **Run it:**
  ```bash
  cd aesop-web
  npm install
  npm run dev   # Express + Vite on http://localhost:3000
  ```
  See [`aesop-web/README.md`](aesop-web/README.md) for environment variables (`GEMINI_API_KEY`, `APP_URL`), production build, and Firebase notes.

---

## Shared backend

Both clients use the same Firebase project (`photo-story-5bff5`) and the same Cloud Firestore story schema (`StoryRecord`), so stories created on one client sync to the other:

- **Firebase Authentication** — Google Sign-In and anonymous guest mode (with guest-to-Google account linking on web).
- **Cloud Firestore** — story scripts and preferences under `/users/{userId}/stories`; generated narration audio stays local to the device (WAV files on Android, IndexedDB cache on web).
- **Firestore rules & schema** — each subproject carries its own copy (`aesop-android/firestore.rules`, `aesop-web/firestore.rules`, and `firebase-blueprint.json` in both); keep them in sync when the schema changes.

## Repository layout

```text
aesop/
├── LICENSE            # MIT License
├── README.md          # This file
├── docs/assets/       # App walkthrough GIF & documentation media
├── aesop-android/     # Native Android app (Kotlin / Compose) — own README inside
└── aesop-web/         # Web PWA (React / TypeScript / Express) — own README inside
```

Each subproject keeps its own `.gitignore`, build tooling, and detailed README. Secrets and local config (`.env`, `local.properties`, `google-services.json`, signing keystores `*.jks`) are git-ignored at both the root and subproject level and must never be committed.

## Getting started

Pick the client you want to work on and follow its README:

- Android: [`aesop-android/README.md`](aesop-android/README.md) — prerequisites, Firebase setup, and build instructions.
- Web: [`aesop-web/README.md`](aesop-web/README.md) — prerequisites, environment variables, and dev/production commands.

## License

This project is licensed under the [MIT License](LICENSE).
