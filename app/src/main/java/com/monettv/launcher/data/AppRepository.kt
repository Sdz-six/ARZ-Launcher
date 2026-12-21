package com.monettv.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    suspend fun loadInstalledApps(): List<AppItem> = withContext(Dispatchers.IO) {
        val tvIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val mobileIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val queryFlags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            PackageManager.MATCH_ALL
        } else {
            0
        }

        val tvPackages = runCatching {
            pm.queryIntentActivities(tvIntent, queryFlags)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())

        val allResolveInfos = buildList {
            runCatching { addAll(pm.queryIntentActivities(tvIntent, queryFlags)) }
            runCatching { addAll(pm.queryIntentActivities(mobileIntent, queryFlags)) }
        }

        val seen = mutableSetOf<String>()
        val result = mutableListOf<AppItem>()

        for (resolveInfo in allResolveInfos) {
            runCatching {
                val pkg = resolveInfo.activityInfo?.packageName ?: return@runCatching
                if (pkg == context.packageName || !seen.add(pkg)) return@runCatching

                val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                val pkgInfo = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()
                val label = runCatching {
                    resolveInfo.loadLabel(pm)?.toString()?.trim()
                        ?.takeIf { it.isNotEmpty() }
                }.getOrNull() ?: pkg

                val banner = runCatching {
                    resolveInfo.activityInfo.loadBanner(pm)
                        ?: appInfo?.loadBanner(pm)
                }.getOrNull()

                val icon = runCatching {
                    resolveInfo.loadIcon(pm) ?: appInfo?.loadIcon(pm)
                }.getOrNull()

                val isTv = tvPackages.contains(pkg)
                val installTime = pkgInfo?.firstInstallTime ?: 0L
                val defaultCat = detectDefaultCategory(pkg, label, appInfo)

                result.add(
                    AppItem(
                        packageName = pkg,
                        label = label,
                        isTvApp = isTv,
                        banner = banner,
                        icon = icon,
                        installTime = installTime,
                        defaultCategoryId = defaultCat
                    )
                )
            }
        }

        result.sortedBy { it.label.lowercase() }
    }

    fun launchApp(packageName: String): Boolean {
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun uninstallApp(packageName: String) {
        val pkgUri = Uri.fromParts("package", packageName, null)
        val deleteIntent = Intent(Intent.ACTION_DELETE, pkgUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedDelete = runCatching {
            context.startActivity(deleteIntent)
            true
        }.getOrDefault(false)
        if (launchedDelete) return

        @Suppress("DEPRECATION")
        val uninstallIntent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, pkgUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedUninstall = runCatching {
            context.startActivity(uninstallIntent)
            true
        }.getOrDefault(false)
        if (!launchedUninstall) {
            openAppInfo(packageName)
        }
    }

    fun openSystemSettings() {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun detectDefaultCategory(
        pkg: String,
        label: String,
        appInfo: ApplicationInfo?
    ): String {
        val lowerPkg = pkg.lowercase()
        val lowerLabel = label.lowercase()

        if (Api26CategoryHelper.isGame(appInfo) ||
            listOf("game", "retroarch", "ppsspp", "dolphin", "aethersx2", "steam", "moonlight", "geforce", "xbox", "playstation")
                .any { lowerPkg.contains(it) || lowerLabel.contains(it) }
        ) {
            return DefaultCategories.GAMES
        }

        if (Api26CategoryHelper.isMedia(appInfo) ||
            listOf(
                "youtube", "smarttube", "netflix", "disney", "amazon.avod", "prime",
                "kodi", "stremio", "plex", "jellyfin", "emby", "vidio", "wetv",
                "iqiyi", "viu", "bilibili", "spotify", "tidal", "vlc", "nova", "mxtech",
                "iptv", "tivimate", "ott", "tv", "visionplus", "catchplay", "hbo", "max"
            ).any { lowerPkg.contains(it) || lowerLabel.contains(it) }
        ) {
            return DefaultCategories.STREAMING
        }

        return DefaultCategories.TOOLS
    }
}

private object Api26CategoryHelper {
    fun isGame(appInfo: ApplicationInfo?): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || appInfo == null) return false
        return Api26Impl.category(appInfo) == ApplicationInfo.CATEGORY_GAME
    }

    fun isMedia(appInfo: ApplicationInfo?): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || appInfo == null) return false
        val cat = Api26Impl.category(appInfo)
        return cat == ApplicationInfo.CATEGORY_VIDEO || cat == ApplicationInfo.CATEGORY_AUDIO
    }

    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.O)
    private object Api26Impl {
        fun category(appInfo: ApplicationInfo): Int = appInfo.category
    }
}
