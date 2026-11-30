# Aesop

**Live Web App:** [https://aesop-photo-story.ai.studio/](https://aesop-photo-story.ai.studio/) *(open in Chrome with Built-in AI enabled for on-device photo analysis)*

**Aesop** is a privacy-first Progressive Web App (PWA) for parents and caregivers that turns **1 to 5 everyday family photos** into a calm, personalized, multi-chapter bedtime audio story with gentle Web Audio lullaby accompaniment.

Raw family photos never leave the user's device. Scene descriptions are extracted locally using Chrome's Built-in AI (`LanguageModel` multimodal Prompt API), reviewed by the parent, and then sent as text-only prompts to a Node/Express backend powered by Gemini (`gemini-3.5-flash-lite`) for story writing and neural text-to-speech narration.

---

## Key Features

- **Privacy-First On-Device Vision Gate**: Uses Chrome Built-in AI (`LanguageModel` with image input support) to analyze up to 5 selected photos directly on-device. If multimodal on-device AI is unavailable on the current browser/device, the flow stops cleanly at Step 3 with setup guidance.
- **1 to 5 Photo Story Chapters**: Assigns narrative roles (`Character`, `Sidekick`, `Setting`, `Moment`, `Dream`) to up to 5 uploaded or sample memories and weaves them into a multi-chapter bedtime tale.
- **Customizable Bedtime Controls**: Choose between *Calming & Sleepy* or *Whimsical* tones, story themes (*Enchanted Forest*, *Starry Slumber*, *Cozy Cottage*, *Moonlit Meadow*), child's name, and narrator voice personas (`Kore`, `Puck`, `Fenrir`, `Zephyr`).
- **Neural TTS + Procedural Lullaby Mixing**: Synthesizes chapter voiceovers via Gemini (`gemini-3.5-flash-lite`), caches WAV audio buffers locally in IndexedDB for offline playback, and blends them with a procedural Web Audio pentatonic harp lullaby bed and sleep timer.
- **Cross-Device Firebase Sync**: Syncs story records with Firebase Authentication (Google Sign-In, Anonymous Guest mode, and Guest-to-Google `linkWithPopup` upgrade) and Cloud Firestore (`photo-story-5bff5`), aligned with the companion Android `StoryRecord` schema.
- **Installable Offline PWA**: Configured with `vite-plugin-pwa` for home-screen installation, offline asset caching, and local story/audio playback.

---

## 6-Step User Flow

1. **Home & Library**: View saved stories, favorite tales, offline readiness, and account/sync status.
2. **Pick Photos**: Upload photos from the device or choose sample memories (1 to 5 photos).
3. **Analyzing Photos (On-Device)**: Checks Chrome Built-in AI multimodal support and extracts text descriptions & keywords locally.
4. **Review & Personalize**: Edit extracted descriptions, select tone, theme, child's name, and narrator voice.
5. **Writing Story & Audio**: Calls `/api/story/generate` and `/api/story/tts`, caches audio in IndexedDB, and saves the story record to Firestore (or local storage in guest fallback mode).
6. **Dream Room Playback**: Distraction-free bedtime player with chapter navigation, scrubber, lullaby toggle, and sleep timer.

---

## Tech Stack

- **Frontend**: React 19, TypeScript, Tailwind CSS v4, Vite, `vite-plugin-pwa`, Lucide icons, `idb` (IndexedDB)
- **On-Device AI**: Chrome Built-in AI Prompt API (`LanguageModel` multimodal)
- **Backend**: Node.js, Express (`server.ts`, `apiRoutes.ts`), `@google/genai` (`gemini-3.5-flash-lite`)
- **Cloud & Auth**: Firebase Authentication & Cloud Firestore (`firebase` v13)

---

## Project Structure

```text
├── apiRoutes.ts                 # Express API endpoints (/api/story/generate, /api/story/tts)
├── server.ts                    # Express server (Vite middleware in dev, static dist/ in prod)
├── firebase-applet-config.json  # Firebase project & named Firestore database config
├── firebase-blueprint.json      # Firestore schema blueprint (matches Android StoryRecord)
├── firestore.rules              # Firestore security rules for /users/{userId}/stories & preferences
├── index.html                   # App HTML entry point, PWA/meta tags, and icon links
├── vite.config.ts               # Vite, Tailwind CSS, and VitePWA Workbox configuration
└── src/
    ├── App.tsx                  # Main 6-step workflow, library sync, and Web Audio playback engine
    ├── firebase.ts              # Firebase App, Auth, and Firestore initialization
    ├── types.ts                 # Shared TypeScript interfaces (BedtimeStory, StoryChapter, etc.)
    ├── components/
    │   ├── DreamRoomPlayer.tsx  # Step 6 bedtime audio player UI
    │   ├── PWAInstallButton.tsx # In-app PWA install prompt
    │   └── StepRoutingPill.tsx  # Persistent 6-step progress header pill
    ├── hooks/
    │   └── useOnlineStatus.ts   # Browser online/offline state hook
    └── utils/
        ├── firestoreErrors.ts   # Structured Firestore error handling & connection check
        ├── idb.ts               # IndexedDB WAV audio caching helpers
        └── onDeviceVision.ts    # Chrome Built-in AI LanguageModel detection & photo analysis
```

---

## Getting Started

### Prerequisites

- **Node.js** 20+
- **Gemini API Key** (`GEMINI_API_KEY`) for story generation and neural TTS endpoints
- **Firebase Project** configured in `firebase-applet-config.json` (Authentication enabled for Google / Anonymous sign-in, and Firestore rules deployed from `firestore.rules`)
- **Chrome Desktop / Android Chrome** with Chrome Built-in AI (`Prompt API for Gemini Nano with Multimodal Input`) enabled to run Step 3 on-device photo analysis

### Environment Variables

Create a `.env` file (or configure secrets in your hosting environment) based on `.env.example`:

```env
GEMINI_API_KEY="your-gemini-api-key"
APP_URL="http://localhost:3000"
```

### Install & Run Locally

```bash
# Install dependencies
npm install

# Start development server (Express + Vite middleware on port 3000)
npm run dev
```

### Build & Run in Production

```bash
# Typecheck
npm run lint

# Build static frontend into dist/
npm run build

# Start production Express server on port 3000 (or $PORT)
npm start
```

---

## Firebase Notes

- **Authorized Domains**: When running on a new host (e.g., `localhost`, Cloud Run, or a custom domain), add that domain under **Firebase Console → Authentication → Settings → Authorized domains** so Google Sign-In popups succeed.
- **Embedded Iframes**: Browsers often block `signInWithPopup` inside embedded iframes (`auth/popup-blocked`); open the app in a standalone browser tab for Google Sign-In and Chrome Built-in AI access.
- **Named Firestore Database**: `src/firebase.ts` connects to the `firestoreDatabaseId` specified in `firebase-applet-config.json` (currently `ai-studio-android-photosto-36710745-ad8e-4e6f-ba58-e94430ca9867` on project `photo-story-5bff5`).
