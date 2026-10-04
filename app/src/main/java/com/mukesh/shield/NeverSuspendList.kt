package com.mukesh.shield

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telecom.TelecomManager

/**
 * Packages that must never be suspended, no matter what gets configured.
 * The launcher and dialer are resolved live (not hard-coded) since those can
 * change if a different launcher or phone app is ever installed.
 */
object NeverSuspendList {
    private val HARD_CODED = setOf(
        "com.mukesh.shield",
        "com.android.settings",
        "com.android.vending",
        "com.android.systemui",
        "android",
    )

    fun current(context: Context): Set<String> {
        val result = HARD_CODED.toMutableSet()

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launcher = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        launcher?.activityInfo?.packageName?.let { result.add(it) }

        try {
            val telecomManager = context.getSystemService(TelecomManager::class.java)
            telecomManager?.defaultDialerPackage?.let { result.add(it) }
        } catch (e: SecurityException) {
            // If this ever requires a permission we don't hold, just skip it -
            // the hard-coded list below still covers the essentials.
        }

        return result
    }
}
