import SwiftUI

#if canImport(SkillQuestShared)
import SkillQuestShared

public enum InteractiveMiniGameKind: String, CaseIterable, Identifiable {
    case clockTimeFinder = "clocky-time-finder"
    case pathCoder = "path-coder"
    case wordBuilder = "word-builder"
    case flipMatch = "flip-match"
    case balanceScale = "balance-scale"
    case bucketSort = "bucket-sort"
    case orderLadder = "order-ladder"
    case patternFlash = "pattern-flash"
    case miniSudoku = "mini-sudoku"

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .clockTimeFinder: return "Clocky's Time Finder"
        case .pathCoder: return "Path Coder Maze"
        case .wordBuilder: return "Letter-Tile Word Builder"
        case .flipMatch: return "Flip & Match Pairs"
        case .balanceScale: return "Equation Balance Scale"
        case .bucketSort: return "Category Bucket Sort"
        case .orderLadder: return "Order Ladder"
        case .patternFlash: return "Pattern Flash Memory"
        case .miniSudoku: return "4×4 Visual Sudoku"
        }
    }

    public var subtitle: String {
        switch self {
        case .clockTimeFinder: return "Spin Clocky's hands to solve time & elapsed-time challenges!"
        case .pathCoder: return "Program arrow blocks & hit Run to guide Clocky to the treasure!"
        case .wordBuilder: return "Tap scrambled letter tiles into slots to build the secret word!"
        case .flipMatch: return "Flip 3D cards & match connected science, math & word pairs!"
        case .balanceScale: return "Drop weight blocks onto the tilting scale until both sides match!"
        case .bucketSort: return "Sort cards into the right category bins & build a streak!"
        case .orderLadder: return "Arrange planets, fractions & science steps in exact order!"
        case .patternFlash: return "Watch the glowing musical sequence & replay it from memory!"
        case .miniSudoku: return "Fill every row, column & 2×2 box with zero clashes!"
        }
    }

    public var emoji: String {
        switch self {
        case .clockTimeFinder: return "⏰"
        case .pathCoder: return "🤖"
        case .wordBuilder: return "🔤"
        case .flipMatch: return "🃏"
        case .balanceScale: return "⚖️"
        case .bucketSort: return "🗂️"
        case .orderLadder: return "🪜"
        case .patternFlash: return "✨"
        case .miniSudoku: return "🧩"
        }
    }

    public var worldSlug: String {
        switch self {
        case .clockTimeFinder, .balanceScale: return "math-kingdom"
        case .wordBuilder: return "word-explorer"
        case .flipMatch, .bucketSort: return "science-galaxy"
        case .pathCoder: return "logic-universe"
        case .orderLadder, .patternFlash, .miniSudoku: return "brain-teaser-arena"
        }
    }

    public var worldBadge: String {
        switch worldSlug {
        case "math-kingdom": return "MATH KINGDOM"
        case "word-explorer": return "WORD EXPLORER"
        case "science-galaxy": return "SCIENCE GALAXY"
        case "logic-universe": return "LOGIC UNIVERSE"
        default: return "BRAIN TEASERS"
        }
    }

    public var colors: [Color] {
        switch self {
        case .clockTimeFinder: return [Color(red: 0.14, green: 0.44, blue: 0.96), Color(red: 0.04, green: 0.68, blue: 0.88)]
        case .pathCoder: return [Color(red: 0.48, green: 0.25, blue: 0.94), Color(red: 0.28, green: 0.46, blue: 0.96)]
        case .wordBuilder: return [Color(red: 0.94, green: 0.34, blue: 0.46), Color(red: 0.98, green: 0.56, blue: 0.20)]
        case .flipMatch: return [Color(red: 0.04, green: 0.68, blue: 0.50), Color(red: 0.08, green: 0.54, blue: 0.78)]
        case .balanceScale: return [Color(red: 0.96, green: 0.52, blue: 0.12), Color(red: 0.90, green: 0.26, blue: 0.40)]
        case .bucketSort: return [Color(red: 0.08, green: 0.62, blue: 0.72), Color(red: 0.20, green: 0.44, blue: 0.92)]
        case .orderLadder: return [Color(red: 0.62, green: 0.24, blue: 0.88), Color(red: 0.90, green: 0.26, blue: 0.58)]
        case .patternFlash: return [Color(red: 0.88, green: 0.24, blue: 0.58), Color(red: 0.48, green: 0.26, blue: 0.96)]
        case .miniSudoku: return [Color(red: 0.16, green: 0.56, blue: 0.46), Color(red: 0.36, green: 0.34, blue: 0.92)]
        }
    }

    public static func baseTokens(for difficulty: Difficulty) -> Int64 {
        switch difficulty {
        case .easy: return 4
        case .medium: return 6
        case .hard: return 9
        case .expert: return 10
        }
    }
}

public struct InteractiveMiniGameOutcome {
    public let roundsTotal: Int
    public let roundsCorrect: Int
    public let bestStreak: Int
}

public struct IosInteractiveGameHostView: View {
    let authority: LocalAuthority
    let childContext: ChildContext
    let kind: InteractiveMiniGameKind
    let allowedDifficulties: [Difficulty]
    let audioEnabled: Bool
    let onFinish: () -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var selectedDifficulty: Difficulty
    @State private var runId = UUID()
    @State private var startedAt = Date()
    @State private var completionResult: GameCompletionResultView?
    @State private var bestStreak = 0
    @State private var errorMessage: String?
    @State private var isSubmitting = false
    @State private var confettiBurst = 0

    public init(
        authority: LocalAuthority,
        childContext: ChildContext,
        kind: InteractiveMiniGameKind,
        allowedDifficulties: [Difficulty],
        audioEnabled: Bool,
        onFinish: @escaping () -> Void
    ) {
        self.authority = authority
        self.childContext = childContext
        self.kind = kind
        self.allowedDifficulties = allowedDifficulties.isEmpty ? [.easy, .medium, .hard] : allowedDifficulties
        self.audioEnabled = audioEnabled
        self.onFinish = onFinish
        let defaultDiff: Difficulty
        if allowedDifficulties.contains(.medium) {
            defaultDiff = .medium
        } else {
            defaultDiff = allowedDifficulties.first ?? .easy
        }
        _selectedDifficulty = State(initialValue: defaultDiff)
    }

    private func submitOutcome(_ outcome: InteractiveMiniGameOutcome) {
        guard !isSubmitting && completionResult == nil else { return }
        isSubmitting = true
        bestStreak = outcome.bestStreak
        let elapsed = max(1, Int64(Date().timeIntervalSince(startedAt)))
        let nonce = runId.uuidString
        Task {
            do {
                let res = try await authority.games.completeInteractiveChallenge(
                    childContext: childContext,
                    challengeId: kind.rawValue,
                    challengeTitle: kind.title,
                    worldSlug: kind.worldSlug,
                    difficulty: selectedDifficulty,
                    roundsTotal: Int32(outcome.roundsTotal),
                    roundsCorrect: Int32(outcome.roundsCorrect),
                    durationSeconds: elapsed,
                    sessionNonce: nonce
                )
                await MainActor.run {
                    isSubmitting = false
                    if let ok = res as? DomainResultSuccess<GameCompletionResultView>, let val = ok.value {
                        completionResult = val
                        if val.passed {
                            feel.playVictory(passed: true)
                            confettiBurst += 1
                        } else {
                            feel.playVictory(passed: false)
                        }
                    } else if let fail = res as? DomainResultFailure {
                        errorMessage = fail.error.message
                    }
                }
            } catch {
                await MainActor.run {
                    isSubmitting = false
                    errorMessage = error.localizedDescription
                }
            }
        }
    }

    private func restartFresh() {
        feel.playTap()
        completionResult = nil
        errorMessage = nil
        bestStreak = 0
        startedAt = Date()
        runId = UUID()
    }

    public var body: some View {
        NavigationStack {
            ZStack {
                LinearGradient(
                    colors: [Color(red: 0.95, green: 0.97, blue: 1.0), Color(red: 1.0, green: 0.96, blue: 0.94)],
                    startPoint: .top, endPoint: .bottom
                )
                .ignoresSafeArea()

                if let result = completionResult {
                    completionCard(result: result)
                } else {
                    VStack(spacing: 0) {
                        // Difficulty bar (respects Parent Mode allowed levels)
                        if allowedDifficulties.count > 1 {
                            HStack(spacing: 8) {
                                ForEach(allowedDifficulties, id: \.self) { diff in
                                    let isSel = selectedDifficulty == diff
                                    let tokens = InteractiveMiniGameKind.baseTokens(for: diff)
                                    Button {
                                        if selectedDifficulty != diff {
                                            selectedDifficulty = diff
                                            restartFresh()
                                        }
                                    } label: {
                                        Text("\(diffLabel(diff)) (+\(tokens)🪙)")
                                            .font(.caption.weight(.heavy))
                                            .foregroundStyle(isSel ? .white : .primary)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(isSel ? kind.colors[0] : Color(.systemBackground))
                                            .clipShape(Capsule())
                                            .shadow(color: .black.opacity(0.06), radius: 3, y: 1)
                                    }
                                    .buttonStyle(.plain)
                                }
                                Spacer()
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 8)
                        }

                        if let err = errorMessage {
                            Text(err)
                                .font(.caption.bold())
                                .foregroundStyle(.red)
                                .padding(.horizontal, 16)
                        }

                        ScrollView {
                            miniGameContent
                                .id(runId)
                                .padding(16)
                        }
                    }
                }

                if confettiBurst > 0 {
                    IosConfettiOverlayView(triggerId: confettiBurst)
                        .allowsHitTesting(false)
                }
            }
            .navigationTitle("\(kind.emoji) \(kind.title)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Exit") {
                        feel.playTap()
                        onFinish()
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        feel.soundAndHapticsEnabled.toggle()
                        if feel.soundAndHapticsEnabled { feel.playTap() }
                    } label: {
                        Image(systemName: feel.soundAndHapticsEnabled ? "speaker.wave.2.fill" : "speaker.slash.fill")
                    }
                }
            }
        }
    }

    private func diffLabel(_ d: Difficulty) -> String {
        switch d {
        case .easy: return "Easy"
        case .medium: return "Medium"
        case .hard: return "Hard 🔥"
        case .expert: return "Expert"
        }
    }

    @ViewBuilder
    private var miniGameContent: some View {
        switch kind {
        case .clockTimeFinder:
            ClockyTimeFinderView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        case .pathCoder:
            PathCoderMazeView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        case .wordBuilder:
            LetterTileWordBuilderView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, audioEnabled: audioEnabled, onComplete: submitOutcome)
        case .flipMatch:
            FlipAndMatchPairsView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        case .balanceScale:
            EquationBalanceScaleView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        case .bucketSort:
            CategoryBucketSortView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        case .orderLadder:
            OrderLadderView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        case .patternFlash:
            PatternFlashMemoryView(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        case .miniSudoku:
            MiniSudoku4x4View(ageGroup: childContext.ageGroup, difficulty: selectedDifficulty, onComplete: submitOutcome)
        }
    }

    private func completionCard(result: GameCompletionResultView) -> some View {
        ScrollView {
            VStack(spacing: 18) {
                VStack(spacing: 10) {
                    Text(result.passed ? "🏆" : "💪")
                        .font(.system(size: 64))
                    Text(result.passed ? "Challenge Complete!" : "Nice Try!")
                        .font(.largeTitle.weight(.heavy))
                        .foregroundStyle(.white)
                    Text("\(kind.emoji) \(kind.title)")
                        .font(.headline)
                        .foregroundStyle(.white.opacity(0.92))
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
                .background(LinearGradient(colors: kind.colors, startPoint: .topLeading, endPoint: .bottomTrailing))
                .clipShape(RoundedRectangle(cornerRadius: 24))
                .shadow(color: kind.colors[0].opacity(0.32), radius: 10, y: 5)

                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                    statTile("Score", "\(result.correctCount)/\(result.totalQuestions) (\(Int(result.accuracyPct))%)", .blue)
                    statTile("Tokens Earned", "+\(result.tokensAwarded) 🪙", .orange)
                    statTile("Adventure Level", result.newGameLevel == 0 ? "Starter" : "Lv.\(result.newGameLevel)", .purple)
                    statTile("Balance", "\(result.newAvailableTokens) 🪙", .green)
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
                        .foregroundStyle(result.wasSoftBraked ? .orange : .secondary)
                        .multilineTextAlignment(.center)
                }

                if !result.newlyUnlockedAchievements.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("🎉 New Achievements Unlocked!")
                            .font(.headline.bold())
                        ForEach(result.newlyUnlockedAchievements, id: \.self) { badge in
                            Text("★ \(badge)")
                                .font(.subheadline.bold())
                                .foregroundStyle(.green)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
                    .background(Color(.systemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                }

                Button {
                    restartFresh()
                } label: {
                    Label("Play Again (Fresh Puzzles)", systemImage: "arrow.triangle.2.circlepath")
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity, minHeight: 54)
                        .background(LinearGradient(colors: [.orange, .pink], startPoint: .leading, endPoint: .trailing))
                        .clipShape(RoundedRectangle(cornerRadius: 16))
                }
                .buttonStyle(.plain)

                Button {
                    feel.playTap()
                    onFinish()
                } label: {
                    Text("Back to Worlds")
                        .font(.headline.weight(.bold))
                        .frame(maxWidth: .infinity, minHeight: 50)
                        .background(Color(.systemBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 16))
                }
                .buttonStyle(.plain)
            }
            .padding(20)
        }
    }

    private func statTile(_ title: String, _ value: String, _ color: Color) -> some View {
        VStack(spacing: 6) {
            Text(title)
                .font(.caption.weight(.bold))
                .foregroundStyle(.secondary)
            Text(value)
                .font(.title3.weight(.heavy))
                .foregroundStyle(color)
        }
        .frame(maxWidth: .infinity)
        .padding(14)
        .background(Color(.systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .shadow(color: .black.opacity(0.05), radius: 5, y: 2)
    }
}
#endif

