package com.mukesh.shield

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DnsWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DnsWatchdog.ACTION_CHECK) return

        // goAsync() keeps the process alive while the background thread finishes,
        // since the DNS check can take several seconds.
        val pendingResult = goAsync()
        PrivateDnsManager.checkAndApplyIfNeeded(context) {
            pendingResult.finish()
        }
    }
}
