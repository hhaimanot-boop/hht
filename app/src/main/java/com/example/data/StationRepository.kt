package com.example.data

import com.example.model.Station
import com.example.model.StationCategory
import com.example.model.StationRegion
import com.example.model.StationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.UUID

class StationRepository(
    private val dao: StationDao,
    private val settingsRepository: SettingsRepository,
    private val remoteFetcher: RemoteDirectoryFetcher,
) {
    val stationsFlow: Flow<List<Station>> = combine(
        dao.observeAll(),
        settingsRepository.favoriteIdsFlow,
    ) { entities, favoriteIds ->
        if (entities.isEmpty()) {
            SeedStations.defaultStations.map { it.copy(isFavorite = favoriteIds.contains(it.id)) }
        } else {
            entities.map { it.toDomain(isFavorite = favoriteIds.contains(it.id)) }
        }
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (dao.count() == 0) {
            dao.upsertAll(SeedStations.defaultStations.map { it.toEntity() })
        }
    }

    suspend fun refreshRemoteDirectory(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val remote = remoteFetcher.fetchAll()
            if (remote.isNotEmpty()) {
                val seedUrls = SeedStations.defaultStations.map { it.streamUrl.lowercase() }.toSet()
                val filtered = remote.filterNot { seedUrls.contains(it.streamUrl.lowercase()) }
                dao.clearRemoteCache()
                dao.upsertAll(SeedStations.defaultStations.map { it.toEntity() })
                dao.upsertAll(filtered.map { it.toEntity() })
                filtered.size + SeedStations.defaultStations.size
            } else {
                SeedStations.defaultStations.size
            }
        }
    }

    suspend fun addCustomStation(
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
        existingId: String? = null,
    ): Station = withContext(Dispatchers.IO) {
        val id = existingId ?: "custom_${UUID.randomUUID().toString().take(8)}"
        val station = Station(
            id = id,
            name = name.trim(),
            nameAmharic = nameAmharic.trim(),
            frequencyOrTag = frequencyOrTag.trim().ifBlank {
                if (type == StationType.TV) "Custom TV" else "Custom FM"
            },
            streamUrl = streamUrl.trim(),
            backupStreamUrl = backupStreamUrl.trim(),
            type = type,
            region = region,
            category = category,
            language = language.trim().ifBlank { "Amharic" },
            bitrateKbps = if (type == StationType.TV) 96 else 64,
            country = if (region == StationRegion.ETHIOPIA) "Ethiopia" else "International",
            description = "Added manually by you.",
            isCustom = true,
            isVerified = true,
            isFavorite = saveToFavorites,
        )
        dao.upsert(station.toEntity())
        if (saveToFavorites && existingId == null) {
            settingsRepository.setFavorite(id, true)
        }
        station
    }

    suspend fun removeCustomStation(stationId: String) = withContext(Dispatchers.IO) {
        dao.deleteCustom(stationId)
    }

    suspend fun toggleFavorite(stationId: String) {
        settingsRepository.toggleFavorite(stationId)
    }
}

