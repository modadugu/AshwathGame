# Clocky the Finder

Multi-age children's educational adventure, self-paced learning academy, and token-backed parental-control platform for **iOS / iPadOS** and **Android** (Ages 4–13).

> **Category:** Education (`public.app-category.education`) / Productivity  
> **Privacy:** 100% on-device SQLite storage — zero ads, zero tracking, zero child data collection. See [Privacy Policy](./docs/PRIVACY_POLICY.md) ([HTML](./docs/privacy.html)).

---

## Key Features

### Learning & Interactive Play (Ages 4–13)
- **5 Age Tiers:** `Explorer (4–6)`, `Builder (6–7)`, `Adventurer (7–9)`, `Pioneer (10–11)`, and `Champion (10–13)` with age-adaptive visual themes and audio read-aloud support.
- **5 Learning Worlds:** Math Kingdom, Reading & Language, Science Lab, Logic & Coding, and Brain Teasers.
- **Levels 1–50 Content Inventory:** Bundled `starter-v1` pack (Levels 1–3, 150 challenges) plus **12 expansion packs** covering **Levels 4–50** (`content/packs/expansion-levels-4-7` through `expansion-levels-48-50`), installable on demand via Parent Mode's **Refresh Challenges** button from GitHub.
- **9 Tactile Interactive Mini-Games (iOS / iPadOS):**
  - Clocky's Time Finder (interactive analog clock)
  - Path Coder Maze
  - Letter-Tile Word Builder
  - Flip & Match Pairs
  - Equation Balance Scale
  - Category Bucket Sort
  - Order Ladder
  - Pattern Flash Memory
  - 4×4 Visual Sudoku
- **10 Multi-Lesson Self-Paced Courses (2 per Age Group):** Each course includes **4 structured lessons** (concept story + 🔊 read-aloud audio + 3 practice questions with inline explanations) and a **4-question Final Graduation Assessment** that awards bonus tokens and a **Course Graduate Certificate**.
- **Hints & Retry Support:** Guided hints and reveal-answer flows help kids learn from mistakes and retry.

### Lifetime-Token Progression & Balanced World Exposure
- **No Separate XP System:** Progression is driven directly by **lifetime earned tokens** (spending tokens on rewards never reduces a child's level). Levels begin at **Starter (0 tokens)**, **Lv. 1 at 50 tokens**, **Lv. 2 at 100 tokens**, etc., and the mascot evolves at `50 / 150 / 350 / 650 / 1,000` lifetime tokens.
- **Cross-Category Balance Rules:**
  - **Multi-World Level-Up Gate:** Kids explore multiple worlds per level (default 3 of 5 worlds; parent-configurable `3 / 4 / All 5`).
  - **Fresh-World Daily Bonus:** `+2` bonus tokens for the first pass in a new world each day.
  - **Same-World Soft Brake:** After 3 consecutive passes in the same world in one day, subsequent passes in that world earn `1` token until the child tries another world.
  - **Daily 3-World Explorer Mission (`+15` tokens)**, **consecutive-day learning streaks**, and **16 unlockable achievements**.

### Rewards Store & Parental PlayControl
- **Token-to-Playtime Rewards:** `50 tokens = 10 min`, `100 tokens = 30 min`, `200 tokens = 60 min` (including games such as Roblox, Minecraft, Fortnite, YouTube, and custom parent-selected apps).
- **PIN-Protected Parent Mode:** Hardware-peppered PBKDF2-HMAC-SHA256 PIN verification, Change PIN, Edit/Archive Child Profile, Difficulty Level selector (`Easy / Medium / Hard`), Daily Playtime Limit (`30 / 60 / 90 / 120m`), and Allowed Play Hours presets.
- **OS-Level App Enforcement:**
  - **iOS / iPadOS:** Native `FamilyControls`, `ManagedSettings`, and `DeviceActivity` extensions (`com.clockthefinder.app`).
  - **Android:** Two-tier enforcement (`Tier A Standard` & `Tier B Dedicated Child Device`).
- **Temporary Unlock Lift (Auto-Relock):** Parents can temporarily lift app locks for any custom duration (`1–240` minutes, with quick presets) with a live countdown banner, early **Lock Now** control, and automatic OS-backed relock when time expires.

---

## Repository Layout

- **`shared/`** — Kotlin Multiplatform (KMP) shared domain core (`commonMain`), SQLDelight on-device SQLite schema & migrations (`skillquest.db`, WAL mode, `PRAGMA foreign_keys = ON`, `CHECK` constraints), PBKDF2 Parent PIN engine, append-only Token Ledger, Content Pack Installer/Validator, Course Engine, Progression Coordinator, and Touchlab SKIE Swift bridging.
- **`iosApp/`** — Native iOS / iPadOS SwiftUI app (`com.clockthefinder.app`, iOS 16.0+) + Screen Time extensions (`DeviceActivityMonitorExtension`, `ShieldConfigurationExtension`, `ShieldActionExtension`) + Lite learning-only target (`com.clockthefinder.app.learning`). See [iosApp/README.md](./iosApp/README.md).
- **`androidApp/`** — Native Android application (Kotlin + Jetpack Compose, minSdk 28, targetSdk 35) with age-adaptive themes, Parent Mode, and PlayControl enforcement.
- **`content/`** — Configuration-driven JSON content packs (`packs/starter-v1/pack.json` + 12 `expansion-levels-*` packs), JSON Schemas (`schemas/content-pack.schema.json`), and shared design tokens (`design-tokens/tokens.json`).
- **`tools/content-validator/`** — CLI / Gradle validator enforcing content schema, template compatibility, reward caps, and answer-key integrity across all packs.
- **`docs/`** — Privacy policy, Family Controls entitlement guide, and sharing/distribution documentation.

---

## Documentation Suite

- [iosApp/README.md](./iosApp/README.md) — iOS / iPadOS build, signing, Screen Time extensions, and physical device installation
- [docs/PRIVACY_POLICY.md](./docs/PRIVACY_POLICY.md) — App Store privacy policy ([HTML](./docs/privacy.html))
- [docs/SHARING_AND_DISTRIBUTION.md](./docs/SHARING_AND_DISTRIBUTION.md) — TestFlight, App Store, and Lite target distribution guide
- [docs/APPLE_FAMILY_CONTROLS_ENTITLEMENT_REQUEST.md](./docs/APPLE_FAMILY_CONTROLS_ENTITLEMENT_REQUEST.md) — Apple Family Controls distribution request guide
- [Product_Requirements.md](./Product_Requirements.md) — Master PRD
- [ARCHITECTURE.md](./ARCHITECTURE.md) — System architecture & ADRs (`ADR-001` through `ADR-009`)
- [DATABASE_SCHEMA.md](./DATABASE_SCHEMA.md) — Normalized SQLDelight / SQLite schema & ledger invariants
- [API_SPECIFICATION.md](./API_SPECIFICATION.md) — In-process KMP `Authority` contract & REST contract
- [SECURITY.md](./SECURITY.md) — On-device child privacy & security model
- [DEVICE_INTEGRATION.md](./DEVICE_INTEGRATION.md) — iOS & Android OS enforcement feasibility & compatibility matrix
- [TEST_PLAN.md](./TEST_PLAN.md) — Automated JVM/SQLite, UI, and physical-hardware test suites
- [IMPLEMENTATION_PLAN.md](./IMPLEMENTATION_PLAN.md) — Phased roadmap & review gates
- [REQUIREMENTS_TRACEABILITY_MATRIX.md](./REQUIREMENTS_TRACEABILITY_MATRIX.md) — End-to-end PRD traceability
- [CHANGELOG.md](./CHANGELOG.md) — Release & milestone log

---

## Building & Testing Locally

### Prerequisites (macOS)
- **JDK 21** (e.g. Temurin 21)
- **Android SDK** (`ANDROID_HOME` configured) for Android builds
- **Xcode 16+** & **XcodeGen** (`xcodegen`) for iOS / iPadOS builds

### macOS / Linux Commands

```bash
# 1. Validate all 13 JSON content packs (starter + Levels 4–50 expansions)
./gradlew :tools:content-validator:run --args="content"

# 2. Run KMP shared core + Android unit tests (against real SQLite)
./gradlew :shared:jvmTest :androidApp:testDebugUnitTest -x verifyCommonMainSkillQuestDatabaseMigration

# 3. Build Android debug APK
./gradlew :androidApp:assembleDebug -x verifyCommonMainSkillQuestDatabaseMigration

# 4. Rebuild universal iOS Release XCFramework (required after :shared Kotlin changes)
./gradlew :shared:assembleSkillQuestSharedReleaseXCFramework -x verifyCommonMainSkillQuestDatabaseMigration
```

> **Note:** Pass `-x verifyCommonMainSkillQuestDatabaseMigration` for fast local runs unless you are explicitly verifying newly generated SQLDelight `.db` schema migration snapshots.

### Windows Commands (PowerShell)

```powershell
.\gradlew.bat :tools:content-validator:run --args="content"
.\gradlew.bat :shared:jvmTest :androidApp:testDebugUnitTest -x verifyCommonMainSkillQuestDatabaseMigration
.\gradlew.bat :androidApp:assembleDebug -x verifyCommonMainSkillQuestDatabaseMigration
```
