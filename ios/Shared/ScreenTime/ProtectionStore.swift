import Darwin
import Foundation
import ManagedSettings

enum ProtectionStore {
    private struct Registration: Codable {
        let lease: ProtectionLease
        var applied: Bool
    }

    static var directory: URL? {
        guard let group = Bundle.main.object(forInfoDictionaryKey: "FocusZoneAppGroup") as? String else { return nil }
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?
            .appendingPathComponent("FocusZoneProtection", isDirectory: true)
    }

    static func stage(_ lease: ProtectionLease) throws {
        try locked { directory in
            store().clearAllSettings()
            try write(Registration(lease: lease, applied: false), in: directory)
        }
    }

    static func apply(_ lease: ProtectionLease, settings: (ManagedSettingsStore) -> Void) throws {
        try locked { directory in
            guard var registration = read(in: directory), registration.lease == lease,
                  !lease.isExpired(at: Date()) else { throw CocoaError(.userCancelled) }
            settings(store())
            registration.applied = true
            do {
                try write(registration, in: directory)
            } catch {
                store().clearAllSettings()
                throw error
            }
        }
    }

    static func lease() -> ProtectionLease? {
        try? locked { read(in: $0)?.lease }
    }

    static func isApplied(_ id: UUID, now: Date) -> Bool {
        (try? locked { directory in
            guard let registration = read(in: directory), registration.lease.sessionID == id else { return false }
            return registration.applied && !registration.lease.isExpired(at: now)
        }) ?? false
    }

    static func clear(_ id: UUID, deadlineCheck: Date? = nil, allowMissing: Bool = false) {
        try? locked { directory in
            if let registration = read(in: directory) {
                guard registration.lease.sessionID == id else { return }
                if let deadlineCheck, !registration.lease.isExpired(at: deadlineCheck) { return }
            } else if !allowMissing {
                return
            }
            clearLocked(in: directory)
        }
    }

    static func endCurrentSession(at date: Date) -> UUID? {
        try? locked { directory in
            guard let registration = read(in: directory) else { return nil }
            let id = registration.lease.sessionID
            try? JSONEncoder().encode(date).write(to: endURL(id, in: directory),
                                                  options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            clearLocked(in: directory)
            return id
        }
    }

    static func endRequest(_ id: UUID) -> Date? {
        guard let directory, let data = try? Data(contentsOf: endURL(id, in: directory)) else { return nil }
        return try? JSONDecoder().decode(Date.self, from: data)
    }

    static func removeEndRequest(_ id: UUID) {
        if let directory { try? FileManager.default.removeItem(at: endURL(id, in: directory)) }
    }

    private static func locked<T>(_ action: (URL) throws -> T) throws -> T {
        guard let directory else { throw CocoaError(.fileNoSuchFile) }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let file = directory.appendingPathComponent(".lock")
        // O_EXLOCK takes an advisory flock(2) lock while opening, so every helper
        // process shares one serialized view of the registration file. Closing the
        // descriptor releases the lock, including when the process exits.
        let descriptor = Darwin.open(file.path, O_CREAT | O_RDWR | O_EXLOCK, 0o600)
        guard descriptor >= 0 else { throw CocoaError(.fileWriteUnknown) }
        defer { Darwin.close(descriptor) }
        return try action(directory)
    }

    private static func store() -> ManagedSettingsStore {
        ManagedSettingsStore(named: ManagedSettingsStore.Name("focus-zone.session"))
    }

    private static func registrationURL(in directory: URL) -> URL {
        directory.appendingPathComponent("lease.json")
    }

    private static func endURL(_ id: UUID, in directory: URL) -> URL {
        directory.appendingPathComponent("\(id.uuidString).end")
    }

    private static func read(in directory: URL) -> Registration? {
        guard let data = try? Data(contentsOf: registrationURL(in: directory)) else { return nil }
        return try? JSONDecoder().decode(Registration.self, from: data)
    }

    private static func write(_ registration: Registration, in directory: URL) throws {
        try JSONEncoder().encode(registration).write(to: registrationURL(in: directory),
                                                     options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    private static func clearLocked(in directory: URL) {
        store().clearAllSettings()
        try? FileManager.default.removeItem(at: registrationURL(in: directory))
    }
}
