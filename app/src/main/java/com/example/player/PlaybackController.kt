package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import java.security.cert.CertPathValidatorException
import javax.net.ssl.SSLException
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
 * Coordinates MediaController connection, real ConnectivityManager auto-resume when
 * signal returns after dropping offline, fast backup failover, sleep timer, TrafficStats
 * data meter, audio-only TV mode, and deduplicated TalkBack announcements.
 */
class PlaybackController(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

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
    private var weakNetworkMode: Boolean = true
    private var autoReconnectEnabled: Boolean = true
    private var audioOnlyTvDefault: Boolean = true
    private var voiceAnnouncementsEnabled: Boolean = true

    private var reconnectAttempts: Int = 0
    private var announcedStationKey: String = ""
    private var resumeOnNetworkAvailable: Boolean = false
    private var networkCallbackRegistered: Boolean = false
    private var isNetworkAvailable: Boolean = true

    private var pendingStation: Station? = null
    private var pendingForceAudioOnly: Boolean? = null
    private var pendingUseBackup: Boolean = false
    private var pendingForceAutoDetect: Boolean = false
    private var pendingForceHttpFallback: Boolean = false
    private var skipMimeHintOnRetry: Boolean = false
    private var triedHttpFallback: Boolean = false
    private var triedFullFallbackFromAudioOnly: Boolean = false
    private var isUsingAudioOnlyVariant: Boolean = false
    private var currentPlayingUrl: String = ""

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            isNetworkAvailable = true
            updateNetworkStatusLabel()
            if (resumeOnNetworkAvailable && autoReconnectEnabled) {
                resumeOnNetworkAvailable = false
                val station = _uiState.value.currentStation ?: return
                scope.launch(Dispatchers.Main.immediate) {
                    _uiState.update {
                        it.copy(
                            status = PlaybackStatus.Buffering,
                            liveAnnouncement = announce("Signal back. Resuming ${station.name}"),
                        )
                    }
                    reconnectAttempts = 0
                    val controller = mediaController
                    if (controller != null) {
                        controller.seekToDefaultPosition()
                        controller.prepare()
                        controller.playWhenReady = true
                    } else {
                        playStation(station, forceAudioOnly = _uiState.value.isAudioOnlyTv)
                    }
                }
            }
        }

        override fun onLost(network: Network) {
            updateNetworkStatusLabel()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            isNetworkAvailable = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            updateNetworkStatusLabel()
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val station = _uiState.value.currentStation
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _uiState.update { it.copy(status = PlaybackStatus.Buffering) }
                }
                Player.STATE_READY -> {
                    reconnectAttempts = 0
                    resumeOnNetworkAvailable = false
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
            val explicitPause = !isPlaying && station != null &&
                newStatus is PlaybackStatus.Paused &&
                mediaController?.playWhenReady == false
            if (explicitPause) {
                announcedStationKey = ""
                resumeOnNetworkAvailable = false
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
            val station = _uiState.value.currentStation ?: return

            // If device is offline, pause retry storms and wait cleanly for signal return
            if (!checkOnlineNow()) {
                resumeOnNetworkAvailable = autoReconnectEnabled
                _uiState.update {
                    it.copy(
                        status = PlaybackStatus.Error(
                            message = "Waiting for network signal. Playback will resume automatically.",
                            hasBackup = !station.backupStreamUrl.isNullOrBlank(),
                        ),
                        liveAnnouncement = announce("Signal lost. Waiting for network."),
                    )
                }
                return
            }

            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                mediaController?.seekToDefaultPosition()
                mediaController?.prepare()
                mediaController?.playWhenReady = true
                return
            }

            // If an HTTPS station fails with an SSL hostname/expiry/trust error, retry once over HTTP
            if (!triedHttpFallback &&
                currentPlayingUrl.startsWith("https://", ignoreCase = true) &&
                isSslError(error)
            ) {
                triedHttpFallback = true
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    _uiState.update { it.copy(status = PlaybackStatus.Buffering) }
                    delay(200L)
                    playStation(
                        station = station,
                        forceAudioOnly = _uiState.value.isAudioOnlyTv,
                        useBackup = _uiState.value.usingBackupStream,
                        forceAutoDetect = skipMimeHintOnRetry,
                        forceHttpFallback = true,
                    )
                }
                return
            }

            // If forced HLS/MIME hint failed parsing, retry once using auto-detection
            if (!skipMimeHintOnRetry &&
                (error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED)
            ) {
                skipMimeHintOnRetry = true
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    _uiState.update { it.copy(status = PlaybackStatus.Buffering) }
                    delay(200L)
                    playStation(
                        station = station,
                        forceAudioOnly = _uiState.value.isAudioOnlyTv,
                        useBackup = _uiState.value.usingBackupStream,
                        forceAutoDetect = true,
                        forceHttpFallback = triedHttpFallback,
                    )
                }
                return
            }

            // If a lightweight tracks-a1 audio-only variant failed, fall back to full muxed streamUrl
            if (isUsingAudioOnlyVariant && !triedFullFallbackFromAudioOnly) {
                triedFullFallbackFromAudioOnly = true
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    _uiState.update { it.copy(status = PlaybackStatus.Buffering) }
                    delay(250L)
                    playStation(
                        station = station,
                        forceAudioOnly = _uiState.value.isAudioOnlyTv,
                        useBackup = false,
                        forceHttpFallback = triedHttpFallback,
                        skipAudioOnlyVariant = true,
                    )
                }
                return
            }

            val hasBackup = station.backupStreamUrl.isNotBlank() &&
                !_uiState.value.usingBackupStream &&
                !isUsingAudioOnlyVariant
            if (hasBackup) {
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    _uiState.update {
                        it.copy(
                            status = PlaybackStatus.Buffering,
                            liveAnnouncement = announce("Switching ${station.name} to backup stream"),
                        )
                    }
                    delay(300L)
                    playStation(station, forceAudioOnly = _uiState.value.isAudioOnlyTv, useBackup = true)
                }
                return
            }

            val maxRetries = if (weakNetworkMode) 4 else 3
            val isNetworkError = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            if (autoReconnectEnabled && isNetworkError && reconnectAttempts < maxRetries) {
                reconnectAttempts++
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    _uiState.update { it.copy(status = PlaybackStatus.Buffering) }
                    val backoffMs = (1_500L * reconnectAttempts).coerceAtMost(6_000L)
                    delay(backoffMs)
                    mediaController?.seekToDefaultPosition()
                    mediaController?.prepare()
                    mediaController?.playWhenReady = true
                }
                return
            }

            resumeOnNetworkAvailable = autoReconnectEnabled && isNetworkError
            val friendlyMessage = if (isNetworkError) {
                "Weak signal interrupted stream (${error.errorCodeName}). Tap retry or wait for stronger signal."
            } else {
                "Stream unavailable or link changed (${error.errorCodeName}). Try backup or update URL."
            }
            _uiState.update {
                it.copy(
                    status = PlaybackStatus.Error(
                        message = friendlyMessage,
                        hasBackup = station.backupStreamUrl.isNotBlank(),
                    ),
                    liveAnnouncement = announce("Stream interrupted for ${station.name}"),
                )
            }
        }
    }

    fun connect() {
        registerNetworkCallbackIfNeeded()
        updateNetworkStatusLabel()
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
                            val autoDetect = pendingForceAutoDetect
                            val httpFallback = pendingForceHttpFallback
                            pendingStation = null
                            pendingForceAudioOnly = null
                            pendingUseBackup = false
                            pendingForceAutoDetect = false
                            pendingForceHttpFallback = false
                            playStation(
                                station = st,
                                forceAudioOnly = audioOnly,
                                useBackup = backup,
                                forceAutoDetect = autoDetect,
                                forceHttpFallback = httpFallback,
                            )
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
        weakNetworkMode: Boolean,
        autoReconnect: Boolean,
        voiceAnnouncements: Boolean,
    ) {
        val streamConstraintsChanged = this.dataSaverEnabled != dataSaverEnabled ||
            this.weakNetworkMode != weakNetworkMode
        this.audioOnlyTvDefault = audioOnlyTvDefault
        this.dataSaverEnabled = dataSaverEnabled
        this.weakNetworkMode = weakNetworkMode
        this.autoReconnectEnabled = autoReconnect
        this.voiceAnnouncementsEnabled = voiceAnnouncements
        if (streamConstraintsChanged) {
            pushStreamMode()
        }
    }

    fun playStation(
        station: Station,
        forceAudioOnly: Boolean? = null,
        useBackup: Boolean = false,
        forceAutoDetect: Boolean = false,
        forceHttpFallback: Boolean = false,
        skipAudioOnlyVariant: Boolean = false,
    ) {
        reconnectJob?.cancel()
        resumeOnNetworkAvailable = false
        skipMimeHintOnRetry = forceAutoDetect
        triedHttpFallback = forceHttpFallback
        if (!useBackup && !forceAutoDetect && !forceHttpFallback && !skipAudioOnlyVariant) {
            reconnectAttempts = 0
            triedFullFallbackFromAudioOnly = false
        }
        announcedStationKey = ""

        val effectiveAudioOnly = forceAudioOnly ?: when (station.type) {
            StationType.TV -> audioOnlyTvDefault
            StationType.RADIO -> true
        }

        val hasAudioOnlyVariant = station.type == StationType.TV &&
            station.backupStreamUrl.contains("tracks-a1/", ignoreCase = true)

        val rawUrl = when {
            useBackup && station.backupStreamUrl.isNotBlank() -> {
                isUsingAudioOnlyVariant = false
                station.backupStreamUrl
            }
            effectiveAudioOnly && hasAudioOnlyVariant && !skipAudioOnlyVariant -> {
                isUsingAudioOnlyVariant = true
                station.backupStreamUrl
            }
            else -> {
                isUsingAudioOnlyVariant = false
                station.streamUrl
            }
        }
        val url = if (forceHttpFallback && rawUrl.startsWith("https://", ignoreCase = true)) {
            "http://" + rawUrl.removePrefix("https://")
        } else {
            rawUrl
        }
        currentPlayingUrl = url

        val silentRetry = forceAutoDetect || forceHttpFallback || skipAudioOnlyVariant
        _uiState.update {
            it.copy(
                currentStation = station,
                status = PlaybackStatus.Buffering,
                isAudioOnlyTv = effectiveAudioOnly,
                usingBackupStream = useBackup,
                liveAnnouncement = if (silentRetry) "" else announce("Starting ${station.name}"),
            )
        }

        val controller = mediaController
        if (controller == null) {
            pendingStation = station
            pendingForceAudioOnly = effectiveAudioOnly
            pendingUseBackup = useBackup
            pendingForceAutoDetect = forceAutoDetect
            pendingForceHttpFallback = forceHttpFallback
            connect()
            return
        }

        val extras = Bundle().apply {
            putBoolean(ZemaPlaybackService.KEY_AUDIO_ONLY, effectiveAudioOnly)
            putBoolean(ZemaPlaybackService.KEY_DATA_SAVER, dataSaverEnabled)
            putBoolean(ZemaPlaybackService.KEY_WEAK_NETWORK, weakNetworkMode)
            putBoolean(ZemaPlaybackService.KEY_FORCE_AUTO_DETECT, forceAutoDetect)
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

        val isHls = !forceAutoDetect &&
            url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)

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
            resumeOnNetworkAvailable = false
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
        resumeOnNetworkAvailable = false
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
        val station = _uiState.value.currentStation
        val hasAudioOnlyVariant = station != null &&
            station.type == StationType.TV &&
            station.backupStreamUrl.contains("tracks-a1/", ignoreCase = true)
        _uiState.update {
            it.copy(
                isAudioOnlyTv = enabled,
                liveAnnouncement = announce(
                    if (enabled) "Audio-only mode on." else "Video mode on.",
                ),
            )
        }
        if (station != null && hasAudioOnlyVariant) {
            playStation(station = station, forceAudioOnly = enabled)
        } else {
            pushStreamMode(overrideAudioOnly = enabled)
        }
    }

    private fun isSslError(error: Throwable): Boolean {
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth < 10) {
            if (cause is SSLException || cause is CertPathValidatorException) {
                return true
            }
            cause = cause.cause
            depth++
        }
        return false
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
            resumeOnNetworkAvailable = false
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
            putBoolean(ZemaPlaybackService.KEY_WEAK_NETWORK, weakNetworkMode)
        }
        controller.sendCustomCommand(
            SessionCommand(ZemaPlaybackService.CMD_SET_STREAM_MODE, Bundle.EMPTY),
            args,
        )
    }

    private fun registerNetworkCallbackIfNeeded() {
        if (networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun checkOnlineNow(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun updateNetworkStatusLabel() {
        val cm = connectivityManager
        val label = if (cm == null) {
            "Online"
        } else {
            val active = cm.activeNetwork
            val caps = active?.let { cm.getNetworkCapabilities(it) }
            when {
                caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> {
                    isNetworkAvailable = false
                    "Offline • Waiting for signal"
                }
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                    isNetworkAvailable = true
                    "Online • Wi-Fi"
                }
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                    isNetworkAvailable = true
                    "Online • Mobile Data"
                }
                else -> {
                    isNetworkAvailable = true
                    "Online"
                }
            }
        }
        _uiState.update { it.copy(networkStatusLabel = label) }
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
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        _playerFlow.value = null
    }
}
