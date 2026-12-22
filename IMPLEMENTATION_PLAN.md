# SkillQuest + PlayControl — Implementation Plan

**Version:** 2.0 (Phase 0A, native iOS/Android with on-device storage)  
**Source of Truth:** [Product_Requirements.md](./Product_Requirements.md) §19, §21, §22

---

## 1. How Phases Work

Each phase ends with a review gate. A phase is complete when:
1. Its features work end to end with no placeholder buttons.
2. Automated tests pass (TEST_PLAN.md gates).
3. Docs and the traceability matrix are updated.
4. A completion report (PRD §21.6) is reviewed and approved.

**Phase order differs from PRD §19** because of ADR-001…ADR-009: device enforcement on iOS/Android is pulled ahead of the server, and the web dashboard, admin CMS and multi-device sync move to the remote-authority phase. This reordering is recorded in the RTM.

---

## 2. Prerequisites

| Item | Needed for | Status | Action |
|---|---|---|---|
| JDK 17+, Android SDK (Android Studio), Gradle wrapper | Core tests, Android app | Not installed | You install Android Studio, or approve me installing tools (needs network) |
| Android emulator + at least one physical Android phone | UI tests; HW tests | Unknown | |
| **Mac with Xcode** (or GitHub Actions `macos-latest` CI + physical device) | Any iOS build, KMP iOS XCFramework (with Touchlab SKIE), FamilyControls | **Not available locally on this PC** | Use GitHub Actions `macos-latest` CI for automated iOS builds & Simulator `XCTest`s; arrange local/borrowed/cloud Mac + physical iPhone/iPad for Screen Time signing & HW tests |
| Apple Developer Program (Account Holder) | Device signing; Family Controls distribution request | Unknown | File the entitlement request during Phase 1 |
| iPhone/iPad + child Apple Account in Family Sharing | iOS HW tests | Unknown | |
| Google Play Console account | Tier A policy review (before publishing only) | Unknown | Phase 3 |

---

## 3. Phases

### Phase 0B — Foundation (after Review Gate 0A)
- Gradle multi-module project: `:shared` (KMP: android, iosArm64, iosSimulatorArm64, jvm for tests), `:androidApp`; `iosApp/` Xcode project skeleton (written here, compiled on a Mac).
- Core skeleton: `Authority` interface, `LocalAuthority`, ports, contexts (`ChildContext`/`ParentContext`), `DomainError`.
- SQLDelight schema v1 (DATABASE_SCHEMA v2) + migration verification.
- **Token ledger + wallet fully implemented with the critical tests** (TEST_PLAN §2.1): built first because everything depends on it.
- Family setup, parent PIN, child creation with lock-by-default policy (same transaction), profile picker.
- Content pack JSON Schemas + validator + one sample pack.
- Design tokens (colors, type, spacing, radii per age theme) defined once and generated for Compose and SwiftUI.
- Android app shell: profile picker, Parent Mode PIN, empty-state tabs that say "Coming in Phase 1" only where a screen is genuinely not built (no fake buttons).
- **Review Gate 0B:** tests green on this PC; Android shell demo on emulator.

### Phase 1 — Learning MVP (Android first, iOS parity when a Mac is available)
- Four template renderers (Compose; SwiftUI written in parallel).
- 12 games across the four worlds via content packs (all 16 by end of Phase 2).
- Games use case end to end: start, per-question check, complete, XP, skill progress, EARN.
- Skill progression (initial): attempts, accuracy, challenge types, recommendations.
- Wallet and transactions screens; Rewards Store with parent-defined custom rewards (ADR-006); app-time rewards visible as `NOT_CONNECTED`.
- Parent Mode: overview, children, progress, rewards and pricing, approvals for custom rewards, token adjustments, audit log.
- Daily missions and achievements (basic).
- File the Apple Family Controls distribution entitlement request.
- **Review Gate 1:** demo on Android device/emulator (and iOS if a Mac is available).

### Phase 2 — Learning depth
- Five self-paced courses with lessons, practice, assessments, certificates.
- Full mastery engine: configurable weights, gates, retention assessments, mastery events, advancement blocking.
- Weekly missions, weekly challenge, seasonal event support.
- Content pack versioning, activation and rollback in a Parent/debug menu; remaining 4 games.
- Local notifications (mission resets, retention due, weekly summary screen).
- **Review Gate 2.**

### Phase 3 — PlayControl on device
- Controlled apps, schedules, daily/weekly limits, approval queue, active session view, emergency lock (core + both apps).
- Redemption state machine, settlement (ADR-007), clock-tamper protection.
- **Android Tier A** adapter + guided permission setup + health checks; spike first.
- **iOS** adapter + 3 extensions + FamilyActivityPicker binding; spike first (needs Mac + device).
- HW-01…HW-10 on physical devices; matrix updated only on pass.
- Decide remote-authority backend technology (ADR-005).
- **Review Gate 3:** hardware demonstration.

### Phase 4 — Android Tier B + remote authority
- **Android Tier B** (Device Owner) adapter, QR provisioning, hardening restrictions; HW tests.
- Remote authority backend (per ADR-005 decision), accounts, `RemoteAuthority` + sync, multi-device families, remote parent approval from the parent's phone.
- Signed remote content packs (weekly content without app release, PRD §1.2 item 6).
- Web parent dashboard and admin CMS.
- **Review Gate 4.**

### Phase 5 — Commercial readiness
- Subscriptions (App Store / Google Play billing), verifiable parental consent, COPPA and state privacy review, security testing, analytics with privacy safeguards, monitoring, store submissions.
- Windows companion (ADR-009) re-evaluated here.
- **Review Gate 5.**

---

## 4. Risks

| Risk | Severity | Mitigation |
|---|---|---|
| No Mac available → iOS blocked | High | Decide at Gate 0A; Android-first keeps progress; iOS code kept compilable-by-design and reviewed when a Mac exists |
| Apple entitlement delay | High | File in Phase 1 |
| On-device authority can be tampered with on rooted/jailbroken devices | Medium | Documented; synthetic data only; remote authority in Phase 4 |
| Android Tier A bypassable | Medium | Honest labelling; Tier B option; HW-09 documents results |
| Google Play policy for Tier A / Tier B | Medium | Confirm before publishing; sideload path for Tier B |
| KMP adds iOS build complexity | Medium | Keep core API small and Swift-friendly; spike in Phase 0B on a Mac as soon as possible |
| Clock tampering | Medium | Monotonic timing + high-water mark + Tier B restriction |
| Content updates need an app release until Phase 4 | Low (MVP) | Documented deviation from PRD §1.2 item 6 |
