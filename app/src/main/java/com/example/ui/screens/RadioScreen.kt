package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppSettings
import com.example.model.PlaybackStatus
import com.example.model.PlaybackUiState
import com.example.model.Station
import com.example.model.StationFilter
import com.example.ui.DirectoryUiState
import com.example.ui.components.HeroBanner
import com.example.ui.components.SearchAndFilterBar
import com.example.ui.components.StationCard

@Composable
fun RadioScreen(
    stations: List<Station>,
    playbackState: PlaybackUiState,
    directoryState: DirectoryUiState,
    settings: AppSettings,
    onPlayStation: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onEditCustom: (Station) -> Unit,
    onRemoveCustom: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelected: (StationFilter) -> Unit,
    onRefreshClick: () -> Unit,
    onAddStationClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("radio_station_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hero") {
            HeroBanner(
                dataSaverEnabled = settings.dataSaverEnabled,
                audioOnlyTvDefault = settings.audioOnlyTvDefault,
            )
        }

        item(key = "search_filter") {
            SearchAndFilterBar(
                searchQuery = directoryState.searchQuery,
                selectedFilter = directoryState.selectedFilter,
                onSearchChange = onSearchChange,
                onFilterSelected = onFilterSelected,
            )
        }

        item(key = "actions_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "FM Radio (${stations.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = onRefreshClick,
                        enabled = !directoryState.isRefreshing,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("refresh_radio_button"),
                    ) {
                        if (directoryState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.size(6.dp))
                        Text("Sync")
                    }
                    OutlinedButton(
                        onClick = onAddStationClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_radio_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(4.dp))
                        Text("Add")
                    }
                }
            }
        }

        if (stations.isEmpty()) {
            item(key = "empty") {
                EmptyStateCard(
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Radio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                    },
                    title = stringResource(R.string.empty_search_title),
                    body = stringResource(R.string.empty_search_body),
                )
            }
        } else {
            items(
                items = stations,
                key = { it.id },
            ) { station ->
                val isCurrent = playbackState.currentStation?.id == station.id
                StationCard(
                    station = station,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && playbackState.status is PlaybackStatus.Playing,
                    isBuffering = isCurrent && playbackState.status is PlaybackStatus.Buffering,
                    audioOnlyTv = playbackState.isAudioOnlyTv,
                    bilingualLabels = settings.bilingualLabels,
                    largeControls = settings.largeTouchControls,
                    onPlayClick = { onPlayStation(station) },
                    onFavoriteClick = { onToggleFavorite(station) },
                    onEditCustomClick = if (station.isCustom) ({ onEditCustom(station) }) else null,
                    onRemoveCustomClick = if (station.isCustom) ({ onRemoveCustom(station.id) }) else null,
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}

@Composable
internal fun EmptyStateCard(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            icon()
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
