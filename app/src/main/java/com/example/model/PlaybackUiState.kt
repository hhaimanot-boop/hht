package com.example.model

sealed interface PlaybackStatus {
    data object Idle : PlaybackStatus
    data object Buffering : PlaybackStatus
    data object Playing : PlaybackStatus
    data object Paused : PlaybackStatus
    data class Error(val message: String, val hasBackup: Boolean = false) : PlaybackStatus
}

data class PlaybackUiState(
    val currentStation: Station? = null,
    val status: PlaybackStatus = PlaybackStatus.Idle,
    val isAudioOnlyTv: Boolean = true,
    val usingBackupStream: Boolean = false,
    val sleepTimerRemainingSec: Int = 0,
    val sessionBytesUsed: Long = 0L,
    val estimatedBytesSaved: Long = 0L,
    val audioOnlySecondsPlayed: Long = 0L,
    val networkStatusLabel: String = "Online",
    val liveAnnouncement: String = "",
) {
    val isPlayingOrBuffering: Boolean
        get() = status is PlaybackStatus.Playing || status is PlaybackStatus.Buffering
}
