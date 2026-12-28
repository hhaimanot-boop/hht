package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppSettings
import com.example.model.PlaybackUiState
import com.example.model.SleepTimerOption
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    playbackState: PlaybackUiState,
    onSetAudioOnlyTvDefault: (Boolean) -> Unit,
    onSetDataSaver: (Boolean) -> Unit,
    onSetWeakNetworkMode: (Boolean) -> Unit,
    onSetPureOledBlack: (Boolean) -> Unit,
    onSetHighContrastLight: (Boolean) -> Unit,
    onSetBilingualLabels: (Boolean) -> Unit,
    onSetLargeTouchControls: (Boolean) -> Unit,
    onSetAutoReconnect: (Boolean) -> Unit,
    onSetVoiceAnnouncements: (Boolean) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    hiddenStationCount: Int,
    blockedStreamCount: Int,
    onActivateScreenCurtain: () -> Unit,
    onAddStationClick: () -> Unit,
    onRestoreHiddenStations: () -> Unit,
    onClearBlockedStreams: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Live Session Data & Battery Stats
        item(key = "stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard(
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.DataSaverOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    label = stringResource(R.string.data_used_session),
                    value = formatBytes(playbackState.sessionBytesUsed),
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.BatterySaver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    label = stringResource(R.string.est_saved_session),
                    value = formatBytes(playbackState.estimatedBytesSaved),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Quick Screen Curtain & Add Station Buttons
        item(key = "curtain_button") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onActivateScreenCurtain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("settings_screen_curtain_button"),
                ) {
                    Icon(Icons.Filled.Brightness2, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Activate OLED Screen Curtain Now")
                }
                OutlinedButton(
                    onClick = onAddStationClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("settings_add_station_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Add New FM Radio or TV Station Manually")
                }
                if (hiddenStationCount > 0) {
                    OutlinedButton(
                        onClick = onRestoreHiddenStations,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("settings_restore_stations_button"),
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.btn_restore_stations, hiddenStationCount))
                    }
                }
                if (blockedStreamCount > 0) {
                    OutlinedButton(
                        onClick = onClearBlockedStreams,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("settings_clear_blacklist_button"),
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.btn_clear_blacklist, blockedStreamCount))
                    }
                }
            }
        }

        // Sleep Timer Card
        item(key = "sleep_timer") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = if (playbackState.sleepTimerRemainingSec > 0) {
                                "Sleep Timer (${formatTimer(playbackState.sleepTimerRemainingSec)} left)"
                            } else {
                                stringResource(R.string.setting_sleep_timer)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SleepTimerOption.entries.forEach { option ->
                            val isSelected = (playbackState.sleepTimerRemainingSec > 0 && settings.defaultSleepMinutes == option.minutes) ||
                                (playbackState.sleepTimerRemainingSec == 0 && option.minutes == 0)
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSetSleepTimer(option.minutes) },
                                label = { Text(option.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("sleep_chip_${option.minutes}"),
                            )
                        }
                    }
                }
            }
        }

        // Core Saver Toggles
        item(key = "section_saver") {
            Text(
                text = "Data & Battery Savers",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .semantics { heading() },
            )
        }

        item(key = "toggle_audio_only") {
            SettingToggleCard(
                title = stringResource(R.string.setting_audio_only_tv),
                description = stringResource(R.string.setting_audio_only_tv_desc),
                checked = settings.audioOnlyTvDefault,
                onCheckedChange = onSetAudioOnlyTvDefault,
                testTag = "switch_audio_only_default",
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Hearing,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                    )
                },
            )
        }

        item(key = "network_status") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SignalCellularAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = playbackState.networkStatusLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        item(key = "toggle_weak_network") {
            SettingToggleCard(
                title = "Weak Network Mode",
                description = "Uses lowest-bitrate streams, deeper anti-drop buffer, 10 automatic segment retries, and auto-resumes when signal returns.",
                checked = settings.weakNetworkMode,
                onCheckedChange = onSetWeakNetworkMode,
                testTag = "switch_weak_network_mode",
                icon = {
                    Icon(
                        imageVector = Icons.Filled.SignalCellularAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                },
            )
        }

        item(key = "toggle_data_saver") {
            SettingToggleCard(
                title = stringResource(R.string.setting_data_saver),
                description = stringResource(R.string.setting_data_saver_desc),
                checked = settings.dataSaverEnabled,
                onCheckedChange = onSetDataSaver,
                testTag = "switch_data_saver",
            )
        }

        item(key = "toggle_oled") {
            SettingToggleCard(
                title = stringResource(R.string.setting_oled_black),
                description = stringResource(R.string.setting_oled_black_desc),
                checked = settings.pureOledBlack,
                onCheckedChange = onSetPureOledBlack,
                testTag = "switch_oled_black",
            )
        }

        item(key = "toggle_reconnect") {
            SettingToggleCard(
                title = stringResource(R.string.setting_auto_reconnect),
                description = stringResource(R.string.setting_auto_reconnect_desc),
                checked = settings.autoReconnect,
                onCheckedChange = onSetAutoReconnect,
                testTag = "switch_auto_reconnect",
            )
        }

        // Accessibility Toggles
        item(key = "section_a11y") {
            Text(
                text = "Accessibility & Display",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .semantics { heading() },
            )
        }

        item(key = "toggle_bilingual") {
            SettingToggleCard(
                title = stringResource(R.string.setting_bilingual_labels),
                description = stringResource(R.string.setting_bilingual_labels_desc),
                checked = settings.bilingualLabels,
                onCheckedChange = onSetBilingualLabels,
                testTag = "switch_bilingual_labels",
            )
        }

        item(key = "toggle_large_controls") {
            SettingToggleCard(
                title = stringResource(R.string.setting_large_controls),
                description = stringResource(R.string.setting_large_controls_desc),
                checked = settings.largeTouchControls,
                onCheckedChange = onSetLargeTouchControls,
                testTag = "switch_large_controls",
            )
        }

        item(key = "toggle_voice") {
            SettingToggleCard(
                title = stringResource(R.string.setting_talkback_verbosity),
                description = stringResource(R.string.setting_talkback_verbosity_desc),
                checked = settings.voiceAnnouncements,
                onCheckedChange = onSetVoiceAnnouncements,
                testTag = "switch_voice_announcements",
            )
        }

        item(key = "toggle_light") {
            SettingToggleCard(
                title = stringResource(R.string.setting_high_contrast_light),
                description = stringResource(R.string.setting_high_contrast_light_desc),
                checked = settings.highContrastLight,
                onCheckedChange = onSetHighContrastLight,
                testTag = "switch_high_contrast_light",
            )
        }

        // Compatibility Info Card
        item(key = "compat_card") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.setting_compatibility_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.setting_compatibility_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val abiLabel = Build.SUPPORTED_ABIS.joinToString(", ")
                        Text(
                            text = "This device: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • $abiLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}

@Composable
private fun StatCard(
    icon: @Composable () -> Unit,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            icon()
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    icon: (@Composable () -> Unit)? = null,
) {
    val stateText = stringResource(if (checked) R.string.state_on else R.string.state_off)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .semantics { stateDescription = stateText }
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            icon?.invoke()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

internal fun formatTimer(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}
