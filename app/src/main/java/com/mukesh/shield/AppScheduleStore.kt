package com.mukesh.shield

import android.content.Context

/** Stores per-app "blocked during these hours" windows - e.g. Chrome blocked 9pm-8am. */
object AppScheduleStore {
    private const val PREFS_NAME = "shield_app_schedules"
    private const val KEY_PACKAGES = "scheduled_packages"
    private const val KEY_START_PREFIX = "start_hour_"
    private const val KEY_END_PREFIX = "end_hour_"

    /** Hours are 24-hour local time. If endHour <= startHour, the window crosses midnight. */
    data class Schedule(val startHour: Int, val endHour: Int) {
        fun blocksHour(hour: Int): Boolean {
            return if (startHour <= endHour) {
                hour in startHour until endHour
            } else {
                hour >= startHour || hour < endHour
            }
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSchedules(context: Context): Map<String, Schedule> {
        val packages = prefs(context).getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()
        return packages.associateWith { pkg ->
            Schedule(
                startHour = prefs(context).getInt(KEY_START_PREFIX + pkg, 0),
                endHour = prefs(context).getInt(KEY_END_PREFIX + pkg, 0),
            )
        }
    }

    fun setSchedule(context: Context, packageName: String, startHour: Int, endHour: Int) {
        val p = prefs(context)
        val packages = (p.getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()).toMutableSet()
        packages.add(packageName)
        p.edit()
            .putStringSet(KEY_PACKAGES, packages)
            .putInt(KEY_START_PREFIX + packageName, startHour)
            .putInt(KEY_END_PREFIX + packageName, endHour)
            .apply()
    }

    /** Nothing in the app's UI calls this - removing a schedule only happens through a source change. */
    fun removeSchedule(context: Context, packageName: String) {
        val p = prefs(context)
        val packages = (p.getStringSet(KEY_PACKAGES, emptySet()) ?: emptySet()).toMutableSet()
        packages.remove(packageName)
        p.edit()
            .putStringSet(KEY_PACKAGES, packages)
            .remove(KEY_START_PREFIX + packageName)
            .remove(KEY_END_PREFIX + packageName)
            .apply()
    }

    fun seedDefaultsIfEmpty(context: Context) {
        if (prefs(context).getStringSet(KEY_PACKAGES, emptySet()).isNullOrEmpty()) {
            setSchedule(context, "com.android.chrome", startHour = 21, endHour = 8)
        }
    }

    /** Adds Telegram's overnight schedule if it isn't already configured - a one-time addition, not a modification. */
    fun addTelegramScheduleIfMissing(context: Context) {
        if ("org.telegram.messenger" !in getSchedules(context)) {
            setSchedule(context, "org.telegram.messenger", startHour = 21, endHour = 7)
        }
    }
}
