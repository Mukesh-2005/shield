package com.mukesh.shield

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // Repeating alarms don't survive a reboot, so re-arm both watchdogs every time.
        DnsWatchdog.schedule(context)
        AppLimitWatchdog.schedule(context)

        ContextCompat.startForegroundService(context, Intent(context, AppLimitForegroundService::class.java))
        AppLimitEnforcer.checkAll(context)

        if (PrivateDnsManager.readState(context).isEnforced) return

        // goAsync() tells Android to keep this receiver's process alive while the
        // background thread finishes, since the DNS check can take several seconds.
        val pendingResult = goAsync()
        PrivateDnsManager.applyAsync(context) {
            pendingResult.finish()
        }
    }
}
