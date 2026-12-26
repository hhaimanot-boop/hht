package com.example.data

import com.example.model.Station
import com.example.model.StationCategory
import com.example.model.StationRegion
import com.example.model.StationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.security.MessageDigest
import java.util.Locale

/**
 * Fetches live verified radio stations from Radio Browser API (Ethiopia & Amharic)
 * and live TV stations from the public IPTV-org Ethiopia playlist (et.m3u).
 */
class RemoteDirectoryFetcher(
    private val httpClient: OkHttpClient,
) {
    suspend fun fetchAll(): List<Station> = withContext(Dispatchers.IO) {
        val results = LinkedHashMap<String, Station>()

        // 1. Radio Browser: Ethiopia (ET)
        fetchRadioBrowser("https://de1.api.radio-browser.info/json/stations/bycountrycodeexact/ET?limit=60&order=votes&reverse=true&hidebroken=true")
            .forEach { results[it.streamUrl.lowercase(Locale.ROOT)] = it }

        // 2. Radio Browser: Amharic language worldwide (diaspora + domestic)
        fetchRadioBrowser("https://de1.api.radio-browser.info/json/stations/bylanguage/amharic?limit=60&order=votes&reverse=true&hidebroken=true")
            .forEach { results.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }

        // 3. IPTV-org Ethiopia TV M3U playlist
        fetchIptvOrgM3u("https://iptv-org.github.io/iptv/countries/et.m3u")
            .forEach { results.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }

        results.values.toList()
    }

    private fun fetchRadioBrowser(url: String): List<Station> {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ZemaLiveAndroid/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                val array = JSONArray(body)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val streamUrl = obj.optString("url_resolved")
                            .ifBlank { obj.optString("url") }
                            .trim()
                        if (!isSupportedUrl(streamUrl)) continue

                        val name = obj.optString("name").trim()
                        if (name.isBlank()) continue

                        val lastCheckOk = obj.optInt("lastcheckok", 1)
                        if (lastCheckOk == 0) continue

                        val countryCode = obj.optString("countrycode", "")
                        val tags = obj.optString("tags", "").lowercase(Locale.ROOT)
                        val languageRaw = obj.optString("language", "amharic")
                        val bitrate = obj.optInt("bitrate", 64).coerceAtLeast(32)
                        val uuid = obj.optString("stationuuid").ifBlank { hashId(streamUrl) }
                        val isEthio = countryCode.equals("ET", ignoreCase = true) ||
                            languageRaw.contains("amhar", ignoreCase = true) ||
                            name.contains("ethio", ignoreCase = true) ||
                            name.contains("amhar", ignoreCase = true)

                        val category = when {
                            tags.contains("news") || tags.contains("talk") -> StationCategory.NEWS
                            tags.contains("music") || tags.contains("jazz") -> StationCategory.MUSIC
                            tags.contains("relig") || tags.contains("gospel") || tags.contains("ortho") || tags.contains("quran") -> StationCategory.RELIGIOUS
                            tags.contains("cultur") -> StationCategory.CULTURE
                            else -> StationCategory.GENERAL
                        }

                        val language = languageRaw
                            .split(",")
                            .firstOrNull { it.isNotBlank() }
                            ?.replaceFirstChar { it.titlecase(Locale.ROOT) }
                            ?: "Amharic"

                        add(
                            Station(
                                id = "rb_$uuid",
                                name = name.take(60),
                                frequencyOrTag = "${bitrate} kbps • ${obj.optString("codec", "MP3").uppercase(Locale.ROOT)}",
                                streamUrl = streamUrl,
                                type = StationType.RADIO,
                                region = if (isEthio) StationRegion.ETHIOPIA else StationRegion.INTERNATIONAL,
                                category = category,
                                language = language,
                                bitrateKbps = bitrate,
                                country = obj.optString("country").ifBlank { if (isEthio) "Ethiopia" else "International" },
                                city = obj.optString("state", ""),
                                description = "Live stream via Radio Browser directory.",
                                isCustom = false,
                                isVerified = false,
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchIptvOrgM3u(url: String): List<Station> {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ZemaLiveAndroid/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string().orEmpty()
                parseM3u(text)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseM3u(content: String): List<Station> {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val stations = mutableListOf<Station>()
        var pendingName: String? = null
        var pendingGroup = ""

        for (line in lines) {
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val commaIdx = line.lastIndexOf(',')
                pendingName = if (commaIdx >= 0 && commaIdx + 1 < line.length) {
                    line.substring(commaIdx + 1).trim()
                        .replace(Regex("\\s*\\(\\d+p\\)"), "")
                        .replace("[Not 24/7]", "")
                        .trim()
                } else {
                    null
                }
                val groupMatch = Regex("group-title=\"([^\"]*)\"").find(line)
                pendingGroup = groupMatch?.groupValues?.getOrNull(1).orEmpty().lowercase(Locale.ROOT)
            } else if (!line.startsWith("#") && pendingName != null) {
                if (isSupportedUrl(line)) {
                    val category = when {
                        pendingGroup.contains("news") -> StationCategory.NEWS
                        pendingGroup.contains("music") -> StationCategory.MUSIC
                        pendingGroup.contains("educat") -> StationCategory.EDUCATION
                        pendingGroup.contains("relig") -> StationCategory.RELIGIOUS
                        else -> StationCategory.GENERAL
                    }
                    stations += Station(
                        id = "tv_${hashId(line)}",
                        name = pendingName.take(56),
                        frequencyOrTag = "Live TV • Audio Ready",
                        streamUrl = line,
                        type = StationType.TV,
                        region = StationRegion.ETHIOPIA,
                        category = category,
                        language = "Amharic / Ethiopian",
                        bitrateKbps = 96,
                        country = "Ethiopia",
                        description = "Ethiopian TV broadcast. Plays in Audio-Only battery-saver mode by default.",
                        isCustom = false,
                        isVerified = false,
                    )
                }
                pendingName = null
                pendingGroup = ""
            }
        }
        return stations
    }

    private fun isSupportedUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        return !lower.endsWith(".pls") && !lower.endsWith(".asx") && !lower.endsWith(".wma")
    }

    private fun hashId(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.take(6).joinToString("") { "%02x".format(it) }
    }
}
