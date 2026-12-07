package app.focuszone.domain.repository

import app.focuszone.core.FocusSession
import app.focuszone.core.SessionStatus
import app.focuszone.domain.model.FocusSessionRecord
import app.focuszone.domain.model.PersistedSession
import kotlinx.coroutines.flow.Flow

interface FocusSessionRepository {
    fun observeHistory(): Flow<List<FocusSessionRecord>>
    fun observeActive(): Flow<PersistedSession?>
    suspend fun active(): PersistedSession?
    suspend fun save(session: FocusSession)
    suspend fun finish(
        session: FocusSession,
        status: SessionStatus,
        actualDurationMs: Long,
        endEpochMs: Long,
    )

    suspend fun deleteAll()
}
