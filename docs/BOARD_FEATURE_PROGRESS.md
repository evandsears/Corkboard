# Corkboard Board Feature Reference (`v2.3.0`)

**Status:** Complete & promoted to `main` (from `experiment/sandbox`, baseline `v2.2.2` / `c3303d2`)  
**Goal:** Replace the `Random` tab with an infinite, tactile Material 3 Expressive **Corkboard** view across both Web (`Corkboard-main/`) and Android (`corkboard-android/`).

---

## 1. Completed Implementation

### A. Side-by-Side Android Debug Build Setup
Configured so the experimental build can be installed alongside the production Play Store app on the same device:
- **`7d90d8c`**: Added `.debug` applicationId suffix in `corkboard-android/app/build.gradle.kts` and separate debug app label in `corkboard-android/app/src/debug/res/values/strings.xml`.
- **`99a3270`**: Registered `com.evandsears.corkboard.debug` in `corkboard-android/app/google-services.json` and root `google-services.json` for Firebase Auth / Firestore access.

### B. Web Corkboard Feature (`Corkboard-main/`) — Complete & Polished
Committed across `6522366`, `1f2fae8`, `5d47008`, and `893614f`:

#### 1. Navigation & Shell (`src/App.tsx`)
- Replaced the 3rd tab (`Random` / `Shuffle` icon) with **`Board`** (`Pin` icon) in `NAV_ITEMS` and `TABS`.
- Made the Board tab full-bleed (`h-screen overflow-hidden`), disabled horizontal tab-swipe gestures while on the Board tab, and hid `AdBanner` on the Board view.

#### 2. Infinite Layout Engine (`src/lib/boardLayout.ts`)
- **Virtualized macro-grid**:
  - `CELL_W = 272`, `CELL_H = 282`, `NOTE_W = 204`
  - Odd-row brick stagger (`CELL_W * 0.48`), per-cell deterministic organic tilt (`±2.8°`), and washi tape tilt (`±3.75°`).
- **Strict minimum card spacing**:
  - Per-cell safe insets (`CELL_INSET_X = 17`, `CELL_INSET_TOP = 18`, `CELL_INSET_BOTTOM = 16`) guarantee at least **34px horizontally** and **24px vertically** (including the `10px` washi tape overhang and card rotation).
  - Accurate `estimateNoteHeight(entry)` accounts for mood pill, photo attachment, and text length; excessive vertical slack on short text notes is centered (`cappedJitterY = 64`) for a tight, even rhythm without huge gaps.
- **Anti-repetition 2D lattice (`getEntryDistribution`)**:
  - Deterministic Fisher-Yates permutation seeded by `shuffleSeed` paired with an optimal `strideY` near `√n` to maximize the minimum 2D Euclidean distance between repeated entries horizontally, vertically, and diagonally.
- **Viewport culling (`getVisibleBoardSlots`)**:
  - Only mounts cells intersecting the camera viewport + a `220 / scale` preload buffer.
- **Sparse decorations (`getVisibleBoardDecorations`)**:
  - ~46% of cells spawn a decoration:
    - ~46% **Android Noto Color Emoji stickers** in 3 size tiers (`34–40px`, `44–52px`, `56–64px`)
    - ~36% **Hand-drawn squiggles** (`48–62px` wide, aspect `0.65`)
    - ~18% **2.5D pushpins** (`24–30px`)
  - Placed into right gutter, bottom gutter, or diagonal corner pockets, collision-checked against all visible notes with `CLEARANCE = 8px`.
- **M3 Expressive sticky note palettes (`getStickyNotePalette`)**:
  - Light and dark mode palettes derived from built-in/custom mood colors (`bg`, `text`, `border`, translucent `tape`, `pillBg`, `shadow`), plus warm neutral defaults for moodless entries.

#### 3. Interactive Canvas & Shuffle (`src/components/BoardView.tsx`)
- **Camera**: Default scale `0.94`, zoom range `0.45–1.5`, centered on initial layout.
- **Gestures**: 1-finger drag pan, 2-finger pinch-to-zoom around focal midpoint (with clean handoff back to 1-finger pan), desktop cursor-centered wheel zoom, and tap detection (`< 6px` drag) opening `GalleryDetailCardDialog` (favorite toggle + edit).
- **World-locked corkboard grain**: Dual-layer radial-gradient cork texture (`#EFE4D8` light / `#1A130F` dark) that pans 1:1 and scales with zoom.
- **M3 Expressive Shuffle**: Floating shuffle button (stacked above compose FAB on mobile, bottom-right on desktop) that spins `360°` and runs a 3-phase animation (`gather` to screen center → re-seed `shuffleSeed` → `burst` spring scatter back out; respects `prefers-reduced-motion`).
- **2.5D Die-Cut Vinyl Sticker SVG Filters**: Shared `#board-sticker-light` and `#board-sticker-dark` filters (`feMorphology` dilate radius `2.8`) giving emojis and squiggles a crisp white die-cut border and layered drop shadow.

#### 4. Sticky Notes & Decorations
- **`src/components/StickyNote.tsx`**:
  - `18px` rounded card with jagged-edge translucent washi tape strip at top center (`top: -10px`), optional mood pill, optional photo (`104px` tall, `rounded-xl`), dynamic typography scaling based on text length/line count (`line-clamp-3` on photo notes, `line-clamp-4` on text-only notes), relative timestamp, and favorite heart indicator.
- **`src/components/BoardDecoration.tsx`**:
  - 15 curated Android Noto Color Emojis (including Unicode 16.0/17.0 like 🫩, 🫟, 🫪, 🫯, 🪎 via Google's Noto Emoji CDN).
  - 5 clean hand-drawn SVG squiggle variants (removed the extra dot from variant 3) in the app's light/dark M3 palette.
  - 2.5D glossy pushpin SVG with radial highlight, metallic needle tip, and cast shadow.
  - Decorations scale/fade out during shuffle `gather`/`burst-prep` and pop back in on `burst`.

---

## 2. Deployment Note (Web)
- Web Firebase Hosting deploys manually from `main` via:
  ```bash
  cd Corkboard-main
  npm run deploy
  ```
- Typecheck / lint verification:
  ```bash
  cd Corkboard-main
  npm run lint
  ```
- **Intentional Web vs. Android Navigation Split:** Web retains the 4-tab navigation (`Home`, `Gallery`, `Board`, `Stats`) which suits desktop/web ergonomics, while Android uses the gesture-driven 3-tab + pull-down Stats layout.

---

## 3. Completed: Android Port & UX Enhancements (`corkboard-android/`)

Implemented in native Jetpack Compose and promoted to `main` (`versionCode = 20`, `versionName = "2.3.0"`):

1. **Infinite Corkboard (`ui/board/`)**
   - **`BoardLayout.kt`**: Ported `hash2D`, `rand01`, `getEntryDistribution`, `estimateNoteHeight`, `getBoardCellSlot`, `getVisibleBoardSlots`, `getVisibleBoardDecorations`, and `getStickyNotePalette` using the finalized Web constants (`272×282dp` cells, `204dp` notes, `17/18/16dp` safe insets, `34–64dp` emojis, `48–62dp` squiggles, `24–30dp` pushpins, `8dp` clearance).
   - **`BoardScreen.kt`**: Full-bleed Compose canvas with world-locked cork dot grain, smooth 1-finger pan + 2-finger pinch-to-zoom, tap-to-open `GalleryDetailCardDialog`, morphing main FAB into a Shuffle button on the Board tab with `CorkboardHaptics`, and 3-phase gather → re-seed → burst shuffle animation.
   - **`StickyNoteCard.kt` & `BoardDecorationItem.kt`**: Sticky note card with jagged washi tape `Path`, `104dp` Coil image + `maxLines = 3` (`maxLines = 4` text-only), dynamic text sizing, mood pill, relative timestamp, favorite heart, native emoji stickers with true die-cut white sticker outline (and glyph-fallback check), 5 Compose `Canvas` squiggles, and 2.5D glossy pushpins.
2. **Centered 3-Tab Navigation, Docked AdBanner & Pull-Down Stats (`ui/main/MainScreen.kt`, `ui/main/MainViewModel.kt`, `ui/feed/FeedScreen.kt`, `ui/components/AdBannerView.kt`)**
   - Simplified navigation to 3 centered tabs: **Gallery** (left), **Home** (center, default), **Board** (right), disabling horizontal tab-swipe while on `Board` or when Stats is revealed.
   - Docked `AdBanner` inside the frosted bottom navigation bar above the navigation icons.
   - Tucked **Stats** behind a sliding Feed sheet: pulling down reveals the live `StatsScreen` directly underneath for a zero-cut transition, with crisp 3-stage pull-down and settle haptics, a *"Pull down for Stats"* hint directly below `SummaryStatsCard`, and system Back support.
3. **Playful "What's New" Walkthrough (`ui/components/WhatsNewDialog.kt`)**
   - 3-slide interactive walkthrough auto-shown once on first launch of this update explaining the new 3-tab layout, pull-down Stats trick, and infinite Board controls.
   - Replayable anytime from **Settings → What's New Walkthrough**.
4. **Rotating Daily Reminder Nudges & Debug Test Tool (`worker/DailyReminderWorker.kt`, `ui/components/SettingsDialog.kt`)**
   - Replaced the single static reminder message with 18 varied, warm/playful title + body pairs that avoid repeating the same nudge twice in a row.
   - Added a `BuildConfig.DEBUG`-only **Send Test Notification** button in Settings for instant previewing on test devices (automatically stripped from Play Store release builds).

