package app.focuszone.domain.repository

import app.focuszone.core.FocusStatistics
import app.focuszone.domain.model.FocusSessionRecord
import kotlinx.coroutines.flow.Flow

interface StatisticsRepository {
    val history: Flow<List<FocusSessionRecord>>
    fun statistics(): Flow<FocusStatistics>
    suspend fun deleteAll()
}
