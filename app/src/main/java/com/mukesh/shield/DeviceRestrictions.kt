package com.mukesh.shield

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserManager

/** Device Owner restrictions beyond Private DNS: blocking APK sideloading and hiding packages. */
object DeviceRestrictions {

    private fun admin(context: Context) = ComponentName(context, AdminReceiver::class.java)
    private fun dpm(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

    /** True if installing from unknown sources is currently blocked device-wide, by any admin. */
    fun isUnknownSourcesBlocked(context: Context): Boolean {
        val userManager = context.getSystemService(UserManager::class.java)
        return userManager.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
    }

    /** Not applied automatically anywhere - only call this from an explicit user action. */
    fun setUnknownSourcesBlocked(context: Context, blocked: Boolean) {
        val dpm = dpm(context)
        val admin = admin(context)
        if (blocked) {
            dpm.addUserRestriction(admin, UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
        } else {
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
        }
    }

    /** Hides (true) or restores (false) an installed app by package name. Not called anywhere yet. */
    fun setPackageHidden(context: Context, packageName: String, hidden: Boolean): Boolean {
        return dpm(context).setApplicationHidden(admin(context), packageName, hidden)
    }

    fun isPackageHidden(context: Context, packageName: String): Boolean {
        return dpm(context).isApplicationHidden(admin(context), packageName)
    }

    /**
     * Suspends [packageName] - refuses outright if it's on [NeverSuspendList], even if
     * something upstream mistakenly tried to configure a limit for it. Returns true on success.
     */
    fun suspendPackage(context: Context, packageName: String): Boolean {
        if (packageName in NeverSuspendList.current(context)) return false
        val failed = dpm(context).setPackagesSuspended(admin(context), arrayOf(packageName), true)
        return packageName !in failed
    }

    fun unsuspendPackage(context: Context, packageName: String): Boolean {
        val failed = dpm(context).setPackagesSuspended(admin(context), arrayOf(packageName), false)
        return packageName !in failed
    }

    fun isPackageSuspended(context: Context, packageName: String): Boolean {
        return try {
            dpm(context).isPackageSuspended(admin(context), packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }
}
