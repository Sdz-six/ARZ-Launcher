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
            val pkg = resolveInfo.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue

            val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
            val pkgInfo = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()
            val label = resolveInfo.loadLabel(pm)?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() } ?: pkg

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
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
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

        if (appInfo?.category == ApplicationInfo.CATEGORY_GAME ||
            listOf("game", "retroarch", "ppsspp", "dolphin", "aethersx2", "steam", "moonlight", "geforce", "xbox", "playstation")
                .any { lowerPkg.contains(it) || lowerLabel.contains(it) }
        ) {
            return DefaultCategories.GAMES
        }

        if (appInfo?.category == ApplicationInfo.CATEGORY_VIDEO ||
            appInfo?.category == ApplicationInfo.CATEGORY_AUDIO ||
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
