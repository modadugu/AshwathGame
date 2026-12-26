import SwiftUI

#if canImport(SkillQuestShared)
import SkillQuestShared

// ============================================================================
// MINI-GAME 1: ⏰ Clocky's Time Finder (Interactive Analog Clock)
// ============================================================================

private struct ClockPuzzle: Identifiable {
    let id = UUID()
    let prompt: String
    let targetHour: Int   // 1...12
    let targetMinute: Int // 0...59
    let startHour: Int
    let startMinute: Int
    let hintText: String
}

struct ClockyTimeFinderView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var puzzles: [ClockPuzzle] = []
    @State private var roundIndex = 0
    @State private var currentHour = 12
    @State private var currentMinute = 0
    @State private var roundsCorrect = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var showHint = false
    @State private var feedbackText: String?
    @State private var feedbackPositive = false
    @State private var roundLocked = false

    private func generatePuzzles() -> [ClockPuzzle] {
        var list: [ClockPuzzle] = []
        let minuteStep: Int
        switch (ageGroup, difficulty) {
        case (.builder67, .easy): minuteStep = 15
        case (.builder67, _): minuteStep = 5
        case (_, .easy): minuteStep = 15
        case (_, .medium): minuteStep = 5
        default: minuteStep = 5
        }

        for _ in 0..<4 {
            let baseH = Int.random(in: 1...12)
            let baseM = (Int.random(in: 0..<(60 / minuteStep))) * minuteStep

            if difficulty == .easy && (ageGroup == .builder67 || ageGroup == .adventurer79) {
                let formatted = String(format: "%d:%02d", baseH, baseM)
                list.append(ClockPuzzle(
                    prompt: "Set Clocky's hands to \(formatted)!",
                    targetHour: baseH,
                    targetMinute: baseM,
                    startHour: 12,
                    startMinute: 0,
                    hintText: "Short hand points near \(baseH); long hand points to minute \(baseM)."
                ))
            } else if difficulty == .hard && (ageGroup == .pioneer1011 || ageGroup == .champion1013) {
                let delta = [35, 45, 55, 75, 85, 95].randomElement()!
                let subtract = Bool.random()
                let totalStart = ((baseH % 12) * 60 + baseM)
                let totalTarget = ((totalStart + (subtract ? -delta : delta)) % 720 + 720) % 720
                let th = (totalTarget / 60 == 0) ? 12 : (totalTarget / 60)
                let tm = totalTarget % 60
                let startStr = String(format: "%d:%02d", baseH, baseM)
                let deltaDesc = delta >= 60 ? "\(delta / 60) hr \(delta % 60) min" : "\(delta) min"
                let prompt = subtract
                    ? "An adventure ends at \(startStr) after \(deltaDesc). Set Clocky to when it STARTED!"
                    : "The quest starts at \(startStr) and lasts \(deltaDesc). Set Clocky to when it ENDS!"
                list.append(ClockPuzzle(
                    prompt: prompt,
                    targetHour: th,
                    targetMinute: tm,
                    startHour: baseH,
                    startMinute: baseM,
                    hintText: subtract
                        ? "Start at \(startStr) and count backwards \(deltaDesc)."
                        : "Start at \(startStr) and count forward \(deltaDesc)."
                ))
            } else {
                let delta = [15, 20, 25, 30, 40, 45].randomElement()!
                let totalStart = (baseH % 12) * 60 + baseM
                let totalTarget = (totalStart + delta) % 720
                let th = (totalTarget / 60 == 0) ? 12 : (totalTarget / 60)
                let tm = totalTarget % 60
                let startStr = String(format: "%d:%02d", baseH, baseM)
                list.append(ClockPuzzle(
                    prompt: "Clocky starts at \(startStr). What time will it be in \(delta) minutes?",
                    targetHour: th,
                    targetMinute: tm,
                    startHour: baseH,
                    startMinute: baseM,
                    hintText: "Move the minute hand forward \(delta) minutes from \(startStr)."
                ))
            }
        }
        return list
    }

    private func loadRound(_ idx: Int) {
        guard idx < puzzles.count else { return }
        let p = puzzles[idx]
        currentHour = p.startHour
        currentMinute = p.startMinute
        showHint = false
        feedbackText = nil
        roundLocked = false
    }

    private func adjustMinutes(_ delta: Int) {
        guard !roundLocked else { return }
        feel.playTap()
        let curTotal = (currentHour % 12) * 60 + currentMinute
        let nextTotal = ((curTotal + delta) % 720 + 720) % 720
        currentHour = (nextTotal / 60 == 0) ? 12 : (nextTotal / 60)
        currentMinute = nextTotal % 60
    }

    private func updateMinuteByDrag(location: CGPoint, center: CGPoint) {
        guard !roundLocked else { return }
        let dx = location.x - center.x
        let dy = location.y - center.y
        var angle = atan2(dy, dx) + .pi / 2
        if angle < 0 { angle += 2 * .pi }
        let rawMin = Int(round((angle / (2 * .pi)) * 60.0)) % 60
        let snapped = (Int(round(Double(rawMin) / 5.0)) * 5) % 60
        if snapped != currentMinute {
            // Detect crossing 12 o'clock cleanly
            if currentMinute >= 45 && snapped <= 15 {
                currentHour = (currentHour % 12) + 1
            } else if currentMinute <= 15 && snapped >= 45 {
                currentHour = currentHour == 1 ? 12 : currentHour - 1
            }
            currentMinute = snapped
        }
    }

    private func checkAnswer() {
        guard roundIndex < puzzles.count, !roundLocked else { return }
        let p = puzzles[roundIndex]
        let isCorrect = (currentHour == p.targetHour && currentMinute == p.targetMinute)
        roundLocked = true
        if isCorrect {
            roundsCorrect += 1
            streak += 1
            bestStreak = max(bestStreak, streak)
            feel.playCorrect(streak: streak)
            feedbackPositive = true
            feedbackText = "Spot on! \(String(format: "%d:%02d", p.targetHour, p.targetMinute)) is exact! ⏰✨"
        } else {
            streak = 0
            feel.playWrong()
            feedbackPositive = false
            feedbackText = "Not quite — the target time was \(String(format: "%d:%02d", p.targetHour, p.targetMinute))."
        }
    }

    private func advance() {
        if roundIndex + 1 < puzzles.count {
            roundIndex += 1
            loadRound(roundIndex)
        } else {
            onComplete(InteractiveMiniGameOutcome(roundsTotal: puzzles.count, roundsCorrect: roundsCorrect, bestStreak: bestStreak))
        }
    }

    var body: some View {
        VStack(spacing: 16) {
            if roundIndex < puzzles.count {
                let p = puzzles[roundIndex]

                HStack {
                    Text("Round \(roundIndex + 1) of \(puzzles.count)")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(.indigo)
                    Spacer()
                    if streak >= 2 {
                        Text("🔥 \(streak)× Streak")
                            .font(.caption.weight(.black))
                            .foregroundStyle(.orange)
                    }
                }

                VStack(spacing: 8) {
                    Text(p.prompt)
                        .font(.title3.weight(.heavy))
                        .multilineTextAlignment(.center)
                    if showHint {
                        Text("💡 \(p.hintText)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.orange)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(Color.orange.opacity(0.12))
                            .clipShape(Capsule())
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 20))
                .shadow(color: .black.opacity(0.06), radius: 6, y: 3)

                // Interactive Analog Clock Face
                GeometryReader { geo in
                    let size = min(geo.size.width, 250)
                    let center = CGPoint(x: geo.size.width / 2, y: size / 2)
                    ZStack {
                        Circle()
                            .fill(
                                RadialGradient(colors: [.white, Color(red: 0.93, green: 0.96, blue: 1.0)], center: .center, startRadius: 10, endRadius: size / 2)
                            )
                            .overlay(
                                Circle().stroke(
                                    LinearGradient(colors: [.blue, .cyan], startPoint: .topLeading, endPoint: .bottomTrailing),
                                    lineWidth: 8
                                )
                            )
                            .frame(width: size, height: size)
                            .shadow(color: .blue.opacity(0.18), radius: 10, y: 4)

                        // Hour ticks and numbers 1..12
                        ForEach(1...12, id: \.self) { num in
                            let angle = Double(num) * .pi / 6.0 - .pi / 2
                            let r = size * 0.37
                            Text("\(num)")
                                .font(.headline.weight(.heavy))
                                .foregroundStyle(.indigo)
                                .position(x: center.x + CGFloat(cos(angle)) * r, y: center.y + CGFloat(sin(angle)) * r)
                        }

                        // Minute tick marks
                        ForEach(0..<60, id: \.self) { tick in
                            let angle = Angle.degrees(Double(tick) * 6.0)
                            Rectangle()
                                .fill(tick % 5 == 0 ? Color.blue.opacity(0.6) : Color.gray.opacity(0.28))
                                .frame(width: tick % 5 == 0 ? 3 : 1.5, height: tick % 5 == 0 ? 10 : 5)
                                .offset(y: -size * 0.45)
                                .rotationEffect(angle)
                        }

                        // Hour hand (smoothly tracks minutes too)
                        let hourAngle = Double(currentHour % 12) * 30.0 + Double(currentMinute) * 0.5
                        RoundedRectangle(cornerRadius: 4)
                            .fill(Color.indigo)
                            .frame(width: 8, height: size * 0.25)
                            .offset(y: -size * 0.125)
                            .rotationEffect(.degrees(hourAngle))

                        // Minute hand
                        let minAngle = Double(currentMinute) * 6.0
                        RoundedRectangle(cornerRadius: 3)
                            .fill(Color.orange)
                            .frame(width: 5, height: size * 0.35)
                            .offset(y: -size * 0.175)
                            .rotationEffect(.degrees(minAngle))

                        // Clocky smiling center pin
                        Circle()
                            .fill(Color.blue)
                            .frame(width: 24, height: 24)
                            .overlay(Text("😊").font(.caption2))
                    }
                    .frame(maxWidth: .infinity, maxHeight: size)
                    .contentShape(Circle())
                    .gesture(
                        DragGesture(minimumDistance: 0)
                            .onChanged { value in
                                updateMinuteByDrag(location: value.location, center: center)
                            }
                    )
                }
                .frame(height: 256)

                // Digital readout + tactile controls
                Text(String(format: "%d:%02d", currentHour, currentMinute))
                    .font(.system(size: 34, weight: .black, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(.indigo)
                    .padding(.horizontal, 24)
                    .padding(.vertical, 8)
                    .background(Color.indigo.opacity(0.1))
                    .clipShape(Capsule())

                Text("Drag around the clock face or tap the buttons below:")
                    .font(.caption)
                    .foregroundStyle(.secondary)

                HStack(spacing: 8) {
                    clockStepButton("-1 hr") { adjustMinutes(-60) }
                    clockStepButton("-5 min") { adjustMinutes(-5) }
                    clockStepButton("+5 min") { adjustMinutes(5) }
                    clockStepButton("+1 hr") { adjustMinutes(60) }
                }

                if let fb = feedbackText {
                    Text(fb)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(feedbackPositive ? .green : .red)
                        .multilineTextAlignment(.center)
                        .padding(12)
                        .frame(maxWidth: .infinity)
                        .background((feedbackPositive ? Color.green : Color.red).opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                }

                HStack(spacing: 12) {
                    if !roundLocked {
                        Button("💡 Hint") {
                            feel.playTap()
                            showHint = true
                        }
                        .buttonStyle(.bordered)

                        Button {
                            checkAnswer()
                        } label: {
                            Text("Check Clock ⏰")
                                .font(.headline.weight(.bold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 52)
                                .background(LinearGradient(colors: [.blue, .cyan], startPoint: .leading, endPoint: .trailing))
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                        }
                        .buttonStyle(.plain)
                    } else {
                        Button {
                            advance()
                        } label: {
                            Text(roundIndex + 1 < puzzles.count ? "Next Clock ➡️" : "Finish & Claim Tokens 🏆")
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

    private func clockStepButton(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.caption.weight(.heavy))
                .foregroundStyle(.indigo)
                .frame(maxWidth: .infinity, minHeight: 42)
                .background(Color(.systemBackground))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.indigo.opacity(0.35), lineWidth: 1.5))
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(.plain)
        .disabled(roundLocked)
    }
}

// ============================================================================
// MINI-GAME 2: 🤖 Path Coder Maze (Interactive Grid Navigator)
// ============================================================================

private enum GridMove: String, CaseIterable {
    case up = "⬆️"
    case down = "⬇️"
    case left = "⬅️"
    case right = "➡️"

    var dr: Int {
        switch self {
        case .up: return -1
        case .down: return 1
        case .left, .right: return 0
        }
    }
    var dc: Int {
        switch self {
        case .left: return -1
        case .right: return 1
        case .up, .down: return 0
        }
    }
}

private struct GridPos: Hashable {
    let r: Int
    let c: Int
}

private struct MazeLevel {
    let size: Int
    let start: GridPos
    let goal: GridPos
    let obstacles: Set<GridPos>
    let optimalPath: [GridMove]
}

struct PathCoderMazeView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var levels: [MazeLevel] = []
    @State private var roundIndex = 0
    @State private var commands: [GridMove] = []
    @State private var robotPos = GridPos(r: 0, c: 0)
    @State private var isRunning = false
    @State private var roundWon = false
    @State private var roundsSolved = 0
    @State private var attemptsUsedThisRound = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var statusBanner: String?
    @State private var showHint = false

    private func bfsPath(size: Int, start: GridPos, goal: GridPos, obstacles: Set<GridPos>) -> [GridMove]? {
        var queue: [(GridPos, [GridMove])] = [(start, [])]
        var visited: Set<GridPos> = [start]
        while !queue.isEmpty {
            let (cur, path) = queue.removeFirst()
            if cur == goal { return path }
            for move in GridMove.allCases {
                let nxt = GridPos(r: cur.r + move.dr, c: cur.c + move.dc)
                if nxt.r >= 0, nxt.r < size, nxt.c >= 0, nxt.c < size,
                   !obstacles.contains(nxt), !visited.contains(nxt) {
                    visited.insert(nxt)
                    queue.append((nxt, path + [move]))
                }
            }
        }
        return nil
    }

    private func generateMazes() -> [MazeLevel] {
        let size = (difficulty == .easy) ? 4 : 5
        let obstacleCount = (difficulty == .easy) ? 3 : (difficulty == .medium ? 6 : 8)
        var result: [MazeLevel] = []
        for _ in 0..<3 {
            var built: MazeLevel?
            for _ in 0..<60 {
                let start = GridPos(r: size - 1, c: 0)
                let goal = GridPos(r: 0, c: size - 1)
                var obs: Set<GridPos> = []
                while obs.count < obstacleCount {
                    let candidate = GridPos(r: Int.random(in: 0..<size), c: Int.random(in: 0..<size))
                    if candidate != start && candidate != goal {
                        obs.insert(candidate)
                    }
                }
                if let path = bfsPath(size: size, start: start, goal: goal, obstacles: obs), path.count >= size {
                    built = MazeLevel(size: size, start: start, goal: goal, obstacles: obs, optimalPath: path)
                    break
                }
            }
            if let m = built {
                result.append(m)
            } else {
                let start = GridPos(r: 3, c: 0)
                let goal = GridPos(r: 0, c: 3)
                let obs: Set<GridPos> = [GridPos(r: 2, c: 0), GridPos(r: 1, c: 2)]
                let path = bfsPath(size: 4, start: start, goal: goal, obstacles: obs) ?? [.right, .right, .right, .up, .up, .up]
                result.append(MazeLevel(size: 4, start: start, goal: goal, obstacles: obs, optimalPath: path))
            }
        }
        return result
    }

    private func loadRound(_ idx: Int) {
        guard idx < levels.count else { return }
        robotPos = levels[idx].start
        commands = []
        isRunning = false
        roundWon = false
        attemptsUsedThisRound = 0
        statusBanner = nil
        showHint = false
    }

    private func runProgram() {
        guard roundIndex < levels.count, !isRunning, !commands.isEmpty else { return }
        let lvl = levels[roundIndex]
        isRunning = true
        statusBanner = "Running your code…"
        robotPos = lvl.start
        let program = commands

        Task {
            var pos = lvl.start
            var crashed = false
            for step in program {
                try? await Task.sleep(nanoseconds: 280_000_000)
                let nxt = GridPos(r: pos.r + step.dr, c: pos.c + step.dc)
                if nxt.r < 0 || nxt.r >= lvl.size || nxt.c < 0 || nxt.c >= lvl.size || lvl.obstacles.contains(nxt) {
                    crashed = true
                    await MainActor.run {
                        feel.playWrong()
                        attemptsUsedThisRound += 1
                        streak = 0
                        statusBanner = "💥 Oops! Clocky bumped into a wall/rock! Edit your blocks and try again."
                        isRunning = false
                    }
                    break
                }
                pos = nxt
                await MainActor.run {
                    withAnimation(.spring(response: 0.25)) {
                        robotPos = pos
                    }
                    feel.playTap()
                }
                if pos == lvl.goal {
                    break
                }
            }
            if !crashed {
                await MainActor.run {
                    isRunning = false
                    if pos == lvl.goal {
                        roundWon = true
                        roundsSolved += 1
                        streak += 1
                        bestStreak = max(bestStreak, streak)
                        feel.playCorrect(streak: streak)
                        statusBanner = "🏆 Treasure reached in \(program.count) steps! Awesome coding!"
                    } else {
                        attemptsUsedThisRound += 1
                        streak = 0
                        feel.playWrong()
                        statusBanner = "Almost! Clocky stopped before the 🏆 — add more steps and run again."
                    }
                }
            }
        }
    }

    var body: some View {
        VStack(spacing: 14) {
            if roundIndex < levels.count {
                let lvl = levels[roundIndex]

                HStack {
                    Text("Maze \(roundIndex + 1) of \(levels.count)")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(.purple)
                    Spacer()
                    Text("Shortest path: \(lvl.optimalPath.count) steps")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.secondary)
                }

                // Visual Grid
                VStack(spacing: 6) {
                    ForEach(0..<lvl.size, id: \.self) { r in
                        HStack(spacing: 6) {
                            ForEach(0..<lvl.size, id: \.self) { c in
                                let pos = GridPos(r: r, c: c)
                                ZStack {
                                    RoundedRectangle(cornerRadius: 12)
                                        .fill(
                                            lvl.obstacles.contains(pos)
                                                ? Color.gray.opacity(0.32)
                                                : (pos == lvl.goal ? Color.yellow.opacity(0.28) : Color(.systemBackground))
                                        )
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 12)
                                                .stroke(pos == robotPos ? Color.purple : Color.purple.opacity(0.18), lineWidth: pos == robotPos ? 3 : 1)
                                        )
                                    if pos == robotPos {
                                        Text("🤖").font(.title)
                                    } else if pos == lvl.goal {
                                        Text("🏆").font(.title2)
                                    } else if lvl.obstacles.contains(pos) {
                                        Text("🪨").font(.title2)
                                    }
                                }
                                .frame(height: lvl.size == 4 ? 64 : 54)
                            }
                        }
                    }
                }
                .padding(10)
                .background(Color.purple.opacity(0.08))
                .clipShape(RoundedRectangle(cornerRadius: 18))

                // Program Queue
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text("Your Code Blocks (\(commands.count)):")
                            .font(.caption.weight(.heavy))
                            .foregroundStyle(.secondary)
                        Spacer()
                        if !commands.isEmpty && !isRunning && !roundWon {
                            Button("Clear") {
                                feel.playTap()
                                commands = []
                                robotPos = lvl.start
                                statusBanner = nil
                            }
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.red)
                        }
                    }
                    if commands.isEmpty {
                        Text("Tap the arrow blocks below to build Clocky's route to 🏆!")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(10)
                            .background(Color(.systemBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(Array(commands.enumerated()), id: \.offset) { idx, cmd in
                                    Button {
                                        guard !isRunning && !roundWon else { return }
                                        feel.playTap()
                                        commands.remove(at: idx)
                                    } label: {
                                        Text(cmd.rawValue)
                                            .font(.title3)
                                            .padding(8)
                                            .background(Color.purple.opacity(0.14))
                                            .clipShape(RoundedRectangle(cornerRadius: 10))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                }

                if showHint {
                    let preview = lvl.optimalPath.prefix(3).map(\.rawValue).joined(separator: " ")
                    Text("💡 Hint: First 3 moves can be \(preview)")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.orange)
                }

                // Arrow Palette
                HStack(spacing: 10) {
                    ForEach(GridMove.allCases, id: \.self) { move in
                        Button {
                            guard !isRunning && !roundWon && commands.count < 16 else { return }
                            feel.playTap()
                            commands.append(move)
                        } label: {
                            Text(move.rawValue)
                                .font(.title2)
                                .frame(maxWidth: .infinity, minHeight: 50)
                                .background(Color(.systemBackground))
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.purple.opacity(0.4), lineWidth: 1.5))
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                        }
                        .buttonStyle(.plain)
                        .disabled(isRunning || roundWon)
                    }
                }

                if let msg = statusBanner {
                    Text(msg)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(roundWon ? .green : .orange)
                        .multilineTextAlignment(.center)
                }

                HStack(spacing: 10) {
                    if !roundWon {
                        Button("💡 Hint") {
                            feel.playTap()
                            showHint = true
                        }
                        .buttonStyle(.bordered)
                        .disabled(isRunning)

                        Button {
                            runProgram()
                        } label: {
                            Label(isRunning ? "Running…" : "▶ Run Code", systemImage: "play.fill")
                                .font(.headline.weight(.bold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 52)
                                .background(LinearGradient(colors: [.purple, .blue], startPoint: .leading, endPoint: .trailing))
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                        }
                        .buttonStyle(.plain)
                        .disabled(isRunning || commands.isEmpty)
                    } else {
                        Button {
                            if roundIndex + 1 < levels.count {
                                roundIndex += 1
                                loadRound(roundIndex)
                            } else {
                                onComplete(InteractiveMiniGameOutcome(roundsTotal: levels.count, roundsCorrect: roundsSolved, bestStreak: bestStreak))
                            }
                        } label: {
                            Text(roundIndex + 1 < levels.count ? "Next Maze ➡️" : "Finish & Claim Tokens 🏆")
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
            if levels.isEmpty {
                levels = generateMazes()
                loadRound(0)
            }
        }
    }
}

// ============================================================================
// MINI-GAME 3: 🔤 Letter-Tile Word Builder (Tactile Anagram / Spelling Tiles)
// ============================================================================

private struct WordPuzzleItem: Identifiable {
    let id = UUID()
    let word: String
    let clue: String
    let category: String
}

private struct LetterTileItem: Identifiable {
    let id = UUID()
    let char: String
}

struct LetterTileWordBuilderView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let audioEnabled: Bool
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    private let narrator = IosSpeechNarrator()

    @State private var puzzles: [WordPuzzleItem] = []
    @State private var roundIndex = 0
    @State private var bankTiles: [LetterTileItem] = []
    @State private var placedTiles: [LetterTileItem] = []
    @State private var roundsCorrect = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var roundLocked = false
    @State private var feedbackText: String?
    @State private var feedbackPositive = false

    private func wordBank() -> [WordPuzzleItem] {
        switch (ageGroup, difficulty) {
        case (.builder67, .easy):
            return [
                WordPuzzleItem(word: "PLANET", clue: "Earth and Mars are each a ____.", category: "Space"),
                WordPuzzleItem(word: "CLOCK", clue: "It tells you the hours and minutes.", category: "Time"),
                WordPuzzleItem(word: "RIVER", clue: "Flowing water that leads to the sea.", category: "Nature"),
                WordPuzzleItem(word: "BRIDGE", clue: "Helps cars and people cross over water.", category: "Places"),
                WordPuzzleItem(word: "TIGER", clue: "A big orange wild cat with black stripes.", category: "Animals"),
                WordPuzzleItem(word: "CLOUD", clue: "White fluffy shapes floating in the sky.", category: "Weather"),
                WordPuzzleItem(word: "APPLE", clue: "A crunchy red or green fruit.", category: "Food"),
                WordPuzzleItem(word: "MUSIC", clue: "Songs and melodies you listen to.", category: "Arts")
            ]
        case (.builder67, _), (.adventurer79, .easy):
            return [
                WordPuzzleItem(word: "COMPASS", clue: "A tool that always points North.", category: "Explorer"),
                WordPuzzleItem(word: "VOLCANO", clue: "A mountain that can erupt with lava.", category: "Earth"),
                WordPuzzleItem(word: "LIBRARY", clue: "A quiet place full of books to borrow.", category: "Places"),
                WordPuzzleItem(word: "DOLPHIN", clue: "A smart ocean mammal that leaps out of water.", category: "Ocean"),
                WordPuzzleItem(word: "PYRAMID", clue: "Giant ancient triangle-shaped monument in Egypt.", category: "History"),
                WordPuzzleItem(word: "JOURNEY", clue: "A long trip or adventure to a new place.", category: "Adventure"),
                WordPuzzleItem(word: "RAINBOW", clue: "Seven colorful arcs after rain and sunshine.", category: "Weather"),
                WordPuzzleItem(word: "LANTERN", clue: "A handheld light used when exploring dark caves.", category: "Explorer")
            ]
        case (.adventurer79, _), (.pioneer1011, .easy):
            return [
                WordPuzzleItem(word: "GRAVITY", clue: "The force that keeps planets orbiting the Sun.", category: "Science"),
                WordPuzzleItem(word: "FOSSILS", clue: "Ancient plant or dinosaur prints preserved in rock.", category: "Science"),
                WordPuzzleItem(word: "MYSTERY", clue: "A puzzle or secret waiting to be solved.", category: "Logic"),
                WordPuzzleItem(word: "FRACTION", clue: "A number like 3/4 showing part of a whole.", category: "Math"),
                WordPuzzleItem(word: "ECLIPSE", clue: "When the Moon blocks sunlight from reaching Earth.", category: "Space"),
                WordPuzzleItem(word: "HABITAT", clue: "The natural home where an animal or plant lives.", category: "Nature"),
                WordPuzzleItem(word: "TREASURE", clue: "Hidden gold, gems, or valuable discoveries.", category: "Quest"),
                WordPuzzleItem(word: "SYNONYM", clue: "A word with the same meaning as another word.", category: "Words")
            ]
        default:
            return [
                WordPuzzleItem(word: "MOLECULE", clue: "Two or more atoms bonded together chemically.", category: "Chemistry"),
                WordPuzzleItem(word: "STRATEGY", clue: "A careful plan to win a game or solve a challenge.", category: "Logic"),
                WordPuzzleItem(word: "METAPHOR", clue: "Comparing two things without using 'like' or 'as'.", category: "ELA"),
                WordPuzzleItem(word: "SPECTRUM", clue: "The full band of colors produced by splitting light.", category: "Physics"),
                WordPuzzleItem(word: "EQUATION", clue: "A math statement showing two expressions are equal.", category: "Algebra"),
                WordPuzzleItem(word: "ALGORITHM", clue: "Step-by-step instructions a computer follows.", category: "Coding"),
                WordPuzzleItem(word: "ECOSYSTEM", clue: "Living organisms interacting with their environment.", category: "Biology"),
                WordPuzzleItem(word: "DISCOVERY", clue: "Finding something new for the very first time.", category: "Explorer")
            ]
        }
    }

    private func loadRound(_ idx: Int) {
        guard idx < puzzles.count else { return }
        let target = puzzles[idx].word
        var chars = target.map { LetterTileItem(char: String($0)) }.shuffled()
        if chars.map(\.char).joined() == target && chars.count > 1 {
            chars.swapAt(0, chars.count - 1)
        }
        bankTiles = chars
        placedTiles = []
        roundLocked = false
        feedbackText = nil
    }

    private func placeTile(_ tile: LetterTileItem) {
        guard !roundLocked else { return }
        feel.playTap()
        bankTiles.removeAll { $0.id == tile.id }
        placedTiles.append(tile)
    }

    private func removePlacedTile(_ tile: LetterTileItem) {
        guard !roundLocked else { return }
        feel.playTap()
        placedTiles.removeAll { $0.id == tile.id }
        bankTiles.append(tile)
    }

    private func applyHint() {
        guard roundIndex < puzzles.count, !roundLocked else { return }
        feel.playTap()
        let targetChars = puzzles[roundIndex].word.map { String($0) }
        // Keep matching prefix, return mismatched suffix
        var keepCount = 0
        for i in 0..<min(placedTiles.count, targetChars.count) {
            if placedTiles[i].char == targetChars[i] {
                keepCount += 1
            } else {
                break
            }
        }
        while placedTiles.count > keepCount {
            let removed = placedTiles.removeLast()
            bankTiles.append(removed)
        }
        if keepCount < targetChars.count {
            let needed = targetChars[keepCount]
            if let match = bankTiles.first(where: { $0.char == needed }) {
                bankTiles.removeAll { $0.id == match.id }
                placedTiles.append(match)
            }
        }
    }

    private func checkWord() {
        guard roundIndex < puzzles.count, !roundLocked else { return }
        let target = puzzles[roundIndex].word
        let built = placedTiles.map(\.char).joined()
        roundLocked = true
        if built == target {
            roundsCorrect += 1
            streak += 1
            bestStreak = max(bestStreak, streak)
            feel.playCorrect(streak: streak)
            feedbackPositive = true
            feedbackText = "🎉 Awesome! You spelled \(target)!"
        } else {
            streak = 0
            feel.playWrong()
            feedbackPositive = false
            feedbackText = "You built \(built) — the word was \(target)."
        }
    }

    var body: some View {
        VStack(spacing: 16) {
            if roundIndex < puzzles.count {
                let p = puzzles[roundIndex]
                HStack {
                    Text("Word \(roundIndex + 1) of \(puzzles.count) · \(p.category)")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(.pink)
                    Spacer()
                    Button {
                        narrator.speak(p.clue, enabled: true)
                    } label: {
                        Label("Read Clue", systemImage: "speaker.wave.2.fill")
                            .font(.caption.weight(.bold))
                    }
                    .buttonStyle(.bordered)
                }

                VStack(spacing: 8) {
                    Text("Clue:")
                        .font(.caption.weight(.heavy))
                        .foregroundStyle(.secondary)
                    Text(p.clue)
                        .font(.title3.weight(.heavy))
                        .multilineTextAlignment(.center)
                }
                .padding(18)
                .frame(maxWidth: .infinity)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 20))
                .shadow(color: .black.opacity(0.06), radius: 6, y: 3)

                // Answer Slots
                let slotCount = p.word.count
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: min(slotCount, 9)), spacing: 8) {
                    ForEach(0..<slotCount, id: \.self) { idx in
                        if idx < placedTiles.count {
                            let tile = placedTiles[idx]
                            Button {
                                removePlacedTile(tile)
                            } label: {
                                Text(tile.char)
                                    .font(.title2.weight(.black))
                                    .foregroundStyle(.white)
                                    .frame(maxWidth: .infinity, minHeight: 50)
                                    .background(
                                        LinearGradient(colors: [.pink, .orange], startPoint: .topLeading, endPoint: .bottomTrailing)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                            }
                            .buttonStyle(.plain)
                        } else {
                            RoundedRectangle(cornerRadius: 12)
                                .strokeBorder(style: StrokeStyle(lineWidth: 2, dash: [5]))
                                .foregroundStyle(.pink.opacity(0.4))
                                .frame(minHeight: 50)
                        }
                    }
                }
                .padding(.vertical, 4)

                // Scrambled Letter Bank
                Text("Tap letters to build the word (tap placed letters to remove):")
                    .font(.caption)
                    .foregroundStyle(.secondary)

                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: min(max(bankTiles.count, 4), 6)), spacing: 10) {
                    ForEach(bankTiles) { tile in
                        Button {
                            placeTile(tile)
                        } label: {
                            Text(tile.char)
                                .font(.title2.weight(.black))
                                .foregroundStyle(.indigo)
                                .frame(maxWidth: .infinity, minHeight: 52)
                                .background(Color(.systemBackground))
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.indigo.opacity(0.35), lineWidth: 2))
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                                .shadow(color: .black.opacity(0.06), radius: 3, y: 2)
                        }
                        .buttonStyle(.plain)
                    }
                }

                if let fb = feedbackText {
                    Text(fb)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(feedbackPositive ? .green : .red)
                        .padding(12)
                        .frame(maxWidth: .infinity)
                        .background((feedbackPositive ? Color.green : Color.red).opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                }

                HStack(spacing: 12) {
                    if !roundLocked {
                        Button("💡 Place Next Letter") {
                            applyHint()
                        }
                        .buttonStyle(.bordered)

                        Button {
                            checkWord()
                        } label: {
                            Text("Check Word ✨")
                                .font(.headline.weight(.bold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity, minHeight: 52)
                                .background(LinearGradient(colors: [.pink, .orange], startPoint: .leading, endPoint: .trailing))
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                        }
                        .buttonStyle(.plain)
                        .disabled(placedTiles.count < p.word.count)
                    } else {
                        Button {
                            if roundIndex + 1 < puzzles.count {
                                roundIndex += 1
                                loadRound(roundIndex)
                            } else {
                                onComplete(InteractiveMiniGameOutcome(roundsTotal: puzzles.count, roundsCorrect: roundsCorrect, bestStreak: bestStreak))
                            }
                        } label: {
                            Text(roundIndex + 1 < puzzles.count ? "Next Word ➡️" : "Finish & Claim Tokens 🏆")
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
                puzzles = Array(wordBank().shuffled().prefix(4))
                loadRound(0)
            }
        }
    }
}

// ============================================================================
// MINI-GAME 4: 🃏 Flip & Match Pairs (3D Animated Memory Match)
// ============================================================================

private struct FlipCardItem: Identifiable {
    let id = UUID()
    let pairKey: String
    let label: String
    let isBackSideOfPair: Bool
    var isFaceUp = false
    var isMatched = false
}

struct FlipAndMatchPairsView: View {
    let ageGroup: AgeGroup
    let difficulty: Difficulty
    let onComplete: (InteractiveMiniGameOutcome) -> Void

    @ObservedObject private var feel = IosGameFeelEngine.shared
    @State private var cards: [FlipCardItem] = []
    @State private var firstPickedIndex: Int?
    @State private var lockBoard = false
    @State private var totalPairs = 6
    @State private var matchedPairs = 0
    @State private var moves = 0
    @State private var streak = 0
    @State private var bestStreak = 0
    @State private var hintUsed = false

    private func buildDeck() -> [FlipCardItem] {
        let pairPool: [(String, String)]
        switch (ageGroup, difficulty) {
        case (.builder67, _):
            pairPool = [
                ("☀️ Sun", "Star"), ("🧊 Ice", "Solid"), ("💧 Water", "Liquid"),
                ("💨 Steam", "Gas"), ("🐛 Caterpillar", "Butterfly"), ("🌱 Seed", "Plant"),
                ("6 + 7", "13"), ("9 + 8", "17"), ("🪐 Saturn", "Rings"), ("🔴 Mars", "Red Planet")
            ]
        case (.adventurer79, _):
            pairPool = [
                ("7 × 8", "56"), ("9 × 6", "54"), ("1/2", "50%"), ("1/4", "25%"),
                ("Mars", "Red Planet"), ("Evaporation", "Liquid → Gas"), ("Herbivore", "Plant Eater"),
                ("Ancient", "Very Old"), ("Photosynthesis", "Plant Food"), ("Compass", "Points North")
            ]
        default:
            pairPool = [
                ("H₂O", "Water"), ("CO₂", "Carbon Dioxide"), ("3/4", "0.75"), ("2⁵", "32"),
                ("Mitochondria", "Cell Power"), ("Gravity", "Orbital Pull"), ("12²", "144"),
                ("Prime", "17"), ("Velocity", "Speed + Dir"), ("Refraction", "Bending Light")
            ]
        }

        let count = difficulty == .hard ? 8 : 6
        totalPairs = count
        var built: [FlipCardItem] = []
        for (idx, pair) in pairPool.shuffled().prefix(count).enumerated() {
            let key = "pair-\(idx)"
            built.append(FlipCardItem(pairKey: key, label: pair.0, isBackSideOfPair: false))
            built.append(FlipCardItem(pairKey: key, label: pair.1, isBackSideOfPair: true))
        }
        return built.shuffled()
    }

    private func tapCard(at index: Int) {
        guard !lockBoard, !cards[index].isFaceUp, !cards[index].isMatched else { return }
        feel.playTap()
        withAnimation(.spring(response: 0.35, dampingFraction: 0.78)) {
            cards[index].isFaceUp = true
        }

        if let first = firstPickedIndex {
            moves += 1
            if cards[first].pairKey == cards[index].pairKey {
                // Match!
                streak += 1
                bestStreak = max(bestStreak, streak)
                feel.playCorrect(streak: streak)
                cards[first].isMatched = true
                cards[index].isMatched = true
                matchedPairs += 1
                firstPickedIndex = nil

                if matchedPairs == totalPairs {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) {
                        onComplete(InteractiveMiniGameOutcome(roundsTotal: totalPairs, roundsCorrect: totalPairs, bestStreak: bestStreak))
                    }
                }
            } else {
                streak = 0
                lockBoard = true
                feel.playWrong()
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
                    withAnimation(.spring(response: 0.35, dampingFraction: 0.8)) {
                        cards[first].isFaceUp = false
                        cards[index].isFaceUp = false
                    }
                    firstPickedIndex = nil
                    lockBoard = false
                }
            }
        } else {
            firstPickedIndex = index
        }
    }

    private func peekHintPair() {
        guard !lockBoard, !hintUsed else { return }
        guard let unmatchedKey = cards.first(where: { !$0.isMatched && !$0.isFaceUp })?.pairKey else { return }
        let matchingIndices = cards.indices.filter { cards[$0].pairKey == unmatchedKey }
        guard matchingIndices.count == 2 else { return }
        hintUsed = true
        lockBoard = true
        feel.playTap()
        withAnimation(.spring(response: 0.3)) {
            for idx in matchingIndices { cards[idx].isFaceUp = true }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.1) {
            withAnimation(.spring(response: 0.3)) {
                for idx in matchingIndices where !cards[idx].isMatched { cards[idx].isFaceUp = false }
            }
            lockBoard = false
        }
    }

    var body: some View {
        VStack(spacing: 14) {
            HStack {
                Text("Matched: \(matchedPairs)/\(totalPairs) pairs")
                    .font(.subheadline.weight(.heavy))
                    .foregroundStyle(.teal)
                Spacer()
                Text("Flips: \(moves)")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.secondary)
                Button("💡 Peek") {
                    peekHintPair()
                }
                .font(.caption.weight(.bold))
                .buttonStyle(.bordered)
                .disabled(hintUsed || lockBoard)
            }

            let cols = totalPairs == 8 ? 4 : 3
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: cols), spacing: 10) {
                ForEach(cards.indices, id: \.self) { idx in
                    let card = cards[idx]
                    let revealed = card.isFaceUp || card.isMatched
                    Button {
                        tapCard(at: idx)
                    } label: {
                        ZStack {
                            RoundedRectangle(cornerRadius: 16)
                                .fill(
                                    card.isMatched
                                        ? LinearGradient(colors: [.green, .teal], startPoint: .topLeading, endPoint: .bottomTrailing)
                                        : (revealed
                                            ? LinearGradient(colors: [.white, Color(red: 0.94, green: 0.98, blue: 1.0)], startPoint: .top, endPoint: .bottom)
                                            : LinearGradient(colors: [.teal, .blue], startPoint: .topLeading, endPoint: .bottomTrailing))
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: 16)
                                        .stroke(card.isMatched ? Color.green : (revealed ? Color.teal : Color.clear), lineWidth: 2.5)
                                )
                                .shadow(color: .black.opacity(0.08), radius: 5, y: 3)

                            if revealed {
                                Text(card.label)
                                    .font(.subheadline.weight(.heavy))
                                    .foregroundStyle(card.isMatched ? .white : .primary)
                                    .multilineTextAlignment(.center)
                                    .padding(6)
                            } else {
                                Text("🃏")
                                    .font(.title)
                            }
                        }
                        .frame(height: totalPairs == 8 ? 82 : 96)
                        .rotation3DEffect(.degrees(revealed ? 0 : 180), axis: (x: 0, y: 1, z: 0))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .onAppear {
            if cards.isEmpty {
                cards = buildDeck()
            }
        }
    }
}
#endif

