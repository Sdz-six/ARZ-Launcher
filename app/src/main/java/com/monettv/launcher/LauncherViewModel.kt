package com.monettv.launcher

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.monettv.launcher.data.AppFolder
import com.monettv.launcher.data.AppItem
import com.monettv.launcher.data.AppRepository
import com.monettv.launcher.data.CardSize
import com.monettv.launcher.data.ClockPosition
import com.monettv.launcher.data.ControlPanelSize
import com.monettv.launcher.data.IconShape
import com.monettv.launcher.data.LauncherPreferences
import com.monettv.launcher.data.LauncherPreferencesRepository
import com.monettv.launcher.data.SortOrder
import com.monettv.launcher.data.TextTone
import com.monettv.launcher.data.ThemeSource
import com.monettv.launcher.data.TvInputItem
import com.monettv.launcher.data.UserProfile
import com.monettv.launcher.data.WallpaperPresets
import com.monettv.launcher.theme.MonetPaletteExtractor
import com.monettv.launcher.ui.components.IconBitmapCache
import com.monettv.launcher.util.NowPlayingState
import com.monettv.launcher.util.NowPlayingTracker
import com.monettv.launcher.util.QrTransferServer
import com.monettv.launcher.util.TvInputsHelper
import com.monettv.launcher.util.WeatherInfo
import com.monettv.launcher.util.WeatherService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LauncherScreen {
    HOME,
    APP_DRAWER,
    SETTINGS
}

enum class PinPromptMode {
    LAUNCH_APP,
    SETUP_AND_LOCK,
    UNLOCK_APP
}

data class PinPromptRequest(
    val app: AppItem,
    val mode: PinPromptMode
)

data class LauncherUiState(
    val isLoading: Boolean = true,
    val allApps: List<AppItem> = emptyList(),
    val tvInputs: List<TvInputItem> = emptyList(),
    val preferences: LauncherPreferences = LauncherPreferences(),
    val extractedWallpaperSeed: Long? = null,
    val weather: WeatherInfo? = null,
    val activeScreen: LauncherScreen = LauncherScreen.HOME,
    val showControlPanel: Boolean = false,
    val showRecentApps: Boolean = false,
    val showQrDialog: Boolean = false,
    val qrServerUrl: String = "",
    val isScreensaverActive: Boolean = false,
    val selectedAppForMenu: AppItem? = null,
    val pendingPinRequest: PinPromptRequest? = null,
    val drawerSearchQuery: String = "",
    val showHiddenInDrawer: Boolean = false,
    val statusToast: String? = null,
    val nowPlaying: NowPlayingState = NowPlayingState()
) {
    val activeSeedColor: Long
        get() = when (preferences.themeSource) {
            ThemeSource.MANUAL_ACCENT -> preferences.manualSeedColor
            ThemeSource.WALLPAPER_MONET, ThemeSource.SYSTEM_MONET -> {
                if (preferences.customWallpaperUri != null && extractedWallpaperSeed != null) {
                    extractedWallpaperSeed
                } else {
                    WallpaperPresets.byId(preferences.wallpaperPresetId).seedColor
                }
            }
        }

    fun displayLabel(app: AppItem): String =
        preferences.renamedApps[app.packageName]?.takeIf { it.isNotBlank() } ?: app.label

    val visibleApps: List<AppItem>
        get() = allApps.filterNot { preferences.hiddenPackages.contains(it.packageName) }

    val dockApps: List<AppItem>
        get() {
            val limit = preferences.dockColumns.let { if (it in listOf(4, 8, 10)) it else 8 }
            val byPkg = visibleApps.associateBy { it.packageName }
            val pinned = preferences.pinnedPackages.mapNotNull { byPkg[it] }
            if (pinned.isNotEmpty()) return pinned.take(limit)
            val tvApps = visibleApps.filter { it.isTvApp }
            val others = visibleApps.filterNot { it.isTvApp }
            return (tvApps + others).take(limit)
        }

    val recentApps: List<AppItem>
        get() {
            val byPkg = visibleApps.associateBy { it.packageName }
            return preferences.recentPackages.mapNotNull { byPkg[it] }.take(8)
        }

    val drawerApps: List<AppItem>
        get() {
            val base = if (showHiddenInDrawer) allApps else visibleApps
            val filtered = if (drawerSearchQuery.isBlank()) {
                base
            } else {
                val q = drawerSearchQuery.trim().lowercase()
                base.filter {
                    displayLabel(it).lowercase().contains(q) || it.packageName.lowercase().contains(q)
                }
            }
            val pinnedSet = preferences.pinnedPackages.toSet()
            return when (preferences.sortOrder) {
                SortOrder.NAME_ASC -> filtered.sortedBy { displayLabel(it).lowercase() }
                SortOrder.NAME_DESC -> filtered.sortedByDescending { displayLabel(it).lowercase() }
                SortOrder.RECENTLY_INSTALLED -> filtered.sortedByDescending { it.installTime }
                SortOrder.FAVORITES_FIRST -> filtered.sortedWith(
                    compareByDescending<AppItem> { pinnedSet.contains(it.packageName) }
                        .thenBy { displayLabel(it).lowercase() }
                )
            }
        }
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepository = AppRepository(application)
    private val prefsRepository = LauncherPreferencesRepository(application)

    private val allAppsFlow = MutableStateFlow<List<AppItem>>(emptyList())
    private val tvInputsFlow = MutableStateFlow<List<TvInputItem>>(emptyList())
    private val isLoadingFlow = MutableStateFlow(true)
    private val extractedSeedFlow = MutableStateFlow<Long?>(null)
    private val weatherFlow = MutableStateFlow<WeatherInfo?>(null)
    private val activeScreenFlow = MutableStateFlow(LauncherScreen.HOME)
    private val showControlPanelFlow = MutableStateFlow(false)
    private val showRecentAppsFlow = MutableStateFlow(false)
    private val showQrDialogFlow = MutableStateFlow(false)
    private val qrUrlFlow = MutableStateFlow("")
    private val screensaverFlow = MutableStateFlow(false)
    private val selectedAppFlow = MutableStateFlow<AppItem?>(null)
    private val pendingPinRequestFlow = MutableStateFlow<PinPromptRequest?>(null)
    private val drawerSearchFlow = MutableStateFlow("")
    private val showHiddenFlow = MutableStateFlow(false)
    private val statusToastFlow = MutableStateFlow<String?>(null)

    private var lastExtractedUri: String? = null
    private var weatherLoadedOnStartup = false
    private var qrServer: QrTransferServer? = null
    private val nowPlayingTracker = NowPlayingTracker(application, viewModelScope)

    private val overlaysFlow = combine(
        showControlPanelFlow,
        showQrDialogFlow,
        qrUrlFlow,
        screensaverFlow,
        selectedAppFlow
    ) { cp, qr, url, saver, sel ->
        OverlayBundle(cp, qr, url, saver, sel)
    }

    private val extraFlow = combine(
        pendingPinRequestFlow,
        drawerSearchFlow,
        showHiddenFlow,
        weatherFlow,
        statusToastFlow
    ) { pinReq, q, hid, weather, toast ->
        ExtraBundle(pinReq, q, hid, weather, toast)
    }

    val uiState: StateFlow<LauncherUiState> = combine(
        allAppsFlow,
        prefsRepository.preferencesFlow,
        extractedSeedFlow,
        activeScreenFlow,
        overlaysFlow
    ) { apps, prefs, seed, screen, ov ->
        if (prefs.customWallpaperUri != lastExtractedUri) {
            lastExtractedUri = prefs.customWallpaperUri
            if (prefs.customWallpaperUri != null) {
                extractWallpaperColor(prefs.customWallpaperUri)
            } else {
                extractedSeedFlow.value = null
            }
        }
        if (prefs.showWeather && !weatherLoadedOnStartup) {
            weatherLoadedOnStartup = true
            refreshWeatherAuto(fallbackCity = prefs.weatherCity)
        }
        LauncherUiState(
            isLoading = isLoadingFlow.value,
            allApps = apps,
            tvInputs = tvInputsFlow.value,
            preferences = prefs,
            extractedWallpaperSeed = seed,
            activeScreen = screen,
            showControlPanel = ov.controlPanel,
            showQrDialog = ov.qrDialog,
            qrServerUrl = ov.qrUrl,
            isScreensaverActive = ov.screensaver,
            selectedAppForMenu = ov.selectedApp
        )
    }.combine(extraFlow) { state, ex ->
        state.copy(
            isLoading = isLoadingFlow.value,
            tvInputs = tvInputsFlow.value,
            pendingPinRequest = ex.pendingPinRequest,
            drawerSearchQuery = ex.searchQuery,
            showHiddenInDrawer = ex.showHidden,
            weather = ex.weather,
            statusToast = ex.toast
        )
    }.combine(nowPlayingTracker.state) { state, np ->
        state.copy(nowPlaying = np)
    }.combine(showRecentAppsFlow) { state, recent ->
        state.copy(showRecentApps = recent)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LauncherUiState()
    )

    init {
        refreshApps()
        startAutoRotateWallpaperLoop()
        nowPlayingTracker.start()
    }

    fun refreshApps() {
        viewModelScope.launch {
            isLoadingFlow.value = true
            val loaded = appRepository.loadInstalledApps()
            allAppsFlow.value = loaded
            tvInputsFlow.value = TvInputsHelper.loadTvInputs(getApplication())
            isLoadingFlow.value = false

            // Pre-warm icon bitmap cache in background so App Drawer scrolls at 60fps
            launch(kotlinx.coroutines.Dispatchers.Default) {
                loaded.forEach { app ->
                    app.icon?.let { IconBitmapCache.getOrLoadAsync(it) }
                    app.banner?.let { IconBitmapCache.getOrLoadAsync(it) }
                }
            }
        }
    }

    fun refreshWeatherAuto(
        fallbackCity: String = uiState.value.preferences.weatherCity,
        showFeedback: Boolean = false
    ) {
        viewModelScope.launch {
            val info = WeatherService.fetchWeatherAuto(getApplication(), fallbackCity)
            if (info != null) {
                weatherFlow.value = info
                if (info.city.isNotBlank() && info.city != uiState.value.preferences.weatherCity) {
                    updatePrefs { it.copy(weatherCity = info.city) }
                }
                if (showFeedback) {
                    val lang = uiState.value.preferences.appLanguage
                    statusToastFlow.value = com.monettv.launcher.ui.theme.tr(
                        "Location updated: ${info.city}",
                        "Lokasi diperbarui: ${info.city}",
                        lang
                    )
                }
            } else if (showFeedback) {
                val lang = uiState.value.preferences.appLanguage
                statusToastFlow.value = com.monettv.launcher.ui.theme.tr(
                    "Could not detect location. Check internet connection.",
                    "Gagal mendeteksi lokasi. Periksa koneksi internet.",
                    lang
                )
            }
        }
    }

    private fun extractWallpaperColor(uriString: String) {
        viewModelScope.launch {
            extractedSeedFlow.value = MonetPaletteExtractor.extractSeedFromUri(
                getApplication(),
                uriString
            )
        }
    }

    private fun startAutoRotateWallpaperLoop() {
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                val prefs = uiState.value.preferences
                if (prefs.autoRotateMinutes > 0 && prefs.customWallpaperUri == null) {
                    val idx = WallpaperPresets.all.indexOfFirst { it.id == prefs.wallpaperPresetId }
                    val next = WallpaperPresets.all[(idx + 1) % WallpaperPresets.all.size]
                    setWallpaperPreset(next.id)
                    delay((prefs.autoRotateMinutes - 1).coerceAtLeast(1) * 60_000L)
                }
            }
        }
    }

    fun consumeToast() {
        statusToastFlow.value = null
    }

    private fun showToast(msg: String) {
        statusToastFlow.value = msg
    }

    // Navigation & Overlays
    fun navigateTo(screen: LauncherScreen) {
        showControlPanelFlow.value = false
        activeScreenFlow.value = screen
    }

    fun toggleControlPanel(show: Boolean) {
        if (show) showRecentAppsFlow.value = false
        showControlPanelFlow.value = show
    }

    fun toggleRecentApps(show: Boolean) {
        if (show) showControlPanelFlow.value = false
        showRecentAppsFlow.value = show
    }

    fun killAppAndRemoveFromRecent(packageName: String) {
        val ctx = getApplication<Application>()
        val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        if (packageName != ctx.packageName) {
            runCatching { am?.killBackgroundProcesses(packageName) }
        }
        updatePrefs { it.copy(recentPackages = it.recentPackages - packageName) }
    }

    fun clearAllRecentAndCleanRam() {
        val ctx = getApplication<Application>()
        val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val beforeAvail = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }.availMem
        val targets = uiState.value.preferences.recentPackages.filter { it != ctx.packageName }
        targets.forEach { pkg ->
            runCatching { am?.killBackgroundProcesses(pkg) }
        }
        updatePrefs { it.copy(recentPackages = emptyList()) }
        val afterAvail = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }.availMem
        val freedMb = ((afterAvail - beforeAvail) / (1024L * 1024L)).coerceAtLeast(0L)
        showToast(if (freedMb > 0) "RAM dibersihkan (+${freedMb} MB)" else "Recent Apps & RAM latar belakang dibersihkan")
    }

    fun setScreensaverActive(active: Boolean) {
        if (active) showControlPanelFlow.value = false
        screensaverFlow.value = active
    }

    fun openQrTransfer() {
        showControlPanelFlow.value = false
        val server = QrTransferServer(
            context = getApplication(),
            exportBackupJson = { prefsRepository.exportBackupJson() },
            onWallpaperUploaded = { filePath ->
                setCustomWallpaperUri(filePath)
                showToast("Wallpaper baru diterima dari HP!")
                closeQrTransfer()
            },
            onScreensaverUploaded = { filePath ->
                updatePrefs { it.copy(screensaverCustomUri = filePath, screensaverPresetId = null) }
                showToast("Gambar screensaver diterima dari HP!")
                closeQrTransfer()
            },
            onBackupUploaded = { json ->
                viewModelScope.launch {
                    val ok = prefsRepository.importBackupJson(json)
                    showToast(if (ok) "Backup berhasil dipulihkan!" else "Format backup tidak valid.")
                    closeQrTransfer()
                }
            }
        )
        qrServer = server
        server.start(viewModelScope) { readyUrl ->
            qrUrlFlow.value = readyUrl
            showQrDialogFlow.value = true
        }
    }

    fun closeQrTransfer() {
        qrServer?.stop()
        qrServer = null
        showQrDialogFlow.value = false
    }

    fun onBackPressed(): Boolean {
        if (screensaverFlow.value) {
            screensaverFlow.value = false
            return true
        }
        if (showQrDialogFlow.value) {
            closeQrTransfer()
            return true
        }
        if (pendingPinRequestFlow.value != null) {
            pendingPinRequestFlow.value = null
            return true
        }
        if (selectedAppFlow.value != null) {
            selectedAppFlow.value = null
            return true
        }
        if (showControlPanelFlow.value) {
            showControlPanelFlow.value = false
            return true
        }
        if (showRecentAppsFlow.value) {
            showRecentAppsFlow.value = false
            return true
        }
        if (activeScreenFlow.value != LauncherScreen.HOME) {
            activeScreenFlow.value = LauncherScreen.HOME
            return true
        }
        return false
    }

    // App Launch & PIN Lock
    fun requestLaunchApp(app: AppItem) {
        val prefs = uiState.value.preferences
        if (prefs.lockedPackages.contains(app.packageName)) {
            pendingPinRequestFlow.value = PinPromptRequest(app, PinPromptMode.LAUNCH_APP)
        } else {
            launchAppDirect(app)
        }
    }

    fun requestToggleLockApp(app: AppItem) {
        val prefs = uiState.value.preferences
        if (prefs.lockedPackages.contains(app.packageName)) {
            pendingPinRequestFlow.value = PinPromptRequest(app, PinPromptMode.UNLOCK_APP)
        } else if (!prefs.isPinConfigured && prefs.pinCode == "0000") {
            pendingPinRequestFlow.value = PinPromptRequest(app, PinPromptMode.SETUP_AND_LOCK)
        } else {
            updatePrefs { p ->
                p.copy(lockedPackages = p.lockedPackages + app.packageName)
            }
            showToast("Aplikasi dikunci dengan PIN.")
        }
    }

    fun submitPinPrompt(enteredPin: String): Boolean {
        val req = pendingPinRequestFlow.value ?: return false
        val prefs = uiState.value.preferences
        return when (req.mode) {
            PinPromptMode.LAUNCH_APP -> {
                if (enteredPin == prefs.pinCode) {
                    pendingPinRequestFlow.value = null
                    launchAppDirect(req.app)
                    true
                } else {
                    false
                }
            }
            PinPromptMode.SETUP_AND_LOCK -> {
                if (enteredPin.length == 4 && enteredPin.all { it.isDigit() }) {
                    pendingPinRequestFlow.value = null
                    updatePrefs { p ->
                        p.copy(
                            pinCode = enteredPin,
                            isPinConfigured = true,
                            lockedPackages = p.lockedPackages + req.app.packageName
                        )
                    }
                    showToast("PIN disimpan & aplikasi dikunci.")
                    true
                } else {
                    false
                }
            }
            PinPromptMode.UNLOCK_APP -> {
                if (enteredPin == prefs.pinCode) {
                    pendingPinRequestFlow.value = null
                    updatePrefs { p ->
                        p.copy(lockedPackages = p.lockedPackages - req.app.packageName)
                    }
                    showToast("Kunci aplikasi dibuka.")
                    true
                } else {
                    false
                }
            }
        }
    }

    fun dismissPinPrompt() {
        pendingPinRequestFlow.value = null
    }

    private fun launchAppDirect(app: AppItem) {
        if (appRepository.launchApp(app.packageName)) {
            updatePrefs { p ->
                val updated = listOf(app.packageName) + p.recentPackages.filterNot { it == app.packageName }
                p.copy(recentPackages = updated.take(12))
            }
        }
    }

    fun launchTvInput(input: TvInputItem) {
        TvInputsHelper.launchTvInput(getApplication(), input.id)
    }

    fun openAppMenu(app: AppItem) {
        selectedAppFlow.value = app
    }

    fun dismissAppMenu() {
        selectedAppFlow.value = null
    }

    fun openAppInfo(app: AppItem) {
        selectedAppFlow.value = null
        appRepository.openAppInfo(app.packageName)
    }

    fun uninstallApp(app: AppItem) {
        selectedAppFlow.value = null
        appRepository.uninstallApp(app.packageName)
    }

    fun openSystemSettings(action: String = Settings.ACTION_SETTINGS) {
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { getApplication<Application>().startActivity(intent) }
            .onFailure { appRepository.openSystemSettings() }
    }

    // Profile-scoped Dock & Hidden
    fun togglePin(packageName: String) {
        updatePrefs { p ->
            val updatedProfiles = p.profiles.map { prof ->
                if (prof.id == p.activeProfile.id) {
                    val list = prof.dockPackages.toMutableList()
                    if (list.contains(packageName)) list.remove(packageName) else list.add(packageName)
                    prof.copy(dockPackages = list)
                } else prof
            }
            p.copy(profiles = updatedProfiles)
        }
    }

    fun toggleHide(packageName: String) {
        updatePrefs { p ->
            val updatedProfiles = p.profiles.map { prof ->
                if (prof.id == p.activeProfile.id) {
                    val set = prof.hiddenPackages.toMutableSet()
                    if (set.contains(packageName)) set.remove(packageName) else set.add(packageName)
                    prof.copy(hiddenPackages = set)
                } else prof
            }
            p.copy(profiles = updatedProfiles)
        }
    }

    fun toggleLockApp(packageName: String) {
        updatePrefs { p ->
            val set = p.lockedPackages.toMutableSet()
            if (set.contains(packageName)) set.remove(packageName) else set.add(packageName)
            p.copy(lockedPackages = set)
        }
    }

    fun setPinCode(newPin: String) {
        if (newPin.length == 4 && newPin.all { it.isDigit() }) {
            updatePrefs { it.copy(pinCode = newPin, isPinConfigured = true) }
            showToast(com.monettv.launcher.ui.theme.tr("PIN updated.", "PIN berhasil diperbarui.", uiState.value.preferences.appLanguage))
        }
    }

    fun setAppLanguage(language: com.monettv.launcher.data.AppLanguage) {
        updatePrefs { it.copy(appLanguage = language) }
    }

    fun renameApp(packageName: String, newName: String) {
        updatePrefs { p ->
            val map = p.renamedApps.toMutableMap()
            if (newName.isBlank()) map.remove(packageName) else map[packageName] = newName.trim()
            p.copy(renamedApps = map)
        }
    }

    // Folders
    fun createFolder(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        updatePrefs { p ->
            p.copy(folders = p.folders + AppFolder("fld_${System.currentTimeMillis()}", clean))
        }
    }

    fun deleteFolder(folderId: String) {
        updatePrefs { p -> p.copy(folders = p.folders.filterNot { it.id == folderId }) }
    }

    fun toggleAppInFolder(folderId: String, packageName: String) {
        updatePrefs { p ->
            p.copy(
                folders = p.folders.map { f ->
                    if (f.id == folderId) {
                        val list = f.packages.toMutableList()
                        if (list.contains(packageName)) list.remove(packageName) else list.add(packageName)
                        f.copy(packages = list)
                    } else f
                }
            )
        }
    }

    // Profiles
    fun switchProfile(profileId: String) {
        updatePrefs { it.copy(activeProfileId = profileId) }
    }

    fun updateActiveGreetingName(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        updatePrefs { p ->
            p.copy(
                profiles = p.profiles.map { prof ->
                    if (prof.id == p.activeProfile.id) prof.copy(greetingName = clean) else prof
                }
            )
        }
    }

    fun addProfile(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val newId = "prof_${System.currentTimeMillis()}"
        updatePrefs { p ->
            p.copy(
                activeProfileId = newId,
                profiles = p.profiles + UserProfile(newId, clean, clean)
            )
        }
    }

    // Home Rows
    fun toggleHomeRowVisibility(rowId: String) {
        updatePrefs { p ->
            p.copy(
                homeRows = p.homeRows.map { r ->
                    if (r.id == rowId) r.copy(visible = !r.visible) else r
                }
            )
        }
    }

    fun moveHomeRow(rowId: String, moveUp: Boolean) {
        updatePrefs { p ->
            val list = p.homeRows.toMutableList()
            val idx = list.indexOfFirst { it.id == rowId }
            if (idx == -1) return@updatePrefs p
            val target = if (moveUp) idx - 1 else idx + 1
            if (target !in list.indices) return@updatePrefs p
            val item = list.removeAt(idx)
            list.add(target, item)
            p.copy(homeRows = list)
        }
    }

    // Wallpaper, Theme, Widgets, Layout
    fun setWallpaperPreset(presetId: String) {
        updatePrefs { it.copy(wallpaperPresetId = presetId, customWallpaperUri = null) }
    }

    fun setCustomWallpaperUri(uri: String?) {
        updatePrefs { it.copy(customWallpaperUri = uri) }
    }

    fun setWallpaperBlur(blurDp: Float) = updatePrefs { it.copy(wallpaperBlurDp = blurDp) }
    fun setWallpaperBrightness(b: Float) = updatePrefs { it.copy(wallpaperBrightness = b) }
    fun setAutoRotateMinutes(mins: Int) = updatePrefs { it.copy(autoRotateMinutes = mins) }
    fun setIsLightTheme(light: Boolean) = updatePrefs { it.copy(isLightTheme = light) }
    fun setThemeSource(source: ThemeSource) = updatePrefs { it.copy(themeSource = source) }
    fun setManualSeedColor(color: Long) = updatePrefs { it.copy(manualSeedColor = color, themeSource = ThemeSource.MANUAL_ACCENT) }
    fun setTextTone(tone: TextTone) = updatePrefs { it.copy(textTone = tone) }
    fun setIconShape(shape: IconShape) = updatePrefs { it.copy(iconShape = shape) }
    fun setDockIconSize(size: CardSize) = updatePrefs { it.copy(dockIconSize = size) }
    fun setDockColumns(cols: Int) = updatePrefs { it.copy(dockColumns = if (cols in listOf(4, 8, 10)) cols else 8) }
    fun setGridColumns(cols: Int) = updatePrefs { it.copy(gridColumns = cols.coerceIn(4, 12)) }
    fun setDockGlassOpacity(alpha: Float) = updatePrefs { it.copy(dockGlassOpacity = alpha) }
    fun setShowDockTooltips(show: Boolean) = updatePrefs { it.copy(showDockTooltips = show) }
    fun setShowGreeting(show: Boolean) = updatePrefs { it.copy(showGreeting = show) }
    fun setShowClock(show: Boolean) = updatePrefs { it.copy(showClock = show) }
    fun setShowDate(show: Boolean) = updatePrefs { it.copy(showDate = show) }
    fun setShowWeather(show: Boolean) {
        updatePrefs { it.copy(showWeather = show) }
        if (show) refreshWeatherAuto()
    }
    fun setShowNowPlaying(show: Boolean) = updatePrefs { it.copy(showNowPlaying = show) }
    fun setShowNetworkStatus(show: Boolean) = updatePrefs { it.copy(showNetworkStatus = show) }
    fun setUse24HourClock(use24h: Boolean) = updatePrefs { it.copy(use24HourClock = use24h) }
    fun setClockOpacity(alpha: Float) = updatePrefs { it.copy(clockOpacity = alpha) }
    fun setClockPosition(pos: ClockPosition) = updatePrefs { it.copy(clockPosition = pos) }
    fun setControlPanelSize(size: ControlPanelSize) = updatePrefs { it.copy(controlPanelSize = size) }
    fun setOnboardingCompleted(done: Boolean) {
        updatePrefs { it.copy(hasCompletedOnboarding = done) }
        if (done && uiState.value.preferences.showWeather) {
            refreshWeatherAuto()
        }
    }
    fun openHomeLauncherSettings() {
        val ctx = getApplication<Application>()
        val pm = ctx.packageManager
        val candidates = buildList {
            add(Intent(Settings.ACTION_HOME_SETTINGS))
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (base in candidates) {
            val intent = base.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            val resolved = runCatching {
                pm.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrNull()
            if (resolved != null && resolved.activityInfo?.exported != false) {
                val ok = runCatching {
                    ctx.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (ok) return
            }
        }
        val lang = uiState.value.preferences.appLanguage
        showToast(
            com.monettv.launcher.ui.theme.tr(
                "Default Home settings are locked on this TV. Home Key Guard via Notification + Overlay is already active.",
                "Pengaturan Default Home tidak tersedia di STB ini. Penjaga tombol Home via Notifikasi + Overlay sudah aktif.",
                lang
            )
        )
    }
    fun openOverlayPermissionSettings() {
        val ctx = getApplication<Application>()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:${ctx.packageName}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { ctx.startActivity(intent) }
            .onFailure { openSystemSettings() }
    }
    fun openAccessibilitySettings() {
        val ctx = getApplication<Application>()
        val lang = uiState.value.preferences.appLanguage
        // 1) Try enabling directly (works after one-time ADB grant, no bouncing toggle)
        if (com.monettv.launcher.util.HomeGuardEnabler.ensureEnabled(ctx)) {
            showToast(com.monettv.launcher.ui.theme.tr("Home Accessibility is active.", "Home Accessibility sudah aktif.", lang))
            return
        }
        // 2) Otherwise open system Accessibility settings
        showToast(
            com.monettv.launcher.ui.theme.tr(
                "If the toggle turns Off by itself, use the one-time ADB command shown in the permissions guide.",
                "Jika tombol langsung Off sendiri, pakai perintah ADB sekali yang ada di panduan izin.",
                lang
            )
        )
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(intent) }
            .onFailure { openSystemSettings() }
    }
    fun openSelfAppInfo() {
        val ctx = getApplication<Application>()
        showToast("Tekan ⋮ (pojok kanan atas) → Izinkan setelan terbatas, lalu kembali nyalakan Aksesibilitas.")
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:${ctx.packageName}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { ctx.startActivity(intent) }
            .onFailure { openSystemSettings() }
    }
    fun setScreensaverTimeout(mins: Int) = updatePrefs { it.copy(screensaverTimeoutMinutes = mins) }
    fun setScreensaverPreset(presetId: String?) = updatePrefs {
        it.copy(screensaverPresetId = presetId, screensaverCustomUri = null)
    }
    fun setScreensaverCustomUri(uri: String?) = updatePrefs {
        it.copy(screensaverCustomUri = uri, screensaverPresetId = if (uri != null) null else it.screensaverPresetId)
    }
    fun setScreensaverClockStyle(style: com.monettv.launcher.data.ScreensaverClockStyle) = updatePrefs {
        it.copy(screensaverClockStyle = style)
    }
    fun setScreensaverPosition(pos: com.monettv.launcher.data.ScreensaverPosition) = updatePrefs {
        it.copy(screensaverPosition = pos)
    }
    fun setAutostartOnBoot(enabled: Boolean) = updatePrefs { it.copy(autostartOnBoot = enabled) }

    fun cycleSortOrder() {
        val all = SortOrder.entries
        val next = all[(uiState.value.preferences.sortOrder.ordinal + 1) % all.size]
        updatePrefs { it.copy(sortOrder = next) }
    }

    fun setDrawerSearchQuery(query: String) {
        drawerSearchFlow.value = query
    }

    fun toggleShowHiddenInDrawer() {
        showHiddenFlow.value = !showHiddenFlow.value
    }

    // Backup & Restore
    fun exportBackupLocal() {
        viewModelScope.launch {
            val res = prefsRepository.exportBackupToFile()
            val lang = uiState.value.preferences.appLanguage
            val msg = if (res.savedToDownloads) {
                com.monettv.launcher.ui.theme.tr(
                    "Backup & wallpaper saved to Download/arz_launcher_backup.json",
                    "Backup & wallpaper tersimpan di Download/arz_launcher_backup.json",
                    lang
                )
            } else {
                com.monettv.launcher.ui.theme.tr(
                    "Backup & wallpaper saved internally (${res.internalFile.name})",
                    "Backup & wallpaper tersimpan internal (${res.internalFile.name})",
                    lang
                )
            }
            showToast(msg)
        }
    }

    fun restoreBackupLocal() {
        viewModelScope.launch {
            val ok = prefsRepository.restoreBackupFromFile()
            val lang = uiState.value.preferences.appLanguage
            showToast(
                if (ok) com.monettv.launcher.ui.theme.tr("Backup & wallpaper restored!", "Backup & wallpaper berhasil dipulihkan!", lang)
                else com.monettv.launcher.ui.theme.tr("Backup file not found.", "File backup belum ditemukan.", lang)
            )
        }
    }

    fun restoreBackupFromJson(json: String) {
        viewModelScope.launch {
            val ok = prefsRepository.importBackupJson(json)
            val lang = uiState.value.preferences.appLanguage
            showToast(
                if (ok) com.monettv.launcher.ui.theme.tr("Backup & wallpaper restored!", "Backup & wallpaper berhasil dipulihkan!", lang)
                else com.monettv.launcher.ui.theme.tr("Invalid backup file.", "File backup tidak valid.", lang)
            )
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            prefsRepository.resetAll()
            showToast("Pengaturan ARZ Launcher direset ke default.")
        }
    }

    private fun updatePrefs(transform: (LauncherPreferences) -> LauncherPreferences) {
        viewModelScope.launch { prefsRepository.update(transform) }
    }

    fun mediaPlayPause() = nowPlayingTracker.playPause()
    fun mediaNext() = nowPlayingTracker.next()
    fun mediaPrevious() = nowPlayingTracker.previous()
    fun mediaSeekTo(positionMs: Long) = nowPlayingTracker.seekTo(positionMs)
    fun openNotificationAccessSettings() = nowPlayingTracker.openNotificationAccessSettings()
    fun refreshNowPlaying() = nowPlayingTracker.refresh()

    override fun onCleared() {
        nowPlayingTracker.stop()
        closeQrTransfer()
        super.onCleared()
    }

    private data class OverlayBundle(
        val controlPanel: Boolean,
        val qrDialog: Boolean,
        val qrUrl: String,
        val screensaver: Boolean,
        val selectedApp: AppItem?
    )

    private data class ExtraBundle(
        val pendingPinRequest: PinPromptRequest?,
        val searchQuery: String,
        val showHidden: Boolean,
        val weather: WeatherInfo?,
        val toast: String?
    )
}
