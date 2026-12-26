# Sharing & Distributing SkillQuest to Other Kids' Devices

SkillQuest includes two iOS build schemes plus an Android build so you can share the app with friends, cousins, and classmates immediately—without waiting on Apple's special Screen Time (`FamilyControls`) entitlement approval.

| Target / Platform | Best For | Special Entitlements Needed? |
|---|---|---|
| **iOS `SkillQuestLite`** (`com.skillquest.learning`) | **TestFlight** (up to 100 families/kids) & USB install on friends' iPhones/iPads | **None** (works immediately!) |
| **iOS `SkillQuestIOS`** (`com.skillquest.playcontrol`) | Full family edition with Screen Time app-blocking extensions | Requires Apple `FamilyControls` approval |
| **Android APK** (`androidApp-debug.apk`) | Instant sideloading onto Android tablets & phones | **None** |

---

## Quick One-Command Build Prep (macOS)

From the project root:

```bash
./scripts/build-distribution.sh
```

This builds the universal `SkillQuestShared.xcframework` (both `arm64` physical devices and simulators), regenerates `iosApp/SkillQuestIOS.xcodeproj`, verifies the `SkillQuestLite` real-device `arm64` build, and compiles a shareable Android APK.

---

## Option A: Share on iPhone & iPad via TestFlight (Recommended)

TestFlight lets up to **100 internal / 10,000 external** testers install SkillQuest from a single invite link—no USB cables, and updates push automatically.

1. Run `./scripts/build-distribution.sh` (or `./gradlew :shared:assembleSkillQuestSharedReleaseXCFramework` + `xcodegen generate`).
2. Open `iosApp/SkillQuestIOS.xcodeproj` in Xcode.
3. Select the **`SkillQuestLite`** scheme in the top toolbar and choose **Any iOS Device (arm64)**.
4. Select the **`SkillQuestLite`** target → **Signing & Capabilities**:
   - Check **Automatically manage signing**.
   - Select your **Apple Developer Team**.
   - *(If `com.skillquest.learning` is already taken on App Store Connect, change the Bundle Identifier to e.g. `com.<yourname>.skillquest`.)*
5. Click **Product → Archive** in Xcode.
6. In the Organizer window, click **Distribute App → TestFlight & App Store → Upload**.
   - `ITSAppUsesNonExemptEncryption` is already set to `NO`, so TestFlight skips the manual export-compliance prompt.
7. In **App Store Connect → TestFlight**, create a **Public Link** (or add parents' Apple ID emails) and send them the invite link. They simply install Apple's free **TestFlight** app and tap **Install**!

> **Note:** `SkillQuestLite` starts in **Learning & Avatar Rewards** mode automatically—kids get all 72 quests (928+ questions), evolving mascots, avatar gear/badges/themes, sound effects, haptics, combo streaks, confetti, and parent-created family rewards, with zero Screen Time setup friction.

---

## Option B: Direct USB Install on a Friend's or Child's iPhone / iPad (Free Apple ID)

No paid Apple Developer account needed:

1. Connect the iPhone or iPad to your Mac via USB and tap **Trust** on the device.
2. Open `iosApp/SkillQuestIOS.xcodeproj`, select the **`SkillQuestLite`** scheme, and pick the connected device.
3. Under **Signing & Capabilities**, choose your personal Apple ID team (change the Bundle Identifier if prompted).
4. Press **Run (`⌘R`)**.
5. On the iPhone/iPad: go to **Settings → General → VPN & Device Management** and tap **Trust** for your developer profile.

*(Free Apple ID installs last 7 days before needing a quick re-run; a paid Apple Developer account gives 90-day TestFlight builds.)*

---

## Option C: Share on Android Phones & Tablets

1. Build the shareable APK:
   ```bash
   ./gradlew :androidApp:assembleDebug
   ```
2. Share `androidApp/build/outputs/apk/debug/androidApp-debug.apk` via AirDrop, WhatsApp, email, or Google Drive.
3. On the Android device, open the `.apk` file and allow **Install unknown apps** for the browser/Files app.

For Play Store / signed release distribution, configure a `signingConfigs.release` keystore in `androidApp/build.gradle.kts` and run `./gradlew :androidApp:bundleRelease`.

