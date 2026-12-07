import XCTest
@testable import FocusZoneCore

final class FocusZoneCoreTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_798_424_400)

    func testValidTransitionsAndTimerUsesDeadline() throws {
        var machine = FocusStateMachine()
        XCTAssertFalse(machine.begin(evidence: .motion, at: start))
        XCTAssertTrue(machine.configure(FocusSettings(minutes: 15)))
        XCTAssertFalse(machine.placeZone())
        XCTAssertTrue(machine.scan())
        XCTAssertFalse(machine.confirmPlacement())
        XCTAssertTrue(machine.placeZone())
        XCTAssertTrue(machine.confirmPlacement())
        XCTAssertTrue(machine.begin(evidence: .augmentedReality, at: start))
        XCTAssertFalse(machine.scan())
        XCTAssertEqual(machine.session?.remaining(at: start.addingTimeInterval(400)), 500)
        XCTAssertFalse(machine.advance(to: start.addingTimeInterval(899.9)))
        XCTAssertTrue(machine.advance(to: start.addingTimeInterval(940)))
        XCTAssertEqual(machine.session?.summary?.endedAt, start.addingTimeInterval(900))
        XCTAssertEqual(machine.session?.summary?.focusedSeconds, 900)
    }

    func testOnePickupCannotSpendTwoChancesAndReturnCanResume() throws {
        var machine = activeMachine()
        XCTAssertTrue(machine.detectMovement(at: start.addingTimeInterval(40)))
        XCTAssertTrue(machine.resolveMovement(at: start.addingTimeInterval(40)))
        XCTAssertEqual(machine.phase, .warning)
        XCTAssertEqual(machine.session?.chancesLeft, 1)
        XCTAssertFalse(machine.detectMovement(at: start.addingTimeInterval(41)))
        XCTAssertTrue(machine.seekResume())
        XCTAssertTrue(machine.loseStability())
        XCTAssertTrue(machine.seekResume())
        XCTAssertTrue(machine.resume(at: start.addingTimeInterval(60)))
        XCTAssertTrue(machine.detectMovement(at: start.addingTimeInterval(75)))
        XCTAssertTrue(machine.resolveMovement(at: start.addingTimeInterval(75)))
        XCTAssertEqual(machine.phase, .interrupted)
        XCTAssertEqual(machine.session?.summary?.interruptions, 2)
        XCTAssertEqual(machine.session?.summary?.focusedSeconds, 55)
    }

    func testGentleModeHasUnlimitedReminders() {
        var machine = activeMachine(mode: .gentle)
        for offset in [10.0, 20, 30, 40] {
            let date = start.addingTimeInterval(offset)
            XCTAssertTrue(machine.detectMovement(at: date))
            XCTAssertTrue(machine.resolveMovement(at: date))
            XCTAssertNil(machine.session?.chancesLeft)
            XCTAssertTrue(machine.seekResume())
            XCTAssertTrue(machine.resume(at: date.addingTimeInterval(2)))
        }
        XCTAssertEqual(machine.phase, .lockedIn)
    }

    func testRestoreActiveSessionWithOriginalDeadline() throws {
        let original = activeMachine()
        let data = try JSONEncoder().encode(XCTUnwrap(original.session))
        let decoded = try JSONDecoder().decode(FocusSession.self, from: data)
        var recovered = FocusStateMachine()
        XCTAssertTrue(recovered.restore(decoded, at: start.addingTimeInterval(300)))
        XCTAssertEqual(recovered.session?.remaining(at: start.addingTimeInterval(300)), 600)
        var late = FocusStateMachine()
        XCTAssertTrue(late.restore(decoded, at: start.addingTimeInterval(1000)))
        XCTAssertEqual(late.phase, .completed)
        XCTAssertEqual(late.session?.summary?.focusedSeconds, 900)
    }

    func testWarningIsInterruptedAtDeadlineAndUnstableResumeCannotRecoverSilently() throws {
        var original = activeMachine()
        original.detectMovement(at: start.addingTimeInterval(200))
        original.resolveMovement(at: start.addingTimeInterval(200))
        original.seekResume()
        let snapshot = try XCTUnwrap(original.session)
        var recovered = FocusStateMachine()
        XCTAssertTrue(recovered.restore(snapshot, at: start.addingTimeInterval(300)))
        XCTAssertEqual(recovered.phase, .warning)
        XCTAssertTrue(recovered.advance(to: start.addingTimeInterval(902)))
        XCTAssertEqual(recovered.phase, .interrupted)
        XCTAssertEqual(recovered.session?.summary?.focusedSeconds, 200)
    }

    func testCancelKeepsOnlyActualFocusAndCanDismissSetup() {
        var machine = activeMachine()
        XCTAssertTrue(machine.cancel(at: start.addingTimeInterval(73)))
        XCTAssertEqual(machine.session?.summary?.focusedSeconds, 73)
        XCTAssertEqual(machine.phase, .cancelled)
        XCTAssertFalse(machine.cancel(at: start.addingTimeInterval(74)))
        machine.reset()
        XCTAssertTrue(machine.configure(FocusSettings()))
        XCTAssertTrue(machine.cancel(at: start))
        XCTAssertNil(machine.session)
    }

    func testTimerOnlyIgnoresMovement() {
        var machine = activeMachine(evidence: .timerOnly)
        XCTAssertFalse(machine.detectMovement(at: start.addingTimeInterval(12)))
        XCTAssertEqual(machine.phase, .lockedIn)
    }

    func testPermissionPolicyDoesNotEnableShieldsWithoutPermissionAndSelection() {
        XCTAssertEqual(ProtectionPolicy.availability(mode: .gentle, authorization: .approved,
                                                     hasSelection: true), .notRequested)
        XCTAssertEqual(ProtectionPolicy.availability(mode: .strict, authorization: .denied,
                                                     hasSelection: true), .needsAuthorization)
        XCTAssertEqual(ProtectionPolicy.availability(mode: .strict, authorization: .approved,
                                                     hasSelection: false), .noSelection)
        XCTAssertEqual(ProtectionPolicy.availability(mode: .strict, authorization: .unavailable,
                                                     hasSelection: true), .unavailable)
    }

    func testCleanupUsesPerSessionNameAndAFutureDeadlineWindow() {
        let now = start.addingTimeInterval(0.25)
        let lease = ProtectionLease(sessionID: UUID(), deadline: now.addingTimeInterval(60))
        XCTAssertFalse(lease.isExpired(at: now))
        XCTAssertTrue(lease.isExpired(at: lease.deadline))
        XCTAssertGreaterThanOrEqual(lease.monitorInterval.start, lease.deadline)
        XCTAssertEqual(lease.monitorInterval.duration, 960)
        XCTAssertEqual(ProtectionLease.sessionID(for: lease.activityName), lease.sessionID)
        XCTAssertNotEqual(lease.activityName, ProtectionLease(sessionID: UUID(), deadline: now).activityName)
        XCTAssertNil(ProtectionLease.sessionID(for: "unknown"))
    }

    func testLocalDayTotalsAndStreak() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        func day(_ offset: Int) -> Date { calendar.date(byAdding: .day, value: offset, to: start)! }
        let records = [
            summary(when: day(-1), seconds: 300, phase: .completed),
            summary(when: day(-2), seconds: 600, phase: .completed),
            summary(when: day(0), seconds: 90, phase: .interrupted),
            summary(when: day(-6), seconds: 100, phase: .cancelled)
        ]
        let stats = StatisticsService(calendar: calendar).calculate(records, now: start)
        XCTAssertEqual(stats.today, 90)
        XCTAssertEqual(stats.completed, 2)
        XCTAssertEqual(stats.interrupted, 1)
        XCTAssertEqual(stats.averageCompleted, 450)
        XCTAssertEqual(stats.streak, 2)
        XCTAssertEqual(stats.weekDays.count, 7)
        XCTAssertEqual(stats.week, stats.weekDays.reduce(0) { $0 + $1.seconds })
        XCTAssertGreaterThanOrEqual(stats.month, stats.today)
    }

    private func activeMachine(mode: FocusMode = .standard, evidence: PlacementEvidence = .motion) -> FocusStateMachine {
        var machine = FocusStateMachine()
        machine.configure(FocusSettings(minutes: 15, mode: mode))
        machine.scan()
        machine.confirmPlacement(withoutAR: true)
        machine.begin(evidence: evidence, at: start)
        return machine
    }

    private func summary(when: Date, seconds: TimeInterval, phase: FocusPhase) -> SessionSummary {
        SessionSummary(id: UUID(), startedAt: when, endedAt: when.addingTimeInterval(seconds),
                       plannedSeconds: 900, focusedSeconds: seconds, interruptions: 0, phase: phase, mode: .standard)
    }
}
