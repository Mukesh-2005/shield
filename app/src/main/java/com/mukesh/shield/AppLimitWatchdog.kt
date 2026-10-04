package com.mukesh.shield

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/** Backup check independent of the foreground service - survives it being killed by OxygenOS. */
object AppLimitWatchdog {

    const val ACTION_CHECK = "com.mukesh.shield.ACTION_APP_LIMIT_WATCHDOG"
    private const val INTERVAL_MILLIS = 15 * 60 * 1000L // 15 minutes

    fun schedule(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, AppLimitWatchdogReceiver::class.java).setAction(ACTION_CHECK)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + INTERVAL_MILLIS,
            INTERVAL_MILLIS,
            pendingIntent,
        )
    }
}
