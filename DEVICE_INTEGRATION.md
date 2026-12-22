# SkillQuest + PlayControl — Device Integration & Feasibility

**Version:** 2.0 (Phase 0A, iOS and Android primary)  
**Source of Truth:** [Product_Requirements.md](./Product_Requirements.md) §8, §9, §20

> [!IMPORTANT]
> **Status today: no platform is implemented or hardware-verified.** Every platform is `NOT SUPPORTED` in the matrix below and in the app until HW-01…HW-10 (TEST_PLAN.md) pass on a physical device. The research below is **desk research**; each platform needs a prototype spike before its design is final. No simulated lock will ever be shown as real enforcement.

---

## 1. Platform Compatibility Matrix

| Platform | Mechanism | Min OS | Desk research | Spike | Hardware verified | Release status |
|---|---|---|---|---|---|---|
| iOS / iPadOS | FamilyControls + ManagedSettings + DeviceActivity (Swift) | 16.0 | Done | Pending (needs Mac + device) | No | **NOT SUPPORTED** |
| Android Tier A, Standard | UsageStatsManager + overlay + foreground service (Kotlin) | Android 9 (API 28) | Done | Pending | No | **NOT SUPPORTED** |
| Android Tier B, Dedicated Child Device | Device Owner DPC, `DevicePolicyManager` (Kotlin) | Android 9 (API 28) | Done | Pending | No | **NOT SUPPORTED** |
| Windows | Deferred (ADR-009), see Appendix A | — | Done (v1) | — | No | **NOT SUPPORTED** |
| Web browsers (as a controller) | Not possible: a browser cannot control other apps | — | Done | — | — | **NOT SUPPORTED (permanent)** |

---

## 2. Common Adapter Contract (PRD §9.1)

Defined in the KMP core (`ports/Enforcement`), implemented in Swift (via a Kotlin interface exported to iOS) and in Kotlin.

```kotlin
interface DeviceControlAdapter {
    val mechanism: EnforcementMechanism              // IOS_SCREEN_TIME, ANDROID_STANDARD, ANDROID_DEVICE_OWNER
    suspend fun getDeviceStatus(): EnforcementHealth   // real permission/authorization checks, never cached config
    suspend fun requestSetup(): SetupResult            // authorization, permissions, provisioning guidance
    suspend fun syncPolicies(policy: CompiledPolicy): EnforcementAck
    suspend fun applyRestrictions(policy: CompiledPolicy): EnforcementAck   // lock everything controlled
    suspend fun authorizeSession(lease: SessionLease): EnforcementAck      // unlock one app until lease end
    suspend fun revokeSession(sessionId: String): EnforcementAck           // immediate relock
    suspend fun getActiveSession(): ActiveSessionSnapshot?
    suspend fun reportUsage(fromUtc: Instant, toUtc: Instant): List<UsageSample>
    suspend fun emergencyLock(): EnforcementAck
}
```

`registerDevice()` from PRD §9.1 is deferred with multi-device support (ADR-003). In MVP the single device registers itself locally via `requestSetup()`.

**Rules for every adapter**
1. `EnforcementAck` reports what the OS actually did. A failure leads to `FAILED_REFUNDED` and a parent-visible status.
2. Default deny: on app start, after reboot and after any error, restrictions are re-applied before anything else.
3. Session end is computed with the monotonic clock and also scheduled with an OS mechanism that runs when the app is closed.
4. Duration options offered to the child are limited to what the adapter supports (see iOS 15-minute note).

---

## 3. iOS / iPadOS

| Topic | Finding |
|---|---|
| Frameworks | **FamilyControls** (authorization, `FamilyActivityPicker`), **ManagedSettings** (`ManagedSettingsStore.shield.applications`, `.shield.webDomains`, `.application.denyAppRemoval`), **DeviceActivity** (`DeviceActivityCenter` schedules; `DeviceActivityMonitor` extension runs at interval start/end even when the app is closed). |
| Extensions needed | `DeviceActivityMonitor` (relock at end), `ShieldConfiguration` (branded "Earn tokens to play" screen), `ShieldAction` (button opens SkillQuest). All share an App Group with the app. |
| Authorization | Recommended `.child`: child's device signed into a **child Apple Account in Family Sharing**; a parent approves on the device. Under `.child`, the child cannot remove the authorization or delete the app without the parent. `.individual` (iOS 16+) is weaker: the user can revoke it in Settings. The app shows `DEGRADED` if only `.individual` is granted. |
| Entitlements | `com.apple.developer.family-controls`: development variant works for local device testing; **distribution requires an Apple request per bundle ID (app + each extension)**, filed by the Account Holder. Lead time: days to weeks. File during Phase 1. |
| App identity (key constraint) | iOS never reveals other apps' bundle IDs. The parent picks Minecraft/Roblox/YouTube **on the child's device** in `FamilyActivityPicker`; we store the returned opaque `ApplicationToken` / `WebDomainToken` data in `controlled_applications.ios_token_blob`. Catalog names are labels chosen by the parent; we cannot verify that the token is really "Roblox". |
| Unlock flow & clock-tamper defense | Child taps Start → app removes that one token from the shield set → registers **both** (1) a `DeviceActivitySchedule` (wall-clock `DateComponents` from now to now + $N$ minutes) **and** (2) a `DeviceActivityEvent` (`threshold: DateComponents(minute: N)` measuring cumulative foreground usage of that token) → whichever fires first (`intervalDidEnd` or `eventDidReachThreshold`) in `DeviceActivityMonitorExtension` restores the full shield and writes `RELOCK_APPLIED` to the App Group → `reconcilePendingSessions()` settles the ledger on next app launch/resume. Pairing usage threshold with schedule prevents extending play time by rolling back the iOS system clock. |
| **Shared-device multi-child rule** | iOS/iPadOS has a single consumer OS user, so `ManagedSettingsStore` shields are device-wide. At the Profile Picker (or on boot), the strictest union of all children's shields is applied; selecting a child applies that child's `CompiledPolicy`; profile switching is locked while an `ACTIVE` session is running. |
| **Minimum duration (to verify in spike)** | DeviceActivity schedules are reported to require **at least 15 minutes**. The default tiers (15/30/60) fit. Shorter durations will not be offered on iOS unless the spike shows otherwise. |
| Revoke / emergency lock | Performed in Parent Mode on the same device: app re-applies the full shield immediately and stops monitoring. |
| Offline | Shields and schedules are enforced by the OS without network. MVP has no network dependency anyway. |
| Bypass scenarios to test | App deletion (blocked with `.child` + `denyAppRemoval`), web versions (shield web domains too), date/time changes (verify whether Screen Time can lock them; otherwise the core's clock-tamper detection applies), apps embedded in other apps, Safari private browsing, another Apple Account on the device. |
| Build requirement | macOS + Xcode + physical iPhone/iPad. **Cannot be built on this Windows PC.** |

---

## 4. Android

### 4.1 Tier A, Standard (Google Play install)

| Topic | Finding |
|---|---|
| Mechanism | Foreground service (type `specialUse`, with Play justification) polls `UsageStatsManager` for the foreground app; if it is a controlled app without an active session, a full-screen overlay (`SYSTEM_ALERT_WINDOW`) covers it and returns the child to SkillQuest. |
| Permissions | Usage Access, Display over other apps, notification permission (Android 13+), battery-optimization exemption, optional Device Admin (adds friction to uninstall). All granted in a guided Parent Mode setup with prominent disclosure. |
| Not used | `AccessibilityService` is **not** the primary mechanism (PRD §9.3; Play policy restrictions; restricted on sideloaded installs). May be evaluated later only with a Play declaration. |
| Web domains | Optional local `VpnService` DNS filter for entertainment domains; evaluated in the spike; tracked separately from app blocking. |
| Play policy | Permission declaration forms, prominent disclosure and Families policy compliance needed before publishing. Must be confirmed before choosing the production setup (PRD §9.3). |
| Honest limits (shown to parents) | The child may briefly see the app before the overlay appears (polling delay), and can force-stop or uninstall SkillQuest in Settings unless Device Admin is active. OEM battery managers (Samsung, Xiaomi, etc.) may kill the service; the app detects this and reports `DEGRADED`. |

### 4.2 Tier B, Dedicated Child Device (Device Owner)

| Topic | Finding |
|---|---|
| Mechanism | App is provisioned as **Device Owner** (QR code during setup of a factory-reset device). Uses `setPackagesSuspended()` to suspend controlled apps (real OS-level block, no overlay) and un-suspends one package for a session. |
| Hardening | `DISALLOW_UNINSTALL_APPS` for SkillQuest, `DISALLOW_SAFE_BOOT`, `DISALLOW_CONFIG_DATE_TIME`, `DISALLOW_ADD_USER`, `DISALLOW_FACTORY_RESET` (with parent override). |
| Setup cost | Factory reset required; best for a tablet dedicated to the child. |
| Distribution | Provisioning downloads the APK from a URL. Whether a consumer Device Owner app can be distributed through Google Play needs policy confirmation; sideloaded distribution for Tier B may be required. |
| Relock | Foreground service plus exact alarm re-suspends the package at session end (monotonic clock), and on boot. |

### 4.3 Common Android notes
- Package names (`com.mojang.minecraftpe`, `com.roblox.client`, `com.google.android.youtube`, `com.google.android.apps.youtube.kids`) are verified on the device by checking that the package is installed; the parent selects from installed apps.
- Target the API level Google Play currently requires at build time.
- Build tools: JDK 17+, Android SDK, Gradle. Not yet installed on this PC; installing needs network access.

---

## 5. Browser and Alternative Editions (PRD §9.5)

Blocking a native app does **not** block its website, cloud-gaming sites or other editions. Each controlled app shows two independent statuses to parents: **App** and **Website**. Known extra routes: `roblox.com`, `now.gg` (cloud Roblox), `youtube.com`, `m.youtube.com`, `youtu.be`, `youtube-nocookie.com`, `minecraft.net`, plus YouTube Kids as a separate app.

---

## 6. First Platform for Hardware Verification

| Option | For | Against |
|---|---|---|
| **Android Tier A first (recommended)** | Can be built on this PC once Android tools are installed; no store approval needed for device testing | Weakest tier; must be labelled honestly |
| iOS first | Strongest consumer API; iPads are common for ages 4–13 | Needs a Mac, a device and the entitlement |

Recommendation: build Android Tier A first, start iOS as soon as a Mac is available, and file the Apple entitlement request during Phase 1. Tier B follows Tier A.

---

## Appendix A — Windows (deferred, ADR-009)

Summary of v1 research, kept for later:
- AppLocker per-user rules are not available on Windows Home; App Control for Business (WDAC) applies machine-wide.
- A future agent would need a LocalSystem service, a Standard (non-admin) child account, and layered restrictions (not process termination alone).
- Review findings to resolve before any Windows work: the child owns per-user install folders (e.g. `%LOCALAPPDATA%\Roblox`) and can rewrite their ACLs; IFEO redirection is a known malware technique that antivirus may flag; Roblox changes its install path on every update.
