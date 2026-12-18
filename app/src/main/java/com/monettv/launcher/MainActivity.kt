package com.monettv.launcher

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.monettv.launcher.theme.MonetTvTheme
import com.monettv.launcher.theme.ProvideTvScaledDensity
import com.monettv.launcher.ui.components.AppActionDialog
import com.monettv.launcher.ui.components.ArzWallpaperBackground
import com.monettv.launcher.ui.components.ControlPanelSheet
import com.monettv.launcher.ui.components.OnboardingPermissionsDialog
import com.monettv.launcher.ui.components.PinPromptDialog
import com.monettv.launcher.ui.components.QrTransferDialog
import com.monettv.launcher.ui.components.RecentAppsOverlay
import com.monettv.launcher.ui.components.ScreensaverOverlay
import com.monettv.launcher.ui.drawer.AppDrawerScreen
import com.monettv.launcher.ui.home.HomeScreen
import com.monettv.launcher.ui.settings.SettingsScreen
import com.monettv.launcher.util.PermissionChecker
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private var lastInteractionMillis: Long = System.currentTimeMillis()
    private var locationRefreshSignal = mutableIntStateOf(0)
    private var mediaPermissionSignal = mutableIntStateOf(0)
    private var showLocalWallpaperPicker = androidx.compose.runtime.mutableStateOf(false)
    private var showLocalBackupPicker = androidx.compose.runtime.mutableStateOf(false)
    private var wallpaperPickForScreensaver = androidx.compose.runtime.mutableStateOf(false)
    private var availableUpdate = androidx.compose.runtime.mutableStateOf<com.monettv.launcher.util.UpdateInfo?>(null)
    private var showUpdateDialog = androidx.compose.runtime.mutableStateOf(false)

    private val requestMediaPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        mediaPermissionSignal.intValue += 1
    }

    private val requestLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        locationRefreshSignal.intValue += 1
    }

    private val requestBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        locationRefreshSignal.intValue += 1
    }

    private val requestRoleHomeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        locationRefreshSignal.intValue += 1
    }

    private val pickExternalWallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val saved = com.monettv.launcher.ui.components.copyWallpaperToInternal(this, uri.toString())
            ?: uri.toString()
        if (wallpaperPickForScreensaver.value) {
            viewModel.setScreensaverCustomUri(saved)
        } else {
            viewModel.setCustomWallpaperUri(saved)
        }
        showLocalWallpaperPicker.value = false
    }

    private val pickExternalBackupLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        val json = runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (!json.isNullOrBlank()) {
            viewModel.restoreBackupFromJson(json)
            showLocalBackupPicker.value = false
        } else {
            val lang = viewModel.uiState.value.preferences.appLanguage
            Toast.makeText(
                this,
                com.monettv.launcher.ui.theme.tr("Could not read backup file.", "Gagal membaca file backup.", lang),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            viewModel.refreshApps()
        }
    }

    private val homeGuardHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private var lastHomeKeyAtMs = 0L

    @Suppress("DEPRECATION")
    private val homeKeyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_CLOSE_SYSTEM_DIALOGS) return
            val reason = intent.getStringExtra("reason") ?: return
            if (reason == "homekey") {
                lastHomeKeyAtMs = android.os.SystemClock.uptimeMillis()
                reclaimHomeFocus()
            }
        }
    }

    private fun reclaimHomeFocus() {
        val bringBack = Runnable {
            val intent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            runCatching { startActivity(intent) }
        }
        homeGuardHandler.removeCallbacksAndMessages(null)
        homeGuardHandler.postDelayed(bringBack, 140L)
        homeGuardHandler.postDelayed(bringBack, 340L)
    }

    private var screensaverActiveSinceMs = 0L
    private var swallowWakeKeyUpCode = -1

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        lastInteractionMillis = System.currentTimeMillis()
        val code = event.keyCode
        val isVolumeOrMediaKey = code == KeyEvent.KEYCODE_VOLUME_UP ||
            code == KeyEvent.KEYCODE_VOLUME_DOWN ||
            code == KeyEvent.KEYCODE_VOLUME_MUTE ||
            code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            code == KeyEvent.KEYCODE_MEDIA_PLAY ||
            code == KeyEvent.KEYCODE_MEDIA_PAUSE ||
            code == KeyEvent.KEYCODE_MEDIA_NEXT ||
            code == KeyEvent.KEYCODE_MEDIA_PREVIOUS

        if (viewModel.uiState.value.isScreensaverActive && !isVolumeOrMediaKey) {
            val elapsed = android.os.SystemClock.uptimeMillis() - screensaverActiveSinceMs
            if (elapsed < 350L) {
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                swallowWakeKeyUpCode = code
                viewModel.setScreensaverActive(false)
                viewModel.navigateTo(LauncherScreen.HOME)
                return true
            }
            if (event.action == KeyEvent.ACTION_UP) {
                return true
            }
        } else if (event.action == KeyEvent.ACTION_UP && code == swallowWakeKeyUpCode) {
            swallowWakeKeyUpCode = -1
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastInteractionMillis = System.currentTimeMillis()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        registerPackageReceiver()
        registerHomeKeyReceiver()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                viewModel.onBackPressed()
            }
        })

        setContent {
            val state by viewModel.uiState.collectAsState()
            val prefs = state.preferences

            // Show toast feedback from ViewModel
            LaunchedEffect(state.statusToast) {
                state.statusToast?.let { msg ->
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    viewModel.consumeToast()
                }
            }

            // Auto-check GitHub Releases for newer APK once after startup
            LaunchedEffect(prefs.hasCompletedOnboarding) {
                if (prefs.hasCompletedOnboarding) {
                    delay(5_000L)
                    val upd = com.monettv.launcher.util.AppUpdater.checkForUpdate()
                    if (upd != null) {
                        availableUpdate.value = upd
                        showUpdateDialog.value = true
                    }
                }
            }

            // Track when screensaver becomes active so trailing KeyUp doesn't immediately dismiss it
            LaunchedEffect(state.isScreensaverActive) {
                if (state.isScreensaverActive) {
                    screensaverActiveSinceMs = android.os.SystemClock.uptimeMillis()
                }
            }

            // Idle Screensaver monitor
            LaunchedEffect(prefs.screensaverTimeoutMinutes, state.isScreensaverActive) {
                if (prefs.screensaverTimeoutMinutes > 0 && !state.isScreensaverActive) {
                    val timeoutMs = prefs.screensaverTimeoutMinutes * 60_000L
                    while (true) {
                        delay(15_000L)
                        val idle = System.currentTimeMillis() - lastInteractionMillis
                        if (idle >= timeoutMs && !state.showQrDialog) {
                            viewModel.setScreensaverActive(true)
                            break
                        }
                    }
                }
            }

            val configuration = LocalConfiguration.current
            val baseDensity = LocalDensity.current
            val minScreenDp = minOf(configuration.screenWidthDp, configuration.screenHeightDp)
            val tvScale = if (minScreenDp < 500) {
                (minScreenDp / 540f).coerceIn(0.62f, 1.0f)
            } else {
                1.0f
            }
            val scaledDensity = remember(baseDensity, tvScale) {
                Density(
                    density = baseDensity.density * tvScale,
                    fontScale = baseDensity.fontScale
                )
            }

            CompositionLocalProvider(
                LocalDensity provides scaledDensity,
                com.monettv.launcher.ui.theme.LocalAppLanguage provides prefs.appLanguage
            ) {
                MonetTvTheme(
                    themeSource = prefs.themeSource,
                    isLightTheme = prefs.isLightTheme,
                    activeSeedColor = state.activeSeedColor,
                    textTone = prefs.textTone
                ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPreviewKeyEvent { keyEvent ->
                            if (prefs.dpadSoundEnabled &&
                                keyEvent.type == androidx.compose.ui.input.key.KeyEventType.KeyDown &&
                                keyEvent.nativeKeyEvent.repeatCount == 0
                            ) {
                                val fx = when (keyEvent.nativeKeyEvent.keyCode) {
                                    android.view.KeyEvent.KEYCODE_DPAD_UP -> android.media.AudioManager.FX_FOCUS_NAVIGATION_UP
                                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> android.media.AudioManager.FX_FOCUS_NAVIGATION_DOWN
                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> android.media.AudioManager.FX_FOCUS_NAVIGATION_LEFT
                                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> android.media.AudioManager.FX_FOCUS_NAVIGATION_RIGHT
                                    else -> -1
                                }
                                if (fx != -1) {
                                    val am = getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
                                    runCatching { am?.playSoundEffect(fx, 0.35f) }
                                }
                            }
                            false
                        }
                ) {
                    ArzWallpaperBackground(
                        presetId = prefs.wallpaperPresetId,
                        customWallpaperUri = prefs.customWallpaperUri,
                        blurDp = prefs.wallpaperBlurDp,
                        brightness = prefs.wallpaperBrightness
                    )

                    Crossfade(
                        targetState = state.activeScreen,
                        animationSpec = tween(240),
                        label = "screenCrossfade"
                    ) { screen ->
                        when (screen) {
                            LauncherScreen.HOME -> HomeScreen(
                                state = state,
                                onLaunchApp = viewModel::requestLaunchApp,
                                onAppMenu = viewModel::openAppMenu,
                                onOpenDrawer = { viewModel.navigateTo(LauncherScreen.APP_DRAWER) },
                                onOpenRecentApps = { viewModel.toggleRecentApps(true) },
                                onOpenControlPanel = { viewModel.toggleControlPanel(true) },
                                onOpenSettings = { viewModel.navigateTo(LauncherScreen.SETTINGS) },
                                onMediaPrevious = viewModel::mediaPrevious,
                                onMediaPlayPause = viewModel::mediaPlayPause,
                                onMediaNext = viewModel::mediaNext,
                                onMediaSeekTo = viewModel::mediaSeekTo,
                                onGrantMediaAccess = viewModel::openNotificationAccessSettings,
                                hasUpdateAvailable = availableUpdate.value != null,
                                onOpenUpdateDialog = { showUpdateDialog.value = true }
                            )

                            LauncherScreen.APP_DRAWER -> AppDrawerScreen(
                                state = state,
                                onBack = { viewModel.navigateTo(LauncherScreen.HOME) },
                                onLaunchApp = viewModel::requestLaunchApp,
                                onAppMenu = viewModel::openAppMenu,
                                onLaunchTvInput = viewModel::launchTvInput,
                                onCycleSort = viewModel::cycleSortOrder,
                                onToggleShowHidden = viewModel::toggleShowHiddenInDrawer,
                                onSearchChange = viewModel::setDrawerSearchQuery
                            )

                            LauncherScreen.SETTINGS -> SettingsScreen(
                                state = state,
                                viewModel = viewModel,
                                onBack = { viewModel.navigateTo(LauncherScreen.HOME) },
                                onPickCustomWallpaper = { openWallpaperPicker(forScreensaver = false) },
                                onPickScreensaverWallpaper = { openWallpaperPicker(forScreensaver = true) },
                                onPickRestoreBackup = ::openBackupPicker,
                                onUpdateFound = { upd ->
                                    availableUpdate.value = upd
                                    showUpdateDialog.value = true
                                }
                            )
                        }
                    }

                    // Right-Side Control Panel Overlay
                    if (state.showControlPanel) {
                        ControlPanelSheet(
                            state = state,
                            locationRefreshKey = locationRefreshSignal.intValue,
                            onRequestLocationPermission = {
                                requestLocationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            },
                            onDismiss = { viewModel.toggleControlPanel(false) },
                            onChangeBrightness = viewModel::setWallpaperBrightness,
                            onOpenQrTransfer = viewModel::openQrTransfer,
                            onStartScreensaver = { viewModel.setScreensaverActive(true) },
                            onOpenDrawer = { viewModel.navigateTo(LauncherScreen.APP_DRAWER) },
                            onOpenSettings = { viewModel.navigateTo(LauncherScreen.SETTINGS) },
                            onOpenSystemAction = viewModel::openSystemSettings
                        )
                    }

                    // tvOS-style Recent Apps Switcher + RAM Monitor
                    if (state.showRecentApps) {
                        RecentAppsOverlay(
                            state = state,
                            onLaunchApp = viewModel::requestLaunchApp,
                            onCloseApp = viewModel::killAppAndRemoveFromRecent,
                            onCleanAll = viewModel::clearAllRecentAndCleanRam,
                            onDismiss = { viewModel.toggleRecentApps(false) }
                        )
                    }

                    // QR Wallpaper & Backup Transfer Dialog
                    if (state.showQrDialog) {
                        QrTransferDialog(
                            serverUrl = state.qrServerUrl,
                            onDismiss = viewModel::closeQrTransfer
                        )
                    }

                    // App Action Context Dialog
                    state.selectedAppForMenu?.let { app ->
                        AppActionDialog(
                            app = app,
                            currentLabel = state.displayLabel(app),
                            isPinned = prefs.pinnedPackages.contains(app.packageName),
                            isHidden = prefs.hiddenPackages.contains(app.packageName),
                            isLocked = prefs.lockedPackages.contains(app.packageName),
                            folders = prefs.folders,
                            onDismiss = viewModel::dismissAppMenu,
                            onOpen = { viewModel.requestLaunchApp(app) },
                            onTogglePin = { viewModel.togglePin(app.packageName) },
                            onToggleHide = { viewModel.toggleHide(app.packageName) },
                            onToggleLock = { viewModel.requestToggleLockApp(app) },
                            onRename = { name -> viewModel.renameApp(app.packageName, name) },
                            onToggleFolder = { fid -> viewModel.toggleAppInFolder(fid, app.packageName) },
                            onAppInfo = { viewModel.openAppInfo(app) },
                            onUninstall = { viewModel.uninstallApp(app) }
                        )
                    }

                    // Built-in TV / USB Local Wallpaper Picker Dialog
                    if (showLocalWallpaperPicker.value) {
                        com.monettv.launcher.ui.components.LocalWallpaperPickerDialog(
                            permissionRefreshKey = mediaPermissionSignal.intValue,
                            onRequestPermission = {
                                com.monettv.launcher.ui.components.requiredMediaPermission()?.let { perm ->
                                    requestMediaPermissionLauncher.launch(perm)
                                }
                            },
                            onOpenExternalPicker = ::openExternalWallpaperPicker,
                            onOpenQrTransfer = { viewModel.openQrTransfer() },
                            onSelectWallpaperUri = { uri ->
                                if (wallpaperPickForScreensaver.value) {
                                    viewModel.setScreensaverCustomUri(uri)
                                } else {
                                    viewModel.setCustomWallpaperUri(uri)
                                }
                            },
                            onDismiss = { showLocalWallpaperPicker.value = false }
                        )
                    }

                    // Built-in TV / USB Local Backup Picker Dialog
                    if (showLocalBackupPicker.value) {
                        com.monettv.launcher.ui.components.LocalBackupPickerDialog(
                            permissionRefreshKey = mediaPermissionSignal.intValue,
                            onRequestPermission = {
                                com.monettv.launcher.ui.components.requiredMediaPermission()?.let { perm ->
                                    requestMediaPermissionLauncher.launch(perm)
                                }
                            },
                            onOpenExternalPicker = ::openExternalBackupPicker,
                            onOpenQrTransfer = { viewModel.openQrTransfer() },
                            onRestoreJson = { json -> viewModel.restoreBackupFromJson(json) },
                            onDismiss = { showLocalBackupPicker.value = false }
                        )
                    }

                    // Auto-Update Available Dialog
                    if (showUpdateDialog.value) {
                        availableUpdate.value?.let { upd ->
                            com.monettv.launcher.util.UpdateAvailableDialog(
                                update = upd,
                                onDismiss = { showUpdateDialog.value = false }
                            )
                        }
                    }

                    // Per-App PIN Lock Dialog
                    state.pendingPinRequest?.let { req ->
                        PinPromptDialog(
                            appName = state.displayLabel(req.app),
                            mode = req.mode,
                            onVerify = viewModel::submitPinPrompt,
                            onDismiss = viewModel::dismissPinPrompt
                        )
                    }

                    // Screensaver / Ambient Mode Overlay
                    AnimatedVisibility(
                        visible = state.isScreensaverActive,
                        enter = fadeIn(tween(400)),
                        exit = fadeOut(tween(250))
                    ) {
                        ScreensaverOverlay(
                            presetId = prefs.screensaverPresetId ?: prefs.wallpaperPresetId,
                            customUri = when {
                                prefs.screensaverCustomUri != null -> prefs.screensaverCustomUri
                                prefs.screensaverPresetId != null -> null
                                else -> prefs.customWallpaperUri
                            },
                            greetingName = prefs.activeProfile.greetingName,
                            showGreeting = prefs.showGreeting,
                            showDate = prefs.showDate,
                            showWeather = prefs.showWeather,
                            showClock = prefs.showClock,
                            use24HourClock = prefs.use24HourClock,
                            clockStyle = prefs.screensaverClockStyle,
                            screensaverPosition = prefs.screensaverPosition,
                            weather = state.weather,
                            weatherCity = prefs.weatherCity,
                            nowPlaying = state.nowPlaying,
                            onMediaPrevious = viewModel::mediaPrevious,
                            onMediaPlayPause = viewModel::mediaPlayPause,
                            onMediaNext = viewModel::mediaNext,
                            onMediaSeekTo = viewModel::mediaSeekTo,
                            onGrantMediaAccess = viewModel::openNotificationAccessSettings,
                            onDismiss = {
                                lastInteractionMillis = System.currentTimeMillis()
                                viewModel.setScreensaverActive(false)
                                viewModel.navigateTo(LauncherScreen.HOME)
                            }
                        )
                    }

                    // Mandatory Onboarding Permissions Prompt right after first install
                    if (!state.isLoading && !prefs.hasCompletedOnboarding) {
                        val permSnapshot = remember(locationRefreshSignal.intValue) {
                            PermissionChecker.snapshot(this@MainActivity)
                        }
                        OnboardingPermissionsDialog(
                            permissions = permSnapshot,
                            onGrantLocation = {
                                requestLocationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            },
                            onGrantNotifications = {
                                viewModel.openNotificationAccessSettings()
                            },
                            onGrantOverlay = {
                                viewModel.openOverlayPermissionSettings()
                            },
                            onGrantHomeAccessibility = {
                                viewModel.openAccessibilitySettings()
                            },
                            onOpenAppInfo = {
                                viewModel.openSelfAppInfo()
                            },
                            onSetDefaultHome = {
                                val launchedRole = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    runCatching {
                                        val roleIntent = com.monettv.launcher.util.RoleHomeApi29.createRequestHomeRoleIntent(this@MainActivity)
                                        if (roleIntent != null && roleIntent.resolveActivity(packageManager) != null) {
                                            requestRoleHomeLauncher.launch(roleIntent)
                                            true
                                        } else {
                                            false
                                        }
                                    }.getOrDefault(false)
                                } else {
                                    false
                                }
                                if (!launchedRole) {
                                    viewModel.openHomeLauncherSettings()
                                }
                            },
                            onGrantBluetooth = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    requestBluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                }
                            },
                            onShowBlockedToast = { msg ->
                                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                            },
                            onFinish = {
                                viewModel.setOnboardingCompleted(true)
                            }
                        )
                    }
                }
            }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Self-heal: re-enable Home Accessibility if the firmware switched it off
        runCatching { com.monettv.launcher.util.HomeGuardEnabler.ensureEnabled(this) }
        locationRefreshSignal.intValue += 1
        viewModel.refreshNowPlaying()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.SystemClock.uptimeMillis() - lastHomeKeyAtMs < 600L) {
            reclaimHomeFocus()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.navigateTo(LauncherScreen.HOME)
        }
    }

    override fun onDestroy() {
        homeGuardHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(packageReceiver) }
        runCatching { unregisterReceiver(homeKeyReceiver) }
        super.onDestroy()
    }

    private fun openWallpaperPicker(forScreensaver: Boolean = false) {
        wallpaperPickForScreensaver.value = forScreensaver
        showLocalWallpaperPicker.value = true
        if (!com.monettv.launcher.ui.components.hasMediaReadPermission(this)) {
            com.monettv.launcher.ui.components.requiredMediaPermission()?.let { perm ->
                runCatching { requestMediaPermissionLauncher.launch(perm) }
            }
        }
    }

    private fun openBackupPicker() {
        showLocalBackupPicker.value = true
        if (!com.monettv.launcher.ui.components.hasMediaReadPermission(this)) {
            com.monettv.launcher.ui.components.requiredMediaPermission()?.let { perm ->
                runCatching { requestMediaPermissionLauncher.launch(perm) }
            }
        }
    }

    private fun openExternalBackupPicker() {
        val candidates = listOf(
            Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "application/json"
                addCategory(Intent.CATEGORY_OPENABLE)
            },
            Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            },
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
        )
        for (intent in candidates) {
            if (intent.resolveActivity(packageManager) != null) {
                val launched = runCatching {
                    pickExternalBackupLauncher.launch(intent)
                    true
                }.getOrDefault(false)
                if (launched) return
            }
        }
        val lang = viewModel.uiState.value.preferences.appLanguage
        Toast.makeText(
            this,
            com.monettv.launcher.ui.theme.tr(
                "No external file manager found. Put backup .json in Download/USB or use QR Transfer.",
                "Aplikasi File Manager tidak tersedia. Taruh file backup .json di Download/USB atau gunakan Transfer QR.",
                lang
            ),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun openExternalWallpaperPicker() {
        val candidates = listOf(
            Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            },
            Intent(Intent.ACTION_PICK, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI),
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
        )
        for (intent in candidates) {
            if (intent.resolveActivity(packageManager) != null) {
                val launched = runCatching {
                    pickExternalWallpaperLauncher.launch(intent)
                    true
                }.getOrDefault(false)
                if (launched) return
            }
        }
        val lang = viewModel.uiState.value.preferences.appLanguage
        Toast.makeText(
            this,
            com.monettv.launcher.ui.theme.tr(
                "No external file manager found. Put images in Download/Pictures/USB or use Send via QR.",
                "Aplikasi File Manager tidak tersedia. Taruh gambar di folder Download/Pictures/USB atau gunakan Kirim via QR.",
                lang
            ),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun registerPackageReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            packageReceiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
    }

    @Suppress("DEPRECATION")
    private fun registerHomeKeyReceiver() {
        runCatching {
            val filter = IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                homeKeyReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED
            )
        }
    }
}
