import DeviceActivity
import Foundation

final class FocusActivityMonitor: DeviceActivityMonitor {
    override func intervalDidStart(for activity: DeviceActivityName) {
        super.intervalDidStart(for: activity)
        clearIfExpired(activity)
    }

    override func intervalWillEndWarning(for activity: DeviceActivityName) {
        super.intervalWillEndWarning(for: activity)
        clearIfExpired(activity)
    }

    override func intervalDidEnd(for activity: DeviceActivityName) {
        super.intervalDidEnd(for: activity)
        // The entire cleanup interval is after expiry. This also repairs a missing lease file.
        clearIfExpired(activity, fallbackAtIntervalEnd: true)
    }

    private func clearIfExpired(_ activity: DeviceActivityName, fallbackAtIntervalEnd: Bool = false) {
        guard let id = ProtectionLease.sessionID(for: activity.rawValue) else { return }
        ProtectionStore.clear(id, deadlineCheck: fallbackAtIntervalEnd ? nil : Date(),
                              allowMissing: fallbackAtIntervalEnd)
    }
}
