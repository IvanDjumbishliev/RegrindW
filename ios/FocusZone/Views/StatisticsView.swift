import Charts
import SwiftUI

struct StatisticsView: View {
    let statistics: FocusStatistics
    let records: [SessionSummary]
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 15) {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: typeSize.isAccessibilitySize ? 185 : 132))],
                          spacing: 10) {
                    metric("Today", FocusTheme.duration(statistics.today), symbol: "sun.max")
                    metric("This week", FocusTheme.duration(statistics.week), symbol: "chart.bar")
                    metric("This month", FocusTheme.duration(statistics.month), symbol: "calendar")
                    metric("Current streak", "\(statistics.streak) days", symbol: "bolt")
                    metric("Completed", "\(statistics.completed)", symbol: "checkmark.circle")
                    metric("Interrupted", "\(statistics.interrupted)", symbol: "pause.circle")
                    metric("Average completed", FocusTheme.duration(statistics.averageCompleted), symbol: "clock")
                }
                weeklyChart
                calendar
                history
            }
            .padding(20)
            .frame(maxWidth: 680)
            .frame(maxWidth: .infinity)
        }
        .background(FocusTheme.background.ignoresSafeArea())
        .navigationTitle("Statistics")
    }

    private func metric(_ label: String, _ value: String, symbol: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: symbol).foregroundStyle(FocusTheme.overline).accessibilityHidden(true)
            Text(value).font(.title3.bold().monospacedDigit())
            Text(label).font(.footnote).foregroundStyle(FocusTheme.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .focusCard()
        .accessibilityElement(children: .combine)
    }

    private var weeklyChart: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Weekly focus").font(.headline).accessibilityAddTraits(.isHeader)
            Chart(statistics.weekDays) { day in
                BarMark(x: .value("Day", day.date, unit: .day), y: .value("Focus minutes", day.seconds / 60))
                    .foregroundStyle(FocusTheme.bright.gradient)
                    .accessibilityLabel(Text(day.date, format: .dateTime.weekday(.wide)))
                    .accessibilityValue(Text(FocusTheme.duration(day.seconds)))
            }
            .chartXAxis {
                AxisMarks(values: statistics.weekDays.map(\.date)) {
                    AxisValueLabel(format: .dateTime.weekday(.narrow))
                }
            }
            .chartYScale(domain: 0...max(15, (statistics.weekDays.map(\.seconds).max() ?? 0) / 60))
            .frame(height: 158)
        }
        .focusCard()
    }

    private var calendar: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let date = statistics.monthDays.first?.date {
                Text(date, format: .dateTime.month(.wide).year())
                    .font(.headline).accessibilityAddTraits(.isHeader)
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 5) {
                ForEach(0..<statistics.monthOffset, id: \.self) { _ in
                    Color.clear.frame(height: 29).accessibilityHidden(true)
                }
                ForEach(statistics.monthDays) { day in
                    Text("\(Calendar.current.component(.day, from: day.date))")
                        .font(.caption2.weight(.semibold))
                        .minimumScaleFactor(0.55)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, minHeight: 29)
                        .foregroundStyle(day.seconds > 0 ? .white : .primary)
                        .background(day.seconds > 0 ? FocusTheme.primary : FocusTheme.background,
                                    in: RoundedRectangle(cornerRadius: 6))
                        .accessibilityLabel(Text(day.date, format: .dateTime.weekday().month().day()))
                        .accessibilityValue(FocusTheme.duration(day.seconds))
                }
            }
            Text("Blue cells mark days with saved focus time.")
                .font(.caption).foregroundStyle(FocusTheme.secondary)
        }
        .focusCard()
    }

    private var history: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Session history").font(.headline).accessibilityAddTraits(.isHeader)
            if records.isEmpty {
                Text("Your sessions will appear here.").foregroundStyle(FocusTheme.secondary)
            } else {
                ForEach(records) { record in
                    VStack(alignment: .leading, spacing: 5) {
                        HStack(alignment: .top) {
                            Text(record.startedAt, format: .dateTime.month(.abbreviated).day().hour().minute())
                                .font(.subheadline.weight(.semibold))
                            Spacer(minLength: 10)
                            Text(FocusTheme.duration(record.focusedSeconds)).font(.subheadline.weight(.medium))
                        }
                        Text("\(record.mode.title) · \(record.phase.rawValue.capitalized) · \(record.interruptions) interruptions")
                            .font(.caption).foregroundStyle(FocusTheme.secondary)
                        Divider().accessibilityHidden(true)
                    }
                    .accessibilityElement(children: .combine)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .focusCard()
    }
}
