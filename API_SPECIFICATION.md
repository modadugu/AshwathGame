# SkillQuest + PlayControl — API Specification

**Version:** 2.0 (Phase 0A, native iOS/Android with on-device authority)

This document has two parts:
- **Part A (MVP): the in-process use-case contract** of the KMP domain core. Both apps call it; `LocalAuthority` implements it on the device.
- **Part B (future): the REST contract** of the remote authority (ADR-005). It is kept from v1 so that `RemoteAuthority` can implement Part A by calling Part B. Part B is **not built in the MVP**.

---

# Part A — Domain Use-Case Contract (MVP)

## A.1 Conventions
- All use cases are `suspend` functions returning sealed outcomes (`DomainResult<T>` / typed `@Throws(DomainException::class)` bridged via **Touchlab SKIE** so Swift consumes idiomatic `async throws` and exhaustive `DomainError` enums).
- **Contexts enforce roles:** `ChildContext(familyId, childId)` is created when a child profile is selected. `ParentContext(familyId, parentId)` is created only by `verifyParentPin`, expires after 5 minutes of inactivity, and is required by every parent-only use case. A use case that receives the wrong context does not compile.
- **Idempotency:** reward-producing calls derive deterministic keys (DATABASE_SCHEMA §4). UI-initiated mutations (request, approve, reject, cancel, start, revoke, emergency lock) take a client-generated `operationId` (UUID) so a double tap is applied once.
- **No caller-supplied amounts:** no use case accepts a token amount, score, or pass/fail flag from the UI. The only exception is `adjustTokens` (parent, audited).
- **Errors** (sealed `DomainError`, mapped to RFC 7807 in Part B): `NotFound`, `Forbidden`, `Validation(field, reason)`, `InsufficientTokens(available, required)`, `DailyLimitExceeded`, `WeeklyLimitExceeded`, `OutsideSchedule`, `EmergencyLockActive`, `EnforcementNotConnected(status)`, `EnforcementFailed(detail)`, `ClockTamperSuspected`, `PinLocked(until)`, `Conflict`.
- Lists are paged with `PageRequest(cursor, limit ≤ 100)`.

## A.2 Use cases

| Area | Use case | Context | Notes |
|---|---|---|---|
| Family | `setupFamily(name, timezone, parentName, pin)` | none (first run only) | Creates family, parent, platform settings |
| | `verifyParentPin(pin) → ParentContext` | none | 5 failures → 15 min lockout |
| | `changeParentPin(old, new)` | Parent | Audited |
| | `createChild(name, birthYear, ageGroup, grade, subjects, proficiencies)` | Parent | Creates profile, wallet (0) and lock-by-default policy in **one transaction** |
| | `updateChild(...)`, `archiveChild(id)`, `listChildren()` | Parent | |
| | `selectChild(childId) → ChildContext` | none (profile picker) | |
| | `updateAvatar(preset)`, `setAudioInstructions(on)` | Child | Only these child-editable fields |
| Games | `listGames(worldId?)` | Child | Only active, compatible versions for the child's age group and allowed subjects |
| | `startGame(gameId) → GameSessionView` | Child | Returns questions **without** answers to the UI layer |
| | `submitAnswer(sessionId, position, answer) → AnswerFeedback` | Child | Per-question checking (instant feedback for ages 4–6) |
| | `completeGame(sessionId) → GameResult` | Child | Scores, XP, skill progress, mission progress, EARN, all in one transaction; idempotent per session |
| | `gameHistory(childId, page)` | Child (own) / Parent | |
| Learning | `listSubjectsAndWorlds()` | any | |
| | `skillTree(childId)`, `progress(childId)`, `recommendations(childId)` | Child (own) / Parent | Game level and skill mastery returned as separate fields |
| | `startAssessment(skillLevelId)`, `submitAssessment(attemptId, answers)` | Child | Includes retention assessments |
| Courses | `listCourses()`, `courseDetail(id)`, `enroll(courseId)` | Child | |
| | `submitLessonPractice(lessonId, answers) → LessonResult` | Child | Viewing alone never completes a lesson |
| | `submitCourseAssessment(courseId, answers) → CourseResult` | Child | Requires all lessons complete; issues certificate + tokens |
| Missions | `listMissions(childId)` | Child (own) / Parent | Daily, weekly, seasonal, and parent-assigned missions with progress |
| | `claimMissionReward(missionId, periodKey)` | Child | Deterministic key `EARN:MISSION:<childId>:<missionId>:<periodKey>` |
| | `assignParentMission(childId, spec, operationId)` | Parent | Creates `PARENT_ASSIGNED` mission within platform reward caps |
| | `listAchievements(childId)` | Child (own) / Parent | Earned and locked badges |
| Wallet | `wallet(childId)`, `transactions(childId, page)` | Child (own) / Parent | |
| | `adjustTokens(childId, direction, amount, note)` | Parent | `ADMIN_ADJUSTMENT`, audited |
| Rewards | `listRewards(childId) → [RewardView]` | Child | Each tier shows cost, affordability, remaining limits and **availability** (`AVAILABLE`, `NOT_CONNECTED`, `OUTSIDE_SCHEDULE`, `LIMIT_REACHED`, `EMERGENCY_LOCK`) |
| | `createReward`, `updateReward`, `setPriceTiers`, `deactivateReward` | Parent | |
| Redemption | `requestRedemption(rewardId, tierId, operationId)` | Child | Checks lock, schedule, limits (incl. in-flight), enforcement status (APP_TIME), then RESERVE |
| | `approve(requestId, tierId?, operationId)`, `reject(requestId, reason, operationId)` | Parent | Tier change adjusts reservation atomically |
| | `cancel(requestId, operationId)` | Child (own, pending only) / Parent | REFUND |
| | `startSession(requestId, operationId)` | Child | Calls `authorizeSession` on the adapter; ACTIVE only after success, else FAILED_REFUNDED |
| | `revokeSession(sessionId, operationId)` | Parent | Relock + settlement (ADR-007) |
| | `markFulfilled(requestId)` | Parent | Custom rewards only: REDEEM |
| | `listRedemptions(filter, page)` | Child (own) / Parent | |
| Parent controls | `getPolicy(childId)`, `updatePolicy(childId, changes)` | Parent | Bumps `policy_version`, re-syncs adapter, audited |
| | `setSchedules(childId, windows)` | Parent | |
| | `addControlledApp(childId, selection)`, `removeControlledApp(id)` | Parent | iOS: opaque token from picker; Android: installed package |
| | `activateEmergencyLock(scope, childId?, reason, operationId)` | Parent | Revokes active sessions, refunds unstarted ones, shields all, blocks new requests |
| | `liftEmergencyLock(lockId)` | Parent | Requires fresh PIN |
| | `usage(childId, range)` | Parent | |
| Enforcement | `enforcementStatus()`, `beginEnforcementSetup()`, `runHealthCheck()` | Parent | Reflects real OS state |
| Content | `installedPacks()`, `activatePack(packId)`, `rollbackPack(packKey)` | Parent (debug/admin menu in MVP) | Validates schema, template versions, checksums |
| Audit | `auditLog(filter, page)` | Parent | |
| Maintenance | `reconcilePendingSessions()` | System (auto on launch/resume) | Imports iOS App Group / Android service relock events and settles any expired or crash-interrupted sessions before queries run |
| | `verifyLedger(childId)` | Parent (debug) | Reconciliation invariant check |

---

# Part B — Future Remote Authority REST Contract (deferred, ADR-005)

The remainder of this document is the v1 REST design. It will be implemented when the remote authority is built. Device-related endpoints will be revised at that time for the single-app model (the child's device runs SkillQuest itself, so remote dispatch becomes "start on device").

**Version:** 1.0 (Phase 0 Foundation)  
**Base URL:** `/api/v1`  
**Protocol:** HTTPS (TLS 1.3), JSON (`application/json`), UTF-8  
**OpenAPI:** Auto-generated via NestJS `@nestjs/swagger` at `/api/docs` (disabled in production or restricted to authenticated admins)  
**Source of Truth:** [Product_Requirements.md](./Product_Requirements.md) (§15)  

---

## 1. Global API Conventions

### 1.1 Authentication & Session Tokens
| Principal | Mechanism | Transport | Lifetime |
|---|---|---|---|
| **Parent / Admin** | Short-lived JWT Access Token + Rotating Opaque Refresh Token | `Authorization: Bearer <jwt>` (or `HttpOnly; Secure; SameSite=Lax` cookie pair for web) | Access: 15 min; Refresh: 14 days (rotated on use; family-revoked on reuse detection) |
| **Child Session** | Parent-issued or Child-PIN-switched Child-Scoped JWT (`role=CHILD`, `familyId`, `childId`, `ageGroup`) | `HttpOnly; Secure; SameSite=Lax` cookie / Bearer | 60 min idle / 8 hr absolute; switching back to Parent mode requires Parent PIN or password |
| **Native Companion Device** | Ed25519 Signed Request (`X-Device-Id`, `X-Device-Timestamp`, `X-Device-Nonce`, `X-Device-Signature`) over TLS 1.3 | Custom cryptographic auth headers | Replay window: ±60s + Redis nonce deduplication; supports zero-downtime key rotation |

### 1.2 Idempotency
All state-mutating endpoints with financial, reward, or device-command side effects (`POST /games/:id/complete`, `POST /lessons/:id/complete`, `POST /courses/:id/assessments/submit`, `POST /redemptions`, `POST /redemptions/:id/approve`, `POST /devices/:id/sessions/authorize`, `POST /parent-controls/emergency-lock`) **require** an `Idempotency-Key: <uuid-v4>` header.
- Replays with the same `Idempotency-Key` and identical payload return the cached original response (`200`/`201`) with `Idempotency-Replayed: true`.
- Replays with the same `Idempotency-Key` and a *different* request payload return `409 Conflict`.

### 1.3 Pagination, Sorting & Filtering
Collection endpoints accept standard query parameters:
- `page` (default `1`), `limit` (default `20`, max `100`) or cursor-based `cursor` for append-only streams (`token_transactions`, `audit_logs`, `game-history`).
- Standard paginated envelope:
```json
{
  "data": [],
  "meta": {
    "page": 1,
    "limit": 20,
    "total": 142,
    "hasNext": true,
    "nextCursor": "opaque_cursor_if_applicable"
  }
}
```

### 1.4 Error Envelope (RFC 7807 Problem Details)
```json
{
  "type": "https://skillquest.app/errors/insufficient-tokens",
  "title": "Insufficient Token Balance",
  "status": 422,
  "detail": "Child wallet has 15 available tokens; requested 30-minute Roblox session costs 35 tokens.",
  "instance": "/api/v1/redemptions",
  "requestId": "req_01J...",
  "code": "TOKEN_INSUFFICIENT_BALANCE",
  "errors": []
}
```

### 1.5 Security & Server-Authoritative Input Rules
- Strict DTO whitelisting (`whitelist: true, forbidNonWhitelisted: true`) on all endpoints.
- Any attempt by a Child client to supply `tokensAwarded`, `score`, `passed`, `approved`, or another `familyId`/`childId` is rejected (`400`/`403`) and logged.

---

## 2. Endpoint Specifications

### 2.1 Authentication (`/api/v1/auth`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `POST /auth/register` | Public | Register a new Parent + Family account. Requires email, strong password, family display name, timezone, and COPPA consent acknowledgment initiation. Returns parent session + `consentStatus: PENDING`. |
| `POST /auth/login` | Public | Authenticate Parent or Admin with email + password (plus TOTP MFA for Admins / opt-in Parents). Rate-limited per IP + account. |
| `POST /auth/logout` | Authenticated | Revokes current `auth_sessions` refresh token and clears cookies. |
| `POST /auth/refresh` | Authenticated (Refresh) | Rotates refresh token; detects reuse and revokes token family. |
| `POST /auth/child-sessions` `[Support]` | `PARENT` | Starts a scoped `CHILD` session for a child belonging to the parent's `familyId` (for shared tablet/browser handoff). |
| `POST /auth/parent-unlock` `[Support]` | `CHILD` | Transitions a shared device from Child mode back to Parent mode using verified Parent PIN or password. |

---

### 2.2 Family & Children (`/api/v1/families`, `/api/v1/children`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `GET /families/me` | `PARENT`, `CHILD` (minimal safe fields) | Returns family profile, timezone, consent status, emergency lock state, and (for Parents) memberships & summary counters. |
| `POST /children` | `PARENT` | Creates a child profile (`displayName`, `birthYear`, `ageGroup`, `gradeLevel`, optional initial subject proficiencies). Atomically initializes: (a) `child_profiles`, (b) `wallets` (balance `0`), and (c) strict lock-by-default `parental_policies` (`lock_by_default = true`, `require_parent_approval = true`). |
| `GET /children` | `PARENT` | Lists all active children in the authenticated parent's family with game level, wallet balance, active session flag, and weekly learning summary. |
| `GET /children/:id` | `PARENT`, `CHILD` (own `:id` only) | Returns child profile, avatar config, game level/XP, subject proficiencies, and learning goals. Enforces `child.familyId === actor.familyId`. |
| `PATCH /children/:id` | `PARENT` (all fields), `CHILD` (avatar preset & audio toggle only) | Updates child configuration. Children cannot alter `ageGroup`, `gradeLevel`, `allowedSubjects`, or `emergencyLock`. |

---

### 2.3 Games (`/api/v1/games`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `GET /games` | `PARENT`, `CHILD` | Lists published games filtered by `worldSlug`, `ageGroup`, `subjectId`, `difficulty`, and `clientVersion` (resolving latest compatible `game_versions`). |
| `GET /games/:id` | `PARENT`, `CHILD` | Returns game metadata, active compatible version config, instructions, skill mapping, and reward preview (never exposes question bank answers). |
| `POST /games/:id/start` | `CHILD` | Creates a server-tracked `game_sessions` row with `sessionNonce`, selects server-side question subset for the child's skill/difficulty, and returns `{ sessionId, nonce, templateId, config, questions[] }` (answers stripped). |
| `POST /games/:id/complete` | `CHILD` | **Idempotent.** Accepts `{ sessionId, nonce, durationSeconds, hintsUsed, retriesCount, answers[] }`. Server verifies session ownership, computes score & accuracy, updates `child_skill_progress` & `game_xp`, evaluates missions/achievements, and atomically posts `EARN` tokens to `token_transactions`. |
| `GET /children/:id/game-history` | `PARENT`, `CHILD` (own `:id` only) | Paginated history of `game_results` with accuracy, skill impacted, XP, and server-awarded tokens. |

---

### 2.4 Learning & Skill Progression (`/api/v1/subjects`, `/api/v1/children/:id/...`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `GET /subjects` | `PARENT`, `CHILD`, `CONTENT_ADMIN`, `PLATFORM_ADMIN` | Lists active subjects and their mapped adventure worlds (`Math Kingdom`, `Word Explorer`, `Science Galaxy`, `Logic Universe`). |
| `GET /children/:id/skills` | `PARENT`, `CHILD` (own `:id` only) | Returns full skill tree progress per subject: `masteryStatus`, `masteryScore`, component breakdown (accuracy, independence, retention, consistency), `currentSkillLevel`, and next unlockable skill. Distinct from `gameLevel`. |
| `GET /children/:id/progress` | `PARENT`, `CHILD` (own `:id` only) | Consolidated learning & game summary: weekly learning minutes, skills mastered, courses completed, streaks, weak skills requiring revision, and game level vs. academic skill levels clearly separated. |
| `GET /children/:id/recommendations` | `PARENT`, `CHILD` (own `:id` only) | Adaptive recommendations computed by `LearningModule`: prioritized weak-skill revision activities, due retention assessments, next eligible skill challenges, and active daily/weekly missions. |

---

### 2.5 Self-Paced Courses (`/api/v1/courses`, `/api/v1/lessons`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `GET /courses` | `PARENT`, `CHILD` | Lists published courses filtered by `ageGroup` and `subjectId` with enrollment/completion status for the child. |
| `GET /courses/:id` | `PARENT`, `CHILD` | Returns course syllabus, learning objectives, ordered lessons, completion criteria, and reward schedule. |
| `POST /courses/:id/enroll` | `CHILD`, `PARENT` (on behalf of child) | Creates `course_enrollments` record (idempotent if already enrolled). |
| `POST /lessons/:id/complete` | `CHILD` | **Idempotent.** Accepts lesson practice answers. Server grades practice against `required_practice_accuracy`—will **not** mark lesson complete merely for viewing content. Awards `COURSE_LESSON` tokens once verified. |
| `POST /courses/:id/assessments/submit` | `CHILD` | **Idempotent.** Requires all prerequisite lessons completed. Server grades assessment, verifies minimum passing score, issues `course_completions` certificate, awards `COURSE_ASSESSMENT` + completion bonus tokens, and updates `SkillProgressionModule`. |

---

### 2.6 Tokens, Wallet & Redemptions (`/api/v1/wallet`, `/api/v1/rewards`, `/api/v1/redemptions`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `GET /wallet` | `CHILD` (own wallet), `PARENT` (with `?childId=`) | Returns materialized wallet summary (`currentBalance`, `totalEarned`, `totalRedeemed`, `totalPending`, `lastTransactionAt`). |
| `GET /wallet/transactions` | `CHILD` (own), `PARENT` (with `?childId=`) | Cursor-paginated append-only ledger (`token_transactions`) with type, source activity, amount, `balanceAfter`, and timestamp. |
| `GET /rewards` | `CHILD`, `PARENT` | Lists active parent-approved rewards & entertainment time tiers with token cost, allowed durations, remaining daily/weekly allowance, and target device enforcement status (`ACTIVE_ENFORCED` vs `NOT_CONNECTED` / `NOT_SUPPORTED`). |
| `POST /redemptions` | `CHILD` | **Idempotent.** Accepts `{ rewardId, approvedApplicationId, targetDeviceId, durationMinutes }`. Server validates: (1) emergency lock not active, (2) app approved & within allowed schedule/day/duration bounds, (3) daily & weekly limits not exceeded (including pending/active sessions), (4) target device connected & supported (unless non-device custom family reward), (5) atomic `RESERVE` of tokens via DB lock. Creates `PENDING_APPROVAL` or `APPROVED` request. |
| `GET /redemptions` | `CHILD` (own), `PARENT` (family-wide, filterable by `childId`, `status`) | Lists redemption requests and active/historical sessions. |
| `POST /redemptions/:id/approve` | `PARENT` | **Idempotent.** Approves pending request (optionally adjusting `approvedDurationMinutes` within policy and adjusting reserved tokens atomically). Transitions to `DISPATCHING`, signs session lease, queues device `AUTHORIZE_SESSION` command, audits action. |
| `POST /redemptions/:id/reject` | `PARENT` | **Idempotent.** Rejects pending request with optional reason, atomically executes `REFUND` of reserved tokens, notifies child, audits action. |
| `POST /redemptions/:id/cancel` | `CHILD` (own `PENDING_APPROVAL` only), `PARENT` | **Idempotent.** Cancels unstarted request and atomically refunds reserved tokens. |

---

### 2.7 Parental Controls (`/api/v1/parent-controls`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `GET /parent-controls/policies` | `PARENT` | Lists `parental_policies`, `approved_applications`, `restricted_applications`, and `gaming_schedules` per child in family. |
| `POST /parent-controls/policies` | `PARENT` | Creates or initializes policy configuration for a child (enforcing lock-by-default invariants). |
| `PATCH /parent-controls/policies/:id` | `PARENT` | Updates limits, schedules, approved/restricted apps, per-app token costs, and approval requirement. Increments `policy_version`, queues `SYNC_POLICY` to child's devices, writes `audit_logs`. |
| `POST /parent-controls/emergency-lock` | `PARENT` | **Idempotent.** Accepts `{ scope: "FAMILY" | "CHILD", childId?, reason? }`. Immediately sets `emergency_lock_active = true`, revokes all `ACTIVE`/`DISPATCHING`/`APPROVED` sessions, refunds unstarted reservations, dispatches `EMERGENCY_LOCK` commands to all affected devices, writes `audit_logs`. |
| `POST /parent-controls/emergency-lock/release` `[Support]` | `PARENT` | Explicitly lifts emergency lock after parent re-verification; logs audit event. |
| `GET /parent-controls/usage` | `PARENT` | Returns daily/weekly gaming usage, session history, learning-vs-gaming ratios, and device enforcement telemetry per child. |

---

### 2.8 Devices (`/api/v1/devices`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `POST /devices/pairing-tokens` `[Support]` | `PARENT` | Generates a short-lived (10-minute), single-use cryptographic pairing code bound to `familyId` + `childId`. |
| `POST /devices/register` | `PARENT` (or Native Agent with single-use pairing token) | Registers a device (`deviceName`, `platform`, `osVersion`, `agentVersion`, Ed25519 `publicKeyPem`). Sets initial `enforcementStatus` strictly based on verified native capabilities (`NOT_CONNECTED` / `ENROLLED_PENDING_PERMISSIONS` — never `ACTIVE_ENFORCED` until hardware permission telemetry is verified). |
| `GET /devices` | `PARENT` | Lists family devices with honest `enforcementStatus`, `lastHeartbeatAt`, OS version, synced `policyVersion`, and active session summary. |
| `GET /devices/:id/status` | `PARENT`, `DEVICE` (own `:id`) | Detailed connectivity, permission health, active session, and pending command statuses. |
| `POST /devices/:id/sync` | `PARENT`, `DEVICE` (own `:id`) | Compiles and signs latest `device_policies` payload (Ed25519 signature for offline verification) and returns pending `device_commands`. |
| `POST /devices/:id/sessions/authorize` | `PARENT` (grant bonus time / manual unlock) or Internal Redemption Engine | Issues signed time-limited session lease (`leaseTokenJti`, `expiresAt`, target app/opaque token) and queues `AUTHORIZE_SESSION` command. Audited. |
| `POST /devices/:id/sessions/revoke` | `PARENT` | Revokes active session on device immediately, queues `REVOKE_SESSION`, updates `redemption_sessions`, writes `audit_logs`. |
| `POST /devices/:id/heartbeat` | `DEVICE` (Ed25519 signed) | Reports device liveness, OS permission state, local monotonic clock check, active/completed session telemetry, and command ACKs (`ACKNOWLEDGED` / `FAILED`). If an `AUTHORIZE_SESSION` ACK reports `FAILED`, backend triggers automatic token `REFUND`. |

---

### 2.9 Content Administration & Platform Admin (`/api/v1/admin`)

| Method & Path | Roles | Purpose & Validation |
|---|---|---|
| `POST /admin/games` | `CONTENT_ADMIN`, `PLATFORM_ADMIN` | Creates a game + initial `DRAFT` `game_versions` validated against strict Zod template schemas. |
| `PATCH /admin/games/:id` | `CONTENT_ADMIN`, `PLATFORM_ADMIN` | Updates metadata or creates/edits a draft game version; validates reward bounds against platform limits. |
| `POST /admin/courses` | `CONTENT_ADMIN`, `PLATFORM_ADMIN` | Creates a course with lessons, practice banks, assessments, and completion criteria. |
| `POST /admin/missions` | `CONTENT_ADMIN`, `PLATFORM_ADMIN` | Creates daily/weekly/seasonal missions with server-verifiable completion criteria. |
| `POST /admin/content/publish` | `CONTENT_ADMIN` (with `cms:publish`), `PLATFORM_ADMIN` | Transitions `APPROVED` content packages to `SCHEDULED` or `PUBLISHED`, creates `content_releases` record, invalidates CDN/Redis manifests, writes `audit_logs`. |
| `POST /admin/content/rollback` | `CONTENT_ADMIN` (with `cms:publish`), `PLATFORM_ADMIN` | Atomically restores previous active `game_versions` / `content_releases` pointer without rebuilding frontend, writes `audit_logs`. |
| `GET /admin/audit-logs` `[Support]` | `PLATFORM_ADMIN` | Read-only filterable audit stream (redacted of child PII). |
| `GET /admin/platform-config` / `PATCH /admin/platform-config` `[Support]` | `PLATFORM_ADMIN` | Manages token earning defaults, mastery weight thresholds, application catalog, and feature flags. |

---

## 3. Rate Limiting Policy (Redis Sliding Window)

| Endpoint Class | Limit | Scope |
|---|---|---|
| `POST /auth/login`, `/auth/register` | 10 req / 15 min | Per IP + per email hash |
| `POST /auth/parent-unlock` | 5 failed attempts → 15 min lockout | Per family + device session |
| `POST /games/:id/complete` | 30 req / min | Per childId |
| `POST /redemptions` | 10 req / 5 min | Per childId |
| `POST /devices/:id/heartbeat` | 12 req / min | Per deviceId |
| General authenticated read APIs | 120 req / min | Per user/session |
