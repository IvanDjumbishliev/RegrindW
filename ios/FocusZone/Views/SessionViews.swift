import SwiftUI

struct LockedInView: View {
    @ObservedObject var model: FocusViewModel
    let session: FocusSession

    var body: some View {
        SessionStage(background: LinearGradient(
            colors: [Color(red: 0.0, green: 0.29, blue: 0.89), Color(red: 0.018, green: 0.046, blue: 0.13)],
            startPoint: .top, endPoint: .bottom
        )) {
            Image(systemName: "lock.fill").font(.title3).accessibilityHidden(true)
            Eyebrow(session.settings.mode.title.uppercased() + " MODE", tint: .white.opacity(0.85))
            Text("Locked in").font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
            Text(session.evidence == .timerOnly ? "Your focus timer is running." : "Keep your phone still.")
                .foregroundStyle(.white.opacity(0.88))
            CountdownRing(remaining: model.remaining, duration: session.settings.duration)
                .onTapGesture(perform: model.interaction)
            if session.evidence == .timerOnly {
                Text("Motion checks are off.").font(.footnote).foregroundStyle(.white.opacity(0.86))
            } else if !model.motionMonitoring {
                Text("Motion checks aren’t available right now.")
                    .font(.footnote).foregroundStyle(.white.opacity(0.86))
            }
            if let message = model.protectionMessage {
                Text(message).font(.footnote).foregroundStyle(.white.opacity(0.86))
            }
            #if DEBUG
            if model.isDemo {
                Button("Simulate pickup", action: model.simulatePickup)
                    .buttonStyle(FocusButtonStyle(primary: false))
                    .accessibilityIdentifier("mock-pickup")
            }
            #endif
            EndSessionButton(end: model.end)
        }
    }
}

struct WarningView: View {
    @ObservedObject var model: FocusViewModel
    let session: FocusSession
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var tilted = false

    var body: some View {
        SessionStage(background: Color.black) {
            Eyebrow("MOVEMENT DETECTED", tint: Color(red: 1, green: 0.68, blue: 0.55))
            ZStack {
                Circle().fill(Color(red: 0.16, green: 0.08, blue: 0.06))
                Circle().strokeBorder(Color(red: 1, green: 0.54, blue: 0.40), lineWidth: 2)
                Image(systemName: "iphone.radiowaves.left.and.right")
                    .font(.system(size: 56))
                    .foregroundStyle(Color(red: 1, green: 0.72, blue: 0.60))
                    .rotationEffect(.degrees(!reduceMotion && tilted ? 10 : -5))
            }
            .frame(width: 132, height: 132)
            .accessibilityHidden(true)
            Text("No phone allowed").font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
            Text("Put your phone back to continue focusing.").font(.headline)
            Text(chanceText)
                .font(.title3.bold())
                .accessibilityIdentifier("remaining-chances")
            Text(model.phase == .resuming
                 ? "Checking that the phone is face-down and still…"
                 : "Return your phone to the same spot, face-down, and hold it still.")
                .foregroundStyle(.white.opacity(0.77))
            Text("The deadline stays the same. Time spent here doesn’t count as focus.")
                .font(.footnote).foregroundStyle(.white.opacity(0.75))
            if !model.motionMonitoring {
                Text("Motion checks aren’t available right now. You can end the session below.")
                    .font(.footnote).foregroundStyle(.white.opacity(0.86))
            }
            #if DEBUG
            if model.isDemo {
                Button("Simulate return", action: model.simulatePlacement)
                    .buttonStyle(FocusButtonStyle(primary: false))
                    .accessibilityIdentifier("mock-return")
            }
            #endif
            EndSessionButton(end: model.end)
        }
        .onAppear {
            if !reduceMotion { withAnimation(.easeInOut(duration: 0.7).repeatForever(autoreverses: true)) { tilted = true } }
        }
    }

    private var chanceText: String {
        guard let chances = session.chancesLeft else { return "Gentle reminder" }
        return "\(chances) \(chances == 1 ? "chance" : "chances") left"
    }
}

struct SessionResultView: View {
    @ObservedObject var model: FocusViewModel
    let summary: SessionSummary
    @State private var appeared = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        SessionStage(background: Color(red: 0.031, green: 0.044, blue: 0.085)) {
            let completed = summary.phase == .completed
            Eyebrow("SESSION REPORT", tint: Color(red: 0.68, green: 0.81, blue: 1))
            Image(systemName: completed ? "checkmark.seal.fill" : "clock.badge.checkmark")
                .font(.system(size: 68, weight: .light))
                .foregroundStyle(Color(red: 0.52, green: 0.72, blue: 1))
                .scaleEffect(reduceMotion || appeared ? 1 : 0.72)
                .accessibilityHidden(true)
            Text(resultTitle).font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
            Text(completed ? "Your focus time is saved." : "You can start again when you’re ready.")
                .foregroundStyle(.white.opacity(0.83))

            VStack(alignment: .leading, spacing: 12) {
                metric("Focus time", FocusTheme.duration(summary.focusedSeconds))
                metric("Interruptions", "\(summary.interruptions)")
                metric("Focused today", FocusTheme.duration(model.statistics.today))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .focusCard()

            Button("Start Another Session", action: model.startSetup)
                .buttonStyle(FocusButtonStyle())
                .accessibilityIdentifier("start-another")
            Button("Return to Home", action: model.returnHome)
                .buttonStyle(FocusButtonStyle(primary: false))
                .accessibilityIdentifier("return-home")
        }
        .onAppear {
            if reduceMotion { appeared = true }
            else { withAnimation(.spring(response: 0.45, dampingFraction: 0.65)) { appeared = true } }
        }
    }

    private var resultTitle: String {
        switch summary.phase {
        case .completed: "Session complete"
        case .interrupted: "Session interrupted"
        default: "Session ended"
        }
    }

    private func metric(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label).foregroundStyle(.white.opacity(0.78))
            Spacer()
            Text(value).fontWeight(.semibold)
        }
        .accessibilityElement(children: .combine)
    }
}

private struct SessionStage<Background: View, Content: View>: View {
    let background: Background
    @ViewBuilder let content: () -> Content

    var body: some View {
        GeometryReader { geometry in
            ScrollView {
                VStack(spacing: 15) { content() }
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: 430)
                    .padding(24)
                    .frame(minHeight: geometry.size.height, alignment: .center)
                    .frame(maxWidth: .infinity)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .background(background.ignoresSafeArea())
        .foregroundStyle(.white)
        .environment(\.colorScheme, .dark)
    }
}

private struct CountdownRing: View {
    let remaining: TimeInterval
    let duration: TimeInterval
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            Circle().stroke(.white.opacity(0.23), lineWidth: 8)
            Circle()
                .trim(from: 0, to: min(1, max(0, remaining / duration)))
                .stroke(.white, style: StrokeStyle(lineWidth: 8, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(reduceMotion ? nil : .linear(duration: 0.25), value: remaining)
            VStack(spacing: 6) {
                Text(FocusTheme.time(remaining))
                    .font(.system(size: 54, weight: .semibold, design: .rounded).monospacedDigit())
                    .minimumScaleFactor(0.45)
                    .lineLimit(1)
                Eyebrow("TIME REMAINING", tint: .white.opacity(0.88))
            }
            .padding(23)
        }
        .frame(width: 225, height: 225)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Time remaining")
        .accessibilityValue(FocusTheme.time(remaining))
        .accessibilityIdentifier("focus-countdown")
    }
}

private struct EndSessionButton: View {
    let end: () -> Void
    @State private var confirming = false

    var body: some View {
        Button("End Session") { confirming = true }
            .buttonStyle(FocusButtonStyle(primary: false))
            .accessibilityIdentifier("end-session")
            .confirmationDialog("End this focus session?", isPresented: $confirming, titleVisibility: .visible) {
                Button("End session now", role: .destructive, action: end)
                Button("Keep focusing", role: .cancel) {}
            } message: {
                Text("Any Focus Zone restrictions are removed, and elapsed focus time is saved.")
            }
    }
}
