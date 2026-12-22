---
description: Keep Corkboard Android (corkboard-android) and Web (Corkboard-main) in feature, UX, and data parity on every change.
---

# Corkboard Workspace Rules — Android & Web Sync

This workspace contains two companion apps sharing the same Firebase/Firestore backend and design system:

- **Android (Primary)**: `corkboard-android/` (Kotlin + Jetpack Compose + Material 3)
- **Web**: `Corkboard-main/` (React 19 + TypeScript + Vite + Tailwind CSS v4)

## 1. Dual-Platform Parity Policy

Whenever the user requests a feature, UX improvement, styling update, data-model change, or bug fix:

1. **Apply the change to BOTH `corkboard-android/` and `Corkboard-main/` in the same pass** unless the user explicitly specifies only one platform.
2. **Preserve idiomatic platform implementations** rather than forcing identical code:
   - Android uses Jetpack Compose (`HazeState`, `CorkboardHaptics`, adaptive `NavigationBar`/`NavigationRail`, `Lazy*State`).
   - Web uses React + Tailwind CSS + `motion/react` (respecting `prefers-reduced-motion`).
3. **Platform-specific exceptions** (do not force-port unless requested):
   - Google Play Billing (`BillingRepository.kt`) and in-app Play Store rating (`RateAppManager.kt`, `RateAppBottomSheet.kt`)
   - Native Android haptics (`CorkboardHaptics.kt`) and Material You dynamic colors (`isDynamicColorEnabled`)
   - Android WorkManager daily reminders (`DailyReminderWorker.kt`) vs. web/Capacitor notifications (`src/lib/notifications.ts`)
   - Native AdMob banners/native ad cards (`AdBannerView.kt`, `NativeAdCard.kt`) vs. web `AdBanner.tsx`
4. If a requested feature only applies to one platform (or has a meaningful difference on the other), briefly note what was synced and what was intentionally platform-specific.

## 2. File Parity Map

Use this mapping to locate counterpart files across both apps:

| Feature / Area | Android (`corkboard-android/app/src/main/java/com/corkboard/app/`) | Web (`Corkboard-main/src/`) |
| :--- | :--- | :--- |
| App shell, header, nav bar / rail, tabs | `ui/main/MainScreen.kt`, `ui/main/MainViewModel.kt`, `ui/components/AppHeader.kt` | `App.tsx` |
| Home feed & filters | `ui/feed/FeedScreen.kt` | `components/Feed.tsx` |
| Entry card | `ui/feed/EntryCard.kt` | `components/EntryCard.tsx`, `components/MoodPill.tsx` |
| Gallery tab | `ui/gallery/GalleryScreen.kt` | `components/GalleryView.tsx` |
| Gallery detail dialog | `ui/components/GalleryDetailCardDialog.kt` | `components/GalleryDetailCardDialog.tsx` |
| Random memories tab | `ui/random/RandomScreen.kt` | `components/RandomView.tsx` |
| Stats & Year in Pixels tab | `ui/stats/StatsScreen.kt`, `ui/stats/MoodDonutChart.kt` | `components/CalendarView.tsx` |
| Compose / Edit entry | `ui/components/ComposeBottomSheet.kt` | `components/Compose.tsx` |
| Settings & data export/import | `ui/components/SettingsDialog.kt` | `components/SettingsModal.tsx` |
| Custom moods dialog | `ui/components/AddCustomMoodDialog.kt` | `components/AddCustomMoodDialog.tsx` |
| Delete confirmation dialog | `ui/components/DeleteConfirmDialog.kt` | `components/DeleteConfirmDialog.tsx` |
| Full-screen image viewer | `ui/components/ImageViewerDialog.kt` | `components/ImageViewerDialog.tsx` |
| Auth & onboarding | `ui/auth/OnboardingAuthScreen.kt`, `ui/auth/EmailAuthCard.kt` | `components/OnboardingAuthScreen.tsx`, `components/EmailAuth.tsx` |
| Models & moods | `data/model/Entry.kt`, `data/model/Mood.kt` | `types.ts`, `lib/moods.ts` |
| Theme & colors | `theme/Color.kt`, `theme/Theme.kt`, `theme/Type.kt` | `index.css` |
| Firebase & repositories | `data/repository/EntryRepository.kt`, `AuthRepository.kt`, `FirestoreProvider.kt` | `firebase.ts`, `App.tsx` |

## 3. Shared Firestore Schema Guardrails

Both apps read and write the exact same user data in Firestore (`users/{uid}` and `users/{uid}/entries/{entryId}`):

- Keep entry fields (`content`, `mood`, `image`, `favorite`, `createdAt`, etc.) and custom mood fields (`id`, `label`, `emoji`, `colorHex`, slug normalization) compatible across both apps.
- Never rename or change the shape of a Firestore field in one app without updating the other app to read/write it compatibly.

## 4. Verification Before Finishing

Whenever both apps are modified, verify both build cleanly (use `npm.cmd` on Windows PowerShell):

- **Android**: `Set-Location "corkboard-android"; .\gradlew.bat :app:compileDebugKotlin`
- **Web**: `Set-Location "Corkboard-main"; npm.cmd run lint`
