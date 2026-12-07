import Foundation
import SwiftData

@Model
final class SessionRecord {
    @Attribute(.unique) var id: UUID
    var startedAt: Date
    var endedAt: Date
    var plannedSeconds: TimeInterval
    var focusedSeconds: TimeInterval
    var interruptions: Int
    var outcome: String
    var mode: String

    init(_ summary: SessionSummary) {
        id = summary.id
        startedAt = summary.startedAt
        endedAt = summary.endedAt
        plannedSeconds = summary.plannedSeconds
        focusedSeconds = summary.focusedSeconds
        interruptions = summary.interruptions
        outcome = summary.phase.rawValue
        mode = summary.mode.rawValue
    }

    var summary: SessionSummary {
        SessionSummary(id: id, startedAt: startedAt, endedAt: endedAt,
                       plannedSeconds: plannedSeconds, focusedSeconds: focusedSeconds,
                       interruptions: interruptions, phase: FocusPhase(rawValue: outcome) ?? .interrupted,
                       mode: FocusMode(rawValue: mode) ?? .standard)
    }
}
