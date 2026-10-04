package com.mukesh.shield

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/** Checks app time limits every 60 seconds while running. The AppLimitWatchdog alarm is the backup for when OxygenOS kills this. */
class AppLimitForegroundService : Service() {

    @Volatile private var running = false
    private var workerThread: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must happen immediately, before any usage-stats query, or Android can kill/crash
        // the service for being too slow to show its notification.
        startForegroundCompat()

        if (!running) {
            running = true
            workerThread = Thread {
                while (running) {
                    AppLimitEnforcer.checkAll(applicationContext)
                    try {
                        Thread.sleep(60_000)
                    } catch (e: InterruptedException) {
                        break
                    }
                }
            }
            workerThread?.start()
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "App limit monitor", NotificationManager.IMPORTANCE_MIN)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Shield is watching app time limits")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        running = false
        workerThread?.interrupt()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 2
        private const val CHANNEL_ID = "shield_app_limit_service"
    }
}
