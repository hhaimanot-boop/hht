package com.example.data

import com.example.model.Station
import com.example.model.StationCategory
import com.example.model.StationRegion
import com.example.model.StationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.cert.CertPathValidatorException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class DirectoryFetchResult(
    val stations: List<Station>,
    val deadUrlKeys: Set<String>,
)

private enum class ProbeOutcome {
    LIVE,
    PERMANENT_DEAD,
    TRANSIENT_FAIL,
}

/**
 * Fetches live verified radio stations from Radio Browser API (with mirror failover)
 * and live TV stations from public IPTV-org playlists (Ethiopia, Amharic, and major world news)
 * in parallel so rotated broadcast links stay fresh automatically.
 */
class RemoteDirectoryFetcher(
    private val httpClient: OkHttpClient,
) {
    private val probeClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(7, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
    private val radioBrowserMirrors = listOf(
        "https://de1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
        "https://fr1.api.radio-browser.info",
    )

    private val majorWorldNewsKeywords = listOf(
        "al jazeera",
        "aljazeera",
        "bbc",
        "france 24",
        "france24",
        "dw ",
        "deutsche welle",
        "africanews",
        "africa news",
        "voa",
        "voice of america",
        "trt world",
        "sky news",
        "euronews",
        "cgtn",
        "nhk world",
        "cna",
        "cbc news",
        "abc news",
        "arise news",
        "sabc news",
        "channels tv",
    )

    suspend fun fetchAll(
        blockedUrlKeys: Set<String> = emptySet(),
    ): DirectoryFetchResult = withContext(Dispatchers.IO) {
        val results = LinkedHashMap<String, Station>()
        val discoveredDeadKeys = LinkedHashSet<String>()

        supervisorScope {
            val ethioRadioDeferred = async {
                fetchFromFirstWorkingMirror(
                    path = "/json/stations/bycountrycodeexact/ET?limit=60&order=votes&reverse=true&hidebroken=true",
                    blockedUrlKeys = blockedUrlKeys,
                )
            }
            val amharicRadioDeferred = async {
                fetchFromFirstWorkingMirror(
                    path = "/json/stations/bylanguage/amharic?limit=60&order=votes&reverse=true&hidebroken=true",
                    blockedUrlKeys = blockedUrlKeys,
                )
            }
            val ethioTvDeferred = async {
                fetchIptvOrgM3u(
                    url = "https://iptv-org.github.io/iptv/countries/et.m3u",
                    defaultRegion = StationRegion.ETHIOPIA,
                    defaultLanguage = "Amharic / Ethiopian",
                    defaultCountry = "Ethiopia",
                    worldNewsFilterOnly = false,
                    blockedUrlKeys = blockedUrlKeys,
                )
            }
            val amharicTvDeferred = async {
                fetchIptvOrgM3u(
                    url = "https://iptv-org.github.io/iptv/languages/amh.m3u",
                    defaultRegion = StationRegion.ETHIOPIA,
                    defaultLanguage = "Amharic",
                    defaultCountry = "Ethiopia",
                    worldNewsFilterOnly = false,
                    blockedUrlKeys = blockedUrlKeys,
                )
            }
            val worldNewsTvDeferred = async {
                fetchIptvOrgM3u(
                    url = "https://iptv-org.github.io/iptv/categories/news.m3u",
                    defaultRegion = StationRegion.INTERNATIONAL,
                    defaultLanguage = "English / World",
                    defaultCountry = "International",
                    worldNewsFilterOnly = true,
                    blockedUrlKeys = blockedUrlKeys,
                )
            }

            val rawRadios = LinkedHashMap<String, Station>()
            ethioRadioDeferred.await().forEach { rawRadios.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }
            amharicRadioDeferred.await().forEach { rawRadios.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }

            val rawTvs = LinkedHashMap<String, Station>()
            ethioTvDeferred.await().forEach { rawTvs.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }
            amharicTvDeferred.await().forEach { rawTvs.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }
            worldNewsTvDeferred.await().forEach { rawTvs.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }

            val radioChecked = filterLiveStations(rawRadios.values.toList())
            val tvChecked = filterLiveStations(rawTvs.values.toList())

            discoveredDeadKeys.addAll(radioChecked.deadUrlKeys)
            discoveredDeadKeys.addAll(tvChecked.deadUrlKeys)

            radioChecked.stations.forEach { results.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }
            tvChecked.stations.forEach { results.putIfAbsent(it.streamUrl.lowercase(Locale.ROOT), it) }
        }

        DirectoryFetchResult(
            stations = results.values.toList(),
            deadUrlKeys = discoveredDeadKeys,
        )
    }

    private suspend fun filterLiveStations(candidates: List<Station>): DirectoryFetchResult {
        if (candidates.isEmpty()) return DirectoryFetchResult(emptyList(), emptySet())
        val semaphore = Semaphore(6)
        val outcomes = supervisorScope {
            candidates.map { station ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        station to probeStream(station.streamUrl)
                    }
                }
            }.awaitAll()
        }
        val live = outcomes.filter { it.second == ProbeOutcome.LIVE }.map { it.first }
        val permanentDeadKeys = outcomes
            .filter { it.second == ProbeOutcome.PERMANENT_DEAD }
            .map { SettingsRepository.normalizeBlockKey(it.first.streamUrl) }
            .filter { it.isNotBlank() }
            .toSet()

        // If every probe suffered a transient timeout (e.g., weak 2G signal during sync),
        // keep non-permanently-dead candidates so the user isn't left with an empty list.
        val kept = live.ifEmpty {
            outcomes.filter { it.second != ProbeOutcome.PERMANENT_DEAD }.map { it.first }
        }
        return DirectoryFetchResult(
            stations = kept,
            deadUrlKeys = permanentDeadKeys,
        )
    }

    private fun probeStream(url: String): ProbeOutcome {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .header("Accept", "*/*")
                .header("Range", "bytes=0-63")
                .build()
            probeClient.newCall(request).execute().use { response ->
                val code = response.code
                if (code == 403 || code == 404 || code == 410 || code == 451) {
                    return ProbeOutcome.PERMANENT_DEAD
                }
                if (!response.isSuccessful) {
                    return ProbeOutcome.TRANSIENT_FAIL
                }
                val ct = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                // Reject HTML error/captive-portal pages pretending to be 200 OK
                if (ct.contains("text/html") || ct.contains("application/json")) {
                    return ProbeOutcome.PERMANENT_DEAD
                }
                val isMediaType = ct.isBlank() ||
                    ct.contains("audio") ||
                    ct.contains("video") ||
                    ct.contains("mpeg") ||
                    ct.contains("aac") ||
                    ct.contains("ogg") ||
                    ct.contains("flac") ||
                    ct.contains("octet-stream") ||
                    ct.contains("mpegurl") ||
                    ct.contains("text/plain")
                if (!isMediaType) return ProbeOutcome.PERMANENT_DEAD
                val source = response.body?.source() ?: return ProbeOutcome.TRANSIENT_FAIL
                if (source.request(1)) ProbeOutcome.LIVE else ProbeOutcome.TRANSIENT_FAIL
            }
        } catch (e: UnknownHostException) {
            ProbeOutcome.PERMANENT_DEAD
        } catch (e: SSLException) {
            ProbeOutcome.PERMANENT_DEAD
        } catch (e: CertPathValidatorException) {
            ProbeOutcome.PERMANENT_DEAD
        } catch (_: Exception) {
            ProbeOutcome.TRANSIENT_FAIL
        }
    }

    private fun fetchFromFirstWorkingMirror(
        path: String,
        blockedUrlKeys: Set<String>,
    ): List<Station> {
        for (mirror in radioBrowserMirrors) {
            val stations = fetchRadioBrowser("$mirror$path", blockedUrlKeys)
            if (stations.isNotEmpty()) return stations
        }
        return emptyList()
    }

    private fun fetchRadioBrowser(
        url: String,
        blockedUrlKeys: Set<String>,
    ): List<Station> {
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
                        val rawUrl = obj.optString("url_resolved")
                            .ifBlank { obj.optString("url") }
                            .trim()
                        val streamUrl = normalizeStreamUrl(rawUrl)
                        if (!isSupportedStreamUrl(streamUrl, blockedUrlKeys)) continue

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
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchIptvOrgM3u(
        url: String,
        defaultRegion: StationRegion,
        defaultLanguage: String,
        defaultCountry: String,
        worldNewsFilterOnly: Boolean,
        blockedUrlKeys: Set<String>,
    ): List<Station> {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ZemaLiveAndroid/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string().orEmpty()
                parseM3u(
                    content = text,
                    defaultRegion = defaultRegion,
                    defaultLanguage = defaultLanguage,
                    defaultCountry = defaultCountry,
                    worldNewsFilterOnly = worldNewsFilterOnly,
                    blockedUrlKeys = blockedUrlKeys,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun parseM3u(
        content: String,
        defaultRegion: StationRegion,
        defaultLanguage: String,
        defaultCountry: String,
        worldNewsFilterOnly: Boolean,
        blockedUrlKeys: Set<String>,
    ): List<Station> {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val stations = mutableListOf<Station>()
        var pendingRawName: String? = null
        var pendingGroup = ""
        val seenNames = HashSet<String>()

        for (line in lines) {
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val commaIdx = line.lastIndexOf(',')
                pendingRawName = if (commaIdx >= 0 && commaIdx + 1 < line.length) {
                    line.substring(commaIdx + 1).trim()
                } else {
                    null
                }
                val groupMatch = Regex("group-title=\"([^\"]*)\"").find(line)
                pendingGroup = groupMatch?.groupValues?.getOrNull(1).orEmpty().lowercase(Locale.ROOT)
            } else if (!line.startsWith("#") && pendingRawName != null) {
                val rawName = pendingRawName
                val isGeoBlocked = rawName.contains("[Geo-blocked]", ignoreCase = true)
                val cleanName = rawName
                    .replace(Regex("\\s*\\(\\d+p\\)"), "")
                    .replace("[Not 24/7]", "")
                    .replace("[Geo-blocked]", "")
                    .trim()
                val lowerName = cleanName.lowercase(Locale.ROOT)

                val matchesWorldFilter = !worldNewsFilterOnly ||
                    majorWorldNewsKeywords.any { lowerName.contains(it) }

                val normalizedUrl = normalizeStreamUrl(line)
                if (!isGeoBlocked &&
                    matchesWorldFilter &&
                    isSupportedStreamUrl(normalizedUrl, blockedUrlKeys) &&
                    cleanName.isNotBlank() &&
                    seenNames.add(lowerName)
                ) {
                    val category = when {
                        pendingGroup.contains("news") || worldNewsFilterOnly -> StationCategory.NEWS
                        pendingGroup.contains("music") -> StationCategory.MUSIC
                        pendingGroup.contains("educat") -> StationCategory.EDUCATION
                        pendingGroup.contains("relig") -> StationCategory.RELIGIOUS
                        else -> StationCategory.GENERAL
                    }
                    stations += Station(
                        id = "tv_${hashId(normalizedUrl)}",
                        name = cleanName.take(56),
                        frequencyOrTag = "Live TV • Audio Ready",
                        streamUrl = normalizedUrl,
                        backupStreamUrl = deriveAudioOnlyBackupUrl(normalizedUrl),
                        type = StationType.TV,
                        region = defaultRegion,
                        category = category,
                        language = defaultLanguage,
                        bitrateKbps = 96,
                        country = defaultCountry,
                        description = "Live TV broadcast. Plays in Audio-Only battery-saver mode by default.",
                        isCustom = false,
                        isVerified = false,
                    )
                }
                pendingRawName = null
                pendingGroup = ""
            }
        }
        return stations.take(if (worldNewsFilterOnly) 30 else 80)
    }

    private fun normalizeStreamUrl(url: String): String {
        val trimmed = url.trim()
        // stream.cisk.tech serves an SSL cert for str.cantechhub.com, breaking strict HTTPS; HTTP works cleanly.
        if (trimmed.startsWith("https://stream.cisk.tech/", ignoreCase = true)) {
            return "http://" + trimmed.removePrefix("https://")
        }
        // Normalize dynamic Zeno node URLs carrying short-lived JWT ?zt= / ?zs= tokens to stable redirect endpoint
        val zenoMatch = Regex("^https?://(?:stream|node)(?:-\\d+)?\\.zeno(?:live)?\\.(?:fm|com)/([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (zenoMatch != null) {
            val mountId = zenoMatch.groupValues[1]
            return "https://stream.zeno.fm/$mountId"
        }
        return trimmed
    }

    private fun deriveAudioOnlyBackupUrl(url: String): String {
        val lower = url.lowercase(Locale.ROOT)
        return when {
            lower.contains("rpn.bozztv.com/ebstv/") && lower.endsWith("/index.m3u8") ->
                url.substringBeforeLast('/') + "/tracks-a1/mono.ts.m3u8"
            lower.contains("stream.cisk.tech/") && lower.endsWith("/index.m3u8") ->
                url.substringBeforeLast('/') + "/tracks-a1/mono.m3u8"
            else -> ""
        }
    }

    private fun isSupportedStreamUrl(url: String, blockedUrlKeys: Set<String>): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        if (STATIC_DEAD_URL_MARKERS.any { lower.contains(it) }) return false
        val normalizedKey = SettingsRepository.normalizeBlockKey(url)
        if (blockedUrlKeys.contains(normalizedKey)) return false
        val pathOnly = lower.substringBefore('?')
        return !pathOnly.endsWith(".pls") &&
            !pathOnly.endsWith(".m3u") &&
            !pathOnly.endsWith(".asx") &&
            !pathOnly.endsWith(".wma") &&
            !pathOnly.endsWith(".wax")
    }

    private fun hashId(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.take(6).joinToString("") { "%02x".format(it) }
    }

    companion object {
        // Built-in blacklist of verified dead, expired-SSL, or permanently blocked TV & radio endpoints
        private val STATIC_DEAD_URL_MARKERS = listOf(
            "rrsatrtmp.tulix.tv/addis1/",
            "g4wlkqp8l23a-hls-live.5centscdn.com/merejatv/",
            "rumble.com/live-hls-dvr/",
            "serverkw.quran-uni.com:8148",
            "zeno.fm/y1132e35408uv",
            "zeno.fm/9e9r39y0k18uv",
            "zeno.fm/e2q5m448y4zuv",
            "zeno.fm/522p60m1s8quv",
            "uvotv-aniview.global.ssl.fastly.net/hls/live/2120684/france24english/",
            "as-hls-ww-live.akamaized.net/pool_904/live/ww/bbc_world_service/",
            "voa-lh.akamaihd.net/",
        )
    }
}
