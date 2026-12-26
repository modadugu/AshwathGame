#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

export JAVA_HOME="${JAVA_HOME:-/Users/raju/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-/Users/raju/Library/Android/sdk}"
XCODEGEN_BIN="${XCODEGEN_BIN:-/Users/raju/.local/bin/xcodegen}"

echo "=== 1/4: Building universal SkillQuestShared XCFrameworks (iOS Device arm64 + Simulators) ==="
./gradlew :shared:assembleSkillQuestSharedDebugXCFramework :shared:assembleSkillQuestSharedReleaseXCFramework -x verifyCommonMainSkillQuestDatabaseMigration

echo "=== 2/4: Regenerating iOS Xcode project (SkillQuestIOS + SkillQuestLite) ==="
(cd iosApp && "$XCODEGEN_BIN" generate)

echo "=== 3/4: Verifying SkillQuestLite real-device arm64 build ==="
xcodebuild \
  -project iosApp/SkillQuestIOS.xcodeproj \
  -scheme SkillQuestLite \
  -configuration Release \
  -destination "generic/platform=iOS" \
  CODE_SIGNING_ALLOWED=NO \
  build

echo "=== 4/4: Building shareable Android APK ==="
./gradlew :androidApp:assembleDebug

echo ""
echo "================================================================="
echo "Distribution artifacts ready!"
echo "  iOS TestFlight / Device Scheme : SkillQuestLite (open iosApp/SkillQuestIOS.xcodeproj)"
echo "  iOS Full PlayControl Scheme    : SkillQuestIOS"
echo "  Android Debug APK (shareable)  : androidApp/build/outputs/apk/debug/androidApp-debug.apk"
echo "================================================================="

