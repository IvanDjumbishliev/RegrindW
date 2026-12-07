import FamilyControls
import SwiftUI

@main
@MainActor
struct FocusZoneApp: App {
    private let model: FocusViewModel?
    private let readOnlyHistory: Bool

    init() {
        #if DEBUG
        let demo = ProcessInfo.processInfo.arguments.contains("-focus-zone-preview")
        #else
        let demo = false
        #endif
        let primary = try? PersistenceService(inMemory: demo)
        let persistence = primary ?? (try? PersistenceService(inMemory: true))
        readOnlyHistory = primary == nil && persistence != nil
        if let persistence {
            #if DEBUG
            if demo {
                model = FocusViewModel(persistence: persistence, blocker: PreviewBlockingService(),
                                       motion: PreviewMotionService(), isDemo: true)
            } else {
                model = FocusViewModel(persistence: persistence, blocker: AppBlockingService(),
                                       motion: MotionDetectionService(), isDemo: false)
            }
            #else
            model = FocusViewModel(persistence: persistence, blocker: AppBlockingService(),
                                   motion: MotionDetectionService(), isDemo: false)
            #endif
        } else {
            model = nil
        }
    }

    var body: some Scene {
        WindowGroup {
            if let model {
                FocusRootView(model: model, readOnlyHistory: readOnlyHistory)
            } else {
                ContentUnavailableView("Storage isn’t available", systemImage: "externaldrive.badge.exclamationmark",
                                       description: Text("Free some storage, then close and reopen Focus Zone."))
            }
        }
    }
}

private struct FocusRootView: View {
    @ObservedObject var model: FocusViewModel
    let readOnlyHistory: Bool
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        content
            .tint(FocusTheme.overline)
            .preferredColorScheme(appearance)
            .animation(reduceMotion ? nil : .easeInOut(duration: 0.22), value: model.phase)
            .onChange(of: scenePhase, initial: true) { _, phase in model.sceneChanged(phase) }
            .task { await model.runClock() }
            .alert("Focus Zone", isPresented: Binding(get: { model.message != nil },
                                                      set: { if !$0 { model.dismissMessage() } })) {
                Button("OK", action: model.dismissMessage)
            } message: {
                Text(model.message ?? "")
            }
    }

    @ViewBuilder private var content: some View {
        if readOnlyHistory {
            ContentUnavailableView("Focus history isn’t available", systemImage: "externaldrive.badge.exclamationmark",
                                   description: Text("Close and reopen the app to retry. Focus Zone won’t start a session until local storage is available."))
        } else if model.isSettingUp {
            ARSetupView(model: model, ar: model.ar)
        } else if let session = model.session {
            switch session.phase {
            case .lockedIn: LockedInView(model: model, session: session)
            case .warning, .movementDetected, .resuming: WarningView(model: model, session: session)
            case .completed, .interrupted, .cancelled:
                if let summary = session.summary { SessionResultView(model: model, summary: summary) }
                else { tabs }
            default: tabs
            }
        } else {
            tabs
        }
    }

    private var tabs: some View {
        TabView {
            NavigationStack { DashboardView(model: model) }
                .tabItem { Label("Focus", systemImage: "viewfinder") }
            NavigationStack { StatisticsView(statistics: model.statistics, records: model.records) }
                .tabItem { Label("Statistics", systemImage: "chart.bar") }
            NavigationStack { SettingsView(model: model) }
                .tabItem { Label("Settings", systemImage: "gearshape") }
        }
    }

    private var appearance: ColorScheme? {
        switch model.settings.appearance {
        case .dark: .dark
        case .light: .light
        case .system: nil
        }
    }
}
