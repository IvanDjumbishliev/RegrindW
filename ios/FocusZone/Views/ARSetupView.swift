import ARKit
import RealityKit
import SwiftUI
import UIKit

struct ARSetupView: View {
    @ObservedObject var model: FocusViewModel
    @ObservedObject var ar: ARZoneService
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.openURL) private var openURL

    var body: some View {
        GeometryReader { geometry in
            ZStack(alignment: .bottom) {
                cameraBackground
                LinearGradient(colors: [.clear, .black.opacity(0.90)], startPoint: .center, endPoint: .bottom)
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
                VStack {
                    HStack {
                        Button(action: model.end) {
                            Label("Cancel", systemImage: "xmark")
                                .font(.subheadline.weight(.semibold))
                                .padding(.horizontal, 12)
                                .frame(minHeight: 44)
                                .background(.black.opacity(0.72), in: Capsule())
                        }
                        .accessibilityIdentifier("cancel-setup")
                        Spacer()
                        Eyebrow(model.isDemo ? "SIMULATOR PREVIEW" : "ZONE SETUP", tint: .white)
                            .shadow(color: .black, radius: 5)
                    }
                    Spacer(minLength: 12)
                    ScrollView {
                        instructions
                            .frame(maxWidth: 520, alignment: .leading)
                            .frame(maxWidth: .infinity)
                    }
                    .scrollBounceBehavior(.basedOnSize)
                    .frame(maxHeight: min(geometry.size.height * 0.62, 470), alignment: .bottom)
                    .fixedSize(horizontal: false, vertical: false)
                    .defaultScrollAnchor(.bottom)
                }
                .padding(16)
            }
        }
        .background(.black)
        .foregroundStyle(.white)
        .environment(\.colorScheme, .dark)
    }

    @ViewBuilder private var cameraBackground: some View {
        if model.usesAR && !model.isDemo && ARWorldTrackingConfiguration.isSupported {
            ARCameraView(ar: ar, animated: !reduceMotion, onPlacement: model.zonePlaced)
                .ignoresSafeArea()
                .allowsHitTesting(model.phase != .awaitingPhonePlacement)
                .accessibilityHidden(true)
        } else {
            ZStack {
                Color(red: 0.024, green: 0.047, blue: 0.10)
                Image(systemName: model.isDemo ? "shippingbox" : "iphone")
                    .font(.system(size: 88, weight: .ultraLight))
                    .foregroundStyle(FocusTheme.bright.opacity(0.78))
                    .position(x: UIScreen.main.bounds.width / 2, y: 170)
            }
            .ignoresSafeArea()
            .accessibilityHidden(true)
        }
    }

    private var instructions: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(.title2.bold()).accessibilityAddTraits(.isHeader)
            Text(instruction).font(.subheadline).foregroundStyle(Color.white.opacity(0.82))
            if let hint = model.placementHint {
                Text(hint).font(.footnote.weight(.semibold)).foregroundStyle(Color(red: 0.69, green: 0.83, blue: 1))
            }
            controls
        }
        .padding(17)
        .background(.black.opacity(0.87), in: RoundedRectangle(cornerRadius: 22))
    }

    private var title: String {
        switch model.phase {
        case .zonePlaced: "Focus zone placed"
        case .awaitingPhonePlacement: "Place your phone face-down"
        default: "Scan a desk or table"
        }
    }

    private var instruction: String {
        if model.isDemo && model.phase == .scanningSurface {
            return "This preview uses simulated placement and movement. It doesn’t use AR or restrict apps."
        }
        switch model.phase {
        case .zonePlaced:
            return "Drag to reposition. Pinch to resize. Rotate to align. Place your phone face-down inside to begin."
        case .awaitingPhonePlacement:
            return model.motionAvailable
                ? "Keep the phone still for about two seconds. If the camera loses tracking, orientation and movement are used instead."
                : "This device can’t verify placement with motion sensors. A timer without motion checks is available."
        default:
            if case let .unavailable(message) = ar.status { return message }
            return "Move the camera slowly. Tap a tracked surface to place the rectangle, or aim it at the center."
        }
    }

    @ViewBuilder private var controls: some View {
        switch model.phase {
        case .zonePlaced:
            Button("Confirm placement") { model.confirmZone() }
                .buttonStyle(FocusButtonStyle())
                .accessibilityIdentifier("confirm-zone")
            HStack(spacing: 8) {
                adjustment("arrow.down.right.and.arrow.up.left", label: "Make zone smaller") { ar.resize(by: 0.85) }
                adjustment("arrow.up.left.and.arrow.down.right", label: "Make zone larger") { ar.resize(by: 1.18) }
                adjustment("rotate.right", label: "Rotate zone clockwise") { ar.rotate(by: -.pi / 12) }
                adjustment("scope", label: "Move zone to center") { model.tryPlaceAtCenter(animated: !reduceMotion) }
                adjustment("arrow.counterclockwise", label: "Reset placement", action: model.resetZone)
            }
        case .awaitingPhonePlacement:
            #if DEBUG
            if model.isDemo {
                Button("Simulate stable placement", action: model.simulatePlacement)
                    .buttonStyle(FocusButtonStyle())
                    .accessibilityIdentifier("mock-place")
            }
            #endif
            if !model.motionAvailable {
                Button("Start without motion checks", action: model.beginTimerOnly)
                    .buttonStyle(FocusButtonStyle())
                    .accessibilityIdentifier("timer-only")
            }
        default:
            if model.isDemo || ar.status == .scanning {
                Button(model.isDemo ? "Place preview zone" : "Place at center") {
                    model.tryPlaceAtCenter(animated: !reduceMotion)
                }
                .buttonStyle(FocusButtonStyle())
                .accessibilityIdentifier("place-zone")
            }
            if case .unavailable = ar.status, !model.isDemo {
                ViewThatFits(in: .horizontal) {
                    HStack { cameraOptions }
                    VStack(alignment: .leading) { cameraOptions }
                }
                .font(.subheadline.weight(.semibold))
            }
            Button("Continue without AR") { model.confirmZone(withoutAR: true) }
                .buttonStyle(FocusButtonStyle(primary: false))
                .accessibilityIdentifier("skip-ar")
        }
    }

    @ViewBuilder private var cameraOptions: some View {
        Button("Retry camera", action: model.retryCamera).frame(minHeight: 44)
        Button("Open Settings") {
            if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
        }
        .frame(minHeight: 44)
    }

    private func adjustment(_ icon: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .frame(maxWidth: .infinity, minHeight: 44)
                .background(Color.white.opacity(0.12), in: RoundedRectangle(cornerRadius: 9))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

private struct ARCameraView: UIViewRepresentable {
    let ar: ARZoneService
    let animated: Bool
    let onPlacement: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(owner: self) }

    func makeUIView(context: Context) -> ARView {
        let view = ARView(frame: .zero, cameraMode: .ar, automaticallyConfigureSession: false)
        view.isAccessibilityElement = false
        context.coordinator.install(on: view)
        ar.attach(view)
        return view
    }

    func updateUIView(_ uiView: ARView, context: Context) {
        context.coordinator.owner = self
    }

    static func dismantleUIView(_ uiView: ARView, coordinator: Coordinator) {
        coordinator.owner.ar.detach(uiView)
    }

    @MainActor
    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        var owner: ARCameraView

        init(owner: ARCameraView) { self.owner = owner }

        func install(on view: ARView) {
            let tap = UITapGestureRecognizer(target: self, action: #selector(tapped))
            let pan = UIPanGestureRecognizer(target: self, action: #selector(dragged))
            pan.maximumNumberOfTouches = 1
            let pinch = UIPinchGestureRecognizer(target: self, action: #selector(pinched))
            let rotation = UIRotationGestureRecognizer(target: self, action: #selector(rotated))
            for gesture in [tap, pan, pinch, rotation] {
                gesture.delegate = self
                view.addGestureRecognizer(gesture)
            }
        }

        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                               shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool { true }

        @objc private func tapped(_ gesture: UITapGestureRecognizer) {
            guard let view = gesture.view else { return }
            if owner.ar.place(at: gesture.location(in: view), animated: owner.animated) { owner.onPlacement() }
        }

        @objc private func dragged(_ gesture: UIPanGestureRecognizer) {
            guard owner.ar.hasZone, gesture.state == .changed, let view = gesture.view else { return }
            owner.ar.place(at: gesture.location(in: view), animated: false)
        }

        @objc private func pinched(_ gesture: UIPinchGestureRecognizer) {
            if gesture.state == .changed {
                owner.ar.resize(by: Float(gesture.scale))
                gesture.scale = 1
            }
        }

        @objc private func rotated(_ gesture: UIRotationGestureRecognizer) {
            if gesture.state == .changed {
                owner.ar.rotate(by: -Float(gesture.rotation))
                gesture.rotation = 0
            }
        }
    }
}
