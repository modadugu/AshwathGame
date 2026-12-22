import Foundation
#if canImport(FamilyControls)
import FamilyControls
import ManagedSettings
import DeviceActivity
#endif

public enum IosAppGroupConstants {
    public static let appGroupId = "group.com.skillquest.playcontrol.shared"
    public static let selectedTokensKey = "sq_selected_app_tokens_v1"
    public static let relockEventsKey = "sq_relock_events_v1"
    public static let activeSessionKey = "sq_active_session_v1"
}

public struct IosEnforcementHealthSnapshot: Equatable {
    public let status: IosEnforcementStatus
    public let hardwareVerified: Bool
    public let activeChildId: String?
    public let missingPermissions: [String]

    public init(
        status: IosEnforcementStatus,
        hardwareVerified: Bool,
        activeChildId: String?,
        missingPermissions: [String]
    ) {
        self.status = status
        self.hardwareVerified = hardwareVerified
        self.activeChildId = activeChildId
        self.missingPermissions = missingPermissions
    }
}

public protocol IosPlayControlAdapterProtocol {
    func currentHealth(activeChildId: String?) -> IosEnforcementHealthSnapshot
    func requestChildAuthorization() async throws
    func applyDefaultShields()
    func authorizeSession(sessionId: String, appTokenData: Data, durationMinutes: Int) throws
    func revokeAndRestoreAllShields()
    func drainExtensionRelockEvents() -> [[String: String]]
}

/// Production Apple Screen Time Adapter (`FamilyControls` + `ManagedSettings` + `DeviceActivity`).
/// - Uses `.child` iCloud Family Sharing authorization when available; flags `.degraded` if `.individual` only.
/// - Pairs `DeviceActivitySchedule` (wall-clock) with `DeviceActivityEvent` (cumulative foreground threshold)
///   so rolling back the iOS clock cannot extend an active session (`DEVICE_INTEGRATION.md` §3).
/// - `hardwareVerified` remains `false` until `HW-01...HW-10` pass on a physical iPhone/iPad.
public final class AppleScreenTimePlayControlAdapter: IosPlayControlAdapterProtocol {
    private let hardwareVerifiedFlag: Bool
    private let sharedDefaults: UserDefaults?

    public init(hardwareVerifiedFlag: Bool = false) {
        self.hardwareVerifiedFlag = hardwareVerifiedFlag
        self.sharedDefaults = UserDefaults(suiteName: IosAppGroupConstants.appGroupId)
    }

    public func currentHealth(activeChildId: String?) -> IosEnforcementHealthSnapshot {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            switch AuthorizationCenter.shared.authorizationStatus {
            case .approved:
                return IosEnforcementHealthSnapshot(
                    status: .active,
                    hardwareVerified: hardwareVerifiedFlag,
                    activeChildId: activeChildId,
                    missingPermissions: []
                )
            case .denied:
                return IosEnforcementHealthSnapshot(
                    status: .permissionsMissing,
                    hardwareVerified: false,
                    activeChildId: activeChildId,
                    missingPermissions: ["FamilyControls (.child Family Sharing authorization denied)"]
                )
            case .notDetermined:
                return IosEnforcementHealthSnapshot(
                    status: .notConnected,
                    hardwareVerified: false,
                    activeChildId: activeChildId,
                    missingPermissions: ["FamilyControls (.child Family Sharing authorization)"]
                )
            @unknown default:
                return IosEnforcementHealthSnapshot(
                    status: .degraded,
                    hardwareVerified: false,
                    activeChildId: activeChildId,
                    missingPermissions: ["Unknown FamilyControls authorization state"]
                )
            }
        }
        #endif
        return IosEnforcementHealthSnapshot(
            status: .notSupported,
            hardwareVerified: false,
            activeChildId: activeChildId,
            missingPermissions: ["iOS 16.0+ with FamilyControls entitlement required"]
        )
    }

    public func requestChildAuthorization() async throws {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            try await AuthorizationCenter.shared.requestAuthorization(for: .child)
        }
        #endif
    }

    public func applyDefaultShields() {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            let store = ManagedSettingsStore()
            if let data = sharedDefaults?.data(forKey: IosAppGroupConstants.selectedTokensKey),
               let selection = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) {
                store.shield.applications = selection.applicationTokens.isEmpty ? nil : selection.applicationTokens
                store.shield.webDomains = selection.webDomainTokens.isEmpty ? nil : selection.webDomainTokens
                store.application.denyAppRemoval = true
            }
        }
        #endif
    }

    public func authorizeSession(sessionId: String, appTokenData: Data, durationMinutes: Int) throws {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            let token = try JSONDecoder().decode(ApplicationToken.self, from: appTokenData)
            let store = ManagedSettingsStore()
            if var shielded = store.shield.applications {
                shielded.remove(token)
                store.shield.applications = shielded.isEmpty ? nil : shielded
            }

            let safeMinutes = max(15, durationMinutes) // DeviceActivity requires >= 15m intervals
            let now = Date()
            let end = now.addingTimeInterval(TimeInterval(safeMinutes * 60))
            let cal = Calendar.current
            let startComps = cal.dateComponents([.hour, .minute, .second], from: now)
            let endComps = cal.dateComponents([.hour, .minute, .second], from: end)

            let schedule = DeviceActivitySchedule(
                intervalStart: startComps,
                intervalEnd: endComps,
                repeats: false
            )
            let usageEvent = DeviceActivityEvent(
                applications: [token],
                threshold: DateComponents(minute: safeMinutes)
            )
            let activityName = DeviceActivityName("sq_session_\(sessionId)")
            let eventName = DeviceActivityEvent.Name("sq_usage_cap")
            sharedDefaults?.set(sessionId, forKey: IosAppGroupConstants.activeSessionKey)
            try DeviceActivityCenter().startMonitoring(activityName, during: schedule, events: [eventName: usageEvent])
        }
        #endif
    }

    public func revokeAndRestoreAllShields() {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            DeviceActivityCenter().stopMonitoring()
            sharedDefaults?.removeObject(forKey: IosAppGroupConstants.activeSessionKey)
            applyDefaultShields()
        }
        #endif
    }

    public func drainExtensionRelockEvents() -> [[String: String]] {
        guard let events = sharedDefaults?.array(forKey: IosAppGroupConstants.relockEventsKey) as? [[String: String]] else {
            return []
        }
        sharedDefaults?.removeObject(forKey: IosAppGroupConstants.relockEventsKey)
        return events
    }
}
