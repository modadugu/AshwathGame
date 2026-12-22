# SkillQuest + PlayControl — iOS App (`iosApp/`)

## Target Architecture
- **UI:** Native SwiftUI (`iosApp/SkillQuestIOS/Sources/App/SkillQuestApp.swift`, targeting iOS / iPadOS 16.0+)
- **Domain Core:** Links `SkillQuestShared.framework` built from `:shared` via Kotlin Multiplatform + **Touchlab SKIE**
- **Screen Time Extensions (Phase 3):**
  1. `DeviceActivityMonitorExtension` (`intervalDidEnd` & `eventDidReachThreshold` automatic relock)
  2. `ShieldConfigurationExtension` (SkillQuest "Earn Tokens to Play" shield UI)
  3. `ShieldActionExtension` (deep-link back to SkillQuest)
  - Shared App Group: `group.com.skillquest.playcontrol.shared`
  - Required Entitlements: `com.apple.developer.family-controls` (development locally; Apple Account Holder manual distribution approval required before TestFlight/App Store)

## Building & Verifying
- **Automated CI (from Windows or any OS):** `.github/workflows/ci.yml` (`ios-framework-and-app` job on `macos-latest`) compiles `:shared:linkDebugFrameworkIosSimulatorArm64` with SKIE and type-checks all Swift sources with `swiftc` against the iOS Simulator SDK.
- **Local Mac / Physical Device:** Open in Xcode 15+ on macOS after running `./gradlew :shared:linkDebugFrameworkIosArm64`.
