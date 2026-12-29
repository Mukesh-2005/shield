package com.mukesh.shield

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.LocalTime

/** The actual "check usage/schedule, suspend or unsuspend, warn" logic - called from the service, boot, and the watchdog alarm. */
object AppLimitEnforcer {
    private const val CHANNEL_ID = "shield_app_limits"

    fun checkAll(context: Context) {
        // Doesn't need usage-access permission at all - just "is this installed," so it runs
        // even if that permission was never granted.
        enforceBannedPackages(context)

        if (!UsageTracker.hasUsageAccess(context)) return
        val limits = AppLimitsStore.getLimits(context)
        val schedules = AppScheduleStore.getSchedules(context)
        for (packageName in limits.keys + schedules.keys) {
            checkOne(context, packageName, limits[packageName], schedules[packageName])
        }
    }

    private fun enforceBannedPackages(context: Context) {
        for (packageName in BannedPackages.PACKAGES) {
            if (!isInstalled(context, packageName)) continue
            if (!DeviceRestrictions.isPackageSuspended(context, packageName)) {
                DeviceRestrictions.suspendPackage(context, packageName)
                showBlockedMessage(context, packageName)
            }
        }
    }

    private fun isInstalled(context: Context, packageName: String): Boolean = try {
        context.packageManager.getApplicationInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun checkOne(
        context: Context,
        packageName: String,
        limitMinutes: Int?,
        schedule: AppScheduleStore.Schedule?,
    ) {
        val usedMinutes = if (limitMinutes != null) UsageTracker.todaysForegroundMinutes(context, packageName) else 0L
        val overLimit = limitMinutes != null && usedMinutes >= limitMinutes
        val inBlockedWindow = schedule?.blocksHour(LocalTime.now().hour) == true

        // Suspended if EITHER condition calls for it - a midnight usage reset must not lift a
        // suspension that's really there because of an overnight schedule, and vice versa.
        val shouldBeSuspended = overLimit || inBlockedWindow
        val isSuspended = DeviceRestrictions.isPackageSuspended(context, packageName)

        if (shouldBeSuspended && !isSuspended) {
            DeviceRestrictions.suspendPackage(context, packageName)
            showBlockedMessage(context, packageName)
        } else if (!shouldBeSuspended && isSuspended) {
            DeviceRestrictions.unsuspendPackage(context, packageName)
        }

        if (limitMinutes != null && !overLimit) {
            val remaining = limitMinutes - usedMinutes
            if (remaining in 1..5 && !AppLimitsStore.hasWarnedToday(context, packageName)) {
                showWarningNotification(context, packageName, remaining)
                AppLimitsStore.markWarnedToday(context, packageName)
            }
        }
    }

    private fun showWarningNotification(context: Context, packageName: String, minutesLeft: Long) {
        if (!canNotify(context)) return
        val appLabel = appLabel(context, packageName)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("$appLabel: $minutesLeft minute(s) left today")
            .setContentText("It will be blocked until midnight once the limit is reached.")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(packageName.hashCode(), notification)
    }

    /** Fired once, at the exact moment an app transitions into being blocked - replaces any
     * stale "X minutes left" warning notification for the same app, since that's now moot. */
    private fun showBlockedMessage(context: Context, packageName: String) {
        if (!canNotify(context)) return
        val appLabel = appLabel(context, packageName)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("$appLabel is blocked")
            .setContentText(BlockedMessages.random())
            .setStyle(NotificationCompat.BigTextStyle())
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(packageName.hashCode(), notification)
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "App time limits", NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return true
    }

    private fun appLabel(context: Context, packageName: String): String = try {
        context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        packageName
    }
}
