package app.focuszone.services

import android.content.Context
import android.os.SystemClock
import app.focuszone.core.ChancePolicy
import app.focuszone.core.FocusMode
import app.focuszone.core.FocusSession
import app.focuszone.core.FocusStateMachine
import app.focuszone.core.InterruptionReason
import app.focuszone.core.PickupOutcome
import app.focuszone.core.RecoveryAction
import app.focuszone.core.RecoveryPolicy
import app.focuszone.core.SessionPhase
import app.focuszone.core.SessionStatus
import app.focuszone.core.ZoneBoundary
import app.focuszone.di.ApplicationScope
import app.focuszone.domain.model.PersistedSession
import app.focuszone.domain.repository.FocusSessionRepository
import app.focuszone.domain.repository.SettingsRepository
import app.focuszone.sensors.MotionEvent
import app.focuszone.sensors.MotionStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the single active focus session, its timer, persistence and all state transitions.
 *
 * The timer uses elapsedRealtime while the process is alive and epoch deadlines for recovery, so
 * process death or wall-clock changes cannot extend a focus session silently.
 */
@Singleton
class FocusSessionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionRepository: FocusSessionRepository,
    private val settingsRepository: SettingsRepository,
    private val hapticManager: HapticManager,
    private val soundManager: SoundManager,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private sealed interface PersistOp {
        data class Save(val session: FocusSession) : PersistOp
        data class Finish(
            val session: FocusSession,
            val status: SessionStatus,
            val actualDurationMs: Long,
            val endEpochMs: Long,
        ) : PersistOp
    }

    private val _session = MutableStateFlow<FocusSession?>(null)
    val session: StateFlow<FocusSession?> = _session.asStateFlow()

    private val _remainingMs = MutableStateFlow(0L)
    val remainingMs: StateFlow<Long> = _remainingMs.asStateFlow()

    private val _restored = MutableStateFlow(false)
    val restored = _restored.asStateFlow()
    private val persistChannel = Channel<PersistOp>(Channel.UNLIMITED)
    private var tickerJob: Job? = null
    private var transitionJob: Job? = null
    private var zoneObservation: ZoneObservation? = null
    private var outsideSince: Long? = null

    private data class ZoneObservation(val sessionId: String, val inside: Boolean, val atMs: Long)

    private val settings get() = settingsRepository.settings.value

    init {
        appScope.launch(Dispatchers.IO) {
            for (operation in persistChannel) {
                runCatching {
                    when (operation) {
                        is PersistOp.Save -> sessionRepository.save(operation.session)
                        is PersistOp.Finish -> sessionRepository.finish(
                            session = operation.session,
                            status = operation.status,
                            actualDurationMs = operation.actualDurationMs,
                            endEpochMs = operation.endEpochMs,
                        )
                    }
                }
            }
        }
        appScope.launch {
            try {
                restore()
            } finally {
                _restored.value = true
            }
        }
    }

    suspend fun awaitRestored() {
        _restored.first { it }
    }

    private suspend fun restore() {
        val persisted = runCatching { sessionRepository.active() }.getOrNull()
        if (persisted == null) {
            _restored.value = true
            return
        }
        val nowEpoch = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val decision = RecoveryPolicy.decide(
            hasActiveSession = true,
            lockStartedAtEpochMs = persisted.lockStartedAtEpochMs,
            deadlineEpochMs = persisted.deadlineEpochMs,
            nowEpochMs = nowEpoch,
            wasWarning = persisted.phaseName in setOf("Warning", "MovementDetected"),
        )
        when (decision.action) {
            RecoveryAction.NONE -> Unit
            RecoveryAction.COMPLETE_EXPIRED -> {
                val restored = persisted.toRestoredSession(
                    phase = SessionPhase.LockedIn(nowElapsed),
                    deadlineElapsedRealtimeMs = nowElapsed,
                )
                finishCompleted(restored, actualDurationMs = restored.plannedDurationMs)
            }
            RecoveryAction.AWAITING_PLACEMENT -> {
                if (persisted.phaseName == "AwaitingPlacement") {
                    _session.value = persisted.toRestoredSession(
                        phase = SessionPhase.AwaitingPlacement(nowElapsed),
                        deadlineElapsedRealtimeMs = null,
                    )
                } else {
                    // The AR anchor cannot be reconstructed after a process death. Do not leave
                    // an active row that can never become a valid session.
                    runCatching {
                        sessionRepository.finish(
                            session = persisted.toRestoredSession(
                                phase = SessionPhase.Cancelled(0),
                                deadlineElapsedRealtimeMs = null,
                            ),
                            status = SessionStatus.CANCELLED,
                            actualDurationMs = 0,
                            endEpochMs = nowEpoch,
                        )
                    }
                }
            }
            RecoveryAction.RESUME_LOCKED_IN -> {
                val phase = if (decision.remainingMs > 0) {
                    if (persisted.phaseName in setOf("Warning", "MovementDetected")) {
                        val remainingChances = (persisted.chanceLimit - persisted.chancesUsed)
                            .coerceAtLeast(0)
                        SessionPhase.Warning(remainingChances)
                    } else {
                        SessionPhase.LockedIn(nowElapsed + decision.remainingMs)
                    }
                } else {
                    SessionPhase.LockedIn(nowElapsed)
                }
                val restored = persisted.toRestoredSession(
                    phase = phase,
                    deadlineElapsedRealtimeMs = nowElapsed + decision.remainingMs,
                )
                _session.value = restored
                _remainingMs.value = decision.remainingMs
                startTicker()
            }
            RecoveryAction.RESET -> Unit
        }
        _restored.value = true
    }

    fun configure(
        durationMs: Long,
        mode: FocusMode = settings.focusMode,
    ): FocusSession {
        val existing = _session.value
        check(existing == null || existing.isFinished || existing.phase is SessionPhase.Idle) {
            "A focus session is already active"
        }
        transitionJob?.cancel()
        tickerJob?.cancel()
        val duration = durationMs.coerceIn(60_000L, 120 * 60_000L)
        val session = FocusSession(
            id = UUID.randomUUID().toString(),
            plannedDurationMs = duration,
            mode = mode,
            phase = SessionPhase.Configuring(duration, mode),
            startedAtEpochMs = System.currentTimeMillis(),
            chanceLimit = when (mode) {
                FocusMode.GENTLE -> Int.MAX_VALUE
                FocusMode.STANDARD -> settings.allowedChances.coerceIn(1, 5)
                FocusMode.STRICT -> (settings.allowedChances - 1).coerceIn(1, 4)
            },
            selectedPackages = settings.selectedPackages,
        )
        _session.value = session
        _remainingMs.value = duration
        persist(session)
        return session
    }

    fun beginScan() {
        val current = _session.value ?: return
        if (current.phase !is SessionPhase.Configuring) return
        updatePhase(current, SessionPhase.ScanningSurface)
    }

    fun zonePlaced() {
        val current = _session.value ?: return
        if (current.phase !is SessionPhase.ScanningSurface) return
        updatePhase(current.copy(zonePlaced = true), SessionPhase.ZonePlaced)
    }

    fun beginPlacementWithoutAr() {
        val current = _session.value ?: return
        if (current.phase !is SessionPhase.Configuring && current.phase !is SessionPhase.ScanningSurface) {
            return
        }
        updatePhase(
            current,
            SessionPhase.AwaitingPlacement(SystemClock.elapsedRealtime()),
        )
    }

    fun awaitPlacement() {
        val current = _session.value ?: return
        if (current.phase is SessionPhase.AwaitingPlacement) return
        if (current.phase !is SessionPhase.ZonePlaced) return
        updatePhase(
            current.copy(zonePlaced = true),
            SessionPhase.AwaitingPlacement(SystemClock.elapsedRealtime()),
        )
    }

    fun phonePlaced(timerOnly: Boolean = false) {
        val current = _session.value ?: return
        if (current.phase !is SessionPhase.AwaitingPlacement) return
        val nowEpoch = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val deadlineElapsed = nowElapsed + current.plannedDurationMs
        val deadlineEpoch = nowEpoch + current.plannedDurationMs
        val next = current.copy(
            phase = SessionPhase.LockedIn(deadlineElapsed),
            lockStartedAtEpochMs = nowEpoch,
            lockStartedAtElapsedRealtimeMs = nowElapsed,
            deadlineEpochMs = deadlineEpoch,
            deadlineElapsedRealtimeMs = deadlineElapsed,
            timerOnly = current.timerOnly || timerOnly,
        )
        FocusStateMachine.requireTransition(current.phase, next.phase)
        _session.value = next
        _remainingMs.value = current.plannedDurationMs
        persist(next)
        hapticManager.placement(settings.hapticsEnabled)
        soundManager.placement(settings.soundsEnabled)
        startTicker()
    }

    fun observeZone(sessionId: String, inside: Boolean?, motion: MotionStatus) {
        val current = _session.value ?: return
        if (current.id != sessionId || !current.zonePlaced || current.timerOnly || current.isFinished) return
        val now = SystemClock.elapsedRealtime()
        val previous = zoneObservation
        zoneObservation = inside?.let { ZoneObservation(sessionId, it, now) }
        when (inside) {
            null -> outsideSince = null
            true -> {
                outsideSince = null
                if (motion.isStableFaceDown) acceptPlacement()
            }
            false -> {
                if (previous?.sessionId != sessionId || previous.inside ||
                    now - previous.atMs > ZoneBoundary.MAX_READING_AGE_MS
                ) outsideSince = now
                if (now - (outsideSince ?: now) >= ZoneBoundary.EXIT_DEBOUNCE_MS) onPickup()
            }
        }
    }

    fun onMotionEvent(event: MotionEvent) {
        when (event) {
            is MotionEvent.Pickup -> onPickup()
            is MotionEvent.PlacementAccepted -> {
                val observation = zoneObservation
                val outside = observation != null && observation.sessionId == _session.value?.id &&
                    !observation.inside && SystemClock.elapsedRealtime() - observation.atMs <=
                    ZoneBoundary.MAX_READING_AGE_MS
                if (!outside) acceptPlacement()
            }
            is MotionEvent.ReturnedToRest -> Unit
        }
    }

    private fun acceptPlacement() {
        when (_session.value?.phase) {
            is SessionPhase.AwaitingPlacement -> phonePlaced()
            is SessionPhase.Warning -> phoneReturned()
            else -> Unit
        }
    }

    fun onPickup() {
        val current = _session.value ?: return
        if (current.phase !is SessionPhase.LockedIn || current.timerOnly) return
        val outcome = ChancePolicy.onPickup(
            mode = current.mode,
            chancesUsed = current.chancesUsed,
            chanceLimit = current.chanceLimit,
        )
        val chancesUsed = if (current.mode == FocusMode.GENTLE) {
            current.chancesUsed
        } else {
            current.chancesUsed + 1
        }
        val remaining = when (outcome) {
            is PickupOutcome.Warn -> outcome.chancesRemaining
            PickupOutcome.Interrupted -> 0
        }
        val movement = current.copy(
            phase = SessionPhase.MovementDetected(remaining),
            chancesUsed = chancesUsed,
            interruptions = current.interruptions + 1,
        )
        FocusStateMachine.requireTransition(current.phase, movement.phase)
        _session.value = movement
        persist(movement)

        transitionJob?.cancel()
        transitionJob = appScope.launch {
            delay(320)
            val latest = _session.value ?: return@launch
            if (latest.id != movement.id || latest.phase !is SessionPhase.MovementDetected) return@launch
            when (outcome) {
                is PickupOutcome.Interrupted -> finishInterrupted(latest, InterruptionReason.CHANCES_EXHAUSTED)
                is PickupOutcome.Warn -> {
                    val warning = latest.copy(phase = SessionPhase.Warning(outcome.chancesRemaining))
                    FocusStateMachine.requireTransition(latest.phase, warning.phase)
                    _session.value = warning
                    persist(warning)
                }
            }
        }
    }

    fun phoneReturned() {
        val current = _session.value ?: return
        if (current.phase !is SessionPhase.Warning) return
        val resuming = current.copy(phase = SessionPhase.Resuming)
        FocusStateMachine.requireTransition(current.phase, resuming.phase)
        _session.value = resuming
        persist(resuming)
        hapticManager.click(settings.hapticsEnabled)

        transitionJob?.cancel()
        transitionJob = appScope.launch {
            delay(600)
            val latest = _session.value ?: return@launch
            if (latest.id != resuming.id || latest.phase !is SessionPhase.Resuming) return@launch
            val remaining = remainingFor(latest)
            if (remaining <= 0) {
                finishCompleted(latest, actualDurationMs = latest.plannedDurationMs)
            } else {
                val locked = latest.copy(phase = SessionPhase.LockedIn(latest.deadlineElapsedRealtimeMs ?: 0))
                FocusStateMachine.requireTransition(latest.phase, locked.phase)
                _session.value = locked
                persist(locked)
            }
        }
    }

    fun cancelSession() {
        val current = _session.value ?: return
        if (current.isFinished) return
        if (current.phase is SessionPhase.Idle) return
        transitionJob?.cancel()
        tickerJob?.cancel()
        val actual = actualFocusedMs(current)
        val cancelled = current.copy(phase = SessionPhase.Cancelled(actual))
        FocusStateMachine.requireTransition(current.phase, cancelled.phase)
        _session.value = cancelled
        _remainingMs.value = 0
        persistFinish(cancelled, SessionStatus.CANCELLED, actual, System.currentTimeMillis())
        hapticManager.click(settings.hapticsEnabled)
    }

    fun completeSession() {
        val current = _session.value ?: return
        if (current.lockStartedAtEpochMs == null) {
            cancelSession()
            return
        }
        transitionJob?.cancel()
        tickerJob?.cancel()
        finishCompleted(current, actualFocusedMs(current))
    }

    fun reset() {
        val current = _session.value
        if (current != null && !current.isFinished && current.phase !is SessionPhase.Idle) {
            val actual = actualFocusedMs(current)
            persistFinish(
                current = current.copy(phase = SessionPhase.Cancelled(actual)),
                status = SessionStatus.CANCELLED,
                actual = actual,
                endEpoch = System.currentTimeMillis(),
            )
        }
        transitionJob?.cancel()
        tickerJob?.cancel()
        _session.value = null
        _remainingMs.value = 0
    }

    fun remainingFor(session: FocusSession): Long {
        val deadline = session.deadlineElapsedRealtimeMs ?: return session.plannedDurationMs
        return (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = appScope.launch {
            while (isActive) {
                val current = _session.value ?: break
                val remaining = remainingFor(current)
                _remainingMs.value = remaining
                if (remaining <= 0) {
                    if (current.phase is SessionPhase.LockedIn ||
                        current.phase is SessionPhase.Warning ||
                        current.phase is SessionPhase.MovementDetected ||
                        current.phase is SessionPhase.Resuming
                    ) {
                        finishCompleted(current, actualDurationMs = current.plannedDurationMs)
                    }
                    break
                }
                delay(250)
            }
        }
    }

    private fun finishCompleted(current: FocusSession, actualDurationMs: Long) {
        tickerJob?.cancel()
        transitionJob?.cancel()
        val completed = current.copy(phase = SessionPhase.Completed(actualDurationMs))
        if (FocusStateMachine.canTransition(current.phase, completed.phase)) {
            _session.value = completed
            _remainingMs.value = 0
            persistFinish(
                completed,
                SessionStatus.COMPLETED,
                actualDurationMs,
                System.currentTimeMillis(),
            )
            hapticManager.success(settings.hapticsEnabled)
            soundManager.success(settings.soundsEnabled)
        }
    }

    private fun finishInterrupted(current: FocusSession, reason: InterruptionReason) {
        tickerJob?.cancel()
        val actual = actualFocusedMs(current)
        val interrupted = current.copy(phase = SessionPhase.Interrupted(actual, reason))
        if (FocusStateMachine.canTransition(current.phase, interrupted.phase)) {
            _session.value = interrupted
            _remainingMs.value = 0
            persistFinish(interrupted, SessionStatus.INTERRUPTED, actual, System.currentTimeMillis())
        }
    }

    private fun actualFocusedMs(current: FocusSession): Long {
        val start = current.lockStartedAtElapsedRealtimeMs ?: return 0
        return (SystemClock.elapsedRealtime() - start).coerceIn(0L, current.plannedDurationMs)
    }

    private fun updatePhase(current: FocusSession, nextPhase: SessionPhase) {
        FocusStateMachine.requireTransition(current.phase, nextPhase)
        val next = current.copy(phase = nextPhase)
        _session.value = next
        persist(next)
    }

    private fun persist(session: FocusSession) {
        persistChannel.trySend(PersistOp.Save(session))
    }

    private fun persistFinish(
        current: FocusSession,
        status: SessionStatus,
        actual: Long,
        endEpoch: Long,
    ) {
        persistChannel.trySend(PersistOp.Finish(current, status, actual, endEpoch))
    }

    private fun PersistedSession.toRestoredSession(
        phase: SessionPhase,
        deadlineElapsedRealtimeMs: Long?,
    ): FocusSession = FocusSession(
        id = id,
        plannedDurationMs = plannedDurationMs,
        mode = mode,
        phase = phase,
        startedAtEpochMs = startedAtEpochMs,
        chanceLimit = chanceLimit,
        chancesUsed = chancesUsed,
        interruptions = interruptions,
        zonePlaced = zonePlaced,
        timerOnly = timerOnly,
        lockStartedAtEpochMs = lockStartedAtEpochMs,
        lockStartedAtElapsedRealtimeMs = deadlineElapsedRealtimeMs?.minus(plannedDurationMs),
        deadlineEpochMs = deadlineEpochMs,
        deadlineElapsedRealtimeMs = deadlineElapsedRealtimeMs,
        selectedPackages = selectedPackages,
    )
}
