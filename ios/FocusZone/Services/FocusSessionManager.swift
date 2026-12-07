import FamilyControls
import Foundation

@MainActor
final class FocusSessionManager {
    let persistence: PersistenceService
    let blocker: any AppBlocking
    let notifications = NotificationService()
    private(set) var machine = FocusStateMachine()
    private(set) var protectionMessage: String?
    private(set) var errorMessage: String?

    init(persistence: PersistenceService, blocker: any AppBlocking) {
        self.persistence = persistence
        self.blocker = blocker
    }

    func recover(at now: Date) {
        if machine.phase == .idle {
            do {
                if let saved = try persistence.loadActive() {
                    let remoteEnd = blocker.requestedEnd(sessionID: saved.id).map { min($0, now) }
                    if machine.restore(saved, at: remoteEnd ?? now) {
                        if let remoteEnd, machine.phase.isActive { machine.cancel(at: remoteEnd) }
                        persistChange(previous: saved)
                    } else {
                        try persistence.removeActive()
                        errorMessage = "The saved session couldn’t be restored."
                    }
                }
            } catch {
                errorMessage = "The saved session couldn’t be read. You can start a new one."
            }
        } else if let id = machine.session?.id, machine.phase.isActive,
                  let ended = blocker.requestedEnd(sessionID: id) {
            mutate { $0.cancel(at: min(ended, now)) }
        }
        if machine.phase.isActive { mutate { $0.advance(to: now) } }
        let currentID = machine.phase.isActive ? machine.session?.id : nil
        blocker.reconcile(keeping: currentID, now: now)
        if let currentID, machine.session?.settings.mode == .strict {
            protectionMessage = blocker.hasActiveLease(sessionID: currentID, now: now)
                ? "Screen Time restrictions are active."
                : "This session is running without app restrictions."
        }
    }

    func mutate(_ transition: (inout FocusStateMachine) -> Void) {
        let previous = machine.session
        transition(&machine)
        if machine.session != previous { persistChange(previous: previous) }
    }

    func begin(evidence: PlacementEvidence, selection: FamilyActivitySelection, at date: Date) {
        let previous = machine.session
        guard machine.begin(evidence: evidence, at: date), let active = machine.session,
              let deadline = active.deadline else { return }
        do {
            try persistence.saveActive(active)
        } catch {
            // Don't arm hardware or shields unless the deadline can be recovered.
            machine = FocusStateMachine()
            if let previous {
                machine.configure(previous.settings, id: previous.id)
                machine.scan()
                machine.confirmPlacement(withoutAR: true)
            }
            errorMessage = "Focus Zone couldn’t save the session. Free some storage and try again."
            return
        }
        errorMessage = nil
        configureProtection(active, selection: selection, deadline: deadline)
        if active.settings.completionNotifications {
            Task { [weak self] in
                guard let self else { return }
                try? await self.notifications.schedule(sessionID: active.id, deadline: deadline)
                if self.machine.session?.id != active.id || !self.machine.phase.isActive {
                    self.notifications.cancel(sessionID: active.id)
                }
            }
        }
    }

    func dismissError() { errorMessage = nil }

    private func persistChange(previous: FocusSession?) {
        guard let session = machine.session else {
            protectionMessage = nil
            return
        }
        if let summary = session.summary {
            if session.settings.mode == .strict { blocker.clear(sessionID: session.id) }
            notifications.cancel(sessionID: session.id)
            protectionMessage = nil
            // Save the terminal outbox before writing history. A restart can retry by ID.
            do {
                try persistence.saveActive(session)
            } catch {
                try? persistence.removeActive()
                errorMessage = "The session ended, but its final state couldn’t be saved."
            }
            do {
                try persistence.record(summary)
                try persistence.removeActive()
                blocker.acknowledgeEnd(sessionID: session.id)
            } catch {
                errorMessage = "The session ended, but its history couldn’t be saved. Reopen Focus Zone to retry."
            }
        } else if session.phase.isActive, session != previous {
            do {
                try persistence.saveActive(session)
            } catch {
                errorMessage = "The session is still running, but its latest status couldn’t be saved."
            }
        }
    }

    private func configureProtection(_ session: FocusSession, selection: FamilyActivitySelection, deadline: Date) {
        let hasSelection = !selection.applicationTokens.isEmpty || !selection.categoryTokens.isEmpty
            || !selection.webDomainTokens.isEmpty
        let availability = ProtectionPolicy.availability(mode: session.settings.mode,
                                                         authorization: blocker.authorization,
                                                         hasSelection: hasSelection)
        switch availability {
        case .notRequested: protectionMessage = nil
        case .unavailable, .needsAuthorization:
            protectionMessage = "Screen Time access is unavailable. Focus will continue without app restrictions."
        case .noSelection:
            protectionMessage = "No restrictions were selected. Focus will continue without app restrictions."
        case .ready:
            do {
                try blocker.apply(selection, lease: ProtectionLease(sessionID: session.id, deadline: deadline))
                protectionMessage = "Screen Time restrictions are active."
            } catch {
                protectionMessage = "App restrictions couldn’t start. \(error.localizedDescription)"
            }
        }
    }
}
