# Apple Family Controls Distribution Entitlement Request Packet

**Target Entitlement:** `com.apple.developer.family-controls` (Distribution — TestFlight & App Store)  
**Submission Portal:** Apple Developer Portal → Account Holder → *Family Controls Entitlement Request Form*  
**Prepared:** Phase 1 (submit early due to Apple's multi-week manual entitlement review queue)  
**Reference:** [DEVICE_INTEGRATION.md](../DEVICE_INTEGRATION.md) §3

---

## 1. Prerequisites Before Submitting

1. Must be signed in as the **Apple Developer Program Account Holder** (Team Agent) — Admin/Developer roles cannot submit restricted entitlement requests.
2. Register all **four explicit Bundle IDs** (no wildcards) and **one App Group** in *Certificates, Identifiers & Profiles* before submitting the form.
3. Publish the child-privacy-aligned Privacy Policy URL (Section 4 below) on your public domain before submitting, as Apple reviewers verify the live URL during entitlement screening.

---

## 2. Bundle Identifiers & App Group Topology

Submit a separate entitlement request (or list all targets as instructed by the current portal form) for **every target** that links `FamilyControls`, `ManagedSettings`, or `DeviceActivity`:

| Target Role | Bundle Identifier | Frameworks Linked | Needs `com.apple.developer.family-controls`? |
|---|---|---|---|
| **Main iOS / iPadOS App** | `com.skillquest.playcontrol` | `FamilyControls`, `ManagedSettings`, `DeviceActivity` | **Yes** |
| **Device Activity Monitor Extension** | `com.skillquest.playcontrol.DeviceActivityMonitor` | `DeviceActivity`, `ManagedSettings` | **Yes** |
| **Shield Configuration Extension** | `com.skillquest.playcontrol.ShieldConfiguration` | `ManagedSettings`, `ManagedSettingsUI` | **Yes** |
| **Shield Action Extension** | `com.skillquest.playcontrol.ShieldAction` | `ManagedSettings` | **Yes** |

- **Shared App Group Identifier:** `group.com.skillquest.playcontrol.shared`  
  *(Used strictly on-device to share opaque `ApplicationToken` / `WebDomainToken` selections and `RELOCK_APPLIED` lifecycle markers between the main app and its three Screen Time extensions. The SQLite database is never opened concurrently by extensions.)*

---

## 3. Ready-to-Paste Form Responses

### 3.1 App Name & Category
- **App Name:** SkillQuest + PlayControl
- **Primary Category:** Education
- **Secondary Category:** Lifestyle (Parental Controls)
- **Target Audience & Setup:** Families with children aged 4–13 using iCloud Family Sharing (`.child` authorization).

### 3.2 Primary Use Case Selection
- **Use Case:** Parental Controls (Guardian-managed child device via Apple Family Sharing).

### 3.3 Detailed Technical Explanation of Screen Time API Usage (Paste into Form)

> **Product Purpose:**  
> SkillQuest + PlayControl is a parent-managed educational learning and parental-control application for families with children aged 4–13. Children complete curriculum-aligned educational games and courses to earn reward tokens, which parents allow them to redeem for time-limited sessions on parent-approved entertainment apps and websites. By default, parent-selected entertainment apps remain shielded unless an authorized, time-limited session is active within parent-configured daily/weekly limits and allowed schedules.
>
> **How Each Screen Time Framework Is Used:**
> 1. **FamilyControls (`AuthorizationCenter` & `FamilyActivityPicker`):**  
>    During parent-authenticated onboarding (`AuthorizationCenter.shared.requestAuthorization(for: .child)`), a parent or guardian in an iCloud Family Sharing group authorizes PlayControl on the child's iPhone or iPad. Inside our PIN-protected Parent Mode, the parent uses Apple's system `FamilyActivityPicker` to select which installed entertainment apps and web domains are subject to default shielding and token-redeemed time allowances. Opaque `ApplicationToken` and `WebDomainToken` values are stored locally on the device inside our shared App Group (`group.com.skillquest.playcontrol.shared`) and are never used to fingerprint or harvest installed app inventories.
>
> 2. **ManagedSettings (`ManagedSettingsStore`, `ShieldConfigurationDataSource`, `ShieldActionDelegate`):**  
>    PlayControl enforces lock-by-default restrictions by applying `ManagedSettingsStore.shield.applications` and `ManagedSettingsStore.shield.webDomains` to the parent's selected opaque tokens, alongside `application.denyAppRemoval` while under parent-authorized `.child` supervision. When a child taps a shielded entertainment app without an active session, `ShieldConfigurationExtension` renders a kid-friendly SkillQuest shield ("Complete quests and earn tokens to unlock play time"), and `ShieldActionExtension` lets the child return safely to SkillQuest. When an approved session begins on the device, PlayControl temporarily removes only that single `ApplicationToken` from the active shield set; when the parent triggers Revoke or Emergency Lock, the full shield set is restored immediately.
>
> 3. **DeviceActivity (`DeviceActivityCenter`, `DeviceActivitySchedule`, `DeviceActivityEvent`, `DeviceActivityMonitor`):**  
>    Whenever a child starts an approved time-limited session (minimum 15 minutes), PlayControl registers both a `DeviceActivitySchedule` (wall-clock start/end window) and a `DeviceActivityEvent` usage threshold for the unlocked `ApplicationToken`. When either `intervalDidEnd` or `eventDidReachThreshold` fires inside `DeviceActivityMonitorExtension`—even if the main SkillQuest app has been closed or the device is offline—the extension immediately restores the full `ManagedSettingsStore` shield and writes a local completion marker to the shared App Group container.

---

## 4. Mandatory Public Privacy Policy Disclosures (Apple Reviewer Checklist)

Ensure the public Privacy Policy URL submitted with the form explicitly includes these four statements:

1. **Screen Time & Opaque Token Privacy:** *"SkillQuest + PlayControl uses Apple's Screen Time APIs (`FamilyControls`, `ManagedSettings`, and `DeviceActivity`) solely to enforce parent-configured application and website shields and time-limited reward sessions on the child's device. Apple provides opaque tokens for selected apps and websites; SkillQuest cannot read plaintext bundle identifiers or browse the full list of apps installed on your child's device, and opaque tokens are never transmitted to third parties or advertisers."*
2. **Zero Behavioral Advertising or Data Selling:** *"We do not serve behavioral advertising, include third-party ad SDKs, collect IDFA, or sell or share child or family data."*
3. **COPPA & Verifiable Parental Control:** *"Child profiles are created and managed exclusively by a parent or legal guardian. Parents may inspect, modify, or permanently delete all child profile data at any time."*
4. **Data Minimization:** *"We collect only the minimum child profile attributes required to deliver age-appropriate learning (display nickname, birth year, age group, grade level, and learning/reward progress)."*

---

## 5. Xcode Entitlements Configuration Preview (For Phase 3 macOS Integration)

Each of the four targets will carry an `.entitlements` plist containing:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>com.apple.developer.family-controls</key>
    <true/>
    <key>com.apple.security.application-groups</key>
    <array>
        <string>group.com.skillquest.playcontrol.shared</string>
    </array>
</dict>
</plist>
```
*(Note: During local physical-device prototyping prior to Apple's distribution approval, select the Automatic Signing / Development Family Controls capability in Xcode 15+; replace with the approved Distribution provisioning profiles before TestFlight upload.)*
