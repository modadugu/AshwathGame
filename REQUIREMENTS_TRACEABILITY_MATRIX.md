# SkillQuest + PlayControl — Requirements Traceability Matrix

**Version:** 2.0 (Phase 0A, native iOS/Android with on-device storage)  
**Source of Truth:** [Product_Requirements.md](./Product_Requirements.md)  
**Policy:** No requirement is skipped silently. Every deviation cites an ADR (ARCHITECTURE.md §1).

**Status values:** `SPECIFIED` (designed, not built) · `DEVIATION` (changed or deferred by ADR; reason given) · `IN_PROGRESS` · `IMPLEMENTED` · `VERIFIED`. This matrix will be split into finer rows at Review Gate 1.

| ID | PRD | Requirement | Phase | Where | Verification | Status |
|---|---|---|---|---|---|---|
| REQ-01 | §1 | SkillQuest + PlayControl integrated product | 1–4 | Both apps + core | E2E + HW suites | SPECIFIED |
| REQ-02 | §1.2(7), §2 | Multiple children per family; parent and child roles | 0B–1 | `family` (`FamilyControlEngine`, `ParentModeScreens`) | `Phase0BFoundationTest` + `Phase1LearningMvpTest` | VERIFIED |
| REQ-02a | §1.2(8) | Multiple devices per family | 4 | Remote authority | Sync tests | DEVIATION (ADR-003: single device in MVP) |
| REQ-02b | §2.3–2.4 | Content admin and platform admin roles | 4 | Remote authority | — | DEVIATION (ADR-008) |
| REQ-03 | §2.2 | Child restrictions (no balance/policy/approval/app changes) | 0B–3 | Contexts in core (`ChildContext` vs `ParentContext`) | `Phase0BFoundationTest` + `Phase1LearningMvpTest.crossChildSessionIsolation...` | VERIFIED |
| REQ-04 | §3 | Three age segments with distinct UX; audio for ages 4–6 | 0B–1 | `DesignTokens.kt`, `GameTemplateRenderers.kt` (Android TTS), `IosGameTemplateRenderers.swift` (`AVSpeechSynthesizer`) | `DesignTokensThemeTest` + `Phase0BFoundationTest` + `Phase1LearningMvpTest` | VERIFIED |
| REQ-05 | §3 | Age group, grade, subject proficiency stored separately | 0B | `children`, `child_subject_proficiencies` (`SkillQuest.sq`) | `Phase0BFoundationTest.atomicChildCreation...` | VERIFIED |
| REQ-06 | §4.1–4.2 | Five-tab child app; home dashboard | 1 | `SkillQuestComposeApp.kt` (Home, Explore Worlds, My Progress, Rewards Store, My Profile) + `iosApp` parity | `Phase1LearningMvpTest` + `:androidApp:assembleDebug` | IMPLEMENTED & BUILD-VERIFIED |
| REQ-07 | §4.3 | Four worlds, ≥ 10–12 games, reusable templates | 1–2 | `GameSessionEngine`, `GameTemplateRenderers.kt`, `IosGameTemplateRenderers.swift`, `starter-v1/pack.json` (16 games across 4 templates) | `Phase1LearningMvpTest` + `:tools:content-validator:run` | VERIFIED (All 16 Games) |
| REQ-08 | §5.1–5.3 | Skill engine with configurable mastery weights and gates | 1–2 | `SkillProgressionEngine`, `platform_settings`, `skill_mastery_events` | `Phase2And3Test.fullMasteryEngine...` | VERIFIED |
| REQ-09 | §5.4 | Game level separate from skill mastery | 1 | `ChildProgressOverview`, `SkillProgressionEngine`, `GameSessionEngine` | `Phase1LearningMvpTest.gameLevelAndAcademicSkillMasteryAreIndependent...` | VERIFIED |
| REQ-10 | §5.5 | Adaptive difficulty, weak skills, revision, advancement gating | 1–2 | `SkillProgressionEngine` (`getAdaptiveRecommendations`, `canUnlockDependentSkill`) | `Phase1LearningMvpTest` + `Phase2And3Test` | VERIFIED |
| REQ-11 | §6 | Five courses; completion verified (not by viewing) before tokens | 2 | `CourseEngine`, `CourseAndSkillScreens.kt`, `IosCourseAndPlayControlViews.swift` | `Phase2And3Test.selfPacedCourses...` | VERIFIED |
| REQ-12 | §7.1–7.3 | Configurable earn rates; wallet; append-only ledger; transactional; idempotent; no client amounts; non-negative | 0B | `tokens` (`TokenLedgerEngine`, `DeterministicLedgerKeys`) | `Phase0BFoundationTest` (15x concurrent idempotency, 8x concurrent reserve double-spend block, mid-tx fault rollback, 1,000-op reconciliation) | VERIFIED |
| REQ-12a | §7 "server-authoritative" | Token engine on a server | 4 | Remote authority | Server tests | DEVIATION (ADR-001: device is authority in MVP; limitation in SECURITY §0.4) |
| REQ-13 | §7.4 | Per-app configurable pricing (15/20, 30/35, 60/65) & custom family rewards | 1, 3 | `RewardsAndRedemptionEngine` (`reward_price_tiers`) | `Phase1LearningMvpTest.rewardsStoreAdr006...` | VERIFIED (Catalog & Custom Rewards; App-Time Enforcement in Phase 3) |
| REQ-14 | §8.1–8.3 | Lock by default; app catalog with per-OS identifiers | 3 | `parentcontrol`, `controlled_applications` | Core §2.3 + HW-01 | SPECIFIED (iOS uses opaque tokens, not identifiers: OS constraint) |
| REQ-15 | §8.2, §11.3–11.4 | Schedules, limits, approval, adjust duration, bonus time, revoke, audit | 1, 3 | `PlayControlEngine`, `ParentModeScreens.kt`, `audit` | `Phase2And3Test.playControlRedemptionStateMachine...` | VERIFIED (Core & UI; Hardware HW-01…10 Pending) |
| REQ-16 | §8.4–8.5 | Atomic reservation, idempotency, session IDs, expiry, revoke, refund on failure, no overlap bypass | 3 | `PlayControlEngine`, `TokenLedgerEngine` | `Phase2And3Test.playControlRedemptionStateMachine...` | VERIFIED (Core; Hardware HW-03/04/10 Pending) |
| REQ-16a | §8.4–8.5 gap | Settlement on revoke & crash/power-loss reconciliation | 0B, 3 | `TokenLedgerEngine.calculateRevocationSettlement`, `LocalAuthority.reconcilePendingSessions` | `Phase0BFoundationTest` + `Phase2And3Test` | VERIFIED |
| REQ-17 | §8.6 | Emergency lock, persists offline, audited | 0B, 3 | `PlayControlEngine.activateEmergencyLockWithCascade` + Android/iOS Adapters | `Phase2And3Test` + `AndroidPlayControlAdapter` + `AppleScreenTimePlayControlAdapter`; HW-06/07 Pending | IMPLEMENTED (Core + Native Adapters; Hardware Pending) |
| REQ-18 | §9.1, §9.6 | Common adapter; feasibility; compatibility matrix; honest status; no simulated locks | 0A, 0B, 3 | `DeviceControlAdapter`, `AndroidPlayControlAdapter`, `AppleScreenTimePlayControlAdapter`, `DEVICE_INTEGRATION.md` | Real OS permission checks + `hardwareVerified=false` until HW-01…10 | VERIFIED (Honest Status Enforced) |
| REQ-19 | §9.2 | Apple integration in Swift & Family Controls distribution entitlement | 1, 3 | `docs/APPLE_FAMILY_CONTROLS_ENTITLEMENT_REQUEST.md`, `iosApp/` (App + 3 Screen Time Extensions + `project.yml`) | `macos-latest` CI + HW-01…10 on physical iPhone/iPad | IMPLEMENTED (Uncompiled on Windows; Needs Mac + Hardware) |
| REQ-20 | §9.3 | Android integration in Kotlin; no unrestricted Accessibility | 3–4 | `PlayControlAndroidEnforcement.kt` (Tier A `UsageStatsManager`+Overlay & Tier B Device Owner) | `:androidApp:assembleDebug`; HW-01…10 on physical Android | IMPLEMENTED (APK Built; Hardware HW-01…10 Pending) |
| REQ-21 | §9.4 | Windows companion | 5+ | — | — | DEVIATION (ADR-009) |
| REQ-22 | §9.5 | Web domains handled separately from apps | 3 | `controlled_app_domains` | HW-09 | SPECIFIED |
| REQ-23 | §10 | CMS, publishing lifecycle, weekly releases without app release | 2 (local packs + rollback), 4 (remote) | `ContentPackInstaller.rollbackPack`, `ParentModeScreens.kt` | `Phase2And3Test.contentPackVersioningAndRollback...` | DEVIATION (ADR-008: Local Pack Rollback Verified; Remote OTA in Phase 4) |
| REQ-24 | §11 | Parent dashboard | 1–3 | `ParentModeScreens.kt` (Overview, Children & Separate Skill Progress, Rewards & Approvals, Audit Log) | `Phase1LearningMvpTest` + `:androidApp:assembleDebug` | IMPLEMENTED (Phase 1 Scope; PlayControl Schedules/Sessions in Phase 3; Web deferred ADR-008) |
| REQ-25 | §12 | Admin dashboard with RBAC; content admins without child PII | 4 | Remote authority | — | DEVIATION (ADR-008) |
| REQ-26 | §13 | Modular monolith, Next.js, Phaser, NestJS, PostgreSQL, Prisma, Redis, S3 | 4 | — | — | DEVIATION (ADR-001, ADR-002, ADR-005) |
| REQ-26a | §14 | Normalized tables, UUID, timestamps, indexes, FKs, migrations, synthetic seeds, ownership boundaries | 0B | `SkillQuest.sq`, `1.db` baseline schema | `verifyCommonMainSkillQuestDatabaseMigration` + `schemaFamilyIsolationLint` | VERIFIED |
| REQ-27 | §15 | Versioned REST API | 4 | API_SPECIFICATION Part B | — | DEVIATION (Part A in-process contract in MVP) |
| REQ-28 | §16 | Child privacy and security | 0B–5 | SECURITY §0 (MVP), §1–6 (server) | Security tests | SPECIFIED (VPC, account deletion via server, key rotation: deferred) |
| REQ-29 | §17–18 | Performance, accessibility, compatibility, privacy-preserving analytics, weekly summaries | 1–5 | Both apps | a11y + perf tests | SPECIFIED (analytics deferred; no data leaves device in MVP) |
| REQ-30 | §19 Phase 5 | Subscriptions, payments, monitoring, compliance, production | 5 | — | — | SPECIFIED |
| REQ-31 | §19 | Phase order | All | IMPLEMENTATION_PLAN | Gate reviews | DEVIATION (reordered per ADRs) |
