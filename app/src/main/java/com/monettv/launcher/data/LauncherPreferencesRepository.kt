package com.monettv.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "arz_launcher_prefs")

class LauncherPreferencesRepository(private val context: Context) {

    private object Keys {
        val STATE_JSON = stringPreferencesKey("arz_launcher_state_json")
    }

    val preferencesFlow: Flow<LauncherPreferences> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.STATE_JSON]
        if (raw.isNullOrBlank()) LauncherPreferences() else fromJson(raw)
    }

    suspend fun update(transform: (LauncherPreferences) -> LauncherPreferences) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.STATE_JSON]?.let { fromJson(it) } ?: LauncherPreferences()
            val updated = transform(current)
            prefs[Keys.STATE_JSON] = toJson(updated)
        }
    }

    suspend fun getCurrent(): LauncherPreferences = preferencesFlow.first()

    data class BackupSaveResult(val internalFile: File, val savedToDownloads: Boolean)

    suspend fun exportBackupToFile(): BackupSaveResult {
        val json = exportBackupJson()
        val file = File(context.filesDir, "arz_launcher_backup.json")
        file.writeText(json)

        var savedToDownloads = false
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            savedToDownloads = runCatching {
                val resolver = context.contentResolver
                val collection = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
                // Remove previous copy with the same display name so Download stays clean
                runCatching {
                    resolver.delete(
                        collection,
                        "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                        arrayOf("arz_launcher_backup.json")
                    )
                }
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "arz_launcher_backup.json")
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(collection, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    val doneValues = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        } else {
            savedToDownloads = runCatching {
                val dlDir = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS
                )
                if (dlDir != null && (dlDir.exists() || dlDir.mkdirs()) && dlDir.canWrite()) {
                    File(dlDir, "arz_launcher_backup.json").writeText(json)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }
        return BackupSaveResult(internalFile = file, savedToDownloads = savedToDownloads)
    }

    suspend fun exportBackupJson(): String {
        val current = getCurrent()
        val obj = JSONObject(toJson(current))
        encodeImageToBase64(current.customWallpaperUri)?.let { b64 ->
            obj.put("customWallpaperBase64", b64)
        }
        encodeImageToBase64(current.screensaverCustomUri)?.let { b64 ->
            obj.put("screensaverWallpaperBase64", b64)
        }
        return obj.toString(2)
    }

    suspend fun importBackupJson(json: String): Boolean {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return false
        var parsed = runCatching { fromJson(json) }.getOrNull() ?: return false

        val restoredHomeWall = decodeBase64ToFile(
            obj.optString("customWallpaperBase64", ""),
            "restored_wallpaper"
        )
        if (restoredHomeWall != null) {
            parsed = parsed.copy(customWallpaperUri = restoredHomeWall)
        } else if (!isReadableUri(parsed.customWallpaperUri)) {
            parsed = parsed.copy(customWallpaperUri = null)
        }

        val restoredSaverWall = decodeBase64ToFile(
            obj.optString("screensaverWallpaperBase64", ""),
            "restored_screensaver"
        )
        if (restoredSaverWall != null) {
            parsed = parsed.copy(screensaverCustomUri = restoredSaverWall)
        } else if (!isReadableUri(parsed.screensaverCustomUri)) {
            parsed = parsed.copy(screensaverCustomUri = null)
        }

        context.dataStore.edit { prefs ->
            prefs[Keys.STATE_JSON] = toJson(parsed)
        }
        return true
    }

    private fun openImageStream(uriStr: String?): java.io.InputStream? {
        if (uriStr.isNullOrBlank()) return null
        return runCatching {
            when {
                uriStr.startsWith("/") -> File(uriStr).takeIf { it.exists() }?.inputStream()
                uriStr.startsWith("file://") -> {
                    val path = android.net.Uri.parse(uriStr).path ?: return@runCatching null
                    File(path).takeIf { it.exists() }?.inputStream()
                }
                else -> context.contentResolver.openInputStream(android.net.Uri.parse(uriStr))
            }
        }.getOrNull()
    }

    private fun isReadableUri(uriStr: String?): Boolean {
        if (uriStr.isNullOrBlank()) return true
        return openImageStream(uriStr)?.use { true } ?: false
    }

    private fun encodeImageToBase64(uriStr: String?): String? = runCatching {
        if (uriStr.isNullOrBlank()) return null
        val bmp = com.monettv.launcher.util.WallpaperImageHelper.decodeSampledBitmap(
            context = context,
            uriStr = uriStr,
            maxWidth = 1920,
            maxHeight = 1080
        ) ?: return null
        val baos = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 84, baos)
        bmp.recycle()
        android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
    }.getOrNull()

    private fun decodeBase64ToFile(base64: String, prefix: String): String? = runCatching {
        if (base64.isBlank()) return null
        val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
        if (bytes.isEmpty()) return null
        val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
        val dest = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        dest.writeBytes(bytes)
        dir.listFiles()?.forEach { old ->
            if (old.name.startsWith("${prefix}_") && old.name != dest.name) {
                runCatching { old.delete() }
            }
        }
        android.net.Uri.fromFile(dest).toString()
    }.getOrNull()

    suspend fun restoreBackupFromFile(): Boolean {
        val file = File(context.filesDir, "arz_launcher_backup.json")
        if (!file.exists()) return false
        return importBackupJson(file.readText())
    }

    suspend fun resetAll() {
        context.dataStore.edit { prefs ->
            prefs[Keys.STATE_JSON] = toJson(LauncherPreferences())
        }
    }

    companion object {
        fun toJson(p: LauncherPreferences): String {
            val obj = JSONObject()
            obj.put("activeProfileId", p.activeProfileId)

            val profilesArr = JSONArray()
            p.profiles.forEach { prof ->
                val po = JSONObject()
                po.put("id", prof.id)
                po.put("name", prof.name)
                po.put("greetingName", prof.greetingName)
                po.put("dockPackages", JSONArray(prof.dockPackages))
                po.put("hiddenPackages", JSONArray(prof.hiddenPackages.toList()))
                profilesArr.put(po)
            }
            obj.put("profiles", profilesArr)

            val foldersArr = JSONArray()
            p.folders.forEach { f ->
                val fo = JSONObject()
                fo.put("id", f.id)
                fo.put("name", f.name)
                fo.put("packages", JSONArray(f.packages))
                foldersArr.put(fo)
            }
            obj.put("folders", foldersArr)

            val renamesObj = JSONObject()
            p.renamedApps.forEach { (k, v) -> renamesObj.put(k, v) }
            obj.put("renamedApps", renamesObj)

            obj.put("recentPackages", JSONArray(p.recentPackages))
            obj.put("pinCode", p.pinCode)
            obj.put("isPinConfigured", p.isPinConfigured)
            obj.put("lockedPackages", JSONArray(p.lockedPackages.toList()))

            val rowsArr = JSONArray()
            p.homeRows.forEach { r ->
                val ro = JSONObject()
                ro.put("id", r.id)
                ro.put("title", r.title)
                ro.put("visible", r.visible)
                rowsArr.put(ro)
            }
            obj.put("homeRows", rowsArr)

            obj.put("showGreeting", p.showGreeting)
            obj.put("showClock", p.showClock)
            obj.put("showDate", p.showDate)
            obj.put("showWeather", p.showWeather)
            obj.put("weatherCity", p.weatherCity)
            obj.put("showNowPlaying", p.showNowPlaying)
            obj.put("showNetworkStatus", p.showNetworkStatus)
            obj.put("use24HourClock", p.use24HourClock)
            obj.put("clockOpacity", p.clockOpacity.toDouble())
            obj.put("clockPosition", p.clockPosition.name)
            obj.put("controlPanelSize", p.controlPanelSize.name)
            obj.put("appLanguage", p.appLanguage.name)
            obj.put("hasCompletedOnboarding", p.hasCompletedOnboarding)

            obj.put("wallpaperPresetId", p.wallpaperPresetId)
            obj.put("customWallpaperUri", p.customWallpaperUri ?: JSONObject.NULL)
            obj.put("wallpaperBlurDp", p.wallpaperBlurDp.toDouble())
            obj.put("wallpaperBrightness", p.wallpaperBrightness.toDouble())
            obj.put("autoRotateMinutes", p.autoRotateMinutes)

            obj.put("isLightTheme", p.isLightTheme)
            obj.put("themeSource", p.themeSource.name)
            obj.put("manualSeedColor", p.manualSeedColor)
            obj.put("textTone", p.textTone.name)
            obj.put("iconShape", p.iconShape.name)
            obj.put("dockIconSize", p.dockIconSize.name)
            obj.put("dockColumns", p.dockColumns)
            obj.put("gridColumns", p.gridColumns)
            obj.put("dockGlassOpacity", p.dockGlassOpacity.toDouble())
            obj.put("showDockTooltips", p.showDockTooltips)
            obj.put("sortOrder", p.sortOrder.name)
            obj.put("dpadSoundEnabled", p.dpadSoundEnabled)

            obj.put("screensaverTimeoutMinutes", p.screensaverTimeoutMinutes)
            obj.put("screensaverPresetId", p.screensaverPresetId ?: JSONObject.NULL)
            obj.put("screensaverCustomUri", p.screensaverCustomUri ?: JSONObject.NULL)
            obj.put("screensaverClockStyle", p.screensaverClockStyle.name)
            obj.put("screensaverPosition", p.screensaverPosition.name)
            obj.put("autostartOnBoot", p.autostartOnBoot)
            return obj.toString(2)
        }

        fun fromJson(raw: String): LauncherPreferences = runCatching {
            val obj = JSONObject(raw)
            val defaults = LauncherPreferences()

            val profiles = mutableListOf<UserProfile>()
            val profilesArr = obj.optJSONArray("profiles")
            if (profilesArr != null) {
                for (i in 0 until profilesArr.length()) {
                    val po = profilesArr.getJSONObject(i)
                    profiles.add(
                        UserProfile(
                            id = po.optString("id", "p_$i"),
                            name = po.optString("name", "Profil"),
                            greetingName = po.optString("greetingName", "Arz"),
                            dockPackages = po.optJSONArray("dockPackages").toStringList(),
                            hiddenPackages = po.optJSONArray("hiddenPackages").toStringList().toSet()
                        )
                    )
                }
            }
            val finalProfiles = if (profiles.isEmpty()) defaults.profiles else profiles

            val folders = mutableListOf<AppFolder>()
            val foldersArr = obj.optJSONArray("folders")
            if (foldersArr != null) {
                for (i in 0 until foldersArr.length()) {
                    val fo = foldersArr.getJSONObject(i)
                    folders.add(
                        AppFolder(
                            id = fo.optString("id", "f_$i"),
                            name = fo.optString("name", "Folder"),
                            packages = fo.optJSONArray("packages").toStringList()
                        )
                    )
                }
            }

            val renamed = mutableMapOf<String, String>()
            val renamesObj = obj.optJSONObject("renamedApps")
            if (renamesObj != null) {
                val keys = renamesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    renamed[k] = renamesObj.optString(k)
                }
            }

            val rows = mutableListOf<HomeRowConfig>()
            val rowsArr = obj.optJSONArray("homeRows")
            if (rowsArr != null) {
                for (i in 0 until rowsArr.length()) {
                    val ro = rowsArr.getJSONObject(i)
                    rows.add(
                        HomeRowConfig(
                            id = ro.optString("id"),
                            title = ro.optString("title"),
                            visible = ro.optBoolean("visible", true)
                        )
                    )
                }
            }
            val finalRows = if (rows.isEmpty()) defaults.homeRows else rows

            LauncherPreferences(
                activeProfileId = obj.optString("activeProfileId", defaults.activeProfileId),
                profiles = finalProfiles,
                folders = folders,
                renamedApps = renamed,
                recentPackages = obj.optJSONArray("recentPackages").toStringList(),
                pinCode = obj.optString("pinCode", defaults.pinCode),
                isPinConfigured = obj.optBoolean("isPinConfigured", obj.optString("pinCode", defaults.pinCode) != "0000"),
                lockedPackages = obj.optJSONArray("lockedPackages").toStringList().toSet(),
                homeRows = finalRows,
                showGreeting = obj.optBoolean("showGreeting", defaults.showGreeting),
                showClock = obj.optBoolean("showClock", defaults.showClock),
                showDate = obj.optBoolean("showDate", defaults.showDate),
                showWeather = obj.optBoolean("showWeather", defaults.showWeather),
                weatherCity = obj.optString("weatherCity", defaults.weatherCity),
                showNowPlaying = obj.optBoolean("showNowPlaying", defaults.showNowPlaying),
                showNetworkStatus = obj.optBoolean("showNetworkStatus", defaults.showNetworkStatus),
                use24HourClock = obj.optBoolean("use24HourClock", defaults.use24HourClock),
                clockOpacity = obj.optDouble("clockOpacity", defaults.clockOpacity.toDouble()).toFloat(),
                clockPosition = enumOrDefault(obj.optString("clockPosition"), defaults.clockPosition),
                controlPanelSize = enumOrDefault(obj.optString("controlPanelSize"), defaults.controlPanelSize),
                appLanguage = enumOrDefault(obj.optString("appLanguage"), defaults.appLanguage),
                hasCompletedOnboarding = obj.optBoolean("hasCompletedOnboarding", defaults.hasCompletedOnboarding),
                wallpaperPresetId = obj.optString("wallpaperPresetId", defaults.wallpaperPresetId),
                customWallpaperUri = obj.optString("customWallpaperUri", "").takeIf { it.isNotBlank() && it != "null" },
                wallpaperBlurDp = obj.optDouble("wallpaperBlurDp", defaults.wallpaperBlurDp.toDouble()).toFloat(),
                wallpaperBrightness = obj.optDouble("wallpaperBrightness", defaults.wallpaperBrightness.toDouble()).toFloat(),
                autoRotateMinutes = obj.optInt("autoRotateMinutes", defaults.autoRotateMinutes),
                isLightTheme = obj.optBoolean("isLightTheme", defaults.isLightTheme),
                themeSource = enumOrDefault(obj.optString("themeSource"), defaults.themeSource),
                manualSeedColor = obj.optLong("manualSeedColor", defaults.manualSeedColor),
                textTone = enumOrDefault(obj.optString("textTone"), defaults.textTone),
                iconShape = enumOrDefault(obj.optString("iconShape"), defaults.iconShape),
                dockIconSize = enumOrDefault(obj.optString("dockIconSize"), defaults.dockIconSize),
                dockColumns = obj.optInt("dockColumns", defaults.dockColumns).let { if (it in listOf(4, 8, 10)) it else 8 },
                gridColumns = obj.optInt("gridColumns", defaults.gridColumns).coerceIn(4, 10),
                dockGlassOpacity = obj.optDouble("dockGlassOpacity", defaults.dockGlassOpacity.toDouble()).toFloat(),
                showDockTooltips = obj.optBoolean("showDockTooltips", defaults.showDockTooltips),
                sortOrder = enumOrDefault(obj.optString("sortOrder"), defaults.sortOrder),
                dpadSoundEnabled = obj.optBoolean("dpadSoundEnabled", defaults.dpadSoundEnabled),
                screensaverTimeoutMinutes = obj.optInt("screensaverTimeoutMinutes", defaults.screensaverTimeoutMinutes),
                screensaverPresetId = obj.optString("screensaverPresetId", "").takeIf { it.isNotBlank() && it != "null" },
                screensaverCustomUri = obj.optString("screensaverCustomUri", "").takeIf { it.isNotBlank() && it != "null" },
                screensaverClockStyle = enumOrDefault(obj.optString("screensaverClockStyle"), defaults.screensaverClockStyle),
                screensaverPosition = enumOrDefault(obj.optString("screensaverPosition"), defaults.screensaverPosition),
                autostartOnBoot = obj.optBoolean("autostartOnBoot", defaults.autostartOnBoot)
            )
        }.getOrDefault(LauncherPreferences())

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until length()) {
                val s = optString(i)
                if (s.isNotBlank()) out.add(s)
            }
            return out
        }

        private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
            if (raw.isNullOrBlank()) return default
            return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
        }
    }
}
