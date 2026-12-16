package com.monettv.launcher.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monettv.launcher.LauncherUiState
import com.monettv.launcher.LauncherViewModel
import com.monettv.launcher.data.AppLanguage
import com.monettv.launcher.data.CardSize
import com.monettv.launcher.data.ClockPosition
import com.monettv.launcher.data.ControlPanelSize
import com.monettv.launcher.data.IconShape
import com.monettv.launcher.data.TextTone
import com.monettv.launcher.data.ThemeSource
import com.monettv.launcher.data.WallpaperPreset
import com.monettv.launcher.data.WallpaperPresets
import com.monettv.launcher.ui.theme.s
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class SettingsTab(val enTitle: String, val idTitle: String, val icon: ImageVector) {
    THEME("Appearance", "Tampilan", Icons.Rounded.Palette),
    WALLPAPER("Wallpaper", "Wallpaper", Icons.Rounded.Image),
    HOME("Home", "Beranda", Icons.Rounded.Widgets),
    APPS("Apps", "Aplikasi", Icons.Rounded.Apps),
    SYSTEM("System", "Sistem", Icons.Rounded.PowerSettingsNew)
}

@Composable
fun SettingsScreen(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onPickScreensaverWallpaper: () -> Unit,
    onUpdateFound: (com.monettv.launcher.util.UpdateInfo) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    var activeTab by remember { mutableStateOf(SettingsTab.THEME) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        // Full-Screen Floating Frosted Glass Settings Panel (no awkward top gap!)
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF141820).copy(alpha = 0.56f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.13f),
                                Color.Black.copy(alpha = 0.24f)
                            )
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                // Compact Top Bar inside Glass Panel
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GlassPill(
                        label = s("Home", "Beranda"),
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = onBack,
                        modifier = Modifier.focusRequester(firstFocus)
                    )

                    // 5 Compact Tabs
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsTab.entries.forEach { tab ->
                            GlassPill(
                                label = s(tab.enTitle, tab.idTitle),
                                icon = tab.icon,
                                selected = activeTab == tab,
                                onClick = { activeTab = tab }
                            )
                        }
                    }

                    GlassPill(
                        label = s("TV Settings", "Setelan TV"),
                        icon = Icons.Rounded.Settings,
                        onClick = { viewModel.openSystemSettings() }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.12f))
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Slim Single-Row Settings List
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    when (activeTab) {
                        SettingsTab.THEME -> item { ThemeTabContent(state, viewModel) }
                        SettingsTab.WALLPAPER -> item {
                            WallpaperTabContent(state, viewModel, onPickCustomWallpaper, onPickScreensaverWallpaper)
                        }
                        SettingsTab.HOME -> item { HomeTabContent(state, viewModel) }
                        SettingsTab.APPS -> item { AppsTabContent(state, viewModel) }
                        SettingsTab.SYSTEM -> item { SystemTabContent(state, viewModel, onUpdateFound) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeTabContent(state: LauncherUiState, vm: LauncherViewModel) {
    val prefs = state.preferences
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CompactSettingRow(s("Language / Bahasa", "Bahasa / Language")) {
            AppLanguage.entries.forEach { lang ->
                GlassPill(
                    label = lang.label,
                    selected = prefs.appLanguage == lang,
                    onClick = { vm.setAppLanguage(lang) }
                )
            }
        }

        CompactSettingRow(s("Theme Mode", "Mode Tema")) {
            GlassPill("Dark", selected = !prefs.isLightTheme, onClick = { vm.setIsLightTheme(false) })
            GlassPill("Light", selected = prefs.isLightTheme, onClick = { vm.setIsLightTheme(true) })
        }

        CompactSettingRow(s("Monet Color Source", "Sumber Warna Monet")) {
            ThemeSource.entries.forEach { src ->
                val shortLabel = when (src) {
                    ThemeSource.WALLPAPER_MONET -> "Wallpaper"
                    ThemeSource.SYSTEM_MONET -> s("System", "Sistem")
                    ThemeSource.MANUAL_ACCENT -> "Manual"
                }
                GlassPill(shortLabel, selected = prefs.themeSource == src, onClick = { vm.setThemeSource(src) })
            }
        }

        CompactSettingRow(s("Manual Accent", "Aksen Manual")) {
            WallpaperPresets.manualAccentSwatches.forEach { (name, colorLong) ->
                GlassPill(
                    label = name,
                    selected = prefs.themeSource == ThemeSource.MANUAL_ACCENT && prefs.manualSeedColor == colorLong,
                    onClick = { vm.setManualSeedColor(colorLong) }
                )
            }
        }

        CompactSettingRow(s("Text Color", "Warna Teks")) {
            TextTone.entries.forEach { tone ->
                val shortName = when (tone) {
                    TextTone.AUTO -> s("Auto", "Otomatis")
                    TextTone.PURE_WHITE -> s("White", "Putih")
                    TextTone.WARM_IVORY -> s("Warm", "Hangat")
                    TextTone.COOL_ICE -> s("Cool Ice", "Biru Es")
                }
                GlassPill(shortName, selected = prefs.textTone == tone, onClick = { vm.setTextTone(tone) })
            }
        }

        CompactSettingRow(s("Icon Shape", "Bentuk Ikon")) {
            IconShape.entries.forEach { sh ->
                val shortName = when (sh) {
                    IconShape.SQUIRCLE -> "Squircle"
                    IconShape.CIRCLE -> s("Circle", "Bulat")
                    IconShape.ROUNDED_RECT -> s("Rounded", "Kotak")
                    IconShape.TV_BANNER -> "Banner"
                }
                GlassPill(shortName, selected = prefs.iconShape == sh, onClick = { vm.setIconShape(sh) })
            }
        }

        CompactSettingRow(s("Dock Icon Count", "Jumlah Ikon Dock")) {
            listOf(4, 8, 10).forEach { count ->
                GlassPill(
                    label = "$count ${s("Icons", "Ikon")}",
                    selected = prefs.dockColumns == count,
                    onClick = { vm.setDockColumns(count) }
                )
            }
        }

        CompactSettingRow(s("Dock Icon Size", "Ukuran Ikon Dock")) {
            CardSize.entries.forEach { sz ->
                GlassPill(sz.label, selected = prefs.dockIconSize == sz, onClick = { vm.setDockIconSize(sz) })
            }
        }

        CompactSettingRow(s("Control Panel Size", "Ukuran Control Panel")) {
            ControlPanelSize.entries.forEach { sz ->
                GlassPill(sz.label, selected = prefs.controlPanelSize == sz, onClick = { vm.setControlPanelSize(sz) })
            }
        }

        CompactSettingRow(s("Dock Glass & Tooltip", "Transparansi Dock & Tooltip")) {
            listOf(s("Clear", "Bening") to 0.26f, s("Medium", "Sedang") to 0.42f, s("Solid", "Pekat") to 0.68f).forEach { (lbl, a) ->
                GlassPill(lbl, selected = abs(prefs.dockGlassOpacity - a) < 0.08f, onClick = { vm.setDockGlassOpacity(a) })
            }
            GlassPill("Tooltip: ${onOff(prefs.showDockTooltips)}", selected = prefs.showDockTooltips, onClick = { vm.setShowDockTooltips(!prefs.showDockTooltips) })
        }

        CompactSettingRow(s("D-Pad Navigation Sound", "Suara Navigasi D-Pad")) {
            GlassPill(
                label = if (prefs.dpadSoundEnabled) s("On", "Aktif") else s("Off", "Mati"),
                selected = prefs.dpadSoundEnabled,
                onClick = { vm.setDpadSoundEnabled(!prefs.dpadSoundEnabled) }
            )
        }
    }
}

@Composable
private fun WallpaperTabContent(
    state: LauncherUiState,
    vm: LauncherViewModel,
    onPickLocal: () -> Unit,
    onPickScreensaverLocal: () -> Unit
) {
    val prefs = state.preferences
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CompactSettingRow(s("Home Wallpaper", "Wallpaper Beranda")) {
            GlassPill(s("Send via QR", "Kirim via QR"), Icons.Rounded.QrCode2, selected = true, onClick = { vm.openQrTransfer() })
            GlassPill(s("Pick USB / STB", "Pilih USB / STB"), Icons.Rounded.Image, onClick = onPickLocal)
            if (prefs.customWallpaperUri != null) {
                GlassPill("Reset", Icons.Rounded.Refresh, onClick = { vm.setCustomWallpaperUri(null) })
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(WallpaperPresets.all, key = { it.id }) { preset ->
                CompactPresetTile(
                    preset = preset,
                    selected = prefs.customWallpaperUri == null && prefs.wallpaperPresetId == preset.id,
                    onClick = { vm.setWallpaperPreset(preset.id) }
                )
            }
        }

        CompactSettingRow(s("Screensaver Wallpaper", "Wallpaper Screensaver")) {
            val followsHome = prefs.screensaverCustomUri == null && prefs.screensaverPresetId == null
            GlassPill(
                label = s("Same as Home", "Sama dgn Beranda"),
                selected = followsHome,
                onClick = { vm.setScreensaverPreset(null) }
            )
            GlassPill(
                label = s("Pick USB / STB", "Pilih USB / STB"),
                icon = Icons.Rounded.Image,
                selected = prefs.screensaverCustomUri != null,
                onClick = onPickScreensaverLocal
            )
            GlassPill(
                label = s("Send via QR", "Kirim via QR"),
                icon = Icons.Rounded.QrCode2,
                onClick = { vm.openQrTransfer() }
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(WallpaperPresets.all, key = { "saver_${it.id}" }) { preset ->
                CompactPresetTile(
                    preset = preset,
                    selected = prefs.screensaverCustomUri == null && prefs.screensaverPresetId == preset.id,
                    onClick = { vm.setScreensaverPreset(preset.id) }
                )
            }
        }

        CompactSettingRow(s("Background Blur", "Blur Latar")) {
            listOf(s("Off", "Mati") to 0f, s("Subtle", "Halus") to 6f, s("Medium", "Sedang") to 14f, s("Strong", "Kuat") to 22f).forEach { (lbl, v) ->
                GlassPill(lbl, selected = abs(prefs.wallpaperBlurDp - v) < 1f, onClick = { vm.setWallpaperBlur(v) })
            }
        }

        CompactSettingRow(s("Background Brightness", "Kecerahan Latar")) {
            listOf("45%" to 0.45f, "68%" to 0.68f, "85%" to 0.85f, "100%" to 1.0f).forEach { (lbl, v) ->
                GlassPill(lbl, selected = abs(prefs.wallpaperBrightness - v) < 0.06f, onClick = { vm.setWallpaperBrightness(v) })
            }
        }

        CompactSettingRow(s("Auto Rotate", "Ganti Otomatis")) {
            listOf(s("Off", "Mati") to 0, "15m" to 15, "30m" to 30, "60m" to 60).forEach { (lbl, m) ->
                GlassPill(lbl, selected = prefs.autoRotateMinutes == m, onClick = { vm.setAutoRotateMinutes(m) })
            }
        }
    }
}

@Composable
private fun HomeTabContent(state: LauncherUiState, vm: LauncherViewModel) {
    val prefs = state.preferences
    var cityInput by remember(prefs.weatherCity) { mutableStateOf(prefs.weatherCity) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CompactSettingRow(s("Home Widgets", "Widget Beranda")) {
            GlassPill("${s("Greeting", "Sapaan")}: ${onOff(prefs.showGreeting)}", selected = prefs.showGreeting, onClick = { vm.setShowGreeting(!prefs.showGreeting) })
            GlassPill("${s("Clock", "Jam")}: ${onOff(prefs.showClock)}", selected = prefs.showClock, onClick = { vm.setShowClock(!prefs.showClock) })
            GlassPill("${s("Date", "Tanggal")}: ${onOff(prefs.showDate)}", selected = prefs.showDate, onClick = { vm.setShowDate(!prefs.showDate) })
            GlassPill("${s("Weather", "Cuaca")}: ${onOff(prefs.showWeather)}", selected = prefs.showWeather, onClick = { vm.setShowWeather(!prefs.showWeather) })
            GlassPill("Wi-Fi: ${onOff(prefs.showNetworkStatus)}", selected = prefs.showNetworkStatus, onClick = { vm.setShowNetworkStatus(!prefs.showNetworkStatus) })
        }

        CompactSettingRow(s("Clock Style & Format", "Gaya & Format Jam")) {
            GlassPill(if (prefs.use24HourClock) s("24H", "24 Jam") else s("12H", "12 Jam"), selected = prefs.use24HourClock, onClick = { vm.setUse24HourClock(!prefs.use24HourClock) })
            listOf(s("Transparent", "Transparan") to 0.52f, "Semi-Glass" to 0.78f, "Solid" to 0.96f).forEach { (lbl, a) ->
                GlassPill(lbl, selected = abs(prefs.clockOpacity - a) < 0.08f, onClick = { vm.setClockOpacity(a) })
            }
        }

        CompactSettingRow(s("Clock & Weather Position", "Posisi Jam & Cuaca")) {
            ClockPosition.entries.forEach { pos ->
                GlassPill(pos.label, selected = prefs.clockPosition == pos, onClick = { vm.setClockPosition(pos) })
            }
        }

        CompactSettingRow(s("Weather City", "Kota Cuaca")) {
            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.width(190.dp)
            )
            GlassPill(s("Save", "Simpan"), Icons.Rounded.Check, onClick = { vm.setWeatherCity(cityInput) })
        }

        // Home Rows ordering
        prefs.homeRows.forEachIndexed { index, row ->
            CompactSettingRow("${s("Row", "Baris")}: ${row.title}") {
                GlassPill(if (row.visible) s("Shown", "Tampil") else s("Hidden", "Sembunyi"), selected = row.visible, onClick = { vm.toggleHomeRowVisibility(row.id) })
                if (index > 0) GlassPill(s("Up", "Naik"), Icons.Rounded.ArrowUpward, onClick = { vm.moveHomeRow(row.id, true) })
                if (index < prefs.homeRows.lastIndex) GlassPill(s("Down", "Turun"), Icons.Rounded.ArrowDownward, onClick = { vm.moveHomeRow(row.id, false) })
            }
        }
    }
}

@Composable
private fun AppsTabContent(state: LauncherUiState, vm: LauncherViewModel) {
    val prefs = state.preferences
    var folderName by remember { mutableStateOf("") }
    var greetingInput by remember(prefs.activeProfile.greetingName) { mutableStateOf(prefs.activeProfile.greetingName) }
    var pinInput by remember(prefs.pinCode) { mutableStateOf(prefs.pinCode) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CompactSettingRow(s("User Profile", "Profil Pengguna")) {
            prefs.profiles.forEach { prof ->
                GlassPill(prof.name, Icons.Rounded.Person, selected = prof.id == prefs.activeProfile.id, onClick = { vm.switchProfile(prof.id) })
            }
        }

        CompactSettingRow(s("Greeting Name", "Nama Sapaan")) {
            OutlinedTextField(
                value = greetingInput,
                onValueChange = { greetingInput = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.width(180.dp)
            )
            GlassPill(s("Save", "Simpan"), Icons.Rounded.Check, onClick = { vm.updateActiveGreetingName(greetingInput) })
        }

        CompactSettingRow(s("App Lock PIN (${prefs.lockedPackages.size} locked)", "PIN Kunci Aplikasi (${prefs.lockedPackages.size} terkunci)")) {
            OutlinedTextField(
                value = pinInput,
                onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.width(120.dp)
            )
            GlassPill(s("Save PIN", "Simpan PIN"), Icons.Rounded.Lock, onClick = { vm.setPinCode(pinInput) })
        }

        CompactSettingRow(s("Create Folder", "Buat Folder Baru")) {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                singleLine = true,
                placeholder = { Text(s("Folder name...", "Nama folder..."), color = Color.White.copy(alpha = 0.5f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.width(180.dp)
            )
            GlassPill(s("Add", "Tambah"), Icons.Rounded.Add, onClick = {
                if (folderName.isNotBlank()) {
                    vm.createFolder(folderName)
                    folderName = ""
                }
            })
        }

        prefs.folders.forEach { folder ->
            CompactSettingRow("Folder: ${folder.name} (${folder.packages.size} app)") {
                GlassPill(s("Delete", "Hapus"), Icons.Rounded.DeleteOutline, onClick = { vm.deleteFolder(folder.id) })
            }
        }
    }
}

@Composable
private fun SystemTabContent(
    state: LauncherUiState,
    vm: LauncherViewModel,
    onUpdateFound: (com.monettv.launcher.util.UpdateInfo) -> Unit
) {
    val prefs = state.preferences
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CompactSettingRow(s("App Update (v${com.monettv.launcher.BuildConfig.VERSION_NAME})", "Update Aplikasi (v${com.monettv.launcher.BuildConfig.VERSION_NAME})")) {
            val upToDateMsg = s("Already up to date", "Sudah versi terbaru")
            GlassPill(
                label = when {
                    checkingUpdate -> s("Checking...", "Mengecek...")
                    updateStatus != null -> updateStatus!!
                    else -> s("Check for Updates", "Cek Update")
                },
                icon = Icons.Rounded.Refresh,
                selected = true,
                onClick = {
                    if (checkingUpdate) return@GlassPill
                    checkingUpdate = true
                    updateStatus = null
                    scope.launch {
                        val upd = com.monettv.launcher.util.AppUpdater.checkForUpdate()
                        checkingUpdate = false
                        if (upd != null) {
                            onUpdateFound(upd)
                        } else {
                            updateStatus = upToDateMsg
                        }
                    }
                }
            )
        }
        CompactSettingRow("Screensaver Timeout") {
            listOf(s("Off", "Mati") to 0, s("2 Min", "2 Menit") to 2, s("5 Min", "5 Menit") to 5, s("10 Min", "10 Menit") to 10).forEach { (lbl, mins) ->
                GlassPill(lbl, selected = prefs.screensaverTimeoutMinutes == mins, onClick = { vm.setScreensaverTimeout(mins) })
            }
            GlassPill(s("Test", "Tes"), Icons.Rounded.DarkMode, onClick = { vm.setScreensaverActive(true) })
        }

        CompactSettingRow(s("Screensaver Clock Style", "Gaya Jam Screensaver")) {
            com.monettv.launcher.data.ScreensaverClockStyle.entries.forEach { st ->
                GlassPill(
                    label = st.label,
                    selected = prefs.screensaverClockStyle == st,
                    onClick = { vm.setScreensaverClockStyle(st) }
                )
            }
        }

        CompactSettingRow(s("Screensaver Position", "Posisi Screensaver")) {
            com.monettv.launcher.data.ScreensaverPosition.entries.forEach { pos ->
                GlassPill(
                    label = pos.label,
                    selected = prefs.screensaverPosition == pos,
                    onClick = { vm.setScreensaverPosition(pos) }
                )
            }
        }

        CompactSettingRow(s("Autostart on Boot", "Autostart saat Boot")) {
            GlassPill(
                label = if (prefs.autostartOnBoot) s("On", "Aktif") else s("Off", "Mati"),
                icon = Icons.Rounded.PowerSettingsNew,
                selected = prefs.autostartOnBoot,
                onClick = { vm.setAutostartOnBoot(!prefs.autostartOnBoot) }
            )
        }

        CompactSettingRow("Backup & Restore") {
            GlassPill(s("Save Local", "Simpan Lokal"), Icons.Rounded.Backup, onClick = { vm.exportBackupLocal() })
            GlassPill(s("Restore", "Pulihkan"), Icons.Rounded.Restore, onClick = { vm.restoreBackupLocal() })
            GlassPill(s("QR Transfer", "Transfer QR"), Icons.Rounded.QrCode2, selected = true, onClick = { vm.openQrTransfer() })
        }

        CompactSettingRow(s("Default Launcher & Permissions", "Launcher Utama & Izin")) {
            GlassPill(s("Set Default Launcher", "Jadikan Launcher Utama"), Icons.Rounded.Settings, selected = true, onClick = { vm.openHomeLauncherSettings() })
            GlassPill(s("Display Over Other Apps", "Tampilkan di Atas Aplikasi"), onClick = { vm.openOverlayPermissionSettings() })
            GlassPill(s("Show Permissions Guide", "Tampilkan Panduan Izin"), onClick = { vm.setOnboardingCompleted(false) })
        }

        CompactSettingRow(s("Reset Settings", "Reset Pengaturan")) {
            GlassPill(s("Reset to Default", "Reset ke Default"), Icons.Rounded.Refresh, onClick = { vm.resetAllSettings() })
        }
    }
}

@Composable
private fun CompactSettingRow(
    title: String,
    controls: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp
            ),
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.padding(end = 12.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    controls()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlassPill(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "gpScale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            selected -> Color.White.copy(alpha = 0.26f)
            else -> Color.White.copy(alpha = 0.09f)
        },
        animationSpec = tween(120),
        label = "gpBg"
    )
    val fg by animateColorAsState(
        targetValue = if (isFocused) Color(0xFF12161E) else Color.White,
        animationSpec = tween(120),
        label = "gpFg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (isFocused || selected) 1.2.dp else 1.dp,
                color = if (isFocused || selected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                shape = CircleShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 12.5.sp
            ),
            color = fg,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactPresetTile(
    preset: WallpaperPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .width(106.dp)
                .height(60.dp)
                .clip(shape)
                .background(Brush.linearGradient(preset.gradientColors))
                .border(
                    width = if (isFocused) 2.5.dp else if (selected) 2.dp else 1.dp,
                    color = if (isFocused) Color.White else if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.22f),
                    shape = shape
                )
                .onFocusChanged { isFocused = it.isFocused }
                .combinedClickable(onClick = onClick)
                .focusable()
                .padding(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(Color(preset.seedColor))
                    .align(Alignment.BottomStart)
            )
        }
        Text(
            text = preset.name,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
            color = if (isFocused || selected) Color.White else Color.White.copy(alpha = 0.72f)
        )
    }
}

private fun onOff(enabled: Boolean): String = if (enabled) "ON" else "OFF"
