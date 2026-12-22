# Changelog

All notable changes to SkillQuest + PlayControl will be documented in this file.  
Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

---

## [0.5.0-phase2-3] — 2026-12-14

### Added (Phases 2 & 3 — Courses, Full Mastery Engine, Content Rollback & Android/iOS PlayControl)
- **Full 16-Game & 5-Course Content Pack (`starter-worlds-pack` v3):** Added the remaining 4 games (*Addition Challenge*, *Word Builder*, *Science Explorer*, *Brain Teasers*), all 5 self-paced courses (*Mathematics Fundamentals*, *Reading Comprehension*, *Introduction to Science*, *Logical Thinking*, *Introduction to Coding*), Weekly Missions, and `STANDARD`/`RETENTION` skill assessments.
- **KMP Core Engines (`:shared`):**
  - `CourseEngine`: anti-bypass lesson completion (viewing content alone never completes), required practice accuracy, prerequisite lesson gating on final assessments, unique certificate codes, and deterministic token awards.
  - Full `SkillProgressionEngine`: formal `STANDARD` and `RETENTION` assessments, `skill_mastery_events` logging, configurable weights/gates, 30-token mastery award, and prerequisite advancement gating.
  - `ContentPackInstaller.rollbackPack`: instant version rollback restoring previous `game_versions` pointers without an app rebuild.
  - `NotificationEngine`: local Weekly Parent Learning Summary generation (`notifications_local`).
  - `PlayControlEngine`: full `APP_TIME` state machine, IANA timezone schedule enforcement, overlapping daily/weekly limit checks, parent duration-tier adjustment, failed-unlock auto-refund, mid-session tiered settlement (`ADR-007`), and Emergency Lock cascade.
- **Android Native Enforcement (`:androidApp`):** Implemented `AndroidPlayControlAdapter` (Tier B `DevicePolicyManager.setPackagesSuspended` + user restrictions; Tier A `PlayControlMonitorService` using `UsageStatsManager` + `SYSTEM_ALERT_WINDOW` + `SystemClock.elapsedRealtime()` monotonic expiry; `PlayControlBootReceiver`), Courses UI (`CourseAndSkillScreens.kt`), and Parent Mode PlayControl/Rollback controls.
- **iOS Native Enforcement & Extensions (`iosApp/`):** Implemented `AppleScreenTimePlayControlAdapter` (`FamilyControls`, `ManagedSettings`, `DeviceActivity` dual schedule + usage-threshold event), `DeviceActivityMonitorExtension`, `ShieldConfigurationExtension`, `ShieldActionExtension`, SwiftUI Course & PlayControl views, and `iosApp/project.yml` XcodeGen spec.
- **Tests:** Added `Phase2And3Test` (all 24 `:shared:jvmTest` tests passing against real SQLite).

---

## [0.4.0-phase1] — 2026-12-14

### Added (Phase 1 — Learning MVP & Apple Family Controls Entitlement Packet)
- **Apple Family Controls Entitlement Submission Packet:** Authored [docs/APPLE_FAMILY_CONTROLS_ENTITLEMENT_REQUEST.md](./docs/APPLE_FAMILY_CONTROLS_ENTITLEMENT_REQUEST.md) with explicit Bundle IDs (main app + `DeviceActivityMonitor`, `ShieldConfiguration`, `ShieldAction` extensions), App Group `group.com.skillquest.playcontrol.shared`, ready-to-paste Apple portal technical justification, and required public Privacy Policy disclosures.
- **12 Configuration-Driven Educational Games Across All 4 Worlds (`starter-v1/pack.json` v2):**
  - *Math Kingdom:* Number Quest (`EXPLORER_4_6`), Multiplication Challenge (`ADVENTURER_7_9`), Fraction Ninja (`CHAMPION_10_13`).
  - *Word Explorer:* Alphabet Adventure (`EXPLORER_4_6`), Spelling Challenge (`ADVENTURER_7_9`), Reading Comprehension (`CHAMPION_10_13`).
  - *Science Galaxy:* Nature Quiz (`EXPLORER_4_6`), Planet Discovery (`ADVENTURER_7_9`), Human Body Challenge (`CHAMPION_10_13`).
  - *Logic Universe:* Memory Match (`EXPLORER_4_6`), Pattern Master (`ADVENTURER_7_9`), Code Breaker (`CHAMPION_10_13`).
  - Plus 6 age-targeted Daily Missions and 5 milestone/mastery Achievements.
- **Phase 1 KMP Shared Core Engines (`:shared`):**
  - `ContentPackInstaller` (validates and atomically installs content packs into `skillquest.db`).
  - `GameSessionEngine` (strips answer keys from UI prompts, checks per-question answers with explanations, idempotently scores sessions, awards XP + tokens via deterministic ledger keys, and prevents cross-child session access).
  - `SkillProgressionEngine` (decoupled academic skill tracking, configurable mastery weights, strict mastery gates preventing game-time from granting `MASTERED`, and weak-skill `< 70%` adaptive revision recommendations).
  - `MissionAndAchievementEngine` (timezone-aware daily mission tracking, idempotent reward claiming, and achievement unlocking).
  - `RewardsAndRedemptionEngine` (enforces `ADR-006`: `APP_TIME` rewards surface `NOT_CONNECTED` and block redemption while OS enforcement is unverified; `CUSTOM_FAMILY_REWARD`s execute full atomic `RESERVE` → Parent Approve `REDEEM` / Reject `REFUND` / Child Cancel `REFUND` flows).
- **Native Game Template Renderers & Full 5-Tab Child + Parent Mode UIs:**
  - Android Jetpack Compose (`GameTemplateRenderers.kt`, `SkillQuestComposeApp.kt`, `ParentModeScreens.kt`) implementing all 4 reusable template renderers (`QUIZ_ADVENTURE`, `VISUAL_BUILDER`, `SPELLING_READING`, `LOGIC_PUZZLE`) with Android `TextToSpeech` voice narration for Explorer 4–6, full 5-tab Child App, and 4-tab Parent Control Center.
  - iOS SwiftUI parity (`IosGameTemplateRenderers.swift`) implementing all 4 SwiftUI template views + `AVSpeechSynthesizer` voice narration.
- **Phase 1 Automated Test Suite (`Phase1LearningMvpTest`):** Added end-to-end real-SQLite tests covering all 12 games, 4 worlds, concurrent `completeGame` idempotency, strict Game Level vs. Skill Mastery independence, weak-skill adaptive recommendations, daily mission claiming, `ADR-006` rewards store & parent approval/rejection/cancellation ledger flows, and cross-child session isolation.

---

## [0.3.0-phase0b] — 2026-12-14

### Added (Phase 0B — Executable Project Foundation)
- **Multi-Module KMP + Native Repository:** Scaffolded Gradle 8.11.1 + Kotlin 2.1.10 workspace (`:shared`, `:androidApp`, `:tools:content-validator`, `iosApp/` SwiftUI skeleton, `content/` packs & JSON Schema, and `.github/workflows/ci.yml` targeting both `ubuntu-latest` Android/JVM and `macos-latest` iOS SKIE framework & Swift typecheck).
- **On-Device SQLDelight Schema v1 (`SkillQuest.sq` & `1.db`):** Implemented all normalized SQLite tables (`sqlite-3-38-dialect`, WAL mode, `PRAGMA foreign_keys = ON`, `CHECK` non-negative wallet/ledger constraints, partial unique indexes for iOS `ios_token_sha256` & Android packages, and explicit `family_id` predicates on every family-owned query).
- **Transactional Token Ledger & Wallet (`TokenLedgerEngine`):** Implemented serialized ACID `EARN`, `RESERVE`, `REDEEM`, `REFUND`, `ADMIN_ADJUSTMENT` (`CREDIT`/`DEBIT`), and `EXPIRE` operations with deterministic idempotency keys, optimistic concurrency check, atomic `audit_logs` insertion, tiered revocation settlement (`ADR-007`), startup crash/power-loss session reconciliation (`reconcilePendingSessions`), and full ledger reconciliation verification.
- **Family, PIN Security & Policy Core (`FamilyControlEngine`):** Implemented hardware-keystore HMAC-peppered PBKDF2-HMAC-SHA256 (310,000 iterations) Parent PIN hashing, persisted 5-strike / 15-minute PIN lockout, 5-minute `ParentContext` expiry, atomic child + profile + wallet + lock-by-default policy + separate subject proficiency creation, shared-device active-session profile switch guard, backward clock-tamper high-water anchor, `processed_operations` idempotency store, and audited Emergency Lock.
- **Configuration-Driven Content Pack Validator:** Implemented `ContentPackValidator` + `:tools:content-validator` CLI and validated `content/packs/starter-v1/pack.json` across all 4 educational worlds and 4 game templates.
- **Shared Design Tokens & Native App Shells:** Authored `content/design-tokens/tokens.json`, `DesignTokens.kt`, `SkillQuestComposeApp.kt` (real on-device setup, profile picker, 5-tab age-adaptive Child Mode shell, PIN-gated Parent Control Center with honest `NOT_CONNECTED` enforcement status and zero fake buttons), and `iosApp/SkillQuestIOS/` SwiftUI + Screen Time adapter skeleton.
- **Automated Test Suite:** Verified `Phase0BFoundationTest` (real SQLite concurrency, double-spend prevention, mid-transaction fault rollback, 1,000-operation randomized reconciliation, PIN lockout/pepper, iOS partial index, crash settlement, clock tamper, `SkillQuest.sq` family-isolation & append-only lint, zero-network MVP assertion), `ContentValidatorCliTest`, and `DesignTokensThemeTest`.

---

## [0.2.1-phase0a] — 2026-12-12

### Fixed (Second-Pass Architecture Review of v2.0 Native iOS/Android Suite)
- **iOS SQLite `NULL` Uniqueness Bug (`DATABASE_SCHEMA.md`):** Replaced `UNIQUE(child_id, platform, platform_identifier)` on `controlled_applications` (which allowed duplicate iOS rows because `platform_identifier IS NULL` on iOS) with partial unique indexes on `(child_id, platform, platform_identifier)` and `(child_id, platform, ios_token_sha256)`.
- **Operation Idempotency Persistence (`DATABASE_SCHEMA.md`):** Added `processed_operations` table to persist `operationId` hashes and responses for `approve`, `reject`, `cancel`, `startSession`, `revokeSession`, and `activateEmergencyLock`.
- **Shared-Device Multi-Child Enforcement Semantics (`ARCHITECTURE.md`, `DATABASE_SCHEMA.md`, `DEVICE_INTEGRATION.md`):** Added `active_child_id` to `enforcement_state`, union-of-restrictions policy at Profile Picker/boot, and profile-switch lock during an `ACTIVE` gaming session.
- **Crash / Power-Loss Ledger Reconciliation (`ARCHITECTURE.md`, `API_SPECIFICATION.md`, `TEST_PLAN.md`):** Specified `reconcilePendingSessions()` on launch/resume to settle sessions interrupted by battery drain or process death without leaving stuck pending balances.
- **iOS Clock-Tamper Hardening (`DEVICE_INTEGRATION.md`):** Paired `DeviceActivitySchedule` (wall-clock end) with `DeviceActivityEvent` (`threshold` foreground usage minutes) so rolling back the iOS clock cannot extend an active session.
- **Hardware-Keystore PIN Pepper (`SECURITY.md`, `DATABASE_SCHEMA.md`):** Bound Parent PIN KDF with an HMAC pepper stored in iOS Keychain / Android Keystore to prevent offline GPU brute-forcing of a 6-digit PIN if `skillquest.db` were extracted. Removed stale v1.1 backend `.data/skillquest.db` note from `SECURITY.md`.
- **Completeness & KMP-Swift Interop (`ARCHITECTURE.md`, `API_SPECIFICATION.md`, `IMPLEMENTATION_PLAN.md`):** Added missing `MissionUseCases` and `EnforcementUseCases` to `Authority` and Part A API table; specified Touchlab SKIE for Swift `async throws` / exhaustive enum bridging and GitHub Actions `macos-latest` CI for iOS compilation from a Windows host.

---

## [0.2.0-phase0a] — 2026-12-12

### Changed (native iOS + Android pivot, after architecture review)
- Product is now designed primarily for iOS and Android as **separate native apps** (SwiftUI, Jetpack Compose) sharing a **Kotlin Multiplatform domain core** (ADR-002).
- Storage: all MVP data is stored on the device in one SQLite file (`skillquest.db`, SQLDelight), replacing the server-side local SQLite/PostgreSQL design (ADR-001 rev 2). Every use case goes through an `Authority` interface so a future remote authority can be added (ADR-005).
- Single-device family mode with PIN-protected Parent Mode (ADR-003); Android enforcement in two honestly labelled tiers (ADR-004); rewards-before-enforcement rule (ADR-006); revocation settlement rule (ADR-007); web dashboard/CMS deferred (ADR-008); Windows deferred (ADR-009).
- Resolved review findings B1–B4 and S1, S3–S7 (ARCHITECTURE §13): normalized join tables instead of arrays, `platform_settings`, `emergency_locks` as single source, `reward_price_tiers` as single price source, `skill_mastery_events`, `direction`/`available_after`/`pending_after` in the ledger, template versions in content packs, clock-tamper protection.
- Rewrote ARCHITECTURE, DATABASE_SCHEMA, DEVICE_INTEGRATION, TEST_PLAN, IMPLEMENTATION_PLAN and the RTM; added Part A (in-process use-case contract) to API_SPECIFICATION and §0 (on-device model) to SECURITY. Server designs retained as the future remote-authority target.
- Corrected an earlier overstatement: device feasibility is desk research only; prototype spikes are pending.

---

## [0.1.1-phase0a] — 2026-12-12

### Changed (ADR-001: Local-First Storage & Expandable External Integration Ports)
- Updated [ARCHITECTURE.md](./ARCHITECTURE.md), [DATABASE_SCHEMA.md](./DATABASE_SCHEMA.md), [IMPLEMENTATION_PLAN.md](./IMPLEMENTATION_PLAN.md), [SECURITY.md](./SECURITY.md), [TEST_PLAN.md](./TEST_PLAN.md), and [REQUIREMENTS_TRACEABILITY_MATRIX.md](./REQUIREMENTS_TRACEABILITY_MATRIX.md) per stakeholder direction for Iteration 1 MVP evaluation.
- Removed the external database/Redis/Docker dependency for Iteration 1 by introducing `INFRA_MODE=local` backed by backend-managed local embedded storage (`.data/skillquest.db` SQLite WAL + ACID transactions + `PRAGMA foreign_keys = ON` via Prisma, `.data/assets/` local storage, and in-process mutex/cache/job adapters) — keeping 100% of business logic, auth, and transactional token operations on the backend (never in browser `localStorage`).
- Established strict Hexagonal Ports & Adapters (`IPersistenceProvider`, `ICacheLockProvider`, `IJobQueueProvider`, `IAssetStorageProvider`, `INotificationProvider`, `IExternalGatewayClient`) so external PostgreSQL 16 (+ RLS), Redis 7/BullMQ, S3/R2, and future third-party HTTP integrations plug in via environment config (`INFRA_MODE=external`) with zero domain-logic refactoring.

---

## [0.1.0-phase0a] — 2026-12-12

### Added (Phase 0A — Architecture, Technical Design & Feasibility Foundation)
- Inspected repository (`Product_Requirements.md`) and audited local Windows development toolchain (`git 2.52.0`, `node v24.18.0`, `npm 11.9.0`; documented missing `docker`, `psql`, `redis-cli`, `dotnet`, Android SDK, and Xcode prerequisites).
- Created [ARCHITECTURE.md](./ARCHITECTURE.md) defining the NestJS 20-module modular monolith, Next.js PWA + age-adaptive design system, configuration-driven Phaser.js 4-template game engine, decoupled Skill Progression Engine, PlayControl redemption state machine, and Redis/BullMQ/S3/CDN topology.
- Created [DATABASE_SCHEMA.md](./DATABASE_SCHEMA.md) detailing all 43 PRD-mandated PostgreSQL tables plus 6 normalization support tables, UUID PKs, UTC timestamps, explicit `family_id` tenant isolation with PostgreSQL RLS defense-in-depth, and transactional `SELECT ... FOR UPDATE` token ledger invariants.
- Created [API_SPECIFICATION.md](./API_SPECIFICATION.md) specifying all `/api/v1` REST contracts, authentication/session models (Parent JWT + refresh rotation, Child profile sessions + Parent PIN unlock, Device Ed25519 signed requests), mandatory `Idempotency-Key` semantics, RFC 7807 error envelopes, and rate limits.
- Created [SECURITY.md](./SECURITY.md) establishing COPPA/US state privacy-by-design controls, RBAC+ABAC matrix, strict `CONTENT_ADMIN` PII isolation, anti-tamper game/token protections, device cryptographic pairing/key rotation, and log redaction.
- Created [DEVICE_INTEGRATION.md](./DEVICE_INTEGRATION.md) with OS-specific feasibility investigations for Apple (`FamilyControls`/`ManagedSettings`/`DeviceActivity` opaque token architecture & manual distribution entitlement), Android (Google Play AccessibilityService restrictions vs. managed `DevicePolicyManager` / `UsageStatsManager` + `VpnService`), Windows (Home vs. Pro AppLocker limitation & multi-layer `LocalSystem` Windows Service + ACL/IFEO + WFP + ETW design), browser entertainment isolation, per-OS application identifier matrix, and honest Platform Compatibility Matrix (all platforms initialized as `NOT SUPPORTED` until physical-hardware proof).
- Created [TEST_PLAN.md](./TEST_PLAN.md) defining CI quality gates, PostgreSQL transactional concurrency & idempotency tests, cross-family tenant isolation tests, Playwright E2E flows, and the 10-test physical-hardware PlayControl verification protocol (`HW-01`–`HW-10`).
- Created [IMPLEMENTATION_PLAN.md](./IMPLEMENTATION_PLAN.md) detailing Phases 0B through 5, milestone review gates, prerequisites, and risk register.
- Created [REQUIREMENTS_TRACEABILITY_MATRIX.md](./REQUIREMENTS_TRACEABILITY_MATRIX.md) mapping every PRD requirement (`REQ-01` through `REQ-30`) to phases, modules, and verification suites.
