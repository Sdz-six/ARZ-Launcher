package com.monettv.launcher.ui.components

import android.graphics.drawable.Drawable
import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.monettv.launcher.data.AppFolder
import com.monettv.launcher.data.AppItem
import com.monettv.launcher.data.CardSize
import com.monettv.launcher.data.IconShape
import com.monettv.launcher.data.WallpaperPresets
import java.io.File

@Composable
fun ArzWallpaperBackground(
    presetId: String,
    customWallpaperUri: String?,
    blurDp: Float,
    brightness: Float,
    modifier: Modifier = Modifier
) {
    val preset = WallpaperPresets.byId(presetId)
    val primaryColor = MaterialTheme.colorScheme.primary
    val blurModifier = if (blurDp > 0.5f) Modifier.blur(blurDp.dp) else Modifier

    Box(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().then(blurModifier)) {
            if (!customWallpaperUri.isNullOrBlank()) {
                val context = LocalContext.current
                val modelData: Any = when {
                    customWallpaperUri.startsWith("/") -> File(customWallpaperUri)
                    customWallpaperUri.startsWith("file://") -> {
                        val path = android.net.Uri.parse(customWallpaperUri).path
                        if (!path.isNullOrBlank()) File(path) else customWallpaperUri
                    }
                    else -> customWallpaperUri
                }
                val request = remember(modelData) {
                    ImageRequest.Builder(context)
                        .data(modelData)
                        .size(1920, 1080)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(colors = preset.gradientColors))
                )
                // Ambient Monet horizon glow
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(primaryColor.copy(alpha = 0.24f), Color.Transparent),
                                radius = 980f
                            )
                        )
                )
                // Scenic alpine mountain & lake reflection silhouette (inspired by reference!)
                if (preset.hasMountainSilhouette) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val horizonY = h * 0.56f

                        val mountain = Path().apply {
                            moveTo(0f, horizonY)
                            lineTo(w * 0.14f, h * 0.36f)
                            lineTo(w * 0.26f, h * 0.48f)
                            lineTo(w * 0.42f, h * 0.42f)
                            lineTo(w * 0.50f, h * 0.27f)
                            lineTo(w * 0.58f, h * 0.43f)
                            lineTo(w * 0.76f, h * 0.47f)
                            lineTo(w * 0.89f, h * 0.34f)
                            lineTo(w, h * 0.42f)
                            lineTo(w, horizonY)
                            close()
                        }
                        drawPath(mountain, Color(0xFF0A1019).copy(alpha = 0.88f))

                        // Subtle lake reflection below horizon
                        val reflection = Path().apply {
                            moveTo(0f, horizonY)
                            lineTo(w * 0.14f, h * 0.74f)
                            lineTo(w * 0.26f, h * 0.64f)
                            lineTo(w * 0.42f, h * 0.69f)
                            lineTo(w * 0.50f, h * 0.84f)
                            lineTo(w * 0.58f, h * 0.68f)
                            lineTo(w * 0.76f, h * 0.65f)
                            lineTo(w * 0.89f, h * 0.76f)
                            lineTo(w, h * 0.70f)
                            lineTo(w, horizonY)
                            close()
                        }
                        drawPath(reflection, Color(0xFF080D15).copy(alpha = 0.52f))
                    }
                }
            }
        }

        // Brightness / readability scrim
        val darkAlpha = (1f - brightness.coerceIn(0.25f, 1.0f)).coerceIn(0.08f, 0.78f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = (darkAlpha * 0.75f).coerceIn(0.10f, 0.75f)),
                            Color.Black.copy(alpha = (darkAlpha * 0.45f).coerceIn(0.05f, 0.65f)),
                            Color.Black.copy(alpha = (darkAlpha * 1.15f).coerceIn(0.22f, 0.85f))
                        )
                    )
                )
        )
    }
}

@Composable
fun rememberTvCardKeyHandler(
    onClick: () -> Unit,
    onLongClick: () -> Unit
): (androidx.compose.ui.input.key.KeyEvent) -> Boolean {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var pendingClickJob by remember { mutableStateOf<Job?>(null) }

    return { keyEvent ->
        val native = keyEvent.nativeKeyEvent
        val code = native.keyCode
        val isSelectKey = code == KeyEvent.KEYCODE_DPAD_CENTER ||
            code == KeyEvent.KEYCODE_ENTER ||
            code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            code == KeyEvent.KEYCODE_BUTTON_A

        val isMenuKey = code == KeyEvent.KEYCODE_MENU ||
            code == KeyEvent.KEYCODE_BOOKMARK ||
            code == KeyEvent.KEYCODE_INFO ||
            code == KeyEvent.KEYCODE_GUIDE ||
            code == KeyEvent.KEYCODE_BUTTON_X ||
            code == KeyEvent.KEYCODE_BUTTON_Y

        if (keyEvent.type == KeyEventType.KeyUp && isMenuKey) {
            pendingClickJob?.cancel()
            pendingClickJob = null
            onLongClick()
            true
        } else if (isSelectKey) {
            when (keyEvent.type) {
                KeyEventType.KeyDown -> {
                    if (native.repeatCount == 0) {
                        if (pendingClickJob != null) {
                            // Double click detected within 280ms -> open App Action Menu
                            pendingClickJob?.cancel()
                            pendingClickJob = null
                            onLongClick()
                        } else {
                            pendingClickJob = scope.launch {
                                delay(280L)
                                pendingClickJob = null
                                onClick()
                            }
                        }
                    }
                    true
                }
                KeyEventType.KeyUp -> true
                else -> false
            }
        } else {
            false
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvAppCard(
    app: AppItem,
    displayLabel: String,
    iconShape: IconShape,
    cardSize: CardSize,
    showLabel: Boolean,
    isPinned: Boolean = false,
    isHidden: Boolean = false,
    isLocked: Boolean = false,
    onFocus: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val cardKeyHandler = rememberTvCardKeyHandler(onClick = onClick, onLongClick = onLongClick)

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "cardScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.Transparent,
        animationSpec = tween(120),
        label = "borderColor"
    )

    val shape = if (iconShape == IconShape.CIRCLE) CircleShape else RoundedCornerShape(iconShape.radiusDp.dp)
    val s = cardSize.scale

    val cardWidth = if (iconShape == IconShape.TV_BANNER) (176 * s).dp else (106 * s).dp
    val cardHeight = if (iconShape == IconShape.TV_BANNER) (100 * s).dp else (106 * s).dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Box(
            modifier = Modifier
                .width(cardWidth)
                .height(cardHeight)
                .clip(shape)
                .background(
                    if (isFocused) Color.White.copy(alpha = 0.16f)
                    else Color.Transparent
                )
                .border(BorderStroke(2.dp, borderColor), shape)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onFocus()
                }
                .onPreviewKeyEvent(cardKeyHandler)
                .combinedClickable(
                    onClick = onClick,
                    onDoubleClick = onLongClick,
                    onLongClick = onLongClick
                )
        ) {
            if (iconShape == IconShape.TV_BANNER && app.banner != null) {
                DrawableImage(
                    drawable = app.banner,
                    contentDescription = displayLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    DrawableImage(
                        drawable = app.icon ?: app.banner,
                        contentDescription = displayLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size((74 * s).dp)
                            .clip(shape)
                    )
                }
            }

            if (isHidden || isLocked) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    if (isLocked) {
                        StatusDot(Icons.Rounded.Lock, Color(0xFFF59E0B), Color.Black)
                    }
                    if (isHidden) {
                        StatusDot(Icons.Rounded.VisibilityOff, Color.Black.copy(alpha = 0.75f), Color.White)
                    }
                }
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = displayLabel,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StatusDot(icon: ImageVector, bg: Color, tint: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(bg)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
    }
}

internal object IconBitmapCache {
    // 8 MB cap measured in KB so icons/banners never bloat RAM on 1-2 GB STBs
    private val cache = object : android.util.LruCache<Int, androidx.compose.ui.graphics.ImageBitmap>(8 * 1024) {
        override fun sizeOf(key: Int, value: androidx.compose.ui.graphics.ImageBitmap): Int =
            ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
    }

    fun getCached(drawable: Drawable): androidx.compose.ui.graphics.ImageBitmap? =
        cache.get(System.identityHashCode(drawable))

    fun trimCache(clearAll: Boolean = false) {
        if (clearAll) {
            cache.evictAll()
        } else {
            cache.trimToSize(2 * 1024)
        }
    }

    suspend fun getOrLoadAsync(drawable: Drawable): androidx.compose.ui.graphics.ImageBitmap? {
        val key = System.identityHashCode(drawable)
        cache.get(key)?.let { return it }
        val bmp = withContext(Dispatchers.Default) {
            runCatching {
                val rawW = drawable.intrinsicWidth.takeIf { d -> d > 0 } ?: 96
                val rawH = drawable.intrinsicHeight.takeIf { d -> d > 0 } ?: 96
                val maxW = if (rawW > rawH * 1.4f) 240 else 96
                val maxH = if (rawW > rawH * 1.4f) 135 else 96
                val scale = minOf(1f, maxW.toFloat() / rawW, maxH.toFloat() / rawH)
                val w = (rawW * scale).toInt().coerceAtLeast(1)
                val h = (rawH * scale).toInt().coerceAtLeast(1)
                drawable.toBitmap(w, h).asImageBitmap()
            }.getOrNull()
        } ?: return null
        cache.put(key, bmp)
        return bmp
    }
}

@Composable
fun DrawableImage(
    drawable: Drawable?,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState(
        initialValue = drawable?.let { IconBitmapCache.getCached(it) },
        key1 = drawable
    ) {
        if (value == null && drawable != null) {
            value = IconBitmapCache.getOrLoadAsync(drawable)
        }
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.Apps,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(6.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvActionPill(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        label = "pillScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> MaterialTheme.colorScheme.primary
            selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)
        },
        label = "pillBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused -> MaterialTheme.colorScheme.onPrimary
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        },
        label = "pillFg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .scale(scale)
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.16f),
                shape = CircleShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(17.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun AppActionDialog(
    app: AppItem,
    currentLabel: String,
    isPinned: Boolean,
    isHidden: Boolean,
    isLocked: Boolean,
    folders: List<AppFolder>,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleHide: () -> Unit,
    onToggleLock: () -> Unit,
    onRename: (String) -> Unit,
    onToggleFolder: (String) -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    var showRenameInput by remember { mutableStateOf(false) }
    var renameText by remember(currentLabel) { mutableStateOf(currentLabel) }
    val openedAtMs = remember { System.currentTimeMillis() }

    Dialog(onDismissRequest = onDismiss) {
        FrostedGlassDialogSurface(
            modifier = Modifier
                .width(440.dp)
                .onPreviewKeyEvent { keyEvent ->
                    // Swallow the KeyUp from releasing the D-pad hold that opened this menu
                    keyEvent.type == KeyEventType.KeyUp &&
                        (System.currentTimeMillis() - openedAtMs) < 350L
                }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DrawableImage(
                        drawable = app.icon ?: app.banner,
                        contentDescription = currentLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(currentLabel, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(app.packageName, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.65f), maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                DialogMenuRow(Icons.Rounded.PushPin, if (isPinned) com.monettv.launcher.ui.theme.s("Remove from Home Dock", "Hapus dari Dock Favorit") else com.monettv.launcher.ui.theme.s("Pin to Home Dock", "Tambahkan ke Dock Favorit")) {
                    onTogglePin()
                    onDismiss()
                }
                DialogMenuRow(if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, if (isLocked) com.monettv.launcher.ui.theme.s("Unlock PIN", "Buka Kunci PIN") else com.monettv.launcher.ui.theme.s("Lock with PIN", "Kunci dengan PIN")) {
                    onToggleLock()
                    onDismiss()
                }
                DialogMenuRow(Icons.Rounded.Edit, com.monettv.launcher.ui.theme.s("Rename", "Ubah Nama (Rename)")) {
                    showRenameInput = !showRenameInput
                }

                if (showRenameInput) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            singleLine = true,
                            placeholder = { Text(com.monettv.launcher.ui.theme.s("New name...", "Nama baru...")) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        TvActionPill(label = com.monettv.launcher.ui.theme.s("Save", "Simpan"), onClick = {
                            onRename(renameText)
                            onDismiss()
                        })
                    }
                }

                if (folders.isNotEmpty()) {
                    Text("Folder", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        folders.take(3).forEach { folder ->
                            val inFolder = folder.packages.contains(app.packageName)
                            TvActionPill(
                                label = folder.name,
                                icon = Icons.Rounded.Folder,
                                selected = inFolder,
                                onClick = { onToggleFolder(folder.id) }
                            )
                        }
                    }
                }

                DialogMenuRow(if (isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (isHidden) com.monettv.launcher.ui.theme.s("Show App", "Tampilkan Aplikasi") else com.monettv.launcher.ui.theme.s("Hide App", "Sembunyikan Aplikasi")) {
                    onToggleHide()
                    onDismiss()
                }
                DialogMenuRow(Icons.Rounded.Info, com.monettv.launcher.ui.theme.s("App Info (Android)", "Info Aplikasi (Android)"), onClick = onAppInfo)
                DialogMenuRow(Icons.Rounded.DeleteOutline, com.monettv.launcher.ui.theme.s("Uninstall App", "Uninstall Aplikasi"), onClick = onUninstall)
            }
        }
    }
}

@Composable
fun FrostedGlassDialogSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF1A1F26).copy(alpha = 0.56f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.Black.copy(alpha = 0.24f)
                    )
                )
            )
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialogMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = if (isFocused) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
        label = "menuRowBg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}
