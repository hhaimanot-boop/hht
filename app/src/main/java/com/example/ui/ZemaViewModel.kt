package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ZemaApplication
import com.example.model.AppSettings
import com.example.model.PlaybackUiState
import com.example.model.Station
import com.example.model.StationCategory
import com.example.model.StationFilter
import com.example.model.StationRegion
import com.example.model.StationType
import com.example.player.PlaybackController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ZemaTab {
    RADIO,
    TV,
    SAVED,
    SETTINGS,
}

data class DirectoryUiState(
    val isRefreshing: Boolean = false,
    val syncMessage: String = "",
    val searchQuery: String = "",
    val selectedFilter: StationFilter = StationFilter.ALL,
)

class ZemaViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ZemaApplication
    private val stationRepository = app.stationRepository
    private val settingsRepository = app.settingsRepository

    val playbackController = PlaybackController(application, viewModelScope)
    val playbackState: StateFlow<PlaybackUiState> = playbackController.uiState
    val playerFlow = playbackController.playerFlow

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    val allStations: StateFlow<List<Station>> = stationRepository.stationsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val _directoryState = MutableStateFlow(DirectoryUiState())
    val directoryState: StateFlow<DirectoryUiState> = _directoryState.asStateFlow()

    private val _currentTab = MutableStateFlow(ZemaTab.RADIO)
    val currentTab: StateFlow<ZemaTab> = _currentTab.asStateFlow()

    private val _isNowPlayingExpanded = MutableStateFlow(false)
    val isNowPlayingExpanded: StateFlow<Boolean> = _isNowPlayingExpanded.asStateFlow()

    private val _isScreenCurtainActive = MutableStateFlow(false)
    val isScreenCurtainActive: StateFlow<Boolean> = _isScreenCurtainActive.asStateFlow()

    private val _showAddStationDialog = MutableStateFlow(false)
    val showAddStationDialog: StateFlow<Boolean> = _showAddStationDialog.asStateFlow()

    private val _editingStation = MutableStateFlow<Station?>(null)
    val editingStation: StateFlow<Station?> = _editingStation.asStateFlow()

    val filteredRadioStations: StateFlow<List<Station>> = combine(
        allStations,
        _directoryState,
    ) { stations, dir ->
        filterStations(stations.filter { it.type == StationType.RADIO }, dir)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredTvStations: StateFlow<List<Station>> = combine(
        allStations,
        _directoryState,
    ) { stations, dir ->
        filterStations(stations.filter { it.type == StationType.TV }, dir)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteStations: StateFlow<List<Station>> = combine(
        allStations,
        _directoryState,
    ) { stations, dir ->
        val favs = stations.filter { it.isFavorite }
        if (dir.searchQuery.isBlank()) favs
        else filterStations(favs, dir.copy(selectedFilter = StationFilter.ALL))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            stationRepository.ensureSeeded()
            playbackController.connect()
        }
        viewModelScope.launch {
            settings.collect { prefs ->
                playbackController.updateSettings(
                    audioOnlyTvDefault = prefs.audioOnlyTvDefault,
                    dataSaverEnabled = prefs.dataSaverEnabled,
                    autoReconnect = prefs.autoReconnect,
                    voiceAnnouncements = prefs.voiceAnnouncements,
                )
            }
        }
    }

    private fun filterStations(list: List<Station>, dir: DirectoryUiState): List<Station> {
        val byFilter = when (dir.selectedFilter) {
            StationFilter.ALL -> list
            StationFilter.ETHIOPIAN -> list.filter { it.region == StationRegion.ETHIOPIA || it.country.equals("Ethiopia", true) }
            StationFilter.AMHARIC -> list.filter { it.language.contains("amhar", true) || it.nameAmharic.isNotBlank() }
            StationFilter.WORLD -> list.filter { it.region == StationRegion.INTERNATIONAL }
            StationFilter.NEWS -> list.filter { it.category == StationCategory.NEWS }
            StationFilter.MUSIC -> list.filter { it.category == StationCategory.MUSIC || it.category == StationCategory.CULTURE }
        }
        val query = dir.searchQuery.trim()
        if (query.isBlank()) return byFilter
        return byFilter.filter { st ->
            st.name.contains(query, ignoreCase = true) ||
                st.nameAmharic.contains(query, ignoreCase = true) ||
                st.language.contains(query, ignoreCase = true) ||
                st.country.contains(query, ignoreCase = true) ||
                st.city.contains(query, ignoreCase = true) ||
                st.frequencyOrTag.contains(query, ignoreCase = true)
        }
    }

    fun selectTab(tab: ZemaTab) {
        _currentTab.value = tab
    }

    fun setSearchQuery(query: String) {
        _directoryState.value = _directoryState.value.copy(searchQuery = query)
    }

    fun setFilter(filter: StationFilter) {
        _directoryState.value = _directoryState.value.copy(selectedFilter = filter)
    }

    fun clearSyncMessage() {
        _directoryState.value = _directoryState.value.copy(syncMessage = "")
    }

    fun refreshLiveDirectory() {
        if (_directoryState.value.isRefreshing) return
        viewModelScope.launch {
            _directoryState.value = _directoryState.value.copy(
                isRefreshing = true,
                syncMessage = "Syncing live Ethiopian & international stations…",
            )
            val result = stationRepository.refreshRemoteDirectory()
            result.onSuccess { count ->
                _directoryState.value = _directoryState.value.copy(
                    isRefreshing = false,
                    syncMessage = "Updated directory ($count stations ready)",
                )
            }.onFailure {
                _directoryState.value = _directoryState.value.copy(
                    isRefreshing = false,
                    syncMessage = "Offline mode: using built-in verified catalog",
                )
            }
        }
    }

    fun playStation(station: Station, forceAudioOnly: Boolean? = null) {
        val current = playbackState.value
        if (current.currentStation?.id == station.id && forceAudioOnly == null) {
            playbackController.togglePlayPause()
            return
        }
        playbackController.playStation(station, forceAudioOnly = forceAudioOnly)
        viewModelScope.launch {
            settingsRepository.setLastStationId(station.id)
        }
    }

    fun playPreviousStation() {
        val pool = activeNavigationPool()
        if (pool.isEmpty()) return
        val currentId = playbackState.value.currentStation?.id
        val idx = pool.indexOfFirst { it.id == currentId }
        val prevIdx = if (idx <= 0) pool.lastIndex else idx - 1
        playStation(pool[prevIdx])
    }

    fun playNextStation() {
        val pool = activeNavigationPool()
        if (pool.isEmpty()) return
        val currentId = playbackState.value.currentStation?.id
        val idx = pool.indexOfFirst { it.id == currentId }
        val nextIdx = if (idx < 0 || idx >= pool.lastIndex) 0 else idx + 1
        playStation(pool[nextIdx])
    }

    private fun activeNavigationPool(): List<Station> = when (currentTab.value) {
        ZemaTab.TV -> filteredTvStations.value.ifEmpty { allStations.value.filter { it.type == StationType.TV } }
        ZemaTab.SAVED -> favoriteStations.value.ifEmpty { allStations.value }
        else -> filteredRadioStations.value.ifEmpty { allStations.value.filter { it.type == StationType.RADIO } }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun stopPlayback() = playbackController.stop()
    fun retryPlayback(useBackup: Boolean = false) = playbackController.retryCurrent(useBackup)

    fun toggleAudioOnlyTv() {
        playbackController.setAudioOnlyTv(!playbackState.value.isAudioOnlyTv)
    }

    fun setAudioOnlyTv(enabled: Boolean) {
        playbackController.setAudioOnlyTv(enabled)
    }

    fun setSleepTimer(minutes: Int) {
        playbackController.setSleepTimer(minutes)
        viewModelScope.launch { settingsRepository.setDefaultSleepMinutes(minutes) }
    }

    fun toggleFavorite(station: Station) {
        viewModelScope.launch { stationRepository.toggleFavorite(station.id) }
    }

    fun openAddStationDialog() {
        _editingStation.value = null
        _showAddStationDialog.value = true
    }

    fun openEditStationDialog(station: Station) {
        _editingStation.value = station
        _showAddStationDialog.value = true
    }

    fun dismissAddStationDialog() {
        _showAddStationDialog.value = false
        _editingStation.value = null
    }

    fun saveCustomStation(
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
        existingId: String? = null,
    ) {
        viewModelScope.launch {
            val saved = stationRepository.addCustomStation(
                name = name,
                nameAmharic = nameAmharic,
                frequencyOrTag = frequencyOrTag,
                streamUrl = streamUrl,
                backupStreamUrl = backupStreamUrl,
                type = type,
                region = region,
                category = category,
                language = language,
                saveToFavorites = saveToFavorites,
                existingId = existingId,
            )
            _showAddStationDialog.value = false
            _editingStation.value = null
            _directoryState.value = _directoryState.value.copy(
                syncMessage = if (existingId != null) "Updated ${saved.name}" else "Added ${saved.name}",
            )
            if (playImmediately) {
                playStation(saved)
            }
        }
    }

    fun removeCustomStation(stationId: String) {
        viewModelScope.launch {
            stationRepository.removeCustomStation(stationId)
            _directoryState.value = _directoryState.value.copy(syncMessage = "Removed custom station")
        }
    }


    fun expandNowPlaying() {
        _isNowPlayingExpanded.value = true
    }

    fun collapseNowPlaying() {
        _isNowPlayingExpanded.value = false
    }

    fun activateScreenCurtain() {
        _isScreenCurtainActive.value = true
    }

    fun dismissScreenCurtain() {
        _isScreenCurtainActive.value = false
    }

    // Settings toggles
    fun setAudioOnlyTvDefault(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAudioOnlyTvDefault(enabled) }
        playbackController.setAudioOnlyTv(enabled)
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDataSaverEnabled(enabled) }
    }

    fun setPureOledBlack(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPureOledBlack(enabled) }
    }

    fun setHighContrastLight(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHighContrastLight(enabled) }
    }

    fun setBilingualLabels(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBilingualLabels(enabled) }
    }

    fun setLargeTouchControls(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLargeTouchControls(enabled) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoReconnect(enabled) }
    }

    fun setVoiceAnnouncements(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setVoiceAnnouncements(enabled) }
    }

    override fun onCleared() {
        playbackController.release()
        super.onCleared()
    }
}
