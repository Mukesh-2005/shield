package com.mukesh.shield

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AppLimitWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppLimitWatchdog.ACTION_CHECK) return
        AppLimitEnforcer.checkAll(context)
    }
}
