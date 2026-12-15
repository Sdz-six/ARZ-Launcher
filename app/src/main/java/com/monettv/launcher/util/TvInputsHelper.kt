package com.monettv.launcher.util

import android.content.Context
import android.content.Intent
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import com.monettv.launcher.data.TvInputItem

object TvInputsHelper {

    fun loadTvInputs(context: Context): List<TvInputItem> = runCatching {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
            ?: return emptyList()
        manager.tvInputList.map { info ->
            val label = info.loadLabel(context)?.toString()?.takeIf { it.isNotBlank() }
                ?: if (info.type == TvInputInfo.TYPE_HDMI) "HDMI" else "Live TV"
            TvInputItem(
                id = info.id,
                label = label,
                isHdmi = info.type == TvInputInfo.TYPE_HDMI
            )
        }
    }.getOrDefault(emptyList())

    fun launchTvInput(context: Context, inputId: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("input_id", inputId)
            }
            context.startActivity(intent)
        }
    }
}
