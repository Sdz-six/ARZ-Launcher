package com.monettv.launcher.ui.components

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.monettv.launcher.theme.ProvideTvScaledDensity
import com.monettv.launcher.ui.theme.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class LocalImageEntry(
    val uri: String,
    val name: String,
    val sourceLabel: String
)

fun requiredMediaPermission(): String? = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.READ_MEDIA_IMAGES
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> Manifest.permission.READ_EXTERNAL_STORAGE
    else -> null
}

fun hasMediaReadPermission(context: Context): Boolean {
    val perm = requiredMediaPermission() ?: return true
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

fun copyWallpaperToInternal(context: Context, uriString: String): String? = runCatching {
    val uri = Uri.parse(uriString)
    val dest = File(context.filesDir, "custom_wallpaper_${System.currentTimeMillis()}.jpg")
    val input = if (uri.scheme == "file" && uri.path != null) {
        File(uri.path!!).inputStream()
    } else {
        context.contentResolver.openInputStream(uri)
    } ?: return null

    input.use { ins ->
        FileOutputStream(dest).use { out ->
            ins.copyTo(out)
        }
    }
    // Clean up older copied wallpapers so internal storage stays small
    context.filesDir.listFiles()?.forEach { old ->
        if (old.name.startsWith("custom_wallpaper_") && old.name != dest.name) {
            runCatching { old.delete() }
        }
    }
    Uri.fromFile(dest).toString()
}.getOrNull()

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

suspend fun scanLocalAndUsbImages(context: Context): List<LocalImageEntry> = withContext(Dispatchers.IO) {
    val results = mutableListOf<LocalImageEntry>()
    val seenKeys = hashSetOf<String>()

    fun addIfNew(uri: String, name: String, sourceLabel: String, dedupeKey: String) {
        if (results.size >= 120) return
        if (seenKeys.add(dedupeKey.lowercase())) {
            results.add(LocalImageEntry(uri = uri, name = name, sourceLabel = sourceLabel))
        }
    }

    // 1. Scan MediaStore (Gallery / Download / Pictures / DCIM / indexed USB)
    runCatching {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.SIZE
        )
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
            while (cursor.moveToNext() && results.size < 80) {
                val id = cursor.getLong(idCol)
                val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty().ifBlank { "Image" } else "Image"
                val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty().ifBlank { "Gallery" } else "Gallery"
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id).toString()
                addIfNew(uri, name, bucket, "$name|$size")
            }
        }
    }

    // 2. Scan internal storage folders & mounted USB flash drives directly
    fun walkDir(dir: File, sourceLabel: String, depth: Int) {
        if (depth > 3 || results.size >= 120 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return
        val sorted = files.sortedByDescending { it.lastModified() }
        for (f in sorted) {
            if (results.size >= 120) break
            if (f.name.startsWith(".")) continue
            if (f.isDirectory) {
                if (!f.name.equals("Android", ignoreCase = true)) {
                    walkDir(f, sourceLabel, depth + 1)
                }
            } else {
                val ext = f.extension.lowercase()
                if (ext in IMAGE_EXTENSIONS && f.length() > 1024L) {
                    addIfNew(
                        uri = Uri.fromFile(f).toString(),
                        name = f.name,
                        sourceLabel = sourceLabel,
                        dedupeKey = "${f.name}|${f.length()}"
                    )
                }
            }
        }
    }

    // Common internal folders
    runCatching {
        val extRoot = Environment.getExternalStorageDirectory()
        listOf("Download", "Pictures", "DCIM", "Wallpaper", "Wallpapers").forEach { sub ->
            walkDir(File(extRoot, sub), sub, 0)
        }
    }

    // Mounted USB drives / SD cards under /storage and /mnt/media_rw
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

    results
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LocalWallpaperPickerDialog(
    permissionRefreshKey: Int,
    onRequestPermission: () -> Unit,
    onOpenExternalPicker: () -> Unit,
    onOpenQrTransfer: () -> Unit,
    onSelectWallpaperUri: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var images by remember { mutableStateOf<List<LocalImageEntry>>(emptyList()) }
    var isCopying by remember { mutableStateOf(false) }

    val hasPerm = remember(permissionRefreshKey, scanTrigger) { hasMediaReadPermission(context) }

    LaunchedEffect(hasPerm, scanTrigger, permissionRefreshKey) {
        isLoading = true
        images = scanLocalAndUsbImages(context)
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
                        .width(760.dp)
                        .heightIn(min = 360.dp, max = 520.dp)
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
                        // Top Header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s("Choose Wallpaper (TV / USB)", "Pilih Wallpaper (TV / USB)"),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = s(
                                        "Scans internal Download/Pictures folders & connected USB flash drives",
                                        "Memindai folder Download/Pictures internal & flashdisk USB yang terpasang"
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
                                    label = s("File Manager", "File Manager"),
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
                                            "Storage/Media permission is needed to read images from STB & USB.",
                                            "Izin penyimpanan diperlukan untuk membaca gambar dari STB & USB."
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

                        // Content area
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            when {
                                isLoading || isCopying -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Text(
                                            text = if (isCopying) {
                                                s("Applying wallpaper...", "Menerapkan wallpaper...")
                                            } else {
                                                s("Scanning images on TV / USB...", "Memindai gambar di TV / USB...")
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                                images.isEmpty() -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(horizontal = 24.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.6f),
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Text(
                                            text = s(
                                                "No images found in TV storage or USB.",
                                                "Belum ada gambar ditemukan di memori TV atau USB."
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = s(
                                                "Put .jpg / .png images in the Download or Pictures folder (or USB drive), open File Manager, or send from your phone via QR.",
                                                "Taruh gambar .jpg / .png di folder Download / Pictures (atau flashdisk USB), buka File Manager, atau kirim dari HP lewat QR."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f),
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            TvActionPill(
                                                label = s("Send via QR", "Kirim via QR"),
                                                icon = Icons.Rounded.QrCode2,
                                                selected = true,
                                                onClick = {
                                                    onDismiss()
                                                    onOpenQrTransfer()
                                                }
                                            )
                                            TvActionPill(
                                                label = s("Open File Manager", "Buka File Manager"),
                                                icon = Icons.Rounded.FolderOpen,
                                                onClick = onOpenExternalPicker
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(3),
                                        contentPadding = PaddingValues(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(images, key = { it.uri }) { entry ->
                                            LocalImageTile(
                                                entry = entry,
                                                onClick = {
                                                    isCopying = true
                                                    scope.launch {
                                                        val saved = withContext(Dispatchers.IO) {
                                                            copyWallpaperToInternal(context, entry.uri) ?: entry.uri
                                                        }
                                                        isCopying = false
                                                        onSelectWallpaperUri(saved)
                                                        onDismiss()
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
private fun LocalImageTile(
    entry: LocalImageEntry,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = tween(120),
        label = "imgTileScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(
                width = if (isFocused) 2.5.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(entry.uri)
                .crossfade(true)
                .size(480, 270)
                .build(),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Column {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.sourceLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
