import SwiftUI
import Combine
#if canImport(FamilyControls)
import FamilyControls
#endif

public struct IosCourseOverviewModel: Identifiable, Equatable {
    public let id: String
    public let title: String
    public let subjectName: String
    public let completedLessons: Int
    public let totalLessons: Int
    public let certificateCode: String?

    public init(
        id: String,
        title: String,
        subjectName: String,
        completedLessons: Int,
        totalLessons: Int,
        certificateCode: String?
    ) {
        self.id = id
        self.title = title
        self.subjectName = subjectName
        self.completedLessons = completedLessons
        self.totalLessons = totalLessons
        self.certificateCode = certificateCode
    }
}

public struct IosCoursesCatalogView: View {
    public let courses: [IosCourseOverviewModel]
    public let onSelectCourse: (IosCourseOverviewModel) -> Void

    public init(courses: [IosCourseOverviewModel], onSelectCourse: @escaping (IosCourseOverviewModel) -> Void) {
        self.courses = courses
        self.onSelectCourse = onSelectCourse
    }

    public var body: some View {
        List(courses) { course in
            VStack(alignment: .leading, spacing: 6) {
                Text(course.title)
                    .font(.headline)
                Text("\(course.subjectName) · \(course.completedLessons)/\(course.totalLessons) lessons")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                if let cert = course.certificateCode {
                    Text("Certificate: \(cert)")
                        .font(.caption.bold())
                        .foregroundStyle(.green)
                }
            }
            .contentShape(Rectangle())
            .onTapGesture { onSelectCourse(course) }
        }
        .navigationTitle("Self-Paced Courses")
    }
}

public struct IosParentPlayControlView: View {
    private let adapter: IosPlayControlAdapterProtocol
    @State private var health: IosEnforcementHealthSnapshot
    @State private var showingPicker = false
    @State private var feedbackMessage: String?
    @State private var summary: IosSelectionSummary
    @State private var shieldsCurrentlyApplied = false
    @State private var tempUnlockMinutesText = "15"
    @State private var tempUnlockStatus: IosTemporaryUnlockStatus

    private let countdownTicker = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    #if canImport(FamilyControls)
    @State private var activitySelection = FamilyActivitySelection()
    #endif

    public init(adapter: IosPlayControlAdapterProtocol = AppleScreenTimePlayControlAdapter.shared) {
        self.adapter = adapter
        _health = State(initialValue: adapter.currentHealth(activeChildId: nil))
        _summary = State(initialValue: adapter.selectionSummary())
        _tempUnlockStatus = State(initialValue: adapter.temporaryUnlockStatus())
    }

    private func formatCountdown(_ totalSeconds: Int) -> String {
        let mins = totalSeconds / 60
        let secs = totalSeconds % 60
        return String(format: "%02d:%02d", mins, secs)
    }

    private func parsedUnlockMinutes() -> Int? {
        guard let v = Int(tempUnlockMinutesText.trimmingCharacters(in: .whitespaces)), v >= 1, v <= 240 else {
            return nil
        }
        return v
    }

    private func reloadSelection() {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            let loaded = AppleScreenTimePlayControlAdapter.shared.loadSelection()
            activitySelection = loaded
            summary = IosSelectionSummary(
                apps: loaded.applicationTokens.count,
                categories: loaded.categoryTokens.count,
                domains: loaded.webDomainTokens.count
            )
        }
        #else
        summary = adapter.selectionSummary()
        #endif
        health = adapter.currentHealth(activeChildId: nil)
        tempUnlockStatus = adapter.temporaryUnlockStatus()
    }

    private func persistCurrentSelection() {
        #if canImport(FamilyControls)
        if #available(iOS 16.0, *) {
            AppleScreenTimePlayControlAdapter.shared.saveSelection(activitySelection)
            summary = IosSelectionSummary(
                apps: activitySelection.applicationTokens.count,
                categories: activitySelection.categoryTokens.count,
                domains: activitySelection.webDomainTokens.count
            )
        }
        #endif
    }

    public var body: some View {
        Form {
            Section("Screen Time Enforcement Status") {
                LabeledContent("Status", value: health.status.rawValue)
                LabeledContent("Hardware Verified", value: health.hardwareVerified ? "Yes (Physical Device)" : "No (Authorize on iPad/iPhone)")
                if !health.missingPermissions.isEmpty {
                    Text(health.missingPermissions.joined(separator: "\n"))
                        .font(.footnote)
                        .foregroundStyle(.orange)
                }

                Button {
                    Task {
                        do {
                            try await adapter.requestIndividualAuthorization()
                            health = adapter.currentHealth(activeChildId: nil)
                            feedbackMessage = "Screen Time authorized on this device! Status is now \(health.status.rawValue)."
                        } catch {
                            feedbackMessage = "Device authorization failed: \(error.localizedDescription)"
                        }
                    }
                } label: {
                    Label("Authorize Screen Time on This Device (Recommended)", systemImage: "checkmark.shield.fill")
                }
                .buttonStyle(.borderedProminent)
                .tint(.indigo)

                Button {
                    Task {
                        do {
                            try await adapter.requestChildAuthorization()
                            health = adapter.currentHealth(activeChildId: nil)
                            feedbackMessage = "Child iCloud Family Sharing Screen Time authorized! Status: \(health.status.rawValue)."
                        } catch {
                            feedbackMessage = "Child iCloud auth note: \(error.localizedDescription). Use 'Authorize Screen Time on This Device' if this iPad uses a parent/standard Apple ID."
                        }
                    }
                } label: {
                    Label("Authorize Child iCloud Account (.child)", systemImage: "person.2.badge.key.fill")
                }
            }

            Section("Protected Apps, Categories & Websites") {
                LabeledContent("Selected Apps", value: "\(summary.apps)")
                LabeledContent("Selected Categories", value: "\(summary.categories)")
                LabeledContent("Selected Websites", value: "\(summary.domains)")

                #if canImport(FamilyControls)
                if #available(iOS 16.0, *) {
                    if !activitySelection.applicationTokens.isEmpty {
                        ForEach(Array(activitySelection.applicationTokens), id: \.self) { token in
                            Label(token)
                        }
                    }
                    if !activitySelection.categoryTokens.isEmpty {
                        ForEach(Array(activitySelection.categoryTokens), id: \.self) { token in
                            Label(token)
                        }
                    }
                    if !activitySelection.webDomainTokens.isEmpty {
                        ForEach(Array(activitySelection.webDomainTokens), id: \.self) { token in
                            Label(token)
                        }
                    }
                }
                #endif

                Button {
                    showingPicker = true
                } label: {
                    Label("Select Apps via Apple FamilyActivityPicker", systemImage: "apps.ipad")
                }
                .buttonStyle(.bordered)

                Button {
                    #if canImport(FamilyControls)
                    if #available(iOS 16.0, *) {
                        AppleScreenTimePlayControlAdapter.shared.applyShields(for: activitySelection)
                        persistCurrentSelection()
                    } else {
                        adapter.applyDefaultShields()
                    }
                    #else
                    adapter.applyDefaultShields()
                    #endif
                    adapter.endTemporaryUnlockAndRelock()
                    tempUnlockStatus = adapter.temporaryUnlockStatus()
                    shieldsCurrentlyApplied = summary.totalCount > 0
                    if summary.totalCount == 0 {
                        feedbackMessage = "No apps, categories, or websites selected yet — tap 'Select Apps via Apple FamilyActivityPicker' first and tap Done."
                    } else {
                        feedbackMessage = "🔒 Lock shields applied to \(summary.apps) app(s), \(summary.categories) category(ies), and \(summary.domains) website(s)! Check your iPad Home Screen—those icons will now appear dimmed with an hourglass."
                    }
                } label: {
                    Label("Apply Lock-by-Default Shields Now", systemImage: "lock.shield.fill")
                }
                .buttonStyle(.borderedProminent)
                .tint(.orange)
                .disabled(health.status != .active)

                Button(role: .destructive) {
                    #if canImport(FamilyControls)
                    if #available(iOS 16.0, *) {
                        AppleScreenTimePlayControlAdapter.shared.saveSelection(activitySelection)
                    }
                    #endif
                    adapter.revokeAndRestoreAllShields()
                    tempUnlockStatus = adapter.temporaryUnlockStatus()
                    shieldsCurrentlyApplied = summary.totalCount > 0
                    feedbackMessage = "🚨 Emergency Lock executed — shielded \(summary.apps) app(s), \(summary.categories) category(ies), and \(summary.domains) site(s)."
                } label: {
                    Label("Emergency Lock (Revoke & Shield All)", systemImage: "exclamationmark.shield.fill")
                }
                .disabled(health.status != .active)
            }

            Section("Temporary Unlock Lift (Auto-Relock)") {
                if tempUnlockStatus.isActive {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Label("Apps Temporarily Unlocked", systemImage: "lock.open.fill")
                                .font(.headline)
                                .foregroundStyle(.green)
                            Spacer()
                            Text(formatCountdown(tempUnlockStatus.remainingSeconds))
                                .font(.title3.monospacedDigit().bold())
                                .foregroundStyle(.orange)
                        }
                        if let exp = tempUnlockStatus.expiresAt {
                            Text("Auto-locks at \(exp.formatted(date: .omitted, time: .shortened)) (\(tempUnlockStatus.durationMinutes) min lift).")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Button {
                            adapter.endTemporaryUnlockAndRelock()
                            tempUnlockStatus = adapter.temporaryUnlockStatus()
                            shieldsCurrentlyApplied = summary.totalCount > 0
                            feedbackMessage = "🔒 Temporary unlock ended early — all \(summary.totalCount) selected item(s) are locked again."
                        } label: {
                            Label("Lock Apps Now", systemImage: "lock.fill")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(.red)
                    }
                    .padding(.vertical, 4)
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("Lift lock temporarily and automatically re-lock when time ends:")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    HStack(spacing: 8) {
                        ForEach([10, 15, 30, 45, 60], id: \.self) { preset in
                            let selected = tempUnlockMinutesText == "\(preset)"
                            Button("\(preset)m") {
                                tempUnlockMinutesText = "\(preset)"
                            }
                            .font(.caption.weight(.bold))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(selected ? Color.indigo : Color(.secondarySystemBackground))
                            .foregroundStyle(selected ? .white : .primary)
                            .clipShape(Capsule())
                            .buttonStyle(.plain)
                        }
                    }

                    HStack {
                        Text("Unlock Duration (mins)")
                        Spacer()
                        TextField("15", text: $tempUnlockMinutesText)
                            .keyboardType(.numberPad)
                            .multilineTextAlignment(.trailing)
                            .frame(width: 72)
                            .textFieldStyle(.roundedBorder)
                    }

                    Button {
                        guard let mins = parsedUnlockMinutes() else {
                            feedbackMessage = "Enter a valid duration between 1 and 240 minutes."
                            return
                        }
                        #if canImport(FamilyControls)
                        if #available(iOS 16.0, *) {
                            persistCurrentSelection()
                        }
                        #endif
                        guard summary.totalCount > 0 else {
                            feedbackMessage = "Select apps or categories first via 'Select Apps via Apple FamilyActivityPicker' so PlayControl knows what to lock back when time ends."
                            return
                        }
                        do {
                            let status = try adapter.startTemporaryUnlock(durationMinutes: mins)
                            tempUnlockStatus = status
                            shieldsCurrentlyApplied = false
                            let relockTime = status.expiresAt?.formatted(date: .omitted, time: .shortened) ?? "when timer ends"
                            feedbackMessage = "🔓 Lock lifted for \(mins) minute(s)! Apps will automatically return to locked state at \(relockTime)."
                        } catch {
                            feedbackMessage = "Could not start temporary unlock: \(error.localizedDescription)"
                        }
                    } label: {
                        let minsLabel = parsedUnlockMinutes().map { "\($0) min" } ?? "…"
                        Label("Lift Lock for \(minsLabel) (Auto-Relock)", systemImage: "timer")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.green)
                    .disabled(health.status != .active || parsedUnlockMinutes() == nil)
                }
            }

            if let msg = feedbackMessage {
                Section("Result") {
                    Text(msg).font(.footnote)
                }
            }
        }
        .navigationTitle("PlayControl (iOS)")
        .onAppear {
            reloadSelection()
        }
        .onReceive(countdownTicker) { _ in
            if tempUnlockStatus.isActive {
                let updated = adapter.temporaryUnlockStatus()
                let wasActive = tempUnlockStatus.isActive
                tempUnlockStatus = updated
                if wasActive && !updated.isActive {
                    shieldsCurrentlyApplied = summary.totalCount > 0
                    feedbackMessage = "🔒 Temporary unlock period ended — all selected apps are back in locked state!"
                }
            }
        }
        #if canImport(FamilyControls)
        .familyActivityPicker(isPresented: $showingPicker, selection: $activitySelection)
        .onChange(of: activitySelection) { _ in
            persistCurrentSelection()
            if summary.totalCount > 0 {
                feedbackMessage = "Selected \(summary.apps) app(s), \(summary.categories) category(ies), and \(summary.domains) website(s). Tap 'Apply Lock-by-Default Shields Now' to lock them."
            }
        }
        .onChange(of: showingPicker) { isShowing in
            if !isShowing {
                persistCurrentSelection()
                if summary.totalCount > 0 {
                    feedbackMessage = "Saved \(summary.apps) app(s), \(summary.categories) category(ies), and \(summary.domains) website(s). Tap 'Apply Lock-by-Default Shields Now' to lock them."
                }
            }
        }
        #endif
    }
}
