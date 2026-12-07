import Foundation
import UserNotifications

@MainActor
final class NotificationService {
    private let center = UNUserNotificationCenter.current()

    func requestAuthorization() async throws -> Bool {
        try await center.requestAuthorization(options: [.alert, .sound])
    }

    func schedule(sessionID: UUID, deadline: Date) async throws {
        guard deadline > Date() else { return }
        let content = UNMutableNotificationContent()
        content.title = "Focus window ended"
        content.body = "Open Focus Zone to review your session."
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, deadline.timeIntervalSinceNow),
                                                        repeats: false)
        try await center.add(UNNotificationRequest(identifier: identifier(sessionID), content: content, trigger: trigger))
    }

    func cancel(sessionID: UUID) {
        center.removePendingNotificationRequests(withIdentifiers: [identifier(sessionID)])
    }

    private func identifier(_ id: UUID) -> String { "focus-zone.session.\(id.uuidString)" }
}
