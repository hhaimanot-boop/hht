package com.example.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.ZemaApplication
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Background Media3 service supporting:
 * - True Audio-Only TV mode (disables C.TRACK_TYPE_VIDEO so video segments are never downloaded)
 * - Data Saver mode (forces lowest bitrate rendition + compact buffer window)
 * - Battery-friendly network WakeMode and automatic headphone unplug pause
 * - Full compatibility from Android 7.0 (API 24) to Android 16+ across ARM/ARM64/x86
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
            parameters = buildTrackParameters(audioOnly = true, dataSaver = true)
        }
        trackSelector = selector

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 28_000,
                /* bufferForPlaybackMs = */ 2_000,
                /* bufferForPlaybackAfterRebufferMs = */ 4_000,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val dataSourceFactory = OkHttpDataSource.Factory(app.okHttpClient)
            .setUserAgent("ZemaLiveAndroid/1.0")

        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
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

    private fun buildTrackParameters(audioOnly: Boolean, dataSaver: Boolean) =
        (trackSelector?.buildUponParameters()
            ?: DefaultTrackSelector.Parameters.Builder(this))
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            .setForceLowestBitrate(dataSaver)
            .apply {
                if (!audioOnly && dataSaver) {
                    // Cap video to compact 360p when user enables Video while Data Saver is ON
                    setMaxVideoSize(640, 360)
                } else {
                    clearVideoSizeConstraints()
                }
            }
            .build()

    private fun applyStreamConstraints() {
        trackSelector?.let { selector ->
            selector.parameters = buildTrackParameters(currentAudioOnly, currentDataSaver)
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

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                CMD_SET_STREAM_MODE -> {
                    currentAudioOnly = args.getBoolean(KEY_AUDIO_ONLY, true)
                    currentDataSaver = args.getBoolean(KEY_DATA_SAVER, true)
                    applyStreamConstraints()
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
    }
}
