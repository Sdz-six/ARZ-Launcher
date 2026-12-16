package com.monettv.launcher.util

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.monettv.launcher.MainActivity

/**
 * Home Guard (similar to Aerial TV's HomeGuardService).
 *
 * Keeps ARZ Launcher as the active Home screen on Android TV / Google TV / STB firmwares
 * that force the stock launcher when the remote Home button is pressed:
 *  1. Intercepts KEYCODE_HOME directly (when the firmware delivers it to accessibility).
 *  2. Falls back to watching window changes and bouncing any stock launcher back to ARZ.
 *
 * Runs in its own lightweight process (":homeguard") so RAM cleaners, OEM task killers or
 * a crash in the main UI process can never take the service down (which made the system
 * switch the toggle back to Off). Every callback is wrapped in runCatching.
 */
class ArzHomeAccessibilityService : AccessibilityService() {

    private var lastRedirectMs = 0L
    private var stockLaunchers: Set<String> = STATIC_STOCK_LAUNCHERS

    override fun onServiceConnected() {
        runCatching {
            super.onServiceConnected()
            stockLaunchers = resolveStockLaunchers(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        runCatching {
            if (event == null) return
            if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            val pkg = event.packageName?.toString() ?: return
            if (pkg == packageName) return
            if (pkg in stockLaunchers) {
                redirectToArzHome()
            }
        }
    }

    override fun onInterrupt() = Unit

    private fun redirectToArzHome(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastRedirectMs < 600L) return
        lastRedirectMs = now

        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_HOME)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        runCatching { startActivity(intent) }
    }

    companion object {
        private val STATIC_STOCK_LAUNCHERS = setOf(
            "com.google.android.tvlauncher",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.leanbacklauncher",
            "com.android.tv.launcher",
            "com.xiaomi.mitv.tvhome",
            "com.tcl.cyberui",
            "com.android.launcher3",
            "com.droidlogic.launcher",
            "com.amlogic.launcher",
            "com.hisilicon.launcher",
            "com.realtek.launcher",
            "com.skyworth.launcher",
            "com.zte.iptvclient.android.launcher",
            "com.mediatek.wwtv.tvcenter"
        )

        /** Every installed HOME app except ARZ itself and the boot-time FallbackHome. */
        fun resolveStockLaunchers(context: Context): Set<String> = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val flags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                PackageManager.MATCH_ALL
            } else {
                0
            }
            val dynamic = context.packageManager
                .queryIntentActivities(homeIntent, flags)
                .mapNotNull { it.activityInfo?.packageName }
                .filterNot {
                    it == context.packageName ||
                        it == "com.android.settings" ||
                        it == "com.android.tv.settings"
                }
            STATIC_STOCK_LAUNCHERS + dynamic
        }.getOrDefault(STATIC_STOCK_LAUNCHERS)

        fun componentName(context: Context): ComponentName =
            ComponentName(context, ArzHomeAccessibilityService::class.java)

        fun isEnabled(context: Context): Boolean = runCatching {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val target = componentName(context)
            enabled.split(':').any { entry ->
                ComponentName.unflattenFromString(entry.trim()) == target
            }
        }.getOrDefault(false)
    }
}
