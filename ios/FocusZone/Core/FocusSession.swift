import Foundation

enum FocusMode: String, Codable, CaseIterable, Identifiable {
    case gentle, standard, strict

    var id: Self { self }
    var title: String { rawValue.capitalized }
    var description: String {
        switch self {
        case .gentle: "Movement reminders without a chance limit."
        case .standard: "Movement warnings with a limited number of chances."
        case .strict: "More sensitive motion checks and optional app restrictions."
        }
    }
}

enum Appearance: String, Codable, CaseIterable, Identifiable {
    case dark, light, system
    var id: Self { self }
}

struct FocusSettings: Codable, Equatable {
    var minutes = 25
    var mode: FocusMode = .standard
    var chances = 2
    var motionSensitivity = 1.0
    var appearance: Appearance = .dark
    var completionNotifications = false

    static let presets = [15, 25, 45, 60, 90]
    static let durationRange = 1...120

    var duration: TimeInterval { TimeInterval(minutes * 60) }

    func validated() -> Self {
        var result = self
        result.minutes = min(Self.durationRange.upperBound, max(Self.durationRange.lowerBound, minutes))
        result.chances = min(5, max(1, chances))
        result.motionSensitivity = motionSensitivity.isFinite ? min(1.4, max(0.7, motionSensitivity)) : 1
        return result
    }
}

enum FocusPhase: String, Codable, CaseIterable {
    case idle, configuring, scanningSurface, zonePlaced, awaitingPhonePlacement
    case lockedIn, movementDetected, warning, resuming
    case completed, interrupted, cancelled

    var isActive: Bool {
        switch self {
        case .lockedIn, .movementDetected, .warning, .resuming: true
        default: false
        }
    }

    var isTerminal: Bool {
        switch self {
        case .completed, .interrupted, .cancelled: true
        default: false
        }
    }
}

enum PlacementEvidence: String, Codable {
    case augmentedReality, motion, timerOnly
}

struct SessionSummary: Codable, Equatable, Identifiable {
    let id: UUID
    let startedAt: Date
    let endedAt: Date
    let plannedSeconds: TimeInterval
    let focusedSeconds: TimeInterval
    let interruptions: Int
    let phase: FocusPhase
    let mode: FocusMode
}

struct FocusSession: Codable, Equatable {
    let id: UUID
    let settings: FocusSettings
    fileprivate(set) var phase: FocusPhase = .configuring
    fileprivate(set) var evidence: PlacementEvidence?
    fileprivate(set) var startedAt: Date?
    fileprivate(set) var deadline: Date?
    fileprivate(set) var finishedAt: Date?
    fileprivate(set) var interruptions = 0
    fileprivate(set) var focusedSeconds: TimeInterval = 0
    fileprivate(set) var focusIntervalStart: Date?

    var chancesLeft: Int? {
        settings.mode == .gentle ? nil : max(0, settings.chances - interruptions)
    }

    func remaining(at date: Date) -> TimeInterval {
        guard let deadline else { return settings.duration }
        return min(settings.duration, max(0, deadline.timeIntervalSince(date)))
    }

    var summary: SessionSummary? {
        guard phase.isTerminal, let startedAt, let finishedAt else { return nil }
        return SessionSummary(id: id, startedAt: startedAt, endedAt: finishedAt,
                              plannedSeconds: settings.duration, focusedSeconds: focusedSeconds,
                              interruptions: interruptions, phase: phase, mode: settings.mode)
    }

    fileprivate var canRestore: Bool {
        guard phase.isActive || phase.isTerminal else { return false }
        guard settings == settings.validated(), let startedAt, let deadline, deadline > startedAt, evidence != nil,
              abs(deadline.timeIntervalSince(startedAt) - settings.duration) < 1,
              focusedSeconds.isFinite, (0...settings.duration).contains(focusedSeconds),
              interruptions >= 0 else { return false }
        if phase.isTerminal {
            return focusIntervalStart == nil
                && finishedAt.map { $0 >= startedAt && $0 <= deadline } == true
        }
        guard finishedAt == nil else { return false }
        if phase == .lockedIn {
            return focusIntervalStart.map { $0 >= startedAt && $0 <= deadline } == true
        }
        return focusIntervalStart == nil
    }
}

struct FocusStateMachine {
    private(set) var session: FocusSession?
    var phase: FocusPhase { session?.phase ?? .idle }

    @discardableResult
    mutating func configure(_ settings: FocusSettings, id: UUID = UUID()) -> Bool {
        guard phase == .idle || phase.isTerminal else { return false }
        session = FocusSession(id: id, settings: settings.validated())
        return true
    }

    @discardableResult
    mutating func scan() -> Bool {
        transition(from: [.configuring, .zonePlaced, .awaitingPhonePlacement], to: .scanningSurface)
    }

    @discardableResult
    mutating func placeZone() -> Bool {
        transition(from: [.scanningSurface], to: .zonePlaced)
    }

    @discardableResult
    mutating func confirmPlacement(withoutAR: Bool = false) -> Bool {
        transition(from: withoutAR ? [.scanningSurface, .zonePlaced] : [.zonePlaced],
                   to: .awaitingPhonePlacement)
    }

    @discardableResult
    mutating func begin(evidence: PlacementEvidence, at date: Date) -> Bool {
        guard transition(from: [.awaitingPhonePlacement], to: .lockedIn),
              let duration = session?.settings.duration else { return false }
        session?.evidence = evidence
        session?.startedAt = date
        session?.deadline = date.addingTimeInterval(duration)
        session?.focusIntervalStart = date
        return true
    }

    @discardableResult
    mutating func detectMovement(at date: Date) -> Bool {
        guard !advance(to: date), phase == .lockedIn, session?.evidence != .timerOnly else { return false }
        closeFocusInterval(at: date)
        session?.interruptions += 1
        return transition(from: [.lockedIn], to: .movementDetected)
    }

    @discardableResult
    mutating func resolveMovement(at date: Date) -> Bool {
        guard phase == .movementDetected else { return false }
        if session?.chancesLeft == 0 {
            finish(as: .interrupted, at: date)
            return true
        }
        return transition(from: [.movementDetected], to: .warning)
    }

    @discardableResult
    mutating func seekResume() -> Bool {
        transition(from: [.warning], to: .resuming)
    }

    @discardableResult
    mutating func loseStability() -> Bool {
        transition(from: [.resuming], to: .warning)
    }

    @discardableResult
    mutating func resume(at date: Date) -> Bool {
        guard !advance(to: date), let startedAt = session?.startedAt, date >= startedAt,
              transition(from: [.resuming], to: .lockedIn) else { return false }
        session?.focusIntervalStart = date
        return true
    }

    @discardableResult
    mutating func advance(to date: Date) -> Bool {
        guard phase.isActive, let deadline = session?.deadline, date >= deadline else { return false }
        finish(as: phase == .lockedIn ? .completed : .interrupted, at: deadline)
        return true
    }

    @discardableResult
    mutating func cancel(at date: Date) -> Bool {
        if advance(to: date) { return true }
        if phase.isActive {
            finish(as: .cancelled, at: date)
            return true
        }
        guard phase != .idle, !phase.isTerminal else { return false }
        session = nil
        return true
    }

    mutating func reset() {
        if !phase.isActive { session = nil }
    }

    @discardableResult
    mutating func restore(_ snapshot: FocusSession, at date: Date) -> Bool {
        guard phase == .idle, snapshot.canRestore else { return false }
        session = snapshot
        if !advance(to: date) {
            if phase == .movementDetected { resolveMovement(at: date) }
            if phase == .resuming { loseStability() }
        }
        return true
    }

    private mutating func transition(from allowed: [FocusPhase], to next: FocusPhase) -> Bool {
        guard allowed.contains(phase), session != nil else { return false }
        session?.phase = next
        return true
    }

    private mutating func finish(as outcome: FocusPhase, at date: Date) {
        guard let start = session?.startedAt, let deadline = session?.deadline else { return }
        let bounded = max(start, min(date, deadline))
        closeFocusInterval(at: bounded)
        session?.finishedAt = bounded
        session?.phase = outcome
    }

    private mutating func closeFocusInterval(at date: Date) {
        guard let running = session?.focusIntervalStart, let current = session else { return }
        let additional = max(0, min(date, current.deadline ?? date).timeIntervalSince(running))
        session?.focusedSeconds = min(current.settings.duration, current.focusedSeconds + additional)
        session?.focusIntervalStart = nil
    }
}
