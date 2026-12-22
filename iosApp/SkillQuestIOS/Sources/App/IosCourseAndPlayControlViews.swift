import SwiftUI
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

    #if canImport(FamilyControls)
    @State private var activitySelection = FamilyActivitySelection()
    #endif

    public init(adapter: IosPlayControlAdapterProtocol = AppleScreenTimePlayControlAdapter()) {
        self.adapter = adapter
        _health = State(initialValue: adapter.currentHealth(activeChildId: nil))
    }

    public var body: some View {
        Form {
            Section("Screen Time Enforcement Status") {
                LabeledContent("Status", value: health.status.rawValue)
                LabeledContent("Hardware Verified", value: health.hardwareVerified ? "Yes" : "No (HW tests pending)")
                if !health.missingPermissions.isEmpty {
                    Text("Missing: \(health.missingPermissions.joined(separator: ", "))")
                        .font(.footnote)
                        .foregroundStyle(.red)
                }
                Button("Authorize FamilyControls (.child)") {
                    Task {
                        do {
                            try await adapter.requestChildAuthorization()
                            health = adapter.currentHealth(activeChildId: nil)
                            feedbackMessage = "Screen Time authorization updated."
                        } catch {
                            feedbackMessage = "Authorization failed: \(error.localizedDescription)"
                        }
                    }
                }
            }

            Section("Protected Apps & Web Domains") {
                Button("Select Apps via Apple FamilyActivityPicker") {
                    showingPicker = true
                }
                Button("Apply Lock-by-Default Shields Now") {
                    adapter.applyDefaultShields()
                    feedbackMessage = "Shields applied to selected opaque tokens."
                }
                Button("Emergency Lock (Revoke & Shield All)", role: .destructive) {
                    adapter.revokeAndRestoreAllShields()
                    feedbackMessage = "Emergency Lock executed."
                }
            }

            if let msg = feedbackMessage {
                Section("Status") {
                    Text(msg).font(.footnote)
                }
            }
        }
        .navigationTitle("PlayControl (iOS)")
        #if canImport(FamilyControls)
        .familyActivityPicker(isPresented: $showingPicker, selection: $activitySelection)
        .onChange(of: activitySelection) { newSelection in
            if let encoded = try? JSONEncoder().encode(newSelection),
               let defaults = UserDefaults(suiteName: IosAppGroupConstants.appGroupId) {
                defaults.set(encoded, forKey: IosAppGroupConstants.selectedTokensKey)
            }
        }
        #endif
    }
}
