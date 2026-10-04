package com.mukesh.shield

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/** Schedules a repeating background check so Private DNS gets re-applied even if nobody opens the app. */
object DnsWatchdog {

    const val ACTION_CHECK = "com.mukesh.shield.ACTION_DNS_WATCHDOG"
    private const val INTERVAL_MILLIS = 15 * 60 * 1000L // 15 minutes

    fun schedule(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, DnsWatchdogReceiver::class.java).setAction(ACTION_CHECK)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Inexact is fine here - we just want "re-checked every so often," not precise timing,
        // and it lets Android batch this with other alarms to save battery.
        alarmManager.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + INTERVAL_MILLIS,
            INTERVAL_MILLIS,
            pendingIntent,
        )
    }
}
