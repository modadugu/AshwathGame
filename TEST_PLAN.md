# SkillQuest + PlayControl — Test Plan

**Version:** 2.0 (Phase 0A, native iOS/Android with on-device storage)  
**Source of Truth:** [Product_Requirements.md](./Product_Requirements.md) §16, §17, §20, §21

---

## 1. Principles and Gates

A feature is not complete because a screen renders (PRD §20). Each phase passes these gates before review:

| Gate | Tooling | Where it runs |
|---|---|---|
| Core compiles for JVM, Android and iOS targets | Gradle (`:shared`) | JVM/Android: this PC once JDK + SDK are installed. iOS target: Mac only. |
| Core unit + integration tests 100% pass; ≥ 90% line coverage on `tokens`, `redemption`, `parentcontrol`, `skills`, `courses` | `kotlin.test` in `commonTest`, executed on JVM with a real SQLite driver (`JdbcSqliteDriver`) | This PC |
| Schema migrations verified | SQLDelight `verifyMigrations` | This PC |
| Content packs valid | `tools/content-validator` (JSON Schema + template version + reward caps + answer-key presence) | This PC / CI |
| Android UI and instrumentation tests | Compose UI tests, Espresso, `androidTest` on emulator + device | This PC (emulator) |
| iOS UI tests | XCTest / XCUITest | Mac only |
| Static checks | ktlint/detekt, SwiftLint, Android Lint | Both |
| No network in MVP | Test that fails if any HTTP request is attempted | Both |
| Accessibility | Compose semantics checks, Android Accessibility Scanner, Xcode Accessibility Inspector | Both |

Critical engines are tested with a **real SQLite database**, never mocked repositories.

---

## 2. Core Tests (shared, run on JVM)

### 2.1 Token ledger (critical)
1. **Duplicate reward:** call `completeGame(sessionId)` 10 times (including concurrently from coroutines) → exactly one EARN row; balance increases once.
2. **Deterministic keys:** lesson, course assessment, mastery and mission rewards can each be earned only once per defined period.
3. **No negative balance:** wallet 40; five concurrent 35-token requests → exactly one succeeds; available 5, pending 35.
4. **Atomicity:** inject a failure after the ledger insert → wallet, ledger and audit all unchanged.
5. **Reconciliation:** 1,000 random operations (EARN/RESERVE/REDEEM/REFUND/ADJUST) → invariants in DATABASE_SCHEMA §4 hold after every step.
6. **No caller amounts:** no child use case signature accepts amount/score/passed (compile-time check + API review test listing public signatures).

### 2.2 Redemption and settlement
1. Each state transition in ARCHITECTURE §8.2, including illegal transitions → `Conflict`.
2. Settlement table (ADR-007): revoke at 0, 7, 15, 16, 29, 45 minutes against tiers 15/30/60 → expected REDEEM/REFUND amounts.
3. Adapter returns failure on `authorizeSession` → `FAILED_REFUNDED`, full refund, audit row.
4. Grant window expiry → refund.
5. Tier change on approval → reservation adjusted in one transaction; insufficient tokens → rejected with no change.
6. **Overlapping limits:** daily limit 60; three 30-minute requests in quick succession → third fails with `DailyLimitExceeded`; same for weekly.
7. Emergency lock: active session revoked and settled, pending/approved refunded, new requests blocked, lift requires fresh PIN.
8. ADR-006: `APP_TIME` rewards are unavailable (`NOT_CONNECTED`) when enforcement status is not `ACTIVE`; custom rewards still work.
9. **Crash / power-loss reconciliation (`reconcilePendingSessions`):** simulate app death mid-session with and without an extension `RELOCK_APPLIED` record past `scheduled_end_at` → shields re-applied first, ledger settled deterministically without leaving stuck `pending_balance`, `RECONCILED_AFTER_CRASH` audited.
10. **`processed_operations` idempotency:** replay `approve`, `reject`, `cancel`, `startSession`, `revokeSession`, and `activateEmergencyLock` with identical `operationId` → cached result returned once; replay same `operationId` with mutated arguments → `Conflict`.
11. **Shared-device multi-child guard:** while Child A has an `ACTIVE` session, `selectChild(childB)` is rejected (`Conflict`), and exiting to Profile Picker without ending the session keeps policy ownership bound until session ends or Parent Mode revokes it.

### 2.3 Parental policy
1. New child gets lock-by-default + approval-required policy in the same transaction (failure leaves no child).
2. Schedules in the family timezone: weekday/weekend, midnight crossing, DST change days.
3. Clock tamper: wall clock moved back 11 minutes → earning and redemption paused, parent warning; moved back 5 minutes → no pause.

### 2.4 Learning
1. Mastery score with default weights (50/20/20/10) and with changed `platform_settings`; records store `settings_version`.
2. Gates: assessment < 80, fewer than 2 challenge types, or missing retention pass → not mastered; advancement blocked.
3. Independence: any amount of game XP never changes mastery status.
4. Recommendations prioritize weak skills (< 70%) and due retention assessments.
5. Courses: viewing content alone never completes a lesson; course completes only with all lessons + passing assessment; tokens paid once.

### 2.5 Access control (role separation on device)
1. Every parent-only use case rejects a `ChildContext` (compile-time) and an expired `ParentContext` (runtime).
2. A child context cannot read another child's wallet, history or progress.
3. PIN lockout after 5 failures; lockout survives app restart.
4. Schema lint: every query on a family-owned table filters by `family_id`; partial unique indexes on `controlled_applications` prevent duplicate `ios_token_sha256` rows on iOS (`NULL` `platform_identifier`) as well as duplicate Android package names.

### 2.6 Content
1. Invalid packs rejected (unknown template, unsupported template version, reward above cap, missing answers, broken asset checksum).
2. Activate new version → games use it; rollback → previous version active; in-progress sessions finish on the version they started with.

---

## 3. App Tests

- **Android (Compose):** profile picker → child mode tabs → play each template → result screen shows core-computed tokens; Parent Mode PIN; reward request/approve/reject; enforcement status screen shows `NOT_CONNECTED` / `PERMISSIONS_MISSING` truthfully when permissions are absent.
- **iOS (XCUITest, Mac):** same journeys; Screen Time authorization screens tested on device.
- **No fake controls:** a UI test walks every button in each screen and asserts it either performs a real use case or is not present.
- **Age themes:** snapshot tests for Explorer/Adventurer/Champion; minimum touch target 64 pt for Explorer.

---

## 4. Hardware Enforcement Verification (per platform and tier)

A platform/tier moves from `NOT SUPPORTED` to `SUPPORTED` only after all tests pass on a **physical device**, with screen recordings stored as evidence.

| ID | Test | Pass criterion |
|---|---|---|
| HW-01 | Lock by default | After setup, controlled apps cannot be used without a session |
| HW-02 | Isolation | Unlocking app A leaves app B locked |
| HW-03 | Session unlock | Approved session → app usable within 5 s of Start |
| HW-04 | Automatic relock | App locked again at session end with SkillQuest closed (iOS: ≥ 15-minute session) |
| HW-05 | Revoke | Parent revoke → relock within 5 s; settlement correct |
| HW-06 | Emergency lock | All sessions end; new requests blocked |
| HW-07 | Offline + reboot | Airplane mode + reboot → controlled apps still locked |
| HW-08 | Offline expiry | Session started then airplane mode → still relocks on time |
| HW-09 | Bypass attempts | Clock change, uninstall/reinstall, force stop, web version, split screen/PiP (Android), second user/account; each result documented; critical bypasses closed or disclosed in-app |
| HW-10 | Failed unlock | Permission revoked before Start → request refunded, status shows the problem |

Devices: at least one iPhone or iPad (iOS 16+, child Apple Account in Family Sharing); one Android phone from Samsung or Xiaomi (aggressive battery management) and one Pixel for Tier A; one factory-resettable Android device for Tier B.

---

## 5. Later (remote authority / Phase 5)
Server concurrency and tenant isolation tests from v1 (real PostgreSQL), sync conflict tests, security penetration test, COPPA review, performance targets (app cold start < 2 s on mid-range devices; dashboard data < 3 s).
