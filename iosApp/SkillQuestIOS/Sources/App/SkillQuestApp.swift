import SwiftUI

/// Age-adaptive SwiftUI design tokens mirrored 1:1 from `content/design-tokens/tokens.json`
/// and `SkillQuestDesignTokens.kt` (Phase 0B Foundation).
public enum AgeThemeSegment: String, CaseIterable, Identifiable {
    case explorer4To6 = "EXPLORER_4_6"
    case builder6To7 = "BUILDER_6_7"
    case adventurer7To9 = "ADVENTURER_7_9"
    case pioneer10To11 = "PIONEER_10_11"
    case champion10To13 = "CHAMPION_10_13"
    case parentControl = "PARENT_CONTROL"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .explorer4To6: return "Explorer (Ages 4-5)"
        case .builder6To7: return "Builder (Ages 6-7)"
        case .adventurer7To9: return "Adventurer (Ages 8-9)"
        case .pioneer10To11: return "Pioneer (Ages 10-11)"
        case .champion10To13: return "Champion (Ages 12-13)"
        case .parentControl: return "Parent Control Center"
        }
    }

    public var minTouchTargetPt: CGFloat {
        switch self {
        case .explorer4To6: return 64
        case .builder6To7: return 58
        case .adventurer7To9: return 52
        case .pioneer10To11: return 48
        case .champion10To13, .parentControl: return 44
        }
    }

    public var cornerRadiusPt: CGFloat {
        switch self {
        case .explorer4To6: return 24
        case .builder6To7: return 20
        case .adventurer7To9: return 18
        case .pioneer10To11: return 15
        case .champion10To13: return 12
        case .parentControl: return 10
        }
    }
}

/// Honest iOS PlayControl status surfaced in Phase 0B/1 before FamilyControls entitlement & hardware verification.
public enum IosEnforcementStatus: String {
    case notSupported = "NOT_SUPPORTED"
    case notConnected = "NOT_CONNECTED"
    case permissionsMissing = "PERMISSIONS_MISSING"
    case active = "ACTIVE"
    case degraded = "DEGRADED"
}

public struct SkillQuestIOSRootView: View {
    @State private var selectedTab: Int = 0
    private let enforcementStatus: IosEnforcementStatus = .notConnected

    public init() {}

    public var body: some View {
        #if canImport(SkillQuestShared)
        SkillQuestLiveRootView()
        #else
        TabView(selection: $selectedTab) {
            foundationCard(
                title: "Home",
                detail: "Phase 0B iOS SwiftUI Shell ready. Connects to SkillQuestShared XCFramework (SKIE) on macOS Xcode build."
            )
            .tabItem { Label("Home", systemImage: "house.fill") }
            .tag(0)

            foundationCard(
                title: "Explore Worlds",
                detail: "Math Kingdom · Word Explorer · Science Galaxy · Logic Universe (Phase 1 Native Template Renderers)."
            )
            .tabItem { Label("Explore Worlds", systemImage: "safari.fill") }
            .tag(1)

            foundationCard(
                title: "My Progress",
                detail: "Academic Skill Mastery is tracked independently of Game Level."
            )
            .tabItem { Label("My Progress", systemImage: "chart.line.uptrend.xyaxis") }
            .tag(2)

            foundationCard(
                title: "Rewards Store",
                detail: "App-Time Enforcement Status: \(enforcementStatus.rawValue). Disabled until FamilyControls + ManagedSettings + DeviceActivity pass HW-01...HW-10 on physical iPhone/iPad."
            )
            .tabItem { Label("Rewards Store", systemImage: "gift.fill") }
            .tag(3)

            foundationCard(
                title: "My Profile",
                detail: "Age-adaptive themes (Explorer 4-6, Adventurer 7-9, Champion 10-13) & Parent Mode PIN gate."
            )
            .tabItem { Label("My Profile", systemImage: "person.crop.circle.fill") }
            .tag(4)
        }
        #endif
    }

    @ViewBuilder
    private func foundationCard(title: String, detail: String) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(title)
                .font(.title.bold())
            Text(detail)
                .font(.body)
                .foregroundStyle(.secondary)
            Spacer()
        }
        .padding(24)
    }
}

@main
struct SkillQuestIOSApp: App {
    var body: some Scene {
        WindowGroup {
            SkillQuestIOSRootView()
        }
    }
}
