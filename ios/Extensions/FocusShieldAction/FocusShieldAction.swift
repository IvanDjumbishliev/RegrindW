import DeviceActivity
import Foundation
import ManagedSettings

final class FocusShieldAction: ShieldActionDelegate {
    override func handle(action: ShieldAction, for application: ApplicationToken,
                         completionHandler: @escaping (ShieldActionResponse) -> Void) {
        respond(to: action, completionHandler: completionHandler)
    }

    override func handle(action: ShieldAction, for category: ActivityCategoryToken,
                         completionHandler: @escaping (ShieldActionResponse) -> Void) {
        respond(to: action, completionHandler: completionHandler)
    }

    override func handle(action: ShieldAction, for webDomain: WebDomainToken,
                         completionHandler: @escaping (ShieldActionResponse) -> Void) {
        respond(to: action, completionHandler: completionHandler)
    }

    private func respond(to action: ShieldAction, completionHandler: (ShieldActionResponse) -> Void) {
        if action == .secondaryButtonPressed, let id = ProtectionStore.endCurrentSession(at: Date()) {
            let name = ProtectionLease.activityPrefix + id.uuidString
            DeviceActivityCenter().stopMonitoring([DeviceActivityName(name)])
        }
        completionHandler(.close)
    }
}
