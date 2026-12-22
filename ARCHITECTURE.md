# SkillQuest + PlayControl — System Architecture

**Version:** 2.0 (Phase 0A, revised for native iOS + Android with on-device storage)  
**Status:** Proposed for Review  
**Source of Truth:** [Product_Requirements.md](./Product_Requirements.md)  
**Supersedes:** v1.x (web/PWA + NestJS + PostgreSQL primary design). The server-side design is retained only as the future *remote authority* target (see §6 and API_SPECIFICATION.md Part B).

---

## 1. Decision Record (ADRs)

Each entry records a deviation from, or interpretation of, the PRD, as required by the rule "never skip requirements without documenting why".

| ADR | Decision | PRD impact | Status |
|---|---|---|---|
| **ADR-001 (rev 2)** | **MVP stores all data on the device** as a single SQLite database file in the app's private sandbox (SQLDelight). There is no backend, external database or network dependency for Iteration 1. SQLite is used rather than raw JSON files because token operations must be transactional (rule: "use transactional token operations"). | PRD §13 (NestJS/PostgreSQL/Redis) and §7 ("server-authoritative") are **deferred**. The device is the authority until the remote authority exists (ADR-005). | Accepted (stakeholder direction) |
| **ADR-002** | **Separate native apps**: SwiftUI (iOS/iPadOS) and Jetpack Compose (Android). Business logic lives once in a **Kotlin Multiplatform (KMP) shared domain core**, compiled to an Android library and an iOS XCFramework (with Touchlab SKIE). OS integrations (FamilyControls, DevicePolicyManager, etc.) are written in pure Swift / Kotlin. | Replaces PRD §13.1 Next.js/Phaser for the child and parent experience. Satisfies §9.2 (Swift) and §9.3 (Kotlin) and §21.3 ("avoid duplicated business logic"). | Accepted (stakeholder) |
| **ADR-003** | **Single-device family mode for the MVP.** One device hosts the family: several child profiles plus a PIN-protected Parent Mode. Parent approval, policy edits and emergency lock happen in Parent Mode on that device. | PRD §1.2 items 7–8 (multi-child: **met**; multi-device: **deferred** to remote authority). Remote parent approval from the parent's own phone is deferred. | Accepted (stakeholder) |
| **ADR-004** | **Android enforcement in two tiers**, each labelled honestly in the app: **Tier A, Standard** (Google Play install, `UsageStatsManager` + overlay; bypassable) and **Tier B, Dedicated Child Device** (Device Owner via QR provisioning; `setPackagesSuspended`; strongest). | PRD §9.3. | Accepted (stakeholder) |
| **ADR-005** | **Future remote authority.** Every use case goes through an `Authority` interface. MVP binds `LocalAuthority` (on-device). Later a `RemoteAuthority` (REST client) plus sync is bound, and the backend becomes authoritative. Backend technology is **open**: Kotlin/Ktor would reuse the KMP core unchanged; NestJS (PRD §13.1) would mean porting it. Decision due at Review Gate 3. | Restores PRD §7, §13–§15 when built. | Open |
| **ADR-006** | **Rewards before enforcement:** only parent-fulfilled rewards (`CUSTOM_FAMILY_REWARD`) can be redeemed. App-time rewards display **NOT CONNECTED** until enforcement is active and verified on that device. | PRD §8.3, §9.6, §21.5. | Accepted (stakeholder) |
| **ADR-007** | **Revocation settlement:** charge the cheapest price tier that covers the minutes already used and refund the rest. Detailed rules are in §8.3. | Fills a gap in PRD §8.4–8.5. | Accepted (stakeholder) |
| **ADR-008** | **Web parent dashboard and admin CMS deferred.** Parent dashboard becomes in-app Parent Mode. Content is authored as versioned JSON **content packs** in the repo, validated by a schema validator in CI and bundled in the app. Admin CMS arrives with the remote authority. | PRD §10, §11, §12 partially deferred (see §10 here). | Accepted (stakeholder) |
| **ADR-009** | **Windows deferred** to after iOS and Android. The Windows research stays in DEVICE_INTEGRATION.md Appendix A. | PRD §9.4. | Accepted (stakeholder: "primarily iOS and Android") |

---

## 2. Non-Negotiable Invariants (unchanged in spirit, restated for on-device mode)

1. **Business logic lives in one place**: the KMP domain core. UI layers (SwiftUI, Compose) never compute rewards, mastery, limits or prices; they call core use cases.
2. **Append-only token ledger** with reserve → redeem / refund, executed in SQLite transactions. Balances cannot go negative (CHECK constraints plus core validation). Rewards use **deterministic idempotency keys** derived from the source (for example `EARN:GAME_SESSION:<sessionId>`), so the same activity can never pay twice, even on double-taps or crashes.
3. **Learning mastery is independent of game progression.** `game_xp`/`game_level` and skill mastery are stored and computed separately; time spent never grants mastery.
4. **Content and games are configuration-driven**: native template renderers plus versioned JSON content packs.
5. **Honest enforcement:** nothing is displayed as locked unless the OS mechanism has applied it and reported success. Unsupported → `NOT_SUPPORTED`; not set up / permission missing → `NOT_CONNECTED`. No simulated locks.
6. **Family-level isolation:** in MVP there is one family per device, so isolation is natural. Every table still carries `family_id` (and `child_id` where relevant), and every repository query is scoped by it, so multi-family sync later needs no schema redesign.
7. **Children cannot reach parent capabilities**: Parent Mode requires the parent PIN (with lockout); child mode has no route to policies, approvals, balances or enforcement settings.

---

## 3. System Topology (MVP)

```mermaid
flowchart TB
    subgraph iOSApp["iOS / iPadOS App (Swift)"]
        iUI["SwiftUI\nChild Mode (5 tabs) + Parent Mode"]
        iGames["Native Game Template Renderers\n(SwiftUI + SpriteKit where needed)"]
        iEnf["IosEnforcementAdapter\nFamilyControls + ManagedSettings + DeviceActivity"]
        iExt["App Extensions\nDeviceActivityMonitor · ShieldConfiguration · ShieldAction"]
    end

    subgraph AndroidApp["Android App (Kotlin)"]
        aUI["Jetpack Compose\nChild Mode (5 tabs) + Parent Mode"]
        aGames["Native Game Template Renderers\n(Compose Canvas / animations)"]
        aEnfA["Tier A: StandardEnforcementAdapter\nUsageStatsManager + Overlay + Foreground Service"]
        aEnfB["Tier B: DeviceOwnerEnforcementAdapter\nDevicePolicyManager (setPackagesSuspended)"]
    end

    subgraph Core["KMP Shared Domain Core (Kotlin)"]
        UC["Use Cases\nFamily · Learning · SkillProgression · Games · Courses\nTokens/Wallet · Rewards · Redemption · ParentControl · Missions · Content · Audit"]
        Auth["Authority interface\nMVP: LocalAuthority · Future: RemoteAuthority"]
        Ports["Ports\nPersistence · Clock · ContentSource · Enforcement · Notifications · Sync · RemoteHttp"]
    end

    subgraph Local["On-Device Storage (private app sandbox)"]
        DB[("skillquest.db\nSQLite via SQLDelight\nWAL · foreign_keys=ON · CHECK constraints")]
        Packs["Bundled content packs\n(JSON + assets)"]
    end

    subgraph Future["Future (not in MVP)"]
        Remote["Remote authority backend\n(REST /api/v1, ADR-005)"]
        CDN["Signed content packs over HTTPS"]
        Web["Web parent dashboard + Admin CMS"]
    end

    iUI --> UC
    aUI --> UC
    iGames --> UC
    aGames --> UC
    UC --> Auth --> Ports
    Ports --> DB
    Ports --> Packs
    Ports --> iEnf
    Ports --> aEnfA
    Ports --> aEnfB
    iEnf --- iExt
    Ports -.-> Remote
    Ports -.-> CDN
    Remote -.-> Web
```

---

## 4. Repository Structure

```text
AshwathGame/
├── shared/                        # KMP module: domain core (commonMain), SQLDelight schema, tests (commonTest → run on JVM)
│   └── src/
│       ├── commonMain/kotlin/com/skillquest/core/
│       │   ├── family/  learning/  skills/  games/  courses/
│       │   ├── tokens/  rewards/  redemption/  parentcontrol/
│       │   ├── missions/  content/  audit/
│       │   ├── authority/         # Authority interface + LocalAuthority
│       │   └── ports/             # Persistence, Clock, ContentSource, Enforcement, Notifications, Sync, RemoteHttp
│       ├── commonMain/sqldelight/ # .sq schema + numbered .sqm migrations
│       ├── androidMain/ iosMain/  # Platform drivers (SQLite driver, secure storage, clock)
│       └── commonTest/            # Ledger, mastery, policy, settlement, content validation tests
├── androidApp/                    # Compose app + Tier A service + Tier B DPC components
├── iosApp/                        # Xcode project: SwiftUI app + 3 Screen Time extensions + App Group
├── content/                       # Versioned content packs (games, courses, missions, rewards config) + JSON Schemas
├── tools/content-validator/       # CLI/Gradle task: validates packs (also run in CI)
├── settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml
└── *.md                           # PRD + Phase 0 documentation (repo root, per PRD §21.1)
```

---

## 5. Domain Modules (PRD §13.2 mapping)

PRD §13.2 names 20 backend modules. In MVP they become packages of the KMP core; modules that only make sense with a server are deferred, not dropped.

| PRD module | MVP location | Notes |
|---|---|---|
| AuthModule | `family` (parent PIN, mode switching) | Account login, refresh tokens, device keys → remote authority |
| FamilyModule, ParentModule, ChildModule | `family` | One family per device (ADR-003) |
| GameModule | `games` | Session lifecycle, local scoring, deterministic reward keys |
| LearningModule | `learning` | Recommendations, weak skills, revision queue |
| SkillProgressionModule | `skills` | Mastery engine, versioned weights from `platform_settings` |
| CourseModule | `courses` | Completion requires practice + assessment (PRD §6) |
| TokenModule, WalletModule | `tokens` | Ledger + materialized wallet in one transaction |
| RewardModule, RedemptionModule | `rewards`, `redemption` | State machine §8 |
| ParentControlModule | `parentcontrol` | Policies, schedules, limits, emergency lock |
| DeviceModule | `ports/Enforcement` + platform adapters | `DeviceControlAdapter` (PRD §9.1) |
| ContentModule | `content` | Pack loading, validation, version compatibility, rollback to previous installed pack |
| MissionModule | `missions` | Daily/weekly missions, achievements |
| NotificationModule | `ports/Notifications` | Local notifications only in MVP |
| AuditModule | `audit` | Append-only local audit log |
| AnalyticsModule | Deferred | No data leaves the device in MVP; parent-facing stats computed locally |
| AdminModule | Deferred (ADR-008) | Content authored in repo |

---

## 6. Authority & Ports (expandability for future external calls)

```kotlin
// The single seam between UI and business rules.
// Bridged to Swift via Touchlab SKIE (sealed classes -> exhaustive Swift enums; suspend -> async throws).
interface Authority {
    val family: FamilyUseCases
    val games: GameUseCases
    val learning: LearningUseCases
    val courses: CourseUseCases
    val missions: MissionUseCases
    val wallet: WalletUseCases
    val rewards: RewardUseCases
    val redemptions: RedemptionUseCases
    val parentControls: ParentControlUseCases
    val enforcement: EnforcementUseCases
    val content: ContentUseCases
    val audit: AuditUseCases
}
```

| Port | MVP adapter | Future adapter |
|---|---|---|
| `Authority` | `LocalAuthority` (runs core rules on device) | `RemoteAuthority` (REST client, API_SPECIFICATION Part B); local DB becomes an offline cache |
| `PersistencePort` | SQLDelight on `skillquest.db` | Same DB as cache + sync journal |
| `ClockPort` | Wall clock + monotonic clock + tamper detection (§8.5) | Adds server time |
| `ContentSource` | Bundled packs | Signed packs downloaded over HTTPS (first expected "external call") |
| `EnforcementPort` | iOS / Android Tier A / Android Tier B adapters | Same, plus remote commands |
| `NotificationPort` | Local notifications | Push (APNs/FCM) |
| `SyncPort` | No-op | Outbox-based sync to remote authority |
| `RemoteHttpClient` | Present but **disabled** (no base URL configured) | Typed client with timeouts, retries, correlation IDs |

Rule: no UI and no platform adapter may bypass `Authority` to write domain tables.

---

## 7. Configuration-Driven Games

- **Logic in the core, rendering native.** Question selection, answer checking, scoring, XP and rewards are in `games` (KMP). Swift and Kotlin only render a template and send answers to the core.
- **Four templates**, each implemented once per platform (8 renderers total):

| Template | Mechanic | Games (PRD §4.3) |
|---|---|---|
| `QUIZ_ADVENTURE` | Prompt + choices / drag-drop, mascot, optional audio | Number Quest, Addition Challenge, Multiplication Challenge, Science Explorer, Planet Discovery, Nature Quiz |
| `VISUAL_BUILDER` | Manipulatives (fraction pieces, letter tiles, body-part targets) | Fraction Ninja, Alphabet Adventure, Word Builder, Human Body Challenge |
| `SPELLING_READING` | Audio-assisted spelling, short-passage comprehension | Spelling Challenge, Reading Comprehension |
| `LOGIC_PUZZLE` | Memory grid, sequences, patterns, code puzzles | Memory Match, Pattern Master, Brain Teasers, Code Breaker |

- Each game version declares `templateId` + `templateVersion`; an app only loads versions whose template version it implements (PRD §20 "older compatible clients").
- **Anti-cheat (honest limitation):** with the device as authority, answer keys ship inside the app. Extracting them needs a jailbreak/root or decompiling the APK. Accepted for MVP because rewards are small and mastery weights favour assessments; server-side scoring returns with `RemoteAuthority`.
- **Accessibility:** VoiceOver/TalkBack labels on every interactive element, Dynamic Type / font scaling, audio instructions for ages 4–6, minimum touch target 64 pt for Explorer.

---

## 8. Token Economy, Redemption & Settlement

### 8.1 Ledger
Types: `EARN`, `RESERVE`, `REDEEM`, `REFUND`, `ADMIN_ADJUSTMENT` (parent bonus/correction, with `direction` CREDIT/DEBIT), `EXPIRE` (reserved for a future expiry policy). Every row stores `available_after` and `pending_after`. All writes happen inside one SQLite transaction together with the wallet update and an audit row. See DATABASE_SCHEMA.md §4.

### 8.2 Redemption state machine (single device)

```mermaid
stateDiagram-v2
    [*] --> PENDING_APPROVAL: Child requests (tokens RESERVED)
    [*] --> APPROVED: Policy allows without approval (tokens RESERVED)
    PENDING_APPROVAL --> APPROVED: Parent approves in Parent Mode
    PENDING_APPROVAL --> REJECTED: Parent rejects (REFUND)
    PENDING_APPROVAL --> CANCELLED: Child cancels / request expires (REFUND)
    APPROVED --> ACTIVE: Child taps Start, OS unlock applied and confirmed
    APPROVED --> CANCELLED: Grant not started in time (REFUND)
    APPROVED --> FAILED_REFUNDED: OS unlock failed (REFUND)
    ACTIVE --> COMPLETED: Interval ended and relock confirmed (REDEEM)
    ACTIVE --> REVOKED: Parent revoke or emergency lock (REDEEM used tier, REFUND rest)
```

Because the app runs on the child's device, the grant is started **on the device being unlocked**. This removes the remote-dispatch problem found in the review.

### 8.3 Settlement rules (ADR-007)
| Situation | Rule |
|---|---|
| Completed normally | REDEEM full reserved amount |
| Revoked / emergency lock after *m* minutes | REDEEM the price of the **cheapest configured tier with duration ≥ m** (capped at the reserved amount); REFUND the remainder. If m = 0, refund all. |
| OS unlock failed, or relock could not be confirmed at start | REFUND all; status `FAILED_REFUNDED`; parent sees the enforcement problem |
| Approved but not started within the grant window (default 2 h) | REFUND all |
| Parent changes duration when approving | Only to another configured tier; reservation adjusted in the same transaction (extra RESERVE or partial REFUND) |
| App cold-starts after crash / power-off past `scheduled_end_at` | `reconcilePendingSessions()` runs before any query: re-applies default-deny shields first; if extension/service recorded `RELOCK_APPLIED`, settles as `COMPLETED`; otherwise estimates `minutes_used` from last persisted checkpoint / OS usage report and settles via the revocation tier rule (never charging more than confirmed usage), logging `RECONCILED_AFTER_CRASH`. |

### 8.4 Limits
Before reserving, the core sums used minutes for today and this ISO week (family timezone) **plus** all `PENDING_APPROVAL`, `APPROVED` and `ACTIVE` minutes, inside the same transaction. Overlapping requests cannot exceed daily or weekly limits.

### 8.5 Clock tampering (new risk in on-device mode)
- Session length is measured with the **monotonic clock**, not the wall clock.
- The core stores a wall-clock **high-water mark**. If the device time moves backwards by more than 10 minutes, earning and redemption are paused and Parent Mode shows a warning until a parent acknowledges.
- Android Tier B can block date/time changes (`DISALLOW_CONFIG_DATE_TIME`). On iOS, whether Screen Time can lock date/time settings is to be confirmed in the iOS spike.

---

## 9. Device Enforcement (summary; full detail in DEVICE_INTEGRATION.md)

| Platform | Mechanism | Strength |
|---|---|---|
| iOS / iPadOS 16+ | FamilyControls (`.child` authorization via Family Sharing), ManagedSettings shields, DeviceActivity schedules with monitor extension for automatic relock | Strong. Needs Apple distribution entitlement before TestFlight/App Store. |
| Android Tier A | `UsageStatsManager` foreground detection + full-screen overlay + foreground service; local VPN for web domains (optional) | Moderate. Bypassable (force stop, uninstall without Device Admin). Labelled **Standard**. |
| Android Tier B | Device Owner DPC: `setPackagesSuspended`, `DISALLOW_UNINSTALL_APPS`, `DISALLOW_SAFE_BOOT`, `DISALLOW_CONFIG_DATE_TIME` | Strong. Needs factory reset + QR provisioning. Labelled **Dedicated Child Device**. |

Status shown to parents is computed from the adapter's real health check, never from configuration alone. No platform is marked SUPPORTED until hardware tests HW-01…HW-10 pass (TEST_PLAN.md).

**Shared-device multi-child rule (ADR-003):** Because iOS `ManagedSettingsStore` and consumer Android profiles enforce app locks device-wide rather than per in-app profile:
- At the **Profile Picker** (no child selected) and on device boot, the adapter enforces the **strictest union** of all controlled applications across the family.
- Selecting a child sets `enforcement_state.active_child_id` and syncs that child's `CompiledPolicy`.
- While an `ACTIVE` gaming session is running for Child A, switching to Child B in the app is blocked unless the session is ended or revoked in Parent Mode—preventing policy overwrite mid-session. (Parents are also informed in Parent Mode that on a shared tablet, physical handoff during an unlocked session cannot be prevented by software.)

---

## 10. App Experience

- **Child Mode:** five tabs (PRD §4.1): Home, Explore Worlds, My Progress, Rewards Store, My Profile. Theme switches by age group (Explorer 4–6, Adventurer 7–9, Champion 10–13), using shared design tokens defined once and mirrored to SwiftUI and Compose.
- **Parent Mode** (PIN, 5-attempt lockout, auto-exit after inactivity): Overview, Children, Learning Progress, Rewards & Pricing, PlayControl (apps, schedules, limits, approval queue, active session, emergency lock), Device Enforcement Status, Audit history.
- **Profile picker** on launch: child avatars + "Parent" button.
- **Deferred to the remote authority:** web parent dashboard, admin CMS, weekly email summaries (MVP shows a weekly summary screen in Parent Mode and a local notification).

---

## 11. Background Work

| Need | iOS | Android |
|---|---|---|
| Relock at session end | `DeviceActivityMonitor.intervalDidEnd` re-applies the shield **in the extension**, even if the app is closed | Tier A: foreground service timer (monotonic) + overlay; Tier B: re-suspend packages from a foreground service / `AlarmManager` exact alarm |
| Settlement after relock | Extension writes an event to the App Group container; `LocalAuthority.reconcilePendingSessions()` runs automatically on every app launch/foreground resume before serving wallet, limit, or reward queries (the extension never writes `skillquest.db`) | Same process writes directly through the core; `reconcilePendingSessions()` also runs on boot/app launch to recover from process death or battery drain |
| Mission resets, retention reminders | Local notifications + evaluation on app launch | `WorkManager` + evaluation on launch |

---

## 12. Toolchain & Build Constraints (identified before implementation)

| Need | Status on this Windows PC | Impact |
|---|---|---|
| Git, Node | Installed | Node no longer central (used only for optional tooling) |
| JDK 17+, Gradle, Android SDK / Android Studio | **Not installed** | Required for the KMP core tests and the Android app. Installing them needs network access (your approval). |
| macOS + Xcode | **Not possible locally on Windows** | **iOS app, the KMP iOS framework and FamilyControls hardware testing need a Mac.** Mitigation: use a **GitHub Actions `macos-latest` CI runner** (or cloud Mac) to compile `iosApp` + `:shared` XCFramework (using **Touchlab SKIE** for type-safe Swift `async throws` / sealed-enum interop) and run `XCTest` simulator suites on every push; a physical iPhone/iPad is still mandatory for FamilyControls HW-01…HW-10. |
| Apple Developer Program + Family Controls distribution entitlement | Not yet requested | Must be filed by the Account Holder; lead time from days to weeks. Development entitlement is enough for local device testing. |
| Physical devices | Unknown | HW-01…HW-10 require a real iPhone/iPad and a real Android phone (plus a factory-resettable one for Tier B). |

**Consequence:** Android and the shared core can be built and tested on this PC. iOS work depends on Mac access.

---

## 13. Review Findings Disposition (from ARCHITECTURE_REVIEW)

| Finding | Resolution |
|---|---|
| B1 Prisma dual-provider flaw | Resolved: no server DB in MVP; SQLDelight/SQLite on device (ADR-001 rev 2) |
| B2 Missing tables, arrays | Resolved in DATABASE_SCHEMA v2 (platform_settings, emergency_locks, mastery events, join tables; no array columns) |
| B3 Settlement rules | Resolved: §8.3 (ADR-007), `direction` column, `available_after`/`pending_after` |
| B4 Duplicate sources of truth | Resolved: single `emergency_locks` table; prices only in `reward_price_tiers` |
| S1 iOS dispatch model | Resolved: grant is started on the device being unlocked (§8.2) |
| S2 Windows risks | Deferred with Windows (ADR-009); notes kept in DEVICE_INTEGRATION Appendix A |
| S3 Child login on own device | Resolved: profile picker on the child's device |
| S4 Anti-cheat honesty | Documented §7 (new limitation in on-device mode) |
| S5 Template version | Resolved: `templateId` + `templateVersion` in content packs |
| S6 Mastery history | Resolved: `skill_mastery_events` table |
| S7 Rewards before enforcement | Resolved: ADR-006 |

---

## 14. Known MVP Limitations vs PRD (tracked in the RTM)

1. No server authority: tokens, mastery and limits are enforced by the app on the device (§2, §7).
2. Single device per family; no multi-device sync, no remote parent approval (ADR-003).
3. No web dashboard, no admin CMS; content updates ship with app updates until signed remote packs exist (ADR-008). This **does not yet meet** PRD §1.2 item 6 ("weekly content without app-store releases").
4. Windows enforcement deferred (ADR-009).
5. iOS cannot be built on this PC (§12).
6. MVP builds must use **synthetic profiles only** for evaluation (no real children's data) until the privacy review in Phase 5.
