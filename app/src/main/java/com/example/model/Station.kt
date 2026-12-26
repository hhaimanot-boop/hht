package com.example.model

enum class StationType {
    RADIO,
    TV,
}

enum class StationRegion {
    ETHIOPIA,
    INTERNATIONAL,
}

enum class StationCategory {
    NEWS,
    GENERAL,
    MUSIC,
    CULTURE,
    EDUCATION,
    RELIGIOUS,
}

data class Station(
    val id: String,
    val name: String,
    val nameAmharic: String = "",
    val frequencyOrTag: String = "",
    val streamUrl: String,
    val backupStreamUrl: String = "",
    val type: StationType,
    val region: StationRegion,
    val category: StationCategory = StationCategory.GENERAL,
    val language: String = "Amharic",
    val bitrateKbps: Int = 64,
    val country: String = "Ethiopia",
    val city: String = "",
    val description: String = "",
    val isCustom: Boolean = false,
    val isVerified: Boolean = true,
    val isFavorite: Boolean = false,
) {
    fun displayName(bilingual: Boolean): String =
        if (bilingual && nameAmharic.isNotBlank()) "$name • $nameAmharic" else name

    fun spokenSummary(
        isPlaying: Boolean,
        audioOnlyActive: Boolean,
        bilingual: Boolean,
    ): String {
        val parts = mutableListOf<String>()
        parts += if (bilingual && nameAmharic.isNotBlank()) "$name, $nameAmharic" else name
        if (frequencyOrTag.isNotBlank()) parts += frequencyOrTag
        parts += language
        parts += if (type == StationType.TV) {
            if (audioOnlyActive) "TV Station, Audio Only mode" else "TV Station"
        } else {
            "FM Radio"
        }
        if (bitrateKbps > 0) parts += "$bitrateKbps kilobits per second"
        if (isFavorite) parts += "Saved in favorites"
        if (isPlaying) parts += "Currently playing"
        return parts.joinToString(", ")
    }

    val isHlsStream: Boolean
        get() = streamUrl.contains(".m3u8", ignoreCase = true) ||
            streamUrl.contains("playlist", ignoreCase = true) && type == StationType.TV
}

enum class StationFilter(val label: String) {
    ALL("All"),
    ETHIOPIAN("Ethiopian"),
    AMHARIC("Amharic"),
    WORLD("World"),
    NEWS("News"),
    MUSIC("Music & Culture"),
}
