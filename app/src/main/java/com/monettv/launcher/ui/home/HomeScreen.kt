package com.monettv.launcher.ui.home

import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import com.monettv.launcher.ui.components.rememberTvCardKeyHandler
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monettv.launcher.LauncherUiState
import com.monettv.launcher.data.AppItem
import com.monettv.launcher.data.ClockPosition
import com.monettv.launcher.data.IconShape
import com.monettv.launcher.ui.components.DrawableImage
import com.monettv.launcher.util.NowPlayingState
import com.monettv.launcher.util.WeatherInfo
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: LauncherUiState,
    onLaunchApp: (AppItem) -> Unit,
    onAppMenu: (AppItem) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenRecentApps: () -> Unit = {},
    onOpenControlPanel: () -> Unit,
    onOpenSettings: () -> Unit,
    onMediaPrevious: () -> Unit,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    onMediaSeekTo: (Long) -> Unit,
    onGrantMediaAccess: () -> Unit,
    hasUpdateAvailable: Boolean = false,
    onOpenUpdateDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    val firstDockFocus = remember { FocusRequester() }
    var focusedDockLabel by remember { mutableStateOf<String?>(null) }
    var hasDockInteraction by remember { mutableStateOf(false) }
    var touchHoveredKey by remember { mutableStateOf<String?>(null) }
    val itemBoundsMap = remember { mutableStateMapOf<String, Pair<Rect, String>>() }

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    LaunchedEffect(state.dockApps.size) {
        runCatching { firstDockFocus.requestFocus() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Top-left Vinyl Disc Mini-Widget -> Shown while music is playing, buffering, or paused in active session
        val showMusicWidget = prefs.showNowPlaying && (state.nowPlaying.isPlaying || state.nowPlaying.isSystemMusicPlaying || state.nowPlaying.isActive)
        var isMusicExpanded by remember { mutableStateOf(false) }
        LaunchedEffect(showMusicWidget) {
            if (!showMusicWidget) isMusicExpanded = false
        }

        if (showMusicWidget) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 24.dp, start = 28.dp)
            ) {
                TopLeftNowPlayingWidget(
                    nowPlaying = state.nowPlaying,
                    expanded = isMusicExpanded,
                    onToggleExpand = { isMusicExpanded = !isMusicExpanded },
                    onPrevious = onMediaPrevious,
                    onPlayPause = onMediaPlayPause,
                    onNext = onMediaNext,
                    onSeekTo = onMediaSeekTo,
                    onGrantAccess = onGrantMediaAccess
                )
            }
        }

        // Top-right Update Reminder Badge (if available) + Control Panel button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 26.dp, end = 34.dp)
        ) {
            if (hasUpdateAvailable) {
                com.monettv.launcher.ui.components.TvActionPill(
                    label = com.monettv.launcher.ui.theme.s("Update Available", "Update Tersedia"),
                    icon = Icons.Rounded.SystemUpdate,
                    selected = true,
                    onClick = onOpenUpdateDialog
                )
            }
            TopRightControlButton(onClick = onOpenControlPanel)
        }

        // Isolated Clock + Greeting + Weather block (movable via ClockPosition!)
        val clockAlignment = when (prefs.clockPosition) {
            ClockPosition.TOP_CENTER -> Alignment.TopCenter
            ClockPosition.TOP_LEFT -> Alignment.TopStart
            ClockPosition.TOP_RIGHT -> Alignment.TopEnd
            ClockPosition.BOTTOM_LEFT -> Alignment.BottomStart
        }
        val clockPadding = when (prefs.clockPosition) {
            ClockPosition.TOP_CENTER -> PaddingValues(top = 34.dp)
            ClockPosition.TOP_LEFT -> PaddingValues(top = if (showMusicWidget) 92.dp else 30.dp, start = 36.dp)
            ClockPosition.TOP_RIGHT -> PaddingValues(top = 82.dp, end = 34.dp)
            ClockPosition.BOTTOM_LEFT -> PaddingValues(bottom = 132.dp, start = 36.dp)
        }
        val clockHorizontalAlign = when (prefs.clockPosition) {
            ClockPosition.TOP_CENTER -> Alignment.CenterHorizontally
            ClockPosition.TOP_LEFT, ClockPosition.BOTTOM_LEFT -> Alignment.Start
            ClockPosition.TOP_RIGHT -> Alignment.End
        }

        HomeClockAndWeatherBlock(
            greetingName = prefs.activeProfile.greetingName,
            showGreeting = prefs.showGreeting,
            showDate = prefs.showDate,
            showWeather = prefs.showWeather,
            showClock = prefs.showClock,
            use24HourClock = prefs.use24HourClock,
            clockOpacity = prefs.clockOpacity,
            weather = state.weather,
            weatherCity = prefs.weatherCity,
            horizontalAlignment = clockHorizontalAlign,
            modifier = Modifier
                .align(clockAlignment)
                .padding(clockPadding)
        )

        // Bottom Floating Frosted Glass Dock (60fps GPU spring + touch-slide preview on phone!)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp, start = 36.dp, end = 36.dp)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        hasDockInteraction = true
                        if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                            onOpenDrawer()
                            true
                        } else false
                    } else false
                }
        ) {
            // Fixed-height floating tooltip slot above dock (hidden until user presses/touches)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.height(32.dp)
            ) {
                val label = focusedDockLabel
                val showTooltip = prefs.showDockTooltips && hasDockInteraction && !label.isNullOrBlank()
                val tooltipAlpha by animateFloatAsState(
                    targetValue = if (showTooltip) 1f else 0f,
                    animationSpec = tween(120, easing = FastOutSlowInEasing),
                    label = "tooltipAlpha"
                )
                val tooltipScale by animateFloatAsState(
                    targetValue = if (showTooltip) 1f else 0.92f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                    label = "tooltipScale"
                )
                if (showTooltip && !label.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = tooltipAlpha
                                scaleX = tooltipScale
                                scaleY = tooltipScale
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            var dockWindowLeft by remember { mutableLongStateOf(0L) }
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.Black.copy(alpha = prefs.dockGlassOpacity.coerceIn(0.20f, 0.82f)),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .onGloballyPositioned { coords ->
                        dockWindowLeft = coords.boundsInWindow().left.toLong()
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val activePointer = event.changes.firstOrNull { it.pressed }
                                if (activePointer != null) {
                                    hasDockInteraction = true
                                    val windowX = dockWindowLeft.toFloat() + activePointer.position.x
                                    val hit = itemBoundsMap.entries.firstOrNull { (_, pair) ->
                                        windowX in pair.first.left..pair.first.right
                                    }
                                    if (hit != null) {
                                        touchHoveredKey = hit.key
                                        focusedDockLabel = hit.value.second
                                    }
                                } else {
                                    if (touchHoveredKey != null) {
                                        touchHoveredKey = null
                                        hasDockInteraction = false
                                    }
                                }
                            }
                        }
                    }
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(state.dockApps, key = { _, app -> "dock_${app.packageName}" }) { idx, app ->
                        val itemKey = "dock_${app.packageName}"
                        val label = state.displayLabel(app)
                        DockAppIcon(
                            label = label,
                            app = app,
                            iconShape = prefs.iconShape,
                            sizeScale = prefs.dockIconSize.scale,
                            isTouchHighlighted = touchHoveredKey == itemKey,
                            onFocusChange = { focused ->
                                if (focused) focusedDockLabel = label
                            },
                            onClick = { onLaunchApp(app) },
                            onLongClick = { onAppMenu(app) },
                            modifier = (if (idx == 0) Modifier.focusRequester(firstDockFocus) else Modifier)
                                .onGloballyPositioned { coords ->
                                    itemBoundsMap[itemKey] = coords.boundsInWindow() to label
                                }
                        )
                    }

                    item(key = "dock_recent_apps") {
                        val itemKey = "dock_recent_apps"
                        DockUtilityIcon(
                            label = "Recent Apps",
                            icon = Icons.Rounded.History,
                            iconShape = prefs.iconShape,
                            sizeScale = prefs.dockIconSize.scale,
                            isTouchHighlighted = touchHoveredKey == itemKey,
                            onFocusChange = { focused ->
                                if (focused) focusedDockLabel = "Recent Apps"
                            },
                            onClick = onOpenRecentApps,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                itemBoundsMap[itemKey] = coords.boundsInWindow() to "Recent Apps"
                            }
                        )
                    }

                    item(key = "dock_all_apps") {
                        val itemKey = "dock_all_apps"
                        val allAppsLabel = com.monettv.launcher.ui.theme.s("All Apps", "Semua Aplikasi")
                        DockUtilityIcon(
                            label = allAppsLabel,
                            icon = Icons.Rounded.Apps,
                            iconShape = prefs.iconShape,
                            sizeScale = prefs.dockIconSize.scale,
                            isTouchHighlighted = touchHoveredKey == itemKey,
                            onFocusChange = { focused ->
                                if (focused) focusedDockLabel = allAppsLabel
                            },
                            onClick = onOpenDrawer,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                itemBoundsMap[itemKey] = coords.boundsInWindow() to allAppsLabel
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopRightControlButton(onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "ctrlScale"
    )
    val bg by animateColorAsState(
        if (isFocused) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.34f),
        animationSpec = tween(140),
        label = "ctrlBg"
    )
    val tint by animateColorAsState(
        if (isFocused) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.92f),
        animationSpec = tween(140),
        label = "ctrlTint"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.22f),
                shape = CircleShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
    ) {
        Icon(Icons.Rounded.Tune, contentDescription = "Control Panel", tint = tint, modifier = Modifier.size(21.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockAppIcon(
    label: String,
    app: AppItem,
    iconShape: IconShape,
    sizeScale: Float,
    isTouchHighlighted: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val cardKeyHandler = rememberTvCardKeyHandler(onClick = onClick, onLongClick = onLongClick)
    val active = isFocused || isTouchHighlighted

    val scale by animateFloatAsState(
        targetValue = if (active) 1.18f else 1.0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "dockScale"
    )
    val liftPx by animateFloatAsState(
        targetValue = if (active) -10f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "dockLift"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(120),
        label = "dockBorder"
    )
    val shape = if (iconShape == IconShape.CIRCLE) CircleShape else RoundedCornerShape(16.dp)
    val boxSize = (62 * sizeScale).dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(boxSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = liftPx
            }
            .clip(shape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(
                width = if (active) 2.5.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .onFocusChanged {
                isFocused = it.isFocused
                onFocusChange(it.isFocused)
            }
            .onPreviewKeyEvent(cardKeyHandler)
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onLongClick,
                onLongClick = onLongClick
            )
    ) {
        DrawableImage(
            drawable = app.icon ?: app.banner,
            contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockUtilityIcon(
    label: String,
    icon: ImageVector,
    iconShape: IconShape,
    sizeScale: Float,
    isTouchHighlighted: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val active = isFocused || isTouchHighlighted

    val scale by animateFloatAsState(
        targetValue = if (active) 1.18f else 1.0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "utilScale"
    )
    val liftPx by animateFloatAsState(
        targetValue = if (active) -10f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "utilLift"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.18f),
        animationSpec = tween(120),
        label = "utilBorder"
    )
    val shape = if (iconShape == IconShape.CIRCLE) CircleShape else RoundedCornerShape(16.dp)
    val boxSize = (62 * sizeScale).dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(boxSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = liftPx
            }
            .clip(shape)
            .background(
                if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                else Color(0xFF2B2F36).copy(alpha = 0.88f)
            )
            .border(
                width = if (active) 2.5.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .onFocusChanged {
                isFocused = it.isFocused
                onFocusChange(it.isFocused)
            }
            .combinedClickable(onClick = onClick)
            .focusable()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size((28 * sizeScale).dp)
        )
    }
}

@Composable
fun HomeClockAndWeatherBlock(
    greetingName: String,
    showGreeting: Boolean,
    showDate: Boolean,
    showWeather: Boolean,
    showClock: Boolean,
    use24HourClock: Boolean,
    clockOpacity: Float,
    weather: WeatherInfo?,
    weatherCity: String,
    horizontalAlignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
    weatherBelowDate: Boolean = false
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val appLang = com.monettv.launcher.ui.theme.LocalAppLanguage.current
    val greeting = remember(nowMillis, greetingName, appLang) {
        val hour = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        val period = when (hour) {
            in 4..10 -> com.monettv.launcher.ui.theme.tr("Good Morning", "Selamat Pagi", appLang)
            in 11..14 -> com.monettv.launcher.ui.theme.tr("Good Afternoon", "Selamat Siang", appLang)
            in 15..18 -> com.monettv.launcher.ui.theme.tr("Good Evening", "Selamat Sore", appLang)
            else -> com.monettv.launcher.ui.theme.tr("Good Night", "Selamat Malam", appLang)
        }
        "$period $greetingName"
    }

    val dateStr = remember(nowMillis, appLang) {
        val loc = if (appLang == com.monettv.launcher.data.AppLanguage.EN) Locale.ENGLISH else Locale("id", "ID")
        SimpleDateFormat("d MMMM yyyy", loc).format(Date(nowMillis))
    }

    val isNightLocal = remember(nowMillis) {
        val h = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        h < 6 || h >= 18
    }

    val timeStr = remember(nowMillis, use24HourClock) {
        val pattern = if (use24HourClock) "H:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(nowMillis))
    }

    Column(
        horizontalAlignment = horizontalAlignment,
        modifier = modifier
    ) {
        if (showGreeting) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.92f)
            )
        }

        val weatherDisplay = when {
            weather == null -> weatherCity
            weather.city.isNotBlank() -> "${weather.formatted(appLang)} · ${weather.city}"
            else -> weather.formatted(appLang)
        }

        if (weatherBelowDate) {
            if (showDate) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
            if (showWeather) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val weatherIcon = resolveWeatherIcon(
                        code = weather?.weatherCode ?: 0,
                        isDay = weather?.isDay ?: !isNightLocal
                    )
                    Icon(
                        imageVector = weatherIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = weatherDisplay,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        } else if (showDate || showWeather) {
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showDate) {
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                if (showDate && showWeather) {
                    Spacer(modifier = Modifier.width(6.dp))
                }
                if (showWeather) {
                    val weatherIcon = resolveWeatherIcon(
                        code = weather?.weatherCode ?: 0,
                        isDay = weather?.isDay ?: !isNightLocal
                    )
                    Icon(
                        imageVector = weatherIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = weatherDisplay,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        if (showClock) {
            if (!weatherBelowDate) {
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = timeStr,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = if (weatherBelowDate) 96.sp else 112.sp,
                    lineHeight = if (weatherBelowDate) 94.sp else 114.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-3).sp,
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                ),
                color = Color.White.copy(alpha = clockOpacity.coerceIn(0.30f, 0.96f))
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopLeftNowPlayingWidget(
    nowPlaying: NowPlayingState,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onGrantAccess: () -> Unit,
    discSize: androidx.compose.ui.unit.Dp = 54.dp
) {
    val isSpinning = nowPlaying.isPlaying || (!nowPlaying.hasPermission && nowPlaying.isSystemMusicPlaying)

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = 0.78f)))
                .togetherWith(fadeOut(tween(140)) + scaleOut(targetScale = 0.88f))
        },
        label = "vinylExpandAnim"
    ) { isOpen ->
        if (!isOpen) {
            RotatingVinylDiscButton(
                albumArt = nowPlaying.albumArt,
                isSpinning = isSpinning,
                discSize = discSize,
                onClick = onToggleExpand
            )
        } else {
            ExpandedVinylPlayerCard(
                nowPlaying = nowPlaying,
                onCollapse = onToggleExpand,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onSeekTo = onSeekTo,
                onGrantAccess = onGrantAccess
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RotatingVinylDiscButton(
    albumArt: android.graphics.Bitmap?,
    isSpinning: Boolean,
    discSize: androidx.compose.ui.unit.Dp = 54.dp,
    onClick: () -> Unit
) {
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var isFocused by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        )
    }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isSpinning, isResumed) {
        if (!isSpinning || !isResumed) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtSec = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            rotationDeg = (rotationDeg + dtSec * 48f) % 360f
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "vinylScale"
    )
    val artBitmap = remember(albumArt) { albumArt?.asImageBitmap() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(discSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = rotationDeg
            }
            .clip(CircleShape)
            .background(Color(0xFF14171C))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.28f),
                shape = CircleShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
    ) {
        // Concentric vinyl grooves
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(color = Color.White.copy(alpha = 0.10f), radius = r * 0.84f, style = Stroke(width = 1.2f))
            drawCircle(color = Color.White.copy(alpha = 0.08f), radius = r * 0.68f, style = Stroke(width = 1.2f))
            drawCircle(color = Color.White.copy(alpha = 0.12f), radius = r * 0.54f, style = Stroke(width = 1.2f))
        }

        // Center album art label
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(discSize * 0.48f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
        ) {
            if (artBitmap != null) {
                Image(
                    bitmap = artBitmap,
                    contentDescription = "Vinyl Cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = "Pemutar Musik",
                    tint = Color.White,
                    modifier = Modifier.size(discSize * 0.26f)
                )
            }
            // Tiny spindle hole
            Box(
                modifier = Modifier
                    .size(discSize * 0.10f)
                    .clip(CircleShape)
                    .background(Color(0xFF14171C))
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpandedVinylPlayerCard(
    nowPlaying: NowPlayingState,
    onCollapse: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onGrantAccess: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF1A1F26).copy(alpha = 0.52f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        modifier = Modifier.width(304.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.22f))
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (!nowPlaying.hasPermission) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(onClick = onGrantAccess)
                            .focusable()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Aktifkan Info Lagu",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    MediaMiniButton(Icons.Rounded.Close, "Tutup", onCollapse)
                }
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MediaMiniButton(Icons.Rounded.SkipPrevious, "Sebelumnya", onPrevious)
                    Spacer(modifier = Modifier.width(12.dp))
                    MediaMiniButton(Icons.Rounded.PlayArrow, "Putar / Jeda", onPlayPause, highlighted = true)
                    Spacer(modifier = Modifier.width(12.dp))
                    MediaMiniButton(Icons.Rounded.SkipNext, "Berikutnya", onNext)
                }
            } else {
                // Header: Album Art + Title/Artist + Close button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                    ) {
                        val art = remember(nowPlaying.albumArt) { nowPlaying.albumArt?.asImageBitmap() }
                        if (art != null) {
                            Image(
                                bitmap = art,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nowPlaying.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (nowPlaying.artist.isNotBlank()) {
                            Text(
                                text = nowPlaying.artist,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                                color = Color.White.copy(alpha = 0.74f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    MediaMiniButton(Icons.Rounded.Close, "Ringkas", onCollapse)
                }

                // Interactive Seekbar (Touch drag/tap + D-pad Left/Right ±5s)
                if (nowPlaying.durationMs > 0L) {
                    SeekableMusicBar(
                        positionMs = nowPlaying.positionMs,
                        durationMs = nowPlaying.durationMs,
                        canSeek = nowPlaying.canSeek,
                        onSeekTo = onSeekTo
                    )
                }

                // Controls: Prev, Play/Pause, Next
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MediaMiniButton(Icons.Rounded.SkipPrevious, "Sebelumnya", onPrevious)
                    Spacer(modifier = Modifier.width(12.dp))
                    MediaMiniButton(
                        icon = if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (nowPlaying.isPlaying) "Jeda" else "Putar",
                        onClick = onPlayPause,
                        highlighted = true
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    MediaMiniButton(Icons.Rounded.SkipNext, "Berikutnya", onNext)
                }
            }
        }
    }
}

@Composable
private fun SeekableMusicBar(
    positionMs: Long,
    durationMs: Long,
    canSeek: Boolean,
    onSeekTo: (Long) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var scrubbingFraction by remember { mutableStateOf<Float?>(null) }
    val currentFraction = scrubbingFraction ?: (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = (currentFraction * durationMs).toLong()

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Slider(
            value = currentFraction,
            enabled = canSeek,
            onValueChange = { frac ->
                if (canSeek) scrubbingFraction = frac.coerceIn(0f, 1f)
            },
            onValueChangeFinished = {
                if (canSeek) {
                    scrubbingFraction?.let { frac ->
                        onSeekTo((frac * durationMs).toLong())
                    }
                }
                scrubbingFraction = null
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                disabledThumbColor = Color.White.copy(alpha = 0.7f),
                disabledActiveTrackColor = Color.White.copy(alpha = 0.85f),
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.20f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isFocused) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                .onFocusChanged { isFocused = it.isFocused }
                .onPreviewKeyEvent { keyEvent ->
                    if (canSeek && keyEvent.type == KeyEventType.KeyDown) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                onSeekTo((positionMs - 5_000L).coerceAtLeast(0L))
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                onSeekTo((positionMs + 5_000L).coerceAtMost(durationMs))
                                true
                            }
                            else -> false
                        }
                    } else false
                }
        )

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = formatDuration(displayPosMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                color = Color.White.copy(alpha = 0.74f)
            )
            if (!canSeek) {
                Text(
                    text = "Seek dibatasi app ini",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                    color = Color.White.copy(alpha = 0.55f)
                )
            }
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                color = Color.White.copy(alpha = 0.74f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaMiniButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    highlighted: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            highlighted -> Color.White.copy(alpha = 0.22f)
            else -> Color.White.copy(alpha = 0.10f)
        },
        animationSpec = tween(120),
        label = "mediaBtnBg"
    )
    val tint by animateColorAsState(
        targetValue = if (isFocused) Color(0xFF14181F) else Color.White,
        animationSpec = tween(120),
        label = "mediaBtnTint"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(bg)
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(17.dp))
    }
}

fun resolveWeatherIcon(code: Int, isDay: Boolean): ImageVector = when (code) {
    0, 1 -> if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
    2, 3, 45, 48 -> Icons.Rounded.Cloud
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> Icons.Rounded.Grain
    95, 96, 99 -> Icons.Rounded.Thunderstorm
    else -> if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.getDefault(), "%d:%02d", mins, secs)
}
