import Foundation

enum ProtectionAuthorization: String {
    case unavailable, notDetermined, denied, approved
}

enum ProtectionAvailability: Equatable {
    case notRequested, unavailable, needsAuthorization, noSelection, ready
}

struct ProtectionLease: Codable, Equatable {
    let sessionID: UUID
    let deadline: Date

    static let activityPrefix = "focus-zone."

    var activityName: String { Self.activityPrefix + sessionID.uuidString }

    init(sessionID: UUID, deadline: Date) {
        self.sessionID = sessionID
        self.deadline = deadline
    }

    static func sessionID(for activity: String) -> UUID? {
        guard activity.hasPrefix(activityPrefix) else { return nil }
        return UUID(uuidString: String(activity.dropFirst(activityPrefix.count)))
    }

    func isExpired(at date: Date) -> Bool { date >= deadline }

    /// Begin the cleanup interval at expiry. Its length exceeds DeviceActivity's 15-minute minimum.
    var monitorInterval: DateInterval {
        let boundary = Date(timeIntervalSince1970: deadline.timeIntervalSince1970.rounded(.up))
        return DateInterval(start: boundary, duration: 16 * 60)
    }
}

enum ProtectionPolicy {
    static func availability(mode: FocusMode, authorization: ProtectionAuthorization,
                             hasSelection: Bool) -> ProtectionAvailability {
        guard mode == .strict else { return .notRequested }
        switch authorization {
        case .unavailable: return .unavailable
        case .notDetermined, .denied: return .needsAuthorization
        case .approved: return hasSelection ? .ready : .noSelection
        }
    }
}
