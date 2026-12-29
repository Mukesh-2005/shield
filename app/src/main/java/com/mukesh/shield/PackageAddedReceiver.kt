package com.mukesh.shield

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Reacts within moments of a banned app (e.g. Tor Browser) being installed from Play Store,
 * rather than waiting for the next periodic check (up to 60s via the foreground service, or
 * 15 minutes via the watchdog alarm if that service has been killed).
 */
class PackageAddedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED) return
        val packageName = intent.data?.schemeSpecificPart ?: return
        if (packageName in BannedPackages.PACKAGES) {
            AppLimitEnforcer.checkAll(context)
        }
    }
}
