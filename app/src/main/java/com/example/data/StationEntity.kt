package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.Station
import com.example.model.StationCategory
import com.example.model.StationRegion
import com.example.model.StationType

@Entity(tableName = "stations")
data class StationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val nameAmharic: String,
    val frequencyOrTag: String,
    val streamUrl: String,
    val backupStreamUrl: String,
    val type: String,
    val region: String,
    val category: String,
    val language: String,
    val bitrateKbps: Int,
    val country: String,
    val city: String,
    val description: String,
    val isCustom: Boolean,
    val isVerified: Boolean,
)

fun StationEntity.toDomain(isFavorite: Boolean): Station = Station(
    id = id,
    name = name,
    nameAmharic = nameAmharic,
    frequencyOrTag = frequencyOrTag,
    streamUrl = streamUrl,
    backupStreamUrl = backupStreamUrl,
    type = runCatching { StationType.valueOf(type) }.getOrDefault(StationType.RADIO),
    region = runCatching { StationRegion.valueOf(region) }.getOrDefault(StationRegion.ETHIOPIA),
    category = runCatching { StationCategory.valueOf(category) }.getOrDefault(StationCategory.GENERAL),
    language = language,
    bitrateKbps = bitrateKbps,
    country = country,
    city = city,
    description = description,
    isCustom = isCustom,
    isVerified = isVerified,
    isFavorite = isFavorite,
)

fun Station.toEntity(): StationEntity = StationEntity(
    id = id,
    name = name,
    nameAmharic = nameAmharic,
    frequencyOrTag = frequencyOrTag,
    streamUrl = streamUrl,
    backupStreamUrl = backupStreamUrl,
    type = type.name,
    region = region.name,
    category = category.name,
    language = language,
    bitrateKbps = bitrateKbps,
    country = country,
    city = city,
    description = description,
    isCustom = isCustom,
    isVerified = isVerified,
)
