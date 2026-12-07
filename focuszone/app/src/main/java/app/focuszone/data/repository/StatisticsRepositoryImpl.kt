package app.focuszone.data.repository

import app.focuszone.core.FocusRecord
import app.focuszone.core.FocusStatistics
import app.focuszone.core.StatisticsCalculator
import app.focuszone.domain.model.FocusSessionRecord
import app.focuszone.domain.repository.FocusSessionRepository
import app.focuszone.domain.repository.StatisticsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StatisticsRepositoryImpl @Inject constructor(
    private val sessionRepository: FocusSessionRepository,
) : StatisticsRepository {

    override val history: Flow<List<FocusSessionRecord>> = sessionRepository.observeHistory()

    override fun statistics(): Flow<FocusStatistics> = history.map { records ->
        StatisticsCalculator.compute(
            records = records.map {
                FocusRecord(
                    startEpochMs = it.startEpochMs,
                    endEpochMs = it.endEpochMs,
                    plannedDurationMs = it.plannedDurationMs,
                    actualDurationMs = it.actualDurationMs,
                    interruptions = it.interruptions,
                    status = it.status,
                    mode = it.mode,
                )
            },
            now = Instant.now(),
            zone = ZoneId.systemDefault(),
        )
    }

    override suspend fun deleteAll() {
        sessionRepository.deleteAll()
    }
}
