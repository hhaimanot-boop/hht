package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Station
import com.example.model.StationType
import com.example.ui.theme.EthiopicFamily

/**
 * Single-focus accessible station card tailored for TalkBack & eyes-free navigation:
 * - Merged semantics with clear spoken summary
 * - Custom accessibility actions (Favorite, Audio-Only TV, Remove Custom)
 * - Generous >= 48.dp touch targets on every icon button
 */
@Composable
fun StationCard(
    station: Station,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    audioOnlyTv: Boolean,
    bilingualLabels: Boolean,
    largeControls: Boolean,
    onPlayClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onAudioOnlyPlayClick: (() -> Unit)? = null,
    onEditCustomClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    val borderStroke = if (isCurrent) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    }

    val spokenSummary = station.spokenSummary(
        isPlaying = isPlaying,
        audioOnlyActive = station.type == StationType.TV && audioOnlyTv,
        bilingual = bilingualLabels,
    )

    val a11yActions = buildList {
        add(
            CustomAccessibilityAction(
                label = if (station.isFavorite) "Remove from favorites" else "Add to favorites",
                action = {
                    onFavoriteClick()
                    true
                },
            ),
        )
        if (station.type == StationType.TV && onAudioOnlyPlayClick != null) {
            add(
                CustomAccessibilityAction(
                    label = "Play as Audio Only to save battery",
                    action = {
                        onAudioOnlyPlayClick()
                        true
                    },
                ),
            )
        }
        if (station.isCustom && onEditCustomClick != null) {
            add(
                CustomAccessibilityAction(
                    label = "Edit custom station",
                    action = {
                        onEditCustomClick()
                        true
                    },
                ),
            )
        }
        if (onDeleteClick != null) {
            add(
                CustomAccessibilityAction(
                    label = "Delete station",
                    action = {
                        onDeleteClick()
                        true
                    },
                ),
            )
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("station_card_${station.id}")
            .semantics(mergeDescendants = true) {
                contentDescription = spokenSummary
                role = Role.Button
                customActions = a11yActions
            }
            .clickable(onClick = onPlayClick),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = borderStroke,
        tonalElevation = if (isCurrent) 3.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = if (largeControls) 18.dp else 14.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Leading broadcast emblem / live indicator
            Box(
                modifier = Modifier
                    .size(if (largeControls) 56.dp else 48.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isCurrent -> MaterialTheme.colorScheme.primary
                            station.type == StationType.TV -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isCurrent && isBuffering -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    isCurrent && isPlaying -> {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    station.type == StationType.TV -> {
                        Icon(
                            imageVector = if (audioOnlyTv) Icons.Filled.Hearing else Icons.Filled.LiveTv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Filled.Radio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // Station metadata column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (bilingualLabels && station.nameAmharic.isNotBlank()) {
                    Text(
                        text = station.nameAmharic,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = EthiopicFamily),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val subtitle = buildList {
                        if (station.frequencyOrTag.isNotBlank()) add(station.frequencyOrTag)
                        add(station.language)
                        if (station.bitrateKbps > 0) add("${station.bitrateKbps} kbps")
                    }.joinToString(" • ")

                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (station.type == StationType.TV) {
                    Text(
                        text = if (audioOnlyTv) "Audio-Only Ready • Saves Battery" else "Video & Audio Stream",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            // Action icons in a 2-row cluster so titles keep wide room while every button stays >= 48.dp
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val favLabel = stringResource(R.string.cd_favorite_station, station.name)
                    val favState = stringResource(
                        if (station.isFavorite) R.string.state_favorite_on else R.string.state_favorite_off,
                    )
                    IconButton(
                        onClick = onFavoriteClick,
                        modifier = Modifier
                            .testTag("fav_station_${station.id}")
                            .semantics {
                                role = Role.Switch
                                toggleableState = if (station.isFavorite) ToggleableState.On else ToggleableState.Off
                                contentDescription = favLabel
                                stateDescription = favState
                            },
                    ) {
                        Icon(
                            imageVector = if (station.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = null,
                            tint = if (station.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        onClick = onPlayClick,
                        modifier = Modifier.testTag("play_station_${station.id}"),
                    ) {
                        Icon(
                            imageVector = if (isCurrent && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (isCurrent && isPlaying) R.string.cd_pause_station else R.string.cd_play_station,
                                station.name,
                            ),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                if ((station.isCustom && onEditCustomClick != null) || onDeleteClick != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (station.isCustom && onEditCustomClick != null) {
                            IconButton(
                                onClick = onEditCustomClick,
                                modifier = Modifier.testTag("edit_station_${station.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit ${station.name}",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        if (onDeleteClick != null) {
                            IconButton(
                                onClick = onDeleteClick,
                                modifier = Modifier.testTag("delete_station_${station.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_station, station.name),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
