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
 * Fast-start background Media3 service:
 * - Starts audio in ~500 ms using compact LoadControl + chunkless HLS preparation
 * - Uses a dedicated streaming OkHttpClient with browser-compatible User-Agent to avoid server throttling/blocks
 * - True Audio-Only TV mode (disables video track download cleanly without stalling audio)
 * - Uses AUDIO_CONTENT_TYPE_MUSIC so TalkBack speech does not stall media startup
 * - Compatible with Android 7.0 (API 24) through Android 16+ across ARM/ARM64/x86
 */
@OptIn(UnstableApi::class)
class ZemaPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var exoPlayer: ExoPlayer? = null

    private var currentAudioOnly: Boolean = true
    private var currentDataSaver: Boolean = true

    override fun onCreate() {
        super.onCreate()
        val app = application as ZemaApplication

        val selector = DefaultTrackSelector(this).apply {
            parameters = buildTrackParameters(audioOnly = currentAudioOnly, dataSaver = currentDataSaver)
        }
        trackSelector = selector

        // Fast-start buffer configuration: audio begins in ~0.5s with quick rebuffer recovery
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 6_000,
                /* maxBufferMs = */ 20_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(0, false)
            .build()

        val dataSourceFactory = OkHttpDataSource.Factory(app.streamHttpClient)
            .setUserAgent(BROWSER_USER_AGENT)
            .setDefaultRequestProperties(
                mapOf(
                    "Accept" to "*/*",
                    "Connection" to "keep-alive",
                ),
            )

        val hlsFactory = HlsMediaSource.Factory(dataSourceFactory)
            .setAllowChunklessPreparation(true)
        val defaultFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)

        val fastMediaSourceFactory = object : MediaSource.Factory {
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
                val mime = mediaItem.localConfiguration?.mimeType
                val isHls = mime.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true) ||
                    uriString.contains(".m3u8", ignoreCase = true)
                return if (isHls) {
                    hlsFactory.createMediaSource(mediaItem)
                } else {
                    defaultFactory.createMediaSource(mediaItem)
                }
            }
        }

        // MUSIC content type avoids AudioFocus speech stalls when TalkBack is active
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(fastMediaSourceFactory)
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

    private fun buildTrackParameters(audioOnly: Boolean, dataSaver: Boolean) =
        (trackSelector?.buildUponParameters()
            ?: DefaultTrackSelector.Parameters.Builder(this))
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            .setAllowAudioMixedMimeTypeAdaptiveness(true)
            .setAllowAudioMixedSampleRateAdaptiveness(true)
            .setAllowMultipleAdaptiveSelections(true)
            .setForceLowestBitrate(false)
            .apply {
                if (!audioOnly && dataSaver) {
                    setMaxVideoSize(640, 360)
                } else {
                    clearVideoSizeConstraints()
                }
                if (dataSaver) {
                    setMaxAudioBitrate(96_000)
                } else {
                    setMaxAudioBitrate(Int.MAX_VALUE)
                }
            }
            .build()

    private fun applyStreamConstraintsIfChanged(audioOnly: Boolean, dataSaver: Boolean) {
        if (currentAudioOnly == audioOnly && currentDataSaver == dataSaver) return
        currentAudioOnly = audioOnly
        currentDataSaver = dataSaver
        trackSelector?.let { selector ->
            selector.parameters = buildTrackParameters(audioOnly, dataSaver)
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
            // Apply audio-only/data-saver mode synchronously BEFORE ExoPlayer starts preparing
            val extras = mediaItems.firstOrNull()?.mediaMetadata?.extras
            if (extras != null && (extras.containsKey(KEY_AUDIO_ONLY) || extras.containsKey(KEY_DATA_SAVER))) {
                applyStreamConstraintsIfChanged(
                    audioOnly = extras.getBoolean(KEY_AUDIO_ONLY, currentAudioOnly),
                    dataSaver = extras.getBoolean(KEY_DATA_SAVER, currentDataSaver),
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
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    }
}
