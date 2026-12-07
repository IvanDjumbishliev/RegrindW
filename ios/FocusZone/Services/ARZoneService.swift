import ARKit
import AVFoundation
import Combine
import RealityKit
import UIKit

@MainActor
final class ARZoneService: ObservableObject {
    enum Status: Equatable {
        case waiting, scanning, unavailable(String)
    }

    enum Position { case inside, outside, unknown }

    @Published private(set) var status: Status = .waiting
    @Published private(set) var hasZone = false
    private weak var view: ARView?
    private var anchor: AnchorEntity?
    private var zone: Entity?
    private var ready = false
    private var wantsCamera = false
    private var running = false
    private let events = ARCameraEvents()

    func attach(_ view: ARView) {
        self.view = view
        view.session.delegate = events
        events.changed = { [weak self] event in
            guard let self, self.wantsCamera else { return }
            switch event {
            case .interrupted:
                self.status = .unavailable("Camera tracking is temporarily unavailable.")
            case .resumed:
                self.status = .scanning
            case .failed:
                self.running = false
                self.status = .unavailable("The camera couldn’t start tracking. Try again or continue without AR.")
            }
        }
        runIfReady()
    }

    func detach(_ view: ARView) {
        guard self.view === view else { return }
        pause()
        reset()
        self.view = nil
    }

    func prepare() async {
        wantsCamera = true
        guard ARWorldTrackingConfiguration.isSupported else {
            status = .unavailable("AR placement needs a supported physical iPhone.")
            return
        }
        let access: Bool
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: access = true
        case .notDetermined: access = await AVCaptureDevice.requestAccess(for: .video)
        default: access = false
        }
        guard wantsCamera, !Task.isCancelled else { return }
        guard access else {
            status = .unavailable("Camera access is off. You can enable it in Settings or continue without AR.")
            return
        }
        ready = true
        runIfReady()
    }

    func pause() {
        wantsCamera = false
        running = false
        view?.session.pause()
    }

    func stop() {
        pause()
        reset()
        status = .waiting
    }

    func reset() {
        anchor?.removeFromParent()
        anchor = nil
        zone = nil
        hasZone = false
    }

    private func runIfReady() {
        guard ready, wantsCamera, !running, let view else { return }
        let configuration = ARWorldTrackingConfiguration()
        configuration.planeDetection = [.horizontal]
        configuration.worldAlignment = .gravity
        configuration.environmentTexturing = .none
        view.session.run(configuration)
        running = true
        status = .scanning
    }

    @discardableResult
    func place(at point: CGPoint, animated: Bool) -> Bool {
        guard running, let view,
              let hit = view.raycast(from: point, allowing: .existingPlaneGeometry, alignment: .horizontal).first
        else { return false }
        let translation = hit.worldTransform.columns.3
        let location = SIMD3<Float>(translation.x, translation.y, translation.z)
        if let zone {
            zone.setPosition(location, relativeTo: nil)
        } else {
            let anchor = AnchorEntity(world: location)
            let zone = ZoneHologram.make()
            anchor.addChild(zone)
            view.scene.addAnchor(anchor)
            self.anchor = anchor
            self.zone = zone
            hasZone = true
            if animated {
                zone.scale = SIMD3(repeating: 0.72)
                zone.move(to: Transform(), relativeTo: anchor, duration: 0.25, timingFunction: .easeOut)
            }
        }
        return true
    }

    @discardableResult
    func placeAtCenter(animated: Bool) -> Bool {
        guard let view else { return false }
        return place(at: CGPoint(x: view.bounds.midX, y: view.bounds.midY), animated: animated)
    }

    func resize(by factor: Float) {
        guard let zone, factor.isFinite, factor > 0 else { return }
        zone.scale = SIMD3(repeating: min(3, max(0.55, zone.scale.x * factor)))
    }

    func rotate(by radians: Float) {
        guard let zone, radians.isFinite else { return }
        zone.orientation = simd_quatf(angle: radians, axis: SIMD3(0, 1, 0)) * zone.orientation
    }

    func estimatePosition() -> Position {
        guard running, let zone, let frame = view?.session.currentFrame,
              case .normal = frame.camera.trackingState,
              ProcessInfo.processInfo.systemUptime - frame.timestamp < 0.55 else { return .unknown }
        let location = simd_inverse(zone.transformMatrix(relativeTo: nil)) * frame.camera.transform.columns.3
        let inside = abs(location.x) <= ZoneHologram.width / 2 + 0.025
            && abs(location.z) <= ZoneHologram.depth / 2 + 0.025
            && location.y >= -0.035 && location.y <= ZoneHologram.height + 0.04
        return inside ? .inside : .outside
    }
}

private final class ARCameraEvents: NSObject, ARSessionDelegate {
    enum Event: Sendable { case interrupted, resumed, failed }
    var changed: (@MainActor (Event) -> Void)?

    func sessionWasInterrupted(_ session: ARSession) { deliver(.interrupted) }
    func sessionInterruptionEnded(_ session: ARSession) { deliver(.resumed) }
    func session(_ session: ARSession, didFailWithError error: any Error) { deliver(.failed) }

    private func deliver(_ event: Event) {
        Task { @MainActor [weak self] in self?.changed?(event) }
    }
}
