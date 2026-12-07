import DeviceActivity
import FamilyControls
import Foundation
import ManagedSettings

@MainActor
protocol AppBlocking: AnyObject {
    var authorization: ProtectionAuthorization { get }
    func requestAuthorization() async throws
    func apply(_ selection: FamilyActivitySelection, lease: ProtectionLease) throws
    func hasActiveLease(sessionID: UUID, now: Date) -> Bool
    func requestedEnd(sessionID: UUID) -> Date?
    func acknowledgeEnd(sessionID: UUID)
    func clear(sessionID: UUID)
    func reconcile(keeping sessionID: UUID?, now: Date)
}

@MainActor
final class AppBlockingService: AppBlocking {
    private let center = DeviceActivityCenter()

    var authorization: ProtectionAuthorization {
        #if targetEnvironment(simulator)
        return .unavailable
        #else
        switch AuthorizationCenter.shared.authorizationStatus {
        case .notDetermined: return .notDetermined
        case .denied: return .denied
        case .approved: return .approved
        @unknown default: return .unavailable
        }
        #endif
    }

    func requestAuthorization() async throws {
        guard authorization != .unavailable else { throw BlockingError.unavailable }
        try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
    }

    func apply(_ selection: FamilyActivitySelection, lease: ProtectionLease) throws {
        guard authorization == .approved else { throw BlockingError.unavailable }
        guard !selection.applicationTokens.isEmpty || !selection.categoryTokens.isEmpty
                || !selection.webDomainTokens.isEmpty else {
            throw BlockingError.emptySelection
        }
        guard ProtectionStore.directory != nil else { throw BlockingError.missingAppGroup }
        guard !lease.isExpired(at: Date()) else { throw BlockingError.expired }

        let name = DeviceActivityName(lease.activityName)
        do {
            try ProtectionStore.stage(lease)
            let interval = lease.monitorInterval
            let schedule = DeviceActivitySchedule(
                intervalStart: clockComponents(for: interval.start), intervalEnd: clockComponents(for: interval.end),
                repeats: false, warningTime: DateComponents(minute: 15, second: 55)
            )
            try center.startMonitoring(name, during: schedule)
            guard !lease.isExpired(at: Date()) else { throw BlockingError.expired }
            try ProtectionStore.apply(lease) { store in
                store.shield.applications = selection.applicationTokens.isEmpty ? nil : selection.applicationTokens
                store.shield.applicationCategories = selection.categoryTokens.isEmpty
                    ? nil : .specific(selection.categoryTokens)
                store.shield.webDomains = selection.webDomainTokens.isEmpty ? nil : selection.webDomainTokens
            }
        } catch {
            clear(sessionID: lease.sessionID)
            throw error
        }
    }

    func hasActiveLease(sessionID: UUID, now: Date) -> Bool {
        authorization == .approved && ProtectionStore.isApplied(sessionID, now: now)
    }

    func requestedEnd(sessionID: UUID) -> Date? { ProtectionStore.endRequest(sessionID) }

    func acknowledgeEnd(sessionID: UUID) { ProtectionStore.removeEndRequest(sessionID) }

    func clear(sessionID: UUID) {
        #if !targetEnvironment(simulator)
        let name = ProtectionLease.activityPrefix + sessionID.uuidString
        ProtectionStore.clear(sessionID, allowMissing: true)
        center.stopMonitoring([DeviceActivityName(name)])
        #endif
    }

    func reconcile(keeping sessionID: UUID?, now: Date) {
        #if !targetEnvironment(simulator)
        let scheduledIDs = center.activities.compactMap { ProtectionLease.sessionID(for: $0.rawValue) }
        let recordedIDs = ProtectionStore.lease().map { [$0.sessionID] } ?? []
        for id in Set(recordedIDs + scheduledIDs) {
            if id != sessionID || !hasActiveLease(sessionID: id, now: now) {
                clear(sessionID: id)
            }
        }
        #endif
    }

    private func clockComponents(for date: Date) -> DateComponents {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0) ?? .current
        var result = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: date)
        result.calendar = calendar
        result.timeZone = calendar.timeZone
        return result
    }
}

enum BlockingError: LocalizedError {
    case unavailable, emptySelection, missingAppGroup, expired

    var errorDescription: String? {
        switch self {
        case .unavailable: "Screen Time access is unavailable or hasn't been granted."
        case .emptySelection: "Choose an app or category before turning on restrictions."
        case .missingAppGroup: "App restrictions aren't available with this build's signing configuration."
        case .expired: "The focus deadline was reached before app restrictions could start."
        }
    }
}
