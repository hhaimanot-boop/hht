package com.example.data

import com.example.model.Station
import com.example.model.StationCategory
import com.example.model.StationRegion
import com.example.model.StationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class StationRepository(
    private val dao: StationDao,
    private val settingsRepository: SettingsRepository,
    private val remoteFetcher: RemoteDirectoryFetcher,
) {
    val hiddenCountFlow: Flow<Int> = settingsRepository.hiddenIdsFlow.map { it.size }
    val blockedCountFlow: Flow<Int> = settingsRepository.blockedUrlsFlow.map { it.size }

    val stationsFlow: Flow<List<Station>> = combine(
        dao.observeAll(),
        settingsRepository.favoriteIdsFlow,
        settingsRepository.hiddenIdsFlow,
        settingsRepository.blockedUrlsFlow,
    ) { entities, favoriteIds, hiddenIds, blockedUrls ->
        val source = if (entities.isEmpty()) {
            SeedStations.defaultStations.map { it.copy(isFavorite = favoriteIds.contains(it.id)) }
        } else {
            entities.map { it.toDomain(isFavorite = favoriteIds.contains(it.id)) }
        }
        source.filterNot { station ->
            hiddenIds.contains(station.id) ||
                (!station.isCustom && blockedUrls.contains(SettingsRepository.normalizeBlockKey(station.streamUrl)))
        }
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        // Remove retired dead seed stations (unless the user saved a custom override)
        dao.deleteNonCustomByIds(listOf("et_fana_98"))
        // Refresh curated seed definitions so rotated URLs/backups update automatically
        // without overwriting user-added or user-overridden custom stations or favorites.
        val customIds = dao.getCustomIds().toSet()
        val seedsToUpsert = SeedStations.defaultStations
            .filterNot { customIds.contains(it.id) }
            .map { it.toEntity() }
        if (seedsToUpsert.isNotEmpty()) {
            dao.upsertAll(seedsToUpsert)
        }
    }

    suspend fun refreshRemoteDirectory(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val existingBlocked = settingsRepository.blockedUrlsFlow.first()
            val fetchResult = remoteFetcher.fetchAll(blockedUrlKeys = existingBlocked)
            if (fetchResult.deadUrlKeys.isNotEmpty()) {
                settingsRepository.blockStreamUrls(fetchResult.deadUrlKeys)
            }
            val effectiveBlocked = existingBlocked + fetchResult.deadUrlKeys
            val remote = fetchResult.stations
            val customIds = dao.getCustomIds().toSet()
            val seedsToUpsert = SeedStations.defaultStations.filterNot { customIds.contains(it.id) }
            if (remote.isNotEmpty()) {
                val seedKeys = SeedStations.defaultStations
                    .flatMap { listOf(it.streamUrl, it.backupStreamUrl) }
                    .filter { it.isNotBlank() }
                    .map(SettingsRepository::normalizeBlockKey)
                    .toSet()
                val filtered = remote.filterNot {
                    val key = SettingsRepository.normalizeBlockKey(it.streamUrl)
                    seedKeys.contains(key) ||
                        customIds.contains(it.id) ||
                        effectiveBlocked.contains(key)
                }
                dao.clearRemoteCache()
                if (seedsToUpsert.isNotEmpty()) {
                    dao.upsertAll(seedsToUpsert.map { it.toEntity() })
                }
                dao.upsertAll(filtered.map { it.toEntity() })
                filtered.size + SeedStations.defaultStations.size
            } else {
                if (seedsToUpsert.isNotEmpty()) {
                    dao.upsertAll(seedsToUpsert.map { it.toEntity() })
                }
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

    suspend fun deleteStation(station: Station) = withContext(Dispatchers.IO) {
        if (station.isCustom) {
            dao.deleteCustom(station.id)
            settingsRepository.setFavorite(station.id, false)
        } else {
            settingsRepository.hideStation(station.id)
            settingsRepository.blockStreamUrl(station.streamUrl)
        }
    }

    suspend fun blockStation(station: Station) = withContext(Dispatchers.IO) {
        if (station.isCustom) {
            dao.deleteCustom(station.id)
            settingsRepository.setFavorite(station.id, false)
        } else {
            settingsRepository.hideStation(station.id)
        }
        settingsRepository.blockStreamUrl(station.streamUrl)
    }

    suspend fun restoreHiddenStations() = withContext(Dispatchers.IO) {
        settingsRepository.restoreHiddenStations()
    }

    suspend fun clearBlockedUrls() = withContext(Dispatchers.IO) {
        settingsRepository.clearBlockedUrls()
    }

    suspend fun toggleFavorite(stationId: String) {
        settingsRepository.toggleFavorite(stationId)
    }
}

