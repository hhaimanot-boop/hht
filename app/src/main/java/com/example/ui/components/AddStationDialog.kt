package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.model.Station
import com.example.model.StationCategory
import com.example.model.StationRegion
import com.example.model.StationType

@Composable
fun AddStationDialog(
    initialType: StationType,
    editingStation: Station? = null,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        nameAmharic: String,
        frequencyOrTag: String,
        streamUrl: String,
        backupStreamUrl: String,
        type: StationType,
        region: StationRegion,
        category: StationCategory,
        language: String,
        saveToFavorites: Boolean,
        playImmediately: Boolean,
        existingId: String?,
    ) -> Unit,
) {
    val clipboard = LocalClipboardManager.current

    var name by remember(editingStation) { mutableStateOf(editingStation?.name.orEmpty()) }
    var nameAmharic by remember(editingStation) { mutableStateOf(editingStation?.nameAmharic.orEmpty()) }
    var frequencyOrTag by remember(editingStation) { mutableStateOf(editingStation?.frequencyOrTag.orEmpty()) }
    var streamUrl by remember(editingStation) { mutableStateOf(editingStation?.streamUrl.orEmpty()) }
    var backupStreamUrl by remember(editingStation) { mutableStateOf(editingStation?.backupStreamUrl.orEmpty()) }
    var type by remember(editingStation, initialType) { mutableStateOf(editingStation?.type ?: initialType) }
    var region by remember(editingStation) { mutableStateOf(editingStation?.region ?: StationRegion.ETHIOPIA) }
    var category by remember(editingStation) { mutableStateOf(editingStation?.category ?: StationCategory.GENERAL) }
    var language by remember(editingStation) { mutableStateOf(editingStation?.language ?: "Amharic") }
    var saveToFavorites by remember(editingStation) { mutableStateOf(editingStation?.isFavorite ?: true) }
    var errorText by remember { mutableStateOf("") }

    fun validateAndSubmit(playImmediately: Boolean) {
        val trimmedName = name.trim()
        val trimmedUrl = streamUrl.trim()
        val trimmedBackup = backupStreamUrl.trim()
        when {
            trimmedName.isBlank() -> errorText = "Please enter a station name."
            !trimmedUrl.startsWith("http://", true) && !trimmedUrl.startsWith("https://", true) ->
                errorText = "Stream URL must start with http:// or https://"
            trimmedBackup.isNotBlank() &&
                !trimmedBackup.startsWith("http://", true) &&
                !trimmedBackup.startsWith("https://", true) ->
                errorText = "Backup URL must start with http:// or https://"
            else -> onSave(
                trimmedName,
                nameAmharic.trim(),
                frequencyOrTag.trim(),
                trimmedUrl,
                trimmedBackup,
                type,
                region,
                category,
                language.trim(),
                saveToFavorites,
                playImmediately,
                editingStation?.id,
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    editingStation == null -> "Add New Station Manually"
                    editingStation.isCustom -> "Edit Custom Station"
                    else -> "Update Station URL"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Add any newly launched FM radio or TV stream URL (.m3u8, .mp3, .aac).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = "Broadcast type",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == StationType.RADIO,
                        onClick = { type = StationType.RADIO },
                        label = { Text("FM Radio") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_type_radio"),
                    )
                    FilterChip(
                        selected = type == StationType.TV,
                        onClick = { type = StationType.TV },
                        label = { Text("TV Station") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_type_tv"),
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorText = ""
                    },
                    label = { Text("Station name *") },
                    placeholder = { Text("e.g. Ethio FM 107.8") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_name_input"),
                )

                OutlinedTextField(
                    value = nameAmharic,
                    onValueChange = { nameAmharic = it },
                    label = { Text("Amharic name (optional)") },
                    placeholder = { Text("ለምሳሌ ኢትዮ ኤፍ ኤም") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_amharic_input"),
                )

                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = {
                        streamUrl = it
                        errorText = ""
                    },
                    label = { Text("Stream URL *") },
                    placeholder = { Text("https://… (.m3u8 / .mp3 / .aac)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) {
                                    streamUrl = pasted
                                    errorText = ""
                                }
                            },
                            modifier = Modifier.testTag("paste_stream_url_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Paste stream URL from clipboard",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_url_input"),
                )

                OutlinedTextField(
                    value = backupStreamUrl,
                    onValueChange = {
                        backupStreamUrl = it
                        errorText = ""
                    },
                    label = { Text("Backup stream URL (optional)") },
                    placeholder = { Text("Fallback link if main stops") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) {
                                    backupStreamUrl = pasted
                                    errorText = ""
                                }
                            },
                            modifier = Modifier.testTag("paste_backup_url_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Paste backup stream URL from clipboard",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_backup_url_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = frequencyOrTag,
                        onValueChange = { frequencyOrTag = it },
                        label = { Text("Frequency") },
                        placeholder = { Text("107.8 FM") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_station_frequency_input"),
                    )
                    OutlinedTextField(
                        value = language,
                        onValueChange = { language = it },
                        label = { Text("Language") },
                        placeholder = { Text("Amharic") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_station_language_input"),
                    )
                }

                Text(
                    text = "Region",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = region == StationRegion.ETHIOPIA,
                        onClick = { region = StationRegion.ETHIOPIA },
                        label = { Text("Ethiopian") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_region_ethiopia"),
                    )
                    FilterChip(
                        selected = region == StationRegion.INTERNATIONAL,
                        onClick = { region = StationRegion.INTERNATIONAL },
                        label = { Text("World") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_region_world"),
                    )
                }

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StationCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = {
                                Text(cat.name.lowercase().replaceFirstChar { it.uppercase() })
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_category_${cat.name.lowercase()}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_save_to_favorites_row")
                        .toggleable(
                            value = saveToFavorites,
                            role = Role.Checkbox,
                            onValueChange = { saveToFavorites = it },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = saveToFavorites,
                        onCheckedChange = null,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "Add to Favorites for quick access",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                if (errorText.isNotBlank()) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedButton(
                    onClick = { validateAndSubmit(playImmediately = true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("save_and_play_station_button"),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (editingStation != null) "Update & Play Now" else "Save & Play Now")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { validateAndSubmit(playImmediately = false) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_custom_station_button"),
            ) {
                Text(if (editingStation != null) "Update" else "Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_custom_station_button"),
            ) {
                Text("Cancel")
            }
        },
    )
}
