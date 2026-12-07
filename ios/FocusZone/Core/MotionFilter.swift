import Foundation

struct MotionSample: Equatable, Sendable {
    let timestamp: TimeInterval
    let gravityZ: Double
    let acceleration: Double
    let rotation: Double
}

struct MotionThresholds {
    let acceleration: Double
    let rotation: Double
    let movementWindow: TimeInterval

    init(mode: FocusMode, sensitivity: Double = 1) {
        let scale = min(1.4, max(0.7, sensitivity.isFinite ? sensitivity : 1))
        let strict = mode == .strict
        acceleration = (strict ? 0.19 : 0.28) / scale
        rotation = (strict ? 0.75 : 0.95) / scale
        movementWindow = strict ? 0.20 : 0.28
    }
}

struct MotionReading: Equatable {
    let settling: Bool
    let stableFaceDown: Bool
    let violation: Bool

    static let unknown = Self(settling: false, stableFaceDown: false, violation: false)
}

struct MotionFilter {
    static let stabilizationTime: TimeInterval = 2

    let thresholds: MotionThresholds
    private var lastTimestamp: TimeInterval?
    private var stableSince: TimeInterval?
    private var movingSince: TimeInterval?
    private var lastReading = MotionReading.unknown

    init(thresholds: MotionThresholds) {
        self.thresholds = thresholds
    }

    mutating func ingest(_ sample: MotionSample) -> MotionReading {
        guard sample.timestamp.isFinite, sample.gravityZ.isFinite, sample.acceleration.isFinite,
              sample.rotation.isFinite, sample.acceleration >= 0, sample.rotation >= 0 else {
            reset()
            return .unknown
        }
        if let lastTimestamp {
            if sample.timestamp <= lastTimestamp { return lastReading }
            if sample.timestamp - lastTimestamp > 0.35 { reset() }
        }
        lastTimestamp = sample.timestamp

        let faceDown = sample.gravityZ >= 0.87
        let still = faceDown && sample.acceleration < 0.10 && sample.rotation < 0.24
        if still {
            if stableSince == nil { stableSince = sample.timestamp }
        } else {
            stableSince = nil
        }
        let moving = sample.gravityZ < 0.65
            || sample.acceleration >= thresholds.acceleration || sample.rotation >= thresholds.rotation
        if moving {
            if movingSince == nil { movingSince = sample.timestamp }
        } else {
            movingSince = nil
        }
        lastReading = MotionReading(
            settling: stableSince != nil,
            stableFaceDown: stableSince.map { sample.timestamp - $0 >= Self.stabilizationTime } ?? false,
            violation: movingSince.map { sample.timestamp - $0 >= thresholds.movementWindow } ?? false
        )
        return lastReading
    }

    mutating func reset() {
        lastTimestamp = nil
        stableSince = nil
        movingSince = nil
        lastReading = .unknown
    }
}
