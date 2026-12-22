import Foundation
#if canImport(DeviceActivity)
import DeviceActivity
import FamilyControls
import ManagedSettings

/// Runs out-of-process inside `com.skillquest.playcontrol.DeviceActivityMonitor` even when
/// SkillQuest is closed or the device is offline. Restores shields on either wall-clock
/// `intervalDidEnd` or cumulative usage `eventDidReachThreshold` and appends a completion
/// marker to the shared App Group for `LocalAuthority.reconcilePendingSessions()`.
public final class SkillQuestDeviceActivityMonitor: DeviceActivityMonitor {
    private let appGroupId = "group.com.skillquest.playcontrol.shared"

    public override func intervalDidEnd(for activity: DeviceActivityName) {
        super.intervalDidEnd(for: activity)
        restoreFullShield(reason: "INTERVAL_END", activityName: activity.rawValue)
    }

    public override func eventDidReachThreshold(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventDidReachThreshold(event, activity: activity)
        restoreFullShield(reason: "USAGE_THRESHOLD_REACHED", activityName: activity.rawValue)
    }

    private func restoreFullShield(reason: String, activityName: String) {
        let defaults = UserDefaults(suiteName: appGroupId)
        let store = ManagedSettingsStore()

        if let data = defaults?.data(forKey: "sq_selected_app_tokens_v1"),
           let selection = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) {
            store.shield.applications = selection.applicationTokens.isEmpty ? nil : selection.applicationTokens
            store.shield.webDomains = selection.webDomainTokens.isEmpty ? nil : selection.webDomainTokens
            store.application.denyAppRemoval = true
        }

        var events = (defaults?.array(forKey: "sq_relock_events_v1") as? [[String: String]]) ?? []
        events.append([
            "event": "RELOCK_APPLIED",
            "reason": reason,
            "activity": activityName,
            "occurredAtUtc": ISO8601DateFormatter().string(from: Date())
        ])
        defaults?.set(events, forKey: "sq_relock_events_v1")
        defaults?.removeObject(forKey: "sq_active_session_v1")
    }
}
#endif
