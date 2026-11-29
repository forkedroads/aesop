---
name: Photo Story
colors:
  surface: '#fff8f5'
  surface-dim: '#e2d8d2'
  surface-bright: '#fff8f5'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#fcf2eb'
  surface-container: '#f6ece6'
  surface-container-high: '#f0e6e0'
  surface-container-highest: '#eae1da'
  on-surface: '#1f1b17'
  on-surface-variant: '#554336'
  inverse-surface: '#342f2b'
  inverse-on-surface: '#f9efe8'
  outline: '#887364'
  outline-variant: '#dbc2b0'
  surface-tint: '#904d00'
  primary: '#8d4b00'
  on-primary: '#ffffff'
  primary-container: '#b15f00'
  on-primary-container: '#fffbff'
  inverse-primary: '#ffb77d'
  secondary: '#5b598c'
  on-secondary: '#ffffff'
  secondary-container: '#c7c3fe'
  on-secondary-container: '#514f81'
  tertiary: '#b40b56'
  on-tertiary: '#ffffff'
  tertiary-container: '#d7306f'
  on-tertiary-container: '#fffbff'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#ffdcc3'
  primary-fixed-dim: '#ffb77d'
  on-primary-fixed: '#2f1500'
  on-primary-fixed-variant: '#6e3900'
  secondary-fixed: '#e3dfff'
  secondary-fixed-dim: '#c4c1fb'
  on-secondary-fixed: '#181445'
  on-secondary-fixed-variant: '#444173'
  tertiary-fixed: '#ffd9e0'
  tertiary-fixed-dim: '#ffb1c3'
  on-tertiary-fixed: '#3f0019'
  on-tertiary-fixed-variant: '#8f0042'
  background: '#fff8f5'
  on-background: '#1f1b17'
  surface-variant: '#eae1da'
typography:
  display-lg:
    fontFamily: Epilogue
    fontSize: 40px
    fontWeight: '700'
    lineHeight: 48px
    letterSpacing: -0.02em
  display-lg-mobile:
    fontFamily: Epilogue
    fontSize: 32px
    fontWeight: '700'
    lineHeight: 40px
    letterSpacing: -0.01em
  headline-lg:
    fontFamily: Epilogue
    fontSize: 28px
    fontWeight: '600'
    lineHeight: 36px
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Epilogue
    fontSize: 22px
    fontWeight: '600'
    lineHeight: 28px
  headline-sm:
    fontFamily: Epilogue
    fontSize: 18px
    fontWeight: '600'
    lineHeight: 24px
  body-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 18px
    fontWeight: '400'
    lineHeight: 28px
  body-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
  body-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  label-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 14px
    fontWeight: '600'
    lineHeight: 20px
    letterSpacing: 0.01em
  label-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: 0.02em
  label-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 11px
    fontWeight: '700'
    lineHeight: 14px
    letterSpacing: 0.04em
rounded:
  sm: 0.5rem
  DEFAULT: 1rem
  md: 1.5rem
  lg: 2rem
  xl: 3rem
  full: 9999px
spacing:
  gutter: 1rem
  margin: 1.25rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.5rem
  space-xl: 2.25rem
---

## Brand & Style

This design system translates the intimate magic of evening storytelling into a tactile, cozy, and dependable digital experience. Tailored primarily for parents, caregivers, and young children winding down at the end of the day, the interface balances wonder and bedtime calm. It evokes the feeling of opening an illuminated, richly illustrated storybook by the glow of a warm bedside lamp.

The design movement combines **Modern Warm Minimalism** with **Subtle Skeuomorphic Tactility**. Surfaces feel soft and organic rather than sterile or synthetic, utilizing warm cream undertones, glowing honey highlights, and nocturnal indigo anchor points. Interfaces are free of jarring visual noise, featuring generous touch targets, pillowy rounded edges, soft pressed-state depths, and a dreamy, peaceful atmosphere that facilitates transition into sleep while preserving parental delight and effortless usability.

## Colors

The palette mirrors the transition from dusk to dreams.

- **Primary (`#D97706` — Honey Amber):** Represents hearth, lamp glow, and creative energy. Used for primary actions, current progression markers, hero interactive highlights, and star ratings.
- **Secondary (`#1E1B4B` — Midnight Indigo):** Evokes the evening sky and bedtime tranquility. Used for high-emphasis typography, prominent navigation containers, bedtime audio controls, and nighttime reading mode cards.
- **Tertiary (`#BE185D` — Rose Mulberry):** Adds a whimsical, playful spark for celebratory achievements, character tags, and delightful story milestone animations.
- **Neutral (`#78716C` — Warm Hearth Stone):** Governs secondary labels, understated dividers, inactive indicators, and muted icon states, maintaining warm undertones across all screens.
- **Surface & Backgrounds:** The base canvas utilizes a soft cream tint (`#FDFBF7`) instead of pure white to minimize blue-light exposure before bed. Elevated card surfaces rest on `#FFFFFF` with warm-tinted borders (`#F3E8D6`).

## Typography

Typography balances storybook personality with modern mobile clarity. 

- **Headlines (Epilogue):** An expressive, contemporary geometric display face with subtle character quirks that evoke children’s literature illustration titles while maintaining structure and balance.
- **Body & Labels (Plus Jakarta Sans):** A friendly, rounded humanist sans-serif offering legible open counters and gentle curves, ideal for reading narrations comfortably under low ambient lighting.
- **Hierarchy Rules:** Bedtime narration passages default to `body-lg` with generous line-height (`28px`) to allow fluid, effortless scanning while reading out loud to children.

## Layout & Spacing

The layout model is driven by a mobile-first fluid grid optimized for thumb reach, single-handed parent holding, and calm breathing room:

- **Mobile Canvas (<600px):** 4-column fluid layout with `margin: 1.25rem` (20px) to prevent screen edge cramping and `gutter: 1rem` (16px) between multi-card grids (such as photo pickers).
- **Tablet / Large Foldables (600px - 1024px):** 8-column layout with `margin: 2rem` and `gutter: 1.5rem`, allowing two-page storybook reading orientations and side-by-side photo selection flows.
- **Rhythm & Touch Comfort:** Interactive elements observe an absolute minimum touch boundary of 48×48px. Spacing transitions smoothly from compact inline pairings (`space-xs` and `space-sm`) to distinct narrative breaks (`space-xl`).

## Elevation & Depth

Visual hierarchy uses **Tonal Warm Layering** complemented by **Warm Ambient Shadows**. Sharp drops and cool-gray drop shadows are strictly avoided to preserve the soft nocturnal atmosphere.

- **Level 0 (Base Canvas):** `#FDFBF7` flat canvas, completely shadowless.
- **Level 1 (Cards & Modules):** Resting containers sit on `#FFFFFF` with a 1px structural outline in `#F3E8D6` and a diffuse ambient glow: `0px 4px 16px rgba(120, 113, 108, 0.06)`.
- **Level 2 (Floating Step Bar & Audio Controller):** Elevated interactive components use a deeper pillowy shadow: `0px 8px 24px rgba(30, 27, 75, 0.08)` accompanied by subtle border illumination (`#FEF3C7`).
- **Level 3 (Modals & Bedtime Reader Overlay):** Elevated overlays float on an atmospheric backdrop scrim (`rgba(30, 27, 75, 0.45)`) with an upward soft shadow: `0px -8px 32px rgba(30, 27, 75, 0.12)`.

## Shapes

The design system embraces Level 3 (Pill-shaped) geometry, creating friendly, rounded contours that evoke polished pebbles, warm cushions, and playful toy blocks.

- **Buttons, Status Pills, and Badges:** Pure pill contours (`rounded-full` / `9999px`) provide safe, welcoming touch targets.
- **Photo Cards and Story Pages:** Styled with generous `rounded-xl` corners (1.5rem / 24px) to soften photographic corners and give pictures the presence of keepsake album cutouts.
- **Dialogs & Bottom Sheets:** Feature top-edge radii of 2rem (32px) to feel friendly and non-intrusive when surfacing from the base of the screen.

## Components

### Step Routing Pill (Persistent Top Bar)
- **Container:** Centered floating pill resting `space-md` below the status bar. Styled with a semi-opaque background (`rgba(255, 255, 255, 0.92)`), `backdrop-filter: blur(12px)`, and a soft border of `#F3E8D6`.
- **Step Badges:** Circular step indicators (28×28px) displaying step numbers or check icons.
  - *Active Step:* Filled with `#D97706` (Honey Amber), crisp white label (`label-sm`), encased in an amber pulsing ring (`rgba(217, 119, 6, 0.2)`).
  - *Completed Step:* Midnight Indigo (`#1E1B4B`) fill with a golden checkmark icon.
  - *Upcoming Step:* Muted stone tint (`#F5F5F4`) with `#A8A29E` text.
- **Connecting Track:** 2px high rounded track in `#E7E5E4` that fills dynamically with an amber gradient as the story creation progresses.

### Buttons
- **Primary ("Generate Story", "Read Aloud"):** Pill-shaped, gradient-filled from `#F59E0B` to `#D97706`. Text is white, weight 600 (`label-lg`), with a subtle inner bevel highlight along the top arc to produce a tactile, soft-cushion appearance.
- **Secondary ("Save Draft", "Choose Music"):** Pill-shaped, transparent surface with a 1.5px border of `#1E1B4B`, containing midnight indigo typography.
- **Ghost ("Skip"):** Text-only with neutral `#78716C`, transitioning to warm amber on press.

### Story Photo Cards
- Cards feature 24px rounded corners, with a 3px cream frame mimicking physical family photo prints.
- Includes an absolute-positioned badge in the top-right corner indicating narration detection status (e.g., "Face Detected", "Memory Tagged") styled in Rose Mulberry (`#BE185D`) or Honey Amber (`#D97706`).

### Chips & Theme Tags
- Compact pill elements used to select bedtime genres (e.g., "Enchanted Forest", "Space Adventure", "Cozy Sloth").
- Inactive: `#F5F5F4` background with `#78716C` text.
- Selected: Deep Midnight Indigo (`#1E1B4B`) background with cream `#FDFBF7` text and an amber leading icon.

### Form Inputs & Voice Prompt Fields
- Generously padded (`space-md` vertical, `space-lg` horizontal) with 16px corner radii.
- Default border in `#E7E5E4` on a pure `#FFFFFF` background.
- Focus state activates a 2px outer glow in `#FDE68A` with a `#D97706` boundary border.

### Audio Narration Player Bar (Persistent Bottom Anchor)
- Floating dock with 24px radius, midnight indigo background (`#1E1B4B`), and crisp white and amber controls.
- Houses a fluid waveform scrubber indicating vocal cadence and playback progress, accompanied by gentle play/pause and lullaby background music toggles.