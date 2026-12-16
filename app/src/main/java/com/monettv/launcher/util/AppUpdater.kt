package com.monettv.launcher.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.monettv.launcher.BuildConfig
import com.monettv.launcher.theme.ProvideTvScaledDensity
import com.monettv.launcher.ui.components.TvActionPill
import com.monettv.launcher.ui.theme.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class UpdateInfo(
    val title: String,
    val tagName: String,
    val downloadUrl: String,
    val updatedAtIso: String,
    val notes: String
)

object AppUpdater {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/Sdz-six/ARZ-Launcher/releases/latest"
    private const val BUILD_MARGIN_MS = 10 * 60 * 1000L // 10 minutes grace after CI build

    suspend fun checkForUpdate(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ARZ-Launcher/${BuildConfig.VERSION_NAME}")
            }
            val body = try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }

            val obj = JSONObject(body)
            val tagName = obj.optString("tag_name", "latest")
            val releaseName = obj.optString("name", "ARZ Launcher Update")
            val notes = obj.optString("body", "").take(240)
            val assets = obj.optJSONArray("assets") ?: return@runCatching null

            var apkUrl: String? = null
            var assetUpdatedIso = obj.optString("published_at", "")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                    assetUpdatedIso = asset.optString("updated_at", assetUpdatedIso)
                    break
                }
            }
            val url = apkUrl ?: return@runCatching null

            val newerByTag = isTagNewer(tagName, BuildConfig.VERSION_NAME)
            val assetUpdatedMs = parseIsoUtcMillis(assetUpdatedIso)
            val newerByTimestamp = assetUpdatedMs > 0L && assetUpdatedMs > (BuildConfig.BUILD_TIME_MS + BUILD_MARGIN_MS)

            if (newerByTag || newerByTimestamp) {
                UpdateInfo(
                    title = releaseName,
                    tagName = tagName,
                    downloadUrl = url,
                    updatedAtIso = assetUpdatedIso,
                    notes = notes
                )
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "ARZ_Launcher_update.apk")
            if (outFile.exists()) outFile.delete()

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ARZ-Launcher/${BuildConfig.VERSION_NAME}")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val total = conn.contentLengthLong
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                conn.inputStream.use { ins ->
                    FileOutputStream(outFile).use { out ->
                        while (true) {
                            val read = ins.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                }
                if (outFile.length() > 100_000L) outFile else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun installApk(context: Context, apkFile: File): Boolean = runCatching {
        val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        } else {
            Uri.fromFile(apkFile)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun parseIsoUtcMillis(iso: String): Long {
        if (iso.isBlank()) return 0L
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(iso)?.time ?: 0L
        }.getOrDefault(0L)
    }

    private fun isTagNewer(tag: String, currentVersion: String): Boolean {
        val cleanTag = tag.trim().removePrefix("v").removePrefix("V")
        val tParts = cleanTag.split('.').mapNotNull { it.toIntOrNull() }
        val cParts = currentVersion.trim().split('.').mapNotNull { it.toIntOrNull() }
        if (tParts.isEmpty() || cParts.isEmpty()) return false
        val maxLen = maxOf(tParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val tv = tParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (tv > cv) return true
            if (tv < cv) return false
        }
        return false
    }
}

@Composable
fun UpdateAvailableDialog(
    update: UpdateInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ProvideTvScaledDensity {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF14181F).copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier.width(440.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = Color(0xFF93C5FD),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = s("Update Available", "Update Tersedia"),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = s(
                                "A newer version of ARZ Launcher (${update.title}) is available on GitHub.",
                                "Versi terbaru ARZ Launcher (${update.title}) sudah tersedia di GitHub."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )

                        if (isDownloading) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.16f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress / 100f)
                                            .height(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF60A5FA))
                                    )
                                }
                                Text(
                                    text = s("Downloading... $progress%", "Mengunduh... $progress%"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF93C5FD)
                                )
                            }
                        }

                        errorMsg?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFF87171),
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvActionPill(
                                label = if (isDownloading) s("Downloading...", "Mengunduh...") else s("Download & Install", "Unduh & Pasang"),
                                icon = Icons.Rounded.SystemUpdate,
                                selected = true,
                                onClick = {
                                    if (isDownloading) return@TvActionPill
                                    isDownloading = true
                                    progress = 0
                                    errorMsg = null
                                    scope.launch {
                                        val file = AppUpdater.downloadApk(context, update.downloadUrl) { pct ->
                                            progress = pct
                                        }
                                        isDownloading = false
                                        if (file != null) {
                                            val launched = AppUpdater.installApk(context, file)
                                            if (launched) {
                                                onDismiss()
                                            } else {
                                                errorMsg = "Could not open installer. Please enable Install Unknown Apps."
                                            }
                                        } else {
                                            errorMsg = "Download failed. Please check your internet connection."
                                        }
                                    }
                                }
                            )
                            if (!isDownloading) {
                                TvActionPill(
                                    label = s("Later", "Nanti"),
                                    icon = Icons.Rounded.Close,
                                    onClick = onDismiss
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
