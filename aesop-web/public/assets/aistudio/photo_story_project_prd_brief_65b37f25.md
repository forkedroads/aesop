# Photo Story — Product Requirements Document (PRD)

## 1. Product Overview
**Photo Story** is a mobile-first, privacy-conscious bedtime storytelling application for parents. It transforms 3 everyday family photos from a parent's camera roll into a personalized, narrated bedtime audio tale with soft lullaby accompaniment.

- **Target Audience:** Parents and caregivers of young children (ages 2–7) looking for a calm, screen-light, personalized bedtime routine.
- **Core Value Proposition:** Turn today's real memories into a soothing, custom bedtime story in minutes—while keeping original photos 100% private on-device.

---

## 2. Design & Experience Principles
- **Warm Bedtime Aesthetic:** Light, cozy surface palette (`#fff8f5` warm cream background, `#d97706` warm amber primary accent) paired with **Epilogue** typography and pill/rounded-full (`ROUND_FULL`) components.
- **Persistent Step-Routing:** A compact routing pill at the top of every screen (`Step X of 6`) orients the parent throughout the creation flow.
- **Privacy-First AI:** Computer vision photo analysis runs locally on-device; only text descriptions are sent to the cloud for story synthesis and voiceover generation.
- **Calm, Low-Friction UX:** Clear progress indicators, minimal cognitive load, and a single large Play button for eyes-closed bedtime listening.

---

## 3. User Flow & Screen Specifications

### Step 1: Home & Library
- **Purpose:** Welcome the parent and provide immediate access to both new story creation and previously saved bedtime tales.
- **Key Elements:**
  - Persistent top app bar with Photo Story logo, `Home` status pill, and parent profile avatar.
  - Personalized evening greeting card (*"Good evening, Sarah"*).
  - Prominent **"Make a Story"** CTA card (*"Pick 3 photos to weave a new tale with soft lullaby narration"*).
  - Quick stats summary (Stories Created, Photos Treasured).
  - **Saved Bedtime Stories** list with duration badges, narrator labels, photo count, and topic tags.
  - Bottom tab navigation: `Stories`, `Create`, `Bedtime`.

### Step 2: Pick Photos (`Step 2 of 6 • Pick Photos`)
- **Purpose:** Allow the parent to select exactly 3 photos from their camera roll to form the 3-chapter story arc.
- **Key Elements:**
  - **Story Sequence** tray showing 3 selected photo slots with order badges (`1`, `2`, `3`) and remove (`×`) actions.
  - **Today's Camera Roll** 2-column grid with timestamps and selection indicators (`1st`, `2nd`, `3rd`).
  - Primary CTA: **"Analyze 3 Photos →"** with on-device privacy assurance footer.

### Step 3: Analyzing Photos (`Step 3 of 6 • Analyzing Photos`)
- **Purpose:** Show transparent, reassuring progress as on-device AI describes each photo one at a time.
- **Key Elements:**
  - Overall progress card (e.g., `68%`, *Photo 2 of 3 in progress*).
  - Per-photo status cards:
    - **Completed:** Checkmark badge + extracted summary preview.
    - **Analyzing now:** Live extracted keyword chips (e.g., `golden puppy`, `iridescent bubbles`).
    - **Queued next:** Waiting state.
  - **Bedtime Privacy Promise** callout explaining that original photos never leave the device.
  - **Pause Processing** control and estimated time remaining.

### Step 4: Review & Edit Details (`Step 4 of 6 • Review Descriptions`)
- **Purpose:** Let parents verify, personalize, and approve the AI-generated photo descriptions before cloud story generation.
- **Key Elements:**
  - Editable cards for each of the 3 photos, tagged by role (`Character`, `Sidekick`, `Setting`) with an edit button.
  - **Story Tone** selector: *Calming & Sleepy* vs. *Whimsical Adventure*, with pacing explanation (*Tuned for Nighttime*).
  - Secondary **Re-scan** button and primary **"Craft Bedtime Story"** CTA.

### Step 5: Writing Story (`Step 5 of 6 • Writing Story`)
- **Purpose:** Keep the parent informed and relaxed while the cloud synthesizes the narrative and audio.
- **Key Elements:**
  - Progress bar with percentage and estimated seconds remaining.
  - **Creation Milestones** checklist (Combining character descriptions, Structuring 3-chapter narrative, Composing sleepy rhymes & moral, Synthesizing cozy voiceover).
  - **Early Peek** card displaying an excerpt from Chapter 1.
  - **Parent Bedtime Tip** card (e.g., *"Dim room lights and tuck your little one in..."*).

### Step 6: Story Playback (`Step 6 of 6 • Bedtime Playback`)
- **Purpose:** Deliver a distraction-free, cozy audio playback experience for bedtime.
- **Key Elements:**
  - **Dream Room Active** header card with story title, featured characters, and duration.
  - 3-chapter illustrated carousel (`Ch. 1`, `Ch. 2`, `Ch. 3`) with lullaby track badge (*Cello & Harp Lullaby*).
  - Large, central **Play Story** button.
  - Scrubber timeline with chapter markers, `-15s` / `+15s` skip controls, narrator selector (*Gentle Mom*), and **15m Sleep Timer**.
  - **Story Actions** list: *Save to Bedtime Favorites*, *Read Text Along*, and *Share with Family* (with *Ready Offline* indicator).

---

## 4. Technical & Functional Requirements
- **On-Device Vision:** Local image-to-text description extraction; zero raw photo uploads.
- **Cloud Story & Audio:** LLM narrative generation + neural TTS voiceover + ambient lullaby mixing.
- **Offline Support:** Downloaded stories must be cached locally for uninterrupted bedtime playback.
