import Foundation
import SwiftData
import FamilyControls

@MainActor
final class PersistenceService {
    let container: ModelContainer
    private let directory: URL
    private let defaults: UserDefaults

    private var activeURL: URL { directory.appendingPathComponent("active-session.json") }

    init(inMemory: Bool = false) throws {
        let schema = Schema([SessionRecord.self])
        let configuration = ModelConfiguration("FocusZone", schema: schema, isStoredInMemoryOnly: inMemory,
                                               cloudKitDatabase: .none)
        container = try ModelContainer(for: schema, configurations: [configuration])
        container.mainContext.autosaveEnabled = false
        if inMemory {
            let id = UUID().uuidString
            directory = FileManager.default.temporaryDirectory.appendingPathComponent("focus-zone-\(id)",
                                                                                      isDirectory: true)
            defaults = UserDefaults(suiteName: "focus-zone-preview-\(id)") ?? .standard
        } else {
            directory = try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                                     appropriateFor: nil, create: true)
                .appendingPathComponent("FocusZone", isDirectory: true)
            defaults = .standard
        }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    func loadSettings() -> FocusSettings {
        decodePreference(FocusSettings.self, key: "focus.settings")?.validated() ?? FocusSettings()
    }

    func saveSettings(_ value: FocusSettings) {
        savePreference(value.validated(), key: "focus.settings")
    }

    func loadSelection() -> FamilyActivitySelection {
        decodePreference(FamilyActivitySelection.self, key: "focus.selection")
            ?? FamilyActivitySelection(includeEntireCategory: true)
    }

    func saveSelection(_ value: FamilyActivitySelection) {
        savePreference(value, key: "focus.selection")
    }

    func loadActive() throws -> FocusSession? {
        guard FileManager.default.fileExists(atPath: activeURL.path) else { return nil }
        return try JSONDecoder().decode(FocusSession.self, from: Data(contentsOf: activeURL))
    }

    func saveActive(_ session: FocusSession) throws {
        try JSONEncoder().encode(session).write(to: activeURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    func removeActive() throws {
        if FileManager.default.fileExists(atPath: activeURL.path) {
            try FileManager.default.removeItem(at: activeURL)
        }
    }

    func history() throws -> [SessionSummary] {
        let request = FetchDescriptor<SessionRecord>(sortBy: [SortDescriptor(\.startedAt, order: .reverse)])
        return try container.mainContext.fetch(request).map(\.summary)
    }

    func record(_ summary: SessionSummary) throws {
        let id = summary.id
        var request = FetchDescriptor<SessionRecord>(predicate: #Predicate { $0.id == id })
        request.fetchLimit = 1
        let context = container.mainContext
        if try context.fetch(request).isEmpty {
            context.insert(SessionRecord(summary))
            do {
                try context.save()
            } catch {
                context.rollback()
                throw error
            }
        }
    }

    private func decodePreference<T: Decodable>(_ type: T.Type, key: String) -> T? {
        guard let data = defaults.data(forKey: key) else { return nil }
        return try? JSONDecoder().decode(type, from: data)
    }

    private func savePreference<T: Encodable>(_ value: T, key: String) {
        if let data = try? JSONEncoder().encode(value) { defaults.set(data, forKey: key) }
    }
}
