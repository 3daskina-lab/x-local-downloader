package com.local.xdownloader

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.local.xdownloader.engine.HybridDownloadManager
import com.local.xdownloader.engine.YtDlpEngine
import com.local.xdownloader.model.DownloadProgress
import com.local.xdownloader.storage.LocalPrefsRepository
import com.local.xdownloader.ui.components.DownloadStateCard
import com.local.xdownloader.ui.components.DownloadUiState
import com.local.xdownloader.ui.theme.OledSurface
import com.local.xdownloader.ui.theme.XLocalDLTheme
import com.local.xdownloader.ui.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Transparent ACTION_SEND overlay activity.
 * Lets the user share a tweet straight from X and download without leaving X.
 */
class ShareReceiverActivity : ComponentActivity() {

    private var currentSharedText: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentSharedText = extractSharedText(intent)
        if (currentSharedText.isNullOrBlank()) {
            Toast.makeText(this, "Geçerli bir X bağlantısı alınamadı.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        renderSheet(currentSharedText!!)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newText = extractSharedText(intent)
        if (!newText.isNullOrBlank()) {
            currentSharedText = newText
            renderSheet(newText)
        }
    }

    private fun extractSharedText(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("text/") != true) return null
        return intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun renderSheet(sharedText: String) {
        setContent {
            XLocalDLTheme {
                val scope = rememberCoroutineScope()
                val manager = remember { HybridDownloadManager(this@ShareReceiverActivity) }
                val prefsRepo = remember { LocalPrefsRepository(this@ShareReceiverActivity) }
                val prefs = remember { prefsRepo.loadPreferences() }
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

                var uiState by remember(sharedText) {
                    mutableStateOf<DownloadUiState>(DownloadUiState.Analyzing("Bağlantı doğrulanıyor..."))
                }
                var activeJob by remember { mutableStateOf<Job?>(null) }
                var activeProcessId by remember { mutableStateOf<String?>(null) }
                val cancelFlag = remember { AtomicBoolean(false) }

                fun beginDownload(ready: DownloadUiState.Ready) {
                    val video = ready.media.videos.getOrNull(ready.selectedVideoIndex) ?: ready.media.videos.first()
                    val variant = video.variants.firstOrNull { it.id == ready.selectedVariantId }
                        ?: video.variants.first()
                    cancelFlag.set(false)
                    val processId = "share_${UUID.randomUUID()}"
                    activeProcessId = processId
                    uiState = DownloadUiState.Downloading(
                        media = ready.media,
                        variant = variant,
                        progress = DownloadProgress(0, "Başlatılıyor...")
                    )
                    activeJob = scope.launch {
                        try {
                            val saved = manager.downloadVariant(
                                media = ready.media,
                                variant = variant,
                                processId = processId,
                                isCancelled = { cancelFlag.get() },
                                onProgress = { prog ->
                                    uiState = DownloadUiState.Downloading(ready.media, variant, prog)
                                }
                            )
                            uiState = DownloadUiState.Completed(ready.media, variant, saved)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: InterruptedException) {
                            finish()
                        } catch (t: Throwable) {
                            uiState = DownloadUiState.Error(
                                message = t.localizedMessage ?: "İndirme başarısız oldu.",
                                canTryYtDlp = true
                            )
                        } finally {
                            activeProcessId = null
                        }
                    }
                }

                fun beginAnalyze(forceYtDlp: Boolean) {
                    activeJob?.cancel()
                    uiState = DownloadUiState.Analyzing(
                        if (forceYtDlp) "Yerel yt-dlp ile çözülüyor..." else "Video aranıyor..."
                    )
                    activeJob = scope.launch {
                        try {
                            val result = manager.analyze(sharedText, prefs.engineMode, forceYtDlp)
                            val firstVideo = result.videos.first()
                            val preferred = manager.pickPreferredVariant(firstVideo.variants, prefs.qualityPreference)
                            val ready = DownloadUiState.Ready(
                                media = result,
                                selectedVideoIndex = 0,
                                selectedVariantId = preferred.id
                            )
                            if (prefs.autoDownloadOnShare && !forceYtDlp) {
                                beginDownload(ready)
                            } else {
                                uiState = ready
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            uiState = DownloadUiState.Error(
                                message = t.localizedMessage ?: "Video bulunamadı.",
                                canTryYtDlp = !forceYtDlp
                            )
                        }
                    }
                }

                fun dismissAndFinish() {
                    cancelFlag.set(true)
                    activeProcessId?.let { YtDlpEngine.cancelProcess(it) }
                    activeJob?.cancel()
                    finish()
                }

                LaunchedEffect(sharedText) {
                    beginAnalyze(forceYtDlp = false)
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    ModalBottomSheet(
                        onDismissRequest = { dismissAndFinish() },
                        sheetState = sheetState,
                        containerColor = OledSurface,
                        scrimColor = Color.Black.copy(alpha = 0.45f)
                    ) {
                        DownloadStateCard(
                            state = uiState,
                            onSelectVideo = { idx ->
                                val ready = uiState as? DownloadUiState.Ready ?: return@DownloadStateCard
                                val video = ready.media.videos.getOrNull(idx) ?: return@DownloadStateCard
                                val preferred = manager.pickPreferredVariant(video.variants, prefs.qualityPreference)
                                uiState = ready.copy(selectedVideoIndex = idx, selectedVariantId = preferred.id)
                            },
                            onSelectVariant = { varId ->
                                val ready = uiState as? DownloadUiState.Ready ?: return@DownloadStateCard
                                uiState = ready.copy(selectedVariantId = varId)
                            },
                            onStartDownload = {
                                (uiState as? DownloadUiState.Ready)?.let { beginDownload(it) }
                            },
                            onCancelDownload = { dismissAndFinish() },
                            onRetry = { beginAnalyze(forceYtDlp = false) },
                            onTryYtDlp = { beginAnalyze(forceYtDlp = true) },
                            onOpenVideo = { uri ->
                                FormatUtils.openVideo(this@ShareReceiverActivity, uri)
                                finish()
                            },
                            onClose = { dismissAndFinish() },
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 24.dp)
                        )
                    }
                }
            }
        }
    }
}
