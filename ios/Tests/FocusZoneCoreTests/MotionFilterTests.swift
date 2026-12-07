import XCTest
@testable import FocusZoneCore

final class MotionFilterTests: XCTestCase {
    func testPlacementNeedsContinuousStableFaceDownSamples() {
        var filter = MotionFilter(thresholds: MotionThresholds(mode: .standard))
        XCTAssertFalse(filter.ingest(sample(1)).stableFaceDown)
        for n in 1...19 {
            XCTAssertFalse(filter.ingest(sample(1 + Double(n) / 10)).stableFaceDown)
        }
        XCTAssertTrue(filter.ingest(sample(3.01)).stableFaceDown)
        XCTAssertFalse(filter.ingest(sample(4)).stableFaceDown)
    }

    func testShortVibrationIsIgnoredButSustainedMovementIsDetected() {
        var filter = MotionFilter(thresholds: MotionThresholds(mode: .standard))
        XCTAssertFalse(filter.ingest(sample(1)).violation)
        XCTAssertFalse(filter.ingest(sample(1.05, acceleration: 0.6)).violation)
        XCTAssertFalse(filter.ingest(sample(1.10)).violation)
        for t in [1.15, 1.25, 1.35] {
            XCTAssertFalse(filter.ingest(sample(t, gravity: -1)).violation)
        }
        XCTAssertTrue(filter.ingest(sample(1.45, gravity: -1)).violation)
    }

    func testMissingAndDuplicateSamplesDoNotAdvanceFilter() {
        var filter = MotionFilter(thresholds: MotionThresholds(mode: .strict))
        let reading = filter.ingest(sample(1))
        XCTAssertEqual(filter.ingest(sample(1, gravity: -1)), reading)
        XCTAssertEqual(filter.ingest(sample(1.1, acceleration: .nan)), .unknown)
        XCTAssertFalse(filter.ingest(sample(5)).stableFaceDown)
        filter.reset()
        XCTAssertFalse(filter.ingest(sample(8, gravity: -1)).violation)
    }

    private func sample(_ time: Double, gravity: Double = 0.97, acceleration: Double = 0.02) -> MotionSample {
        MotionSample(timestamp: time, gravityZ: gravity, acceleration: acceleration, rotation: 0.02)
    }
}
