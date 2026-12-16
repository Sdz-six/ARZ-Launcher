package com.monettv.launcher.ui.components

import android.app.ActivityManager
import android.content.Context
import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monettv.launcher.LauncherUiState
import com.monettv.launcher.data.AppItem
import com.monettv.launcher.theme.ProvideTvScaledDensity
import kotlinx.coroutines.delay
import java.util.Locale

private data class RamSnapshot(
    val usedMb: Long,
    val totalMb: Long,
    val percent: Int
)

private fun readRamSnapshot(context: Context): RamSnapshot = runCatching {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(mi)
    val totalMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
    val availMb = (mi.availMem / (1024L * 1024L)).coerceIn(0L, totalMb)
    val usedMb = (totalMb - availMb).coerceAtLeast(0L)
    val pct = ((usedMb * 100f) / totalMb.toFloat()).toInt().coerceIn(0, 100)
    RamSnapshot(usedMb = usedMb, totalMb = totalMb, percent = pct)
}.getOrDefault(RamSnapshot(0L, 1L, 0))

private fun formatRamMb(mb: Long): String = if (mb >= 1024L) {
    String.format(Locale.US, "%.1f GB", mb / 1024f)
} else {
    "$mb MB"
}

/**
 * tvOS-Launcher style Recent Apps Switcher with live RAM usage bar & cleanup.
 */
@Composable
fun RecentAppsOverlay(
    state: LauncherUiState,
    onLaunchApp: (AppItem) -> Unit,
    onCloseApp: (String) -> Unit,
    onCleanAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_500L)
            refreshTick++
        }
    }
    val ram = remember(refreshTick, state.recentApps.size) { readRamSnapshot(context) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(state.recentApps.size) {
        delay(60L)
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ProvideTvScaledDensity {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0A0F1A).copy(alpha = 0.86f),
                                Color(0xFF070B13).copy(alpha = 0.92f)
                            )
                        )
                    )
                    .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            ) {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 42.dp, vertical = 28.dp)
                ) {
                    // Top tvOS Header: Title on left + Live RAM Gauge & Clean Button on right
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) { detectTapGestures { } }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Recent Apps",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = com.monettv.launcher.ui.theme.s(
                                        "OK to open · Up / Menu to close app",
                                        "OK untuk buka · Atas / Menu untuk tutup aplikasi"
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }

                        // Live RAM Usage Pill + Clean RAM Button
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .width(230.dp)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Memory,
                                                contentDescription = null,
                                                tint = Color(0xFF93C5FD),
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "RAM ${ram.percent}%",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White
                                            )
                                        }
                                        Text(
                                            text = "${formatRamMb(ram.usedMb)} / ${formatRamMb(ram.totalMb)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f))
                                    ) {
                                        val barColor = when {
                                            ram.percent >= 85 -> Color(0xFFF87171)
                                            ram.percent >= 65 -> Color(0xFFFBBF24)
                                            else -> Color(0xFF60A5FA)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(ram.percent / 100f)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(barColor)
                                        )
                                    }
                                }
                            }

                            TvActionPill(
                                label = com.monettv.launcher.ui.theme.s("Clean RAM", "Bersihkan RAM"),
                                icon = Icons.Rounded.CleaningServices,
                                selected = state.recentApps.isEmpty(),
                                onClick = {
                                    onCleanAll()
                                    refreshTick++
                                },
                                modifier = if (state.recentApps.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier
                            )
                        }
                    }

                    // Center: tvOS App Switcher Cards
                    if (state.recentApps.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = com.monettv.launcher.ui.theme.s("No recent apps yet", "Belum ada aplikasi terbaru"),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                    Text(
                                        text = com.monettv.launcher.ui.theme.s(
                                            "Recently opened apps will appear here.",
                                            "Aplikasi yang baru dibuka akan muncul di sini."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.68f)
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(22.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                itemsIndexed(state.recentApps, key = { _, app -> "recent_${app.packageName}" }) { idx, app ->
                                    TvOsSwitcherCard(
                                        app = app,
                                        label = state.displayLabel(app),
                                        iconShape = state.preferences.iconShape,
                                        cardSize = state.preferences.dockIconSize,
                                        onOpen = {
                                            onDismiss()
                                            onLaunchApp(app)
                                        },
                                        onClose = {
                                            onCloseApp(app.packageName)
                                            refreshTick++
                                        },
                                        modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvOsSwitcherCard(
    app: AppItem,
    label: String,
    iconShape: com.monettv.launcher.data.IconShape,
    cardSize: com.monettv.launcher.data.CardSize,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "tvOsCardScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.Transparent,
        animationSpec = tween(120),
        label = "tvOsCardBorder"
    )
    val shape = if (iconShape == com.monettv.launcher.data.IconShape.CIRCLE) CircleShape else RoundedCornerShape(iconShape.radiusDp.dp)
    val s = cardSize.scale
    val cardWidth = if (iconShape == com.monettv.launcher.data.IconShape.TV_BANNER) (196 * s).dp else (120 * s).dp
    val cardHeight = if (iconShape == com.monettv.launcher.data.IconShape.TV_BANNER) (112 * s).dp else (120 * s).dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Box(modifier = Modifier.width(cardWidth).height(cardHeight)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(if (isFocused) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                    .border(BorderStroke(2.dp, borderColor), shape)
                    .onFocusChanged { isFocused = it.isFocused }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyUp &&
                            (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU ||
                                keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                                keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DEL)
                        ) {
                            onClose()
                            true
                        } else false
                    }
                    .combinedClickable(onClick = onOpen, onLongClick = onClose)
                    .focusable()
            ) {
                if (iconShape == com.monettv.launcher.data.IconShape.TV_BANNER && app.banner != null) {
                    DrawableImage(
                        drawable = app.banner,
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    DrawableImage(
                        drawable = app.icon ?: app.banner,
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size((84 * s).dp)
                            .clip(shape)
                    )
                }
            }

            // Close button at top-right (focusable with D-pad & clickable by touch/mouse)
            var closeFocused by remember { mutableStateOf(false) }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (closeFocused) Color.White else Color.Black.copy(alpha = 0.60f))
                    .border(1.5.dp, if (closeFocused) Color.White else Color.White.copy(alpha = 0.35f), CircleShape)
                    .onFocusChanged { closeFocused = it.isFocused }
                    .combinedClickable(onClick = onClose)
                    .focusable()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup $label",
                    tint = if (closeFocused) Color(0xFF0D163D) else Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (isFocused) Color.White else Color.White.copy(alpha = 0.80f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
