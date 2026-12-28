package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.StationType
import com.example.ui.components.AddStationDialog
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.ScreenCurtainOverlay
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.RadioScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TvScreen

@Composable
fun ZemaApp(viewModel: ZemaViewModel) {
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val player by viewModel.playerFlow.collectAsStateWithLifecycle()
    val radioStations by viewModel.filteredRadioStations.collectAsStateWithLifecycle()
    val tvStations by viewModel.filteredTvStations.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteStations.collectAsStateWithLifecycle()
    val allStations by viewModel.allStations.collectAsStateWithLifecycle()
    val isExpanded by viewModel.isNowPlayingExpanded.collectAsStateWithLifecycle()
    val isCurtainActive by viewModel.isScreenCurtainActive.collectAsStateWithLifecycle()
    val showAddDialog by viewModel.showAddStationDialog.collectAsStateWithLifecycle()
    val editingStation by viewModel.editingStation.collectAsStateWithLifecycle()
    val stationPendingDelete by viewModel.stationPendingDelete.collectAsStateWithLifecycle()
    val hiddenStationCount by viewModel.hiddenStationCount.collectAsStateWithLifecycle()
    val blockedStreamCount by viewModel.blockedStreamCount.collectAsStateWithLifecycle()
    val a11yAnnouncement by viewModel.a11yAnnouncement.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val rootView = LocalView.current

    LaunchedEffect(directoryState.syncMessage) {
        if (directoryState.syncMessage.isNotBlank()) {
            snackbarHostState.showSnackbar(directoryState.syncMessage)
            viewModel.clearSyncMessage()
        }
    }

    LaunchedEffect(a11yAnnouncement.first) {
        val message = a11yAnnouncement.second
        if (message.isNotBlank()) {
            @Suppress("DEPRECATION")
            rootView.announceForAccessibility(message)
        }
    }

    // Back from secondary tabs returns to Radio home tab
    if (currentTab != ZemaTab.RADIO && !isExpanded && !isCurtainActive) {
        BackHandler { viewModel.selectTab(ZemaTab.RADIO) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Polite live-region announcer for TalkBack playback updates (non-zero size ensures delivery)
        val combinedAnnouncement = a11yAnnouncement.second.ifBlank { playbackState.liveAnnouncement }
        if (combinedAnnouncement.isNotBlank()) {
            Text(
                text = combinedAnnouncement,
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0f)
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = combinedAnnouncement
                    },
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (playbackState.currentStation != null) {
                                MiniPlayerBar(
                                    playbackState = playbackState,
                                    bilingualLabels = settings.bilingualLabels,
                                    onExpandClick = viewModel::expandNowPlaying,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onToggleAudioOnly = viewModel::toggleAudioOnlyTv,
                                )
                            }
                            ZemaBottomBar(
                                currentTab = currentTab,
                                onSelectTab = viewModel::selectTab,
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavRail) {
                        ZemaNavRail(
                            currentTab = currentTab,
                            onSelectTab = viewModel::selectTab,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                when (currentTab) {
                                    ZemaTab.RADIO -> RadioScreen(
                                        stations = radioStations,
                                        playbackState = playbackState,
                                        directoryState = directoryState,
                                        settings = settings,
                                        onPlayStation = { viewModel.playStation(it) },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onEditCustom = viewModel::openEditStationDialog,
                                        onDeleteStation = viewModel::requestDeleteStation,
                                        onSearchChange = viewModel::setSearchQuery,
                                        onFilterSelected = viewModel::setFilter,
                                        onRefreshClick = { viewModel.refreshLiveDirectory() },
                                        onAddStationClick = viewModel::openAddStationDialog,
                                    )
                                    ZemaTab.TV -> TvScreen(
                                        stations = tvStations,
                                        playbackState = playbackState,
                                        directoryState = directoryState,
                                        settings = settings,
                                        onPlayStation = { st, forceAudio -> viewModel.playStation(st, forceAudio) },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onToggleAudioOnlyDefault = viewModel::setAudioOnlyTvDefault,
                                        onEditCustom = viewModel::openEditStationDialog,
                                        onDeleteStation = viewModel::requestDeleteStation,
                                        onSearchChange = viewModel::setSearchQuery,
                                        onFilterSelected = viewModel::setFilter,
                                        onRefreshClick = { viewModel.refreshLiveDirectory() },
                                        onAddStationClick = viewModel::openAddStationDialog,
                                    )
                                    ZemaTab.SAVED -> FavoritesScreen(
                                        favorites = favorites,
                                        searchQuery = directoryState.searchQuery,
                                        playbackState = playbackState,
                                        settings = settings,
                                        onPlayStation = { viewModel.playStation(it) },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onEditCustom = viewModel::openEditStationDialog,
                                        onDeleteStation = viewModel::requestDeleteStation,
                                        onAddStationClick = viewModel::openAddStationDialog,
                                        onSearchChange = viewModel::setSearchQuery,
                                    )
                                    ZemaTab.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        playbackState = playbackState,
                                        onSetAudioOnlyTvDefault = viewModel::setAudioOnlyTvDefault,
                                        onSetDataSaver = viewModel::setDataSaverEnabled,
                                        onSetWeakNetworkMode = viewModel::setWeakNetworkMode,
                                        onSetPureOledBlack = viewModel::setPureOledBlack,
                                        onSetHighContrastLight = viewModel::setHighContrastLight,
                                        onSetBilingualLabels = viewModel::setBilingualLabels,
                                        onSetLargeTouchControls = viewModel::setLargeTouchControls,
                                        onSetAutoReconnect = viewModel::setAutoReconnect,
                                        onSetVoiceAnnouncements = viewModel::setVoiceAnnouncements,
                                        onSetSleepTimer = viewModel::setSleepTimer,
                                        hiddenStationCount = hiddenStationCount,
                                        blockedStreamCount = blockedStreamCount,
                                        onActivateScreenCurtain = viewModel::activateScreenCurtain,
                                        onAddStationClick = viewModel::openAddStationDialog,
                                        onRestoreHiddenStations = viewModel::restoreHiddenStations,
                                        onClearBlockedStreams = viewModel::clearBlockedStreams,
                                    )
                                }
                            }

                            if (useNavRail && playbackState.currentStation != null) {
                                MiniPlayerBar(
                                    playbackState = playbackState,
                                    bilingualLabels = settings.bilingualLabels,
                                    onExpandClick = viewModel::expandNowPlaying,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onToggleAudioOnly = viewModel::toggleAudioOnlyTv,
                                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expanded Full-Screen Player
        AnimatedVisibility(
            visible = isExpanded && playbackState.currentStation != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            val currentId = playbackState.currentStation?.id
            val isFav = allStations.firstOrNull { it.id == currentId }?.isFavorite == true
            NowPlayingSheet(
                playbackState = playbackState,
                player = player,
                isFavorite = isFav,
                bilingualLabels = settings.bilingualLabels,
                onCollapse = viewModel::collapseNowPlaying,
                onTogglePlayPause = viewModel::togglePlayPause,
                onStop = viewModel::stopPlayback,
                onPrevious = viewModel::playPreviousStation,
                onNext = viewModel::playNextStation,
                onToggleFavorite = viewModel::toggleFavorite,
                onToggleAudioOnly = viewModel::setAudioOnlyTv,
                onRetry = viewModel::retryPlayback,
                onReplaceStreamUrl = viewModel::openEditStationDialog,
                onDeleteStation = viewModel::requestDeleteStation,
                onBlockStation = viewModel::blockDeadStation,
                onActivateScreenCurtain = viewModel::activateScreenCurtain,
                onSetSleepTimer = viewModel::setSleepTimer,
            )
        }

        // Custom Add / Edit Station Dialog
        if (showAddDialog) {
            AddStationDialog(
                initialType = if (currentTab == ZemaTab.TV) StationType.TV else StationType.RADIO,
                editingStation = editingStation,
                onDismiss = viewModel::dismissAddStationDialog,
                onSave = viewModel::saveCustomStation,
            )
        }

        // Confirm Delete Station Dialog
        stationPendingDelete?.let { station ->
            AlertDialog(
                onDismissRequest = viewModel::dismissDeleteDialog,
                title = {
                    Text(stringResource(R.string.dialog_delete_title, station.name))
                },
                text = {
                    Text(
                        stringResource(
                            if (station.isCustom) R.string.dialog_delete_custom_body
                            else R.string.dialog_delete_builtin_body,
                        ),
                    )
                },
                confirmButton = {
                    Button(
                        onClick = viewModel::confirmDeleteStation,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier.testTag("confirm_delete_station_button"),
                    ) {
                        Text(stringResource(R.string.btn_delete_station))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = viewModel::dismissDeleteDialog,
                        modifier = Modifier.testTag("cancel_delete_station_button"),
                    ) {
                        Text(stringResource(R.string.btn_cancel))
                    }
                },
            )
        }

        // OLED Battery-Saving Screen Curtain Overlay
        AnimatedVisibility(
            visible = isCurtainActive,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            ScreenCurtainOverlay(
                stationName = playbackState.currentStation?.name ?: "Zema Live",
                onDismiss = viewModel::dismissScreenCurtain,
            )
        }
    }
}

@Composable
private fun ZemaBottomBar(
    currentTab: ZemaTab,
    onSelectTab: (ZemaTab) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp,
        windowInsets = WindowInsets.navigationBars,
    ) {
        val items = listOf(
            Triple(ZemaTab.RADIO, R.string.nav_radio, Pair(Icons.Filled.Radio, Icons.Outlined.Radio)),
            Triple(ZemaTab.TV, R.string.nav_tv, Pair(Icons.Filled.LiveTv, Icons.Outlined.LiveTv)),
            Triple(ZemaTab.SAVED, R.string.nav_favorites, Pair(Icons.Filled.Star, Icons.Outlined.StarOutline)),
            Triple(ZemaTab.SETTINGS, R.string.nav_settings, Pair(Icons.Filled.BatterySaver, Icons.Outlined.BatterySaver)),
        )
        items.forEach { (tab, labelRes, icons) ->
            val selected = currentTab == tab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = stringResource(labelRes),
                        modifier = Modifier.size(24.dp),
                    )
                },
                label = { Text(stringResource(labelRes)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
            )
        }
    }
}

@Composable
private fun ZemaNavRail(
    currentTab: ZemaTab,
    onSelectTab: (ZemaTab) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        val items = listOf(
            Triple(ZemaTab.RADIO, R.string.nav_radio, Pair(Icons.Filled.Radio, Icons.Outlined.Radio)),
            Triple(ZemaTab.TV, R.string.nav_tv, Pair(Icons.Filled.LiveTv, Icons.Outlined.LiveTv)),
            Triple(ZemaTab.SAVED, R.string.nav_favorites, Pair(Icons.Filled.Star, Icons.Outlined.StarOutline)),
            Triple(ZemaTab.SETTINGS, R.string.nav_settings, Pair(Icons.Filled.BatterySaver, Icons.Outlined.BatterySaver)),
        )
        items.forEach { (tab, labelRes, icons) ->
            val selected = currentTab == tab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = stringResource(labelRes),
                    )
                },
                label = { Text(stringResource(labelRes)) },
                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
            )
        }
    }
}
