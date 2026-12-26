package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.example.ui.components.SearchAndFilterBar
import com.example.ui.components.StationCard

@Composable
fun FavoritesScreen(
    favorites: List<Station>,
    searchQuery: String,
    playbackState: PlaybackUiState,
    settings: AppSettings,
    onPlayStation: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onEditCustom: (Station) -> Unit,
    onRemoveCustom: (String) -> Unit,
    onAddStationClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("favorites_station_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Saved Stations (${favorites.size})",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                OutlinedButton(
                    onClick = onAddStationClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_station_favorites_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Add")
                }
            }
        }

        item(key = "search") {
            SearchAndFilterBar(
                searchQuery = searchQuery,
                selectedFilter = StationFilter.ALL,
                showCategoryChips = false,
                onSearchChange = onSearchChange,
                onFilterSelected = {},
            )
        }

        if (favorites.isEmpty()) {
            item(key = "empty") {
                EmptyStateCard(
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    },
                    title = stringResource(R.string.empty_favorites_title),
                    body = stringResource(R.string.empty_favorites_body),
                )
            }
        } else {
            items(
                items = favorites,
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
