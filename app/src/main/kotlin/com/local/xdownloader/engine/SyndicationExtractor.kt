package com.local.xdownloader.engine

import com.local.xdownloader.model.DownloadProgress
import com.local.xdownloader.model.EngineSource
import com.local.xdownloader.model.SavedFileResult
import com.local.xdownloader.model.TweetMediaResult
import com.local.xdownloader.model.TweetVideoItem
import com.local.xdownloader.model.VideoVariant
import com.local.xdownloader.security.HardenedHttpClient
import com.local.xdownloader.security.UrlSecurity
import com.local.xdownloader.storage.MediaStoreSaver
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.math.PI
import kotlin.math.floor

/**
 * Zero-auth, zero-cookie direct extractor using X's public syndication CDN endpoint.
 * All requests go strictly through HardenedHttpClient (HTTPS + *.twimg.com allowlist).
 */
object SyndicationExtractor {

    private const val BASE36_CHARS = "0123456789abcdefghijklmnopqrstuvwxyz"
    private val VID_RES_REGEX = Regex("""/vid/(?:avc1/)?(\d+)x(\d+)/""")

    /**
     * Implements the exact react-tweet syndication token algorithm:
     * ((Number(id) / 1e15) * Math.PI).toString(36).replace(/(0+|\.)/g, '')
     */
    fun computeSyndicationToken(tweetId: String): String {
        val numericId = tweetId.toDoubleOrNull() ?: return "0"
        val scaled = (numericId / 1e15) * PI
        return doubleToBase36(scaled, precision = 11).replace(Regex("(0+|\\.)"), "")
    }

    internal fun doubleToBase36(value: Double, precision: Int = 11): String {
        if (!value.isFinite() || value <= 0.0) return "0"

        val intPart = floor(value).toLong()
        var fracPart = value - intPart

        val intStr = if (intPart == 0L) {
            "0"
        } else {
            var temp = intPart
            val sb = StringBuilder()
            while (temp > 0L) {
                sb.append(BASE36_CHARS[(temp % 36L).toInt()])
                temp /= 36L
            }
            sb.reverse().toString()
        }

        val fracSb = StringBuilder()
        repeat(precision) {
            fracPart *= 36.0
            val digit = floor(fracPart).toInt().coerceIn(0, 35)
            fracSb.append(BASE36_CHARS[digit])
            fracPart -= digit
        }

        val trimmedFrac = fracSb.toString().trimEnd('0')
        return if (trimmedFrac.isEmpty()) intStr else "$intStr.$trimmedFrac"
    }

    /**
     * Fetches and parses tweet media metadata from cdn.syndication.twimg.com.
     * Returns null when the tweet has no videos or the endpoint refuses the request
     * (so HybridDownloadManager can seamlessly fall back to local yt-dlp).
     */
    fun fetchMedia(tweetId: String, canonicalUrl: String): TweetMediaResult? {
        val token = computeSyndicationToken(tweetId)
        val endpoint = "https://cdn.syndication.twimg.com/tweet-result?id=$tweetId&lang=en&token=$token"

        val request = Request.Builder()
            .url(endpoint)
            .get()
            .header("User-Agent", HardenedHttpClient.BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .build()

        HardenedHttpClient.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return null
            return parseSyndicationJson(body, tweetId, canonicalUrl)
        }
    }

    /**
     * Pure JSON parser (unit-testable on JVM). Supports:
     * - mediaDetails[] (video & animated_gif)
     * - top-level video object fallback
     * - quoted_tweet.mediaDetails[] fallback
     */
    fun parseSyndicationJson(
        jsonText: String,
        tweetId: String,
        canonicalUrl: String
    ): TweetMediaResult? {
        val root = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            return null
        }

        val userObj = root.optJSONObject("user")
        val authorHandle = userObj?.optString("screen_name")?.takeIf { it.isNotBlank() }
        val authorName = userObj?.optString("name")?.takeIf { it.isNotBlank() }
        val snippet = root.optString("text").takeIf { it.isNotBlank() }?.take(140)

        var videos = extractVideosFromMediaDetails(root.optJSONArray("mediaDetails"))

        if (videos.isEmpty()) {
            val singleVideo = root.optJSONObject("video")
            if (singleVideo != null) {
                val parsedSingle = parseSingleVideoObject(singleVideo, index = 0)
                if (parsedSingle != null) {
                    videos = listOf(parsedSingle)
                }
            }
        }

        var quotedAuthorHandle: String? = null
        var quotedAuthorName: String? = null
        var quotedSnippet: String? = null
        if (videos.isEmpty()) {
            val quoted = root.optJSONObject("quoted_tweet")
            if (quoted != null) {
                videos = extractVideosFromMediaDetails(quoted.optJSONArray("mediaDetails"))
                if (videos.isEmpty()) {
                    val quotedVideo = quoted.optJSONObject("video")
                    if (quotedVideo != null) {
                        parseSingleVideoObject(quotedVideo, 0)?.let { videos = listOf(it) }
                    }
                }
                if (videos.isNotEmpty()) {
                    val qUser = quoted.optJSONObject("user")
                    quotedAuthorHandle = qUser?.optString("screen_name")?.takeIf { it.isNotBlank() }
                    quotedAuthorName = qUser?.optString("name")?.takeIf { it.isNotBlank() }
                    quotedSnippet = quoted.optString("text").takeIf { it.isNotBlank() }?.take(140)
                }
            }
        }

        if (videos.isEmpty()) return null

        return TweetMediaResult(
            tweetId = tweetId,
            canonicalUrl = canonicalUrl,
            authorHandle = quotedAuthorHandle ?: authorHandle,
            authorName = quotedAuthorName ?: authorName,
            snippet = quotedSnippet ?: snippet,
            videos = videos,
            engineUsed = EngineSource.SYNDICATION
        )
    }

    private fun extractVideosFromMediaDetails(mediaDetails: JSONArray?): List<TweetVideoItem> {
        if (mediaDetails == null || mediaDetails.length() == 0) return emptyList()

        val result = mutableListOf<TweetVideoItem>()
        for (i in 0 until mediaDetails.length()) {
            val media = mediaDetails.optJSONObject(i) ?: continue
            val type = media.optString("type")
            if (type != "video" && type != "animated_gif") continue

            val videoInfo = media.optJSONObject("video_info") ?: continue
            val variantsArray = videoInfo.optJSONArray("variants") ?: continue
            val durationMs = videoInfo.optDouble("duration_millis", Double.NaN)
            val durationSec = if (durationMs.isFinite() && durationMs > 0.0) durationMs / 1000.0 else null
            val thumbnailUrl = media.optString("media_url_https")
                .takeIf { it.isNotBlank() && UrlSecurity.isValidMediaUrl(it) }

            val variants = parseVariantsArray(variantsArray, videoIndex = result.size)
            if (variants.isNotEmpty()) {
                result.add(
                    TweetVideoItem(
                        index = result.size,
                        durationSec = durationSec,
                        thumbnailUrl = thumbnailUrl,
                        variants = variants
                    )
                )
            }
        }
        return result
    }

    private fun parseSingleVideoObject(videoObj: JSONObject, index: Int): TweetVideoItem? {
        val variantsArray = videoObj.optJSONArray("variants") ?: return null
        val poster = videoObj.optString("poster")
            .takeIf { it.isNotBlank() && UrlSecurity.isValidMediaUrl(it) }
        val durationMs = videoObj.optDouble("durationMs", Double.NaN)
        val durationSec = if (durationMs.isFinite() && durationMs > 0.0) durationMs / 1000.0 else null
        val variants = parseVariantsArray(variantsArray, index)
        if (variants.isEmpty()) return null
        return TweetVideoItem(
            index = index,
            durationSec = durationSec,
            thumbnailUrl = poster,
            variants = variants
        )
    }

    private fun parseVariantsArray(variantsArray: JSONArray, videoIndex: Int): List<VideoVariant> {
        val parsed = mutableListOf<VideoVariant>()
        for (j in 0 until variantsArray.length()) {
            val v = variantsArray.optJSONObject(j) ?: continue
            val contentType = v.optString("content_type").ifBlank { v.optString("type") }
            if (!contentType.equals("video/mp4", ignoreCase = true)) continue

            val rawUrl = v.optString("url").ifBlank { v.optString("src") }
            if (!UrlSecurity.isValidMediaUrl(rawUrl)) continue

            val bitrateBps = v.optLong("bitrate", 0L)
            val bitrateKbps = if (bitrateBps > 0L) (bitrateBps / 1000L).toInt() else 0

            val resMatch = VID_RES_REGEX.find(rawUrl)
            val height = if (resMatch != null) {
                val w = resMatch.groupValues[1].toIntOrNull() ?: 0
                val h = resMatch.groupValues[2].toIntOrNull() ?: 0
                // Use shorter dimension for clean label or height for standard landscape
                minOf(w, h).takeIf { it > 0 } ?: h
            } else {
                0
            }

            val label = when {
                height > 0 && bitrateKbps > 0 -> "${height}p"
                height > 0 -> "${height}p"
                bitrateKbps > 0 -> "${bitrateKbps} kbps"
                else -> "MP4"
            }

            parsed.add(
                VideoVariant(
                    id = "syn_${videoIndex}_$j",
                    label = label,
                    height = height,
                    bitrateKbps = bitrateKbps,
                    url = rawUrl,
                    contentType = "video/mp4",
                    source = EngineSource.SYNDICATION
                )
            )
        }

        // Deduplicate by exact URL, sort highest resolution then bitrate descending
        val sorted = parsed
            .distinctBy { it.url }
            .sortedWith(compareByDescending<VideoVariant> { it.height }.thenByDescending { it.bitrateKbps })

        // Disambiguate duplicate height labels if multiple bitrates share the same resolution
        val labelCounts = sorted.groupingBy { it.label }.eachCount()
        return sorted.map { variant ->
            if ((labelCounts[variant.label] ?: 0) > 1 && variant.bitrateKbps > 0) {
                variant.copy(label = "${variant.label} (${variant.bitrateKbps}k)")
            } else {
                variant
            }
        }
    }

    /**
     * Streams a validated *.twimg.com MP4 directly into MediaStoreSaver with live progress.
     */
    fun downloadDirectMp4(
        variantUrl: String,
        displayName: String,
        saver: MediaStoreSaver,
        onProgress: (DownloadProgress) -> Unit,
        isCancelled: () -> Boolean
    ): SavedFileResult {
        if (!UrlSecurity.isValidMediaUrl(variantUrl)) {
            throw SecurityException("Medya URL'si izin verilen *.twimg.com alan adına ait değil.")
        }

        val request = Request.Builder()
            .url(variantUrl)
            .get()
            .header("User-Agent", HardenedHttpClient.BROWSER_USER_AGENT)
            .build()

        onProgress(DownloadProgress(0, "Direkt CDN bağlantısı kuruluyor..."))

        HardenedHttpClient.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Video indirilemedi (HTTP ${response.code}).")
            }
            val body = response.body ?: throw IOException("Sunucu boş yanıt döndürdü.")
            val totalBytes = body.contentLength()
            var lastReportMs = 0L

            return body.byteStream().use { inputStream ->
                saver.saveVideoStream(
                    displayName = displayName,
                    inputStream = inputStream,
                    expectedBytes = totalBytes,
                    isCancelled = isCancelled,
                    onBytesWritten = { written, total ->
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 100L || (total > 0 && written >= total)) {
                            lastReportMs = now
                            val pct = if (total > 0L) ((written * 100L) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(
                                DownloadProgress(
                                    percent = pct,
                                    statusText = if (total > 0L) "İndiriliyor... %$pct" else "İndiriliyor...",
                                    downloadedBytes = written,
                                    totalBytes = total
                                )
                            )
                        }
                    }
                )
            }
        }
    }
}
