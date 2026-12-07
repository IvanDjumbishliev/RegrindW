package app.focuszone.data.repository

import app.focuszone.core.FocusSession
import app.focuszone.core.SessionStatus
import app.focuszone.data.db.FocusSessionDao
import app.focuszone.data.mapper.toEntity
import app.focuszone.data.mapper.toPersisted
import app.focuszone.data.mapper.toRecord
import app.focuszone.domain.model.FocusSessionRecord
import app.focuszone.domain.model.PersistedSession
import app.focuszone.domain.repository.FocusSessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FocusSessionRepositoryImpl @Inject constructor(
    private val dao: FocusSessionDao,
) : FocusSessionRepository {

    override fun observeHistory(): Flow<List<FocusSessionRecord>> =
        dao.observeHistory().map { entities -> entities.map { it.toRecord() } }

    override fun observeActive(): Flow<PersistedSession?> =
        dao.observeActive().map { it?.toPersisted() }

    override suspend fun active(): PersistedSession? = dao.active()?.toPersisted()

    override suspend fun save(session: FocusSession) {
        dao.upsert(session.toEntity())
    }

    override suspend fun finish(
        session: FocusSession,
        status: SessionStatus,
        actualDurationMs: Long,
        endEpochMs: Long,
    ) {
        require(status != SessionStatus.ACTIVE) { "A finished session cannot be ACTIVE" }
        dao.upsert(
            session.toEntity(
                status = status,
                actualDurationMs = actualDurationMs,
                endEpochMs = endEpochMs,
            ),
        )
    }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }
}
