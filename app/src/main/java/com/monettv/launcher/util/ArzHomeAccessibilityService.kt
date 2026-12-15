package com.monettv.launcher.util

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.monettv.launcher.MainActivity

/**
 * AccessibilityService (similar to Aerial TV's HomeGuardService) that keeps
 * ARZ Launcher as the active Home screen when a stock Android TV / Google TV
 * launcher tries to come to the foreground (e.g. after pressing the remote Home button).
 *
 * Every callback is wrapped in runCatching so the system never force-disables
 * the service because of an unexpected crash.
 */
class ArzHomeAccessibilityService : AccessibilityService() {

    private var lastRedirectMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        runCatching {
            if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            val pkg = event.packageName?.toString() ?: return
            if (pkg == packageName) return
            if (pkg in STOCK_LAUNCHER_PACKAGES) {
                redirectToArzHome()
            }
        }
    }

    override fun onInterrupt() = Unit

    private fun redirectToArzHome() {
        val now = System.currentTimeMillis()
        if (now - lastRedirectMs < 600L) return
        lastRedirectMs = now

        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        runCatching { startActivity(intent) }
    }

    companion object {
        private val STOCK_LAUNCHER_PACKAGES = setOf(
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

        fun isEnabled(context: Context): Boolean = runCatching {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val target = ComponentName(context, ArzHomeAccessibilityService::class.java)
            enabled.split(':').any { entry ->
                ComponentName.unflattenFromString(entry.trim()) == target
            }
        }.getOrDefault(false)
    }
}
