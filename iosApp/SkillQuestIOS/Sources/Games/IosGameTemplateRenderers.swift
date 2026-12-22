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
    public let onSelectOption: (String) -> Void

    @State private var stagedTile: String?
    private let narrator = IosSpeechNarrator()

    public init(
        gameTitle: String,
        worldName: String,
        templateKind: IosGameTemplateKind,
        theme: AgeThemeSegment,
        instructions: String,
        question: IosGamePromptModel,
        audioEnabled: Bool,
        onSelectOption: @escaping (String) -> Void
    ) {
        self.gameTitle = gameTitle
        self.worldName = worldName
        self.templateKind = templateKind
        self.theme = theme
        self.instructions = instructions
        self.question = question
        self.audioEnabled = audioEnabled
        self.onSelectOption = onSelectOption
    }

    public var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("\(worldName) · \(gameTitle)")
                            .font(.headline)
                        Text(instructions)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    Button("Read Aloud") {
                        narrator.speak("\(instructions). \(question.prompt)", enabled: true)
                    }
                    .buttonStyle(.bordered)
                }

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
        Text(question.prompt)
            .font(.title3.bold())
            .padding()
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(.secondarySystemBackground))
            .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))

        ForEach(question.options, id: \.self) { option in
            Button {
                onSelectOption(option)
            } label: {
                Text(option)
                    .font(.headline)
                    .frame(maxWidth: .infinity, minHeight: theme.minTouchTargetPt)
            }
            .buttonStyle(.borderedProminent)
        }
    }

    @ViewBuilder
    private var visualBuilderBody: some View {
        Text(question.prompt)
            .font(.title3.bold())

        Text(stagedTile.map { "Placed Tile: [ \($0) ]" } ?? "Tap a manipulative tile below to stage it")
            .font(.headline)
            .frame(maxWidth: .infinity, minHeight: 72)
            .background(Color(.tertiarySystemBackground))
            .clipShape(RoundedRectangle(cornerRadius: theme.cornerRadiusPt))

        HStack {
            ForEach(question.options, id: \.self) { tile in
                Button(tile) {
                    stagedTile = tile
                }
                .frame(minHeight: theme.minTouchTargetPt)
                .buttonStyle(.bordered)
            }
        }

        Button {
            if let chosen = stagedTile {
                onSelectOption(chosen)
            }
        } label: {
            Text("Lock In Builder Tile")
                .font(.headline)
                .frame(maxWidth: .infinity, minHeight: theme.minTouchTargetPt)
        }
        .disabled(stagedTile == nil)
        .buttonStyle(.borderedProminent)
    }

    @ViewBuilder
    private var spellingReadingBody: some View {
        Text(question.prompt)
            .font(.body)
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(.secondarySystemBackground))
            .clipShape(RoundedRectangle(cornerRadius: 12))

        ForEach(Array(question.options.enumerated()), id: \.offset) { idx, opt in
            Button {
                onSelectOption(opt)
            } label: {
                Text("\(idx + 1).  \(opt)")
                    .frame(maxWidth: .infinity, minHeight: theme.minTouchTargetPt, alignment: .leading)
            }
            .buttonStyle(.bordered)
        }
    }

    @ViewBuilder
    private var logicPuzzleBody: some View {
        Text(question.prompt)
            .font(.system(.title3, design: .monospaced).bold())
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(.secondarySystemBackground))
            .clipShape(RoundedRectangle(cornerRadius: 10))

        ForEach(question.options, id: \.self) { candidate in
            Button {
                onSelectOption(candidate)
            } label: {
                Text(candidate)
                    .font(.system(.headline, design: .monospaced))
                    .frame(maxWidth: .infinity, minHeight: theme.minTouchTargetPt)
            }
            .buttonStyle(.borderedProminent)
        }
    }
}
