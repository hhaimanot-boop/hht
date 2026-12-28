package com.example.model

data class AppSettings(
    val audioOnlyTvDefault: Boolean = true,
    val dataSaverEnabled: Boolean = true,
    val weakNetworkMode: Boolean = true,
    val pureOledBlack: Boolean = true,
    val highContrastLight: Boolean = false,
    val bilingualLabels: Boolean = true,
    val largeTouchControls: Boolean = false,
    val autoReconnect: Boolean = true,
    val voiceAnnouncements: Boolean = true,
    val defaultSleepMinutes: Int = 0,
    val lastStationId: String = "",
)

enum class SleepTimerOption(val minutes: Int, val label: String) {
    OFF(0, "Off"),
    MIN_15(15, "15 min"),
    MIN_30(30, "30 min"),
    MIN_45(45, "45 min"),
    MIN_60(60, "60 min"),
    MIN_90(90, "90 min"),
}
