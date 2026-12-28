package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppSettings
import com.example.model.PlaybackStatus
import com.example.model.PlaybackUiState
import com.example.model.Station
import com.example.model.StationFilter
import com.example.ui.DirectoryUiState
import com.example.ui.components.SearchAndFilterBar
import com.example.ui.components.StationCard

@Composable
fun TvScreen(
    stations: List<Station>,
    playbackState: PlaybackUiState,
    directoryState: DirectoryUiState,
    settings: AppSettings,
    onPlayStation: (Station, Boolean?) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onToggleAudioOnlyDefault: (Boolean) -> Unit,
    onEditCustom: (Station) -> Unit,
    onDeleteStation: (Station) -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelected: (StationFilter) -> Unit,
    onRefreshClick: () -> Unit,
    onAddStationClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tv_station_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Prominent Audio-Only TV Battery Saver Banner
        item(key = "audio_only_card") {
            val audioOnlyStateText = stringResource(
                if (settings.audioOnlyTvDefault) R.string.state_audio_only_on else R.string.state_audio_only_off,
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_audio_only_banner")
                    .semantics {
                        contentDescription = "TV Audio-Only mode"
                        stateDescription = audioOnlyStateText
                    }
                    .toggleable(
                        value = settings.audioOnlyTvDefault,
                        role = Role.Switch,
                        onValueChange = onToggleAudioOnlyDefault,
                    ),
                shape = MaterialTheme.shapes.large,
                color = if (settings.audioOnlyTvDefault) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (settings.audioOnlyTvDefault) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = if (settings.audioOnlyTvDefault) Icons.Filled.Hearing else Icons.Filled.LiveTv,
                        contentDescription = null,
                        tint = if (settings.audioOnlyTvDefault) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(34.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (settings.audioOnlyTvDefault) {
                                stringResource(R.string.tv_audio_banner_title)
                            } else {
                                "TV Video Mode Enabled"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (settings.audioOnlyTvDefault) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(
                            text = if (settings.audioOnlyTvDefault) {
                                stringResource(R.string.tv_audio_banner_body)
                            } else {
                                "Turn this on to listen to TV stations as audio only and save battery and mobile data."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (settings.audioOnlyTvDefault) {
                                MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Switch(
                        checked = settings.audioOnlyTvDefault,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                            checkedTrackColor = MaterialTheme.colorScheme.secondary,
                        ),
                        modifier = Modifier.testTag("tv_audio_only_switch"),
                    )
                }
            }
        }

        item(key = "search_filter") {
            SearchAndFilterBar(
                searchQuery = directoryState.searchQuery,
                selectedFilter = directoryState.selectedFilter,
                onSearchChange = onSearchChange,
                onFilterSelected = onFilterSelected,
            )
        }

        item(key = "tv_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Live TV (${stations.size})",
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
                            .testTag("refresh_tv_button"),
                    ) {
                        if (directoryState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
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
                            .testTag("add_tv_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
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
                            imageVector = Icons.Filled.LiveTv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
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
                    audioOnlyTv = settings.audioOnlyTvDefault,
                    bilingualLabels = settings.bilingualLabels,
                    largeControls = settings.largeTouchControls,
                    onPlayClick = { onPlayStation(station, null) },
                    onFavoriteClick = { onToggleFavorite(station) },
                    onAudioOnlyPlayClick = { onPlayStation(station, true) },
                    onEditCustomClick = if (station.isCustom) ({ onEditCustom(station) }) else null,
                    onDeleteClick = { onDeleteStation(station) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}
