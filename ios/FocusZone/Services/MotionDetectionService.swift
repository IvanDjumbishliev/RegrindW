import CoreMotion
import Foundation

@MainActor
protocol MotionDetecting: AnyObject {
    var isAvailable: Bool { get }
    func start(settings: FocusSettings, onReading: @escaping (MotionReading) -> Void,
               onFailure: @escaping () -> Void)
    func stop()
}

@MainActor
final class MotionDetectionService: MotionDetecting {
    private let manager = CMMotionManager()
    private var generation: UUID?
    private var filter = MotionFilter(thresholds: MotionThresholds(mode: .standard))

    var isAvailable: Bool { manager.isDeviceMotionAvailable }

    func start(settings: FocusSettings, onReading: @escaping (MotionReading) -> Void,
               onFailure: @escaping () -> Void) {
        stop()
        guard isAvailable else {
            onFailure()
            return
        }
        let token = UUID()
        generation = token
        filter = MotionFilter(thresholds: MotionThresholds(mode: settings.mode, sensitivity: settings.motionSensitivity))
        manager.deviceMotionUpdateInterval = 1.0 / 25
        manager.startDeviceMotionUpdates(to: .main) { [weak self] data, error in
            let sample = data.map {
                MotionSample(timestamp: $0.timestamp, gravityZ: $0.gravity.z,
                             acceleration: Self.length($0.userAcceleration.x, $0.userAcceleration.y, $0.userAcceleration.z),
                             rotation: Self.length($0.rotationRate.x, $0.rotationRate.y, $0.rotationRate.z))
            }
            let failed = error != nil
            Task { @MainActor in
                guard let self, self.generation == token else { return }
                if failed {
                    self.stop()
                    onFailure()
                } else if let sample {
                    onReading(self.filter.ingest(sample))
                }
            }
        }
    }

    func stop() {
        generation = nil
        manager.stopDeviceMotionUpdates()
        filter.reset()
    }

    private nonisolated static func length(_ x: Double, _ y: Double, _ z: Double) -> Double {
        (x * x + y * y + z * z).squareRoot()
    }
}
