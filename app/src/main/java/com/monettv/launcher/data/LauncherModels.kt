package com.monettv.launcher.data

import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color

enum class AppLanguage(val label: String) {
    EN("English"),
    ID("Indonesia")
}

data class AppItem(
    val packageName: String,
    val label: String,
    val isTvApp: Boolean,
    val banner: Drawable?,
    val icon: Drawable?,
    val installTime: Long,
    val defaultCategoryId: String
)

data class AppFolder(
    val id: String,
    val name: String,
    val packages: List<String> = emptyList()
)

data class UserProfile(
    val id: String,
    val name: String,
    val greetingName: String,
    val dockPackages: List<String> = emptyList(),
    val hiddenPackages: Set<String> = emptySet()
)

data class HomeRowConfig(
    val id: String,
    val title: String,
    val visible: Boolean = true
)

object HomeRowIds {
    const val CONTINUE_RECENT = "continue_recent"
    const val FAVORITES = "favorites"
    const val FOLDERS = "folders"
    const val LIVE_TV_HDMI = "live_tv_hdmi"
    const val ALL_APPS = "all_apps"

    val defaults = listOf(
        HomeRowConfig(CONTINUE_RECENT, "Lanjutkan / Baru Dibuka", true),
        HomeRowConfig(FAVORITES, "Favorit", true),
        HomeRowConfig(FOLDERS, "Folder Aplikasi", true),
        HomeRowConfig(LIVE_TV_HDMI, "Live TV & HDMI Inputs", true),
        HomeRowConfig(ALL_APPS, "Semua Aplikasi", true)
    )
}

enum class IconShape(val label: String, val radiusDp: Int) {
    SQUIRCLE("Squircle (iOS/TV)", 18),
    CIRCLE("Lingkaran", 50),
    ROUNDED_RECT("Kotak Halus", 10),
    TV_BANNER("TV Banner (16:9)", 14)
}

enum class CardSize(val label: String, val scale: Float) {
    SMALL("Kecil", 0.85f),
    MEDIUM("Sedang", 1.0f),
    LARGE("Besar", 1.18f)
}

enum class ClockPosition(val label: String) {
    TOP_CENTER("Tengah Atas"),
    TOP_LEFT("Kiri Atas"),
    TOP_RIGHT("Kanan Atas"),
    BOTTOM_LEFT("Kiri Bawah")
}

enum class ControlPanelSize(val label: String, val widthDp: Int) {
    COMPACT("Kecil", 276),
    MEDIUM("Sedang", 320),
    LARGE("Besar", 356)
}

enum class ScreensaverClockStyle(val label: String) {
    MINIMAL("Minimalis"),
    ANALOG("Analog Glass")
}

enum class ScreensaverPosition(val label: String) {
    CENTER("Tengah"),
    BOTTOM_LEFT("Kiri Bawah")
}

enum class SortOrder(val label: String) {
    NAME_ASC("Nama A–Z"),
    NAME_DESC("Nama Z–A"),
    RECENTLY_INSTALLED("Terbaru Dipasang"),
    FAVORITES_FIRST("Favorit Dulu")
}

enum class ThemeSource(val label: String) {
    WALLPAPER_MONET("Monet dari Wallpaper"),
    SYSTEM_MONET("Monet Sistem Android 14"),
    MANUAL_ACCENT("Warna Aksen Manual")
}

enum class TextTone(val label: String, val colorLong: Long?) {
    AUTO("Otomatis (Monet)", null),
    PURE_WHITE("Putih Bersih", 0xFFFFFFFF),
    WARM_IVORY("Putih Hangat", 0xFFFFF4E6),
    COOL_ICE("Biru Es", 0xFFE6F4FF)
}

data class WallpaperPreset(
    val id: String,
    val name: String,
    val category: String,
    val seedColor: Long,
    val gradientColors: List<Color>,
    val hasMountainSilhouette: Boolean = false
)

object WallpaperPresets {
    val all = listOf(
        WallpaperPreset(
            id = "alpine_twilight",
            name = "Alpine Twilight",
            category = "Scenic",
            seedColor = 0xFFC5B4E3,
            gradientColors = listOf(
                Color(0xFF1D2939),
                Color(0xFF4B5569),
                Color(0xFFB59FA8),
                Color(0xFF2B3442),
                Color(0xFF0E141D)
            ),
            hasMountainSilhouette = true
        ),
        WallpaperPreset(
            id = "aurora_ocean",
            name = "Aurora Ocean",
            category = "Aerial",
            seedColor = 0xFF67D4FF,
            gradientColors = listOf(
                Color(0xFF07131F),
                Color(0xFF0C2B3E),
                Color(0xFF13485E),
                Color(0xFF0A1726)
            )
        ),
        WallpaperPreset(
            id = "sunset_terracotta",
            name = "Sunset Ridge",
            category = "Scenic",
            seedColor = 0xFFFF9A76,
            gradientColors = listOf(
                Color(0xFF1B0E11),
                Color(0xFF4B2127),
                Color(0xFF9C4E3C),
                Color(0xFF1A1014)
            ),
            hasMountainSilhouette = true
        ),
        WallpaperPreset(
            id = "forest_sage",
            name = "Forest Mist",
            category = "Scenic",
            seedColor = 0xFF81D8A5,
            gradientColors = listOf(
                Color(0xFF0A1711),
                Color(0xFF163426),
                Color(0xFF285C43),
                Color(0xFF0C1510)
            ),
            hasMountainSilhouette = true
        ),
        WallpaperPreset(
            id = "lavender_dusk",
            name = "Lavender Dusk",
            category = "Aerial",
            seedColor = 0xFFC8A6FF,
            gradientColors = listOf(
                Color(0xFF120D1F),
                Color(0xFF2B1E4A),
                Color(0xFF442F6E),
                Color(0xFF120F1C)
            )
        ),
        WallpaperPreset(
            id = "obsidian_gold",
            name = "Obsidian Gold",
            category = "Built-in",
            seedColor = 0xFFE8C468,
            gradientColors = listOf(
                Color(0xFF11100C),
                Color(0xFF2A2416),
                Color(0xFF42361D),
                Color(0xFF100F0C)
            )
        )
    )

    val manualAccentSwatches: List<Pair<String, Long>> = listOf(
        "Sky" to 0xFF7FCFFF,
        "Lavender" to 0xFFC8A6FF,
        "Sage" to 0xFF81D8A5,
        "Coral" to 0xFFFF9A76,
        "Gold" to 0xFFE8C468,
        "Rose" to 0xFFF48FB1
    )

    fun byId(id: String): WallpaperPreset =
        all.firstOrNull { it.id == id } ?: all.first()
}

object DefaultCategories {
    const val STREAMING = "streaming"
    const val GAMES = "games"
    const val TOOLS = "tools"
}

data class TvInputItem(
    val id: String,
    val label: String,
    val isHdmi: Boolean
)

data class LauncherPreferences(
    // Profiles
    val activeProfileId: String = "default",
    val profiles: List<UserProfile> = listOf(
        UserProfile(id = "default", name = "Utama", greetingName = "Arz"),
        UserProfile(id = "kids", name = "Anak", greetingName = "Kids")
    ),
    // Folders, Renames, Recent, PIN
    val folders: List<AppFolder> = emptyList(),
    val renamedApps: Map<String, String> = emptyMap(),
    val recentPackages: List<String> = emptyList(),
    val pinCode: String = "0000",
    val isPinConfigured: Boolean = false,
    val lockedPackages: Set<String> = emptySet(),
    // Home Rows
    val homeRows: List<HomeRowConfig> = HomeRowIds.defaults,
    // Widgets
    val showGreeting: Boolean = true,
    val showClock: Boolean = true,
    val showDate: Boolean = true,
    val showWeather: Boolean = true,
    val weatherCity: String = "Jakarta",
    val showNowPlaying: Boolean = true,
    val showNetworkStatus: Boolean = true,
    val use24HourClock: Boolean = true,
    val clockOpacity: Float = 0.78f,
    val clockPosition: ClockPosition = ClockPosition.TOP_CENTER,
    val controlPanelSize: ControlPanelSize = ControlPanelSize.COMPACT,
    val hasCompletedOnboarding: Boolean = false,
    // Wallpaper & Effects
    val wallpaperPresetId: String = WallpaperPresets.all.first().id,
    val customWallpaperUri: String? = null,
    val wallpaperBlurDp: Float = 0f,
    val wallpaperBrightness: Float = 0.85f,
    val autoRotateMinutes: Int = 0,
    // Theming & Layout
    val isLightTheme: Boolean = false,
    val themeSource: ThemeSource = ThemeSource.WALLPAPER_MONET,
    val manualSeedColor: Long = 0xFFC5B4E3,
    val textTone: TextTone = TextTone.AUTO,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val dockIconSize: CardSize = CardSize.MEDIUM,
    val dockColumns: Int = 8,
    val gridColumns: Int = 6,
    val dockGlassOpacity: Float = 0.42f,
    val showDockTooltips: Boolean = true,
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val dpadSoundEnabled: Boolean = true,
    // Screensaver & Autostart
    val screensaverTimeoutMinutes: Int = 5,
    val screensaverPresetId: String? = null,
    val screensaverCustomUri: String? = null,
    val screensaverClockStyle: ScreensaverClockStyle = ScreensaverClockStyle.MINIMAL,
    val screensaverPosition: ScreensaverPosition = ScreensaverPosition.CENTER,
    val autostartOnBoot: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.EN
) {
    val activeProfile: UserProfile
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()

    val pinnedPackages: List<String>
        get() = activeProfile.dockPackages

    val hiddenPackages: Set<String>
        get() = activeProfile.hiddenPackages
}
