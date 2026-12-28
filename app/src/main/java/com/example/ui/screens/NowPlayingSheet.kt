package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.model.PlaybackStatus
import com.example.model.PlaybackUiState
import com.example.model.Station
import com.example.model.StationType
import com.example.ui.theme.EthiopicFamily

@OptIn(UnstableApi::class)
@Composable
fun NowPlayingSheet(
    playbackState: PlaybackUiState,
    player: Player?,
    isFavorite: Boolean,
    bilingualLabels: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onToggleAudioOnly: (Boolean) -> Unit,
    onRetry: (useBackup: Boolean) -> Unit,
    onReplaceStreamUrl: (Station) -> Unit,
    onDeleteStation: (Station) -> Unit,
    onBlockStation: (Station) -> Unit,
    onActivateScreenCurtain: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCollapse)
    val station = playbackState.currentStation ?: return
    val isPlaying = playbackState.status is PlaybackStatus.Playing
    val isBuffering = playbackState.status is PlaybackStatus.Buffering
    val errorState = playbackState.status as? PlaybackStatus.Error

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("now_playing_screen"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("collapse_player_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_close_player),
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = if (station.type == StationType.TV) {
                        if (playbackState.isAudioOnlyTv) "TV • Audio Only" else "Live TV • Video"
                    } else {
                        "FM Radio Live"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                val favLabel = stringResource(R.string.cd_favorite_station, station.name)
                val favState = stringResource(
                    if (isFavorite) R.string.state_favorite_on else R.string.state_favorite_off,
                )
                IconButton(
                    onClick = { onToggleFavorite(station) },
                    modifier = Modifier
                        .testTag("now_playing_favorite_button")
                        .semantics {
                            role = Role.Switch
                            toggleableState = if (isFavorite) ToggleableState.On else ToggleableState.Off
                            contentDescription = favLabel
                            stateDescription = favState
                        },
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            // Video View (ONLY when TV + Video explicitly enabled) OR Battery-Saving Visual Emblem
            if (station.type == StationType.TV && !playbackState.isAudioOnlyTv && player != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .testTag("tv_video_surface"),
                    shape = MaterialTheme.shapes.large,
                    color = Color.Black,
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                this.player = player
                            }
                        },
                        update = { view ->
                            view.player = player
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                Surface(
                    modifier = Modifier
                        .size(180.dp)
                        .padding(top = 6.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        width = 2.dp,
                        color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            isBuffering -> CircularProgressIndicator(
                                modifier = Modifier.size(56.dp),
                                strokeWidth = 4.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            station.type == StationType.TV && playbackState.isAudioOnlyTv -> Icon(
                                imageVector = Icons.Filled.Hearing,
                                contentDescription = "Audio-only TV active",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(72.dp),
                            )
                            isPlaying -> Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = "Playing live audio",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(72.dp),
                            )
                            else -> Icon(
                                imageVector = Icons.Filled.Radio,
                                contentDescription = "Ready to play",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(64.dp),
                            )
                        }
                    }
                }
            }

            // Station Titles & Live Status
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                if (bilingualLabels && station.nameAmharic.isNotBlank()) {
                    Text(
                        text = station.nameAmharic,
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = EthiopicFamily),
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = buildList {
                        if (station.frequencyOrTag.isNotBlank()) add(station.frequencyOrTag)
                        add(station.language)
                        add(station.country)
                    }.joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                val statusMessage = when {
                    errorState != null -> errorState.message
                    isBuffering -> stringResource(R.string.status_buffering)
                    isPlaying && station.type == StationType.TV && playbackState.isAudioOnlyTv ->
                        stringResource(R.string.tv_audio_only_explainer)
                    isPlaying && station.type == StationType.TV ->
                        stringResource(R.string.tv_video_explainer)
                    isPlaying -> stringResource(R.string.status_playing)
                    else -> stringResource(R.string.status_paused)
                }
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (errorState != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center,
                )
            }

            // TV Audio-Only vs Video Toggle Button (Signature Feature)
            if (station.type == StationType.TV) {
                val enabledText = stringResource(R.string.state_enabled)
                val disabledText = stringResource(R.string.state_disabled)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onToggleAudioOnly(true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (playbackState.isAudioOnlyTv) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (playbackState.isAudioOnlyTv) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .semantics {
                                role = Role.RadioButton
                                selected = playbackState.isAudioOnlyTv
                                stateDescription = if (playbackState.isAudioOnlyTv) enabledText else disabledText
                            }
                            .testTag("mode_audio_only_button"),
                    ) {
                        Icon(Icons.Filled.Hearing, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.mode_audio_only))
                    }
                    OutlinedButton(
                        onClick = { onToggleAudioOnly(false) },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (!playbackState.isAudioOnlyTv) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                        border = BorderStroke(
                            width = if (!playbackState.isAudioOnlyTv) 2.dp else 1.dp,
                            color = if (!playbackState.isAudioOnlyTv) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .semantics {
                                role = Role.RadioButton
                                selected = !playbackState.isAudioOnlyTv
                                stateDescription = if (!playbackState.isAudioOnlyTv) enabledText else disabledText
                            }
                            .testTag("mode_video_button"),
                    ) {
                        Icon(Icons.Filled.LiveTv, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.mode_video))
                    }
                }
            }

            // Error Recovery Actions
            if (errorState != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onRetry(false) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("retry_stream_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.btn_retry))
                        }
                        if (errorState.hasBackup) {
                            OutlinedButton(
                                onClick = { onRetry(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("backup_stream_button"),
                            ) {
                                Text(stringResource(R.string.backup_stream_label))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onReplaceStreamUrl(station) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("replace_stream_url_button"),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.btn_update_url))
                        }
                        OutlinedButton(
                            onClick = { onBlockStation(station) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("block_dead_station_button"),
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.btn_block_dead))
                        }
                    }
                }
            }

            // Large Eyes-Free Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledIconButton(
                    onClick = onPrevious,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .size(60.dp)
                        .testTag("player_prev_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_prev_station),
                        modifier = Modifier.size(30.dp),
                    )
                }

                FilledIconButton(
                    onClick = onTogglePlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .size(80.dp)
                        .testTag("player_play_pause_button"),
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.cd_pause_station else R.string.cd_play_station,
                                station.name,
                            ),
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }

                FilledIconButton(
                    onClick = onNext,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .size(60.dp)
                        .testTag("player_next_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.cd_next_station),
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            // Secondary Battery / Sleep / Stop Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onActivateScreenCurtain,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("player_screen_curtain_button"),
                ) {
                    Icon(Icons.Filled.Brightness2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Curtain")
                }
                OutlinedButton(
                    onClick = {
                        val nextMinutes = when {
                            playbackState.sleepTimerRemainingSec == 0 -> 15
                            playbackState.sleepTimerRemainingSec <= 15 * 60 -> 30
                            playbackState.sleepTimerRemainingSec <= 30 * 60 -> 60
                            else -> 0
                        }
                        onSetSleepTimer(nextMinutes)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("player_sleep_timer_button"),
                ) {
                    val label = if (playbackState.sleepTimerRemainingSec > 0) {
                        formatTimer(playbackState.sleepTimerRemainingSec)
                    } else {
                        "Sleep"
                    }
                    Text(label)
                }
                OutlinedButton(
                    onClick = {
                        onStop()
                        onCollapse()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("player_stop_button"),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Stop")
                }
            }

            OutlinedButton(
                onClick = { onDeleteStation(station) },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("player_delete_station_button"),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.btn_delete_station))
            }

            // Live Data Savings Strip
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Data Used",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatBytes(playbackState.sessionBytesUsed),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Est. Saved (Audio-Only)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatBytes(playbackState.estimatedBytesSaved),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
