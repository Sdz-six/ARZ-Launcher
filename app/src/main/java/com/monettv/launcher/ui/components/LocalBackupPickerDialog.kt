package com.monettv.launcher.ui.components

import android.content.Context
import android.os.Environment
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monettv.launcher.theme.ProvideTvScaledDensity
import com.monettv.launcher.ui.theme.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalBackupEntry(
    val path: String,
    val name: String,
    val sourceLabel: String,
    val sizeLabel: String,
    val modifiedMs: Long
)

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

suspend fun scanLocalBackupFiles(context: Context): List<LocalBackupEntry> = withContext(Dispatchers.IO) {
    val results = mutableListOf<LocalBackupEntry>()
    val seen = hashSetOf<String>()

    fun addFile(file: File, sourceLabel: String) {
        if (!file.exists() || !file.isFile || !file.canRead()) return
        if (!file.extension.equals("json", ignoreCase = true)) return
        val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        if (seen.add(key)) {
            results.add(
                LocalBackupEntry(
                    path = file.absolutePath,
                    name = file.name,
                    sourceLabel = sourceLabel,
                    sizeLabel = formatFileSize(file.length()),
                    modifiedMs = file.lastModified()
                )
            )
        }
    }

    fun walkDir(dir: File, sourceLabel: String, depth: Int) {
        if (depth > 2 || results.size >= 60 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (f in files) {
            if (results.size >= 60) break
            if (f.name.startsWith(".")) continue
            if (f.isDirectory) {
                if (!f.name.equals("Android", ignoreCase = true)) {
                    walkDir(f, sourceLabel, depth + 1)
                }
            } else {
                addFile(f, sourceLabel)
            }
        }
    }

    // 1. App internal backup
    addFile(File(context.filesDir, "arz_launcher_backup.json"), "App Internal")

    // 2. Common internal folders
    runCatching {
        val extRoot = Environment.getExternalStorageDirectory()
        listOf("Download", "Documents").forEach { sub ->
            walkDir(File(extRoot, sub), sub, 0)
        }
        // Also check root JSON files in internal storage
        extRoot.listFiles()?.forEach { f ->
            if (f.isFile) addFile(f, "Internal")
        }
    }

    // 3. Mounted USB drives
    listOf(File("/storage"), File("/mnt/media_rw")).forEach { mountRoot ->
        runCatching {
            mountRoot.listFiles()?.forEach { vol ->
                val n = vol.name.lowercase()
                if (vol.isDirectory && n != "emulated" && n != "self" && n != "knox-emulated") {
                    walkDir(vol, "USB (${vol.name})", 0)
                }
            }
        }
    }

    results.sortedWith(
        compareByDescending<LocalBackupEntry> { it.name.contains("arz", ignoreCase = true) }
            .thenByDescending { it.modifiedMs }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LocalBackupPickerDialog(
    permissionRefreshKey: Int,
    onRequestPermission: () -> Unit,
    onOpenExternalPicker: () -> Unit,
    onOpenQrTransfer: () -> Unit,
    onRestoreJson: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var isRestoring by remember { mutableStateOf(false) }
    var backups by remember { mutableStateOf<List<LocalBackupEntry>>(emptyList()) }

    val hasPerm = remember(permissionRefreshKey, scanTrigger) { hasMediaReadPermission(context) }

    LaunchedEffect(hasPerm, scanTrigger, permissionRefreshKey) {
        isLoading = true
        backups = scanLocalBackupFiles(context)
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ProvideTvScaledDensity {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF141820).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .width(680.dp)
                        .heightIn(min = 320.dp, max = 490.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.10f),
                                        Color.Black.copy(alpha = 0.24f)
                                    )
                                )
                            )
                            .padding(22.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s("Restore Backup (.json)", "Pulihkan Backup (.json)"),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = s(
                                        "Select a backup file from internal storage, Download folder, or USB drive",
                                        "Pilih file backup dari memori internal, folder Download, atau flashdisk USB"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvActionPill(
                                    label = s("Refresh", "Segarkan"),
                                    icon = Icons.Rounded.Refresh,
                                    onClick = { scanTrigger++ }
                                )
                                TvActionPill(
                                    label = "File Manager",
                                    icon = Icons.Rounded.FolderOpen,
                                    onClick = onOpenExternalPicker
                                )
                                TvActionPill(
                                    label = s("Close", "Tutup"),
                                    icon = Icons.Rounded.Close,
                                    onClick = onDismiss
                                )
                            }
                        }

                        if (!hasPerm) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF92400E).copy(alpha = 0.34f),
                                border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = s(
                                            "Storage permission is needed to read .json backups from Download / USB.",
                                            "Izin penyimpanan diperlukan untuk membaca file .json di Download / USB."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFDE68A),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    TvActionPill(
                                        label = s("Grant Permission", "Izinkan"),
                                        selected = true,
                                        onClick = onRequestPermission
                                    )
                                }
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            when {
                                isLoading || isRestoring -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Text(
                                            text = if (isRestoring) {
                                                s("Restoring settings & wallpaper...", "Memulihkan pengaturan & wallpaper...")
                                            } else {
                                                s("Scanning backup files...", "Memindai file backup...")
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                                backups.isEmpty() -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(horizontal = 24.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.6f),
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Text(
                                            text = s(
                                                "No .json backup file found.",
                                                "Tidak ada file backup .json yang ditemukan."
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = s(
                                                "Place arz_launcher_backup.json in Download / USB, open File Manager, or restore from your phone via QR.",
                                                "Taruh arz_launcher_backup.json di folder Download / USB, buka File Manager, atau pulihkan dari HP via QR."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f),
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            TvActionPill(
                                                label = s("Open File Manager", "Buka File Manager"),
                                                icon = Icons.Rounded.FolderOpen,
                                                selected = true,
                                                onClick = onOpenExternalPicker
                                            )
                                            TvActionPill(
                                                label = s("Restore via QR", "Pulihkan via QR"),
                                                icon = Icons.Rounded.QrCode2,
                                                onClick = {
                                                    onDismiss()
                                                    onOpenQrTransfer()
                                                }
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    LazyColumn(
                                        contentPadding = PaddingValues(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(backups, key = { it.path }) { entry ->
                                            BackupFileRow(
                                                entry = entry,
                                                onClick = {
                                                    isRestoring = true
                                                    scope.launch {
                                                        val json = withContext(Dispatchers.IO) {
                                                            runCatching { File(entry.path).readText() }.getOrNull()
                                                        }
                                                        isRestoring = false
                                                        if (!json.isNullOrBlank()) {
                                                            onRestoreJson(json)
                                                            onDismiss()
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BackupFileRow(
    entry: LocalBackupEntry,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = if (isFocused) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
        label = "backupRowBg"
    )
    val dateStr = remember(entry.modifiedMs) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(entry.modifiedMs))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(
            Icons.Rounded.Restore,
            contentDescription = null,
            tint = Color(0xFF93C5FD),
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${entry.sourceLabel} · ${entry.sizeLabel} · $dateStr",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
