package com.mukesh.shield

import android.content.Context
import java.time.LocalDate

/**
 * Stores which apps have a daily limit and how many minutes each gets.
 * Deliberately does NOT store how much time has been used - that's always
 * re-derived fresh from UsageStatsManager, so a reboot or crash can't zero it out.
 */
object AppLimitsStore {
    private const val PREFS_NAME = "shield_app_limits"
    private const val KEY_PACKAGES = "limited_packages"
    private const val KEY_LIMIT_PREFIX = "limit_minutes_"
    private const val KEY_WARNED_DATE_PREFIX = "warned_date_"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLimits(context: Context): Map<String, Int> {
        val packages = prefs(context).getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()
        return packages.associateWith { pkg -> prefs(context).getInt(KEY_LIMIT_PREFIX + pkg, 0) }
    }

    /**
     * Just stores the value - does not itself enforce the "only lower an existing limit from
     * the app" rule. That guard lives in MainActivity's form handler, which is the only normal
     * caller; a source change (like the one-time migration below) can legitimately raise a limit.
     */
    fun setLimit(context: Context, packageName: String, minutes: Int) {
        val p = prefs(context)
        val packages = (p.getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()).toMutableSet()
        packages.add(packageName)
        p.edit()
            .putStringSet(KEY_PACKAGES, packages)
            .putInt(KEY_LIMIT_PREFIX + packageName, minutes)
            .apply()
    }

    /** Nothing in the app's UI calls this - removing a limit only happens through a source change. */
    fun removeLimit(context: Context, packageName: String) {
        val p = prefs(context)
        val packages = (p.getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()).toMutableSet()
        packages.remove(packageName)
        p.edit()
            .putStringSet(KEY_PACKAGES, packages)
            .remove(KEY_LIMIT_PREFIX + packageName)
            .apply()
    }

    /** Seeds default limits the first time the app ever runs (including on a fresh install after
     * a Device Owner reset), so both are protected immediately without relying on a migration
     * path that only applies to upgrades. */
    fun seedDefaultsIfEmpty(context: Context) {
        if (prefs(context).getStringSet(KEY_PACKAGES, emptySet()).isNullOrEmpty()) {
            setLimit(context, "com.instagram.android", 20)
            setLimit(context, "com.android.chrome", 45)
            setLimit(context, "com.instagram.lite", 20)
        }
    }

    /** Adds Instagram Lite's limit if it isn't already configured - a one-time addition, not a
     * modification, same pattern as AppScheduleStore.addTelegramScheduleIfMissing. Lite is a
     * separate package from regular Instagram, so its own limit doesn't exist until added here. */
    fun addInstagramLiteLimitIfMissing(context: Context) {
        if ("com.instagram.lite" !in getLimits(context)) {
            setLimit(context, "com.instagram.lite", 20)
        }
    }

    /** One-time migration: replaces the original 10-minute Chrome test value with the approved
     * 45-minute limit. Leaves it alone if it's already been changed to anything else since. */
    fun migrateChromeLimitIfNeeded(context: Context) {
        if (getLimits(context)["com.android.chrome"] == 10) {
            setLimit(context, "com.android.chrome", 45)
        }
    }

    fun hasWarnedToday(context: Context, packageName: String): Boolean {
        val today = LocalDate.now().toString()
        return prefs(context).getString(KEY_WARNED_DATE_PREFIX + packageName, null) == today
    }

    fun markWarnedToday(context: Context, packageName: String) {
        prefs(context).edit().putString(KEY_WARNED_DATE_PREFIX + packageName, LocalDate.now().toString()).apply()
    }
}
