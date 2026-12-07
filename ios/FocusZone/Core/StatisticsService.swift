import Foundation

struct FocusDay: Identifiable, Equatable {
    let date: Date
    let seconds: TimeInterval
    var id: Date { date }
}

struct FocusStatistics: Equatable {
    let today: TimeInterval
    let week: TimeInterval
    let month: TimeInterval
    let completed: Int
    let interrupted: Int
    let averageCompleted: TimeInterval
    let streak: Int
    let weekDays: [FocusDay]
    let monthDays: [FocusDay]
    let monthOffset: Int
}

struct StatisticsService {
    var calendar = Calendar.current

    func calculate(_ records: [SessionSummary], now: Date) -> FocusStatistics {
        let today = calendar.startOfDay(for: now)
        let weekInterval = calendar.dateInterval(of: .weekOfYear, for: now)
        let monthInterval = calendar.dateInterval(of: .month, for: now)
        let completed = records.filter { $0.phase == .completed }
        let completedDays = Set(completed.map { calendar.startOfDay(for: $0.startedAt) })
        let byDay = Dictionary(grouping: records) { calendar.startOfDay(for: $0.startedAt) }
            .mapValues { $0.reduce(0) { $0 + $1.focusedSeconds } }
        let weekDays = days(in: weekInterval, totals: byDay)
        let monthDays = days(in: monthInterval, totals: byDay)
        let offset = monthInterval.map {
            (calendar.component(.weekday, from: $0.start) - calendar.firstWeekday + 7) % 7
        } ?? 0
        return FocusStatistics(
            today: byDay[today, default: 0],
            week: weekDays.reduce(0) { $0 + $1.seconds },
            month: monthDays.reduce(0) { $0 + $1.seconds },
            completed: completed.count,
            interrupted: records.filter { $0.phase == .interrupted }.count,
            averageCompleted: completed.isEmpty ? 0
                : completed.reduce(0) { $0 + $1.focusedSeconds } / Double(completed.count),
            streak: streak(endingNear: today, completedDays: completedDays),
            weekDays: weekDays, monthDays: monthDays, monthOffset: offset
        )
    }

    private func days(in interval: DateInterval?, totals: [Date: TimeInterval]) -> [FocusDay] {
        guard let interval else { return [] }
        var days: [FocusDay] = []
        var date = interval.start
        while date < interval.end {
            days.append(FocusDay(date: date, seconds: totals[date, default: 0]))
            guard let next = calendar.date(byAdding: .day, value: 1, to: date) else { break }
            date = next
        }
        return days
    }

    private func streak(endingNear today: Date, completedDays: Set<Date>) -> Int {
        var date = completedDays.contains(today) ? today : calendar.date(byAdding: .day, value: -1, to: today)
        var count = 0
        while let current = date, completedDays.contains(current) {
            count += 1
            date = calendar.date(byAdding: .day, value: -1, to: current)
        }
        return count
    }
}
