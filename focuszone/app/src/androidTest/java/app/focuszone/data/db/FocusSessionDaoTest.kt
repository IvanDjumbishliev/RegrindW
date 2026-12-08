package app.focuszone.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusSessionDaoTest {
    private lateinit var database: FocusZoneDatabase
    private lateinit var dao: FocusSessionDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FocusZoneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.focusSessionDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entity(id: String, status: String) = FocusSessionEntity(
        id = id,
        startEpochMs = 1_000L,
        endEpochMs = null,
        plannedDurationMs = 25 * 60_000L,
        actualDurationMs = 0L,
        interruptionCount = 0,
        chancesUsed = 0,
        chanceLimit = 2,
        mode = "STANDARD",
        status = status,
        phase = "LockedIn",
        zonePlaced = true,
        timerOnly = false,
        lockStartedAtEpochMs = 2_000L,
        deadlineEpochMs = 1_502_000L,
        selectedPackages = "com.example.social",
        createdAtEpochMs = 1_000L,
    )

    @Test
    fun activeRowIsUniqueByQueryAndHiddenFromHistory() = runBlocking {
        dao.upsert(entity("active", "ACTIVE"))
        dao.upsert(entity("done", "COMPLETED"))

        assertEquals("active", dao.active()?.id)
        val history = dao.observeHistory().first()
        assertEquals(listOf("done"), history.map { it.id })
    }

    @Test
    fun finishingReplacesTheActiveRow() = runBlocking {
        dao.upsert(entity("active", "ACTIVE"))
        dao.upsert(
            entity("active", "COMPLETED").copy(
                actualDurationMs = 25 * 60_000L,
                endEpochMs = 2_000_000L,
            ),
        )

        assertNull(dao.active())
        assertEquals("COMPLETED", dao.observeHistory().first().single().status)
    }

    @Test
    fun deleteAllClearsEverything() = runBlocking {
        dao.upsert(entity("active", "ACTIVE"))
        dao.upsert(entity("done", "INTERRUPTED"))
        dao.deleteAll()

        assertNull(dao.active())
        assertEquals(0, dao.observeHistory().first().size)
    }
}
