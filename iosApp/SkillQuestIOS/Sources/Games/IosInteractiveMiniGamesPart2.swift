import SwiftUI

#if canImport(SkillQuestShared)
import SkillQuestShared

// ============================================================================
// MINI-GAME 5: ⚖️ Equation Balance Scale (Live Tilting Seesaw)
// ============================================================================

private struct BalancePuzzle: Identifiable {
    let id = UUID()
    let leftExpression: String
    let targetTotal: Int
    let rightFixedBase: Int
    let availableWeights: [Int]
}

struct EquationBalanceScaleView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var puzzles: [BalancePuzzle] = []
    @State private var roundIndex = 0
    @State private var placedWeights: [Int] = []
    @State private var roundsCorrect = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var roundLocked = false
    @State private var feedbackText: String?
    @State private var showHint = false

    private func generatePuzzles() -> [BalancePuzzle] {
        var list: [BalancePuzzle] = []
        for _ in 0..<4 {
            let expr: String
            let total: Int
            let base: Int
            switch (ageGroup, difficulty) {
            case (.builder67, .easy):
                let a = Int.random(in: 5...9)
                let b = Int.random(in: 4...9)
                expr = "\(a) + \(b)"
                total = a + b
                base = Int.random(in: 2..<min(8, total - 2))
            case (.builder67, _), (.adventurer79, .easy):
                let a = Int.random(in: 3...6)
                let b = Int.random(in: 3...6)
                expr = "\(a) × \(b)"
                total = a * b
                base = Int.random(in: 3..<max(6, total - 4))
            case (.adventurer79, _), (.pioneer1011, .easy):
                let a = Int.random(in: 4...9)
                let b = Int.random(in: 4...8)
                expr = "\(a) × \(b)"
                total = a * b
                base = Int.random(in: 5..<max(10, total - 6))
            default:
                let a = Int.random(in: 3...7)
                let b = Int.random(in: 4...8)
                let c = Int.random(in: 2...6)
                expr = "\(a) × (\(b) + \(c))"
                total = a * (b + c)
                base = Int.random(in: 10..<max(15, total - 8))
            }
            list.append(BalancePuzzle(
                leftExpression: expr,
                targetTotal: total,
                rightFixedBase: base,
                availableWeights: [1, 2, 5, 10, 20]
            ))
        }
        return list
    }

    private func loadRound(_ idx: Int) {
        placedWeights = []
        roundLocked = false
        feedbackText = nil
        showHint = false
    }

    var body: some View {
        VStack(spacing: 16) {
            if roundIndex < puzzles.count {
                let p = puzzles[roundIndex]
                let rightTotal = p.rightFixedBase + placedWeights.reduce(0, +)
                let diff = rightTotal - p.targetTotal
                let isBalanced = (diff == 0)
                let tiltDegrees: Double = max(-14, min(14, Double(diff) * 1.4))

                HStack {
                    Text("Scale \(roundIndex + 1) of \(puzzles.count)")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(.orange)
                    Spacer()
                    Text(isBalanced ? "✅ BALANCED!" : (diff < 0 ? "Right side too light" : "Right side too heavy"))
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(isBalanced ? .green : .orange)
                }

                Text("Drop weight blocks onto the right pan until both sides are equal!")
                    .font(.subheadline.weight(.bold))
                    .multilineTextAlignment(.center)

                // Live Tilting Balance Scale Visual
                VStack(spacing: 0) {
                    ZStack {
                        // Seesaw Beam + Pans
                        HStack(spacing: 16) {
                            // Left Pan
                            VStack(spacing: 4) {
                                Text("TARGET")
                                    .font(.caption2.weight(.heavy))
                                    .foregroundStyle(.secondary)
                                Text(p.leftExpression)
                                    .font(.title3.weight(.black))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .background(Color.indigo)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                            }
                            .frame(maxWidth: .infinity)

                            // Right Pan
                            VStack(spacing: 4) {
                                Text("YOUR SIDE (= \(rightTotal))")
                                    .font(.caption2.weight(.heavy))
                                    .foregroundStyle(isBalanced ? .green : .orange)
                                Text("\(p.rightFixedBase) + \(placedWeights.reduce(0, +))")
                                    .font(.title3.weight(.black))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .background(isBalanced ? Color.green : Color.orange)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .padding(.horizontal, 12)
                        .padding(.bottom, 16)
                        .overlay(alignment: .bottom) {
                            RoundedRectangle(cornerRadius: 5)
                                .fill(isBalanced ? Color.green : Color.gray)
                                .frame(height: 10)
                                .padding(.horizontal, 16)
                        }
                        .rotationEffect(.degrees(tiltDegrees))
                        .animation(.spring(response: 0.4, dampingFraction: 0.65), value: tiltDegrees)
                    }
                    .frame(height: 128)

                    // Fulcrum triangle
                    Text("▲")
                        .font(.system(size: 32))
                        .foregroundStyle(.gray)
                }
                .padding(16)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 20))
                .shadow(color: .black.opacity(0.06), radius: 6, y: 3)

                // Placed Weights Chips
                if !placedWeights.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            Text("On pan (tap to remove):")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(.secondary)
                            ForEach(Array(placedWeights.enumerated()), id: \.offset) { idx, w in
                                Button {
                                    guard !roundLocked else { return }
                                    feel.playTap()
                                    placedWeights.remove(at: idx)
                                } label: {
                                    Text("+\(w)")
                                        .font(.caption.weight(.heavy))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(Color.orange)
                                        .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                // Weight Block Palette
                HStack(spacing: 8) {
                    ForEach(p.availableWeights, id: \.self) { w in
                        Button {
                            guard !roundLocked else { return }
                            feel.playTap()
                            placedWeights.append(w)
                        } label: {
                            Text("+\(w)")
                                .font(.headline.weight(.black))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 50)
                                .background(LinearGradient(colors: [.orange, .pink], startPoint: .topLeading, endPoint: .bottomTrailing))
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                        }
                        .buttonStyle(.plain)
                        .disabled(roundLocked)
                    }
                }

                if showHint {
                    Text("💡 Left side equals \(p.targetTotal), so you need \(max(0, p.targetTotal - p.rightFixedBase)) in weights!")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.orange)
                }

                if let fb = feedbackText {
                    Text(fb)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.green)
                }

                HStack(spacing: 10) {
                    if !roundLocked {
                        Button("Clear") {
                            feel.playTap()
                            placedWeights = []
                        }
                        .buttonStyle(.bordered)

                        Button("💡 Hint") {
                            feel.playTap()
                            showHint = true
                        }
                        .buttonStyle(.bordered)

                        Button {
                            if isBalanced {
                                roundLocked = true
                                roundsCorrect += 1
                                streak += 1
                                bestStreak = max(bestStreak, streak)
                                feel.playCorrect(streak: streak)
                                feedbackText = "⚖️ Perfectly balanced! \(p.leftExpression) = \(p.targetTotal)!"
                            } else {
                                streak = 0
                                feel.playWrong()
                                feedbackText = nil
                            }
                        } label: {
                            Text("Lock Balance ⚖️")
                                .font(.headline.weight(.bold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 52)
                                .background(isBalanced ? Color.green : Color.gray)
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                        }
                        .buttonStyle(.plain)
                    } else {
                        Button {
                            if roundIndex + 1 < puzzles.count {
                                roundIndex += 1
                                loadRound(roundIndex)
                            } else {
                                onComplete(InteractiveMiniGameOutcome(roundsTotal: puzzles.count, roundsCorrect: roundsCorrect, bestStreak: bestStreak))
                            }
                        } label: {
                            Text(roundIndex + 1 < puzzles.count ? "Next Scale ➡️" : "Finish & Claim Tokens 🏆")
                                .font(.headline.weight(.bold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 52)
                                .background(LinearGradient(colors: [.green, .teal], startPoint: .leading, endPoint: .trailing))
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .onAppear {
            if puzzles.isEmpty {
                puzzles = generatePuzzles()
                loadRound(0)
            }
        }
    }
}

// ============================================================================
// MINI-GAME 6: 🗂️ Category Bucket Sort (Multi-Bin Rapid Sort)
// ============================================================================

private struct BucketSortDeck {
    let title: String
    let buckets: [(label: String, emoji: String, color: Color)]
    let items: [(text: String, bucketIndex: Int, note: String)]
}

struct CategoryBucketSortView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var deck: BucketSortDeck?
    @State private var shuffledItems: [(text: String, bucketIndex: Int, note: String)] = []
    @State private var currentIdx = 0
    @State private var correctCount = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var lastFeedback: String?
    @State private var lastPositive = true

    private func pickDeck() -> BucketSortDeck {
        let decks: [BucketSortDeck] = [
            BucketSortDeck(
                title: "States of Matter",
                buckets: [("Solid", "🧊", .blue), ("Liquid", "💧", .teal), ("Gas", "💨", .purple)],
                items: [
                    ("Ice Cube", 0, "Ice has a fixed shape — it's a solid!"),
                    ("Milk", 1, "Milk flows and takes its cup's shape — liquid!"),
                    ("Helium", 2, "Helium fills balloons as an invisible gas!"),
                    ("Wooden Block", 0, "Wood keeps its own shape — solid!"),
                    ("Orange Juice", 1, "Juice pours and flows — liquid!"),
                    ("Steam", 2, "Steam is water vapor — a gas!"),
                    ("Rock", 0, "Rocks are hard solids!"),
                    ("Oxygen", 2, "The air we breathe is gas!"),
                    ("Raindrop", 1, "Rain is liquid water!")
                ]
            ),
            BucketSortDeck(
                title: "Parts of Speech",
                buckets: [("Noun", "📦", .indigo), ("Verb", "🏃", .orange), ("Adjective", "🎨", .pink)],
                items: [
                    ("Rocket", 0, "A rocket is a thing — Noun!"),
                    ("Sprint", 1, "Sprint is an action — Verb!"),
                    ("Sparkling", 2, "Sparkling describes a noun — Adjective!"),
                    ("Museum", 0, "A museum is a place — Noun!"),
                    ("Discover", 1, "Discover is an action — Verb!"),
                    ("Enormous", 2, "Enormous describes size — Adjective!"),
                    ("Compass", 0, "Compass is an object — Noun!"),
                    ("Calculate", 1, "Calculate is an action — Verb!"),
                    ("Courageous", 2, "Courageous describes character — Adjective!")
                ]
            ),
            BucketSortDeck(
                title: "Animal Diets",
                buckets: [("Herbivore", "🌿", .green), ("Carnivore", "🥩", .red), ("Omnivore", "🍎", .orange)],
                items: [
                    ("Giraffe", 0, "Giraffes eat leaves — Herbivore!"),
                    ("Lion", 1, "Lions hunt meat — Carnivore!"),
                    ("Grizzly Bear", 2, "Bears eat berries and fish — Omnivore!"),
                    ("Rabbit", 0, "Rabbits eat plants — Herbivore!"),
                    ("Great White Shark", 1, "Sharks eat meat/fish — Carnivore!"),
                    ("Raccoon", 2, "Raccoons eat plants and insects — Omnivore!"),
                    ("Elephant", 0, "Elephants eat grass & bark — Herbivore!"),
                    ("Eagle", 1, "Eagles hunt fish/rodents — Carnivore!")
                ]
            ),
            BucketSortDeck(
                title: "Prime vs. Composite Numbers",
                buckets: [("Prime ⭐", "⭐", .purple), ("Composite 🔢", "🔢", .blue)],
                items: [
                    ("7", 0, "7 has only factors 1 and 7 — Prime!"),
                    ("12", 1, "12 = 3 × 4 — Composite!"),
                    ("13", 0, "13 is only divisible by 1 and 13 — Prime!"),
                    ("21", 1, "21 = 3 × 7 — Composite!"),
                    ("19", 0, "19 has only 2 factors — Prime!"),
                    ("25", 1, "25 = 5 × 5 — Composite!"),
                    ("29", 0, "29 is Prime!"),
                    ("36", 1, "36 = 6 × 6 — Composite!")
                ]
            )
        ]
        if ageGroup == .builder67 {
            return [decks[0], decks[2]].randomElement()!
        } else if difficulty == .hard && (ageGroup == .pioneer1011 || ageGroup == .champion1013) {
            return [decks[1], decks[3]].randomElement()!
        }
        return decks.randomElement()!
    }

    private func sortInto(bucketIndex: Int) {
        guard currentIdx < shuffledItems.count else { return }
        let item = shuffledItems[currentIdx]
        if bucketIndex == item.bucketIndex {
            correctCount += 1
            streak += 1
            bestStreak = max(bestStreak, streak)
            feel.playCorrect(streak: streak)
            lastPositive = true
            lastFeedback = "✅ \(item.note)"
        } else {
            streak = 0
            feel.playWrong()
            lastPositive = false
            lastFeedback = "❌ \(item.note)"
        }

        if currentIdx + 1 < shuffledItems.count {
            withAnimation(.spring(response: 0.3)) {
                currentIdx += 1
            }
        } else {
            onComplete(InteractiveMiniGameOutcome(roundsTotal: shuffledItems.count, roundsCorrect: correctCount, bestStreak: bestStreak))
        }
    }

    var body: some View {
        VStack(spacing: 18) {
            if let d = deck, currentIdx < shuffledItems.count {
                let item = shuffledItems[currentIdx]
                HStack {
                    Text("\(d.title) · Card \(currentIdx + 1)/\(shuffledItems.count)")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(.teal)
                    Spacer()
                    if streak >= 2 {
                        Text("🔥 \(streak)×")
                            .font(.caption.weight(.black))
                            .foregroundStyle(.orange)
                    }
                }

                ProgressView(value: Double(currentIdx), total: Double(shuffledItems.count))
                    .tint(.teal)

                // Active Topic Card
                VStack(spacing: 10) {
                    Text("SORT THIS CARD:")
                        .font(.caption2.weight(.heavy))
                        .foregroundStyle(.secondary)
                    Text(item.text)
                        .font(.system(size: 30, weight: .black, design: .rounded))
                        .multilineTextAlignment(.center)
                }
                .padding(28)
                .frame(maxWidth: .infinity)
                .background(Color(.systemBackground))
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(Color.teal.opacity(0.35), lineWidth: 2))
                .clipShape(RoundedRectangle(cornerRadius: 22))
                .shadow(color: .teal.opacity(0.14), radius: 10, y: 4)

                // Bins
                HStack(spacing: 10) {
                    ForEach(Array(d.buckets.enumerated()), id: \.offset) { bIdx, bucket in
                        Button {
                            sortInto(bucketIndex: bIdx)
                        } label: {
                            VStack(spacing: 8) {
                                Text(bucket.emoji)
                                    .font(.largeTitle)
                                Text(bucket.label)
                                    .font(.subheadline.weight(.heavy))
                                    .foregroundStyle(.white)
                                    .multilineTextAlignment(.center)
                            }
                            .frame(maxWidth: .infinity, minHeight: 104)
                            .padding(8)
                            .background(bucket.color)
                            .clipShape(RoundedRectangle(cornerRadius: 18))
                            .shadow(color: bucket.color.opacity(0.35), radius: 6, y: 3)
                        }
                        .buttonStyle(.plain)
                    }
                }

                if let fb = lastFeedback {
                    Text(fb)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(lastPositive ? .green : .red)
                        .multilineTextAlignment(.center)
                        .padding(10)
                        .frame(maxWidth: .infinity)
                        .background((lastPositive ? Color.green : Color.red).opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
        }
        .onAppear {
            if deck == nil {
                let picked = pickDeck()
                deck = picked
                shuffledItems = Array(picked.items.shuffled().prefix(8))
            }
        }
    }
}

// ============================================================================
// MINI-GAME 7: 🪜 Order Ladder (Interactive Sequence Sorter)
// ============================================================================

private struct LadderPuzzle: Identifiable {
    let id = UUID()
    let prompt: String
    let orderedSteps: [String]
}

struct OrderLadderView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var puzzles: [LadderPuzzle] = []
    @State private var roundIndex = 0
    @State private var currentOrder: [String] = []
    @State private var roundsCorrect = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var roundLocked = false
    @State private var feedbackText: String?
    @State private var feedbackPositive = false

    private func buildPuzzles() -> [LadderPuzzle] {
        let pool: [LadderPuzzle] = [
            LadderPuzzle(prompt: "Order these Planets from CLOSEST to FARTHEST from the Sun:", orderedSteps: ["Mercury ☿", "Venus ♀", "Earth 🌍", "Mars 🔴", "Jupiter 🟠"]),
            LadderPuzzle(prompt: "Order the Water Cycle from START to FINISH:", orderedSteps: ["1. Evaporation ☀️", "2. Condensation ☁️", "3. Precipitation 🌧️", "4. Collection 🌊"]),
            LadderPuzzle(prompt: "Order these Fractions from SMALLEST to LARGEST:", orderedSteps: ["1/8", "1/4", "1/2", "3/4", "7/8"]),
            LadderPuzzle(prompt: "Order these Units of Time from SHORTEST to LONGEST:", orderedSteps: ["Second", "Minute", "Hour", "Day", "Week"]),
            LadderPuzzle(prompt: "Order the Butterfly Life Cycle in order:", orderedSteps: ["Egg 🥚", "Caterpillar 🐛", "Chrysalis 🫛", "Butterfly 🦋"]),
            LadderPuzzle(prompt: "Order these Decimals from SMALLEST to LARGEST:", orderedSteps: ["0.08", "0.25", "0.5", "0.72", "0.95"]),
            LadderPuzzle(prompt: "Order this Food Chain from PRODUCER to TOP PREDATOR:", orderedSteps: ["Grass 🌱", "Grasshopper 🦗", "Frog 🐸", "Snake 🐍", "Hawk 🦅"])
        ]
        return Array(pool.shuffled().prefix(3))
    }

    private func loadRound(_ idx: Int) {
        guard idx < puzzles.count else { return }
        let target = puzzles[idx].orderedSteps
        var shuffled = target.shuffled()
        if shuffled == target && shuffled.count > 1 {
            shuffled.swapAt(0, shuffled.count - 1)
        }
        currentOrder = shuffled
        roundLocked = false
        feedbackText = nil
    }

    private func moveItem(from idx: Int, offset: Int) {
        guard !roundLocked else { return }
        let dest = idx + offset
        guard dest >= 0 && dest < currentOrder.count else { return }
        feel.playTap()
        withAnimation(.spring(response: 0.28)) {
            currentOrder.swapAt(idx, dest)
        }
    }

    var body: some View {
        VStack(spacing: 14) {
            if roundIndex < puzzles.count {
                let p = puzzles[roundIndex]
                Text("Ladder \(roundIndex + 1) of \(puzzles.count)")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.purple)
                    .frame(maxWidth: .infinity, alignment: .leading)

                Text(p.prompt)
                    .font(.headline.weight(.heavy))
                    .multilineTextAlignment(.center)
                    .padding(14)
                    .frame(maxWidth: .infinity)
                    .background(Color(.systemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 16))

                VStack(spacing: 8) {
                    ForEach(Array(currentOrder.enumerated()), id: \.element) { idx, step in
                        let isSpotCorrect = roundLocked && step == p.orderedSteps[idx]
                        HStack(spacing: 10) {
                            Text("#\(idx + 1)")
                                .font(.caption.weight(.black))
                                .foregroundStyle(.white)
                                .frame(width: 30, height: 30)
                                .background(roundLocked ? (isSpotCorrect ? Color.green : Color.red) : Color.purple)
                                .clipShape(Circle())
                            Text(step)
                                .font(.subheadline.weight(.bold))
                            Spacer()
                            if !roundLocked {
                                Button {
                                    moveItem(from: idx, offset: -1)
                                } label: {
                                    Image(systemName: "arrow.up.circle.fill")
                                        .font(.title2)
                                        .foregroundStyle(idx == 0 ? .gray.opacity(0.3) : .indigo)
                                }
                                .buttonStyle(.plain)
                                .disabled(idx == 0)

                                Button {
                                    moveItem(from: idx, offset: 1)
                                } label: {
                                    Image(systemName: "arrow.down.circle.fill")
                                        .font(.title2)
                                        .foregroundStyle(idx == currentOrder.count - 1 ? .gray.opacity(0.3) : .indigo)
                                }
                                .buttonStyle(.plain)
                                .disabled(idx == currentOrder.count - 1)
                            }
                        }
                        .padding(12)
                        .background(Color(.systemBackground))
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(roundLocked ? (isSpotCorrect ? Color.green : Color.red) : Color.purple.opacity(0.25), lineWidth: 1.5)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                }

                if let fb = feedbackText {
                    Text(fb)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(feedbackPositive ? .green : .red)
                        .multilineTextAlignment(.center)
                }

                if !roundLocked {
                    Button {
                        roundLocked = true
                        if currentOrder == p.orderedSteps {
                            roundsCorrect += 1
                            streak += 1
                            bestStreak = max(bestStreak, streak)
                            feel.playCorrect(streak: streak)
                            feedbackPositive = true
                            feedbackText = "🪜 Perfect sequence!"
                        } else {
                            streak = 0
                            feel.playWrong()
                            feedbackPositive = false
                            feedbackText = "Correct order: \(p.orderedSteps.joined(separator: " → "))"
                        }
                    } label: {
                        Text("Check Ladder Order 🪜")
                            .font(.headline.weight(.bold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(LinearGradient(colors: [.purple, .pink], startPoint: .leading, endPoint: .trailing))
                            .clipShape(RoundedRectangle(cornerRadius: 16))
                    }
                    .buttonStyle(.plain)
                } else {
                    Button {
                        if roundIndex + 1 < puzzles.count {
                            roundIndex += 1
                            loadRound(roundIndex)
                        } else {
                            onComplete(InteractiveMiniGameOutcome(roundsTotal: puzzles.count, roundsCorrect: roundsCorrect, bestStreak: bestStreak))
                        }
                    } label: {
                        Text(roundIndex + 1 < puzzles.count ? "Next Ladder ➡️" : "Finish & Claim Tokens 🏆")
                            .font(.headline.weight(.bold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(LinearGradient(colors: [.green, .teal], startPoint: .leading, endPoint: .trailing))
                            .clipShape(RoundedRectangle(cornerRadius: 16))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .onAppear {
            if puzzles.isEmpty {
                puzzles = buildPuzzles()
                loadRound(0)
            }
        }
    }
}

// ============================================================================
// MINI-GAME 8A: ✨ Pattern Flash Memory (Musical Simon Sequence + Reverse Mode)
// ============================================================================

struct PatternFlashMemoryView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var round = 1
    private let totalRounds = 4
    @State private var sequence: [Int] = []
    @State private var userInput: [Int] = []
    @State private var litPad: Int?
    @State private var isPlayingBack = false
    @State private var roundsCorrect = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var statusText = "Tap Watch Pattern to begin!"
    @State private var hasStartedRound = false

    private var reverseMode: Bool {
        difficulty == .hard && (ageGroup == .pioneer1011 || ageGroup == .champion1013)
    }

    private let pads: [(color: Color, emoji: String, label: String)] = [
        (.red, "🔴", "Ruby"),
        (.blue, "🔵", "Sapphire"),
        (.green, "🟢", "Emerald"),
        (.orange, "🟠", "Amber")
    ]

    private func startRound(_ r: Int) {
        let len = (difficulty == .easy ? 2 : 3) + r
        sequence = (0..<len).map { _ in Int.random(in: 0..<pads.count) }
        userInput = []
        hasStartedRound = true
        playSequence()
    }

    private func playSequence() {
        guard !isPlayingBack else { return }
        isPlayingBack = true
        userInput = []
        statusText = "👀 Watch closely…"
        let seq = sequence
        Task {
            for pad in seq {
                try? await Task.sleep(nanoseconds: 250_000_000)
                await MainActor.run {
                    withAnimation(.easeInOut(duration: 0.12)) { litPad = pad }
                    feel.playCorrect(streak: pad + 1)
                }
                try? await Task.sleep(nanoseconds: 420_000_000)
                await MainActor.run {
                    withAnimation(.easeInOut(duration: 0.12)) { litPad = nil }
                }
            }
            await MainActor.run {
                isPlayingBack = false
                statusText = reverseMode
                    ? "🔄 REVERSE MODE: Tap the sequence BACKWARDS!"
                    : "👆 Your turn! Repeat the \(seq.count)-step pattern."
            }
        }
    }

    private func tapPad(_ idx: Int) {
        guard !isPlayingBack, hasStartedRound else { return }
        let expectedSeq = reverseMode ? Array(sequence.reversed()) : sequence
        let stepPos = userInput.count
        guard stepPos < expectedSeq.count else { return }

        withAnimation(.easeInOut(duration: 0.1)) { litPad = idx }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.18) {
            if litPad == idx { litPad = nil }
        }

        if idx == expectedSeq[stepPos] {
            feel.playCorrect(streak: stepPos + 1)
            userInput.append(idx)
            if userInput.count == expectedSeq.count {
                roundsCorrect += 1
                streak += 1
                bestStreak = max(bestStreak, streak)
                statusText = "🎉 Awesome memory! Round \(round) cleared!"
                if round < totalRounds {
                    round += 1
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.85) {
                        startRound(round)
                    }
                } else {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.7) {
                        onComplete(InteractiveMiniGameOutcome(roundsTotal: totalRounds, roundsCorrect: roundsCorrect, bestStreak: bestStreak))
                    }
                }
            }
        } else {
            streak = 0
            feel.playWrong()
            statusText = "❌ Oops! Wrong pad — moving to next round…"
            if round < totalRounds {
                round += 1
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) {
                    startRound(round)
                }
            } else {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) {
                    onComplete(InteractiveMiniGameOutcome(roundsTotal: totalRounds, roundsCorrect: roundsCorrect, bestStreak: bestStreak))
                }
            }
        }
    }

    var body: some View {
        VStack(spacing: 18) {
            HStack {
                Text("Round \(round) of \(totalRounds)")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.pink)
                Spacer()
                if reverseMode {
                    Text("🔄 REVERSE MODE")
                        .font(.caption2.weight(.black))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Color.purple.opacity(0.18))
                        .foregroundStyle(.purple)
                        .clipShape(Capsule())
                }
            }

            Text(statusText)
                .font(.headline.weight(.bold))
                .multilineTextAlignment(.center)
                .padding(14)
                .frame(maxWidth: .infinity)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 16))

            LazyVGrid(columns: [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)], spacing: 14) {
                ForEach(0..<pads.count, id: \.self) { idx in
                    let isLit = (litPad == idx)
                    Button {
                        tapPad(idx)
                    } label: {
                        VStack(spacing: 6) {
                            Text(pads[idx].emoji)
                                .font(.system(size: 40))
                            Text(pads[idx].label)
                                .font(.caption.weight(.heavy))
                                .foregroundStyle(.white)
                        }
                        .frame(maxWidth: .infinity, minHeight: 118)
                        .background(pads[idx].color.opacity(isLit ? 1.0 : 0.58))
                        .overlay(
                            RoundedRectangle(cornerRadius: 22)
                                .stroke(isLit ? Color.white : Color.clear, lineWidth: 5)
                        )
                        .scaleEffect(isLit ? 1.05 : 1.0)
                        .clipShape(RoundedRectangle(cornerRadius: 22))
                        .shadow(color: pads[idx].color.opacity(isLit ? 0.6 : 0.2), radius: isLit ? 14 : 5, y: 3)
                    }
                    .buttonStyle(.plain)
                    .disabled(isPlayingBack)
                }
            }

            HStack(spacing: 10) {
                if !hasStartedRound {
                    Button {
                        startRound(1)
                    } label: {
                        Text("✨ Watch Pattern")
                            .font(.headline.weight(.bold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(LinearGradient(colors: [.pink, .purple], startPoint: .leading, endPoint: .trailing))
                            .clipShape(RoundedRectangle(cornerRadius: 16))
                    }
                    .buttonStyle(.plain)
                } else {
                    Button("🔁 Replay Pattern") {
                        playSequence()
                    }
                    .buttonStyle(.bordered)
                    .disabled(isPlayingBack)
                }
            }
        }
    }
}

// ============================================================================
// MINI-GAME 8B: 🧩 4×4 Visual Mini Sudoku (Live Row / Col / Box Clash Check)
// ============================================================================

struct MiniSudoku4x4View: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var solution: [[Int]] = []
    @State private var board: [[Int]] = []
    @State private var fixedMask: [[Bool]] = []
    @State private var selectedCell: (r: Int, c: Int)?
    @State private var useSymbols = true
    @State private var hintsUsed = 0
    @State private var statusText = "Fill every row, column & 2×2 box with all 4 symbols — no repeats!"

    private let symbols = ["🌟", "🌙", "☀️", "🪐"]

    private func displayToken(_ val: Int) -> String {
        guard val >= 1 && val <= 4 else { return "" }
        return useSymbols ? symbols[val - 1] : "\(val)"
    }

    private func generateBoard() {
        // Valid 4x4 Sudoku base + random symbol permutation + band/row swaps
        let perm = [1, 2, 3, 4].shuffled()
        var grid = [
            [perm[0], perm[1], perm[2], perm[3]],
            [perm[2], perm[3], perm[0], perm[1]],
            [perm[1], perm[0], perm[3], perm[2]],
            [perm[3], perm[2], perm[1], perm[0]]
        ]
        if Bool.random() { grid.swapAt(0, 1) }
        if Bool.random() { grid.swapAt(2, 3) }
        solution = grid

        let blanksCount = difficulty == .easy ? 5 : (difficulty == .medium ? 7 : 9)
        var mask = Array(repeating: Array(repeating: true, count: 4), count: 4)
        var current = grid
        var positions: [(Int, Int)] = []
        for r in 0..<4 { for c in 0..<4 { positions.append((r, c)) } }
        for (r, c) in positions.shuffled().prefix(blanksCount) {
            mask[r][c] = false
            current[r][c] = 0
        }
        fixedMask = mask
        board = current
        selectedCell = positions.first { !mask[$0.0][$0.1] }
    }

    private func hasConflict(r: Int, c: Int) -> Bool {
        guard !board.isEmpty else { return false }
        let val = board[r][c]
        if val == 0 { return false }
        for i in 0..<4 {
            if i != c && board[r][i] == val { return true }
            if i != r && board[i][c] == val { return true }
        }
        let br = (r / 2) * 2
        let bc = (c / 2) * 2
        for rr in br..<(br + 2) {
            for cc in bc..<(bc + 2) {
                if (rr != r || cc != c) && board[rr][cc] == val { return true }
            }
        }
        return false
    }

    private func placeValue(_ val: Int) {
        guard let sel = selectedCell, !fixedMask[sel.r][sel.c] else { return }
        feel.playTap()
        board[sel.r][sel.c] = val
        if hasConflict(r: sel.r, c: sel.c) {
            feel.playWrong()
            statusText = "⚠️ Watch out! That symbol already appears in the same row, column, or 2×2 box."
        } else {
            statusText = "Looking great! Keep going!"
            checkSolved()
        }
    }

    private func checkSolved() {
        for r in 0..<4 {
            for c in 0..<4 {
                if board[r][c] == 0 || hasConflict(r: r, c: c) { return }
            }
        }
        feel.playVictory(passed: true)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
            let totalBlanks = fixedMask.flatMap { $0 }.filter { !$0 }.count
            onComplete(InteractiveMiniGameOutcome(roundsTotal: max(1, totalBlanks), roundsCorrect: max(1, totalBlanks), bestStreak: 4))
        }
    }

    private func fillHint() {
        guard !board.isEmpty else { return }
        for r in 0..<4 {
            for c in 0..<4 {
                if !fixedMask[r][c] && board[r][c] != solution[r][c] {
                    hintsUsed += 1
                    feel.playCorrect(streak: 1)
                    board[r][c] = solution[r][c]
                    selectedCell = (r, c)
                    statusText = "💡 Filled one tricky cell for you!"
                    checkSolved()
                    return
                }
            }
        }
    }

    var body: some View {
        VStack(spacing: 14) {
            HStack {
                Text("4×4 Mini Sudoku")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(.teal)
                Spacer()
                Button(useSymbols ? "Switch to 1-4" : "Switch to 🌟🌙☀️🪐") {
                    feel.playTap()
                    useSymbols.toggle()
                }
                .font(.caption.weight(.bold))
                .buttonStyle(.bordered)
            }

            Text(statusText)
                .font(.caption.weight(.bold))
                .multilineTextAlignment(.center)
                .foregroundStyle(.secondary)

            if board.count == 4 {
                VStack(spacing: 6) {
                    ForEach(0..<4, id: \.self) { r in
                        HStack(spacing: 6) {
                            ForEach(0..<4, id: \.self) { c in
                                let isFixed = fixedMask[r][c]
                                let isSel = selectedCell?.r == r && selectedCell?.c == c
                                let conflict = hasConflict(r: r, c: c)
                                Button {
                                    if !isFixed {
                                        feel.playTap()
                                        selectedCell = (r, c)
                                    }
                                } label: {
                                    Text(displayToken(board[r][c]))
                                        .font(.title2.weight(.black))
                                        .foregroundStyle(conflict ? .red : (isFixed ? .primary : .indigo))
                                        .frame(maxWidth: .infinity, minHeight: 62)
                                        .background(
                                            conflict ? Color.red.opacity(0.16)
                                                : (isSel ? Color.indigo.opacity(0.20)
                                                    : (isFixed ? Color(.secondarySystemBackground) : Color(.systemBackground)))
                                        )
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 12)
                                                .stroke(conflict ? Color.red : (isSel ? Color.indigo : Color.teal.opacity(0.3)), lineWidth: isSel || conflict ? 3 : 1)
                                        )
                                        .clipShape(RoundedRectangle(cornerRadius: 12))
                                }
                                .buttonStyle(.plain)
                                .padding(.trailing, c == 1 ? 6 : 0)
                            }
                        }
                        .padding(.bottom, r == 1 ? 6 : 0)
                    }
                }
                .padding(10)
                .background(Color.teal.opacity(0.1))
                .clipShape(RoundedRectangle(cornerRadius: 18))

                // Value Picker Bar
                HStack(spacing: 10) {
                    ForEach(1...4, id: \.self) { val in
                        Button {
                            placeValue(val)
                        } label: {
                            Text(displayToken(val))
                                .font(.title.weight(.black))
                                .frame(maxWidth: .infinity, minHeight: 56)
                                .background(Color(.systemBackground))
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.indigo.opacity(0.4), lineWidth: 2))
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                        }
                        .buttonStyle(.plain)
                    }
                }

                HStack(spacing: 10) {
                    Button("Eraser") {
                        placeValue(0)
                    }
                    .buttonStyle(.bordered)

                    Button("💡 Hint") {
                        fillHint()
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.teal)
                }
            }
        }
        .onAppear {
            if board.isEmpty {
                generateBoard()
            }
        }
    }
}
#endif

