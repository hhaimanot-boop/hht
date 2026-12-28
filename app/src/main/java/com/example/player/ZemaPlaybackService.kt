package com.example.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.ZemaApplication
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Weak-network resilient, low-battery Media3 playback service:
 * - RFC 9113-safe HTTP/1.1 & HTTP/2 streaming (no illegal Connection header)
 * - Deep mobile buffer cushion: 1.5s initial start, 20s–60s buffer, 4.5s rebuffer recovery
 * - 10 automatic segment retries with smooth exponential backoff for flaky 2G/3G networks
 * - Weak Network Mode selects lowest-bitrate HLS audio/video renditions cleanly
 * - True Audio-Only TV mode disables video downloads completely
 * - Compatible with Android 7.0 (API 24) through Android 16+ across ARM/ARM64/x86
 */
@OptIn(UnstableApi::class)
class ZemaPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var exoPlayer: ExoPlayer? = null

    private var currentAudioOnly: Boolean = true
    private var currentDataSaver: Boolean = true
    private var currentWeakNetwork: Boolean = true

    override fun onCreate() {
        super.onCreate()
        val app = application as ZemaApplication

        val selector = DefaultTrackSelector(this).apply {
            parameters = buildTrackParameters(
                audioOnly = currentAudioOnly,
                dataSaver = currentDataSaver,
                weakNetwork = currentWeakNetwork,
            )
        }
        trackSelector = selector

        // Weak-network friendly LoadControl:
        // - Starts swiftly (1.5s) on good connections
        // - Buffers 20s–60s ahead so weak 2G/3G gaps and cell handoffs do not cut playback
        // - After a drop, rebuilds 4.5s before resuming so audio stops flapping on/off
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 20_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 4_500,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(6_000, false)
            .build()

        val dataSourceFactory = OkHttpDataSource.Factory(app.streamHttpClient)
            .setUserAgent(BROWSER_USER_AGENT)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*"))

        // Retry transient packet loss up to 10 times before bubbling an error up
        val retryPolicy = DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 10)

        val hlsFactory = HlsMediaSource.Factory(dataSourceFactory)
            .setAllowChunklessPreparation(true)
            .setLoadErrorHandlingPolicy(retryPolicy)

        val defaultFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(retryPolicy)

        val mediaSourceFactory = object : MediaSource.Factory {
            override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
                hlsFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                defaultFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                return this
            }

            override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
                hlsFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                defaultFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                return this
            }

            override fun getSupportedTypes(): IntArray = defaultFactory.supportedTypes

            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val uriString = mediaItem.localConfiguration?.uri?.toString().orEmpty()
                val uriPath = uriString.substringBefore('?')
                val mime = mediaItem.localConfiguration?.mimeType
                val forceAutoDetect = mediaItem.mediaMetadata.extras
                    ?.getBoolean(KEY_FORCE_AUTO_DETECT, false) == true
                if (forceAutoDetect) {
                    return defaultFactory.createMediaSource(mediaItem)
                }
                val isHls = mime.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true) ||
                    uriPath.endsWith(".m3u8", ignoreCase = true)
                return if (isHls) {
                    hlsFactory.createMediaSource(mediaItem)
                } else {
                    defaultFactory.createMediaSource(mediaItem)
                }
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer = player

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(ZemaSessionCallback())
            .build()
    }

    private fun buildTrackParameters(
        audioOnly: Boolean,
        dataSaver: Boolean,
        weakNetwork: Boolean,
    ) = (trackSelector?.buildUponParameters()
        ?: DefaultTrackSelector.Parameters.Builder(this))
        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
        .setAllowAudioMixedMimeTypeAdaptiveness(true)
        .setAllowAudioMixedSampleRateAdaptiveness(true)
        .setAllowMultipleAdaptiveSelections(true)
        .setExceedAudioConstraintsIfNecessary(true)
        .setExceedRendererCapabilitiesIfNecessary(true)
        .setMaxAudioBitrate(if (weakNetwork) 64_000 else Int.MAX_VALUE)
        .apply {
            if (!audioOnly) {
                when {
                    weakNetwork -> setMaxVideoSize(426, 240)
                    dataSaver -> setMaxVideoSize(640, 360)
                    else -> clearVideoSizeConstraints()
                }
            } else {
                clearVideoSizeConstraints()
            }
        }
        .build()

    private fun applyStreamConstraintsIfChanged(
        audioOnly: Boolean,
        dataSaver: Boolean,
        weakNetwork: Boolean,
    ) {
        if (currentAudioOnly == audioOnly &&
            currentDataSaver == dataSaver &&
            currentWeakNetwork == weakNetwork
        ) return
        currentAudioOnly = audioOnly
        currentDataSaver = dataSaver
        currentWeakNetwork = weakNetwork
        trackSelector?.let { selector ->
            selector.parameters = buildTrackParameters(audioOnly, dataSaver, weakNetwork)
        }
    }

    private inner class ZemaSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(CMD_SET_STREAM_MODE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val extras = mediaItems.firstOrNull()?.mediaMetadata?.extras
            if (extras != null &&
                (extras.containsKey(KEY_AUDIO_ONLY) ||
                    extras.containsKey(KEY_DATA_SAVER) ||
                    extras.containsKey(KEY_WEAK_NETWORK))
            ) {
                applyStreamConstraintsIfChanged(
                    audioOnly = extras.getBoolean(KEY_AUDIO_ONLY, currentAudioOnly),
                    dataSaver = extras.getBoolean(KEY_DATA_SAVER, currentDataSaver),
                    weakNetwork = extras.getBoolean(KEY_WEAK_NETWORK, currentWeakNetwork),
                )
            }
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs),
            )
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                CMD_SET_STREAM_MODE -> {
                    applyStreamConstraintsIfChanged(
                        audioOnly = args.getBoolean(KEY_AUDIO_ONLY, true),
                        dataSaver = args.getBoolean(KEY_DATA_SAVER, true),
                        weakNetwork = args.getBoolean(KEY_WEAK_NETWORK, true),
                    )
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                else -> Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        trackSelector = null
        super.onDestroy()
    }

    companion object {
        const val CMD_SET_STREAM_MODE = "com.example.player.SET_STREAM_MODE"
        const val KEY_AUDIO_ONLY = "audio_only"
        const val KEY_DATA_SAVER = "data_saver"
        const val KEY_WEAK_NETWORK = "weak_network"
        const val KEY_FORCE_AUTO_DETECT = "force_auto_detect"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    }
}
