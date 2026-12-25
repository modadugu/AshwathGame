import SwiftUI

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
    default: return [.blue, .purple]
    }
}

private func worldIcon(slug: String) -> String {
    switch slug {
    case "math-kingdom": return "crown.fill"
    case "word-explorer": return "book.closed.fill"
    case "science-galaxy": return "sparkles"
    case "logic-universe": return "puzzlepiece.extension.fill"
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
    case .adventurer79:
        return LinearGradient(
            colors: [Color(red: 0.18, green: 0.44, blue: 0.96), Color(red: 0.54, green: 0.30, blue: 0.96)],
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
    case .adventurer79: return .adventurer7To9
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
            self.playControlEnabled = false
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
            pinPbkdf2Iterations: iterations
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
    @State private var familyName = "SkillQuest Family"
    @State private var timezone = TimeZone.current.identifier
    @State private var parentName = "Parent"
    @State private var pin = ""
    @State private var enablePlayControl = false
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
                        Text(enablePlayControl && !store.isLiteEdition ? "SkillQuest + PlayControl" : "SkillQuest")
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
                            Text(store.family?.displayName ?? "SkillQuest Family")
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
                                        Text("Lv.\(child.gameLevel)")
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
            .navigationTitle("SkillQuest")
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

    @State private var childName = ""
    @State private var birthYear = "2018"
    @State private var gradeLevel = "2"
    @State private var selectedAgeGroup: AgeGroup = .adventurer79
    @State private var newChildDifficulties: [Difficulty] = [.easy, .medium, .hard]

    @State private var newRewardTitle = ""
    @State private var newRewardCost = "100"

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
        for child in store.children {
            if case .success(let prog) = unwrap(auth.skills.getChildProgressOverview(familyId: parentContext.familyId, childId: child.id)) {
                map[child.id] = prog
            }
            diffMap[child.id] = auth.family.getChildAllowedDifficulties(familyId: parentContext.familyId, childId: child.id)
        }
        childProgressMap = map
        childDifficultiesMap = diffMap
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
                        Text("SkillQuest Sharing Edition runs in Learning & Avatar Rewards mode — kids unlock avatar gear, badges, card themes, and parent-approved family rewards with zero Screen Time setup required.")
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
                            Text(health?.status.name ?? "NOT_CONNECTED")
                                .font(.caption.weight(.heavy))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(Color.orange.opacity(0.18))
                                .foregroundStyle(.orange)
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
                Picker("Age Theme", selection: $selectedAgeGroup) {
                    Text("Explorer (4–6)").tag(AgeGroup.explorer46)
                    Text("Adventurer (7–9)").tag(AgeGroup.adventurer79)
                    Text("Champion (10–13)").tag(AgeGroup.champion1013)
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
                            Text("Adventure Lv.\(prog?.gameLevel ?? child.gameLevel) (\(prog?.gameXp ?? child.gameXp) XP) · Passed: \(prog?.totalGamesPassed ?? 0)")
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
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
        }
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
            Section("Create Family Reward (Redeemable in MVP)") {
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
        }
    }

    @ViewBuilder
    private func childScrollContainer<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                headerCard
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
                    Text("\(mascot?.stageTitle ?? av.label) · Lv.\(progress?.gameLevel ?? initialChild.gameLevel)")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.white.opacity(0.92))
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

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("Adventure XP: \(progress?.gameXp ?? 0)")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.white.opacity(0.9))
                    Spacer()
                    Text("\(progress?.xpForNextGameLevel ?? 100) XP to Lv.\((progress?.gameLevel ?? 1) + 1)")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.white.opacity(0.9))
                }
                let xpProgress = Double((progress?.gameXp ?? 0) % 100) / 100.0
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(.white.opacity(0.28))
                        Capsule()
                            .fill(LinearGradient(colors: [.yellow, .mint], startPoint: .leading, endPoint: .trailing))
                            .frame(width: max(12, geo.size.width * xpProgress))
                    }
                }
                .frame(height: 10)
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
            sectionCard("🐾 Mascot Companion · Stage \(m.stageNumber)/\(m.totalStages)") {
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
                            if let nextXp = m.nextStageXp {
                                Text("\(m.xpRemainingForNextStage) XP to evolve")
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
                    worldFilterChip(title: w.name, icon: worldIcon(slug: w.slug), slug: w.slug, colors: worldColors(slug: w.slug))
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

        let displayedGames = games.filter { g in
            selectedDifficultyFilter == nil || g.difficulty == selectedDifficultyFilter
        }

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
                        TokenPillBadge(amount: g.rewardTokens, prefix: "+", compact: true)
                    }

                    Text(g.instructions)
                        .font(.subheadline)
                        .foregroundStyle(Color(argbHex: palette.textPrimaryHex))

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
                .background(Color(argbHex: palette.surfaceHex))
            }
            .clipShape(RoundedRectangle(cornerRadius: CGFloat(palette.cornerRadiusDp)))
            .shadow(color: .black.opacity(0.08), radius: 8, y: 4)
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

    // MARK: Tab 2 — My Progress
    @ViewBuilder
    private var progressContent: some View {
        sectionCard("⚔️ Adventure World Progress") {
            Text("Game Level \(progress?.gameLevel ?? 1) · \(progress?.gameXp ?? 0) Total XP · \(progress?.xpForNextGameLevel ?? 100) XP to next level")
                .font(.subheadline.weight(.bold))
                .foregroundStyle(Color(argbHex: palette.secondaryHex))
            Text("Adventure XP celebrates exploration and never substitutes for Academic Skill Mastery.")
                .font(.caption)
                .foregroundStyle(Color(argbHex: palette.textSecondaryHex))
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
                                Task {
                                    if let res = try? await store.authority.cosmetics.unlockCosmeticItem(
                                        childContext: childContext,
                                        itemId: item.itemId
                                    ) {
                                        switch unwrap(res) {
                                        case .success(let unlocked):
                                            feel.playUnlock()
                                            celebrationBurstId += 1
                                            statusMessage = "Unlocked & equipped \(unlocked.emoji) \(unlocked.title)!"
                                            await refreshChildState()
                                        case .failure(let err):
                                            feel.playWrong()
                                            statusMessage = err.message
                                        }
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
                            .disabled(!item.canAfford)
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
                            Text(item.title)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(Color(argbHex: palette.textPrimaryHex))
                            Spacer()
                            TokenPillBadge(amount: item.tokenCost, compact: true)
                        }
                        Text(item.availabilityNote)
                            .font(.caption)
                            .foregroundStyle(item.availability == .available ? Color(argbHex: palette.successHex) : Color(argbHex: palette.dangerHex))
                        if item.availability == .available {
                            Button {
                                Task {
                                    if let res = try? await store.authority.rewards.requestRewardRedemption(
                                        childContext: childContext,
                                        rewardId: item.rewardId,
                                        priceTierId: item.priceTierId,
                                        operationId: IosAuthorityFactory.shared.doNewOperationId()
                                    ) {
                                        switch unwrap(res) {
                                        case .success(let req):
                                            statusMessage = "Requested '\(req.rewardTitle)' — \(req.tokenCost) tokens reserved!"
                                            await refreshChildState()
                                        case .failure(let err):
                                            statusMessage = err.message
                                        }
                                    }
                                }
                            } label: {
                                Text("Request Reward (\(item.tokenCost) Tokens)")
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(Color(argbHex: palette.primaryHex))
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)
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
                                Task {
                                    if let res = try? await store.authority.rewards.cancelPendingRedemptionByChild(
                                        childContext: childContext,
                                        requestId: req.requestId,
                                        operationId: IosAuthorityFactory.shared.doNewOperationId()
                                    ) {
                                        switch unwrap(res) {
                                        case .success(let cancelled):
                                            statusMessage = "Cancelled request & refunded \(cancelled.tokenCost) tokens."
                                            await refreshChildState()
                                        case .failure(let err):
                                            statusMessage = err.message
                                        }
                                    }
                                }
                            }
                            .buttonStyle(.bordered)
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
                            Text("\(st.minXp) XP · \(st.perkText)")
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
                                resultStatTile("Tokens", value: "+\(result.tokensAwarded) 🪙", color: .orange)
                                resultStatTile("Adventure XP", value: "+\(result.xpAwarded) XP", color: .purple)
                                resultStatTile("Balance", value: "\(result.newAvailableTokens) 🪙", color: .green)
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

    @State private var lessons: [LessonDetailView] = []
    @State private var assessment: CourseAssessmentDetailView?
    @State private var activeLesson: LessonDetailView?
    @State private var takingAssessment = false
    @State private var selectedAnswers: [String: String] = [:]
    @State private var practiceResult: LessonPracticeResultView?
    @State private var assessmentResult: CourseAssessmentResultView?
    @State private var errorMsg: String?

    private func reloadCourse() {
        _ = authority.courses.enrollChild(childContext: childContext, courseId: course.courseId)
        lessons = authority.courses.listLessonsForCourse(childContext: childContext, courseId: course.courseId)
        switch unwrap(authority.courses.getCourseAssessment(childContext: childContext, courseId: course.courseId)) {
        case .success(let a): assessment = a
        case .failure(let err): errorMsg = err.message
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if let err = errorMsg {
                        Text(err).foregroundStyle(.red).font(.footnote.bold())
                    }

                    if let lesson = activeLesson {
                        VStack(alignment: .leading, spacing: 12) {
                            Text("Lesson \(lesson.sortOrder): \(lesson.title)")
                                .font(.title3.bold())
                            Text(lesson.bodyText)
                                .padding(14)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(Color(argbHex: palette.backgroundHex))
                                .clipShape(RoundedRectangle(cornerRadius: 10))

                            Text("Practice Check (Pass ≥ \(Int(lesson.requiredPracticeAccuracyPct))%)")
                                .font(.subheadline.bold())
                                .foregroundStyle(Color(argbHex: palette.secondaryHex))

                            ForEach(lesson.practiceQuestions, id: \.id) { q in
                                Text(q.prompt).font(.subheadline.bold())
                                ForEach(q.options, id: \.self) { opt in
                                    Button {
                                        selectedAnswers[q.id] = opt
                                    } label: {
                                        Text(selectedAnswers[q.id] == opt ? "✓ \(opt)" : opt)
                                            .frame(maxWidth: .infinity, alignment: .leading)
                                    }
                                    .buttonStyle(.bordered)
                                }
                            }

                            Button("Submit Practice (+\(lesson.rewardTokens) Tokens)") {
                                Task {
                                    if let res = try? await authority.courses.submitLessonPractice(
                                        childContext: childContext,
                                        lessonId: lesson.lessonId,
                                        answersByQuestionId: selectedAnswers
                                    ) {
                                        switch unwrap(res) {
                                        case .success(let pr):
                                            practiceResult = pr
                                            reloadCourse()
                                        case .failure(let err):
                                            errorMsg = err.message
                                        }
                                    }
                                }
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(Color(argbHex: palette.primaryHex))

                            if let pr = practiceResult {
                                Text("Accuracy: \(Int(pr.accuracyPct))% · \(pr.completed ? "LESSON COMPLETED (+\(pr.tokensAwarded)t)" : "Not passed yet — try again!")")
                                    .font(.subheadline.bold())
                                    .foregroundStyle(pr.completed ? .green : .red)
                            }
                        }
                        .padding(16)
                        .background(Color(argbHex: palette.surfaceHex))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                        .onAppear {
                            _ = authority.courses.markLessonContentViewed(childContext: childContext, lessonId: lesson.lessonId)
                        }
                    } else if takingAssessment, let a = assessment {
                        VStack(alignment: .leading, spacing: 12) {
                            Text("Final Course Assessment (Pass ≥ \(Int(a.passingScorePct))%)")
                                .font(.title3.bold())
                            ForEach(a.questions, id: \.id) { q in
                                Text(q.prompt).font(.subheadline.bold())
                                ForEach(q.options, id: \.self) { opt in
                                    Button {
                                        selectedAnswers[q.id] = opt
                                    } label: {
                                        Text(selectedAnswers[q.id] == opt ? "✓ \(opt)" : opt)
                                            .frame(maxWidth: .infinity, alignment: .leading)
                                    }
                                    .buttonStyle(.bordered)
                                }
                            }
                            Button("Submit Final Assessment") {
                                Task {
                                    if let res = try? await authority.courses.submitCourseAssessment(
                                        childContext: childContext,
                                        courseId: course.courseId,
                                        answersByQuestionId: selectedAnswers
                                    ) {
                                        switch unwrap(res) {
                                        case .success(let ar):
                                            assessmentResult = ar
                                            reloadCourse()
                                        case .failure(let err):
                                            errorMsg = err.message
                                        }
                                    }
                                }
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(Color(argbHex: palette.primaryHex))

                            if let ar = assessmentResult {
                                Text(ar.passed ? "PASSED (\(Int(ar.scorePct))%)! Certificate: \(ar.certificateCode ?? "-") · +\(ar.tokensAwarded) Tokens" : "Score: \(Int(ar.scorePct))% — Review lessons and try again!")
                                    .font(.subheadline.bold())
                                    .foregroundStyle(ar.passed ? .green : .red)
                            }
                        }
                        .padding(16)
                        .background(Color(argbHex: palette.surfaceHex))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    } else {
                        VStack(alignment: .leading, spacing: 8) {
                            Text(course.description_)
                                .font(.subheadline)
                            Text("Objectives: \(course.objectives.joined(separator: " · "))")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            if let cert = course.certificateCode {
                                Text("★ Earned Certificate: \(cert)")
                                    .font(.subheadline.bold())
                                    .foregroundStyle(.green)
                            }
                        }
                        .padding(16)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color(argbHex: palette.surfaceHex))
                        .clipShape(RoundedRectangle(cornerRadius: 14))

                        ForEach(lessons, id: \.lessonId) { lesson in
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("\(lesson.sortOrder). \(lesson.title)")
                                        .font(.subheadline.bold())
                                    Text(lesson.isCompleted ? "Completed (\(Int(lesson.bestPracticeAccuracyPct))%)" : "Pending Practice (+\(lesson.rewardTokens)t)")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Button(lesson.isCompleted ? "Review" : "Start") {
                                    selectedAnswers = [:]
                                    practiceResult = nil
                                    activeLesson = lesson
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(Color(argbHex: palette.primaryHex))
                            }
                            .padding(14)
                            .background(Color(argbHex: palette.surfaceHex))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        }

                        if let a = assessment {
                            Button("Take Final Course Assessment") {
                                selectedAnswers = [:]
                                assessmentResult = nil
                                takingAssessment = true
                            }
                            .disabled(!a.allLessonsCompleted)
                            .buttonStyle(.borderedProminent)
                            .tint(Color(argbHex: palette.secondaryHex))
                            .frame(maxWidth: .infinity)
                            if !a.allLessonsCompleted {
                                Text("Complete all lessons first to unlock the Final Course Assessment.")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(Color(argbHex: palette.backgroundHex).ignoresSafeArea())
            .navigationTitle(course.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Back") {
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
                    }
                }
            }
            .onAppear { reloadCourse() }
        }
    }
}
#endif
