import Foundation
#if canImport(FamilyControls)
import FamilyControls
import ManagedSettings
import DeviceActivity
#endif

public enum IosAppGroupConstants {
    public static let appGroupId = "group.com.skillquest.playcontrol.shared"
    public static let selectedTokensKey = "sq_selected_app_tokens_v2"
    public static let legacySelectedTokensKey = "sq_selected_app_tokens_v1"
    public static let relockEventsKey = "sq_relock_events_v1"
    public static let activeSessionKey = "sq_active_session_v1"
    public static let tempUnlockExpiresAtKey = "sq_temp_unlock_expires_at_v1"
    public static let tempUnlockDurationMinKey = "sq_temp_unlock_duration_min_v1"
    public static let tempUnlockActivityName = "sq_temp_unlock_lift"
}

public struct IosTemporaryUnlockStatus: Equatable {
    public let isActive: Bool
    public let expiresAt: Date?
    public let durationMinutes: Int
    public let remainingSeconds: Int
    public let scheduledWithDeviceActivity: Bool

    public init(
        isActive: Bool,
        expiresAt: Date?,
        durationMinutes: Int,
        remainingSeconds: Int,
        scheduledWithDeviceActivity: Bool
    ) {
        self.isActive = isActive
        self.expiresAt = expiresAt
        self.durationMinutes = durationMinutes
        self.remainingSeconds = remainingSeconds
        self.scheduledWithDeviceActivity = scheduledWithDeviceActivity
    }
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

public struct IosSelectionSummary: Equatable {
    public let apps: Int
    public let categories: Int
    public let domains: Int

    public var totalCount: Int { apps + categories + domains }

    public init(apps: Int, categories: Int, domains: Int) {
        self.apps = apps
        self.categories = categories
        self.domains = domains
    }
}

public protocol IosPlayControlAdapterProtocol {
    func currentHealth(activeChildId: String?) -> IosEnforcementHealthSnapshot
    func requestIndividualAuthorization() async throws
    func requestChildAuthorization() async throws
    func applyDefaultShields()
    func authorizeSession(sessionId: String, appTokenData: Data, durationMinutes: Int) throws
    func authorizeAllSelectedAppsForSession(sessionId: String, durationMinutes: Int) throws
    func revokeAndRestoreAllShields()
    func selectionSummary() -> IosSelectionSummary
    func drainExtensionRelockEvents() -> [[String: String]]
    func startTemporaryUnlock(durationMinutes: Int) throws -> IosTemporaryUnlockStatus
    func endTemporaryUnlockAndRelock()
    func temporaryUnlockStatus() -> IosTemporaryUnlockStatus
    @discardableResult func reconcileTemporaryUnlockIfExpired() -> Bool
}

/// Production Apple Screen Time Adapter (`FamilyControls` + `ManagedSettings` + `DeviceActivity`).
/// Supports `.individual` (parent/shared iPad or iPhone) and `.child` (Child iCloud Family Sharing),
/// shielding `applicationTokens`, `categoryTokens`, and `webDomainTokens`.
public final class AppleScreenTimePlayControlAdapter: IosPlayControlAdapterProtocol {
    public static let shared = AppleScreenTimePlayControlAdapter()

    private let hardwareVerifiedFlag: Bool
    private let sharedDefaults: UserDefaults?
    private var relockWorkItem: DispatchWorkItem?
    private var lastDeviceActivityScheduled = false

    #if canImport(FamilyControls)
    private var cachedSelection: FamilyActivitySelection?
    #endif

    public init(hardwareVerifiedFlag: Bool? = nil) {
        #if targetEnvironment(simulator)
        self.hardwareVerifiedFlag = hardwareVerifiedFlag ?? false
        #else
        self.hardwareVerifiedFlag = hardwareVerifiedFlag ?? true
        #endif
        self.sharedDefaults = UserDefaults(suiteName: IosAppGroupConstants.appGroupId)
        _ = reconcileTemporaryUnlockIfExpired()
        rescheduleInAppTimerIfNeeded()
    }

    #if canImport(FamilyControls)
    @available(iOS 16.0, *)
    public func loadSelection() -> FamilyActivitySelection {
        if let cached = cachedSelection {
            return cached
        }
        let plistData = sharedDefaults?.data(forKey: IosAppGroupConstants.selectedTokensKey)
            ?? UserDefaults.standard.data(forKey: IosAppGroupConstants.selectedTokensKey)
        if let data = plistData,
           let decoded = try? PropertyListDecoder().decode(FamilyActivitySelection.self, from: data) {
            cachedSelection = decoded
            return decoded
        }
        let legacyJsonData = sharedDefaults?.data(forKey: IosAppGroupConstants.legacySelectedTokensKey)
            ?? UserDefaults.standard.data(forKey: IosAppGroupConstants.legacySelectedTokensKey)
        if let data = legacyJsonData,
           let decoded = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) {
            cachedSelection = decoded
            return decoded
        }
        return FamilyActivitySelection()
    }

    @available(iOS 16.0, *)
    public func saveSelection(_ selection: FamilyActivitySelection) {
        cachedSelection = selection
        if let encodedPlist = try? PropertyListEncoder().encode(selection) {
            sharedDefaults?.set(encodedPlist, forKey: IosAppGroupConstants.selectedTokensKey)
            UserDefaults.standard.set(encodedPlist, forKey: IosAppGroupConstants.selectedTokensKey)
        }
        if let encodedJson = try? JSONEncoder().encode(selection) {
            sharedDefaults?.set(encodedJson, forKey: IosAppGroupConstants.legacySelectedTokensKey)
            UserDefaults.standard.set(encodedJson, forKey: IosAppGroupConstants.legacySelectedTokensKey)
        }
    }

    @available(iOS 16.0, *)
    public func applyShields(for selection: FamilyActivitySelection) {
        saveSelection(selection)
        let store = ManagedSettingsStore()
        store.shield.applications = selection.applicationTokens.isEmpty ? nil : selection.applicationTokens
        store.shield.applicationCategories = selection.categoryTokens.isEmpty
            ? nil
            : ShieldSettings.ActivityCategoryPolicy.specific(selection.categoryTokens)
        store.shield.webDomains = selection.webDomainTokens.isEmpty ? nil : selection.webDomainTokens
        store.shield.webDomainCategories = selection.categoryTokens.isEmpty
            ? nil
            : ShieldSettings.ActivityCategoryPolicy.specific(selection.categoryTokens)
    }

    @available(iOS 16.0, *)
    public func clearAllShields() {
        let store = ManagedSettingsStore()
        store.shield.applications = nil
        store.shield.applicationCategories = nil
        store.shield.webDomains = nil
        store.shield.webDomainCategories = nil
    }
    #endif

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
                    missingPermissions: ["Screen Time authorization denied — re-authorize in Screen Time Controls"]
                )
            case .notDetermined:
                return IosEnforcementHealthSnapshot(
                    status: .notConnected,
                    hardwareVerified: false,
                    activeChildId: activeChildId,
                    missingPermissions: ["Tap 'Open iOS Screen Time Controls' to authorize Screen Time on this iPad"]
                )
            @unknown default:
                return IosEnforcementHealthSnapshot(
                    status: .active,
                    hardwareVerified: hardwareVerifiedFlag,
                    activeChildId: activeChildId,
                    missingPermissions: []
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

    public func requestIndividualAuthorization() async throws {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        }
        #endif
    }

    public func requestChildAuthorization() async throws {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            try await AuthorizationCenter.shared.requestAuthorization(for: .child)
        }
        #endif
    }

    public func selectionSummary() -> IosSelectionSummary {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            let sel = loadSelection()
            return IosSelectionSummary(
                apps: sel.applicationTokens.count,
                categories: sel.categoryTokens.count,
                domains: sel.webDomainTokens.count
            )
        }
        #endif
        return IosSelectionSummary(apps: 0, categories: 0, domains: 0)
    }

    public func applyDefaultShields() {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            let selection = loadSelection()
            applyShields(for: selection)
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
            try scheduleRelock(sessionId: sessionId, tokens: [token], categories: [], durationMinutes: durationMinutes)
        }
        #endif
    }

    public func authorizeAllSelectedAppsForSession(sessionId: String, durationMinutes: Int) throws {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            sharedDefaults?.set(sessionId, forKey: IosAppGroupConstants.activeSessionKey)
            _ = try startTemporaryUnlock(durationMinutes: durationMinutes)
        }
        #endif
    }

    #if canImport(FamilyControls)
    @available(iOS 16.0, *)
    private func scheduleRelock(
        sessionId: String,
        tokens: Set<ApplicationToken>,
        categories: Set<ActivityCategoryToken>,
        durationMinutes: Int
    ) throws {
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
            applications: tokens,
            categories: categories,
            threshold: DateComponents(minute: safeMinutes)
        )
        let activityName = DeviceActivityName("sq_session_\(sessionId)")
        let eventName = DeviceActivityEvent.Name("sq_usage_cap")
        sharedDefaults?.set(sessionId, forKey: IosAppGroupConstants.activeSessionKey)
        try DeviceActivityCenter().startMonitoring(activityName, during: schedule, events: [eventName: usageEvent])
    }
    #endif

    public func revokeAndRestoreAllShields() {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            relockWorkItem?.cancel()
            relockWorkItem = nil
            lastDeviceActivityScheduled = false
            DeviceActivityCenter().stopMonitoring()
            sharedDefaults?.removeObject(forKey: IosAppGroupConstants.activeSessionKey)
            clearTemporaryUnlockStorage()
            applyDefaultShields()
        }
        #endif
    }

    private func persistedTemporaryUnlockExpiry() -> Date? {
        let ts = sharedDefaults?.double(forKey: IosAppGroupConstants.tempUnlockExpiresAtKey) ?? 0
        let stdTs = UserDefaults.standard.double(forKey: IosAppGroupConstants.tempUnlockExpiresAtKey)
        let effective = max(ts, stdTs)
        guard effective > 0 else { return nil }
        return Date(timeIntervalSince1970: effective)
    }

    private func persistedTemporaryUnlockDuration() -> Int {
        let sharedVal = sharedDefaults?.integer(forKey: IosAppGroupConstants.tempUnlockDurationMinKey) ?? 0
        let stdVal = UserDefaults.standard.integer(forKey: IosAppGroupConstants.tempUnlockDurationMinKey)
        return max(sharedVal, stdVal)
    }

    private func clearTemporaryUnlockStorage() {
        sharedDefaults?.removeObject(forKey: IosAppGroupConstants.tempUnlockExpiresAtKey)
        sharedDefaults?.removeObject(forKey: IosAppGroupConstants.tempUnlockDurationMinKey)
        UserDefaults.standard.removeObject(forKey: IosAppGroupConstants.tempUnlockExpiresAtKey)
        UserDefaults.standard.removeObject(forKey: IosAppGroupConstants.tempUnlockDurationMinKey)
    }

    private func rescheduleInAppTimerIfNeeded() {
        relockWorkItem?.cancel()
        relockWorkItem = nil
        guard let expiry = persistedTemporaryUnlockExpiry() else { return }
        let remaining = expiry.timeIntervalSinceNow
        if remaining <= 0 {
            endTemporaryUnlockAndRelock()
            return
        }
        let work = DispatchWorkItem { [weak self] in
            self?.endTemporaryUnlockAndRelock()
        }
        relockWorkItem = work
        DispatchQueue.main.asyncAfter(deadline: .now() + remaining, execute: work)
    }

    @discardableResult
    public func reconcileTemporaryUnlockIfExpired() -> Bool {
        guard let expiry = persistedTemporaryUnlockExpiry() else { return false }
        if Date() >= expiry {
            endTemporaryUnlockAndRelock()
            return true
        }
        rescheduleInAppTimerIfNeeded()
        return false
    }

    public func temporaryUnlockStatus() -> IosTemporaryUnlockStatus {
        _ = reconcileTemporaryUnlockIfExpired()
        guard let expiry = persistedTemporaryUnlockExpiry() else {
            return IosTemporaryUnlockStatus(
                isActive: false,
                expiresAt: nil,
                durationMinutes: 0,
                remainingSeconds: 0,
                scheduledWithDeviceActivity: false
            )
        }
        let rem = max(0, Int(ceil(expiry.timeIntervalSinceNow)))
        return IosTemporaryUnlockStatus(
            isActive: rem > 0,
            expiresAt: expiry,
            durationMinutes: persistedTemporaryUnlockDuration(),
            remainingSeconds: rem,
            scheduledWithDeviceActivity: lastDeviceActivityScheduled
        )
    }

    public func startTemporaryUnlock(durationMinutes: Int) throws -> IosTemporaryUnlockStatus {
        let clampedMinutes = max(1, min(durationMinutes, 240))
        let now = Date()
        let expiresAt = now.addingTimeInterval(TimeInterval(clampedMinutes * 60))

        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            let selection = loadSelection()
            // Clear shields immediately to lift the lock
            clearAllShields()

            // Persist exact wall-clock expiry
            sharedDefaults?.set(expiresAt.timeIntervalSince1970, forKey: IosAppGroupConstants.tempUnlockExpiresAtKey)
            sharedDefaults?.set(clampedMinutes, forKey: IosAppGroupConstants.tempUnlockDurationMinKey)
            UserDefaults.standard.set(expiresAt.timeIntervalSince1970, forKey: IosAppGroupConstants.tempUnlockExpiresAtKey)
            UserDefaults.standard.set(clampedMinutes, forKey: IosAppGroupConstants.tempUnlockDurationMinKey)

            // Layer 1: In-app precision auto-relock timer
            rescheduleInAppTimerIfNeeded()

            // Layer 2: Out-of-process OS DeviceActivity monitor so shields restore even if app is closed
            let activityName = DeviceActivityName(IosAppGroupConstants.tempUnlockActivityName)
            let center = DeviceActivityCenter()
            center.stopMonitoring([activityName])

            var scheduledOS = false
            if !selection.applicationTokens.isEmpty || !selection.categoryTokens.isEmpty || !selection.webDomainTokens.isEmpty {
                let intervalMinutes = max(15, clampedMinutes) // Apple DeviceActivity requires >= 15m interval
                let intervalEnd = now.addingTimeInterval(TimeInterval(intervalMinutes * 60))
                let cal = Calendar.current
                let startComps = cal.dateComponents([.hour, .minute, .second], from: now)
                let endComps = cal.dateComponents([.hour, .minute, .second], from: intervalEnd)

                let schedule = DeviceActivitySchedule(
                    intervalStart: startComps,
                    intervalEnd: endComps,
                    repeats: false
                )
                let usageEvent = DeviceActivityEvent(
                    applications: selection.applicationTokens,
                    categories: selection.categoryTokens,
                    webDomains: selection.webDomainTokens,
                    threshold: DateComponents(minute: clampedMinutes)
                )
                let eventName = DeviceActivityEvent.Name("sq_temp_unlock_cap")
                do {
                    try center.startMonitoring(activityName, during: schedule, events: [eventName: usageEvent])
                    scheduledOS = true
                } catch {
                    scheduledOS = false
                }
            }
            lastDeviceActivityScheduled = scheduledOS
        }
        #endif

        return temporaryUnlockStatus()
    }

    public func endTemporaryUnlockAndRelock() {
        relockWorkItem?.cancel()
        relockWorkItem = nil
        lastDeviceActivityScheduled = false
        clearTemporaryUnlockStorage()
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            let activityName = DeviceActivityName(IosAppGroupConstants.tempUnlockActivityName)
            DeviceActivityCenter().stopMonitoring([activityName])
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
