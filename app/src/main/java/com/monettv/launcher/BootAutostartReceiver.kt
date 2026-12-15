package com.monettv.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.monettv.launcher.data.LauncherPreferencesRepository
import kotlinx.coroutines.runBlocking

class BootAutostartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            // Self-heal Home Accessibility after reboot (needs one-time ADB grant)
            runCatching { com.monettv.launcher.util.HomeGuardEnabler.ensureEnabled(context) }

            val enabled = runCatching {
                runBlocking {
                    LauncherPreferencesRepository(context).getCurrent().autostartOnBoot
                }
            }.getOrDefault(false)

            if (enabled) {
                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                runCatching { context.startActivity(launchIntent) }
            }
        }
    }
}
