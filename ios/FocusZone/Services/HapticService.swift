import CoreHaptics
import UIKit

@MainActor
final class HapticService {
    enum Event { case placement, warning, success }

    private var engine: CHHapticEngine?

    func play(_ event: Event) {
        if CHHapticEngine.capabilitiesForHardware().supportsHaptics {
            do {
                if engine == nil {
                    engine = try CHHapticEngine()
                    engine?.isAutoShutdownEnabled = true
                }
                try engine?.start()
                let strength: Float = event == .warning ? 0.53 : 0.34
                let transient = CHHapticEvent(eventType: .hapticTransient, parameters: [
                    CHHapticEventParameter(parameterID: .hapticIntensity, value: strength),
                    CHHapticEventParameter(parameterID: .hapticSharpness, value: 0.38)
                ], relativeTime: 0)
                let pattern = try CHHapticPattern(events: [transient], parameters: [])
                if let player = try engine?.makePlayer(with: pattern) {
                    try player.start(atTime: CHHapticTimeImmediate)
                    return
                }
            } catch {
                engine = nil
            }
        }
        if event == .placement {
            UIImpactFeedbackGenerator(style: .soft).impactOccurred()
        } else {
            UINotificationFeedbackGenerator().notificationOccurred(event == .warning ? .warning : .success)
        }
    }
}
