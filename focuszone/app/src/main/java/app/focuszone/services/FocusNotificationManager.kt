package app.focuszone.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.focuszone.MainActivity
import app.focuszone.R
import app.focuszone.blocking.DistractionActivity
import app.focuszone.core.FocusSession
import app.focuszone.core.SessionPhase
import app.focuszone.domain.repository.SettingsRepository
import app.focuszone.util.formatFocusTime
import app.focuszone.util.formatTimer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FocusNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {
    companion object {
        const val CHANNEL_SESSION = "focus_session"
        const val CHANNEL_ALERTS = "focus_alerts"
        const val CHANNEL_COMPLETE = "focus_complete"

        const val ONGOING_ID = 41
        const val WARNING_ID = 42
        const val COMPLETE_ID = 43
        const val DISTRACTION_ID = 44
        const val PLACEMENT_ID = 45
    }

    private val manager = context.getSystemService(NotificationManager::class.java)
    private val packageManager = context.packageManager

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || manager == null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SESSION,
                context.getString(R.string.notification_channel_session),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(R.string.notification_channel_alerts),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(false)
                setShowBadge(true)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_COMPLETE,
                context.getString(R.string.notification_channel_complete),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                setShowBadge(true)
            },
        )
    }

    fun ongoing(session: FocusSession?, remainingMs: Long): Notification {
        val phase = session?.phase
        val title: String
        val text: String
        val progress: Int?
        when (phase) {
            is SessionPhase.LockedIn,
            is SessionPhase.Resuming,
            -> {
                title = "Locked in"
                text = "${formatTimer(remainingMs)} remaining · keep your phone still"
                progress = progressOf(session)
            }
            is SessionPhase.Warning,
            is SessionPhase.MovementDetected,
            -> {
                title = "No phone allowed"
                text = "Put your phone back to continue focusing"
                progress = null
            }
            is SessionPhase.AwaitingPlacement -> {
                title = "Place your phone face-down"
                text = "Two seconds of stillness starts the focus session"
                progress = null
            }
            is SessionPhase.ScanningSurface,
            is SessionPhase.ZonePlaced,
            -> {
                title = "Set up your focus zone"
                text = "Finish placing the holographic zone"
                progress = null
            }
            else -> {
                title = "Focus Zone"
                text = "Preparing your focus session"
                progress = null
            }
        }

        return base(CHANNEL_SESSION, title, text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(1000, progress ?: 0, progress == null)
            .apply {
                if (phase is SessionPhase.Warning || phase is SessionPhase.MovementDetected) {
                    setSubText(subTextFor(session))
                }
            }
            .addAction(R.drawable.ic_stat_focus, "End session", endPendingIntent())
            .build()
    }

    fun showWarning(session: FocusSession?) {
        if (session == null) return
        val remaining = session.chancesRemaining
        val chanceText = when {
            session.mode == app.focuszone.core.FocusMode.GENTLE -> "Gentle mode · unlimited chances"
            remaining == 1 -> "1 chance left"
            else -> "$remaining chances left"
        }
        val notification = base(CHANNEL_ALERTS, "No phone allowed", "Put your phone back to continue focusing.")
            .setSubText(chanceText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(mainPendingIntent())
            .build()
        notifyIfAllowed(WARNING_ID, notification)
    }

    fun showPlacementReminder() {
        val notification = base(
            CHANNEL_ALERTS,
            "Place your phone face-down",
            "Keep it still for two seconds to lock in.",
        )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(mainPendingIntent())
            .build()
        notifyIfAllowed(PLACEMENT_ID, notification)
    }

    fun showComplete(session: FocusSession) {
        val phase = session.phase
        val title = when (phase) {
            is SessionPhase.Completed -> "Focus session complete"
            is SessionPhase.Interrupted -> "Session interrupted"
            else -> "Session ended"
        }
        val duration = when (phase) {
            is SessionPhase.Completed -> phase.durationMs
            is SessionPhase.Interrupted -> phase.durationMs
            is SessionPhase.Cancelled -> phase.durationMs
            else -> 0L
        }
        val text = buildString {
            append("You focused for ${formatFocusTime(duration)}")
            if (session.interruptions > 0) {
                append(" · ${session.interruptions} interruption")
                if (session.interruptions != 1) append("s")
            }
        }
        val notification = base(CHANNEL_COMPLETE, title, text)
            .setAutoCancel(true)
            .setContentIntent(mainPendingIntent())
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        notifyIfAllowed(COMPLETE_ID, notification)
    }

    fun showDistraction(packageLabel: String, remainingMs: Long) {
        val notification = base(
            CHANNEL_ALERTS,
            "Stay focused",
            "$packageLabel is on your watched apps list.",
        )
            .setSubText("${formatTimer(remainingMs)} remaining")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(distractionPendingIntent())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(R.drawable.ic_stat_focus, "Return to focus", mainPendingIntent())
            .addAction(R.drawable.ic_stat_focus, "End session", endPendingIntent())
            .build()
        notifyIfAllowed(DISTRACTION_ID, notification)
    }

    fun cancelWarning() = manager?.cancel(WARNING_ID)

    fun cancelPlacement() = manager?.cancel(PLACEMENT_ID)

    fun cancelDistraction() = manager?.cancel(DISTRACTION_ID)

    fun cancelComplete() = manager?.cancel(COMPLETE_ID)

    private fun base(channel: String, title: String, text: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setColor(ContextCompat.getColor(context, R.color.focus_blue))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setWhen(0)
            .setShowWhen(false)
            .setContentIntent(mainPendingIntent())

    private fun subTextFor(session: FocusSession?): String {
        if (session == null) return ""
        return when {
            session.mode == app.focuszone.core.FocusMode.GENTLE -> "Gentle mode · unlimited chances"
            session.chancesRemaining == 1 -> "1 chance left"
            else -> "${session.chancesRemaining} chances left"
        }
    }

    private fun progressOf(session: FocusSession?): Int {
        if (session == null || session.plannedDurationMs <= 0) return 0
        val remaining = session.phase.let {
            when (it) {
                is SessionPhase.LockedIn -> (it.deadlineElapsedRealtimeMs - android.os.SystemClock.elapsedRealtime())
                else -> session.plannedDurationMs
            }
        }.coerceAtLeast(0)
        return ((remaining.toDouble() / session.plannedDurationMs) * 1000).toInt().coerceIn(0, 1000)
    }

    private fun notifyIfAllowed(id: Int, notification: Notification) {
        if (!settingsRepository.settings.value.notificationsEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private fun mainPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            10,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun distractionPendingIntent(): PendingIntent {
        val intent = Intent(context, DistractionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            11,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun endPendingIntent(): PendingIntent {
        val intent = Intent(context, FocusForegroundService::class.java)
            .setAction(FocusForegroundService.ACTION_END)
        return PendingIntent.getService(
            context,
            12,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
