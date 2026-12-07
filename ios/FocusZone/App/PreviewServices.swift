#if DEBUG
import FamilyControls
import Foundation

/// Used only by the explicit simulator preview and UI tests.
@MainActor
final class PreviewMotionService: MotionDetecting {
    private var callback: ((MotionReading) -> Void)?
    var isAvailable: Bool { true }

    func start(settings: FocusSettings, onReading: @escaping (MotionReading) -> Void,
               onFailure: @escaping () -> Void) {
        callback = onReading
    }

    func stop() { callback = nil }
    func send(_ reading: MotionReading) { callback?(reading) }
}

@MainActor
final class PreviewBlockingService: AppBlocking {
    var authorization: ProtectionAuthorization { .unavailable }
    func requestAuthorization() async throws { throw BlockingError.unavailable }
    func apply(_ selection: FamilyActivitySelection, lease: ProtectionLease) throws { throw BlockingError.unavailable }
    func hasActiveLease(sessionID: UUID, now: Date) -> Bool { false }
    func requestedEnd(sessionID: UUID) -> Date? { nil }
    func acknowledgeEnd(sessionID: UUID) {}
    func clear(sessionID: UUID) {}
    func reconcile(keeping sessionID: UUID?, now: Date) {}
}
#endif
