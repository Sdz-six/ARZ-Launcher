package com.monettv.launcher.ui.drawer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.SettingsInputHdmi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monettv.launcher.LauncherUiState
import com.monettv.launcher.data.AppItem
import com.monettv.launcher.data.HomeRowIds
import com.monettv.launcher.ui.components.DrawableImage
import com.monettv.launcher.ui.components.TvActionPill
import com.monettv.launcher.ui.components.TvAppCard
import com.monettv.launcher.ui.components.rememberTvCardKeyHandler
import com.monettv.launcher.data.TvInputItem
import com.monettv.launcher.ui.components.TvActionPill
import com.monettv.launcher.ui.components.TvAppCard

@Composable
fun AppDrawerScreen(
    state: LauncherUiState,
    onBack: () -> Unit,
    onLaunchApp: (AppItem) -> Unit,
    onAppMenu: (AppItem) -> Unit,
    onLaunchTvInput: (TvInputItem) -> Unit,
    onCycleSort: () -> Unit,
    onToggleShowHidden: () -> Unit,
    onSearchChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    var activeFolderId by remember { mutableStateOf<String?>(null) }
    var lastFocusedApp by remember { mutableStateOf<AppItem?>(null) }

    val appsToDisplay = remember(state.drawerApps, activeFolderId, prefs.folders) {
        if (activeFolderId == null) {
            state.drawerApps
        } else {
            val folder = prefs.folders.firstOrNull { it.id == activeFolderId }
            val pkgs = folder?.packages?.toSet() ?: emptySet()
            state.drawerApps.filter { pkgs.contains(it.packageName) }
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.42f))
    ) {
        val availableWidthDp = (maxWidth - 104.dp).coerceAtLeast(300.dp)
        val cardWidthDp = if (prefs.iconShape == com.monettv.launcher.data.IconShape.TV_BANNER) {
            (176f * prefs.dockIconSize.scale).dp
        } else {
            (106f * prefs.dockIconSize.scale).dp
        }
        val gapDp = 16.dp
        val autoCols = ((availableWidthDp + gapDp) / (cardWidthDp + gapDp)).toInt().coerceIn(4, 12)
        val chunkedApps = remember(appsToDisplay, autoCols) { appsToDisplay.chunked(autoCols) }
        val chunkedFavorites = remember(state.dockApps, autoCols) { state.dockApps.chunked(autoCols) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 44.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Clean Header: Back to Home + App Options shortcut
        item(key = "drawer_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TvActionPill(
                    label = com.monettv.launcher.ui.theme.s("Home", "Beranda"),
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    onClick = onBack
                )
            }
        }

        // Ordered Home Rows (Favorites, Folders, Live TV & HDMI, All Apps)
        prefs.homeRows.filter { it.visible }.forEach { row ->
            when (row.id) {
                HomeRowIds.FAVORITES -> {
                    if (state.dockApps.isNotEmpty() && state.drawerSearchQuery.isBlank() && activeFolderId == null) {
                        item(key = "row_favorites_header") {
                            Text(com.monettv.launcher.ui.theme.s("Favorites", "Favorit"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                        items(
                            count = chunkedFavorites.size,
                            key = { idx -> "fav_grid_${chunkedFavorites[idx].first().packageName}" },
                            contentType = { "app_grid_row" }
                        ) { rowIndex ->
                            AppGridRow(
                                rowApps = chunkedFavorites[rowIndex],
                                state = state,
                                onFocusApp = { lastFocusedApp = it },
                                onLaunchApp = onLaunchApp,
                                onAppMenu = onAppMenu
                            )
                        }
                    }
                }

                HomeRowIds.FOLDERS -> {
                    if (prefs.folders.isNotEmpty()) {
                        item(key = "row_folders") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(row.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    item {
                                        TvActionPill(
                                            label = com.monettv.launcher.ui.theme.s("All", "Semua"),
                                            selected = activeFolderId == null,
                                            onClick = { activeFolderId = null }
                                        )
                                    }
                                    items(prefs.folders, key = { it.id }) { folder ->
                                        TvActionPill(
                                            label = "${folder.name} (${folder.packages.size})",
                                            icon = Icons.Rounded.Folder,
                                            selected = activeFolderId == folder.id,
                                            onClick = {
                                                activeFolderId = if (activeFolderId == folder.id) null else folder.id
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HomeRowIds.LIVE_TV_HDMI -> {
                    if (state.tvInputs.isNotEmpty() && state.drawerSearchQuery.isBlank()) {
                        item(key = "row_tv_inputs") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(row.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(state.tvInputs, key = { it.id }) { input ->
                                        TvActionPill(
                                            label = input.label,
                                            icon = if (input.isHdmi) Icons.Rounded.SettingsInputHdmi else Icons.Rounded.LiveTv,
                                            onClick = { onLaunchTvInput(input) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HomeRowIds.ALL_APPS -> {
                    item(key = "row_all_apps_header") {
                        Text(
                            text = activeFolderId?.let { id ->
                                "Folder: ${prefs.folders.firstOrNull { it.id == id }?.name ?: ""}"
                            } ?: com.monettv.launcher.ui.theme.s("All Apps", "Semua Aplikasi"),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    items(
                        count = chunkedApps.size,
                        key = { idx -> "grid_${chunkedApps[idx].first().packageName}" },
                        contentType = { "app_grid_row" }
                    ) { rowIndex ->
                        AppGridRow(
                            rowApps = chunkedApps[rowIndex],
                            state = state,
                            onFocusApp = { lastFocusedApp = it },
                            onLaunchApp = onLaunchApp,
                            onAppMenu = onAppMenu
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun AppGridRow(
    rowApps: List<AppItem>,
    state: LauncherUiState,
    onFocusApp: (AppItem) -> Unit,
    onLaunchApp: (AppItem) -> Unit,
    onAppMenu: (AppItem) -> Unit
) {
    val prefs = state.preferences
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        rowApps.forEach { app ->
            key(app.packageName) {
                TvAppCard(
                    app = app,
                    displayLabel = state.displayLabel(app),
                    iconShape = prefs.iconShape,
                    cardSize = prefs.dockIconSize,
                    showLabel = true,
                    isPinned = prefs.pinnedPackages.contains(app.packageName),
                    isHidden = prefs.hiddenPackages.contains(app.packageName),
                    isLocked = prefs.lockedPackages.contains(app.packageName),
                    onFocus = { onFocusApp(app) },
                    onClick = { onLaunchApp(app) },
                    onLongClick = { onAppMenu(app) }
                )
            }
        }
    }
}
