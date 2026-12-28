package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PlaybackStatus
import com.example.model.PlaybackUiState
import com.example.model.StationType
import com.example.ui.theme.EthiopicFamily

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    bilingualLabels: Boolean,
    onExpandClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val station = playbackState.currentStation ?: return
    val isPlaying = playbackState.status is PlaybackStatus.Playing
    val isBuffering = playbackState.status is PlaybackStatus.Buffering
    val isError = playbackState.status is PlaybackStatus.Error

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("mini_player_bar")
            .clickable(onClick = onExpandClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = when {
                    isPlaying -> Icons.Filled.GraphicEq
                    station.type == StationType.TV -> if (playbackState.isAudioOnlyTv) Icons.Filled.Hearing else Icons.Filled.LiveTv
                    else -> Icons.Filled.Radio
                },
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )

            val openPlayerCd = stringResource(R.string.cd_open_player)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = "$openPlayerCd: ${station.name}"
                    },
            ) {
                Text(
                    text = if (bilingualLabels && station.nameAmharic.isNotBlank()) {
                        "${station.name} • ${station.nameAmharic}"
                    } else station.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (bilingualLabels && station.nameAmharic.isNotBlank()) EthiopicFamily else MaterialTheme.typography.titleSmall.fontFamily,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusLabel = when {
                    isBuffering -> "Buffering stream…"
                    isError -> "Stream unavailable • Tap to retry"
                    isPlaying && station.type == StationType.TV && playbackState.isAudioOnlyTv -> "Live • Audio-Only TV (Battery Saver)"
                    isPlaying && station.type == StationType.TV -> "Live • Video On"
                    isPlaying -> "Live Now"
                    else -> "Paused"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (station.type == StationType.TV) {
                val audioOnlyState = stringResource(
                    if (playbackState.isAudioOnlyTv) R.string.state_audio_only_on else R.string.state_audio_only_off,
                )
                IconButton(
                    onClick = onToggleAudioOnly,
                    modifier = Modifier
                        .testTag("mini_toggle_audio_only")
                        .semantics {
                            role = Role.Switch
                            toggleableState = if (playbackState.isAudioOnlyTv) ToggleableState.On else ToggleableState.Off
                            contentDescription = "TV Audio-Only mode"
                            stateDescription = audioOnlyState
                        },
                ) {
                    Icon(
                        imageVector = if (playbackState.isAudioOnlyTv) Icons.Filled.Hearing else Icons.Filled.LiveTv,
                        contentDescription = null,
                        tint = if (playbackState.isAudioOnlyTv) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.testTag("mini_play_pause_button"),
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.cd_pause_station else R.string.cd_play_station,
                            station.name,
                        ),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
    }
}
