package com.monettv.launcher.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Snapshot of every permission ARZ Launcher needs on first launch.
 * A permission whose system settings page does not exist on the device
 * (some STB firmwares strip them) is treated as granted so the user is never stuck.
 */
data class PermissionSnapshot(
    val location: Boolean = false,
    val notificationAccess: Boolean = false,
    val overlay: Boolean = false,
    val homeAccessibility: Boolean = false,
    val defaultHome: Boolean = false,
    val bluetooth: Boolean = false,
    val needsBluetooth: Boolean = false
) {
    val allGranted: Boolean
        get() = location && notificationAccess && overlay && defaultHome &&
            (!needsBluetooth || bluetooth)

    val missingCount: Int
        get() = listOfNotNull(
            location,
            notificationAccess,
            overlay,
            defaultHome,
            if (needsBluetooth) bluetooth else null
        ).count { !it }
}

object PermissionChecker {

    fun snapshot(context: Context): PermissionSnapshot {
        val pm = context.packageManager
        val pkg = context.packageName
        val needsBt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        val location = granted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

        val notif = runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(pkg)
        }.getOrDefault(false) || !canResolve(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

        val overlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false) ||
                !canResolve(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        } else {
            true
        }

        val accessibility = ArzHomeAccessibilityService.isEnabled(context) ||
            !canResolve(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

        val heldRoleHome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            RoleHomeApi29.isHomeRoleHeld(context)
        } else {
            false
        }

        val resolvedDefaultHome = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName == pkg
        }.getOrDefault(false)

        // On Google TV / OEM firmwares that lock ROLE_HOME, active Home Accessibility
        // or Notification+Overlay Home Key Guard already handles the Home button.
        val defaultHome = heldRoleHome ||
            resolvedDefaultHome ||
            !canResolve(context, Intent(Settings.ACTION_HOME_SETTINGS)) ||
            accessibility

        val bluetooth = if (needsBt) granted(context, Manifest.permission.BLUETOOTH_CONNECT) else true

        return PermissionSnapshot(
            location = location,
            notificationAccess = notif,
            overlay = overlay,
            homeAccessibility = accessibility,
            defaultHome = defaultHome,
            bluetooth = bluetooth,
            needsBluetooth = needsBt
        )
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun canResolve(context: Context, intent: Intent): Boolean = runCatching {
        val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        info != null && info.activityInfo?.exported != false
    }.getOrDefault(false)
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
object RoleHomeApi29 {
    fun isHomeRoleHeld(context: Context): Boolean = runCatching {
        val rm = context.getSystemService(android.app.role.RoleManager::class.java)
        rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
    }.getOrDefault(false)

    fun createRequestHomeRoleIntent(context: Context): Intent? = runCatching {
        val rm = context.getSystemService(android.app.role.RoleManager::class.java)
        if (rm != null &&
            rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) &&
            !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
        ) {
            rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME)
        } else {
            null
        }
    }.getOrNull()
}
