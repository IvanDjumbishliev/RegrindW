import Combine
import FamilyControls
import Foundation
import SwiftUI

@MainActor
final class FocusViewModel: ObservableObject {
    @Published var settings: FocusSettings {
        didSet { manager.persistence.saveSettings(settings) }
    }
    @Published var selection: FamilyActivitySelection {
        didSet { manager.persistence.saveSelection(selection) }
    }
    @Published private(set) var session: FocusSession?
    @Published private(set) var now = Date()
    @Published private(set) var records: [SessionSummary] = []
    @Published private(set) var authorization: ProtectionAuthorization = .unavailable
    @Published private(set) var protectionMessage: String?
    @Published private(set) var usesAR = true
    @Published private(set) var motionAvailable = false
    @Published private(set) var motionMonitoring = false
    @Published private(set) var placementHint: String?
    @Published var message: String?
    @Published var authorizing = false

    let ar = ARZoneService()
    let isDemo: Bool
    private let manager: FocusSessionManager
    private let motion: any MotionDetecting
    private let haptics = HapticService()
    private let statisticsService = StatisticsService()
    private var foreground = false
    private var motionRunning = false
    private var earliestInteraction = Date.distantFuture
    private var reportedError: String?

    init(persistence: PersistenceService, blocker: any AppBlocking, motion: any MotionDetecting, isDemo: Bool) {
        manager = FocusSessionManager(persistence: persistence, blocker: blocker)
        self.motion = motion
        self.isDemo = isDemo
        settings = persistence.loadSettings()
        selection = persistence.loadSelection()
        authorization = blocker.authorization
        motionAvailable = motion.isAvailable
        reloadHistory()
    }

    var phase: FocusPhase { session?.phase ?? .idle }
    var statistics: FocusStatistics { statisticsService.calculate(records, now: now) }
    var remaining: TimeInterval { session?.remaining(at: now) ?? settings.duration }

    var isSettingUp: Bool {
        switch phase {
        case .configuring, .scanningSurface, .zonePlaced, .awaitingPhonePlacement: true
        default: false
        }
    }

    var selectionCount: Int { selection.applicationTokens.count + selection.categoryTokens.count }

    func sceneChanged(_ phase: ScenePhase) {
        foreground = phase == .active
        if foreground {
            now = Date()
            manager.recover(at: now)
            publish()
            if self.phase == .lockedIn { earliestInteraction = now.addingTimeInterval(0.7) }
            reloadHistory()
            authorization = manager.blocker.authorization
            syncMotion()
            if isSettingUp && usesAR && !isDemo { Task { await ar.prepare() } }
        } else {
            ar.pause()
            stopMotion()
        }
    }

    func runClock() async {
        while !Task.isCancelled {
            do { try await Task.sleep(for: .milliseconds(250)) } catch { return }
            guard foreground else { continue }
            let date = Date()
            if phase.isActive {
                now = date
                manager.mutate { $0.advance(to: date) }
                publish()
            } else if !Calendar.current.isDate(now, inSameDayAs: date) {
                now = date
            }
        }
    }

    func startSetup() {
        guard !phase.isActive else { return }
        ar.stop()
        usesAR = true
        placementHint = nil
        motionAvailable = motion.isAvailable
        manager.mutate {
            $0.configure(settings)
            $0.scan()
        }
        publish()
        if foreground && !isDemo { Task { await ar.prepare() } }
    }

    func zonePlaced() {
        placementHint = nil
        manager.mutate { $0.placeZone() }
        publish()
    }

    func tryPlaceAtCenter(animated: Bool) {
        if isDemo || ar.placeAtCenter(animated: animated) {
            zonePlaced()
        } else {
            placementHint = "No tracked surface at the center yet. Slowly scan a textured part of the desk."
        }
    }

    func resetZone() {
        stopMotion()
        ar.reset()
        placementHint = nil
        manager.mutate { $0.scan() }
        publish()
    }

    func confirmZone(withoutAR: Bool = false) {
        manager.mutate { $0.confirmPlacement(withoutAR: withoutAR) }
        publish()
        guard phase == .awaitingPhonePlacement else { return }
        if withoutAR {
            usesAR = false
            ar.stop()
        }
        placementHint = nil
        syncMotion()
    }

    func beginTimerOnly() {
        guard phase == .awaitingPhonePlacement, !motionAvailable else { return }
        begin(evidence: .timerOnly)
    }

    func retryCamera() {
        if isSettingUp && usesAR { Task { await ar.prepare() } }
    }

    func end() {
        let date = Date()
        manager.mutate { $0.cancel(at: date) }
        publish()
        if !phase.isActive {
            ar.stop()
            stopMotion()
        }
    }

    func returnHome() {
        guard !phase.isActive else { return }
        manager.mutate { $0.reset() }
        publish()
    }

    func interaction() {
        let date = Date()
        guard date >= earliestInteraction, phase == .lockedIn else { return }
        reactToMovement(at: date)
    }

    func requestAppAccess() async {
        guard !authorizing else { return }
        authorizing = true
        defer { authorizing = false; authorization = manager.blocker.authorization }
        do {
            try await manager.blocker.requestAuthorization()
        } catch {
            message = error.localizedDescription
        }
    }

    func setNotifications(_ enabled: Bool) async {
        if !enabled {
            settings.completionNotifications = false
            return
        }
        do {
            settings.completionNotifications = try await manager.notifications.requestAuthorization()
            if !settings.completionNotifications {
                message = "Notifications are off. You can change this in iOS Settings."
            }
        } catch {
            message = "Focus Zone couldn’t request notification permission."
        }
    }

    func dismissMessage() {
        message = nil
        manager.dismissError()
        reportedError = nil
    }

    private func begin(evidence: PlacementEvidence) {
        let date = Date()
        manager.begin(evidence: evidence, selection: selection, at: date)
        publish()
        guard phase == .lockedIn else { return }
        now = date
        earliestInteraction = date.addingTimeInterval(0.7)
        placementHint = nil
        ar.stop()
        syncMotion()
        haptics.play(.placement)
    }

    private func onMotion(_ reading: MotionReading) {
        guard foreground else { return }
        if !motionMonitoring { motionMonitoring = true }
        switch phase {
        case .awaitingPhonePlacement:
            if reading.stableFaceDown {
                switch usesAR ? ar.estimatePosition() : .unknown {
                case .outside:
                    placementHint = "Move the phone into the rectangle, then hold it still."
                case .inside:
                    begin(evidence: .augmentedReality)
                case .unknown:
                    begin(evidence: .motion)
                }
            } else {
                placementHint = reading.settling ? "Checking that the phone is still…" : nil
            }
        case .lockedIn:
            if reading.violation { reactToMovement(at: Date()) }
        case .warning:
            if reading.settling {
                manager.mutate { $0.seekResume() }
                publish()
                if reading.stableFaceDown { resume(at: Date()) }
            }
        case .resuming:
            if reading.stableFaceDown {
                resume(at: Date())
            } else if !reading.settling {
                manager.mutate { $0.loseStability() }
                publish()
            }
        default:
            break
        }
    }

    private func reactToMovement(at date: Date) {
        let prior = session?.interruptions
        manager.mutate {
            if $0.detectMovement(at: date) { $0.resolveMovement(at: date) }
        }
        publish()
        if session?.interruptions != prior { haptics.play(.warning) }
    }

    private func resume(at date: Date) {
        manager.mutate { $0.resume(at: date) }
        publish()
        if phase == .lockedIn {
            earliestInteraction = date.addingTimeInterval(0.6)
            haptics.play(.placement)
        }
    }

    private func syncMotion() {
        let wanted = foreground && (phase == .awaitingPhonePlacement
            || (phase.isActive && session?.evidence != .timerOnly))
        if !wanted {
            stopMotion()
            return
        }
        guard !motionRunning else { return }
        motionAvailable = motion.isAvailable
        guard motionAvailable else { return }
        motionRunning = true
        motion.start(settings: session?.settings ?? settings, onReading: { [weak self] in self?.onMotion($0) },
                     onFailure: { [weak self] in
                         self?.motionRunning = false
                         self?.motionAvailable = false
                         self?.motionMonitoring = false
                     })
    }

    private func stopMotion() {
        if motionRunning { motion.stop() }
        motionRunning = false
        motionMonitoring = false
    }

    private func publish() {
        let oldPhase = phase
        if session != manager.machine.session { session = manager.machine.session }
        if protectionMessage != manager.protectionMessage { protectionMessage = manager.protectionMessage }
        if let error = manager.errorMessage, reportedError != error {
            reportedError = error
            message = error
        }
        if phase.isTerminal && oldPhase != phase {
            stopMotion()
            ar.stop()
            reloadHistory()
            if phase == .completed && foreground { haptics.play(.success) }
        }
    }

    private func reloadHistory() {
        do { records = try manager.persistence.history() }
        catch { message = "Focus history couldn’t be loaded." }
    }

    #if DEBUG
    func simulatePlacement() {
        (motion as? PreviewMotionService)?.send(.init(settling: true, stableFaceDown: true, violation: false))
    }

    func simulatePickup() {
        (motion as? PreviewMotionService)?.send(.init(settling: false, stableFaceDown: false, violation: true))
    }
    #endif
}
