package com.local.xdownloader.engine

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.local.xdownloader.XLocalApp
import com.local.xdownloader.model.DownloadEngineMode
import com.local.xdownloader.model.DownloadHistoryItem
import com.local.xdownloader.model.DownloadProgress
import com.local.xdownloader.model.EngineSource
import com.local.xdownloader.model.QualityPreference
import com.local.xdownloader.model.SavedFileResult
import com.local.xdownloader.model.TweetMediaResult
import com.local.xdownloader.model.VideoVariant
import com.local.xdownloader.security.HardenedHttpClient
import com.local.xdownloader.security.UrlSecurity
import com.local.xdownloader.security.ValidatedXUrl
import com.local.xdownloader.storage.LocalPrefsRepository
import com.local.xdownloader.storage.MediaStoreSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * Coordinates strict URL validation, t.co expansion, hybrid metadata extraction,
 * streaming/yt-dlp download, MediaStore saving, local history, and optional notification.
 */
class HybridDownloadManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val saver = MediaStoreSaver(appContext)
    private val prefsRepo = LocalPrefsRepository(appContext)

    suspend fun resolveTweetUrl(rawInput: String): ValidatedXUrl.TweetUrl = withContext(Dispatchers.IO) {
        when (val validated = UrlSecurity.parseAndValidateXUrl(rawInput)) {
            is ValidatedXUrl.TweetUrl -> validated
            is ValidatedXUrl.ShortTcoUrl -> HardenedHttpClient.resolveTcoRedirect(validated.url)
            is ValidatedXUrl.Invalid -> throw IllegalArgumentException(validated.reason)
        }
    }

    suspend fun analyze(
        rawInput: String,
        engineMode: DownloadEngineMode,
        forceYtDlp: Boolean = false
    ): TweetMediaResult = withContext(Dispatchers.IO) {
        val tweetUrl = resolveTweetUrl(rawInput)
        val effectiveMode = if (forceYtDlp) DownloadEngineMode.YTDLP_ONLY else engineMode

        when (effectiveMode) {
            DownloadEngineMode.DIRECT_ONLY -> {
                SyndicationExtractor.fetchMedia(tweetUrl.tweetId, tweetUrl.canonicalUrl)
                    ?: throw IOException("Direkt CDN bu gönderiden video bilgisi alamadı. 'Yerel yt-dlp' ile deneyebilirsiniz.")
            }

            DownloadEngineMode.YTDLP_ONLY -> {
                YtDlpEngine.fetchMedia(appContext, tweetUrl.tweetId, tweetUrl.canonicalUrl)
            }

            DownloadEngineMode.HYBRID -> {
                val direct = runCatching {
                    SyndicationExtractor.fetchMedia(tweetUrl.tweetId, tweetUrl.canonicalUrl)
                }.getOrNull()

                if (direct != null && direct.videos.isNotEmpty()) {
                    direct
                } else {
                    YtDlpEngine.fetchMedia(appContext, tweetUrl.tweetId, tweetUrl.canonicalUrl)
                }
            }
        }
    }

    suspend fun downloadVariant(
        media: TweetMediaResult,
        variant: VideoVariant,
        processId: String,
        onProgress: (DownloadProgress) -> Unit,
        isCancelled: () -> Boolean
    ): SavedFileResult = withContext(Dispatchers.IO) {
        val displayName = UrlSecurity.sanitizeFilename(
            author = media.authorHandle,
            tweetId = media.tweetId,
            qualityLabel = variant.label
        )

        val saved = if (variant.source == EngineSource.SYNDICATION && variant.url.isNotBlank()) {
            SyndicationExtractor.downloadDirectMp4(
                variantUrl = variant.url,
                displayName = displayName,
                saver = saver,
                onProgress = onProgress,
                isCancelled = isCancelled
            )
        } else {
            YtDlpEngine.downloadVideo(
                appContext = appContext,
                canonicalUrl = media.canonicalUrl,
                displayName = displayName,
                formatId = variant.formatId,
                maxHeight = variant.height.takeIf { it > 0 },
                saver = saver,
                processId = processId,
                onProgress = onProgress,
                isCancelled = isCancelled
            )
        }

        val title = media.snippet?.takeIf { it.isNotBlank() }
            ?: media.authorHandle?.let { "@$it videosu" }
            ?: "X Video ${media.tweetId}"

        prefsRepo.addHistoryItem(
            DownloadHistoryItem(
                id = UUID.randomUUID().toString(),
                tweetId = media.tweetId,
                authorHandle = media.authorHandle,
                title = title,
                qualityLabel = variant.label,
                fileSizeBytes = saved.fileSizeBytes,
                contentUri = saved.contentUri,
                displayName = saved.displayName,
                timestampMs = System.currentTimeMillis(),
                engineUsed = variant.source.displayName
            )
        )

        postCompletionNotification(title = title, saved = saved)
        saved
    }

    fun pickPreferredVariant(variants: List<VideoVariant>, pref: QualityPreference): VideoVariant {
        if (variants.isEmpty()) throw IllegalStateException("İndirilebilir kalite bulunamadı.")
        val maxH = pref.maxHeight ?: return variants.first()
        val matching = variants.filter { it.height in 1..maxH }
        return matching.firstOrNull() ?: variants.last()
    }

    private fun postCompletionNotification(title: String, saved: SavedFileResult) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(saved.contentUri), "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val pendingIntent = PendingIntent.getActivity(
            appContext,
            saved.displayName.hashCode(),
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, XLocalApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Video galeriye kaydedildi")
            .setContentText(title)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(saved.displayName.hashCode(), notification)
    }
}
