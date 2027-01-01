package com.local.xdownloader.model

enum class EngineSource(val displayName: String) {
    SYNDICATION("Direkt CDN"),
    YTDLP("Yerel yt-dlp")
}

enum class DownloadEngineMode(val key: String, val label: String, val description: String) {
    HYBRID(
        "hybrid",
        "Hibrit (Önerilen)",
        "Önce hızlı ve hafif direkt CDN dener; gerekirse yerel yt-dlp motoruna geçer."
    ),
    DIRECT_ONLY(
        "direct",
        "Sadece Direkt CDN",
        "En hızlı ve sıfır ek işlemci kullanımı. Çok kısıtlı videolarda başarısız olabilir."
    ),
    YTDLP_ONLY(
        "ytdlp",
        "Sadece Yerel yt-dlp",
        "Her zaman cihaz içi yt-dlp + FFmpeg kullanır. HLS/DASH akışlarını MP4 birleştirir."
    );

    companion object {
        fun fromKey(key: String?): DownloadEngineMode =
            entries.firstOrNull { it.key == key } ?: HYBRID
    }
}

enum class QualityPreference(val key: String, val label: String, val maxHeight: Int?) {
    BEST("best", "En Yüksek", null),
    P1080("1080", "1080p", 1080),
    P720("720", "720p", 720),
    P480("480", "480p", 480);

    companion object {
        fun fromKey(key: String?): QualityPreference =
            entries.firstOrNull { it.key == key } ?: BEST
    }
}

data class VideoVariant(
    val id: String,
    val label: String,
    val height: Int,
    val bitrateKbps: Int,
    val url: String,
    val contentType: String = "video/mp4",
    val source: EngineSource = EngineSource.SYNDICATION,
    val formatId: String? = null
)

data class TweetVideoItem(
    val index: Int,
    val durationSec: Double?,
    val thumbnailUrl: String?,
    val variants: List<VideoVariant>
)

data class TweetMediaResult(
    val tweetId: String,
    val canonicalUrl: String,
    val authorHandle: String?,
    val authorName: String?,
    val snippet: String?,
    val videos: List<TweetVideoItem>,
    val engineUsed: EngineSource
)

data class DownloadProgress(
    val percent: Int,
    val statusText: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L
)

data class SavedFileResult(
    val contentUri: String,
    val displayName: String,
    val fileSizeBytes: Long
)

data class DownloadHistoryItem(
    val id: String,
    val tweetId: String,
    val authorHandle: String?,
    val title: String,
    val qualityLabel: String,
    val fileSizeBytes: Long,
    val contentUri: String,
    val displayName: String,
    val timestampMs: Long,
    val engineUsed: String
)

data class AppPreferences(
    val autoDownloadOnShare: Boolean = false,
    val qualityPreference: QualityPreference = QualityPreference.BEST,
    val engineMode: DownloadEngineMode = DownloadEngineMode.HYBRID
)
