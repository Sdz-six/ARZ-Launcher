package com.monettv.launcher.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monettv.launcher.LauncherUiState
import com.monettv.launcher.theme.ProvideTvScaledDensity
import com.monettv.launcher.ui.home.TopLeftNowPlayingWidget
import com.monettv.launcher.ui.home.resolveWeatherIcon
import com.monettv.launcher.util.NowPlayingState
import com.monettv.launcher.util.PermissionSnapshot
import com.monettv.launcher.util.QrTransferServer
import com.monettv.launcher.util.WeatherInfo
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ControlPanelSheet(
    state: LauncherUiState,
    locationRefreshKey: Int = 0,
    onRequestLocationPermission: () -> Unit = {},
    onDismiss: () -> Unit,
    onChangeBrightness: (Float) -> Unit,
    onOpenQrTransfer: () -> Unit,
    onStartScreensaver: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSystemAction: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = state.preferences
    val hasLocPerm = remember(locationRefreshKey) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    var networkLabel by remember(locationRefreshKey, hasLocPerm) {
        mutableStateOf(getConnectedNetworkLabel(context, hasLocPerm))
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasLocPerm) {
        DisposableEffect(locationRefreshKey, hasLocPerm) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    runCatching {
                        val info = caps.transportInfo as? WifiInfo
                        val ssid = info?.ssid?.trim()?.removeSurrounding("\"")?.trim().orEmpty()
                        if (ssid.isNotEmpty() && !ssid.equals("<unknown ssid>", ignoreCase = true)) {
                            networkLabel = ssid
                        }
                    }
                }
            }
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            runCatching { cm?.registerNetworkCallback(request, callback) }
            onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember { (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }
    var currentVol by remember {
        mutableIntStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2))
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    val timeText = remember(nowMillis, prefs.use24HourClock) {
        SimpleDateFormat(if (prefs.use24HourClock) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val appLang = com.monettv.launcher.ui.theme.LocalAppLanguage.current
    val dateText = remember(nowMillis, appLang) {
        val loc = if (appLang == com.monettv.launcher.data.AppLanguage.EN) Locale.ENGLISH else Locale("id", "ID")
        SimpleDateFormat("d MMMM yyyy", loc).format(Date(nowMillis))
    }

    val brightnessPercent = (prefs.wallpaperBrightness * 100f).roundToInt().coerceIn(25, 100)
    val firstFocus = remember { FocusRequester() }
    var visibleAnim by remember { mutableStateOf(false) }
    val cardScale by animateFloatAsState(
        targetValue = if (visibleAnim) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "cpScale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (visibleAnim) 1f else 0f,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "cpAlpha"
    )

    LaunchedEffect(Unit) {
        visibleAnim = true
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
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
        ) {
            val panelWidth = when (prefs.controlPanelSize) {
                com.monettv.launcher.data.ControlPanelSize.COMPACT -> 410.dp
                com.monettv.launcher.data.ControlPanelSize.MEDIUM -> 450.dp
                com.monettv.launcher.data.ControlPanelSize.LARGE -> 490.dp
            }
            val panelPad = when (prefs.controlPanelSize) {
                com.monettv.launcher.data.ControlPanelSize.COMPACT -> 12.dp
                com.monettv.launcher.data.ControlPanelSize.MEDIUM -> 14.dp
                com.monettv.launcher.data.ControlPanelSize.LARGE -> 16.dp
            }

            // Model 2: Floating Top-Right Pill Bar + 3 Transparent Glass Cards
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 18.dp, end = 22.dp)
                    .width(panelWidth)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
            ) {
                // Top Card: Time + Wi-Fi on left, 3 Transparent Circle Icons on right
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF1A1F26).copy(alpha = 0.46f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        Color.Black.copy(alpha = 0.18f)
                                    )
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        val btBattery = remember(locationRefreshKey) { getConnectedBluetoothBattery(context) }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1
                            )
                            if (btBattery != null) {
                                Text(
                                    text = "Remote BT · ${btBattery.second}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = Color(0xFF93C5FD),
                                    maxLines = 1
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ControlCircleButton(
                                icon = Icons.Rounded.Bluetooth,
                                label = "Bluetooth",
                                onClick = {
                                    onDismiss()
                                    onOpenSystemAction(Settings.ACTION_BLUETOOTH_SETTINGS)
                                },
                                modifier = Modifier.focusRequester(firstFocus)
                            )
                            ControlCircleButton(
                                icon = Icons.Rounded.Wifi,
                                label = com.monettv.launcher.ui.theme.s("Network", "Jaringan"),
                                onClick = {
                                    onDismiss()
                                    onOpenSystemAction(Settings.ACTION_WIFI_SETTINGS)
                                }
                            )
                            ControlCircleButton(
                                icon = Icons.Rounded.Settings,
                                label = com.monettv.launcher.ui.theme.s("TV Settings", "Setelan TV"),
                                onClick = {
                                    onDismiss()
                                    onOpenSystemAction(Settings.ACTION_SETTINGS)
                                }
                            )
                        }
                    }
                }

                // Body Card: 2 Side-by-Side Sliders + 3 Transparent Glass Tile Cards
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF1A1F26).copy(alpha = 0.46f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        Color.Black.copy(alpha = 0.22f)
                                    )
                                )
                            )
                            .padding(panelPad)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassSliderRow(
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    progress = currentVol.toFloat() / maxVol.toFloat(),
                                    valueText = currentVol.toString(),
                                    onStep = { delta ->
                                        val next = (currentVol + delta).coerceIn(0, maxVol)
                                        currentVol = next
                                        runCatching {
                                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                        }
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                GlassSliderRow(
                                    icon = Icons.Rounded.WbSunny,
                                    progress = (prefs.wallpaperBrightness - 0.25f) / 0.75f,
                                    valueText = brightnessPercent.toString(),
                                    onStep = { delta ->
                                        val next = (prefs.wallpaperBrightness + delta * 0.08f).coerceIn(0.25f, 1.0f)
                                        onChangeBrightness(next)
                                    }
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            GlassTileButton(
                                icon = Icons.Rounded.Image,
                                label = com.monettv.launcher.ui.theme.s("Customize", "Kustomisasi"),
                                onClick = onOpenSettings,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTileButton(
                                icon = Icons.Rounded.QrCode2,
                                label = com.monettv.launcher.ui.theme.s("Control Center", "Pusat Control"),
                                onClick = onOpenQrTransfer,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTileButton(
                                icon = Icons.Rounded.DarkMode,
                                label = "Screensaver",
                                onClick = onStartScreensaver,
                                modifier = Modifier.weight(1f)
                            )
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
private fun ControlCircleButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "circleScale"
    )
    val bg by animateColorAsState(
        targetValue = if (isFocused) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.10f),
        animationSpec = tween(130),
        label = "circleBg"
    )
    val tint = Color.White

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(42.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.18f),
                shape = CircleShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlassTileButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = if (isFocused) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.09f),
        animationSpec = tween(130),
        label = "tileBg"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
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
            .padding(horizontal = 6.dp, vertical = 12.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlassSliderRow(
    icon: ImageVector,
    progress: Float,
    valueText: String,
    onStep: (Int) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val clamped = progress.coerceIn(0f, 1f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isFocused) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            onStep(-1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onStep(1)
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .combinedClickable(onClick = { onStep(1) })
            .focusable()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.90f), modifier = Modifier.size(18.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.width(26.dp),
            textAlign = TextAlign.End
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlassCompactRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isFocused) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.90f), modifier = Modifier.size(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = Color.White.copy(alpha = 0.94f)
        )
    }
}

@Composable
fun QrTransferDialog(
    serverUrl: String,
    onDismiss: () -> Unit
) {
    val qrBitmap = remember(serverUrl) {
        QrTransferServer.generateQrBitmap(serverUrl, 480)?.asImageBitmap()
    }

    Dialog(onDismissRequest = onDismiss) {
        ProvideTvScaledDensity {
        FrostedGlassDialogSurface(
            modifier = Modifier.width(460.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(26.dp)
            ) {
                Text(
                    com.monettv.launcher.ui.theme.s("Control Center Portal", "Kirim Wallpaper dari HP"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = com.monettv.launcher.ui.theme.s(
                        "Scan the QR code below with your phone camera (make sure phone & TV are on the same Wi-Fi). You can send Wallpaper, Screensaver, or Backup JSON.",
                        "Scan QR Code di bawah pakai kamera HP (pastikan HP & STB di Wi-Fi yang sama). Bisa kirim Wallpaper, Screensaver, atau Backup JSON."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center
                )

                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .padding(10.dp)
                    ) {
                        Image(bitmap = qrBitmap, contentDescription = "QR Code", modifier = Modifier.fillMaxSize())
                    }
                }

                Text(
                    text = serverUrl,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                TvActionPill(
                    label = com.monettv.launcher.ui.theme.s("Close", "Tutup"),
                    icon = Icons.Rounded.Close,
                    onClick = onDismiss
                )
            }
        }
        }
    }
}

@Composable
fun PinPromptDialog(
    appName: String,
    mode: com.monettv.launcher.PinPromptMode = com.monettv.launcher.PinPromptMode.LAUNCH_APP,
    onVerify: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var entered by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    val title = when (mode) {
        com.monettv.launcher.PinPromptMode.SETUP_AND_LOCK -> com.monettv.launcher.ui.theme.s("Create 4-Digit PIN", "Buat PIN 4 Digit")
        com.monettv.launcher.PinPromptMode.UNLOCK_APP -> com.monettv.launcher.ui.theme.s("Unlock $appName", "Buka Kunci $appName")
        com.monettv.launcher.PinPromptMode.LAUNCH_APP -> com.monettv.launcher.ui.theme.s("PIN for $appName", "PIN untuk $appName")
    }
    val subtitle = when (mode) {
        com.monettv.launcher.PinPromptMode.SETUP_AND_LOCK -> com.monettv.launcher.ui.theme.s("This PIN will lock $appName", "PIN ini akan dipakai untuk mengunci $appName")
        com.monettv.launcher.PinPromptMode.UNLOCK_APP -> com.monettv.launcher.ui.theme.s("Enter 4-digit PIN to unlock", "Masukkan PIN 4 digit untuk membuka kunci")
        com.monettv.launcher.PinPromptMode.LAUNCH_APP -> null
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ProvideTvScaledDensity {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF14181F).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier.width(296.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 20.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            repeat(4) { i ->
                                val filled = i < entered.length
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (filled) MaterialTheme.colorScheme.primary
                                            else Color.White.copy(alpha = 0.16f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (filled) Color.White else Color.White.copy(alpha = 0.38f),
                                            shape = CircleShape
                                        )
                                )
                            }
                        }

                        if (isError) {
                            Text(
                                com.monettv.launcher.ui.theme.s("Wrong PIN!", "PIN salah!"),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFF87171)
                            )
                        }

                        val rows = listOf(
                            listOf("1", "2", "3"),
                            listOf("4", "5", "6"),
                            listOf("7", "8", "9"),
                            listOf("C", "0", "←")
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rows.forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { key ->
                                        PinKeypadButton(
                                            label = key,
                                            onClick = {
                                                isError = false
                                                when (key) {
                                                    "C" -> entered = ""
                                                    "←" -> if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                                    else -> if (entered.length < 4) {
                                                        entered += key
                                                        if (entered.length == 4) {
                                                            if (!onVerify(entered)) {
                                                                isError = true
                                                                entered = ""
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                        TvActionPill(label = com.monettv.launcher.ui.theme.s("Cancel", "Batal"), onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinKeypadButton(
    label: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = if (isFocused) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f),
        label = "pinKeyBg"
    )
    val contentColor = if (isFocused) MaterialTheme.colorScheme.onPrimary else Color.White

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 64.dp, height = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = contentColor
        )
    }
}

@Composable
fun ScreensaverOverlay(
    presetId: String,
    customUri: String?,
    greetingName: String,
    showGreeting: Boolean,
    showDate: Boolean,
    showWeather: Boolean,
    showClock: Boolean,
    use24HourClock: Boolean,
    clockStyle: com.monettv.launcher.data.ScreensaverClockStyle = com.monettv.launcher.data.ScreensaverClockStyle.MINIMAL,
    screensaverPosition: com.monettv.launcher.data.ScreensaverPosition = com.monettv.launcher.data.ScreensaverPosition.CENTER,
    weather: WeatherInfo?,
    weatherCity: String,
    nowPlaying: NowPlayingState,
    onMediaPrevious: () -> Unit,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    onMediaSeekTo: (Long) -> Unit,
    onGrantMediaAccess: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK) {
                    onDismiss()
                    true
                } else false
            }
            .pointerInput(Unit) {
                detectTapGestures { onDismiss() }
            }
    ) {
        val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "kenBurns")
        val kbScale by infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.09f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(24_000, easing = androidx.compose.animation.core.LinearEasing),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "kbScale"
        )
        val kbPanX by infiniteTransition.animateFloat(
            initialValue = -16f,
            targetValue = 16f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(30_000, easing = androidx.compose.animation.core.LinearEasing),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "kbPanX"
        )
        ArzWallpaperBackground(
            presetId = presetId,
            customWallpaperUri = customUri,
            blurDp = 0f,
            brightness = 0.72f,
            modifier = Modifier.graphicsLayer {
                scaleX = kbScale
                scaleY = kbScale
                translationX = kbPanX
            }
        )
        var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(15_000L)
            }
        }
        val timeText = remember(nowMillis, use24HourClock) {
            SimpleDateFormat(if (use24HourClock) "H:mm" else "h:mm", Locale.getDefault()).format(Date(nowMillis))
        }
        val dateText = remember(nowMillis) {
            SimpleDateFormat("d MMMM yyyy", Locale("id", "ID")).format(Date(nowMillis))
        }
        val isNightLocal = remember(nowMillis) {
            val h = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
            h < 6 || h >= 18
        }
        val cityText = weather?.city?.takeIf { it.isNotBlank() } ?: weatherCity

        val isCenter = screensaverPosition == com.monettv.launcher.data.ScreensaverPosition.CENTER
        Column(
            horizontalAlignment = if (isCenter) Alignment.CenterHorizontally else Alignment.Start,
            modifier = Modifier
                .align(if (isCenter) Alignment.Center else Alignment.BottomStart)
                .then(if (isCenter) Modifier else Modifier.padding(start = 48.dp, bottom = 48.dp))
        ) {
            if (showClock) {
                when (clockStyle) {
                    com.monettv.launcher.data.ScreensaverClockStyle.MINIMAL -> {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = if (isCenter) 92.sp else 66.sp,
                                lineHeight = if (isCenter) 86.sp else 60.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                                letterSpacing = (-2).sp,
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                            ),
                            color = Color.White.copy(alpha = 0.94f),
                            modifier = if (isCenter) Modifier else Modifier.graphicsLayer { translationX = -2.dp.toPx() }
                        )
                    }
                    com.monettv.launcher.data.ScreensaverClockStyle.ANALOG -> {
                        val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
                        AnalogGlassClock(
                            hour = cal.get(Calendar.HOUR),
                            minute = cal.get(Calendar.MINUTE)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
            if (showDate) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
            if (showWeather) {
                Spacer(modifier = Modifier.height(3.dp))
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
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = weather?.formatted ?: "--°",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
                if (cityText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = cityText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }

        if (nowPlaying.isPlaying || nowPlaying.isSystemMusicPlaying || nowPlaying.isActive) {
            var isMusicExpanded by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 48.dp, bottom = 48.dp)
            ) {
                TopLeftNowPlayingWidget(
                    nowPlaying = nowPlaying,
                    expanded = isMusicExpanded,
                    onToggleExpand = { isMusicExpanded = !isMusicExpanded },
                    onPrevious = onMediaPrevious,
                    onPlayPause = onMediaPlayPause,
                    onNext = onMediaNext,
                    onSeekTo = onMediaSeekTo,
                    onGrantAccess = onGrantMediaAccess,
                    discSize = 82.dp
                )
            }
        }
    }
}

@Composable
private fun AnalogGlassClock(hour: Int, minute: Int) {
    Surface(
        shape = CircleShape,
        color = Color(0xFF141923).copy(alpha = 0.50f),
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.28f)),
        modifier = Modifier.size(116.dp)
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f
            for (i in 0 until 12) {
                val angle = Math.toRadians((i * 30 - 90).toDouble())
                val startR = r * 0.84f
                val endR = r * 0.96f
                drawLine(
                    color = Color.White.copy(alpha = if (i % 3 == 0) 0.9f else 0.45f),
                    start = androidx.compose.ui.geometry.Offset(
                        cx + (startR * kotlin.math.cos(angle)).toFloat(),
                        cy + (startR * kotlin.math.sin(angle)).toFloat()
                    ),
                    end = androidx.compose.ui.geometry.Offset(
                        cx + (endR * kotlin.math.cos(angle)).toFloat(),
                        cy + (endR * kotlin.math.sin(angle)).toFloat()
                    ),
                    strokeWidth = if (i % 3 == 0) 3f else 1.8f
                )
            }
            val hrAngle = Math.toRadians(((hour % 12 + minute / 60f) * 30f - 90f).toDouble())
            drawLine(
                color = Color.White,
                start = androidx.compose.ui.geometry.Offset(cx, cy),
                end = androidx.compose.ui.geometry.Offset(
                    cx + (r * 0.50f * kotlin.math.cos(hrAngle)).toFloat(),
                    cy + (r * 0.50f * kotlin.math.sin(hrAngle)).toFloat()
                ),
                strokeWidth = 5f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            val minAngle = Math.toRadians((minute * 6f - 90f).toDouble())
            drawLine(
                color = Color.White.copy(alpha = 0.88f),
                start = androidx.compose.ui.geometry.Offset(cx, cy),
                end = androidx.compose.ui.geometry.Offset(
                    cx + (r * 0.74f * kotlin.math.cos(minAngle)).toFloat(),
                    cy + (r * 0.74f * kotlin.math.sin(minAngle)).toFloat()
                ),
                strokeWidth = 3.2f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            drawCircle(color = Color.White, radius = 4.5f, center = androidx.compose.ui.geometry.Offset(cx, cy))
        }
    }
}

@Composable
fun OnboardingPermissionsDialog(
    permissions: PermissionSnapshot,
    onGrantLocation: () -> Unit,
    onGrantNotifications: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantHomeAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onSetDefaultHome: () -> Unit,
    onGrantBluetooth: () -> Unit,
    onShowBlockedToast: (String) -> Unit,
    onFinish: () -> Unit
) {
    var blockedWarning by remember { mutableStateOf<String?>(null) }
    val appLang = com.monettv.launcher.ui.theme.LocalAppLanguage.current
    LaunchedEffect(permissions.allGranted) {
        if (permissions.allGranted) blockedWarning = null
    }

    Dialog(
        onDismissRequest = {
            val msg = com.monettv.launcher.ui.theme.tr(
                "Please enable all required permissions first (${permissions.missingCount} remaining).",
                "Harap izinkan semua izin terlebih dahulu (${permissions.missingCount} izin belum aktif).",
                appLang
            )
            blockedWarning = msg
            onShowBlockedToast(msg)
        },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        ProvideTvScaledDensity {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
            ) {
                FrostedGlassDialogSurface(
                    modifier = Modifier.width(520.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp)
                    ) {
                        Text(
                            text = com.monettv.launcher.ui.theme.s("ARZ Launcher Permissions", "Izin ARZ Launcher"),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = com.monettv.launcher.ui.theme.s(
                                "Enable the permissions below so weather, music widget, and the remote Home button work smoothly.",
                                "Aktifkan izin berikut agar cuaca, musik, dan tombol Home di STB berjalan optimal."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )

                        PermissionStatusRow(
                            icon = Icons.Rounded.Wifi,
                            label = com.monettv.launcher.ui.theme.s("1. Location Access (Weather & Wi-Fi)", "1. Izinkan Lokasi (Cuaca & Wi-Fi)"),
                            granted = permissions.location,
                            onClick = onGrantLocation
                        )
                        PermissionStatusRow(
                            icon = Icons.Rounded.Image,
                            label = com.monettv.launcher.ui.theme.s("2. Notification Access (Music & Home Key)", "2. Akses Notifikasi (Musik & Tombol Home)"),
                            granted = permissions.notificationAccess,
                            onClick = onGrantNotifications
                        )
                        PermissionStatusRow(
                            icon = Icons.Rounded.Settings,
                            label = com.monettv.launcher.ui.theme.s("3. Display Over Other Apps (Overlay)", "3. Tampilkan di Atas Aplikasi Lain (Overlay)"),
                            granted = permissions.overlay,
                            onClick = onGrantOverlay
                        )
                        PermissionStatusRow(
                            icon = Icons.Rounded.Settings,
                            label = com.monettv.launcher.ui.theme.s("4. Set as Default Launcher (Default Home)", "4. Jadikan Launcher Utama (Default Home)"),
                            granted = permissions.defaultHome,
                            onClick = onSetDefaultHome
                        )
                        if (permissions.needsBluetooth) {
                            PermissionStatusRow(
                                icon = Icons.Rounded.Bluetooth,
                                label = com.monettv.launcher.ui.theme.s("5. Nearby Devices / Bluetooth (Remote Battery)", "5. Perangkat Terdekat / Bluetooth (Baterai Remote)"),
                                granted = permissions.bluetooth,
                                onClick = onGrantBluetooth
                            )
                        }

                        blockedWarning?.let { warn ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF7F1D1D).copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = warn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFCA5A5),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        TvActionPill(
                            label = if (permissions.allGranted) {
                                com.monettv.launcher.ui.theme.s("Enter ARZ Launcher", "Masuk ke ARZ Launcher")
                            } else {
                                com.monettv.launcher.ui.theme.s(
                                    "Enable All Permissions (${permissions.missingCount} left)",
                                    "Aktifkan Semua Izin (${permissions.missingCount} tersisa)"
                                )
                            },
                            icon = if (permissions.allGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            selected = permissions.allGranted,
                            onClick = {
                                if (permissions.allGranted) {
                                    onFinish()
                                } else {
                                    val msg = com.monettv.launcher.ui.theme.tr(
                                        "Please enable all required permissions first (${permissions.missingCount} remaining).",
                                        "Semua izin wajib diaktifkan dulu! Masih ada ${permissions.missingCount} izin yang belum diizinkan.",
                                        appLang
                                    )
                                    blockedWarning = msg
                                    onShowBlockedToast(msg)
                                }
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
private fun PermissionStatusRow(
    icon: ImageVector,
    label: String,
    granted: Boolean,
    optional: Boolean = false,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White.copy(alpha = 0.24f)
            granted -> Color(0xFF14532D).copy(alpha = 0.34f)
            else -> Color.White.copy(alpha = 0.08f)
        },
        label = "permRowBg"
    )
    val statusColor = when {
        granted -> Color(0xFF4ADE80)
        optional -> Color(0xFF93C5FD)
        else -> Color(0xFFFBBF24)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = when {
                    isFocused -> Color.White
                    granted -> Color(0xFF4ADE80).copy(alpha = 0.35f)
                    else -> Color.White.copy(alpha = 0.12f)
                },
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = when {
                granted -> com.monettv.launcher.ui.theme.s("Active", "Aktif")
                optional -> com.monettv.launcher.ui.theme.s("Optional", "Opsional")
                else -> com.monettv.launcher.ui.theme.s("Required", "Wajib")
            },
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = statusColor
        )
    }
}

@Suppress("DEPRECATION")
private fun getConnectedNetworkLabel(context: Context, hasLocPerm: Boolean): String = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return "Offline"
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
        val info = cm.activeNetworkInfo ?: return "Offline"
        if (!info.isConnected) return "Offline"
        return when (info.type) {
            ConnectivityManager.TYPE_ETHERNET -> "Ethernet"
            ConnectivityManager.TYPE_WIFI -> {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val cleaned = wm?.connectionInfo?.ssid?.trim()?.removeSurrounding("\"")?.trim().orEmpty()
                if (cleaned.isNotEmpty() && !cleaned.equals("<unknown ssid>", ignoreCase = true)) cleaned else "Wi-Fi"
            }
            else -> "Online"
        }
    }
    val network = cm.activeNetwork ?: return "Offline"
    val caps = cm.getNetworkCapabilities(network) ?: return "Offline"

    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
        return "Ethernet"
    }
    if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) "Terhubung" else "Offline"
    }

    val rawSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        (caps.transportInfo as? WifiInfo)?.ssid
    } else {
        null
    } ?: run {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wm?.connectionInfo?.ssid
    }

    val cleaned = rawSsid?.trim()?.removeSurrounding("\"")?.trim().orEmpty()
    if (cleaned.isNotEmpty() && !cleaned.equals("<unknown ssid>", ignoreCase = true)) {
        return cleaned
    }

    if (hasLocPerm) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm != null && !LocationManagerCompat.isLocationEnabled(lm)) {
            return "Nyalakan Lokasi"
        }
    }
    "Wi-Fi Terhubung"
}.getOrDefault("Wi-Fi Terhubung")

private fun getConnectedBluetoothBattery(context: Context): Pair<String, Int>? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
    ) {
        return null
    }
    val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
    val adapter = bm?.adapter ?: return null
    val bonded = adapter.bondedDevices ?: return null
    for (device in bonded) {
        val isConnected = runCatching {
            device.javaClass.getMethod("isConnected").invoke(device) as? Boolean
        }.getOrNull() == true
        if (isConnected) {
            val level = runCatching {
                device.javaClass.getMethod("getBatteryLevel").invoke(device) as? Int
            }.getOrNull() ?: -1
            if (level in 0..100) {
                val name = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Remote" }
                return name to level
            }
        }
    }
    null
}.getOrNull()
