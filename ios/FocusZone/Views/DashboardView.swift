import FamilyControls
import SwiftUI

struct DashboardView: View {
    @ObservedObject var model: FocusViewModel
    @State private var showsAppSettings = false
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                header
                hero
                durationCard
                modeCard
                dailySummary
            }
            .frame(maxWidth: 620)
            .padding(20)
            .frame(maxWidth: .infinity)
        }
        .background(FocusTheme.background.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .sheet(isPresented: $showsAppSettings) {
            NavigationStack {
                AppRestrictionsView(model: model)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Done") { showsAppSettings = false }
                        }
                    }
            }
        }
    }

    private var header: some View {
        HStack(spacing: 12) {
            FocusLogo()
            VStack(alignment: .leading, spacing: 3) {
                Text("Focus Zone").font(.title2.bold()).accessibilityAddTraits(.isHeader)
                Text("A space for undivided attention.")
                    .font(.subheadline)
                    .foregroundStyle(FocusTheme.secondary)
            }
        }
        .padding(.bottom, 4)
    }

    private var hero: some View {
        VStack(alignment: .leading, spacing: 12) {
            Eyebrow("READY TO FOCUS", tint: Color(red: 0.72, green: 0.83, blue: 1))
            Text("Make space\nfor focus.")
                .font(.largeTitle.weight(.bold))
                .accessibilityAddTraits(.isHeader)
            Text("Place a zone on your desk, set down your phone, and settle into your work.")
                .font(.subheadline)
                .foregroundStyle(Color.white.opacity(0.82))
            Button(action: model.startSetup) {
                Label("Start Focus", systemImage: "viewfinder")
            }
            .buttonStyle(FocusButtonStyle())
            .accessibilityIdentifier("start-focus")
        }
        .foregroundStyle(.white)
        .padding(20)
        .background {
            RoundedRectangle(cornerRadius: 24).fill(
                LinearGradient(colors: [Color(red: 0.08, green: 0.18, blue: 0.41), Color(red: 0.025, green: 0.048, blue: 0.10)],
                               startPoint: .topTrailing, endPoint: .bottomLeading)
            )
        }
        .overlay(alignment: .topTrailing) {
            Image(systemName: "scope")
                .font(.system(size: 62, weight: .ultraLight))
                .foregroundStyle(.white.opacity(0.20))
                .padding(20)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }

    private var durationCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Eyebrow("01  /  DURATION")
            Stepper(value: $model.settings.minutes, in: FocusSettings.durationRange) {
                Text("\(model.settings.minutes) minutes")
                    .font(.title3.bold().monospacedDigit())
            }
            .accessibilityLabel("Session duration")
            .accessibilityValue("\(model.settings.minutes) minutes")
            .accessibilityIdentifier("custom-duration")
            LazyVGrid(columns: [GridItem(.adaptive(minimum: typeSize.isAccessibilitySize ? 84 : 48))], spacing: 7) {
                ForEach(FocusSettings.presets, id: \.self) { minutes in
                    Button {
                        model.settings.minutes = minutes
                    } label: {
                        Text("\(minutes)")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity, minHeight: 44)
                            .foregroundStyle(model.settings.minutes == minutes ? .white : .primary)
                            .background(model.settings.minutes == minutes ? FocusTheme.primary : FocusTheme.background,
                                        in: RoundedRectangle(cornerRadius: 12))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(minutes) minute preset")
                    .accessibilityAddTraits(model.settings.minutes == minutes ? .isSelected : [])
                }
            }
        }
        .focusCard()
    }

    private var modeCard: some View {
        VStack(alignment: .leading, spacing: 11) {
            Eyebrow("02  /  FOCUS MODE")
            Picker("Focus mode", selection: $model.settings.mode) {
                ForEach(FocusMode.allCases) { mode in Text(mode.title).tag(mode) }
            }
            .pickerStyle(.segmented)
            Text(model.settings.mode.description).font(.subheadline).foregroundStyle(FocusTheme.secondary)
            Button { showsAppSettings = true } label: {
                Label("App restrictions", systemImage: "shield")
                    .frame(minHeight: 44, alignment: .leading)
            }
            .accessibilityIdentifier("app-restrictions")
        }
        .focusCard()
    }

    private var dailySummary: some View {
        VStack(alignment: .leading, spacing: 12) {
            Eyebrow("YOUR PROGRESS")
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .top, spacing: 20) { summaryItems }
                VStack(alignment: .leading, spacing: 12) { summaryItems }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .focusCard()
    }

    @ViewBuilder private var summaryItems: some View {
        let summary = model.statistics
        metric(FocusTheme.duration(summary.today), "Today")
        metric("\(summary.completed)", "Completed")
        metric("\(summary.streak)d", "Current streak")
    }

    private func metric(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(value).font(.title3.weight(.bold).monospacedDigit())
            Text(label).font(.caption).foregroundStyle(FocusTheme.secondary)
        }
        .accessibilityElement(children: .combine)
    }
}

struct SettingsView: View {
    @ObservedObject var model: FocusViewModel

    var body: some View {
        Form {
            Section("Experience") {
                Picker("Appearance", selection: $model.settings.appearance) {
                    ForEach(Appearance.allCases) { Text($0.rawValue.capitalized).tag($0) }
                }
                Picker("Default focus mode", selection: $model.settings.mode) {
                    ForEach(FocusMode.allCases) { Text($0.title).tag($0) }
                }
                Toggle("Deadline notification", isOn: Binding(
                    get: { model.settings.completionNotifications },
                    set: { enabled in Task { await model.setNotifications(enabled) } }
                ))
            }
            Section {
                Stepper(value: $model.settings.chances, in: 1...5) {
                    Text("\(model.settings.chances) movement chances")
                }
                VStack(alignment: .leading) {
                    Text("Motion sensitivity")
                    Slider(value: $model.settings.motionSensitivity, in: 0.7...1.4, step: 0.1)
                        .accessibilityLabel("Motion sensitivity")
                        .accessibilityValue(model.settings.motionSensitivity.formatted(.percent))
                }
            } header: {
                Text("Movement")
            } footer: {
                Text("Gentle mode gives reminders without using chances. Motion checks only run while Focus Zone can access the sensors.")
            }
            Section("Screen Time") {
                NavigationLink("App restrictions") { AppRestrictionsView(model: model) }
            }
            Section("Privacy") {
                Label("Session history is stored on this device.", systemImage: "iphone")
                Label("Camera frames and motion samples aren’t saved.", systemImage: "hand.raised")
            }
        }
        .scrollContentBackground(.hidden)
        .background(FocusTheme.background)
        .navigationTitle("Settings")
    }
}

struct AppRestrictionsView: View {
    @ObservedObject var model: FocusViewModel
    @State private var showingPicker = false

    var body: some View {
        Form {
            Section {
                Label(status, systemImage: "shield").accessibilityIdentifier("screen-time-status")
                if model.authorization == .approved {
                    Button("Choose apps, categories or websites") { showingPicker = true }
                        .accessibilityIdentifier("choose-blocked-apps")
                    if model.selectionCount > 0 {
                        Button("Clear selection", role: .destructive) {
                            model.selection = FamilyActivitySelection(includeEntireCategory: true)
                        }
                    }
                } else if model.authorization != .unavailable {
                    Button(model.authorizing ? "Requesting…" : "Allow Screen Time access") {
                        Task { await model.requestAppAccess() }
                    }
                    .disabled(model.authorizing)
                }
            } footer: {
                Text("Strict mode uses Apple’s Screen Time controls during your session. "
                     + "Choose distractions only and leave essential apps available.")
            }
            Section("Ending a session") {
                Text("End the session in Focus Zone or on its Screen Time shield. Focus Zone removes only the restrictions it applied.")
            }
        }
        .scrollContentBackground(.hidden)
        .background(FocusTheme.background)
        .navigationTitle("App restrictions")
        .familyActivityPicker(isPresented: $showingPicker, selection: $model.selection)
    }

    private var status: String {
        switch model.authorization {
        case .unavailable: "Screen Time unavailable on this device."
        case .notDetermined: "Screen Time access hasn’t been requested."
        case .denied: "Screen Time access is off."
        case .approved: "\(model.selectionCount) apps, categories or websites selected."
        }
    }
}
