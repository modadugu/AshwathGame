# Clocky the Finder — iOS & iPadOS App (`iosApp/`)

Native SwiftUI application for iPhone and iPad (iOS / iPadOS 16.0+) powered by the Kotlin Multiplatform `:shared` core via **Touchlab SKIE**.

---

## Bundle Identifiers & Targets (`project.yml`)

Project files are generated from [project.yml](./project.yml) using `xcodegen`:

| Target | Bundle Identifier | Purpose |
|---|---|---|
| `SkillQuestIOS` (Display Name: **Clocky the Finder**) | `com.clockthefinder.app` | Main iOS / iPadOS app with full Learning + PlayControl Screen Time enforcement (`LSApplicationCategoryType = public.app-category.education`) |
| `DeviceActivityMonitorExtension` | `com.clockthefinder.app.DeviceActivityMonitor` | Out-of-process Screen Time monitor that automatically re-applies app locks when playtime or a Temporary Unlock Lift ends |
| `ShieldConfigurationExtension` | `com.clockthefinder.app.ShieldConfiguration` | Custom **Clocky the Finder** shield overlay shown on locked apps |
| `ShieldActionExtension` | `com.clockthefinder.app.ShieldAction` | Handles tap actions on the Screen Time shield overlay |
| `SkillQuestLite` *(optional Lite target)* | `com.clockthefinder.app.learning` | Learning-only build without `FamilyControls` entitlement for rapid sharing/TestFlight |

---

## Key iOS Architecture & Source Files

- **App Shell & Navigation:**
  - [SkillQuestApp.swift](./SkillQuestIOS/Sources/App/SkillQuestApp.swift) — SwiftUI entry point
  - [IosAuthorityAppShell.swift](./SkillQuestIOS/Sources/App/IosAuthorityAppShell.swift) — Child Mode (Home, Explore Worlds, Self-Paced Course Runner with audio/confetti/explanations, My Progress, Rewards Store, Profile), Parent Mode (PIN auth, Child Profile Editor, Difficulty & World-Balance controls, Schedule & Daily Limits, Challenge Pack GitHub Refresh, Temporary Unlock Lift)
  - [IosCourseAndPlayControlViews.swift](./SkillQuestIOS/Sources/App/IosCourseAndPlayControlViews.swift) — PlayControl enforcement & Temporary Unlock Lift controls
- **Interactive Mini-Games & Game Feel:**
  - [IosInteractiveMiniGamesCatalog.swift](./SkillQuestIOS/Sources/Games/IosInteractiveMiniGamesCatalog.swift) — Catalog for 9 tactile mini-games
  - [IosInteractiveMiniGamesPart1.swift](./SkillQuestIOS/Sources/Games/IosInteractiveMiniGamesPart1.swift) & [IosInteractiveMiniGamesPart2.swift](./SkillQuestIOS/Sources/Games/IosInteractiveMiniGamesPart2.swift) — Clocky's Time Finder, Path Coder Maze, Letter-Tile Word Builder, Flip & Match Pairs, Equation Balance Scale, Category Bucket Sort, Order Ladder, Pattern Flash Memory, 4×4 Visual Sudoku
  - [IosGameTemplateRenderers.swift](./SkillQuestIOS/Sources/Games/IosGameTemplateRenderers.swift) — Question renderers & `IosSpeechNarrator` (`AVSpeechSynthesizer`)
  - [IosGameFeelEffects.swift](./SkillQuestIOS/Sources/Games/IosGameFeelEffects.swift) — Sound effects, haptics (`IosGameFeelEngine`), and confetti (`IosConfettiOverlayView`)
- **Screen Time Enforcement & Extensions:**
  - [IosScreenTimeAdapterSkeleton.swift](./SkillQuestIOS/Sources/Enforcement/IosScreenTimeAdapterSkeleton.swift) — `FamilyControls` authorization, `FamilyActivityPicker`, `ManagedSettingsStore` shield management, and dual-layer Temporary Unlock Lift timers
  - [DeviceActivityMonitorExtension.swift](./Extensions/DeviceActivityMonitor/DeviceActivityMonitorExtension.swift) — Restores shielded tokens directly from `DeviceActivityCenter().events(for:)` on `intervalDidEnd` / `eventDidReachThreshold` (works without requiring a paid App Group entitlement)
- **Privacy Manifests:**
  - [SkillQuestIOS/PrivacyInfo.xcprivacy](./SkillQuestIOS/PrivacyInfo.xcprivacy) & [Extensions/DeviceActivityMonitor/PrivacyInfo.xcprivacy](./Extensions/DeviceActivityMonitor/PrivacyInfo.xcprivacy)
- **Shared Core Linkage:**
  - Links the universal Release `SkillQuestShared.xcframework` built from `:shared` (`shared/build/XCFrameworks/release/SkillQuestShared.xcframework`).
  - Bundles `content/packs/starter-v1/pack.json` directly as an app resource.

---

## Entitlements & App Store Readiness

- `com.apple.developer.family-controls = true` is configured in [project.yml](./project.yml) for `SkillQuestIOS` and all three Screen Time extensions so running `xcodegen generate` preserves entitlements automatically.
- Local development builds work on physical devices with an Apple Developer signing certificate and provisioning profile.
- Before App Store / external TestFlight distribution of the full `FamilyControls` build, request Apple's Family Controls Distribution Entitlement (see [docs/APPLE_FAMILY_CONTROLS_ENTITLEMENT_REQUEST.md](../docs/APPLE_FAMILY_CONTROLS_ENTITLEMENT_REQUEST.md)).

---

## Building & Deploying to a Physical iPad / iPhone (macOS)

### 1. Rebuild the Shared XCFramework (only needed when `:shared` Kotlin code changes)
```bash
./gradlew :shared:assembleSkillQuestSharedReleaseXCFramework -x verifyCommonMainSkillQuestDatabaseMigration
```

### 2. Regenerate the Xcode Project (only needed when `project.yml` changes)
```bash
cd iosApp && xcodegen generate
```

### 3. Find Your Connected Device IDs
```bash
# CoreDevice ID (for devicectl install/launch)
xcrun devicectl list devices

# Xcode destination UDID (for xcodebuild)
xcrun xctrace list devices
```

### 4. Build, Install, and Launch
```bash
# Build for physical iPad / iPhone
xcodebuild \
  -project iosApp/SkillQuestIOS.xcodeproj \
  -scheme SkillQuestIOS \
  -configuration Debug \
  -destination "id=<XCODE_DEVICE_UDID>" \
  -allowProvisioningUpdates build

# Install in-place (preserves existing family/child SQLite data)
xcrun devicectl device install app \
  --device <COREDEVICE_ID> \
  ~/Library/Developer/Xcode/DerivedData/SkillQuestIOS-*/Build/Products/Debug-iphoneos/SkillQuestIOS.app

# Launch (device must be unlocked)
xcrun devicectl device process launch \
  --device <COREDEVICE_ID> \
  com.clockthefinder.app
```

---

## Automated CI Verification

`.github/workflows/ci.yml` (`ios-framework-and-app` job on `macos-latest`) builds the iOS KMP framework with SKIE and type-checks the Swift sources against the iOS Simulator SDK.
