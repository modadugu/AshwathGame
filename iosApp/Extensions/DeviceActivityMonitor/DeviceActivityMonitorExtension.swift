import Foundation
#if canImport(DeviceActivity)
import DeviceActivity
import FamilyControls
import ManagedSettings

/// Runs out-of-process inside `com.skillquest.playcontrol.DeviceActivityMonitor` even when
/// Clocky the Finder is closed or the device is offline. Restores shields on either wall-clock
/// `intervalDidEnd` or cumulative usage `eventDidReachThreshold`.
public final class SkillQuestDeviceActivityMonitor: DeviceActivityMonitor {
    private let appGroupId = "group.com.skillquest.playcontrol.shared"

    public override func intervalDidEnd(for activity: DeviceActivityName) {
        super.intervalDidEnd(for: activity)
        restoreFullShield(reason: "INTERVAL_END", activity: activity)
    }

    public override func eventDidReachThreshold(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventDidReachThreshold(event, activity: activity)
        restoreFullShield(reason: "USAGE_THRESHOLD_REACHED", activity: activity)
    }

    private func restoreFullShield(reason: String, activity: DeviceActivityName) {
        let defaults = UserDefaults(suiteName: appGroupId)
        let store = ManagedSettingsStore()

        // Primary source (works without App Group entitlement!): read exact tokens back from DeviceActivityCenter events
        var apps = Set<ApplicationToken>()
        var categories = Set<ActivityCategoryToken>()
        var webDomains = Set<WebDomainToken>()

        let registeredEvents = DeviceActivityCenter().events(for: activity)
        for (_, ev) in registeredEvents {
            apps.formUnion(ev.applications)
            categories.formUnion(ev.categories)
            webDomains.formUnion(ev.webDomains)
        }

        // Secondary fallback: App Group UserDefaults (PropertyList v2 or legacy JSON v1)
        if apps.isEmpty && categories.isEmpty && webDomains.isEmpty {
            if let plistData = defaults?.data(forKey: "sq_selected_app_tokens_v2"),
               let selection = try? PropertyListDecoder().decode(FamilyActivitySelection.self, from: plistData) {
                apps = selection.applicationTokens
                categories = selection.categoryTokens
                webDomains = selection.webDomainTokens
            } else if let jsonData = defaults?.data(forKey: "sq_selected_app_tokens_v1"),
                      let selection = try? JSONDecoder().decode(FamilyActivitySelection.self, from: jsonData) {
                apps = selection.applicationTokens
                categories = selection.categoryTokens
                webDomains = selection.webDomainTokens
            }
        }

        if !apps.isEmpty || !categories.isEmpty || !webDomains.isEmpty {
            store.shield.applications = apps.isEmpty ? nil : apps
            store.shield.applicationCategories = categories.isEmpty
                ? nil
                : ShieldSettings.ActivityCategoryPolicy.specific(categories)
            store.shield.webDomains = webDomains.isEmpty ? nil : webDomains
            store.shield.webDomainCategories = categories.isEmpty
                ? nil
                : ShieldSettings.ActivityCategoryPolicy.specific(categories)
        }

        var events = (defaults?.array(forKey: "sq_relock_events_v1") as? [[String: String]]) ?? []
        events.append([
            "event": "RELOCK_APPLIED",
            "reason": reason,
            "activity": activity.rawValue,
            "occurredAtUtc": ISO8601DateFormatter().string(from: Date())
        ])
        defaults?.set(events, forKey: "sq_relock_events_v1")
        defaults?.removeObject(forKey: "sq_active_session_v1")
        defaults?.removeObject(forKey: "sq_temp_unlock_expires_at_v1")
        defaults?.removeObject(forKey: "sq_temp_unlock_duration_min_v1")
    }
}
#endif
