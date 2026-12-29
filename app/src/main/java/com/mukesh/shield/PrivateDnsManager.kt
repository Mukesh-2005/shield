package com.mukesh.shield

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.provider.Settings

/** Reads and enforces Android's system-wide "Private DNS" setting via Device Owner. */
object PrivateDnsManager {

    const val TARGET_HOST = "4dbb63.dns.nextdns.io"

    data class State(val mode: String?, val specifier: String?) {
        val isEnforced: Boolean
            get() = mode == "hostname" && specifier == TARGET_HOST
    }

    /** Reads the two raw system settings Android itself uses to store the Private DNS choice. Reading needs no special permission. */
    fun readState(context: Context): State {
        val resolver = context.contentResolver
        val mode = Settings.Global.getString(resolver, "private_dns_mode")
        val specifier = Settings.Global.getString(resolver, "private_dns_specifier")
        return State(mode, specifier)
    }

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        return dpm.isDeviceOwnerApp(context.packageName)
    }

    fun isConfigLocked(context: Context): Boolean {
        val userManager = context.getSystemService(UserManager::class.java)
        return userManager.hasUserRestriction(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)
    }

    /**
     * Points Private DNS at [TARGET_HOST] via the Device Owner API. This makes a live
     * network connection to check the host actually serves DNS-over-TLS, so it can take
     * several seconds — it must run off the main thread, or the result comes back wrong
     * (the app appears to hang, or the call fails even though the host is fine).
     * [onResult] is called back on the main thread with the raw DevicePolicyManager
     * result code, or null if this Android version doesn't support the API (pre-Android 10).
     */
    fun applyAsync(context: Context, onResult: (Int?) -> Unit) {
        Thread {
            val result = applyBlocking(context)
            Handler(Looper.getMainLooper()).post { onResult(result) }
        }.start()
    }

    private fun applyBlocking(context: Context): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, AdminReceiver::class.java)
        return dpm.setGlobalPrivateDnsModeSpecifiedHost(admin, TARGET_HOST)
    }

    /**
     * Locks Private DNS so it can no longer be turned off from Settings or the
     * system's "can't connect, turn off?" popup - not even by us, short of adb.
     * Call this only after confirming [TARGET_HOST] has held up reliably in real use;
     * applying it alongside a brand-new, unproven host would risk a total internet
     * lockout with no on-device way back.
     */
    fun lockConfiguration(context: Context) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, AdminReceiver::class.java)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_PRIVATE_DNS)
    }

    /**
     * One-time trigger for [lockConfiguration] - after a week of NextDNS holding up with no
     * problems, this is the deliberate decision point. Only fires once (tracked in its own
     * prefs file) and only if DNS is currently enforced, so it can never lock in a broken state.
     */
    fun lockConfigurationIfReady(context: Context) {
        val prefs = context.getSharedPreferences("shield_private_dns_lock", Context.MODE_PRIVATE)
        if (prefs.getBoolean("locked", false)) return
        if (!readState(context).isEnforced) return
        lockConfiguration(context)
        prefs.edit().putBoolean("locked", true).apply()
    }

    /** Re-applies [TARGET_HOST] only if it's not already enforced. Safe to call often - it's a no-op when everything's already fine. */
    fun checkAndApplyIfNeeded(context: Context, onDone: (() -> Unit)? = null) {
        if (readState(context).isEnforced) {
            onDone?.invoke()
            return
        }
        applyAsync(context) { onDone?.invoke() }
    }

    fun resultMessage(result: Int?): String = when (result) {
        DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR ->
            "Success — Private DNS is now set to $TARGET_HOST"
        DevicePolicyManager.PRIVATE_DNS_SET_ERROR_HOST_NOT_SERVING ->
            "That host isn't answering DNS-over-TLS right now — check your internet connection and try again"
        DevicePolicyManager.PRIVATE_DNS_SET_ERROR_FAILURE_SETTING ->
            "Android refused to apply the setting"
        null -> "Private DNS enforcement needs Android 10 or newer"
        else -> "Unknown result code: $result"
    }
}
