package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.TrafficStats
import android.net.Uri
import android.os.Bundle
import android.os.Process
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.model.PlaybackStatus
import com.example.model.PlaybackUiState
import com.example.model.Station
import com.example.model.StationType
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates MediaController connection to ZemaPlaybackService, clean live-edge recovery,
 * fast backup failover, sleep timer, real TrafficStats session data meter, audio-only TV mode,
 * and deduplicated TalkBack announcements so speech never interrupts playing audio.
 */
class PlaybackController(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _playerFlow = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _playerFlow.asStateFlow()

    private var sleepTimerJob: Job? = null
    private var metricsJob: Job? = null
    private var reconnectJob: Job? = null

    private var baselineRxBytes: Long = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
    private var dataSaverEnabled: Boolean = true
    private var autoReconnectEnabled: Boolean = true
    private var audioOnlyTvDefault: Boolean = true
    private var voiceAnnouncementsEnabled: Boolean = true
    private var reconnectAttempts: Int = 0
    private var announcedStationKey: String = ""
    private var pendingStation: Station? = null
    private var pendingForceAudioOnly: Boolean? = null
    private var pendingUseBackup: Boolean = false

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val station = _uiState.value.currentStation
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _uiState.update { it.copy(status = PlaybackStatus.Buffering) }
                }
                Player.STATE_READY -> {
                    reconnectAttempts = 0
                    val isPlaying = mediaController?.isPlaying == true
                    val status = if (isPlaying) PlaybackStatus.Playing else PlaybackStatus.Paused
                    val stationKey = "${station?.id}_${_uiState.value.isAudioOnlyTv}"
                    val shouldAnnounce = isPlaying && station != null && announcedStationKey != stationKey
                    if (shouldAnnounce) {
                        announcedStationKey = stationKey
                    }
                    val modeText = if (station?.type == StationType.TV && _uiState.value.isAudioOnlyTv) {
                        " in audio-only mode"
                    } else {
                        ""
                    }
                    _uiState.update {
                        it.copy(
                            status = status,
                            liveAnnouncement = if (shouldAnnounce && station != null) {
                                announce("Playing ${station.name}$modeText")
                            } else {
                                ""
                            },
                        )
                    }
                }
                Player.STATE_ENDED -> {
                    _uiState.update { it.copy(status = PlaybackStatus.Paused) }
                }
                Player.STATE_IDLE -> {
                    if (_uiState.value.status !is PlaybackStatus.Error) {
                        _uiState.update { it.copy(status = PlaybackStatus.Idle) }
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val current = _uiState.value.status
            if (current is PlaybackStatus.Error) return
            val station = _uiState.value.currentStation
            val newStatus = when {
                isPlaying -> PlaybackStatus.Playing
                mediaController?.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.Buffering
                station != null -> PlaybackStatus.Paused
                else -> PlaybackStatus.Idle
            }
            // Do not re-announce pause/play during brief buffering flickers
            val explicitPause = !isPlaying && station != null &&
                newStatus is PlaybackStatus.Paused &&
                mediaController?.playWhenReady == false
            if (explicitPause) {
                announcedStationKey = ""
            }
            _uiState.update {
                it.copy(
                    status = newStatus,
                    liveAnnouncement = if (explicitPause && station != null) {
                        announce("Paused ${station.name}")
                    } else {
                        ""
                    },
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val station = _uiState.value.currentStation

            // Recover immediately when live HLS window slips behind instead of looping on expired segments
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && station != null) {
                mediaController?.seekToDefaultPosition()
                mediaController?.prepare()
                mediaController?.playWhenReady = true
                return
            }

            val hasBackup = !station?.backupStreamUrl.isNullOrBlank() && !_uiState.value.usingBackupStream

            if (hasBackup && station != null) {
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    _uiState.update {
                        it.copy(
                            status = PlaybackStatus.Buffering,
                            liveAnnouncement = announce("Switching ${station.name} to backup stream"),
                        )
                    }
                    delay(250L)
                    playStation(station, forceAudioOnly = _uiState.value.isAudioOnlyTv, useBackup = true)
                }
                return
            }

            if (autoReconnectEnabled && reconnectAttempts < 3 && station != null) {
                reconnectAttempts++
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    _uiState.update { it.copy(status = PlaybackStatus.Buffering) }
                    delay(1_000L * reconnectAttempts)
                    mediaController?.seekToDefaultPosition()
                    mediaController?.prepare()
                    mediaController?.playWhenReady = true
                }
                return
            }

            _uiState.update {
                it.copy(
                    status = PlaybackStatus.Error(
                        message = "Could not reach stream (${error.errorCodeName}). Tap retry or try another station.",
                        hasBackup = !station?.backupStreamUrl.isNullOrBlank(),
                    ),
                    liveAnnouncement = announce("Stream unavailable for ${station?.name.orEmpty()}"),
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(appContext, ComponentName(appContext, ZemaPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { controller ->
                        mediaController = controller
                        _playerFlow.value = controller
                        controller.addListener(playerListener)
                        pushStreamMode()
                        pendingStation?.let { st ->
                            val audioOnly = pendingForceAudioOnly
                            val backup = pendingUseBackup
                            pendingStation = null
                            pendingForceAudioOnly = null
                            pendingUseBackup = false
                            playStation(st, forceAudioOnly = audioOnly, useBackup = backup)
                        }
                    }
                    .onFailure {
                        controllerFuture = null
                        _uiState.update {
                            it.copy(
                                status = PlaybackStatus.Error(
                                    message = "Audio service could not start. Tap retry.",
                                    hasBackup = false,
                                ),
                            )
                        }
                    }
            },
            ContextCompat.getMainExecutor(appContext),
        )
        startMetricsTicker()
    }

    fun updateSettings(
        audioOnlyTvDefault: Boolean,
        dataSaverEnabled: Boolean,
        autoReconnect: Boolean,
        voiceAnnouncements: Boolean,
    ) {
        val dataSaverChanged = this.dataSaverEnabled != dataSaverEnabled
        this.audioOnlyTvDefault = audioOnlyTvDefault
        this.dataSaverEnabled = dataSaverEnabled
        this.autoReconnectEnabled = autoReconnect
        this.voiceAnnouncementsEnabled = voiceAnnouncements
        if (dataSaverChanged) {
            pushStreamMode()
        }
    }

    fun playStation(station: Station, forceAudioOnly: Boolean? = null, useBackup: Boolean = false) {
        reconnectJob?.cancel()
        if (!useBackup) {
            reconnectAttempts = 0
        }
        announcedStationKey = ""

        val effectiveAudioOnly = forceAudioOnly ?: when (station.type) {
            StationType.TV -> audioOnlyTvDefault
            StationType.RADIO -> true
        }

        val url = if (useBackup && station.backupStreamUrl.isNotBlank()) {
            station.backupStreamUrl
        } else {
            station.streamUrl
        }

        _uiState.update {
            it.copy(
                currentStation = station,
                status = PlaybackStatus.Buffering,
                isAudioOnlyTv = effectiveAudioOnly,
                usingBackupStream = useBackup,
                liveAnnouncement = announce("Starting ${station.name}"),
            )
        }

        val controller = mediaController
        if (controller == null) {
            pendingStation = station
            pendingForceAudioOnly = effectiveAudioOnly
            pendingUseBackup = useBackup
            connect()
            return
        }

        val extras = Bundle().apply {
            putBoolean(ZemaPlaybackService.KEY_AUDIO_ONLY, effectiveAudioOnly)
            putBoolean(ZemaPlaybackService.KEY_DATA_SAVER, dataSaverEnabled)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(station.name)
            .setArtist(
                buildString {
                    if (station.nameAmharic.isNotBlank()) append(station.nameAmharic).append(" • ")
                    append(if (station.type == StationType.TV && effectiveAudioOnly) "TV Audio-Only" else station.frequencyOrTag)
                },
            )
            .setStation(station.name)
            .setExtras(extras)
            .build()

        val isHls = url.contains(".m3u8", ignoreCase = true) ||
            (url.contains("playlist", ignoreCase = true) && station.type == StationType.TV)

        // Do NOT force aggressive LiveConfiguration offsets: let HLS streams use their native target duration
        // so ExoPlayer never chases expired segments or oscillates on/off.
        val itemBuilder = MediaItem.Builder()
            .setMediaId(station.id)
            .setUri(Uri.parse(url))
            .setMediaMetadata(metadata)

        if (isHls) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }

        controller.playWhenReady = true
        controller.setMediaItem(itemBuilder.build())
        controller.prepare()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        val station = _uiState.value.currentStation ?: return
        if (controller.isPlaying || controller.playbackState == Player.STATE_BUFFERING) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE || _uiState.value.status is PlaybackStatus.Error) {
                playStation(station, forceAudioOnly = _uiState.value.isAudioOnlyTv, useBackup = _uiState.value.usingBackupStream)
            } else {
                controller.playWhenReady = true
            }
        }
    }

    fun stop() {
        reconnectJob?.cancel()
        announcedStationKey = ""
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _uiState.update {
            it.copy(
                status = PlaybackStatus.Idle,
                liveAnnouncement = announce("Playback stopped"),
            )
        }
    }

    fun retryCurrent(useBackup: Boolean = false) {
        val station = _uiState.value.currentStation ?: return
        playStation(
            station = station,
            forceAudioOnly = _uiState.value.isAudioOnlyTv,
            useBackup = useBackup,
        )
    }

    fun setAudioOnlyTv(enabled: Boolean) {
        announcedStationKey = ""
        _uiState.update {
            it.copy(
                isAudioOnlyTv = enabled,
                liveAnnouncement = announce(
                    if (enabled) "Audio-only mode on." else "Video mode on.",
                ),
            )
        }
        pushStreamMode(overrideAudioOnly = enabled)
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = 0,
                    liveAnnouncement = announce("Sleep timer turned off"),
                )
            }
            return
        }
        var remaining = minutes * 60
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = remaining,
                liveAnnouncement = announce("Sleep timer set for $minutes minutes"),
            )
        }
        sleepTimerJob = scope.launch {
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            mediaController?.pause()
            _uiState.update {
                it.copy(
                    status = PlaybackStatus.Paused,
                    sleepTimerRemainingSec = 0,
                    liveAnnouncement = announce("Sleep timer finished. Playback paused."),
                )
            }
        }
    }

    private fun pushStreamMode(overrideAudioOnly: Boolean? = null) {
        val controller = mediaController ?: return
        val audioOnly = overrideAudioOnly ?: _uiState.value.isAudioOnlyTv
        val args = Bundle().apply {
            putBoolean(ZemaPlaybackService.KEY_AUDIO_ONLY, audioOnly)
            putBoolean(ZemaPlaybackService.KEY_DATA_SAVER, dataSaverEnabled)
        }
        controller.sendCustomCommand(
            SessionCommand(ZemaPlaybackService.CMD_SET_STREAM_MODE, Bundle.EMPTY),
            args,
        )
    }

    private fun startMetricsTicker() {
        metricsJob?.cancel()
        metricsJob = scope.launch(Dispatchers.Default) {
            while (true) {
                delay(1000L)
                val rxNow = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
                val sessionUsed = (rxNow - baselineRxBytes).coerceAtLeast(0L)
                val state = _uiState.value
                val isPlayingTvAudioOnly =
                    state.status is PlaybackStatus.Playing &&
                        state.currentStation?.type == StationType.TV &&
                        state.isAudioOnlyTv

                val addedSec = if (isPlayingTvAudioOnly) 1L else 0L
                val savedBytes = (state.audioOnlySecondsPlayed + addedSec) * 175_000L

                _uiState.update {
                    it.copy(
                        sessionBytesUsed = sessionUsed,
                        audioOnlySecondsPlayed = it.audioOnlySecondsPlayed + addedSec,
                        estimatedBytesSaved = savedBytes,
                    )
                }
            }
        }
    }

    private fun announce(text: String): String = if (voiceAnnouncementsEnabled) text else ""

    fun release() {
        sleepTimerJob?.cancel()
        metricsJob?.cancel()
        reconnectJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        _playerFlow.value = null
    }
}
