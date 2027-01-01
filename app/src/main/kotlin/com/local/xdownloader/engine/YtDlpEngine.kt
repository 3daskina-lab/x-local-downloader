package com.local.xdownloader.engine

import android.content.Context
import com.local.xdownloader.model.DownloadProgress
import com.local.xdownloader.model.EngineSource
import com.local.xdownloader.model.SavedFileResult
import com.local.xdownloader.model.TweetMediaResult
import com.local.xdownloader.model.TweetVideoItem
import com.local.xdownloader.model.VideoVariant
import com.local.xdownloader.security.UrlSecurity
import com.local.xdownloader.storage.MediaStoreSaver
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

sealed class YtDlpUpdateResult {
    data object Updated : YtDlpUpdateResult()
    data object AlreadyUpToDate : YtDlpUpdateResult()
    data class Failed(val message: String) : YtDlpUpdateResult()
}

/**
 * 100% on-device fallback engine wrapping youtubedl-android (yt-dlp + FFmpeg).
 * Privacy hardened:
 * - Always passes --no-playlist, --no-cookies, --no-cache-dir
 * - NEVER auto-updates on startup (manual user action only in Settings)
 * - Cleans up temporary cache directory in finally block
 */
object YtDlpEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var initDeferred: CompletableDeferred<Result<Unit>>? = null
    private val initLock = Any()

    @Volatile
    var isReady: Boolean = false
        private set

    fun initAsync(appContext: Context) {
        synchronized(initLock) {
            if (initDeferred != null) return
            val deferred = CompletableDeferred<Result<Unit>>()
            initDeferred = deferred
            scope.launch {
                val result = runCatching {
                    YoutubeDL.getInstance().init(appContext)
                    FFmpeg.getInstance().init(appContext)
                    isReady = true
                }
                deferred.complete(result)
            }
        }
    }

    suspend fun ensureInitialized(appContext: Context): Result<Unit> {
        initAsync(appContext.applicationContext)
        return initDeferred!!.await()
    }

    suspend fun fetchMedia(
        appContext: Context,
        tweetId: String,
        canonicalUrl: String
    ): TweetMediaResult = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized(appContext)
        if (initRes.isFailure) {
            throw IOException("Yerel yt-dlp motoru başlatılamadı: ${initRes.exceptionOrNull()?.localizedMessage}")
        }

        val request = YoutubeDLRequest(canonicalUrl).apply {
            addOption("--no-playlist")
            addOption("--no-cookies")
            addOption("--no-cache-dir")
            addOption("--no-warnings")
            addOption("--socket-timeout", "20")
        }

        val info = YoutubeDL.getInstance().getInfo(request)
        val formats = info.formats.orEmpty()

        val videoFormats = formats.filter { fmt ->
            val vcodec = fmt.vcodec
            !vcodec.isNullOrBlank() && vcodec != "none" && !fmt.formatId.isNullOrBlank()
        }

        val variants = videoFormats
            .map { fmt ->
                val height = fmt.height
                val tbrKbps = fmt.tbr.toInt().coerceAtLeast(0)
                val label = when {
                    height > 0 -> "${height}p"
                    tbrKbps > 0 -> "${tbrKbps} kbps"
                    else -> fmt.formatId ?: "MP4"
                }
                val urlCandidate = fmt.url.orEmpty().takeIf { UrlSecurity.isValidMediaUrl(it) }.orEmpty()
                VideoVariant(
                    id = "yt_${fmt.formatId}",
                    label = label,
                    height = height,
                    bitrateKbps = tbrKbps,
                    url = urlCandidate,
                    contentType = "video/mp4",
                    source = EngineSource.YTDLP,
                    formatId = fmt.formatId
                )
            }
            .sortedWith(compareByDescending<VideoVariant> { it.height }.thenByDescending { it.bitrateKbps })
            .distinctBy { if (it.height > 0) "h_${it.height}" else "f_${it.formatId}" }

        val finalVariants = if (variants.isNotEmpty()) {
            variants
        } else {
            listOf(
                VideoVariant(
                    id = "yt_best",
                    label = "En İyi",
                    height = 0,
                    bitrateKbps = 0,
                    url = "",
                    contentType = "video/mp4",
                    source = EngineSource.YTDLP,
                    formatId = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best"
                )
            )
        }

        val safeThumb = info.thumbnail?.takeIf { UrlSecurity.isValidMediaUrl(it) }
        val durationSec = if (info.duration > 0) info.duration.toDouble() else null

        TweetMediaResult(
            tweetId = tweetId,
            canonicalUrl = canonicalUrl,
            authorHandle = info.uploaderId?.takeIf { it.isNotBlank() } ?: info.uploader?.takeIf { it.isNotBlank() },
            authorName = info.uploader?.takeIf { it.isNotBlank() },
            snippet = info.title?.takeIf { it.isNotBlank() }?.take(140),
            videos = listOf(
                TweetVideoItem(
                    index = 0,
                    durationSec = durationSec,
                    thumbnailUrl = safeThumb,
                    variants = finalVariants
                )
            ),
            engineUsed = EngineSource.YTDLP
        )
    }

    suspend fun downloadVideo(
        appContext: Context,
        canonicalUrl: String,
        displayName: String,
        formatId: String?,
        maxHeight: Int?,
        saver: MediaStoreSaver,
        processId: String,
        onProgress: (DownloadProgress) -> Unit,
        isCancelled: () -> Boolean
    ): SavedFileResult = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized(appContext)
        if (initRes.isFailure) {
            throw IOException("Yerel yt-dlp motoru başlatılamadı: ${initRes.exceptionOrNull()?.localizedMessage}")
        }

        val tmpRoot = File(appContext.cacheDir, "ytdlp_tmp")
        val jobDir = File(tmpRoot, UUID.randomUUID().toString())
        if (!jobDir.mkdirs()) {
            throw IOException("Geçici çalışma klasörü oluşturulamadı.")
        }

        try {
            onProgress(DownloadProgress(0, "Yerel yt-dlp hazırlanıyor..."))

            val formatSelector = when {
                !formatId.isNullOrBlank() && formatId.contains("/") -> formatId
                !formatId.isNullOrBlank() -> "$formatId+bestaudio[ext=m4a]/$formatId+bestaudio/$formatId/best[ext=mp4]/best"
                maxHeight != null -> "bestvideo[height<=$maxHeight][ext=mp4]+bestaudio[ext=m4a]/best[height<=$maxHeight][ext=mp4]/best[height<=$maxHeight]/best"
                else -> "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best"
            }

            val request = YoutubeDLRequest(canonicalUrl).apply {
                addOption("--no-playlist")
                addOption("--no-cookies")
                addOption("--no-cache-dir")
                addOption("--no-warnings")
                addOption("--restrict-filenames")
                addOption("--merge-output-format", "mp4")
                addOption("-f", formatSelector)
                addOption("-o", "${jobDir.absolutePath}/video.%(ext)s")
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, etaSeconds, _ ->
                if (!isCancelled()) {
                    val pct = progress.toInt().coerceIn(0, 99)
                    val etaText = if (etaSeconds > 0L) " • ~${etaSeconds}sn" else ""
                    onProgress(
                        DownloadProgress(
                            percent = pct,
                            statusText = "Yerel yt-dlp: %$pct$etaText"
                        )
                    )
                }
            }

            if (isCancelled()) {
                throw InterruptedException("İndirme iptal edildi.")
            }

            val outputFile = jobDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L }
                ?.maxByOrNull { it.length() }
                ?: throw IOException("yt-dlp çıktı dosyası bulunamadı.")

            onProgress(DownloadProgress(98, "Galeriye kaydediliyor..."))
            outputFile.inputStream().use { inputStream ->
                saver.saveVideoStream(
                    displayName = displayName,
                    inputStream = inputStream,
                    expectedBytes = outputFile.length(),
                    isCancelled = isCancelled,
                    onBytesWritten = { written, total ->
                        if (total > 0L) {
                            val savePct = (98 + ((written * 2L) / total).toInt()).coerceIn(98, 100)
                            onProgress(
                                DownloadProgress(
                                    percent = savePct,
                                    statusText = "Galeriye kaydediliyor...",
                                    downloadedBytes = written,
                                    totalBytes = total
                                )
                            )
                        }
                    }
                )
            }
        } finally {
            runCatching { jobDir.deleteRecursively() }
        }
    }

    fun cancelProcess(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    /**
     * Manual update ONLY — triggered strictly by user tap in Security & Settings tab.
     */
    suspend fun manualUpdateYtDlp(appContext: Context): YtDlpUpdateResult = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized(appContext)
        if (initRes.isFailure) {
            return@withContext YtDlpUpdateResult.Failed(
                initRes.exceptionOrNull()?.localizedMessage ?: "Motor başlatılamadı."
            )
        }

        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                appContext,
                YoutubeDL.UpdateChannel.STABLE
            )
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> YtDlpUpdateResult.Updated
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> YtDlpUpdateResult.AlreadyUpToDate
                else -> YtDlpUpdateResult.Failed("Güncelleme tamamlanamadı.")
            }
        } catch (t: Throwable) {
            YtDlpUpdateResult.Failed(t.localizedMessage ?: "Ağ hatası oluştu.")
        }
    }
}
