import SwiftUI
import Combine

#if canImport(SkillQuestShared)
import SkillQuestShared

private struct DomainFailureError: LocalizedError {
    let message: String
    var errorDescription: String? { message }
}

private func unwrap<T: AnyObject>(_ result: DomainResult<T>) -> Result<T, DomainFailureError> {
    if let success = result as? DomainResultSuccess<T>, let value = success.value {
        return .success(value)
    }
    if let failure = result as? DomainResultFailure {
        return .failure(DomainFailureError(message: failure.error.message))
    }
    return .failure(DomainFailureError(message: "Unexpected domain response."))
}

private extension Color {
    init(argbHex: Int64) {
        let a = Double((argbHex >> 24) & 0xFF) / 255.0
        let r = Double((argbHex >> 16) & 0xFF) / 255.0
        let g = Double((argbHex >> 8) & 0xFF) / 255.0
        let b = Double(argbHex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }
}

private struct AvatarPresetInfo: Identifiable {
    let key: String
    let label: String
    let emoji: String
    let colors: [Color]
    var id: String { key }
}

private let iosAvatarPresets: [AvatarPresetInfo] = [
    AvatarPresetInfo(key: "fox-explorer", label: "Fox Explorer", emoji: "🦊", colors: [.orange, .pink]),
    AvatarPresetInfo(key: "owl-scholar", label: "Owl Scholar", emoji: "🦉", colors: [.purple, .indigo]),
    AvatarPresetInfo(key: "astro-nova", label: "Astro Nova", emoji: "🚀", colors: [.blue, .cyan]),
    AvatarPresetInfo(key: "knight-valor", label: "Knight Valor", emoji: "🛡️", colors: [.red, .orange]),
    AvatarPresetInfo(key: "robo-spark", label: "Robo Spark", emoji: "🤖", colors: [.teal, .mint]),
    AvatarPresetInfo(key: "dolphin-wave", label: "Dolphin Wave", emoji: "🐬", colors: [.cyan, .blue])
]

private func avatarInfo(_ key: String) -> AvatarPresetInfo {
    iosAvatarPresets.first(where: { $0.key == key }) ?? iosAvatarPresets[0]
}

private func worldColors(slug: String) -> [Color] {
    switch slug {
    case "math-kingdom": return [Color(red: 1.0, green: 0.58, blue: 0.12), Color(red: 0.95, green: 0.30, blue: 0.24)]
    case "word-explorer": return [Color(red: 0.06, green: 0.74, blue: 0.52), Color(red: 0.04, green: 0.56, blue: 0.56)]
    case "science-galaxy": return [Color(red: 0.22, green: 0.44, blue: 0.98), Color(red: 0.04, green: 0.68, blue: 0.92)]
    case "logic-universe": return [Color(red: 0.56, green: 0.28, blue: 0.96), Color(red: 0.86, green: 0.25, blue: 0.66)]
    case "brain-teaser-arena": return [Color(red: 0.96, green: 0.32, blue: 0.48), Color(red: 0.98, green: 0.64, blue: 0.12)]
    default: return [.blue, .purple]
    }
}

private func worldIcon(slug: String) -> String {
    switch slug {
    case "math-kingdom": return "crown.fill"
    case "word-explorer": return "book.closed.fill"
    case "science-galaxy": return "sparkles"
    case "logic-universe": return "puzzlepiece.extension.fill"
    case "brain-teaser-arena": return "brain.head.profile"
    default: return "star.fill"
    }
}

private func ageHeroGradient(for group: AgeGroup) -> LinearGradient {
    switch group {
    case .explorer46:
        return LinearGradient(
            colors: [Color(red: 1.0, green: 0.42, blue: 0.21), Color(red: 1.0, green: 0.66, blue: 0.18)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    case .builder67:
        return LinearGradient(
            colors: [Color(red: 0.05, green: 0.72, blue: 0.52), Color(red: 0.08, green: 0.62, blue: 0.88)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    case .adventurer79:
        return LinearGradient(
            colors: [Color(red: 0.18, green: 0.44, blue: 0.96), Color(red: 0.54, green: 0.30, blue: 0.96)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    case .pioneer1011:
        return LinearGradient(
            colors: [Color(red: 0.52, green: 0.24, blue: 0.94), Color(red: 0.92, green: 0.28, blue: 0.58)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    case .champion1013:
        return LinearGradient(
            colors: [Color(red: 0.06, green: 0.54, blue: 0.82), Color(red: 0.44, green: 0.24, blue: 0.86)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    default:
        return LinearGradient(colors: [.blue, .purple], startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

private func cardThemeGradient(themeId: String?, ageGroup: AgeGroup) -> LinearGradient {
    switch themeId {
    case "theme-volcano":
        return LinearGradient(
            colors: [Color(red: 0.98, green: 0.34, blue: 0.14), Color(red: 0.86, green: 0.14, blue: 0.48)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    case "theme-ocean":
        return LinearGradient(
            colors: [Color(red: 0.02, green: 0.70, blue: 0.68), Color(red: 0.09, green: 0.36, blue: 0.92)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    case "theme-nebula":
        return LinearGradient(
            colors: [Color(red: 0.36, green: 0.16, blue: 0.88), Color(red: 0.84, green: 0.20, blue: 0.68)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    case "theme-aurora":
        return LinearGradient(
            colors: [Color(red: 0.06, green: 0.78, blue: 0.54), Color(red: 0.98, green: 0.66, blue: 0.16), Color(red: 0.92, green: 0.26, blue: 0.62)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    default:
        return ageHeroGradient(for: ageGroup)
    }
}

private func ageThemeSegment(for group: AgeGroup) -> AgeThemeSegment {
    switch group {
    case .explorer46: return .explorer4To6
    case .builder67: return .builder6To7
    case .adventurer79: return .adventurer7To9
    case .pioneer1011: return .pioneer10To11
    case .champion1013: return .champion10To13
    default: return .adventurer7To9
    }
}

private func templateKind(for id: TemplateId) -> IosGameTemplateKind {
    switch id {
    case .quizAdventure: return .quizAdventure
    case .visualBuilder: return .visualBuilder
    case .spellingReading: return .spellingReading
    case .logicPuzzle: return .logicPuzzle
    default: return .quizAdventure
    }
}

private func difficultyColor(_ difficulty: Difficulty) -> Color {
    switch difficulty {
    case .easy: return Color(red: 0.06, green: 0.72, blue: 0.50)
    case .medium: return Color(red: 0.96, green: 0.60, blue: 0.08)
    case .hard: return Color(red: 0.88, green: 0.22, blue: 0.42)
    default: return .blue
    }
}

enum SkillQuestRoute {
    case firstRunSetup
    case profilePicker
    case parentPinGate
    case parentDashboard(ParentContext)
    case childShell(ChildContext, ChildSummary)
}

private final class LiveIosScreenTimeBridge: IosScreenTimeBridge {
    private let adapter = AppleScreenTimePlayControlAdapter.shared

    func currentStatusName() -> String {
        adapter.currentHealth(activeChildId: nil).status.rawValue
    }

    func isHardwareVerified() -> Bool {
        adapter.currentHealth(activeChildId: nil).hardwareVerified
    }

    func missingPermissions() -> [String] {
        adapter.currentHealth(activeChildId: nil).missingPermissions
    }

    func applyDefaultShields() -> Bool {
        adapter.applyDefaultShields()
        return true
    }

    func authorizeSession(sessionId: String, durationMinutes: Int32) -> Bool {
        do {
            try adapter.authorizeAllSelectedAppsForSession(sessionId: sessionId, durationMinutes: Int(durationMinutes))
            return true
        } catch {
            return false
        }
    }

    func revokeAndRestoreAllShields() -> Bool {
        adapter.revokeAndRestoreAllShields()
        return true
    }
}

@MainActor
final class SkillQuestAppStore: ObservableObject {
    let authority: LocalAuthority
    private let playControlModeKey = "com.skillquest.playcontrol.mode_playcontrol_enabled"

    #if SKILLQUEST_LITE
    let isLiteEdition: Bool = true
    #else
    let isLiteEdition: Bool = false
    #endif

    @Published var family: FamilySummary?
    @Published var children: [ChildSummary] = []
    @Published var route: SkillQuestRoute = .firstRunSetup
    @Published var statusBanner: String?
    @Published var playControlEnabled: Bool {
        didSet {
            UserDefaults.standard.set(playControlEnabled, forKey: playControlModeKey)
        }
    }

    init() {
        #if SKILLQUEST_LITE
        self.playControlEnabled = false
        #else
        if UserDefaults.standard.object(forKey: "com.skillquest.playcontrol.mode_playcontrol_enabled") == nil {
            self.playControlEnabled = true
        } else {
            self.playControlEnabled = UserDefaults.standard.bool(forKey: "com.skillquest.playcontrol.mode_playcontrol_enabled")
        }
        #endif

        let packJson: String? = Bundle.main.url(forResource: "pack", withExtension: "json")
            .flatMap { try? String(contentsOf: $0, encoding: .utf8) }
        #if DEBUG
        let iterations: Int32 = 10_000
        #else
        let iterations: Int32 = 310_000
        #endif
        let auth = IosAuthorityFactory.shared.create(
            bundledPackJson: packJson,
            pinPbkdf2Iterations: iterations,
            screenTimeBridge: LiveIosScreenTimeBridge()
        )
        self.authority = auth
        reloadFamilyState()
        self.route = (self.family == nil) ? .firstRunSetup : .profilePicker

        Task {
            _ = try? await auth.reconcilePendingSessions()
            _ = auth.family.checkAndRecordClockHealth()
        }
    }

    func reloadFamilyState() {
        let current = authority.family.getConfiguredFamily()
        self.family = current
        if let fam = current {
            self.children = authority.family.listChildren(familyId: fam.id)
        } else {
            self.children = []
        }
    }

    func setupFamily(familyName: String, timezone: String, parentName: String, pin: String) async {
        do {
            let res = try await authority.family.setupFamily(
                familyName: familyName,
                timezone: timezone,
                parentDisplayName: parentName,
                parentPin: pin
            )
            switch unwrap(res) {
            case .success:
                statusBanner = nil
                reloadFamilyState()
                route = .profilePicker
            case .failure(let err):
                statusBanner = err.message
            }
        } catch {
            statusBanner = error.localizedDescription
        }
    }

    func selectChild(_ child: ChildSummary) async {
        guard let fam = family else { return }
        do {
            let res = try await authority.family.selectChildProfile(familyId: fam.id, childId: child.id)
            switch unwrap(res) {
            case .success(let ctx):
                statusBanner = nil
                route = .childShell(ctx, child)
            case .failure(let err):
                statusBanner = err.message
            }
        } catch {
            statusBanner = error.localizedDescription
        }
    }

    func verifyParentPin(_ pin: String) {
        let res = authority.family.verifyParentPin(pin: pin)
        switch unwrap(res) {
        case .success(let ctx):
            statusBanner = nil
            route = .parentDashboard(ctx)
        case .failure(let err):
            statusBanner = err.message
        }
    }
}

public struct SkillQuestLiveRootView: View {
    @StateObject private var store = SkillQuestAppStore()
    @Environment(\.scenePhase) private var scenePhase

    public init() {}

    public var body: some View {
        Group {
            switch store.route {
            case .firstRunSetup:
                IosFirstRunSetupView(store: store)
            case .profilePicker:
                IosProfilePickerView(store: store)
            case .parentPinGate:
                IosParentPinGateView(store: store)
            case .parentDashboard(let parentCtx):
                IosParentDashboardView(store: store, parentContext: parentCtx)
            case .childShell(let childCtx, let summary):
                IosChildFiveTabShellView(store: store, childContext: childCtx, initialChild: summary)
            }
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                AppleScreenTimePlayControlAdapter.shared.reconcileTemporaryUnlockIfExpired()
            }
        }
    }
}

// MARK: - Reusable Visual Components

private struct AvatarMedallion: View {
    let avatarKey: String
    let size: CGFloat
    var accessoryEmoji: String? = nil

    var body: some View {
        let info = avatarInfo(avatarKey)
        ZStack(alignment: .topTrailing) {
            ZStack {
                Circle()
                    .fill(LinearGradient(colors: info.colors, startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: size, height: size)
                    .shadow(color: info.colors[0].opacity(0.35), radius: 6, y: 3)
                Text(info.emoji)
                    .font(.system(size: size * 0.54))
            }
            if let acc = accessoryEmoji {
                Text(acc)
                    .font(.system(size: max(14, size * 0.34)))
                    .padding(3)
                    .background(Circle().fill(.white).shadow(color: .black.opacity(0.2), radius: 3, y: 1))
                    .offset(x: 5, y: -5)
            }
        }
    }
}

private struct TokenPillBadge: View {
    let amount: Int64
    let prefix: String
    let compact: Bool

    init(amount: Int64, prefix: String = "", compact: Bool = false) {
        self.amount = amount
        self.prefix = prefix
        self.compact = compact
    }

    var body: some View {
        HStack(spacing: 5) {
            Text("🪙")
                .font(compact ? .caption : .subheadline)
            Text("\(prefix)\(amount)")
                .font(compact ? .caption.weight(.heavy) : .subheadline.weight(.heavy))
                .foregroundStyle(Color(red: 0.45, green: 0.25, blue: 0.0))
        }
        .padding(.horizontal, compact ? 10 : 12)
        .padding(.vertical, compact ? 5 : 7)
        .background(
            LinearGradient(
                colors: [Color(red: 1.0, green: 0.90, blue: 0.42), Color(red: 1.0, green: 0.74, blue: 0.16)],
                startPoint: .topLeading, endPoint: .bottomTrailing
            )
        )
        .clipShape(Capsule())
        .shadow(color: .orange.opacity(0.25), radius: 4, y: 2)
    }
}

private struct DifficultyPill: View {
    let difficulty: Difficulty

    var body: some View {
        let color = difficultyColor(difficulty)
        HStack(spacing: 4) {
            Image(systemName: difficulty == .hard ? "flame.fill" : (difficulty == .medium ? "bolt.fill" : "leaf.fill"))
                .font(.caption2.bold())
            Text(difficulty.name)
                .font(.caption2.weight(.heavy))
        }
        .foregroundStyle(.white)
        .padding(.horizontal, 9)
        .padding(.vertical, 4)
        .background(color)
        .clipShape(Capsule())
    }
}

// MARK: - First Run Setup

private struct IosFirstRunSetupView: View {
    @ObservedObject var store: SkillQuestAppStore
    @State private var familyName = "Clocky the Finder Family"
    @State private var timezone = TimeZone.current.identifier
    @State private var parentName = "Parent"
    @State private var pin = ""
    @State private var enablePlayControl = true
    @State private var isSubmitting = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    // Colorful Hero Banner
                    VStack(spacing: 10) {
                        ZStack {
                            Circle()
                                .fill(.white.opacity(0.22))
                                .frame(width: 72, height: 72)
                            Text("🌟")
                                .font(.system(size: 38))
                        }
                        Text(enablePlayControl && !store.isLiteEdition ? "Clocky the Finder + PlayControl" : "Clocky the Finder")
                            .font(.title2.weight(.heavy))
                            .foregroundStyle(.white)
                        Text(
                            enablePlayControl && !store.isLiteEdition
                                ? "Learn through quests, earn tokens, and unlock playtime safely on-device."
                                : "Fun math, word, science & logic quests with evolving mascots and avatar rewards!"
                        )
                            .font(.subheadline)
                            .multilineTextAlignment(.center)
                            .foregroundStyle(.white.opacity(0.92))
                        HStack(spacing: 8) {
                            Label("No Ads", systemImage: "hand.raised.slash.fill")
                            Text("·")
                            Label("No Tracking", systemImage: "lock.shield.fill")
                            Text("·")
                            Label("Offline", systemImage: "wifi.slash")
                        }
                        .font(.caption2.weight(.heavy))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(.white.opacity(0.20))
                        .clipShape(Capsule())
                    }
                    .padding(24)
                    .frame(maxWidth: .infinity)
                    .background(
                        LinearGradient(
                            colors: [Color(red: 0.25, green: 0.44, blue: 0.98), Color(red: 0.58, green: 0.27, blue: 0.96), Color(red: 0.96, green: 0.36, blue: 0.56)],
                            startPoint: .topLeading, endPoint: .bottomTrailing
                        )
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 24))
                    .shadow(color: .purple.opacity(0.25), radius: 12, y: 6)

                    if let err = store.statusBanner {
                        Text(err)
                            .foregroundStyle(.white)
                            .font(.footnote.bold())
                            .padding(12)
                            .frame(maxWidth: .infinity)
                            .background(Color.red)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    }

                    // Mode Selector Card
                    VStack(alignment: .leading, spacing: 10) {
                        Text("CHOOSE YOUR EXPERIENCE")
                            .font(.caption.weight(.heavy))
                            .foregroundStyle(.secondary)

                        modeOptionButton(
                            emoji: "🌟",
                            title: "Learning & Avatar Rewards",
                            badge: "Recommended",
                            subtitle: "Quests, evolving mascots, avatar gear/badges/themes & custom family rewards. Ready in 30 seconds!",
                            isSelected: !enablePlayControl || store.isLiteEdition
                        ) {
                            enablePlayControl = false
                        }

                        if !store.isLiteEdition {
                            modeOptionButton(
                                emoji: "🛡️",
                                title: "Learning + Screen Time Control",
                                badge: "Optional",
                                subtitle: "Also enables Screen Time app-time redemptions, schedules, and emergency lock controls.",
                                isSelected: enablePlayControl
                            ) {
                                enablePlayControl = true
                            }
                        }
                    }
                    .padding(18)
                    .background(Color(.systemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 20))
                    .shadow(color: .black.opacity(0.06), radius: 8, y: 3)

                    VStack(alignment: .leading, spacing: 14) {
                        Text("FAMILY DETAILS")
                            .font(.caption.weight(.heavy))
                            .foregroundStyle(.secondary)
                        TextField("Family Name", text: $familyName)
                            .textFieldStyle(.roundedBorder)
                        TextField("IANA Timezone", text: $timezone)
                            .textFieldStyle(.roundedBorder)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                        TextField("Parent / Guardian Name", text: $parentName)
                            .textFieldStyle(.roundedBorder)

                        Divider().padding(.vertical, 4)

                        Text("PARENT MODE PIN (6–12 DIGITS)")
                            .font(.caption.weight(.heavy))
                            .foregroundStyle(.secondary)
                        SecureField("Enter 6–12 digit PIN", text: $pin)
                            .textFieldStyle(.roundedBorder)
                            .keyboardType(.numberPad)
                            .onChange(of: pin) { newValue in
                                pin = String(newValue.filter(\.isNumber).prefix(12))
                            }
                    }
                    .padding(20)
                    .background(Color(.systemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 20))
                    .shadow(color: .black.opacity(0.06), radius: 8, y: 3)

                    Button {
                        isSubmitting = true
                        store.playControlEnabled = store.isLiteEdition ? false : enablePlayControl
                        Task {
                            await store.setupFamily(
                                familyName: familyName,
                                timezone: timezone,
                                parentName: parentName,
                                pin: pin
                            )
                            isSubmitting = false
                        }
                    } label: {
                        HStack {
                            Spacer()
                            if isSubmitting {
                                ProgressView().tint(.white)
                            } else {
                                Image(systemName: "sparkles")
                                Text("Start Our Family Adventure")
                                    .font(.headline.weight(.bold))
                            }
                            Spacer()
                        }
                        .foregroundStyle(.white)
                        .padding(.vertical, 16)
                        .background(
                            LinearGradient(
                                colors: (isSubmitting || pin.count < 6)
                                    ? [Color.gray.opacity(0.45), Color.gray.opacity(0.45)]
                                    : [Color(red: 1.0, green: 0.45, blue: 0.18), Color(red: 0.96, green: 0.25, blue: 0.45)],
                                startPoint: .leading, endPoint: .trailing
                            )
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 16))
                        .shadow(color: pin.count < 6 ? .clear : .orange.opacity(0.35), radius: 8, y: 4)
                    }
                    .disabled(isSubmitting || pin.count < 6 || familyName.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                .padding(20)
            }
            .background(
                LinearGradient(
                    colors: [Color(red: 0.95, green: 0.97, blue: 1.0), Color(red: 0.99, green: 0.95, blue: 0.98)],
                    startPoint: .top, endPoint: .bottom
                )
                .ignoresSafeArea()
            )
            .navigationTitle("Welcome")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func modeOptionButton(
        emoji: String,
        title: String,
        badge: String,
        subtitle: String,
        isSelected: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(alignment: .top, spacing: 12) {
                Text(emoji)
                    .font(.title2)
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(title)
                            .font(.subheadline.weight(.heavy))
                            .foregroundStyle(.primary)
                        Text(badge)
                            .font(.caption2.weight(.heavy))
                            .foregroundStyle(isSelected ? .white : .indigo)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(isSelected ? Color.indigo : Color.indigo.opacity(0.14))
                            .clipShape(Capsule())
                    }
                    Text(subtitle)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.leading)
                }
                Spacer()
                Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                    .font(.title3)
                    .foregroundStyle(isSelected ? .indigo : .secondary)
            }
            .padding(12)
            .background(isSelected ? Color.indigo.opacity(0.08) : Color(.secondarySystemBackground))
            .overlay(
                RoundedRectangle(cornerRadius: 14)
                    .stroke(isSelected ? Color.indigo : Color.clear, lineWidth: 2)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14))
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Profile Picker

private struct IosProfilePickerView: View {
    @ObservedObject var store: SkillQuestAppStore

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    // Colorful Hero Card
                    HStack(spacing: 14) {
                        ZStack {
                            Circle()
                                .fill(.white.opacity(0.22))
                                .frame(width: 56, height: 56)
                            Text("🏰")
                                .font(.system(size: 30))
                        }
                        VStack(alignment: .leading, spacing: 4) {
                            let displayFamily = (store.family?.displayName).map { $0 == "SkillQuest Family" ? "Clocky the Finder Family" : $0 } ?? "Clocky the Finder Family"
                            Text(displayFamily)
                                .font(.title2.weight(.heavy))
                                .foregroundStyle(.white)
                            Text("Choose your explorer to jump into the worlds!")
                                .font(.subheadline)
                                .foregroundStyle(.white.opacity(0.9))
                        }
                        Spacer()
                    }
                    .padding(20)
                    .background(
                        LinearGradient(
                            colors: [Color(red: 0.20, green: 0.48, blue: 0.98), Color(red: 0.56, green: 0.28, blue: 0.96)],
                            startPoint: .topLeading, endPoint: .bottomTrailing
                        )
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 22))
                    .shadow(color: .indigo.opacity(0.25), radius: 10, y: 5)

                    if let banner = store.statusBanner {
                        Text(banner)
                            .font(.footnote.bold())
                            .foregroundStyle(.red)
                    }

                    if store.children.isEmpty {
                        VStack(alignment: .leading, spacing: 12) {
                            Text("No child profiles yet")
                                .font(.headline.bold())
                            Text("Open Parent Mode to add your first child profile with age-adaptive worlds and starter rewards.")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            Button {
                                store.statusBanner = nil
                                store.route = .parentPinGate
                            } label: {
                                Label("Open Parent Mode", systemImage: "lock.open.fill")
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(.indigo)
                        }
                        .padding(20)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color(.systemBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 20))
                        .shadow(color: .black.opacity(0.06), radius: 8, y: 3)
                    } else {
                        ForEach(store.children, id: \.id) { child in
                            let palette = SkillQuestDesignTokens.shared.forAgeGroup(ageGroup: child.ageGroup)
                            let av = avatarInfo(child.avatarPresetId)
                            let equipped = store.family.map { store.authority.cosmetics.getEquippedCosmetics(familyId: $0.id, childId: child.id) }
                            HStack(spacing: 14) {
                                AvatarMedallion(avatarKey: child.avatarPresetId, size: 58, accessoryEmoji: equipped?.accessoryEmoji)
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(child.displayName)
                                        .font(.title3.weight(.heavy))
                                        .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                                    Text("\(av.label) · Grade \(child.gradeLevel)")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                                    HStack(spacing: 6) {
                                        Text(palette.label)
                                            .font(.caption2.weight(.bold))
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 3)
                                            .background(Color(argbHex: palette.primaryHex).opacity(0.16))
                                            .foregroundStyle(Color(argbHex: palette.primaryHex))
                                            .clipShape(Capsule())
                                        Text(child.gameLevel == 0 ? "Starter" : "Lv.\(child.gameLevel)")
                                            .font(.caption2.weight(.heavy))
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 3)
                                            .background(Color(argbHex: palette.tokenGoldHex).opacity(0.2))
                                            .foregroundStyle(Color(argbHex: palette.tokenGoldHex))
                                            .clipShape(Capsule())
                                        if let badgeLabel = equipped?.titleBadgeLabel, let badgeEmoji = equipped?.titleBadgeEmoji {
                                            Text("\(badgeEmoji) \(badgeLabel)")
                                                .font(.caption2.weight(.heavy))
                                                .padding(.horizontal, 8)
                                                .padding(.vertical, 3)
                                                .background(Color.purple.opacity(0.16))
                                                .foregroundStyle(.purple)
                                                .clipShape(Capsule())
                                        }
                                    }
                                }
                                Spacer()
                                Button {
                                    Task { await store.selectChild(child) }
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "play.fill")
                                        Text("Play")
                                    }
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 18)
                                    .frame(minHeight: max(CGFloat(palette.minTouchTargetDp), 48))
                                    .background(ageHeroGradient(for: child.ageGroup))
                                    .clipShape(Capsule())
                                    .shadow(color: Color(argbHex: palette.primaryHex).opacity(0.35), radius: 5, y: 2)
                                }
                                .buttonStyle(.plain)
                            }
                            .padding(16)
                            .background(Color(argbHex: palette.surfaceHex))
                            .overlay(
                                RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp))
                                    .stroke(Color(argbHex: palette.primaryHex).opacity(0.28), lineWidth: 1.5)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp)))
                            .shadow(color: .black.opacity(0.07), radius: 8, y: 3)
                        }
                    }
                }
                .padding(20)
            }
            .background(
                LinearGradient(
                    colors: [Color(red: 0.94, green: 0.97, blue: 1.0), Color(red: 1.0, green: 0.97, blue: 0.93)],
                    startPoint: .top, endPoint: .bottom
                )
                .ignoresSafeArea()
            )
            .navigationTitle("Clocky the Finder")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        store.statusBanner = nil
                        store.route = .parentPinGate
                    } label: {
                        Label("Parent Mode", systemImage: "lock.fill")
                            .font(.subheadline.weight(.semibold))
                    }
                }
            }
        }
    }
}

// MARK: - Parent PIN Gate

private struct IosParentPinGateView: View {
    @ObservedObject var store: SkillQuestAppStore
    @State private var pin = ""

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack(spacing: 12) {
                        Image(systemName: "lock.shield.fill")
                            .font(.title)
                            .foregroundStyle(.indigo)
                        Text("Protected by device-peppered PBKDF2-SHA256 (5 failed tries locks for 15 minutes).")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }

                if let err = store.statusBanner {
                    Section {
                        Text(err)
                            .foregroundStyle(.red)
                            .font(.footnote.bold())
                    }
                }

                Section("Enter 6–12 Digit Parent PIN") {
                    SecureField("Parent PIN", text: $pin)
                        .keyboardType(.numberPad)
                        .onChange(of: pin) { newValue in
                            pin = String(newValue.filter(\.isNumber).prefix(12))
                        }
                }

                Section {
                    Button {
                        store.verifyParentPin(pin)
                    } label: {
                        HStack {
                            Spacer()
                            Label("Unlock Parent Mode", systemImage: "lock.open.fill")
                                .font(.headline)
                            Spacer()
                        }
                    }
                    .disabled(pin.count < 6)
                }
            }
            .navigationTitle("Parent Mode")
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Back") {
                        store.statusBanner = nil
                        store.route = .profilePicker
                    }
                }
            }
        }
    }
}

// MARK: - Parent Control Center

private struct IdentifiableChildBox: Identifiable {
    let child: ChildSummary
    var id: String { child.id }
}

private struct IosParentDashboardView: View {
    @ObservedObject var store: SkillQuestAppStore
    let parentContext: ParentContext

    @State private var selectedTab = 0
    @State private var feedback: String?
    @State private var overview: ParentOverviewMetrics?
    @State private var health: EnforcementHealth?
    @State private var pendingRequests: [RedemptionItemView] = []
    @State private var auditEntries: [AuditLogEntry] = []
    @State private var childProgressMap: [String: ChildProgressOverview] = [:]
    @State private var childDifficultiesMap: [String: [Difficulty]] = [:]
    @State private var childWorldsGateMap: [String: Int] = [:]
    @State private var childHorizons: [ChildLevelHorizonView] = []
    @State private var githubRepo = "modadugu/AshwathGame"
    @State private var githubBranch = "main"
    @State private var showRepoSettings = false
    @State private var isRefreshingLevels = false
    @State private var lastRefreshReport: ContentRefreshReportView?

    @State private var childName = ""
    @State private var birthYear = "2018"
    @State private var gradeLevel = "2"
    @State private var selectedAgeGroup: AgeGroup = .adventurer79
    @State private var newChildDifficulties: [Difficulty] = [.easy, .medium, .hard]

    @State private var newRewardTitle = ""
    @State private var newRewardCost = "100"
    @State private var quickUnlockMinutesText = "15"
    @State private var tempUnlockStatus: IosTemporaryUnlockStatus = AppleScreenTimePlayControlAdapter.shared.temporaryUnlockStatus()
    private let tempUnlockTicker = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    @State private var childDailyLimitMap: [String: Int64] = [:]
    @State private var childScheduleModeMap: [String: String] = [:]
    @State private var editingChild: ChildSummary?
    @State private var editChildName = ""
    @State private var editChildGrade = ""
    @State private var editChildAgeGroup: AgeGroup = .adventurer79
    @State private var showChangePinCard = false
    @State private var currentPinInput = ""
    @State private var newPinInput = ""

    private func refreshAll() async {
        let auth = store.authority
        health = try? await auth.getDeviceEnforcementHealth()
        if let ovRes = try? await auth.rewards.getParentOverviewMetrics(parentContext: parentContext),
           case .success(let ov) = unwrap(ovRes) {
            overview = ov
        }
        if case .success(let pend) = unwrap(auth.rewards.listPendingRedemptionsForParent(parentContext: parentContext)) {
            pendingRequests = pend as? [RedemptionItemView] ?? []
        }
        if case .success(let logs) = unwrap(auth.family.listAuditLogs(parentContext: parentContext, limit: 25, offset: 0)) {
            auditEntries = logs as? [AuditLogEntry] ?? []
        }
        store.reloadFamilyState()
        var map: [String: ChildProgressOverview] = [:]
        var diffMap: [String: [Difficulty]] = [:]
        var gateMap: [String: Int] = [:]
        var dailyMap: [String: Int64] = [:]
        var schedMap: [String: String] = [:]
        for child in store.children {
            if case .success(let prog) = unwrap(auth.skills.getChildProgressOverview(familyId: parentContext.familyId, childId: child.id)) {
                map[child.id] = prog
            }
            diffMap[child.id] = auth.family.getChildAllowedDifficulties(familyId: parentContext.familyId, childId: child.id)
            gateMap[child.id] = Int(auth.family.getRequiredWorldsPerLevel(familyId: parentContext.familyId, childId: child.id))
            if case .success(let pol) = unwrap(auth.family.getParentalPolicy(familyId: parentContext.familyId, childId: child.id)) {
                dailyMap[child.id] = pol.maxDailyMinutes
            }
            let scheds = auth.playControl.listSchedulesForChild(familyId: parentContext.familyId, childId: child.id)
            if scheds.isEmpty {
                schedMap[child.id] = "ANYTIME"
            } else if scheds.first?.startLocal == "15:00" && scheds.first?.endLocal == "20:00" {
                schedMap[child.id] = "3TO8"
            } else if scheds.first?.startLocal == "16:00" && scheds.first?.endLocal == "19:00" {
                schedMap[child.id] = "4TO7"
            } else {
                schedMap[child.id] = "CUSTOM"
            }
        }
        childProgressMap = map
        childDifficultiesMap = diffMap
        childWorldsGateMap = gateMap
        childDailyLimitMap = dailyMap
        childScheduleModeMap = schedMap
        childHorizons = auth.contentSync.getChildrenLevelHorizons(
            familyId: parentContext.familyId,
            levelsAhead: 4
        )
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("Section", selection: $selectedTab) {
                    Text("Overview").tag(0)
                    Text("Children (\(store.children.count))").tag(1)
                    Text("Approvals (\(pendingRequests.count))").tag(2)
                    Text("Audit").tag(3)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)
                .padding(.vertical, 8)

                if let msg = feedback {
                    Text(msg)
                        .font(.footnote.bold())
                        .foregroundStyle(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .frame(maxWidth: .infinity)
                        .background(Color.indigo)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                        .padding(.horizontal)
                        .padding(.bottom, 6)
                }

                TabView(selection: $selectedTab) {
                    overviewTab.tag(0)
                    childrenTab.tag(1)
                    approvalsTab.tag(2)
                    auditTab.tag(3)
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
            }
            .navigationTitle("Parent Control")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Lock & Exit") {
                        store.reloadFamilyState()
                        store.route = .profilePicker
                    }
                }
            }
            .onAppear {
                Task { await refreshAll() }
            }
            .task(id: selectedTab) {
                await refreshAll()
            }
        }
    }

    private func kpiTile(title: String, value: String, icon: String, colors: [Color]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: icon)
                .font(.headline)
                .foregroundStyle(.white.opacity(0.9))
            Text(value)
                .font(.title2.weight(.heavy))
                .foregroundStyle(.white)
            Text(title)
                .font(.caption.weight(.semibold))
                .foregroundStyle(.white.opacity(0.9))
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LinearGradient(colors: colors, startPoint: .topLeading, endPoint: .bottomTrailing))
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .shadow(color: colors[0].opacity(0.25), radius: 6, y: 3)
    }

    private var overviewTab: some View {
        ScrollView {
            VStack(spacing: 16) {
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                    kpiTile(title: "Children", value: "\(overview?.childrenCount ?? Int32(store.children.count))", icon: "person.2.fill", colors: [.blue, .indigo])
                    kpiTile(title: "Quests Passed", value: "\(overview?.totalGamesPassed ?? 0)", icon: "trophy.fill", colors: [.orange, .pink])
                    kpiTile(title: "Skills Mastered", value: "\(overview?.totalSkillsMastered ?? 0)/\(overview?.totalSkillsTracked ?? 0)", icon: "graduationcap.fill", colors: [.green, .teal])
                    kpiTile(title: "Tokens Earned", value: "\(overview?.totalTokensEarned ?? 0)", icon: "sparkles", colors: [.purple, .pink])
                }

                // GitHub Refresh Levels & Challenges Card
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Label("Refresh Levels & Challenges", systemImage: "arrow.triangle.2.circlepath.circle.fill")
                            .font(.headline.bold())
                            .foregroundStyle(.indigo)
                        Spacer()
                        Text("GitHub Sync")
                            .font(.caption2.weight(.heavy))
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(Color.blue.opacity(0.14))
                            .foregroundStyle(.blue)
                            .clipShape(Capsule())
                    }

                    Text("Checks GitHub (\(githubRepo) · \(githubBranch)) for new challenges and automatically adds the next 4 levels based on where each child currently stands.")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    if !childHorizons.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            ForEach(childHorizons, id: \.childId) { h in
                                HStack {
                                    Text("• \(h.childName): Lv.\(h.currentLevel)")
                                        .font(.caption.weight(.bold))
                                    Spacer()
                                    Text("Ready ≤ Lv.\(h.highestInstalledLevel) · Next: Lv.\(h.nextTargetStartLevel)–\(h.nextTargetEndLevel)")
                                        .font(.caption2.weight(.semibold))
                                        .foregroundStyle(.indigo)
                                }
                            }
                        }
                        .padding(10)
                        .background(Color.indigo.opacity(0.06))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }

                    Button {
                        isRefreshingLevels = true
                        feedback = "Syncing levels & challenges from GitHub..."
                        Task {
                            if let res = try? await store.authority.contentSync.refreshFromGitHubAndExpandLevels(
                                parentContext: parentContext,
                                repository: githubRepo,
                                branch: githubBranch,
                                levelsAhead: 4
                            ) {
                                switch unwrap(res) {
                                case .success(let report):
                                    lastRefreshReport = report
                                    feedback = report.statusMessage
                                    await refreshAll()
                                case .failure(let err):
                                    feedback = err.message
                                }
                            }
                            isRefreshingLevels = false
                        }
                    } label: {
                        HStack(spacing: 8) {
                            if isRefreshingLevels {
                                ProgressView()
                                    .tint(.white)
                            } else {
                                Image(systemName: "icloud.and.arrow.down.fill")
                            }
                            Text(isRefreshingLevels ? "Refreshing from GitHub..." : "Refresh Levels & Challenges")
                                .font(.subheadline.weight(.heavy))
                        }
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(
                            LinearGradient(
                                colors: [Color(red: 0.16, green: 0.45, blue: 0.98), Color(red: 0.48, green: 0.28, blue: 0.95)],
                                startPoint: .leading, endPoint: .trailing
                            )
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                    .buttonStyle(.plain)
                    .disabled(isRefreshingLevels)

                    if let report = lastRefreshReport {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(report.githubReachable ? "✅ GitHub Connected" : "⚡ Offline Adaptive Expansion")
                                .font(.caption.weight(.heavy))
                                .foregroundStyle(report.githubReachable ? .green : .orange)
                            Text("Added \(report.newChallengesAdded) new challenges · Library now: \(report.totalChallengesNow) challenges (\(report.totalQuestionsNow) questions)")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color(.secondarySystemBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }

                    DisclosureGroup("GitHub Source Settings", isExpanded: $showRepoSettings) {
                        VStack(alignment: .leading, spacing: 8) {
                            TextField("owner/repo", text: $githubRepo)
                                .textFieldStyle(.roundedBorder)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                            TextField("Branch (e.g. main)", text: $githubBranch)
                                .textFieldStyle(.roundedBorder)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                        }
                        .padding(.top, 6)
                    }
                    .font(.caption.weight(.semibold))
                }
                .padding(18)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 18))
                .shadow(color: .black.opacity(0.05), radius: 6, y: 2)

                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Family Experience Mode")
                            .font(.headline.bold())
                        Spacer()
                        Text(store.playControlEnabled && !store.isLiteEdition ? "PlayControl ON" : "Learning & Rewards")
                            .font(.caption2.weight(.heavy))
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background((store.playControlEnabled && !store.isLiteEdition ? Color.indigo : Color.green).opacity(0.16))
                            .foregroundStyle(store.playControlEnabled && !store.isLiteEdition ? .indigo : .green)
                            .clipShape(Capsule())
                    }
                    if store.isLiteEdition {
                        Text("Clocky the Finder Sharing Edition runs in Learning & Avatar Rewards mode — kids unlock avatar gear, badges, card themes, and parent-approved family rewards with zero Screen Time setup required.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        Toggle("Enable Screen Time PlayControl", isOn: $store.playControlEnabled)
                            .font(.subheadline.weight(.semibold))
                        Text(
                            store.playControlEnabled
                                ? "Kids also see Screen Time app-time rewards and parents can manage Screen Time schedules & emergency locks."
                                : "Focused on quests, evolving mascots, avatar shop, and custom family rewards without Screen Time warnings."
                        )
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    }

                    Button {
                        let res = store.authority.notifications.generateWeeklyParentSummary(parentContext: parentContext)
                        switch unwrap(res) {
                        case .success(let sum):
                            feedback = "\(sum.title): \(sum.body)"
                        case .failure(let err):
                            feedback = err.message
                        }
                    } label: {
                        Label("Generate Weekly Learning Summary", systemImage: "doc.text.magnifyingglass")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                }
                .padding(18)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 18))
                .shadow(color: .black.opacity(0.05), radius: 6, y: 2)

                if store.playControlEnabled && !store.isLiteEdition {
                    VStack(alignment: .leading, spacing: 12) {
                        Text("PlayControl Device Enforcement (iOS)")
                            .font(.headline.bold())
                        HStack {
                            Text("Status")
                            Spacer()
                            let isActive = health?.status == .active
                            Text(health?.status.name ?? "NOT_CONNECTED")
                                .font(.caption.weight(.heavy))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background((isActive ? Color.green : Color.orange).opacity(0.18))
                                .foregroundStyle(isActive ? .green : .orange)
                                .clipShape(Capsule())
                        }
                        HStack {
                            Text("Hardware Verified")
                            Spacer()
                            Text((health?.hardwareVerified ?? false) ? "Yes" : "No (Physical Device Needed)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
        NavigationLink {
                            IosParentPlayControlView()
                        } label: {
                            Label("Open iOS Screen Time Controls", systemImage: "hourglass.circle.fill")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(.indigo)

                        Divider()

                        VStack(alignment: .leading, spacing: 8) {
                            Text("Temporary Unlock Lift (Auto-Relock)")
                                .font(.subheadline.weight(.bold))
                            if tempUnlockStatus.isActive {
                                HStack {
                                    let mins = tempUnlockStatus.remainingSeconds / 60
                                    let secs = tempUnlockStatus.remainingSeconds % 60
                                    Text(String(format: "🔓 Unlocked · Relocks in %02d:%02d", mins, secs))
                                        .font(.caption.monospacedDigit().weight(.heavy))
                                        .foregroundStyle(.green)
                                    Spacer()
                                    Button("Lock Now") {
                                        AppleScreenTimePlayControlAdapter.shared.endTemporaryUnlockAndRelock()
                                        tempUnlockStatus = AppleScreenTimePlayControlAdapter.shared.temporaryUnlockStatus()
                                        feedback = "🔒 Apps re-locked immediately."
                                    }
                                    .font(.caption.weight(.bold))
                                    .buttonStyle(.borderedProminent)
                                    .tint(.red)
                                }
                            } else {
                                HStack(spacing: 6) {
                                    ForEach([15, 30, 60], id: \.self) { preset in
                                        let isSel = quickUnlockMinutesText == "\(preset)"
                                        Button("\(preset)m") {
                                            quickUnlockMinutesText = "\(preset)"
                                        }
                                        .font(.caption2.weight(.heavy))
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 5)
                                        .background(isSel ? Color.indigo : Color(.secondarySystemBackground))
                                        .foregroundStyle(isSel ? .white : .primary)
                                        .clipShape(Capsule())
                                        .buttonStyle(.plain)
                                    }
                                    TextField("Mins", text: $quickUnlockMinutesText)
                                        .keyboardType(.numberPad)
                                        .textFieldStyle(.roundedBorder)
                                        .frame(width: 64)
                                    Button {
                                        guard let mins = Int(quickUnlockMinutesText.trimmingCharacters(in: .whitespaces)),
                                              mins >= 1, mins <= 240 else {
                                            feedback = "Enter a number between 1 and 240 minutes."
                                            return
                                        }
                                        let summary = AppleScreenTimePlayControlAdapter.shared.selectionSummary()
                                        guard summary.totalCount > 0 else {
                                            feedback = "Open iOS Screen Time Controls and select apps/categories first."
                                            return
                                        }
                                        if let st = try? AppleScreenTimePlayControlAdapter.shared.startTemporaryUnlock(durationMinutes: mins) {
                                            tempUnlockStatus = st
                                            let when = st.expiresAt?.formatted(date: .omitted, time: .shortened) ?? ""
                                            feedback = "🔓 Lifted lock for \(mins) min — auto-locks at \(when)."
                                        }
                                    } label: {
                                        Text("Lift Lock")
                                            .font(.caption.weight(.heavy))
                                    }
                                    .buttonStyle(.borderedProminent)
                                    .tint(.green)
                                    .disabled(health?.status != .active)
                                }
                            }
                        }
                        .onReceive(tempUnlockTicker) { _ in
                            let prev = tempUnlockStatus.isActive
                            let next = AppleScreenTimePlayControlAdapter.shared.temporaryUnlockStatus()
                            tempUnlockStatus = next
                            if prev && !next.isActive {
                                feedback = "🔒 Temporary unlock expired — apps are locked again."
                            }
                        }

                        Button(role: .destructive) {
                            Task {
                                if let res = try? await store.authority.playControl.activateEmergencyLockWithCascade(
                                    parentContext: parentContext,
                                    scope: .family,
                                    childId: nil,
                                    reason: "Activated from iOS Parent Overview",
                                    operationId: IosAuthorityFactory.shared.doNewOperationId()
                                ) {
                                    switch unwrap(res) {
                                    case .success:
                                        feedback = "Family Emergency Lock activated & audited."
                                        await refreshAll()
                                    case .failure(let err):
                                        feedback = err.message
                                    }
                                }
                            }
                        } label: {
                            Label("Activate Family Emergency Lock", systemImage: "exclamationmark.shield.fill")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(.red)
                    }
                    .padding(18)
                    .background(Color(.systemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 18))
                    .shadow(color: .black.opacity(0.05), radius: 6, y: 2)
                }

                // Parent Security: Change PIN
                VStack(alignment: .leading, spacing: 10) {
                    Button {
                        withAnimation { showChangePinCard.toggle() }
                    } label: {
                        HStack {
                            Label("Parent Security (Change PIN)", systemImage: "key.fill")
                                .font(.headline.bold())
                            Spacer()
                            Image(systemName: showChangePinCard ? "chevron.up" : "chevron.down")
                        }
                    }
                    .buttonStyle(.plain)

                    if showChangePinCard {
                        SecureField("Current PIN", text: $currentPinInput)
                            .keyboardType(.numberPad)
                            .textFieldStyle(.roundedBorder)
                        SecureField("New PIN (6–12 digits)", text: $newPinInput)
                            .keyboardType(.numberPad)
                            .textFieldStyle(.roundedBorder)
                        Button("Update Parent PIN") {
                            let res = store.authority.family.changeParentPin(
                                parentContext: parentContext,
                                currentPin: currentPinInput,
                                newPin: newPinInput
                            )
                            switch unwrap(res) {
                            case .success:
                                currentPinInput = ""
                                newPinInput = ""
                                showChangePinCard = false
                                feedback = "🔐 Parent PIN updated successfully!"
                            case .failure(let err):
                                feedback = err.message
                            }
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(.indigo)
                        .disabled(currentPinInput.count < 6 || newPinInput.count < 6)
                    }
                }
                .padding(18)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 18))
                .shadow(color: .black.opacity(0.05), radius: 6, y: 2)
            }
            .padding(16)
        }
        .background(Color(.systemGroupedBackground))
    }

    private var childrenTab: some View {
        Form {
            Section("Create Child Profile (Lock-by-Default)") {
                TextField("Child Nickname", text: $childName)
                HStack {
                    TextField("Birth Year", text: $birthYear)
                        .keyboardType(.numberPad)
                    TextField("Grade", text: $gradeLevel)
                }
                Picker("Age Group (Ages 6–13)", selection: $selectedAgeGroup) {
                    Text("Builder (Ages 6–7)").tag(AgeGroup.builder67)
                    Text("Adventurer (Ages 8–9)").tag(AgeGroup.adventurer79)
                    Text("Pioneer (Ages 10–11)").tag(AgeGroup.pioneer1011)
                    Text("Champion (Ages 12–13)").tag(AgeGroup.champion1013)
                }
                VStack(alignment: .leading, spacing: 6) {
                    Text("Challenge Levels Presented to Child")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                    HStack(spacing: 8) {
                        difficultyTogglePill(label: "Easy", diff: .easy, selected: newChildDifficulties) {
                            toggleNewChildDifficulty(.easy)
                        }
                        difficultyTogglePill(label: "Medium", diff: .medium, selected: newChildDifficulties) {
                            toggleNewChildDifficulty(.medium)
                        }
                        difficultyTogglePill(label: "Hard 🔥", diff: .hard, selected: newChildDifficulties) {
                            toggleNewChildDifficulty(.hard)
                        }
                    }
                }
                Button("Add Child Profile") {
                    let yr = Int32(birthYear) ?? 2018
                    let res = store.authority.family.createChild(
                        parentContext: parentContext,
                        displayName: childName,
                        birthYear: yr,
                        ageGroup: selectedAgeGroup,
                        gradeLevel: gradeLevel,
                        avatarPresetId: "fox-explorer",
                        allowedSubjectIds: [],
                        subjectProficiencies: [],
                        afterChildInsertFaultForTest: nil
                    )
                    switch unwrap(res) {
                    case .success(let created):
                        _ = store.authority.rewards.seedDefaultRewardsCatalogForChild(
                            parentContext: parentContext,
                            childId: created.id
                        )
                        _ = store.authority.family.setChildAllowedDifficulties(
                            parentContext: parentContext,
                            childId: created.id,
                            difficulties: newChildDifficulties
                        )
                        childName = ""
                        feedback = "Created \(created.displayName) with selected challenge levels & rewards catalog."
                        Task { await refreshAll() }
                    case .failure(let err):
                        feedback = err.message
                    }
                }
                .disabled(childName.trimmingCharacters(in: .whitespaces).isEmpty)
            }

            Section("Configured Children") {
                ForEach(store.children, id: \.id) { child in
                    let prog = childProgressMap[child.id]
                    HStack(spacing: 12) {
                        AvatarMedallion(avatarKey: child.avatarPresetId, size: 46)
                        VStack(alignment: .leading, spacing: 5) {
                            Text("\(child.displayName) · Grade \(child.gradeLevel)")
                                .font(.headline)
                            let lvl = prog?.gameLevel ?? child.gameLevel
                            let lvlLabel = lvl == 0 ? "Starter" : "Lv.\(lvl)"
                            Text("Adventure \(lvlLabel) · \(prog?.lifetimeEarnedTokens ?? child.gameXp) lifetime tokens · Worlds: \(prog?.completedWorldsForNextLevel ?? 0)/\(prog?.requiredWorldsForNextLevel ?? 3) · Passed: \(prog?.totalGamesPassed ?? 0)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Text("Skills: \(prog?.skillsAssessmentReadyCount ?? 0) Ready · \(prog?.skillsInProgressCount ?? 0) Active · \(prog?.skillsNeedingRevisionCount ?? 0) Revision")
                                .font(.caption)
                                .foregroundStyle(.indigo)
                            let activeDiffs = childDifficultiesMap[child.id] ?? [.easy, .medium, .hard]
                            VStack(alignment: .leading, spacing: 5) {
                                Text("Challenge Levels Shown:")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(.secondary)
                                HStack(spacing: 6) {
                                    difficultyTogglePill(label: "Easy", diff: .easy, selected: activeDiffs) {
                                        toggleExistingChildDifficulty(child: child, diff: .easy)
                                    }
                                    difficultyTogglePill(label: "Medium", diff: .medium, selected: activeDiffs) {
                                        toggleExistingChildDifficulty(child: child, diff: .medium)
                                    }
                                    difficultyTogglePill(label: "Hard 🔥", diff: .hard, selected: activeDiffs) {
                                        toggleExistingChildDifficulty(child: child, diff: .hard)
                                    }
                                }
                            }
                            .padding(.vertical, 2)
                            let activeGate = childWorldsGateMap[child.id] ?? 3
                            VStack(alignment: .leading, spacing: 5) {
                                Text("Worlds Required to Level Up:")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(.secondary)
                                HStack(spacing: 6) {
                                    ForEach([3, 4, 5], id: \.self) { count in
                                        let isOn = activeGate == count
                                        Button {
                                            let res = store.authority.family.setRequiredWorldsPerLevel(
                                                parentContext: parentContext,
                                                childId: child.id,
                                                requiredWorlds: Int32(count)
                                            )
                                            switch unwrap(res) {
                                            case .success(let saved):
                                                childWorldsGateMap[child.id] = Int(truncating: saved)
                                                feedback = "Set \(child.displayName)'s level-up gate to \(saved) worlds."
                                                Task { await refreshAll() }
                                            case .failure(let err):
                                                feedback = err.message
                                            }
                                        } label: {
                                            Text(count == 5 ? "All 5" : "\(count) Worlds")
                                                .font(.caption2.weight(.heavy))
                                                .padding(.horizontal, 10)
                                                .padding(.vertical, 5)
                                                .background(isOn ? Color.teal : Color(.secondarySystemBackground))
                                                .foregroundStyle(isOn ? .white : .primary)
                                                .clipShape(Capsule())
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                            .padding(.vertical, 2)
                                Button("+5 Homework Tokens") {
                                    Task {
                                        if let res = try? await store.authority.tokens.adjustTokensByParent(
                                            parentContext: parentContext,
                                            childId: child.id,
                                            direction: .credit,
                                            amount: 5,
                                            note: "Parent homework/bonus award",
                                            operationId: IosAuthorityFactory.shared.doNewOperationId()
                                        ) {
                                            switch unwrap(res) {
                                            case .success(let tx):
                                                feedback = "Credited +5 tokens to \(child.displayName) (Available: \(tx.availableAfter))"
                                                await refreshAll()
                                            case .failure(let err):
                                                feedback = err.message
                                            }
                                        }
                                    }
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(.orange)

                                dailyLimitSelector(child: child)
                                playHoursSelector(child: child)

                                HStack(spacing: 8) {
                                    Button("Edit Profile") {
                                        editingChild = child
                                        editChildName = child.displayName
                                        editChildGrade = child.gradeLevel
                                        editChildAgeGroup = child.ageGroup == .explorer46 ? .builder67 : child.ageGroup
                                    }
                                    .font(.caption.weight(.bold))
                                    .buttonStyle(.bordered)

                                    if store.children.count > 1 {
                                        Button("Archive", role: .destructive) {
                                            let res = store.authority.family.archiveChildProfileByParent(
                                                parentContext: parentContext,
                                                childId: child.id
                                            )
                                            switch unwrap(res) {
                                            case .success:
                                                feedback = "Archived \(child.displayName)."
                                                Task { await refreshAll() }
                                            case .failure(let err):
                                                feedback = err.message
                                            }
                                        }
                                        .font(.caption.weight(.bold))
                                        .buttonStyle(.bordered)
                                    }
                                }
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
            }
            .sheet(item: Binding(
                get: { editingChild.map { IdentifiableChildBox(child: $0) } },
                set: { if $0 == nil { editingChild = nil } }
            )) { box in
                NavigationStack {
                    Form {
                        Section("Edit Child Profile") {
                            TextField("Child Name", text: $editChildName)
                            TextField("Grade Level", text: $editChildGrade)
                            Picker("Age Group", selection: $editChildAgeGroup) {
                                Text("Builder (Ages 6–7)").tag(AgeGroup.builder67)
                                Text("Adventurer (Ages 8–9)").tag(AgeGroup.adventurer79)
                                Text("Pioneer (Ages 10–11)").tag(AgeGroup.pioneer1011)
                                Text("Champion (Ages 12–13)").tag(AgeGroup.champion1013)
                            }
                        }
                    }
                    .navigationTitle("Edit \(box.child.displayName)")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Cancel") { editingChild = nil }
                        }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Save") {
                                let res = store.authority.family.updateChildProfileByParent(
                                    parentContext: parentContext,
                                    childId: box.child.id,
                                    displayName: editChildName,
                                    ageGroup: editChildAgeGroup,
                                    gradeLevel: editChildGrade
                                )
                                switch unwrap(res) {
                                case .success(let saved):
                                    feedback = "Updated profile for \(saved.displayName) (\(saved.ageGroup.name))."
                                    editingChild = nil
                                    Task { await refreshAll() }
                                case .failure(let err):
                                    feedback = err.message
                                }
                            }
                            .disabled(editChildName.trimmingCharacters(in: .whitespaces).isEmpty)
                        }
                    }
                }
            }
        }

    private func dailyLimitSelector(child: ChildSummary) -> some View {
        let currentDaily = childDailyLimitMap[child.id] ?? 60
        let limits: [Int64] = [30, 60, 90, 120]
        return VStack(alignment: .leading, spacing: 5) {
            Text("Max Daily Play Time Limit:")
                .font(.caption2.weight(.bold))
                .foregroundStyle(.secondary)
            HStack(spacing: 6) {
                ForEach(limits, id: \.self) { limit in
                    let isOn = currentDaily == limit
                    Button("\(limit)m") {
                        Task {
                            let maxSess: Int64 = min(limit, 60)
                            let weekly: Int64 = limit * 5
                            if let res = try? await store.authority.playControl.updateParentalPolicy(
                                parentContext: parentContext,
                                childId: child.id,
                                lockByDefault: true,
                                requireApproval: true,
                                minSessionMinutes: 10,
                                maxSessionMinutes: maxSess,
                                maxDailyMinutes: limit,
                                maxWeeklyMinutes: weekly,
                                grantWindowMinutes: 120
                            ) {
                                switch unwrap(res) {
                                case .success:
                                    childDailyLimitMap[child.id] = limit
                                    feedback = "Set \(child.displayName)'s daily play limit to \(limit) min/day."
                                case .failure(let err):
                                    feedback = err.message
                                }
                            }
                        }
                    }
                    .font(.caption2.weight(.heavy))
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(isOn ? Color.blue : Color(.secondarySystemBackground))
                    .foregroundStyle(isOn ? .white : .primary)
                    .clipShape(Capsule())
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(.vertical, 2)
    }

    private func playHoursSelector(child: ChildSummary) -> some View {
        let schedMode = childScheduleModeMap[child.id] ?? "ANYTIME"
        let presets: [(code: String, label: String)] = [
            ("ANYTIME", "Anytime"),
            ("3TO8", "3–8 PM"),
            ("4TO7", "4–7 PM")
        ]
        return VStack(alignment: .leading, spacing: 5) {
            Text("Allowed Play Hours:")
                .font(.caption2.weight(.bold))
                .foregroundStyle(.secondary)
            HStack(spacing: 6) {
                ForEach(presets, id: \.code) { preset in
                    let isOn = schedMode == preset.code
                    Button(preset.label) {
                        Task {
                            let windows: [PolicyScheduleWindow]
                            if preset.code == "3TO8" {
                                windows = (0...6).map { PolicyScheduleWindow(dayOfWeek: Int32($0), startLocal: "15:00", endLocal: "20:00") }
                            } else if preset.code == "4TO7" {
                                windows = (0...6).map { PolicyScheduleWindow(dayOfWeek: Int32($0), startLocal: "16:00", endLocal: "19:00") }
                            } else {
                                windows = []
                            }
                            if let res = try? await store.authority.playControl.setGamingSchedules(
                                parentContext: parentContext,
                                childId: child.id,
                                windows: windows
                            ) {
                                switch unwrap(res) {
                                case .success:
                                    childScheduleModeMap[child.id] = preset.code
                                    feedback = "Updated \(child.displayName)'s allowed play hours to \(preset.label)."
                                case .failure(let err):
                                    feedback = err.message
                                }
                            }
                        }
                    }
                    .font(.caption2.weight(.heavy))
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(isOn ? Color.purple : Color(.secondarySystemBackground))
                    .foregroundStyle(isOn ? .white : .primary)
                    .clipShape(Capsule())
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(.vertical, 2)
    }

    private func toggleNewChildDifficulty(_ diff: Difficulty) {
        if newChildDifficulties.contains(diff) {
            if newChildDifficulties.count > 1 {
                newChildDifficulties.removeAll { $0 == diff }
            }
        } else {
            newChildDifficulties.append(diff)
        }
    }

    private func toggleExistingChildDifficulty(child: ChildSummary, diff: Difficulty) {
        var current = childDifficultiesMap[child.id] ?? [.easy, .medium, .hard]
        if current.contains(diff) {
            if current.count <= 1 {
                feedback = "At least one challenge level must remain enabled for \(child.displayName)."
                return
            }
            current.removeAll { $0 == diff }
        } else {
            current.append(diff)
        }
        let res = store.authority.family.setChildAllowedDifficulties(
            parentContext: parentContext,
            childId: child.id,
            difficulties: current
        )
        switch unwrap(res) {
        case .success(let saved):
            let list = saved as? [Difficulty] ?? current
            childDifficultiesMap[child.id] = list
            let labels = list.map(\.name).joined(separator: ", ")
            feedback = "Updated \(child.displayName)'s challenge levels to: \(labels)."
        case .failure(let err):
            feedback = err.message
        }
    }

    private func difficultyTogglePill(label: String, diff: Difficulty, selected: [Difficulty], action: @escaping () -> Void) -> some View {
        let isOn = selected.contains(diff)
        let color = difficultyColor(diff)
        return Button(action: action) {
            HStack(spacing: 4) {
                Image(systemName: isOn ? "checkmark.circle.fill" : "circle")
                    .font(.caption2)
                Text(label)
                    .font(.caption.weight(.bold))
            }
            .foregroundStyle(isOn ? .white : color)
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(isOn ? color : color.opacity(0.12))
            .overlay(Capsule().stroke(color.opacity(0.55), lineWidth: 1))
            .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private var approvalsTab: some View {
        Form {
            Section("Create Family Reward") {
                TextField("Reward Title (e.g. Ice Cream Trip)", text: $newRewardTitle)
                TextField("Token Cost", text: $newRewardCost)
                    .keyboardType(.numberPad)
                Button("Add Family Reward") {
                    let cost = Int64(newRewardCost) ?? 0
                    let res = store.authority.rewards.createCustomFamilyReward(
                        parentContext: parentContext,
                        title: newRewardTitle,
                        tokenCost: cost,
                        childId: nil
                    )
                    switch unwrap(res) {
                    case .success:
                        newRewardTitle = ""
                        feedback = "Added family reward to Rewards Store."
                        Task { await refreshAll() }
                    case .failure(let err):
                        feedback = err.message
                    }
                }
                .disabled(newRewardTitle.trimmingCharacters(in: .whitespaces).isEmpty)
            }

            Section("Pending Redemption Requests (\(pendingRequests.count))") {
                if pendingRequests.isEmpty {
                    Text("No pending requests right now.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(pendingRequests, id: \.requestId) { req in
                        VStack(alignment: .leading, spacing: 8) {
                            Text("\(req.childName ?? "Child") requested '\(req.rewardTitle)' (\(req.tokenCost) tokens)")
                                .font(.subheadline.bold())
                            HStack {
                                Button(req.rewardType == "APP_TIME" ? "Approve Grant" : "Approve & Fulfill") {
                                    Task {
                                        let opId = IosAuthorityFactory.shared.doNewOperationId()
                                        let res: DomainResult<RedemptionItemView>?
                                        if req.rewardType == "APP_TIME" {
                                            res = try? await store.authority.playControl.approveAppTimeRedemption(
                                                parentContext: parentContext,
                                                requestId: req.requestId,
                                                overrideTierId: nil,
                                                operationId: opId
                                            )
                                        } else {
                                            res = try? await store.authority.rewards.approveAndFulfillCustomRedemption(
                                                parentContext: parentContext,
                                                requestId: req.requestId,
                                                operationId: opId
                                            )
                                        }
                                        if let res = res {
                                            switch unwrap(res) {
                                            case .success:
                                                feedback = "Approved '\(req.rewardTitle)'."
                                                await refreshAll()
                                            case .failure(let err):
                                                feedback = err.message
                                            }
                                        }
                                    }
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(.green)

                                Button("Reject & Refund", role: .destructive) {
                                    Task {
                                        if let res = try? await store.authority.rewards.rejectRedemptionByParent(
                                            parentContext: parentContext,
                                            requestId: req.requestId,
                                            reason: "Declined by parent",
                                            operationId: IosAuthorityFactory.shared.doNewOperationId()
                                        ) {
                                            switch unwrap(res) {
                                            case .success:
                                                feedback = "Rejected & refunded \(req.tokenCost) tokens."
                                                await refreshAll()
                                            case .failure(let err):
                                                feedback = err.message
                                            }
                                        }
                                    }
                                }
                                .buttonStyle(.bordered)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
            }
        }
    }

    private var auditTab: some View {
        List(auditEntries, id: \.id) { entry in
            VStack(alignment: .leading, spacing: 4) {
                Text("\(entry.action) · \(entry.resourceType)")
                    .font(.subheadline.bold())
                Text("Actor: \(entry.actor) · \(entry.createdAt)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
    }
}

// MARK: - Child Mode 5-Tab Shell

private struct IosChildFiveTabShellView: View {
    @ObservedObject var store: SkillQuestAppStore
    @ObservedObject private var feel = IosGameFeelEngine.shared
    let childContext: ChildContext
    let initialChild: ChildSummary

    @State private var selectedTab = 0
    @State private var selectedWorldSlug: String? = nil
    @State private var selectedDifficultyFilter: Difficulty? = nil
    @State private var allowedDifficulties: [Difficulty] = [.easy, .medium, .hard]
    @State private var activeSession: GameSessionView? = nil
    @State private var activeCourse: CourseListItemView? = nil
    @State private var activeInteractiveGame: InteractiveMiniGameKind? = nil

    @State private var wallet: WalletSummary?
    @State private var transactions: [TokenTransactionRecord] = []
    @State private var progress: ChildProgressOverview?
    @State private var worlds: [WorldView] = []
    @State private var games: [GameCatalogItemView] = []
    @State private var courses: [CourseListItemView] = []
    @State private var recommendations: [LearningRecommendationView] = []
    @State private var missions: [MissionItemView] = []
    @State private var achievements: [AchievementItemView] = []
    @State private var gameHistory: [GameHistoryItemView] = []
    @State private var rewardsCatalog: [RewardStoreItemView] = []
    @State private var redemptions: [RedemptionItemView] = []
    @State private var cosmeticShop: [CosmeticShopItemView] = []
    @State private var equippedCosmetics: EquippedCosmeticsView?
    @State private var mascot: MascotProgressionView?
    @State private var selectedCosmeticCategory: CosmeticCategory = .accessory
    @State private var celebrationBurstId = 0

    @State private var avatarId: String
    @State private var audioEnabled: Bool
    @State private var statusMessage: String?
    @State private var rewardAlertTitle: String?
    @State private var rewardAlertMessage: String?
    @State private var isRedeemingTierId: String? = nil
    @State private var activeUnlockStatus: IosTemporaryUnlockStatus = AppleScreenTimePlayControlAdapter.shared.temporaryUnlockStatus()
    private let childPlayTimer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    init(store: SkillQuestAppStore, childContext: ChildContext, initialChild: ChildSummary) {
        self.store = store
        self.childContext = childContext
        self.initialChild = initialChild
        _avatarId = State(initialValue: initialChild.avatarPresetId)
        _audioEnabled = State(initialValue: initialChild.audioInstructionsEnabled)
    }

    private var palette: ThemePaletteTokens {
        SkillQuestDesignTokens.shared.forAgeGroup(ageGroup: childContext.ageGroup)
    }

    private var themeSegment: AgeThemeSegment {
        ageThemeSegment(for: childContext.ageGroup)
    }

    private func refreshChildState() async {
        let auth = store.authority
        if let wRes = try? await auth.tokens.getWallet(familyId: childContext.familyId, childId: childContext.childId),
           case .success(let w) = unwrap(wRes) {
            wallet = w
        }
        if let txRes = try? await auth.tokens.listTransactions(familyId: childContext.familyId, childId: childContext.childId, limit: 15, offset: 0),
           case .success(let txs) = unwrap(txRes) {
            transactions = txs as? [TokenTransactionRecord] ?? []
        }
        worlds = auth.games.listWorlds()
        allowedDifficulties = auth.family.getChildAllowedDifficulties(familyId: childContext.familyId, childId: childContext.childId)
        if let selectedDiff = selectedDifficultyFilter, !allowedDifficulties.contains(selectedDiff) {
            selectedDifficultyFilter = nil
        }
        let allChildGames = auth.games.listGamesForChild(childContext: childContext, worldSlug: nil, includeOtherAgeGroups: false)
        games = auth.games.listGamesForChild(childContext: childContext, worldSlug: selectedWorldSlug, includeOtherAgeGroups: false)
        courses = auth.courses.listCoursesForChild(childContext: childContext, includeAllAges: false)
        if case .success(let p) = unwrap(auth.skills.getChildProgressOverview(familyId: childContext.familyId, childId: childContext.childId)) {
            progress = p
        }
        if case .success(let recs) = unwrap(auth.skills.getAdaptiveRecommendations(familyId: childContext.familyId, childId: childContext.childId, availableGames: allChildGames)) {
            recommendations = recs as? [LearningRecommendationView] ?? []
        }
        missions = auth.missions.listDailyMissions(childContext: childContext)
        achievements = auth.missions.listAchievements(familyId: childContext.familyId, childId: childContext.childId)
        gameHistory = auth.games.listGameHistory(familyId: childContext.familyId, childId: childContext.childId, limit: 15, offset: 0)
        rewardsCatalog = (try? await auth.rewards.listRewardsForChild(childContext: childContext)) ?? []
        redemptions = auth.rewards.listRedemptionsForChild(familyId: childContext.familyId, childId: childContext.childId, limit: 25)
        cosmeticShop = auth.cosmetics.listCosmeticShopForChild(childContext: childContext)
        equippedCosmetics = auth.cosmetics.getEquippedCosmetics(familyId: childContext.familyId, childId: childContext.childId)
        if case .success(let m) = unwrap(auth.cosmetics.getMascotProgression(familyId: childContext.familyId, childId: childContext.childId)) {
            mascot = m
        }
    }

    private func launchGame(_ gameId: String) {
        let res = store.authority.games.startGame(childContext: childContext, gameId: gameId)
        switch unwrap(res) {
        case .success(let sess):
            statusMessage = nil
            activeSession = sess
        case .failure(let err):
            statusMessage = err.message
        }
    }

    var body: some View {
        if let session = activeSession {
            IosActiveGameSessionView(
                authority: store.authority,
                childContext: childContext,
                session: session,
                palette: palette,
                themeSegment: themeSegment,
                audioEnabled: audioEnabled,
                onReplay: {
                    launchGame(session.gameId)
                }
            ) {
                activeSession = nil
                Task { await refreshChildState() }
            }
            .id(session.sessionId)
        } else if let interactiveKind = activeInteractiveGame {
            IosInteractiveGameHostView(
                authority: store.authority,
                childContext: childContext,
                kind: interactiveKind,
                allowedDifficulties: allowedDifficulties,
                audioEnabled: audioEnabled
            ) {
                activeInteractiveGame = nil
                Task { await refreshChildState() }
            }
        } else if let course = activeCourse {
            IosCourseRunnerView(
                authority: store.authority,
                childContext: childContext,
                course: course,
                palette: palette
            ) {
                activeCourse = nil
                Task { await refreshChildState() }
            }
        } else {
            ZStack {
                TabView(selection: $selectedTab) {
                    childScrollContainer { homeContent }
                        .tabItem { Label("Home", systemImage: "house.fill") }
                        .tag(0)

                    childScrollContainer { exploreWorldsContent }
                        .tabItem { Label("Worlds", systemImage: "safari.fill") }
                        .tag(1)

                    childScrollContainer { progressContent }
                        .tabItem { Label("Progress", systemImage: "chart.line.uptrend.xyaxis") }
                        .tag(2)

                    childScrollContainer { rewardsContent }
                        .tabItem { Label("Rewards", systemImage: "gift.fill") }
                        .tag(3)

                    childScrollContainer { profileContent }
                        .tabItem { Label("Profile", systemImage: "person.crop.circle.fill") }
                        .tag(4)
                }
                .tint(Color(argbHex: palette.primaryHex))
                .task(id: "\(selectedTab)-\(selectedWorldSlug ?? "all")") {
                    await refreshChildState()
                }

                IosConfettiOverlayView(triggerId: celebrationBurstId)
                    .ignoresSafeArea()
            }
            .alert(rewardAlertTitle ?? "Rewards", isPresented: Binding(
                get: { rewardAlertMessage != nil },
                set: { if !$0 { rewardAlertMessage = nil; rewardAlertTitle = nil } }
            )) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(rewardAlertMessage ?? "")
            }
        }
    }

    @ViewBuilder
    private func childScrollContainer<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                headerCard
                if activeUnlockStatus.isActive {
                    let mins = activeUnlockStatus.remainingSeconds / 60
                    let secs = activeUnlockStatus.remainingSeconds % 60
                    HStack(spacing: 10) {
                        Text("🔓")
                            .font(.title2)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(String(format: "Play Time Active · %02d:%02d left", mins, secs))
                                .font(.subheadline.monospacedDigit().weight(.heavy))
                                .foregroundStyle(.white)
                            if let exp = activeUnlockStatus.expiresAt {
                                Text("Apps will automatically re-lock at \(exp.formatted(date: .omitted, time: .shortened))")
                                    .font(.caption2.weight(.semibold))
                                    .foregroundStyle(.white.opacity(0.9))
                            }
                        }
                        Spacer()
                    }
                    .padding(14)
                    .background(LinearGradient(colors: [.green, .teal], startPoint: .leading, endPoint: .trailing))
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    .shadow(color: .green.opacity(0.28), radius: 6, y: 3)
                }
                if let msg = statusMessage {
                    HStack(spacing: 8) {
                        Image(systemName: "sparkles")
                        Text(msg)
                            .font(.subheadline.bold())
                    }
                    .foregroundStyle(.white)
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color(argbHex: palette.primaryHex))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
                content()
            }
            .padding(16)
        }
        .background(Color(argbHex: palette.backgroundHex).ignoresSafeArea())
        .onReceive(childPlayTimer) { _ in
            activeUnlockStatus = AppleScreenTimePlayControlAdapter.shared.temporaryUnlockStatus()
        }
    }

    // Vibrant Gradient Adventure Status Card
    private var headerCard: some View {
        let av = avatarInfo(avatarId)
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .center, spacing: 12) {
                AvatarMedallion(avatarKey: avatarId, size: 54, accessoryEmoji: equippedCosmetics?.accessoryEmoji)
                VStack(alignment: .leading, spacing: 4) {
                    Text(initialChild.displayName)
                        .font(.title3.weight(.heavy))
                        .foregroundStyle(.white)
                    let currentLvl = progress?.gameLevel ?? initialChild.gameLevel
                    Text("\(mascot?.stageTitle ?? av.label) · \(currentLvl == 0 ? "Starter" : "Lv.\(currentLvl)")")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.white.opacity(0.92))
                    HStack(spacing: 6) {
                        if let streak = progress?.streakDays, streak > 0 {
                            Text("🔥 \(streak)-Day Streak")
                                .font(.caption2.weight(.black))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 3)
                                .background(Color.orange.opacity(0.85))
                                .clipShape(Capsule())
                        }
                        if let badgeLabel = equippedCosmetics?.titleBadgeLabel,
                           let badgeEmoji = equippedCosmetics?.titleBadgeEmoji {
                            Text("\(badgeEmoji) \(badgeLabel)")
                                .font(.caption2.weight(.heavy))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 3)
                                .background(.white.opacity(0.22))
                                .clipShape(Capsule())
                        }
                    }
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 4) {
                    TokenPillBadge(amount: wallet?.availableBalance ?? 0)
                    if (wallet?.pendingBalance ?? 0) > 0 {
                        Text("\(wallet?.pendingBalance ?? 0) Reserved")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(.white.opacity(0.85))
                    }
                }
            }

            VStack(alignment: .leading, spacing: 6) {
                let currentLvl = progress?.gameLevel ?? initialChild.gameLevel
                let lifetimeTokens = progress?.lifetimeEarnedTokens ?? 0
                let tokensPerLevel = max(progress?.tokensPerLevel ?? 50, 1)
                let tokensInto = progress?.tokensIntoCurrentLevel ?? 0
                let tokensRemaining = progress?.tokensRemainingForNextLevel ?? 50
                HStack {
                    Text("Lifetime Tokens: \(lifetimeTokens) 🪙")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.white.opacity(0.92))
                    Spacer()
                    Text(tokensRemaining == 0 ? "Tokens ready for Lv.\(currentLvl + 1)!" : "\(tokensRemaining) tokens to Lv.\(currentLvl + 1)")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.white.opacity(0.92))
                }
                let tokenProgress = min(max(Double(tokensInto) / Double(tokensPerLevel), 0.0), 1.0)
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(.white.opacity(0.28))
                        Capsule()
                            .fill(LinearGradient(colors: [.yellow, .mint], startPoint: .leading, endPoint: .trailing))
                            .frame(width: max(12, geo.size.width * tokenProgress))
                    }
                }
                .frame(height: 10)

                if let worldStatuses = progress?.worldExplorerStatuses, !worldStatuses.isEmpty {
                    let completed = progress?.completedWorldsForNextLevel ?? 0
                    let required = progress?.requiredWorldsForNextLevel ?? 3
                    HStack(spacing: 6) {
                        Text("Worlds (\(completed)/\(required)):")
                            .font(.caption2.weight(.heavy))
                            .foregroundStyle(.white.opacity(0.92))
                        ForEach(worldStatuses, id: \.worldId) { ws in
                            HStack(spacing: 2) {
                                Text(worldShortEmoji(slug: ws.worldSlug))
                                Text(ws.completedForCurrentLevel ? "✓" : "○")
                                    .font(.caption2.weight(.black))
                            }
                            .font(.caption2)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 3)
                            .background(ws.completedForCurrentLevel ? Color.green.opacity(0.65) : Color.white.opacity(0.18))
                            .clipShape(Capsule())
                        }
                        Spacer()
                    }
                    .padding(.top, 2)
                }

                if let blocker = progress?.levelUpBlockerNote {
                    Text("🧭 \(blocker)")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.yellow)
                }
            }
        }
        .padding(18)
        .background(cardThemeGradient(themeId: equippedCosmetics?.cardThemeId, ageGroup: childContext.ageGroup))
        .clipShape(RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp)))
        .shadow(color: Color(argbHex: palette.primaryHex).opacity(0.32), radius: 10, y: 5)
    }

    // MARK: Tab 0 — Home
    @ViewBuilder
    private var homeContent: some View {
        if let m = mascot {
            sectionCard("🐾 Mascot Companion · \(m.stageNumber == 0 ? "Starter" : "Stage \(m.stageNumber)/\(m.totalStages)")") {
                HStack(spacing: 14) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 16)
                            .fill(LinearGradient(colors: [.orange.opacity(0.22), .purple.opacity(0.22)], startPoint: .topLeading, endPoint: .bottomTrailing))
                            .frame(width: 64, height: 64)
                        Text(m.companionEmoji)
                            .font(.system(size: 32))
                    }
                    VStack(alignment: .leading, spacing: 5) {
                        HStack {
                            Text(m.stageTitle)
                                .font(.headline.weight(.heavy))
                                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                            Spacer()
                            if m.nextStageTokens != nil {
                                Text("\(m.tokensRemainingForNextStage) 🪙 to evolve")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(.purple)
                            } else {
                                Text("MAX STAGE 🌟")
                                    .font(.caption2.weight(.heavy))
                                    .foregroundStyle(.orange)
                            }
                        }
                        Text(m.cheerMessage)
                            .font(.caption)
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                        ProgressView(value: m.stageProgressFraction, total: 1.0)
                            .tint(.purple)
                    }
                }
            }
        }

        sectionCard("🎯 Today's Missions") {
            ForEach(missions, id: \.missionId) { m in
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(m.title)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                            Text("\(m.progress)/\(m.target) completed")
                                .font(.caption)
                                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                        }
                        Spacer()
                        if m.canClaim {
                            Button {
                                Task {
                                    if let res = try? await store.authority.missions.claimMissionReward(
                                        childContext: childContext,
                                        missionId: m.missionId,
                                        periodKey: m.periodKey
                                    ) {
                                        switch unwrap(res) {
                                        case .success(let tx):
                                            feel.playUnlock()
                                            celebrationBurstId += 1
                                            statusMessage = "Claimed +\(tx.amount) mission tokens!"
                                            await refreshChildState()
                                        case .failure(let err):
                                            statusMessage = err.message
                                        }
                                    }
                                }
                            } label: {
                                Text("Claim +\(m.rewardTokens) 🪙")
                                    .font(.caption.weight(.heavy))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(Color(argbHex: palette.successHex))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        } else {
                            TokenPillBadge(amount: m.rewardTokens, prefix: "+", compact: true)
                        }
                    }
                    ProgressView(value: Double(min(m.progress, m.target)), total: Double(max(m.target, 1)))
                        .tint(Color(argbHex: palette.successHex))
                }
                .padding(12)
                .background(Color(argbHex: palette.backgroundHex))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
        }

        sectionCard("🎮 Interactive Mini-Games Arcade") {
            Text("Hands-on games that earn real tokens & unlock your 5-world level checklist!")
                .font(.caption)
                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 12) {
                    ForEach(InteractiveMiniGameKind.allCases) { kind in
                        let hasBonus = progress?.worldExplorerStatuses.first(where: { $0.worldSlug == kind.worldSlug })?.hasFreshDailyBonus == true
                        Button {
                            feel.playTap()
                            activeInteractiveGame = kind
                        } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    Text(kind.emoji)
                                        .font(.title)
                                    Spacer()
                                    if hasBonus {
                                        Text("🔥 +2")
                                            .font(.caption2.weight(.black))
                                            .foregroundStyle(.white)
                                            .padding(.horizontal, 7)
                                            .padding(.vertical, 3)
                                            .background(.white.opacity(0.25))
                                            .clipShape(Capsule())
                                    }
                                }
                                Text(kind.title)
                                    .font(.subheadline.weight(.heavy))
                                    .foregroundStyle(.white)
                                    .lineLimit(2)
                                Text(kind.worldBadge)
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(.white.opacity(0.85))
                            }
                            .padding(14)
                            .frame(width: 162, height: 118, alignment: .topLeading)
                            .background(LinearGradient(colors: kind.colors, startPoint: .topLeading, endPoint: .bottomTrailing))
                            .clipShape(RoundedRectangle(cornerRadius: 18))
                            .shadow(color: kind.colors[0].opacity(0.28), radius: 6, y: 3)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.vertical, 2)
            }
        }

        sectionCard("🚀 Recommended Quests") {
            if let nextSkill = progress?.nextUnlockableSkillName {
                HStack(spacing: 6) {
                    Image(systemName: "star.circle.fill")
                        .foregroundStyle(Color(argbHex: palette.secondaryHex))
                    Text("Next Skill Focus: \(nextSkill)")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(Color(argbHex: palette.secondaryHex))
                }
            }
            ForEach(recommendations, id: \.game.gameId) { rec in
                let wColors = worldColors(slug: rec.game.worldSlug)
                HStack(spacing: 12) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 12)
                            .fill(LinearGradient(colors: wColors, startPoint: .topLeading, endPoint: .bottomTrailing))
                            .frame(width: 46, height: 46)
                        Image(systemName: worldIcon(slug: rec.game.worldSlug))
                            .font(.headline)
                            .foregroundStyle(.white)
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        Text(rec.game.title)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                        Text(rec.reason)
                            .font(.caption)
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                    }
                    Spacer()
                    Button {
                        launchGame(rec.game.gameId)
                    } label: {
                        Text("Play")
                            .font(.subheadline.weight(.heavy))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)
                            .background(LinearGradient(colors: wColors, startPoint: .leading, endPoint: .trailing))
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
                .padding(12)
                .background(Color(argbHex: palette.backgroundHex))
                .clipShape(RoundedRectangle(cornerRadius: 14))
            }
        }

        let unlocked = achievements.filter(\.isUnlocked)
        sectionCard("🏆 Achievements (\(unlocked.count)/\(achievements.count))") {
            if unlocked.isEmpty {
                Text("Complete your first adventure quest to unlock your first trophy badge!")
                    .font(.footnote)
                    .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
            } else {
                ForEach(Array(unlocked.prefix(3)), id: \.achievementId) { ach in
                    HStack(spacing: 8) {
                        Text("⭐")
                        VStack(alignment: .leading, spacing: 2) {
                            Text(ach.title)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(Color(argbHex: palette.successHex))
                            Text(ach.description_)
                                .font(.caption)
                                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                        }
                    }
                }
            }
            Button {
                selectedTab = 3
            } label: {
                Label("Visit Rewards Store", systemImage: "gift.fill")
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(LinearGradient(colors: [.orange, .pink], startPoint: .leading, endPoint: .trailing))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: Tab 1 — Explore Worlds
    @ViewBuilder
    private var exploreWorldsContent: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 10) {
                worldFilterChip(title: "All Worlds", icon: "globe.americas.fill", slug: nil, colors: [.indigo, .blue])
                ForEach(worlds, id: \.id) { w in
                    let hasBonus = progress?.worldExplorerStatuses.first(where: { $0.worldSlug == w.slug })?.hasFreshDailyBonus == true
                    worldFilterChip(title: hasBonus ? "\(w.name) 🔥" : w.name, icon: worldIcon(slug: w.slug), slug: w.slug, colors: worldColors(slug: w.slug))
                }
            }
            .padding(.vertical, 2)
        }

        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                if allowedDifficulties.count > 1 {
                    levelFilterChip(title: "All Levels", difficulty: nil, color: .indigo)
                }
                if allowedDifficulties.contains(.easy) {
                    levelFilterChip(title: "Lv.1 Easy", difficulty: .easy, color: difficultyColor(.easy))
                }
                if allowedDifficulties.contains(.medium) {
                    levelFilterChip(title: "Lv.2 Medium", difficulty: .medium, color: difficultyColor(.medium))
                }
                if allowedDifficulties.contains(.hard) {
                    levelFilterChip(title: "Lv.3 Hard 🔥", difficulty: .hard, color: difficultyColor(.hard))
                }
            }
            .padding(.vertical, 2)
        }

        let matchingMiniGames = InteractiveMiniGameKind.allCases.filter { kind in
            selectedWorldSlug == nil || kind.worldSlug == selectedWorldSlug
        }
        let todayPrefix = ISO8601DateFormatter().string(from: Date()).prefix(10)
        let adaptiveCardColumns = [GridItem(.adaptive(minimum: 320), spacing: 14)]
        if !matchingMiniGames.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                Text("🎮 Hands-On Interactive Mini-Games")
                    .font(.headline.weight(.heavy))
                    .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                LazyVGrid(columns: adaptiveCardColumns, spacing: 14) {
                    ForEach(matchingMiniGames) { kind in
                        let worldStatus = progress?.worldExplorerStatuses.first(where: { $0.worldSlug == kind.worldSlug })
                        let hasBonus = worldStatus?.hasFreshDailyBonus == true
                        let playedToday = gameHistory.contains { h in
                            h.sessionId.hasPrefix("interactive-\(kind.rawValue)-") && h.completedAt.hasPrefix(todayPrefix)
                        }
                        VStack(alignment: .leading, spacing: 0) {
                            HStack(spacing: 10) {
                                Text(kind.emoji)
                                    .font(.title3)
                                Text("INTERACTIVE · \(kind.worldBadge)")
                                    .font(.caption.weight(.heavy))
                                    .tracking(0.6)
                                    .foregroundStyle(.white)
                                Spacer()
                                if playedToday {
                                    Text("✓ Played Today")
                                        .font(.caption2.weight(.black))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(Color.green.opacity(0.72))
                                        .clipShape(Capsule())
                                } else if hasBonus {
                                    Text("🔥 +2 Daily Bonus")
                                        .font(.caption2.weight(.black))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(.white.opacity(0.24))
                                        .clipShape(Capsule())
                                }
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)
                            .background(LinearGradient(colors: kind.colors, startPoint: .leading, endPoint: .trailing))

                            VStack(alignment: .leading, spacing: 10) {
                                HStack(alignment: .top) {
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(kind.title)
                                            .font(.title3.weight(.heavy))
                                            .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                                        Text(kind.subtitle)
                                            .font(.caption.weight(.semibold))
                                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                                    }
                                    Spacer()
                                    TokenPillBadge(amount: hasBonus ? 8 : 6, prefix: "+", compact: true)
                                }
                                Spacer(minLength: 4)
                                Button {
                                    feel.playTap()
                                    activeInteractiveGame = kind
                                } label: {
                                    HStack {
                                        Image(systemName: "gamecontroller.fill")
                                        Text("Play Interactive Game")
                                            .font(.headline.weight(.bold))
                                    }
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity, minHeight: max(CGFloat(palette.minTouchTargetDp), 50))
                                    .background(LinearGradient(colors: kind.colors, startPoint: .leading, endPoint: .trailing))
                                    .clipShape(RoundedRectangle(cornerRadius: 14))
                                }
                                .buttonStyle(.plain)
                            }
                            .padding(16)
                            .frame(maxHeight: .infinity, alignment: .top)
                            .background(Color(argbHex: palette.surfaceHex))
                        }
                        .clipShape(RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp)))
                        .shadow(color: .black.opacity(0.08), radius: 8, y: 4)
                    }
                }
            }
        }

        let displayedGames = games.filter { g in
            selectedDifficultyFilter == nil || g.difficulty == selectedDifficultyFilter
        }

        LazyVGrid(columns: adaptiveCardColumns, spacing: 14) {
            ForEach(displayedGames, id: \.gameId) { g in
                let wColors = worldColors(slug: g.worldSlug)
                VStack(alignment: .leading, spacing: 0) {
                    // Colorful World Accent Banner
                    HStack(spacing: 10) {
                        Image(systemName: worldIcon(slug: g.worldSlug))
                            .font(.headline)
                            .foregroundStyle(.white)
                        Text(g.worldName.uppercased())
                            .font(.caption.weight(.heavy))
                            .tracking(0.6)
                            .foregroundStyle(.white)
                        Spacer()
                        DifficultyPill(difficulty: g.difficulty)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(LinearGradient(colors: wColors, startPoint: .leading, endPoint: .trailing))

                    VStack(alignment: .leading, spacing: 10) {
                        HStack(alignment: .top) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(g.title)
                                    .font(.title3.weight(.heavy))
                                    .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                                Text("\(g.primarySkillName) · \(g.questionCount)/run (\(g.questionBankSize) Qs)")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 4) {
                                TokenPillBadge(amount: g.effectiveRewardTokens, prefix: "+", compact: true)
                                if let note = g.rewardStatusNote {
                                    Text(note)
                                        .font(.caption2.weight(.heavy))
                                        .foregroundStyle(g.isSoftBraked ? .orange : .green)
                                        .multilineTextAlignment(.trailing)
                                }
                            }
                        }

                        Text(g.instructions)
                            .font(.subheadline)
                            .foregroundStyle(Color(argbHex: palette.textPrimaryHex))

                        Spacer(minLength: 4)
                        Button {
                            launchGame(g.gameId)
                        } label: {
                            HStack {
                                Image(systemName: "play.fill")
                                Text("Start Quest")
                                    .font(.headline.weight(.bold))
                            }
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: max(CGFloat(palette.minTouchTargetDp), 50))
                            .background(LinearGradient(colors: wColors, startPoint: .leading, endPoint: .trailing))
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                            .shadow(color: wColors[0].opacity(0.32), radius: 6, y: 3)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(16)
                    .frame(maxHeight: .infinity, alignment: .top)
                    .background(Color(argbHex: palette.surfaceHex))
                }
                .clipShape(RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp)))
                .shadow(color: .black.opacity(0.08), radius: 8, y: 4)
            }
        }

        if !courses.isEmpty {
            Text("📚 Self-Paced Learning Courses")
                .font(.headline.weight(.heavy))
                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                .padding(.top, 8)
            ForEach(courses, id: \.courseId) { c in
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text(c.subjectName.uppercased())
                            .font(.caption2.weight(.heavy))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(Color(argbHex: palette.secondaryHex).opacity(0.18))
                            .foregroundStyle(Color(argbHex: palette.secondaryHex))
                            .clipShape(Capsule())
                        Spacer()
                        Text("\(c.completedLessons)/\(c.totalLessons) Lessons")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                    }
                    Text(c.title)
                        .font(.headline.weight(.bold))
                        .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                    ProgressView(value: Double(c.completedLessons), total: Double(max(c.totalLessons, 1)))
                        .tint(Color(argbHex: palette.secondaryHex))
                    Button {
                        activeCourse = c
                    } label: {
                        Text(c.certificateCode != nil ? "🎓 View Certificate" : "Open Course")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: max(CGFloat(palette.minTouchTargetDp), 46))
                            .background(Color(argbHex: palette.secondaryHex))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                    .buttonStyle(.plain)
                }
                .padding(16)
                .background(Color(argbHex: palette.surfaceHex))
                .clipShape(RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp)))
                .shadow(color: .black.opacity(0.06), radius: 6, y: 3)
            }
        }
    }

    private func levelFilterChip(title: String, difficulty: Difficulty?, color: Color) -> some View {
        let isSelected = selectedDifficultyFilter == difficulty
        return Button {
            selectedDifficultyFilter = difficulty
        } label: {
            Text(title)
                .font(.caption.weight(.heavy))
                .foregroundStyle(isSelected ? .white : color)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(isSelected ? color : color.opacity(0.14))
                .overlay(Capsule().stroke(color.opacity(0.5), lineWidth: 1))
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private func worldFilterChip(title: String, icon: String, slug: String?, colors: [Color]) -> some View {
        let isSelected = selectedWorldSlug == slug
        return Button {
            selectedWorldSlug = slug
        } label: {
            HStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.caption.bold())
                Text(title)
                    .font(.subheadline.weight(.bold))
            }
            .foregroundStyle(isSelected ? .white : Color(argbHex: palette.textPrimaryHex))
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(
                Group {
                    if isSelected {
                        LinearGradient(colors: colors, startPoint: .leading, endPoint: .trailing)
                    } else {
                        Color(argbHex: palette.surfaceHex)
                    }
                }
            )
            .overlay(
                Capsule().stroke(isSelected ? Color.clear : colors[0].opacity(0.45), lineWidth: 1.5)
            )
            .clipShape(Capsule())
            .shadow(color: isSelected ? colors[0].opacity(0.3) : .clear, radius: 5, y: 2)
        }
        .buttonStyle(.plain)
    }

    private func worldShortEmoji(slug: String) -> String {
        switch slug {
        case "math-kingdom": return "🔢"
        case "word-explorer": return "📖"
        case "science-galaxy": return "🔬"
        case "logic-universe": return "🧩"
        case "brain-teaser-arena": return "🧠"
        default: return "⭐"
        }
    }

    // MARK: Tab 2 — My Progress
    @ViewBuilder
    private var progressContent: some View {
        sectionCard("⚔️ Adventure Level & World Balance") {
            let lvl = progress?.gameLevel ?? 0
            let lvlLabel = lvl == 0 ? "Starter" : "Level \(lvl)"
            Text("\(lvlLabel) · \(progress?.lifetimeEarnedTokens ?? 0) Lifetime Tokens · \(progress?.tokensRemainingForNextLevel ?? 50) tokens to Level \(lvl + 1)")
                .font(.subheadline.weight(.bold))
                .foregroundStyle(Color(argbHex: palette.secondaryHex))
            Text("Level up every 50 lifetime tokens by exploring at least \(progress?.requiredWorldsForNextLevel ?? 3) different worlds. Spending tokens on rewards never reduces your level!")
                .font(.caption)
                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
            if let statuses = progress?.worldExplorerStatuses, !statuses.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(statuses, id: \.worldId) { ws in
                        HStack(spacing: 8) {
                            Text(worldShortEmoji(slug: ws.worldSlug))
                            Text(ws.worldName)
                                .font(.caption.weight(.bold))
                            Spacer()
                            if ws.hasFreshDailyBonus {
                                Text("🔥 +2 Daily Bonus")
                                    .font(.caption2.weight(.heavy))
                                    .foregroundStyle(.orange)
                            } else if ws.isSoftBraked {
                                Text("Resting (1 🪙)")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(.secondary)
                            }
                            Text(ws.completedForCurrentLevel ? "✓ Explored" : "Needed")
                                .font(.caption2.weight(.heavy))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background((ws.completedForCurrentLevel ? Color.green : Color.indigo).opacity(0.16))
                                .foregroundStyle(ws.completedForCurrentLevel ? .green : .indigo)
                                .clipShape(Capsule())
                        }
                    }
                }
                .padding(.top, 4)
            }
        }

        sectionCard("🌳 Academic Skill Tree") {
            ForEach(progress?.skillNodes ?? [], id: \.skillId) { node in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(node.skillName)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                        Spacer()
                        Text(node.masteryStatus.name.replacingOccurrences(of: "_", with: " "))
                            .font(.caption2.weight(.heavy))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(Color(argbHex: palette.secondaryHex).opacity(0.18))
                            .foregroundStyle(Color(argbHex: palette.secondaryHex))
                            .clipShape(Capsule())
                    }
                    Text("\(node.subjectName) · Lv.\(node.currentLevelNumber) \(node.currentLevelTitle)")
                        .font(.caption)
                        .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                    ProgressView(value: min(max(node.masteryScore, 0), 100), total: 100)
                        .tint(Color(argbHex: palette.successHex))
                    Text("Accuracy: \(Int(node.accuracyPct))% (\(node.totalAttempts) attempts) · Mastery Index: \(Int(node.masteryScore))%")
                        .font(.caption2)
                        .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                }
                .padding(12)
                .background(Color(argbHex: palette.backgroundHex))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
        }

        if !gameHistory.isEmpty {
            sectionCard("📜 Recent Completed Quests") {
                ForEach(gameHistory, id: \.resultId) { h in
                    HStack {
                        Text(h.passed ? "✅" : "💪")
                        VStack(alignment: .leading, spacing: 2) {
                            Text("\(h.gameTitle) (\(h.worldName))")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                            Text("Accuracy: \(Int(h.accuracyPct))% · \(h.passed ? "PASSED (+\(h.tokensAwarded) tokens)" : "PRACTICED")")
                                .font(.caption2)
                                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                        }
                        Spacer()
                    }
                }
            }
        }
    }

    // MARK: Tab 3 — Rewards Store
    @ViewBuilder
    private var rewardsContent: some View {
        sectionCard("✨ Avatar Gear, Badges & Themes Shop") {
            Text("Spend earned tokens anytime for instant avatar upgrades—no Screen Time setup needed!")
                .font(.caption)
                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))

            HStack(spacing: 8) {
                cosmeticCategoryChip(title: "👑 Gear", category: .accessory)
                cosmeticCategoryChip(title: "⚡ Badges", category: .titleBadge)
                cosmeticCategoryChip(title: "🌈 Themes", category: .cardTheme)
            }

            let filteredItems = cosmeticShop.filter { $0.category == selectedCosmeticCategory }
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                ForEach(filteredItems, id: \.itemId) { item in
                    VStack(spacing: 8) {
                        Text(item.emoji)
                            .font(.system(size: 36))
                        Text(item.title)
                            .font(.subheadline.weight(.heavy))
                            .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                            .multilineTextAlignment(.center)
                            .lineLimit(2)
                        Text(item.subtitle)
                            .font(.caption2)
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                            .multilineTextAlignment(.center)
                            .lineLimit(2)
                        Spacer(minLength: 2)
                        if item.isUnlocked {
                            Button {
                                feel.playTap()
                                if item.isEquipped {
                                    _ = store.authority.cosmetics.unequipCosmeticCategory(childContext: childContext, category: item.category)
                                    statusMessage = "Removed \(item.title)."
                                } else {
                                    _ = store.authority.cosmetics.equipCosmeticItem(childContext: childContext, itemId: item.itemId)
                                    statusMessage = "Equipped \(item.emoji) \(item.title)!"
                                }
                                Task { await refreshChildState() }
                            } label: {
                                Text(item.isEquipped ? "Equipped ✓" : "Equip")
                                    .font(.caption.weight(.heavy))
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(item.isEquipped ? Color(argbHex: palette.successHex) : Color.indigo)
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        } else {
                            Button {
                                guard item.canAfford else {
                                    feel.playWrong()
                                    let need = max(1, item.tokenCost - (wallet?.availableBalance ?? 0))
                                    rewardAlertTitle = "Not Enough Tokens Yet"
                                    rewardAlertMessage = "You need \(need) more tokens to unlock \(item.emoji) \(item.title). Complete a quest or interactive mini-game!"
                                    return
                                }
                                feel.playTap()
                                Task {
                                    do {
                                        let res = try await store.authority.cosmetics.unlockCosmeticItem(
                                            childContext: childContext,
                                            itemId: item.itemId
                                        )
                                        switch unwrap(res) {
                                        case .success(let unlocked):
                                            feel.playUnlock()
                                            celebrationBurstId += 1
                                            statusMessage = "Unlocked & equipped \(unlocked.emoji) \(unlocked.title)!"
                                            rewardAlertTitle = "🎉 Unlocked!"
                                            rewardAlertMessage = "\(unlocked.emoji) \(unlocked.title) is now equipped on your profile!"
                                            await refreshChildState()
                                        case .failure(let err):
                                            feel.playWrong()
                                            statusMessage = err.message
                                            rewardAlertTitle = "Could Not Unlock"
                                            rewardAlertMessage = err.message
                                        }
                                    } catch {
                                        feel.playWrong()
                                        rewardAlertTitle = "Could Not Unlock"
                                        rewardAlertMessage = error.localizedDescription
                                    }
                                }
                            } label: {
                                Text("Unlock · \(item.tokenCost) 🪙")
                                    .font(.caption.weight(.heavy))
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(
                                        item.canAfford
                                            ? LinearGradient(colors: [.orange, .pink], startPoint: .leading, endPoint: .trailing)
                                            : LinearGradient(colors: [.gray.opacity(0.55), .gray.opacity(0.45)], startPoint: .leading, endPoint: .trailing)
                                    )
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, minHeight: 168)
                    .background(Color(argbHex: palette.backgroundHex))
                    .overlay(
                        RoundedRectangle(cornerRadius: 16)
                            .stroke(item.isEquipped ? Color(argbHex: palette.successHex) : (item.isUnlocked ? Color.indigo.opacity(0.4) : Color.clear), lineWidth: 2)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                }
            }
        }

        let visibleRewards = rewardsCatalog.filter { item in
            (store.playControlEnabled && !store.isLiteEdition) || item.rewardType != "APP_TIME"
        }

        sectionCard(store.playControlEnabled && !store.isLiteEdition ? "🎁 Family & PlayControl Rewards" : "🎁 Family Rewards") {
            if visibleRewards.isEmpty {
                Text("Ask a parent in Parent Mode to add custom family rewards (like Movie Night or Ice Cream)!")
                    .font(.footnote)
                    .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
            } else {
                ForEach(visibleRewards, id: \.priceTierId) { item in
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text(item.durationMinutes != nil ? "\(item.title) · \(item.durationMinutes!.int64Value) min" : item.title)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                            Spacer()
                            TokenPillBadge(amount: item.tokenCost, compact: true)
                        }
                        Text(item.availabilityNote)
                            .font(.caption)
                            .foregroundStyle(item.availability == .available ? Color(argbHex: palette.successHex) : Color(argbHex: palette.dangerHex))
                        if item.availability == .available {
                            let isBusy = isRedeemingTierId == item.priceTierId
                            Button {
                                guard !isBusy else { return }
                                feel.playTap()
                                isRedeemingTierId = item.priceTierId
                                Task {
                                    defer { isRedeemingTierId = nil }
                                    do {
                                        let res = try await store.authority.rewards.requestRewardRedemption(
                                            childContext: childContext,
                                            rewardId: item.rewardId,
                                            priceTierId: item.priceTierId,
                                            operationId: IosAuthorityFactory.shared.doNewOperationId()
                                        )
                                        switch unwrap(res) {
                                        case .success(let req):
                                            feel.playUnlock()
                                            celebrationBurstId += 1
                                            statusMessage = "Requested '\(req.rewardTitle)' — \(req.tokenCost) tokens reserved!"
                                            rewardAlertTitle = "🎟️ Reward Requested!"
                                            rewardAlertMessage = "Requested '\(req.rewardTitle)' (\(req.tokenCost) tokens reserved). Ask a parent to approve it in Parent Mode → Approvals!"
                                            await refreshChildState()
                                        case .failure(let err):
                                            feel.playWrong()
                                            statusMessage = err.message
                                            rewardAlertTitle = "Cannot Request Reward"
                                            rewardAlertMessage = err.message
                                        }
                                    } catch {
                                        feel.playWrong()
                                        statusMessage = error.localizedDescription
                                        rewardAlertTitle = "Cannot Request Reward"
                                        rewardAlertMessage = error.localizedDescription
                                    }
                                }
                            } label: {
                                Text(isBusy ? "Requesting…" : "Redeem / Request (\(item.tokenCost) Tokens)")
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(Color(argbHex: palette.primaryHex))
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)
                            .disabled(isBusy)
                        }
                    }
                    .padding(12)
                    .background(Color(argbHex: palette.backgroundHex))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
        }

        if !redemptions.isEmpty {
            sectionCard("🎟️ My Reward Requests") {
                ForEach(redemptions, id: \.requestId) { req in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("\(req.rewardTitle) (\(req.tokenCost) 🪙)")
                                .font(.subheadline.bold())
                                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                            Text("Status: \(req.status)\(req.rejectionReason.map { " — \($0)" } ?? "")")
                                .font(.caption)
                                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                        }
                        Spacer()
                        if req.status == "PENDING_APPROVAL" {
                            Button("Cancel") {
                                feel.playTap()
                                Task {
                                    do {
                                        let res = try await store.authority.rewards.cancelPendingRedemptionByChild(
                                            childContext: childContext,
                                            requestId: req.requestId,
                                            operationId: IosAuthorityFactory.shared.doNewOperationId()
                                        )
                                        switch unwrap(res) {
                                        case .success(let cancelled):
                                            statusMessage = "Cancelled request & refunded \(cancelled.tokenCost) tokens."
                                            rewardAlertTitle = "Request Cancelled"
                                            rewardAlertMessage = "Refunded \(cancelled.tokenCost) tokens back to your wallet."
                                            await refreshChildState()
                                        case .failure(let err):
                                            feel.playWrong()
                                            rewardAlertTitle = "Could Not Cancel"
                                            rewardAlertMessage = err.message
                                        }
                                    } catch {
                                        feel.playWrong()
                                        rewardAlertTitle = "Could Not Cancel"
                                        rewardAlertMessage = error.localizedDescription
                                    }
                                }
                            }
                            .buttonStyle(.bordered)
                        } else if req.status == "APPROVED" && req.rewardType == "APP_TIME" {
                            Button("▶ Start Play Time") {
                                feel.playTap()
                                Task {
                                    do {
                                        let res = try await store.authority.playControl.startAppTimeSession(
                                            childContext: childContext,
                                            requestId: req.requestId,
                                            operationId: IosAuthorityFactory.shared.doNewOperationId()
                                        )
                                        switch unwrap(res) {
                                        case .success(let sess):
                                            feel.playUnlock()
                                            celebrationBurstId += 1
                                            statusMessage = "🔓 Unlocked '\(sess.appName)' for \(sess.authorizedMinutes) min!"
                                            rewardAlertTitle = "🔓 Play Time Started!"
                                            rewardAlertMessage = "Apps are unlocked for \(sess.authorizedMinutes) minutes and will automatically lock again when time is up!"
                                            await refreshChildState()
                                        case .failure(let err):
                                            feel.playWrong()
                                            rewardAlertTitle = "Could Not Start Play Time"
                                            rewardAlertMessage = err.message
                                        }
                                    } catch {
                                        feel.playWrong()
                                        rewardAlertTitle = "Could Not Start Play Time"
                                        rewardAlertMessage = error.localizedDescription
                                    }
                                }
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(.green)
                        }
                    }
                }
            }
        }

        if !transactions.isEmpty {
            sectionCard("📒 Token Wallet Ledger") {
                ForEach(transactions, id: \.id) { tx in
                    Text("• [\(tx.type.name)] \(tx.amount)t (\(tx.sourceActivity)) → Avail: \(tx.availableAfter)t, Pend: \(tx.pendingAfter)t")
                        .font(.caption)
                        .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                }
            }
        }
    }

    // MARK: Tab 4 — My Profile
    @ViewBuilder
    private var profileContent: some View {
        sectionCard("🎭 Choose Your Adventure Avatar") {
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                ForEach(iosAvatarPresets) { preset in
                    let isSelected = avatarId == preset.key
                    Button {
                        feel.playTap()
                        avatarId = preset.key
                        _ = store.authority.family.updateChildOwnPreferences(
                            childContext: childContext,
                            avatarPresetId: preset.key,
                            audioInstructionsEnabled: audioEnabled
                        )
                        statusMessage = "Avatar updated to \(preset.label)!"
                        Task { await refreshChildState() }
                    } label: {
                        VStack(spacing: 6) {
                            AvatarMedallion(avatarKey: preset.key, size: 54, accessoryEmoji: isSelected ? equippedCosmetics?.accessoryEmoji : nil)
                                .overlay(
                                    Circle().stroke(isSelected ? Color(argbHex: palette.primaryHex) : Color.clear, lineWidth: 3.5)
                                )
                            Text(preset.label)
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                                .lineLimit(1)
                        }
                        .padding(8)
                        .frame(maxWidth: .infinity)
                        .background(isSelected ? Color(argbHex: palette.primaryHex).opacity(0.14) : Color(argbHex: palette.backgroundHex))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                    .buttonStyle(.plain)
                }
            }

            Toggle("🎵 Sound Effects & Haptics", isOn: $feel.soundAndHapticsEnabled)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                .onChange(of: feel.soundAndHapticsEnabled) { enabled in
                    if enabled { feel.playTap() }
                    statusMessage = enabled ? "Sound effects & haptics enabled!" : "Sound effects & haptics muted."
                }

            Toggle("🔊 Read Instructions Aloud", isOn: $audioEnabled)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                .onChange(of: audioEnabled) { enabled in
                    _ = store.authority.family.updateChildOwnPreferences(
                        childContext: childContext,
                        avatarPresetId: avatarId,
                        audioInstructionsEnabled: enabled
                    )
                    statusMessage = enabled ? "Voice instructions enabled." : "Voice instructions muted."
                }
        }

        if let m = mascot {
            sectionCard("🐾 \(m.speciesName) Evolution Journey") {
                ForEach(m.stages, id: \.stageNumber) { st in
                    HStack(spacing: 12) {
                        Text(st.isUnlocked ? st.companionEmoji : "🔒")
                            .font(.title2)
                            .frame(width: 44, height: 44)
                            .background(st.isCurrent ? Color.purple.opacity(0.18) : Color(argbHex: palette.backgroundHex))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                Text("Stage \(st.stageNumber): \(st.title)")
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(st.isUnlocked ? Color(argbHex: palette.textPrimaryHex) : Color(argbHex: palette.textSecondaryHex))
                                if st.isCurrent {
                                    Text("CURRENT")
                                        .font(.caption2.weight(.heavy))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(Color.purple)
                                        .clipShape(Capsule())
                                }
                            }
                            Text("\(st.minTokens) Tokens · \(st.perkText)")
                                .font(.caption2)
                                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                        }
                        Spacer()
                    }
                    .padding(10)
                    .background(st.isCurrent ? Color.purple.opacity(0.08) : Color(argbHex: palette.backgroundHex))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
        }

        sectionCard("🏅 Achievements Gallery") {
            ForEach(achievements, id: \.achievementId) { ach in
                HStack(spacing: 8) {
                    Text(ach.isUnlocked ? "🌟" : "🔒")
                    VStack(alignment: .leading, spacing: 2) {
                        Text(ach.title)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(ach.isUnlocked ? Color(argbHex: palette.successHex) : Color(argbHex: palette.textSecondaryHex))
                        Text(ach.description_)
                            .font(.caption2)
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                    }
                }
            }
        }

        Button {
            store.reloadFamilyState()
            store.route = .profilePicker
        } label: {
            Label("Exit to Family Profile Picker", systemImage: "arrow.left.circle.fill")
                .font(.subheadline.weight(.bold))
                .frame(maxWidth: .infinity, minHeight: max(CGFloat(palette.minTouchTargetDp), 48))
        }
        .buttonStyle(.bordered)
    }

    private func cosmeticCategoryChip(title: String, category: CosmeticCategory) -> some View {
        let isSelected = selectedCosmeticCategory == category
        return Button {
            feel.playTap()
            selectedCosmeticCategory = category
        } label: {
            Text(title)
                .font(.caption.weight(.heavy))
                .foregroundStyle(isSelected ? .white : Color(argbHex: palette.primaryHex))
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
                .background(isSelected ? Color(argbHex: palette.primaryHex) : Color(argbHex: palette.primaryHex).opacity(0.12))
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private func sectionCard<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title)
                .font(.headline.weight(.heavy))
                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
            content()
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(argbHex: palette.surfaceHex))
        .clipShape(RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp)))
        .shadow(color: .black.opacity(0.06), radius: 7, y: 3)
    }
}

// MARK: - Active Game Session Player

private struct IosActiveGameSessionView: View {
    @ObservedObject private var feel = IosGameFeelEngine.shared
    let authority: LocalAuthority
    let childContext: ChildContext
    let session: GameSessionView
    let palette: ThemePaletteTokens
    let themeSegment: AgeThemeSegment
    let audioEnabled: Bool
    let onReplay: () -> Void
    let onExit: () -> Void

    @State private var currentIndex = 0
    @State private var currentStreak = 0
    @State private var bestStreak = 0
    @State private var confettiBurstId = 0
    @State private var feedback: AnswerFeedbackView?
    @State private var hintText: String?
    @State private var hintsUsedCount = 0
    @State private var eliminatedOptions: Set<String> = []
    @State private var revealedAnswer: RevealedAnswerView?
    @State private var completionResult: GameCompletionResultView?
    @State private var errorMessage: String?

    private func resetQuestionStateAndAdvance() {
        feel.playTap()
        let isLast = currentIndex == session.questions.count - 1
        if !isLast {
            feedback = nil
            hintText = nil
            hintsUsedCount = 0
            eliminatedOptions = []
            revealedAnswer = nil
            errorMessage = nil
            currentIndex += 1
        } else {
            Task {
                if let doneRes = try? await authority.games.completeGame(
                    childContext: childContext,
                    sessionId: session.sessionId
                ) {
                    switch unwrap(doneRes) {
                    case .success(let done):
                        completionResult = done
                        feel.playVictory(passed: done.passed)
                        if done.passed {
                            confettiBurstId += 1
                        }
                    case .failure(let err):
                        errorMessage = err.message
                    }
                }
            }
        }
    }

    private func triggerHint(for question: GamePromptQuestionView) {
        let res = authority.games.requestHint(
            childContext: childContext,
            sessionId: session.sessionId,
            position: question.position,
            alreadyEliminatedOptions: Array(eliminatedOptions)
        )
        switch unwrap(res) {
        case .success(let h):
            feel.playHint()
            hintText = h.hintText
            hintsUsedCount += 1
            if let elim = h.eliminatedOption {
                eliminatedOptions.insert(elim)
            }
            errorMessage = nil
        case .failure(let err):
            errorMessage = err.message
        }
    }

    private func triggerRevealAnswer(for question: GamePromptQuestionView) {
        let res = authority.games.revealAnswer(
            childContext: childContext,
            sessionId: session.sessionId,
            position: question.position
        )
        switch unwrap(res) {
        case .success(let rev):
            feel.playHint()
            revealedAnswer = rev
            errorMessage = nil
        case .failure(let err):
            errorMessage = err.message
        }
    }

    var body: some View {
        NavigationStack {
            if let result = completionResult {
                ZStack {
                    ScrollView {
                        VStack(spacing: 18) {
                            VStack(spacing: 10) {
                                Text(result.passed ? "🏆" : "✨")
                                    .font(.system(size: 64))
                                Text(result.passed ? "Quest Complete!" : "Great Practice!")
                                    .font(.largeTitle.weight(.heavy))
                                    .foregroundStyle(.white)
                                Text(result.gameTitle)
                                    .font(.headline)
                                    .foregroundStyle(.white.opacity(0.9))
                                if bestStreak >= 2 {
                                    Text("🔥 Best Combo Streak: \(bestStreak)×")
                                        .font(.caption.weight(.black))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 6)
                                        .background(.white.opacity(0.22))
                                        .clipShape(Capsule())
                                }
                            }
                            .padding(24)
                            .frame(maxWidth: .infinity)
                            .background(
                                LinearGradient(
                                    colors: result.passed
                                        ? [Color(red: 0.06, green: 0.74, blue: 0.50), Color(red: 0.04, green: 0.56, blue: 0.80)]
                                        : [Color(red: 0.44, green: 0.34, blue: 0.96), Color(red: 0.78, green: 0.30, blue: 0.72)],
                                    startPoint: .topLeading, endPoint: .bottomTrailing
                                )
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 24))
                            .shadow(color: .black.opacity(0.15), radius: 10, y: 5)

                            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                                resultStatTile("Score", value: "\(result.correctCount)/\(result.totalQuestions) (\(Int(result.accuracyPct))%)", color: .blue)
                                resultStatTile("Tokens Earned", value: "+\(result.tokensAwarded) 🪙", color: .orange)
                                resultStatTile("Adventure Level", value: result.newGameLevel == 0 ? "Starter" : "Lv.\(result.newGameLevel)", color: .purple)
                                resultStatTile("Balance", value: "\(result.newAvailableTokens) 🪙", color: .green)
                            }

                            if result.leveledUp {
                                Text("🎉 LEVEL UP! Welcome to Level \(result.newGameLevel)!")
                                    .font(.headline.weight(.heavy))
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(12)
                                    .background(LinearGradient(colors: [.purple, .pink], startPoint: .leading, endPoint: .trailing))
                                    .clipShape(RoundedRectangle(cornerRadius: 14))
                            }

                            if !result.rewardBreakdownNote.isEmpty {
                                Text(result.rewardBreakdownNote)
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(result.wasSoftBraked ? .orange : Color(argbHex: palette.textSecondaryHex))
                                    .multilineTextAlignment(.center)
                            }

                            if !result.newlyUnlockedAchievements.isEmpty {
                                VStack(alignment: .leading, spacing: 6) {
                                    Text("🎉 New Achievements Unlocked!")
                                        .font(.headline.bold())
                                    ForEach(result.newlyUnlockedAchievements, id: \.self) { badge in
                                        Text("★ \(badge)")
                                            .font(.subheadline.bold())
                                            .foregroundStyle(Color(argbHex: palette.successHex))
                                    }
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(16)
                                .background(Color(argbHex: palette.surfaceHex))
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                            }

                            Button {
                                feel.playTap()
                                onReplay()
                            } label: {
                                HStack {
                                    Image(systemName: "arrow.triangle.2.circlepath")
                                    Text("Play Again (Fresh Questions)")
                                        .font(.headline.weight(.bold))
                                }
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: max(CGFloat(palette.minTouchTargetDp), 54))
                                .background(LinearGradient(colors: [.orange, .pink], startPoint: .leading, endPoint: .trailing))
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                            }
                            .buttonStyle(.plain)

                            Button {
                                feel.playTap()
                                onExit()
                            } label: {
                                Text("Back to Adventure Hub")
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity, minHeight: max(CGFloat(palette.minTouchTargetDp), 50))
                                    .background(ageHeroGradient(for: childContext.ageGroup))
                                    .clipShape(RoundedRectangle(cornerRadius: 16))
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(20)
                    }
                    .background(Color(argbHex: palette.backgroundHex).ignoresSafeArea())

                    IosConfettiOverlayView(triggerId: confettiBurstId)
                        .ignoresSafeArea()
                }
            } else if currentIndex < session.questions.count {
                let q = session.questions[currentIndex]
                let isSolved = feedback?.isCorrect == true
                VStack(spacing: 0) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("Challenge \(currentIndex + 1) of \(session.questions.count)")
                                .font(.caption.weight(.heavy))
                                .foregroundStyle(Color(argbHex: palette.primaryHex))
                            Spacer()
                            if currentStreak >= 2 {
                                IosComboStreakPill(streak: currentStreak)
                                    .animation(.spring(response: 0.35, dampingFraction: 0.6), value: currentStreak)
                            }
                            TokenPillBadge(amount: session.rewardTokensOnPass, prefix: "+", compact: true)
                        }
                        ProgressView(value: Double(currentIndex + 1), total: Double(max(session.questions.count, 1)))
                            .tint(Color(argbHex: palette.primaryHex))

                        if !isSolved {
                            HStack(spacing: 10) {
                                Button {
                                    triggerHint(for: q)
                                } label: {
                                    HStack(spacing: 5) {
                                        Image(systemName: "lightbulb.fill")
                                        Text(hintsUsedCount > 0 ? "Another Hint" : "Hint")
                                    }
                                    .font(.caption.weight(.heavy))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 7)
                                    .background(LinearGradient(colors: [.orange, .yellow], startPoint: .leading, endPoint: .trailing))
                                    .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)

                                Button {
                                    triggerRevealAnswer(for: q)
                                } label: {
                                    HStack(spacing: 5) {
                                        Image(systemName: "eye.fill")
                                        Text("Reveal Answer")
                                    }
                                    .font(.caption.weight(.heavy))
                                    .foregroundStyle(.indigo)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 7)
                                    .background(Color.indigo.opacity(0.14))
                                    .overlay(Capsule().stroke(Color.indigo.opacity(0.45), lineWidth: 1))
                                    .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)

                                Spacer()
                            }
                        }

                        if let hint = hintText, !isSolved {
                            HStack(alignment: .top, spacing: 8) {
                                Text("💡")
                                Text(hint)
                                    .font(.footnote.weight(.semibold))
                                    .foregroundStyle(Color(red: 0.48, green: 0.27, blue: 0.0))
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.yellow.opacity(0.22))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.orange.opacity(0.6), lineWidth: 1.5))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        }

                        if let rev = revealedAnswer, !isSolved {
                            VStack(alignment: .leading, spacing: 6) {
                                HStack(spacing: 6) {
                                    Text("👀")
                                    Text("Answer Revealed: \(rev.correctAnswer)")
                                        .font(.subheadline.weight(.heavy))
                                        .foregroundStyle(.indigo)
                                }
                                Text(rev.explanation)
                                    .font(.caption)
                                    .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                                Text("Tap '\(rev.correctAnswer)' below to retry & lock it in, or skip ahead.")
                                    .font(.caption2.weight(.semibold))
                                    .foregroundStyle(.secondary)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.indigo.opacity(0.12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.indigo.opacity(0.55), lineWidth: 1.5))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        }

                        if let err = errorMessage {
                            Text(err).font(.caption.bold()).foregroundStyle(.red)
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 10)

                    IosTemplateGameHostView(
                        gameTitle: session.gameTitle,
                        worldName: session.worldName,
                        templateKind: templateKind(for: session.templateId),
                        theme: themeSegment,
                        instructions: session.instructions,
                        question: IosGamePromptModel(
                            id: q.questionId,
                            position: Int(q.position),
                            prompt: q.prompt,
                            options: q.options
                        ),
                        audioEnabled: audioEnabled,
                        eliminatedOptions: eliminatedOptions
                    ) { selectedOption in
                        guard !isSolved else { return }
                        let res = authority.games.submitAnswer(
                            childContext: childContext,
                            sessionId: session.sessionId,
                            position: q.position,
                            selectedOption: selectedOption,
                            hintsUsed: Int32(hintsUsedCount)
                        )
                        switch unwrap(res) {
                        case .success(let fb):
                            feedback = fb
                            errorMessage = nil
                            if fb.isCorrect {
                                currentStreak += 1
                                bestStreak = max(bestStreak, currentStreak)
                                feel.playCorrect(streak: currentStreak)
                            } else {
                                currentStreak = 0
                                feel.playWrong()
                                eliminatedOptions.insert(selectedOption)
                            }
                        case .failure(let err):
                            errorMessage = err.message
                        }
                    }
                    .id(q.questionId)
                    .disabled(isSolved)

                    if let fb = feedback {
                        let isLast = currentIndex == session.questions.count - 1
                        let accentColor = fb.isCorrect ? Color(argbHex: palette.successHex) : Color(argbHex: palette.dangerHex)
                        VStack(alignment: .leading, spacing: 10) {
                            HStack(spacing: 8) {
                                Text(fb.isCorrect ? "🎉" : "🔄")
                                    .font(.title2)
                                Text(fb.isCorrect ? "Awesome! Correct!" : "Not quite — try another answer!")
                                    .font(.headline.weight(.heavy))
                                    .foregroundStyle(accentColor)
                            }
                            if fb.isCorrect {
                                Text(fb.explanation)
                                    .font(.subheadline)
                                    .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                                Button {
                                    resetQuestionStateAndAdvance()
                                } label: {
                                    Text(isLast ? "Finish Quest & Claim Rewards 🪙" : "Next Challenge →")
                                        .font(.headline.weight(.bold))
                                        .foregroundStyle(.white)
                                        .frame(maxWidth: .infinity, minHeight: max(CGFloat(palette.minTouchTargetDp), 52))
                                        .background(accentColor)
                                        .clipShape(RoundedRectangle(cornerRadius: 14))
                                }
                                .buttonStyle(.plain)
                            } else {
                                Text("Tap another choice above to retry, use a Hint, or Reveal Answer to learn why.")
                                    .font(.footnote)
                                    .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                                HStack(spacing: 10) {
                                    Button {
                                        triggerHint(for: q)
                                    } label: {
                                        Label("Hint", systemImage: "lightbulb.fill")
                                            .font(.subheadline.weight(.bold))
                                            .foregroundStyle(.white)
                                            .frame(maxWidth: .infinity, minHeight: 44)
                                            .background(Color.orange)
                                            .clipShape(RoundedRectangle(cornerRadius: 12))
                                    }
                                    .buttonStyle(.plain)

                                    Button {
                                        triggerRevealAnswer(for: q)
                                    } label: {
                                        Label("Reveal Answer", systemImage: "eye.fill")
                                            .font(.subheadline.weight(.bold))
                                            .foregroundStyle(.white)
                                            .frame(maxWidth: .infinity, minHeight: 44)
                                            .background(Color.indigo)
                                            .clipShape(RoundedRectangle(cornerRadius: 12))
                                    }
                                    .buttonStyle(.plain)
                                }
                                Button {
                                    resetQuestionStateAndAdvance()
                                } label: {
                                    Text(isLast ? "Finish Quest Anyway" : "Skip to Next Challenge →")
                                        .font(.caption.weight(.bold))
                                        .foregroundStyle(.secondary)
                                        .frame(maxWidth: .infinity)
                                        .padding(.top, 2)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(16)
                        .background(Color(argbHex: palette.surfaceHex))
                        .overlay(
                            RoundedRectangle(cornerRadius: 18)
                                .stroke(accentColor, lineWidth: 2.5)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 18))
                        .shadow(color: accentColor.opacity(0.22), radius: 8, y: 3)
                        .padding(16)
                    }
                }
                .background(Color(argbHex: palette.backgroundHex).ignoresSafeArea())
                .navigationTitle(session.gameTitle)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .topBarLeading) {
                        Button("Exit") { onExit() }
                    }
                    ToolbarItem(placement: .topBarTrailing) {
                        Button {
                            feel.soundAndHapticsEnabled.toggle()
                            if feel.soundAndHapticsEnabled { feel.playTap() }
                        } label: {
                            Image(systemName: feel.soundAndHapticsEnabled ? "speaker.wave.2.fill" : "speaker.slash.fill")
                                .foregroundStyle(feel.soundAndHapticsEnabled ? Color(argbHex: palette.primaryHex) : .secondary)
                        }
                        .accessibilityLabel(feel.soundAndHapticsEnabled ? "Mute Sound Effects" : "Enable Sound Effects")
                    }
                }
            }
        }
    }

    private func resultStatTile(_ label: String, value: String, color: Color) -> some View {
        VStack(spacing: 4) {
            Text(label.uppercased())
                .font(.caption2.weight(.heavy))
                .foregroundStyle(color)
            Text(value)
                .font(.headline.weight(.heavy))
                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
        }
        .padding(14)
        .frame(maxWidth: .infinity)
        .background(Color(argbHex: palette.surfaceHex))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(color.opacity(0.35), lineWidth: 1.5))
        .clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

// MARK: - Self-Paced Course Runner

private struct IosCourseRunnerView: View {
    let authority: LocalAuthority
    let childContext: ChildContext
    let course: CourseListItemView
    let palette: ThemePaletteTokens
    let onBack: () -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    private let narrator = IosSpeechNarrator()

    @State private var lessons: [LessonDetailView] = []
    @State private var assessment: CourseAssessmentDetailView?
    @State private var activeLesson: LessonDetailView?
    @State private var takingAssessment = false
    @State private var selectedAnswers: [String: String] = [:]
    @State private var practiceResult: LessonPracticeResultView?
    @State private var assessmentResult: CourseAssessmentResultView?
    @State private var certificateCode: String?
    @State private var confettiBurstId = 0
    @State private var errorMsg: String?

    private let optionBadges = ["A", "B", "C", "D", "E"]

    private var completedLessonCount: Int {
        lessons.filter { $0.isCompleted }.count
    }

    private func reloadCourse() {
        _ = authority.courses.enrollChild(childContext: childContext, courseId: course.courseId)
        lessons = authority.courses.listLessonsForCourse(childContext: childContext, courseId: course.courseId)
        if let refreshed = authority.courses.listCoursesForChild(childContext: childContext, includeAllAges: true)
            .first(where: { $0.courseId == course.courseId }),
           let cert = refreshed.certificateCode {
            certificateCode = cert
        } else if certificateCode == nil {
            certificateCode = course.certificateCode
        }
        switch unwrap(authority.courses.getCourseAssessment(childContext: childContext, courseId: course.courseId)) {
        case .success(let a): assessment = a
        case .failure(let err): errorMsg = err.message
        }
        if let current = activeLesson, let updated = lessons.first(where: { $0.lessonId == current.lessonId }) {
            activeLesson = updated
        }
    }

    private func openLesson(_ lesson: LessonDetailView) {
        feel.playTap()
        selectedAnswers = [:]
        practiceResult = nil
        errorMsg = nil
        activeLesson = lesson
    }

    private func openFinalAssessment() {
        feel.playTap()
        activeLesson = nil
        practiceResult = nil
        selectedAnswers = [:]
        assessmentResult = nil
        errorMsg = nil
        takingAssessment = true
    }

    private func lessonTypeMeta(_ type: String) -> (icon: String, label: String) {
        switch type.uppercased() {
        case "INTERACTIVE": return ("sparkles", "Interactive Lab")
        case "VIDEO": return ("play.rectangle.fill", "Guided Activity")
        default: return ("book.fill", "Concept Lesson")
        }
    }

    var body: some View {
        NavigationStack {
            ZStack {
                Color(argbHex: palette.backgroundHex).ignoresSafeArea()

                ScrollViewReader { proxy in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 16) {
                            Color.clear.frame(height: 0).id("courseTop")

                            if let err = errorMsg {
                                HStack(spacing: 8) {
                                    Image(systemName: "exclamationmark.triangle.fill")
                                    Text(err).font(.footnote.bold())
                                }
                                .foregroundStyle(.white)
                                .padding(12)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(Color.red.opacity(0.88))
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                            }

                            if let lesson = activeLesson {
                                activeLessonView(lesson: lesson, scrollProxy: proxy)
                            } else if takingAssessment, let a = assessment {
                                finalAssessmentView(assessment: a, scrollProxy: proxy)
                            } else {
                                courseRoadmapView
                            }
                        }
                        .padding(16)
                    }
                    .onChange(of: activeLesson?.lessonId) { _ in
                        withAnimation { proxy.scrollTo("courseTop", anchor: .top) }
                    }
                    .onChange(of: takingAssessment) { _ in
                        withAnimation { proxy.scrollTo("courseTop", anchor: .top) }
                    }
                }

                IosConfettiOverlayView(triggerId: confettiBurstId)
                    .allowsHitTesting(false)
            }
            .navigationTitle(activeLesson != nil ? "Lesson \(activeLesson!.sortOrder) of \(max(lessons.count, 1))" : (takingAssessment ? "Final Assessment" : course.title))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        feel.playTap()
                        if activeLesson != nil {
                            activeLesson = nil
                            practiceResult = nil
                            selectedAnswers = [:]
                        } else if takingAssessment {
                            takingAssessment = false
                            assessmentResult = nil
                            selectedAnswers = [:]
                        } else {
                            onBack()
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                            Text(activeLesson != nil || takingAssessment ? "Roadmap" : "Back")
                        }
                        .font(.subheadline.weight(.semibold))
                    }
                }
            }
            .onAppear { reloadCourse() }
        }
    }

    // MARK: Course Overview & Lesson Roadmap

    @ViewBuilder
    private var courseRoadmapView: some View {
        let total = max(lessons.count, 1)
        let pct = Double(completedLessonCount) / Double(total)

        // Hero Course Banner
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(course.subjectName.uppercased())
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(Color.white.opacity(0.22))
                    .clipShape(Capsule())
                Spacer()
                Text("\(completedLessonCount)/\(lessons.count) Lessons")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(Color.black.opacity(0.2))
                    .clipShape(Capsule())
            }

            Text(course.title)
                .font(.title2.weight(.heavy))
                .foregroundStyle(.white)

            Text(course.description_)
                .font(.subheadline)
                .foregroundStyle(.white.opacity(0.92))
                .lineSpacing(3)

            // Visual Progress Track
            VStack(alignment: .leading, spacing: 6) {
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(Color.white.opacity(0.26))
                            .frame(height: 10)
                        Capsule()
                            .fill(Color.yellow)
                            .frame(width: max(12, geo.size.width * CGFloat(pct)), height: 10)
                    }
                }
                .frame(height: 10)
                Text(completedLessonCount == lessons.count && !lessons.isEmpty
                     ? "🎉 All lessons mastered! Ready for your Graduation Assessment!"
                     : "Complete all \(lessons.count) lessons to unlock your Certificate Assessment.")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.white.opacity(0.9))
            }

            if !course.objectives.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    Text("What You'll Master")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(.white.opacity(0.85))
                    ForEach(course.objectives, id: \.self) { obj in
                        HStack(alignment: .top, spacing: 6) {
                            Image(systemName: "checkmark.circle.fill")
                                .font(.caption)
                                .foregroundStyle(.yellow)
                            Text(obj)
                                .font(.caption.weight(.medium))
                                .foregroundStyle(.white)
                        }
                    }
                }
                .padding(.top, 4)
            }
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(ageHeroGradient(for: childContext.ageGroup))
        .clipShape(RoundedRectangle(cornerRadius: 20))
        .shadow(color: Color.black.opacity(0.12), radius: 8, y: 4)

        // Graduation Certificate Card (when earned)
        if let cert = certificateCode {
            HStack(spacing: 14) {
                Text("🎓")
                    .font(.system(size: 40))
                VStack(alignment: .leading, spacing: 4) {
                    Text("COURSE GRADUATE CERTIFICATE")
                        .font(.caption2.weight(.heavy))
                        .foregroundStyle(.orange)
                    Text(course.title)
                        .font(.headline.weight(.heavy))
                        .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                    Text("Certificate Code: \(cert)")
                        .font(.caption.monospaced().bold())
                        .foregroundStyle(Color(argbHex: palette.secondaryHex))
                }
                Spacer()
                Image(systemName: "rosette")
                    .font(.title2)
                    .foregroundStyle(.orange)
            }
            .padding(16)
            .background(
                LinearGradient(
                    colors: [Color.yellow.opacity(0.22), Color.orange.opacity(0.14)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16)
                    .stroke(Color.orange.opacity(0.55), lineWidth: 1.5)
            )
            .clipShape(RoundedRectangle(cornerRadius: 16))
        }

        // Numbered Lesson Path
        Text("Course Roadmap")
            .font(.headline.weight(.heavy))
            .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
            .padding(.top, 4)

        let nextIncompleteOrder = lessons.first(where: { !$0.isCompleted })?.sortOrder

        ForEach(lessons, id: \.lessonId) { lesson in
            let meta = lessonTypeMeta(lesson.contentType)
            let isNextUp = (lesson.sortOrder == nextIncompleteOrder)

            HStack(spacing: 14) {
                // Step Badge
                ZStack {
                    Circle()
                        .fill(lesson.isCompleted
                              ? Color.green
                              : (isNextUp ? Color(argbHex: palette.primaryHex) : Color(argbHex: palette.primaryHex).opacity(0.16)))
                        .frame(width: 44, height: 44)
                    if lesson.isCompleted {
                        Image(systemName: "checkmark")
                            .font(.headline.bold())
                            .foregroundStyle(.white)
                    } else {
                        Text("\(lesson.sortOrder)")
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(isNextUp ? .white : Color(argbHex: palette.primaryHex))
                    }
                }

                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Image(systemName: meta.icon)
                            .font(.caption2)
                        Text(meta.label)
                            .font(.caption2.weight(.bold))
                        Text("· \(lesson.practiceQuestions.count) Qs")
                            .font(.caption2.weight(.semibold))
                    }
                    .foregroundStyle(Color(argbHex: palette.secondaryHex))

                    Text(lesson.title)
                        .font(.subheadline.weight(.heavy))
                        .foregroundStyle(Color(argbHex: palette.textPrimaryHex))

                    if lesson.isCompleted {
                        Text("✅ Mastered · Best \(Int(lesson.bestPracticeAccuracyPct))%")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.green)
                    } else {
                        Text("🪙 Earn +\(lesson.rewardTokens) Tokens · Pass ≥ \(Int(lesson.requiredPracticeAccuracyPct))%")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                    }
                }

                Spacer(minLength: 4)

                Button {
                    openLesson(lesson)
                } label: {
                    Text(lesson.isCompleted ? "Review" : (isNextUp ? "Start ▶" : "Open"))
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(lesson.isCompleted ? Color(argbHex: palette.primaryHex) : .white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                        .background(lesson.isCompleted
                                    ? Color(argbHex: palette.primaryHex).opacity(0.14)
                                    : Color(argbHex: palette.primaryHex))
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(14)
            .background(Color(argbHex: palette.surfaceHex))
            .overlay(
                RoundedRectangle(cornerRadius: 16)
                    .stroke(isNextUp ? Color(argbHex: palette.primaryHex).opacity(0.6) : Color.clear, lineWidth: 1.5)
            )
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .shadow(color: Color.black.opacity(0.05), radius: 4, y: 2)
        }

        // Final Graduation Assessment Card
        if let a = assessment {
            let unlocked = a.allLessonsCompleted
            let totalReward = a.rewardTokens + a.completionBonusTokens
            let remaining = max(0, lessons.count - completedLessonCount)

            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 10) {
                    Text(unlocked ? "🎓" : "🔒")
                        .font(.title2)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Final Graduation Assessment")
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(unlocked ? .white : Color(argbHex: palette.textPrimaryHex))
                        Text("\(a.questions.count) Questions · Pass ≥ \(Int(a.passingScorePct))% · +\(totalReward) 🪙 + Certificate")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(unlocked ? .white.opacity(0.92) : Color(argbHex: palette.textSecondaryHex))
                    }
                }

                if unlocked {
                    Button {
                        openFinalAssessment()
                    } label: {
                        Text(certificateCode != nil ? "Retake Assessment 🎓" : "Take Final Assessment 🎓")
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(Color(argbHex: palette.secondaryHex))
                            .frame(maxWidth: .infinity, minHeight: 48)
                            .background(Color.white)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                    .buttonStyle(.plain)
                } else {
                    Text("Complete \(remaining) more lesson\(remaining == 1 ? "" : "s") to unlock your Final Assessment and Certificate!")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                unlocked
                ? AnyShapeStyle(LinearGradient(
                    colors: [Color(argbHex: palette.secondaryHex), Color(argbHex: palette.primaryHex)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                ))
                : AnyShapeStyle(Color(argbHex: palette.surfaceHex))
            )
            .clipShape(RoundedRectangle(cornerRadius: 18))
        }
    }

    // MARK: Active Lesson Screen

    @ViewBuilder
    private func activeLessonView(lesson: LessonDetailView, scrollProxy: ScrollViewProxy) -> some View {
        let answeredCount = lesson.practiceQuestions.filter { selectedAnswers[$0.id] != nil }.count
        let allAnswered = answeredCount == lesson.practiceQuestions.count && !lesson.practiceQuestions.isEmpty
        let meta = lessonTypeMeta(lesson.contentType)

        // Lesson Header & Concept Card
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                HStack(spacing: 5) {
                    Image(systemName: meta.icon)
                    Text("Lesson \(lesson.sortOrder) of \(max(lessons.count, 1))")
                }
                .font(.caption.weight(.heavy))
                .foregroundStyle(Color(argbHex: palette.primaryHex))
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(Color(argbHex: palette.primaryHex).opacity(0.14))
                .clipShape(Capsule())

                Text("+\(lesson.rewardTokens) 🪙")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.orange)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(Color.orange.opacity(0.14))
                    .clipShape(Capsule())

                Spacer()

                Button {
                    feel.playTap()
                    narrator.speak("Lesson \(lesson.sortOrder): \(lesson.title). \(lesson.bodyText)", enabled: true)
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "speaker.wave.2.fill")
                        Text("Read Aloud")
                    }
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(Color(argbHex: palette.secondaryHex))
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }

            Text(lesson.title)
                .font(.title2.weight(.heavy))
                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))

            HStack(alignment: .top, spacing: 10) {
                RoundedRectangle(cornerRadius: 3)
                    .fill(Color(argbHex: palette.primaryHex))
                    .frame(width: 4)
                VStack(alignment: .leading, spacing: 6) {
                    Text("💡 Key Concept")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(Color(argbHex: palette.primaryHex))
                    Text(lesson.bodyText)
                        .font(.body)
                        .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                        .lineSpacing(5)
                }
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(argbHex: palette.backgroundHex))
            .clipShape(RoundedRectangle(cornerRadius: 14))
        }
        .padding(16)
        .background(Color(argbHex: palette.surfaceHex))
        .clipShape(RoundedRectangle(cornerRadius: 18))
        .onAppear {
            _ = authority.courses.markLessonContentViewed(childContext: childContext, lessonId: lesson.lessonId)
        }

        // Practice Check Header
        HStack {
            Text("🎯 Practice Check")
                .font(.headline.weight(.heavy))
                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
            Spacer()
            Text("\(answeredCount)/\(lesson.practiceQuestions.count) Answered · Pass ≥ \(Int(lesson.requiredPracticeAccuracyPct))%")
                .font(.caption.weight(.bold))
                .foregroundStyle(Color(argbHex: palette.secondaryHex))
        }
        .padding(.horizontal, 4)

        // Practice Questions
        ForEach(Array(lesson.practiceQuestions.enumerated()), id: \.element.id) { qIdx, q in
            courseQuestionCard(index: qIdx + 1, question: q)
        }

        // Submit Practice CTA
        Button {
            feel.playTap()
            Task {
                if let res = try? await authority.courses.submitLessonPractice(
                    childContext: childContext,
                    lessonId: lesson.lessonId,
                    answersByQuestionId: selectedAnswers
                ) {
                    switch unwrap(res) {
                    case .success(let pr):
                        practiceResult = pr
                        feel.playVictory(passed: pr.passed)
                        if pr.passed {
                            confettiBurstId += 1
                        }
                        reloadCourse()
                        withAnimation { scrollProxy.scrollTo("practiceResultCard", anchor: .bottom) }
                    case .failure(let err):
                        errorMsg = err.message
                    }
                }
            }
        } label: {
            Text(allAnswered
                 ? "Check My Answers (+\(lesson.rewardTokens) 🪙)"
                 : "Answer All \(lesson.practiceQuestions.count) Questions to Submit")
                .font(.headline.weight(.heavy))
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity, minHeight: 52)
                .background(allAnswered ? Color(argbHex: palette.primaryHex) : Color.gray.opacity(0.45))
                .clipShape(RoundedRectangle(cornerRadius: 16))
        }
        .buttonStyle(.plain)
        .disabled(!allAnswered)

        // Practice Result & Explanations Card
        if let pr = practiceResult {
            let nextLesson = lessons.first(where: { $0.sortOrder == lesson.sortOrder + 1 })

            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 10) {
                    Text(pr.passed ? "🎉" : "💪")
                        .font(.title)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(pr.passed
                             ? "Lesson Mastered! (\(Int(pr.accuracyPct))%)"
                             : "Keep Going! (\(Int(pr.accuracyPct))%)")
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(pr.passed ? .green : .orange)
                        Text(pr.passed
                             ? (pr.tokensAwarded > 0
                                ? "Awesome work! You earned +\(pr.tokensAwarded) Tokens!"
                                : "Great review! You've already collected the tokens for this lesson.")
                             : "You need \(Int(lesson.requiredPracticeAccuracyPct))% to pass. Read the tips below and try again!")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                    }
                }

                if !pr.feedbackLines.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Answer Explanations")
                            .font(.caption.weight(.heavy))
                            .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                        ForEach(Array(pr.feedbackLines.enumerated()), id: \.offset) { _, line in
                            let isRight = line.contains("-> Correct!")
                            HStack(alignment: .top, spacing: 8) {
                                Text(isRight ? "✅" : "💡")
                                    .font(.caption)
                                Text(line.replacingOccurrences(of: " -> ", with: "\n"))
                                    .font(.caption)
                                    .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(isRight ? Color.green.opacity(0.10) : Color.orange.opacity(0.10))
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                    }
                }

                if pr.completed {
                    if let next = nextLesson {
                        Button {
                            openLesson(next)
                        } label: {
                            HStack {
                                Text("Next Lesson: \(next.title)")
                                Spacer()
                                Image(systemName: "arrow.right.circle.fill")
                            }
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 16)
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(Color.green)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                        }
                        .buttonStyle(.plain)
                    } else if assessment?.allLessonsCompleted == true {
                        Button {
                            openFinalAssessment()
                        } label: {
                            Text("Take Final Graduation Assessment 🎓")
                                .font(.headline.weight(.heavy))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 50)
                                .background(Color(argbHex: palette.secondaryHex))
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                        }
                        .buttonStyle(.plain)
                    }
                } else {
                    Button {
                        feel.playTap()
                        selectedAnswers = [:]
                        practiceResult = nil
                        withAnimation { scrollProxy.scrollTo("courseTop", anchor: .top) }
                    } label: {
                        Text("🔄 Try Practice Again")
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: 48)
                            .background(Color.orange)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(16)
            .background(Color(argbHex: palette.surfaceHex))
            .overlay(
                RoundedRectangle(cornerRadius: 18)
                    .stroke(pr.passed ? Color.green.opacity(0.6) : Color.orange.opacity(0.6), lineWidth: 1.5)
            )
            .clipShape(RoundedRectangle(cornerRadius: 18))
            .id("practiceResultCard")
        }
    }

    // MARK: Final Course Assessment Screen

    @ViewBuilder
    private func finalAssessmentView(assessment a: CourseAssessmentDetailView, scrollProxy: ScrollViewProxy) -> some View {
        let answeredCount = a.questions.filter { selectedAnswers[$0.id] != nil }.count
        let allAnswered = answeredCount == a.questions.count && !a.questions.isEmpty
        let totalReward = a.rewardTokens + a.completionBonusTokens

        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("🎓 GRADUATION ASSESSMENT")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.white.opacity(0.9))
                Spacer()
                Text("+\(totalReward) 🪙")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.yellow)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(Color.black.opacity(0.22))
                    .clipShape(Capsule())
            }
            Text(course.title)
                .font(.title2.weight(.heavy))
                .foregroundStyle(.white)
            Text("Score at least \(Int(a.passingScorePct))% across all \(a.questions.count) questions to earn your Graduation Certificate!")
                .font(.subheadline)
                .foregroundStyle(.white.opacity(0.92))
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            LinearGradient(
                colors: [Color(argbHex: palette.secondaryHex), Color(argbHex: palette.primaryHex)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
        )
        .clipShape(RoundedRectangle(cornerRadius: 18))

        ForEach(Array(a.questions.enumerated()), id: \.element.id) { qIdx, q in
            courseQuestionCard(index: qIdx + 1, question: q)
        }

        Button {
            feel.playTap()
            Task {
                if let res = try? await authority.courses.submitCourseAssessment(
                    childContext: childContext,
                    courseId: course.courseId,
                    answersByQuestionId: selectedAnswers
                ) {
                    switch unwrap(res) {
                    case .success(let ar):
                        assessmentResult = ar
                        feel.playVictory(passed: ar.passed)
                        if ar.passed {
                            certificateCode = ar.certificateCode
                            confettiBurstId += 1
                        }
                        reloadCourse()
                        withAnimation { scrollProxy.scrollTo("assessmentResultCard", anchor: .bottom) }
                    case .failure(let err):
                        errorMsg = err.message
                    }
                }
            }
        } label: {
            Text(allAnswered
                 ? "Submit Final Assessment 🎓"
                 : "Answer All \(a.questions.count) Questions (\(answeredCount)/\(a.questions.count))")
                .font(.headline.weight(.heavy))
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity, minHeight: 52)
                .background(allAnswered ? Color(argbHex: palette.primaryHex) : Color.gray.opacity(0.45))
                .clipShape(RoundedRectangle(cornerRadius: 16))
        }
        .buttonStyle(.plain)
        .disabled(!allAnswered)

        if let ar = assessmentResult {
            VStack(alignment: .leading, spacing: 12) {
                if ar.passed {
                    HStack(spacing: 12) {
                        Text("🏆")
                            .font(.system(size: 42))
                        VStack(alignment: .leading, spacing: 4) {
                            Text("CONGRATULATIONS! YOU GRADUATED!")
                                .font(.caption.weight(.heavy))
                                .foregroundStyle(.orange)
                            Text("Score: \(Int(ar.scorePct))% · +\(ar.tokensAwarded) Tokens 🪙")
                                .font(.headline.weight(.heavy))
                                .foregroundStyle(.green)
                            if let cert = ar.certificateCode {
                                Text("Certificate: \(cert)")
                                    .font(.caption.monospaced().bold())
                                    .foregroundStyle(Color(argbHex: palette.secondaryHex))
                            }
                        }
                    }

                    Button {
                        feel.playTap()
                        takingAssessment = false
                        assessmentResult = nil
                        selectedAnswers = [:]
                    } label: {
                        Text("Back to Course Roadmap")
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: 48)
                            .background(Color.green)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                    .buttonStyle(.plain)
                } else {
                    Text("Score: \(Int(ar.scorePct))% — So close!")
                        .font(.headline.weight(.heavy))
                        .foregroundStyle(.orange)
                    Text("You need \(Int(a.passingScorePct))% to graduate. Review the lessons or try again right now!")
                        .font(.caption)
                        .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
                    HStack(spacing: 10) {
                        Button {
                            feel.playTap()
                            selectedAnswers = [:]
                            assessmentResult = nil
                            withAnimation { scrollProxy.scrollTo("courseTop", anchor: .top) }
                        } label: {
                            Text("🔄 Try Again")
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 44)
                                .background(Color.orange)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                        .buttonStyle(.plain)

                        Button {
                            feel.playTap()
                            takingAssessment = false
                            assessmentResult = nil
                            selectedAnswers = [:]
                        } label: {
                            Text("Review Lessons")
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(Color(argbHex: palette.primaryHex))
                                .frame(maxWidth: .infinity, minHeight: 44)
                                .background(Color(argbHex: palette.primaryHex).opacity(0.14))
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(16)
            .background(Color(argbHex: palette.surfaceHex))
            .overlay(
                RoundedRectangle(cornerRadius: 18)
                    .stroke(ar.passed ? Color.orange.opacity(0.75) : Color.orange.opacity(0.45), lineWidth: 1.5)
            )
            .clipShape(RoundedRectangle(cornerRadius: 18))
            .id("assessmentResultCard")
        }
    }

    // MARK: Shared Tactile Question Card

    @ViewBuilder
    private func courseQuestionCard(index: Int, question q: LessonPromptQuestionView) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 8) {
                Text("Q\(index)")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 4)
                    .background(Color(argbHex: palette.primaryHex))
                    .clipShape(Capsule())

                Text(q.prompt)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                    .fixedSize(horizontal: false, vertical: true)

                Spacer(minLength: 4)

                Button {
                    feel.playTap()
                    narrator.speak(q.prompt, enabled: true)
                } label: {
                    Image(systemName: "speaker.wave.2.fill")
                        .font(.caption)
                        .foregroundStyle(Color(argbHex: palette.secondaryHex))
                        .padding(6)
                        .background(Color(argbHex: palette.secondaryHex).opacity(0.12))
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }

            VStack(spacing: 8) {
                ForEach(Array(q.options.enumerated()), id: \.offset) { optIdx, opt in
                    let isSelected = (selectedAnswers[q.id] == opt)
                    let badge = optIdx < optionBadges.count ? optionBadges[optIdx] : "\(optIdx + 1)"

                    Button {
                        feel.playTap()
                        selectedAnswers[q.id] = opt
                    } label: {
                        HStack(spacing: 12) {
                            Text(badge)
                                .font(.caption.weight(.heavy))
                                .foregroundStyle(isSelected ? Color(argbHex: palette.primaryHex) : Color(argbHex: palette.textSecondaryHex))
                                .frame(width: 28, height: 28)
                                .background(isSelected ? Color.white : Color(argbHex: palette.backgroundHex))
                                .clipShape(Circle())

                            Text(opt)
                                .font(.subheadline.weight(isSelected ? .bold : .medium))
                                .foregroundStyle(isSelected ? .white : Color(argbHex: palette.textPrimaryHex))
                                .multilineTextAlignment(.leading)
                                .fixedSize(horizontal: false, vertical: true)

                            Spacer(minLength: 4)

                            Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                                .font(.body)
                                .foregroundStyle(isSelected ? .white : Color.gray.opacity(0.45))
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 11)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(isSelected
                                    ? Color(argbHex: palette.primaryHex)
                                    : Color(argbHex: palette.backgroundHex))
                        .overlay(
                            RoundedRectangle(cornerRadius: 12)
                                .stroke(isSelected ? Color(argbHex: palette.primaryHex) : Color.gray.opacity(0.22), lineWidth: 1.5)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(14)
        .background(Color(argbHex: palette.surfaceHex))
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .shadow(color: Color.black.opacity(0.04), radius: 3, y: 1)
    }
}
#endif
