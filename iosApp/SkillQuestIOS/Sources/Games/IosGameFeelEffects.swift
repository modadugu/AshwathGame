import AVFoundation
import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

/// Synthesized kid-friendly sound effects (marimba/chime tones via AVAudioEngine) +
/// tactile UIKit haptics with zero external audio asset dependencies and an instant mute toggle.
@MainActor
public final class IosGameFeelEngine: ObservableObject {
    public static let shared = IosGameFeelEngine()

    private let prefsKey = "com.skillquest.playcontrol.sound_haptics_enabled"

    @Published public var soundAndHapticsEnabled: Bool {
        didSet {
            UserDefaults.standard.set(soundAndHapticsEnabled, forKey: prefsKey)
        }
    }

    private let engine = AVAudioEngine()
    private let playerNode = AVAudioPlayerNode()
    private let sampleRate: Double = 44_100
    private var audioConfigured = false

    private init() {
        if UserDefaults.standard.object(forKey: prefsKey) == nil {
            self.soundAndHapticsEnabled = true
        } else {
            self.soundAndHapticsEnabled = UserDefaults.standard.bool(forKey: prefsKey)
        }
    }

    private func ensureAudioEngineRunning() -> Bool {
        guard soundAndHapticsEnabled else { return false }
        if !audioConfigured {
            #if os(iOS)
            try? AVAudioSession.sharedInstance().setCategory(.ambient, options: [.mixWithOthers])
            try? AVAudioSession.sharedInstance().setActive(true)
            #endif
            let format = AVAudioFormat(standardFormatWithSampleRate: sampleRate, channels: 1)
            engine.attach(playerNode)
            engine.connect(playerNode, to: engine.mainMixerNode, format: format)
            engine.mainMixerNode.outputVolume = 0.65
            audioConfigured = true
        }
        if !engine.isRunning {
            do {
                try engine.start()
            } catch {
                return false
            }
        }
        if !playerNode.isPlaying {
            playerNode.play()
        }
        return true
    }

    private func playSequence(_ notes: [(freq: Double, duration: Double, gain: Float)]) {
        guard ensureAudioEngineRunning(),
              let format = AVAudioFormat(standardFormatWithSampleRate: sampleRate, channels: 1) else {
            return
        }

        let totalSamples = notes.reduce(0) { $0 + Int(sampleRate * $1.duration) }
        guard totalSamples > 0,
              let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(totalSamples)),
              let channelData = buffer.floatChannelData?[0] else {
            return
        }
        buffer.frameLength = AVAudioFrameCount(totalSamples)

        var cursor = 0
        for note in notes {
            let count = Int(sampleRate * note.duration)
            let attackSamples = max(1, Int(sampleRate * 0.008))
            for i in 0..<count {
                let t = Double(i) / sampleRate
                let attack = i < attackSamples ? Float(i) / Float(attackSamples) : 1.0
                let decay = Float(exp(-t * 9.0))
                let fundamental = sin(2.0 * Double.pi * note.freq * t)
                let overtone = 0.25 * sin(2.0 * Double.pi * (note.freq * 2.0) * t)
                let sample = Float(fundamental + overtone) * note.gain * attack * decay
                channelData[cursor + i] = sample
            }
            cursor += count
        }

        playerNode.scheduleBuffer(buffer, at: nil, options: [], completionHandler: nil)
    }

    public func playTap() {
        guard soundAndHapticsEnabled else { return }
        #if canImport(UIKit)
        UISelectionFeedbackGenerator().selectionChanged()
        #endif
        playSequence([(580.0, 0.045, 0.22)])
    }

    public func playCorrect(streak: Int) {
        guard soundAndHapticsEnabled else { return }
        #if canImport(UIKit)
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        if streak >= 3 {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        }
        #endif
        let semitoneBoost = pow(2.0, Double(min(max(streak - 1, 0), 6)) / 12.0)
        let base = 523.25 * semitoneBoost // C5 rising with streak
        if streak >= 3 {
            playSequence([
                (base, 0.08, 0.34),
                (base * 1.25, 0.08, 0.36),
                (base * 1.5, 0.14, 0.42)
            ])
        } else {
            playSequence([
                (base, 0.085, 0.34),
                (base * 1.25, 0.14, 0.38)
            ])
        }
    }

    public func playWrong() {
        guard soundAndHapticsEnabled else { return }
        #if canImport(UIKit)
        UINotificationFeedbackGenerator().notificationOccurred(.warning)
        #endif
        playSequence([
            (310.0, 0.09, 0.28),
            (245.0, 0.14, 0.24)
        ])
    }

    public func playHint() {
        guard soundAndHapticsEnabled else { return }
        #if canImport(UIKit)
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        #endif
        playSequence([
            (659.25, 0.07, 0.26),
            (880.0, 0.11, 0.28)
        ])
    }

    public func playUnlock() {
        guard soundAndHapticsEnabled else { return }
        #if canImport(UIKit)
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        #endif
        playSequence([
            (523.25, 0.075, 0.34),
            (659.25, 0.075, 0.36),
            (783.99, 0.085, 0.38),
            (1046.50, 0.22, 0.45)
        ])
    }

    public func playVictory(passed: Bool) {
        guard soundAndHapticsEnabled else { return }
        #if canImport(UIKit)
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        #endif
        if passed {
            playSequence([
                (523.25, 0.09, 0.38),
                (659.25, 0.09, 0.38),
                (783.99, 0.09, 0.40),
                (1046.50, 0.12, 0.44),
                (1318.51, 0.28, 0.46)
            ])
        } else {
            playSequence([
                (440.0, 0.10, 0.30),
                (523.25, 0.10, 0.32),
                (659.25, 0.20, 0.34)
            ])
        }
    }
}

/// Animated combo streak badge displayed during live quests (`🔥 2×`, `⚡ 5× Unstoppable!`).
public struct IosComboStreakPill: View {
    public let streak: Int

    public init(streak: Int) {
        self.streak = streak
    }

    private var label: String {
        if streak >= 5 { return "⚡ \(streak)× UNSTOPPABLE!" }
        if streak >= 3 { return "🔥 \(streak)× STREAK!" }
        return "🔥 \(streak)× Combo"
    }

    private var colors: [Color] {
        if streak >= 5 { return [.purple, .pink, .orange] }
        if streak >= 3 { return [.orange, .red] }
        return [.yellow, .orange]
    }

    public var body: some View {
        Text(label)
            .font(.caption.weight(.black))
            .foregroundStyle(.white)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(LinearGradient(colors: colors, startPoint: .leading, endPoint: .trailing))
            .clipShape(Capsule())
            .shadow(color: colors[0].opacity(0.45), radius: 6, y: 2)
            .transition(.scale.combined(with: .opacity))
    }
}

/// Lightweight SwiftUI Canvas confetti celebration burst overlay.
public struct IosConfettiOverlayView: View {
    public let triggerId: Int

    private struct Piece {
        let xFraction: Double
        let startY: Double
        let vx: Double
        let vy: Double
        let size: Double
        let rotationSpeed: Double
        let phase: Double
        let isCircle: Bool
        let color: Color
    }

    @State private var startDate: Date = Date()
    @State private var pieces: [Piece] = []
    @State private var active = false

    private let palette: [Color] = [
        Color(red: 1.0, green: 0.80, blue: 0.12),
        Color(red: 0.98, green: 0.30, blue: 0.48),
        Color(red: 0.18, green: 0.72, blue: 0.98),
        Color(red: 0.12, green: 0.84, blue: 0.52),
        Color(red: 0.64, green: 0.32, blue: 0.98),
        Color(red: 1.0, green: 0.52, blue: 0.15)
    ]

    public init(triggerId: Int) {
        self.triggerId = triggerId
    }

    private func spawnBurst() {
        guard triggerId > 0 else { return }
        startDate = Date()
        pieces = (0..<72).map { i in
            let seed = Double((i * 73 + triggerId * 19) % 1000) / 1000.0
            let seed2 = Double((i * 137 + triggerId * 41) % 1000) / 1000.0
            let seed3 = Double((i * 223 + triggerId * 11) % 1000) / 1000.0
            return Piece(
                xFraction: 0.08 + seed * 0.84,
                startY: -0.06 - seed2 * 0.25,
                vx: (seed3 - 0.5) * 140.0,
                vy: 140.0 + seed2 * 260.0,
                size: 7.0 + seed3 * 7.0,
                rotationSpeed: (seed - 0.5) * 10.0,
                phase: seed2 * 6.28,
                isCircle: i % 3 == 0,
                color: palette[i % palette.count]
            )
        }
        active = true
    }

    public var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 60.0, paused: !active)) { timeline in
            Canvas { context, size in
                guard active else { return }
                let elapsed = timeline.date.timeIntervalSince(startDate)
                let duration = 3.2
                guard elapsed < duration else { return }

                let opacity = elapsed > 2.2 ? max(0.0, 1.0 - (elapsed - 2.2)) : 1.0
                context.opacity = opacity

                for piece in pieces {
                    let x = piece.xFraction * size.width + piece.vx * elapsed + sin(elapsed * 4.5 + piece.phase) * 24.0
                    let y = piece.startY * size.height + piece.vy * elapsed + 0.5 * 220.0 * elapsed * elapsed
                    guard y > -30 && y < size.height + 30 else { continue }

                    var copy = context
                    copy.translateBy(x: x, y: y)
                    copy.rotate(by: Angle(radians: piece.rotationSpeed * elapsed + piece.phase))
                    if piece.isCircle {
                        let rect = CGRect(x: -piece.size / 2, y: -piece.size / 2, width: piece.size, height: piece.size)
                        copy.fill(Path(ellipseIn: rect), with: .color(piece.color))
                    } else {
                        let rect = CGRect(x: -piece.size / 2, y: -piece.size * 0.32, width: piece.size, height: piece.size * 0.64)
                        copy.fill(Path(roundedRect: rect, cornerRadius: 2), with: .color(piece.color))
                    }
                }
            }
            .onChange(of: timeline.date) { now in
                if active && now.timeIntervalSince(startDate) >= 3.2 {
                    active = false
                }
            }
        }
        .allowsHitTesting(false)
        .onAppear {
            if triggerId > 0 { spawnBurst() }
        }
        .onChange(of: triggerId) { _ in
            spawnBurst()
        }
    }
}

