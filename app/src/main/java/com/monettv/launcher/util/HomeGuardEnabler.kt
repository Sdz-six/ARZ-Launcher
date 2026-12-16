package com.monettv.launcher.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Self-heal for Home Accessibility on firmwares where the toggle bounces back to Off
 * (Android 13+ restricted settings, OEM STB firmwares like Polytron / ZTE, etc).
 *
 * Works only after the user grants WRITE_SECURE_SETTINGS once via ADB:
 *   adb shell pm grant com.monettv.launcher android.permission.WRITE_SECURE_SETTINGS
 * After that ARZ Launcher can switch its own accessibility service on, and re-enables it
 * automatically on app resume and after reboot if the system turned it off.
 */
object HomeGuardEnabler {

    fun adbGrantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun adbRestrictedCommand(context: Context): String =
        "adb shell appops set ${context.packageName} ACCESS_RESTRICTED_SETTINGS allow"

    fun hasSecureSettingsPermission(context: Context): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

    /** @return true if Home Accessibility is (now) enabled. */
    fun ensureEnabled(context: Context): Boolean {
        if (ArzHomeAccessibilityService.isEnabled(context)) return true
        if (!hasSecureSettingsPermission(context)) return false
        return runCatching {
            val resolver = context.contentResolver
            val self = ArzHomeAccessibilityService.componentName(context).flattenToString()
            val current = Settings.Secure.getString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val entries = current.split(':')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != self }
            val updated = (entries + self).joinToString(":")
            Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            ArzHomeAccessibilityService.isEnabled(context)
        }.getOrDefault(false)
    }
}
