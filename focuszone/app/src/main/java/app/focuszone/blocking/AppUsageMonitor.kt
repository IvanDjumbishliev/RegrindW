package app.focuszone.blocking

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUsageMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val appOps = context.getSystemService(AppOpsManager::class.java)
    private val usageStats = context.getSystemService(UsageStatsManager::class.java)

    fun hasUsageAccess(): Boolean {
        val mode = appOps?.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Returns the most recent foreground package. Polling is intentionally low-frequency (the
     * service calls this every couple of seconds) and only used while a session is running.
     */
    fun foregroundPackage(): String? {
        if (!hasUsageAccess()) return null
        val manager = usageStats ?: return null
        val end = System.currentTimeMillis()
        val begin = end - 15_000L
        val events = try {
            manager.queryEvents(begin, end) ?: return null
        } catch (_: SecurityException) {
            return null
        }
        val event = UsageEvents.Event()
        var lastPackage: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val foreground = event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED)
            if (foreground && !event.packageName.isNullOrBlank()) {
                lastPackage = event.packageName
            } else if (event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND &&
                event.packageName == lastPackage
            ) {
                lastPackage = null
            }
        }
        return lastPackage
    }
}
