import AVFoundation
import SwiftUI

/// SwiftUI configuration-driven game template identifiers matching KMP `TemplateId`.
public enum IosGameTemplateKind: String, CaseIterable {
    case quizAdventure = "QUIZ_ADVENTURE"
    case visualBuilder = "VISUAL_BUILDER"
    case spellingReading = "SPELLING_READING"
    case logicPuzzle = "LOGIC_PUZZLE"
}

public struct IosGamePromptModel: Identifiable, Equatable {
    public let id: String
    public let position: Int
    public let prompt: String
    public let options: [String]

    public init(id: String, position: Int, prompt: String, options: [String]) {
        self.id = id
        self.position = position
        self.prompt = prompt
        self.options = options
    }
}

/// Native iOS / iPadOS Voice Narrator for Explorer (Ages 4-6) audio instructions (`PRD §3`).
public final class IosSpeechNarrator {
    private let synthesizer = AVSpeechSynthesizer()

    public init() {}

    public func speak(_ text: String, enabled: Bool) {
        guard enabled, !text.isEmpty else { return }
        synthesizer.stopSpeaking(at: .immediate)
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = AVSpeechSynthesisVoice(language: "en-US")
        utterance.rate = 0.48
        synthesizer.speak(utterance)
    }
}

/// Reusable Native SwiftUI Template Player dispatching all 4 game templates
/// (`QUIZ_ADVENTURE`, `VISUAL_BUILDER`, `SPELLING_READING`, `LOGIC_PUZZLE`).
public struct IosTemplateGameHostView: View {
    public let gameTitle: String
    public let worldName: String
    public let templateKind: IosGameTemplateKind
    public let theme: AgeThemeSegment
    public let instructions: String
    public let question: IosGamePromptModel
    public let audioEnabled: Bool
    public let eliminatedOptions: Set<String>
    public let onSelectOption: (String) -> Void

    @State private var stagedTile: String?
    private let narrator = IosSpeechNarrator()

    private let optionPalettes: [(bg: Color, accent: Color, letter: String)] = [
        (Color(red: 0.96, green: 0.36, blue: 0.38), Color(red: 0.80, green: 0.18, blue: 0.25), "A"),
        (Color(red: 0.22, green: 0.51, blue: 0.96), Color(red: 0.12, green: 0.35, blue: 0.82), "B"),
        (Color(red: 0.08, green: 0.72, blue: 0.52), Color(red: 0.03, green: 0.54, blue: 0.38), "C"),
        (Color(red: 0.56, green: 0.35, blue: 0.96), Color(red: 0.42, green: 0.20, blue: 0.80), "D")
    ]

    public init(
        gameTitle: String,
        worldName: String,
        templateKind: IosGameTemplateKind,
        theme: AgeThemeSegment,
        instructions: String,
        question: IosGamePromptModel,
        audioEnabled: Bool,
        eliminatedOptions: Set<String> = [],
        onSelectOption: @escaping (String) -> Void
    ) {
        self.gameTitle = gameTitle
        self.worldName = worldName
        self.templateKind = templateKind
        self.theme = theme
        self.instructions = instructions
        self.question = question
        self.audioEnabled = audioEnabled
        self.eliminatedOptions = eliminatedOptions
        self.onSelectOption = onSelectOption
    }

    private var worldGradient: LinearGradient {
        let lower = worldName.lowercased()
        if lower.contains("math") {
            return LinearGradient(
                colors: [Color(red: 1.0, green: 0.58, blue: 0.12), Color(red: 0.95, green: 0.32, blue: 0.24)],
                startPoint: .topLeading, endPoint: .bottomTrailing
            )
        } else if lower.contains("word") {
            return LinearGradient(
                colors: [Color(red: 0.06, green: 0.73, blue: 0.51), Color(red: 0.05, green: 0.58, blue: 0.53)],
                startPoint: .topLeading, endPoint: .bottomTrailing
            )
        } else if lower.contains("science") {
            return LinearGradient(
                colors: [Color(red: 0.24, green: 0.45, blue: 0.98), Color(red: 0.05, green: 0.65, blue: 0.91)],
                startPoint: .topLeading, endPoint: .bottomTrailing
            )
        } else if lower.contains("brain") || lower.contains("teaser") {
            return LinearGradient(
                colors: [Color(red: 0.96, green: 0.32, blue: 0.48), Color(red: 0.98, green: 0.64, blue: 0.12)],
                startPoint: .topLeading, endPoint: .bottomTrailing
            )
        } else {
            return LinearGradient(
                colors: [Color(red: 0.55, green: 0.30, blue: 0.96), Color(red: 0.85, green: 0.27, blue: 0.68)],
                startPoint: .topLeading, endPoint: .bottomTrailing
            )
        }
    }

    private var worldIconName: String {
        let lower = worldName.lowercased()
        if lower.contains("math") { return "crown.fill" }
        if lower.contains("word") { return "book.closed.fill" }
        if lower.contains("science") { return "sparkles" }
        if lower.contains("brain") || lower.contains("teaser") { return "brain.head.profile" }
        return "puzzlepiece.extension.fill"
    }

    public var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // Vibrant World Banner
                HStack(alignment: .center, spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(.white.opacity(0.22))
                            .frame(width: 44, height: 44)
                        Image(systemName: worldIconName)
                            .font(.title3.bold())
                            .foregroundStyle(.white)
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        Text(worldName.uppercased())
                            .font(.caption2.weight(.heavy))
                            .tracking(0.8)
                            .foregroundStyle(.white.opacity(0.88))
                        Text(instructions)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.white)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer(minLength: 4)
                    Button {
                        narrator.speak("\(instructions). \(question.prompt)", enabled: true)
                    } label: {
                        Image(systemName: "speaker.wave.2.fill")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .padding(10)
                            .background(.white.opacity(0.22))
                            .clipShape(Circle())
                    }
                    .accessibilityLabel("Read Aloud")
                }
                .padding(16)
                .background(worldGradient)
                .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
                .shadow(color: .black.opacity(0.12), radius: 8, y: 4)

                switch templateKind {
                case .quizAdventure:
                    quizAdventureBody
                case .visualBuilder:
                    visualBuilderBody
                case .spellingReading:
                    spellingReadingBody
                case .logicPuzzle:
                    logicPuzzleBody
                }
            }
            .padding(20)
        }
        .onAppear {
            narrator.speak("\(instructions). \(question.prompt)", enabled: audioEnabled)
        }
    }

    @ViewBuilder
    private var quizAdventureBody: some View {
        promptCard(question.prompt, isMonospaced: false)

        VStack(spacing: 12) {
            ForEach(Array(question.options.enumerated()), id: \.offset) { idx, option in
                let style = optionPalettes[idx % optionPalettes.count]
                let isEliminated = eliminatedOptions.contains(option)
                Button {
                    onSelectOption(option)
                } label: {
                    HStack(spacing: 14) {
                        Text(style.letter)
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(isEliminated ? Color.gray : style.bg)
                            .frame(width: 34, height: 34)
                            .background(.white)
                            .clipShape(Circle())
                        Text(option)
                            .font(.headline.weight(.bold))
                            .strikethrough(isEliminated)
                            .foregroundStyle(.white)
                            .multilineTextAlignment(.leading)
                        Spacer()
                        Image(systemName: isEliminated ? "xmark.circle.fill" : "chevron.right.circle.fill")
                            .font(.title3)
                            .foregroundStyle(.white.opacity(0.75))
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity, minHeight: max(theme.minTouchTargetPt, 56))
                    .background(
                        LinearGradient(
                            colors: isEliminated ? [Color.gray.opacity(0.45), Color.gray.opacity(0.35)] : [style.bg, style.accent],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
                    .shadow(color: isEliminated ? .clear : style.bg.opacity(0.32), radius: 6, y: 3)
                }
                .buttonStyle(.plain)
                .disabled(isEliminated)
            }
        }
    }

    @ViewBuilder
    private var visualBuilderBody: some View {
        promptCard(question.prompt, isMonospaced: false)

        VStack(spacing: 8) {
            Text(stagedTile == nil ? "DROP ZONE — TAP A TILE BELOW" : "STAGED ANSWER TILE")
                .font(.caption2.weight(.heavy))
                .tracking(0.8)
                .foregroundStyle(.secondary)
            Text(stagedTile ?? "?")
                .font(.title2.weight(.heavy))
                .foregroundStyle(stagedTile == nil ? Color.secondary : Color.white)
                .padding(.horizontal, 24)
                .padding(.vertical, 14)
                .frame(maxWidth: .infinity, minHeight: 68)
                .background(
                    Group {
                        if stagedTile != nil {
                            worldGradient
                        } else {
                            Color(.tertiarySystemBackground)
                        }
                    }
                )
                .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
                .overlay(
                    RoundedRectangle(cornerRadius: theme.cornerRadiusPt)
                        .strokeBorder(
                            stagedTile == nil ? Color.orange.opacity(0.6) : Color.clear,
                            style: StrokeStyle(lineWidth: 2, dash: [8, 6])
                        )
                )
        }

        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
            ForEach(Array(question.options.enumerated()), id: \.offset) { idx, tile in
                let style = optionPalettes[idx % optionPalettes.count]
                let isEliminated = eliminatedOptions.contains(tile)
                let isPicked = stagedTile == tile && !isEliminated
                Button {
                    stagedTile = tile
                } label: {
                    Text(tile)
                        .font(.headline.weight(.bold))
                        .strikethrough(isEliminated)
                        .foregroundStyle(isEliminated ? .secondary : (isPicked ? .white : style.accent))
                        .frame(maxWidth: .infinity, minHeight: max(theme.minTouchTargetPt, 54))
                        .padding(.horizontal, 10)
                        .background(isEliminated ? Color.gray.opacity(0.18) : (isPicked ? style.bg : style.bg.opacity(0.14)))
                        .overlay(
                            RoundedRectangle(cornerRadius: theme.cornerRadiusPt)
                                .stroke(isEliminated ? Color.gray.opacity(0.4) : style.bg, lineWidth: isPicked ? 3 : 1.5)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
                }
                .buttonStyle(.plain)
                .disabled(isEliminated)
            }
        }

        Button {
            if let chosen = stagedTile {
                onSelectOption(chosen)
            }
        } label: {
            HStack {
                Image(systemName: "checkmark.seal.fill")
                Text("Lock In Answer Tile")
                    .font(.headline.weight(.bold))
            }
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity, minHeight: max(theme.minTouchTargetPt, 56))
            .background(stagedTile == nil ? Color.gray.opacity(0.4) : Color(red: 0.08, green: 0.72, blue: 0.52))
            .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
            .shadow(color: stagedTile == nil ? .clear : Color.green.opacity(0.3), radius: 6, y: 3)
        }
        .buttonStyle(.plain)
        .disabled(stagedTile == nil)
    }

    @ViewBuilder
    private var spellingReadingBody: some View {
        promptCard(question.prompt, isMonospaced: false)

        VStack(spacing: 12) {
            ForEach(Array(question.options.enumerated()), id: \.offset) { idx, opt in
                let style = optionPalettes[idx % optionPalettes.count]
                let isEliminated = eliminatedOptions.contains(opt)
                Button {
                    onSelectOption(opt)
                } label: {
                    HStack(spacing: 12) {
                        Text("\(idx + 1)")
                            .font(.subheadline.weight(.heavy))
                            .foregroundStyle(.white)
                            .frame(width: 30, height: 30)
                            .background(isEliminated ? Color.gray : style.bg)
                            .clipShape(Circle())
                        Text(opt)
                            .font(.body.weight(.semibold))
                            .strikethrough(isEliminated)
                            .foregroundStyle(isEliminated ? .secondary : .primary)
                            .multilineTextAlignment(.leading)
                        Spacer()
                    }
                    .padding(14)
                    .frame(maxWidth: .infinity, minHeight: max(theme.minTouchTargetPt, 54), alignment: .leading)
                    .background(isEliminated ? Color.gray.opacity(0.14) : Color(.secondarySystemBackground))
                    .overlay(
                        RoundedRectangle(cornerRadius: theme.cornerRadiusPt)
                            .stroke(isEliminated ? Color.gray.opacity(0.35) : style.bg.opacity(0.65), lineWidth: 2)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
                }
                .buttonStyle(.plain)
                .disabled(isEliminated)
            }
        }
    }

    @ViewBuilder
    private var logicPuzzleBody: some View {
        promptCard(question.prompt, isMonospaced: true)

        VStack(spacing: 12) {
            ForEach(Array(question.options.enumerated()), id: \.offset) { idx, candidate in
                let style = optionPalettes[idx % optionPalettes.count]
                let isEliminated = eliminatedOptions.contains(candidate)
                Button {
                    onSelectOption(candidate)
                } label: {
                    HStack(spacing: 14) {
                        Text(style.letter)
                            .font(.system(.headline, design: .monospaced).weight(.heavy))
                            .foregroundStyle(isEliminated ? Color.gray : style.bg)
                            .frame(width: 34, height: 34)
                            .background(.white)
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                        Text(candidate)
                            .font(.system(.headline, design: .monospaced).weight(.bold))
                            .strikethrough(isEliminated)
                            .foregroundStyle(.white)
                        Spacer()
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity, minHeight: max(theme.minTouchTargetPt, 54))
                    .background(
                        LinearGradient(
                            colors: isEliminated ? [Color.gray.opacity(0.45), Color.gray.opacity(0.35)] : [style.bg, style.accent],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                    )
                    .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
                    .shadow(color: isEliminated ? .clear : style.bg.opacity(0.3), radius: 5, y: 3)
                }
                .buttonStyle(.plain)
                .disabled(isEliminated)
            }
        }
    }

    private func promptCard(_ text: String, isMonospaced: Bool) -> some View {
        Text(text)
            .font(isMonospaced ? .system(.title3, design: .monospaced).weight(.bold) : .title3.weight(.bold))
            .foregroundStyle(.primary)
            .fixedSize(horizontal: false, vertical: true)
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(.systemBackground))
            .overlay(
                RoundedRectangle(cornerRadius: theme.cornerRadiusPt)
                    .stroke(worldGradient, lineWidth: 2.5)
            )
            .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))
            .shadow(color: .black.opacity(0.06), radius: 8, y: 3)
    }
}
