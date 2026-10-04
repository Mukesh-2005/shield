package com.mukesh.shield

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

object UsageTracker {

    /**
     * Minutes [packageName] has spent in the foreground since local midnight today.
     * Always recomputed from scratch from UsageStatsManager - never cached - so it
     * survives our own process being killed or the phone rebooting.
     */
    fun todaysForegroundMinutes(context: Context, packageName: String): Long {
        val usageStatsManager = context.getSystemService(UsageStatsManager::class.java)
        val zone = ZoneId.systemDefault()
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()

        val events = usageStatsManager.queryEvents(startOfDay, now)
        val event = UsageEvents.Event()
        var totalMillis = 0L
        var openSessionStart: Long? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName != packageName) continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (openSessionStart == null) openSessionStart = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    val start = openSessionStart
                    if (start != null) {
                        totalMillis += event.timeStamp - start
                        openSessionStart = null
                    }
                }
            }
        }

        // Still open right now (no matching PAUSED event yet) - count up to this instant,
        // otherwise a session in progress wouldn't count until the user actually left it.
        openSessionStart?.let { start -> totalMillis += now - start }

        return totalMillis / 60_000
    }

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
