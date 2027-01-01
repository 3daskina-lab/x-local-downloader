package com.local.xdownloader

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.local.xdownloader.engine.HybridDownloadManager
import com.local.xdownloader.engine.YtDlpEngine
import com.local.xdownloader.engine.YtDlpUpdateResult
import com.local.xdownloader.model.AppPreferences
import com.local.xdownloader.model.DownloadEngineMode
import com.local.xdownloader.model.DownloadHistoryItem
import com.local.xdownloader.model.DownloadProgress
import com.local.xdownloader.model.QualityPreference
import com.local.xdownloader.storage.LocalPrefsRepository
import com.local.xdownloader.ui.components.DownloadStateCard
import com.local.xdownloader.ui.components.DownloadUiState
import com.local.xdownloader.ui.components.PrivacyBadgeRow
import com.local.xdownloader.ui.theme.OledBackground
import com.local.xdownloader.ui.theme.OledSurface
import com.local.xdownloader.ui.theme.OledSurfaceElevated
import com.local.xdownloader.ui.theme.OutlineSubtle
import com.local.xdownloader.ui.theme.SecurityEmerald
import com.local.xdownloader.ui.theme.TextPrimary
import com.local.xdownloader.ui.theme.TextSecondary
import com.local.xdownloader.ui.theme.XBluePrimary
import com.local.xdownloader.ui.theme.XLocalDLTheme
import com.local.xdownloader.ui.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            XLocalDLTheme {
                XLocalDLAppScreen()
            }
        }
    }
}

private enum class AppTab(val label: String) {
    DOWNLOAD("İndir"),
    HISTORY("Geçmiş"),
    SECURITY("Güvenlik")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun XLocalDLAppScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember { HybridDownloadManager(context) }
    val prefsRepo = remember { LocalPrefsRepository(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var prefs by remember { mutableStateOf(prefsRepo.loadPreferences()) }
    var history by remember { mutableStateOf(prefsRepo.loadHistory()) }

    var urlInput by remember { mutableStateOf("") }
    var uiState by remember { mutableStateOf<DownloadUiState>(DownloadUiState.Idle) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var activeProcessId by remember { mutableStateOf<String?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }

    var isUpdatingYtDlp by remember { mutableStateOf(false) }
    var updateStatusMessage by remember { mutableStateOf<String?>(null) }

    // Request POST_NOTIFICATIONS cleanly on Android 13+ (optional)
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Optional permission; app works identically if declined */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun startAnalyze(forceYtDlp: Boolean = false) {
        val raw = urlInput.trim()
        if (raw.isEmpty()) {
            Toast.makeText(context, "Önce bir X bağlantısı yapıştırın.", Toast.LENGTH_SHORT).show()
            return
        }
        activeJob?.cancel()
        uiState = DownloadUiState.Analyzing(
            if (forceYtDlp) "Yerel yt-dlp ile çözülüyor..." else "Bağlantı doğrulanıyor ve video aranıyor..."
        )
        activeJob = scope.launch {
            try {
                val result = manager.analyze(raw, prefs.engineMode, forceYtDlp)
                val firstVideo = result.videos.first()
                val preferred = manager.pickPreferredVariant(firstVideo.variants, prefs.qualityPreference)
                uiState = DownloadUiState.Ready(
                    media = result,
                    selectedVideoIndex = 0,
                    selectedVariantId = preferred.id
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                uiState = DownloadUiState.Error(
                    message = t.localizedMessage ?: "Video bilgisi alınamadı.",
                    canTryYtDlp = !forceYtDlp
                )
            }
        }
    }

    fun startDownload() {
        val ready = uiState as? DownloadUiState.Ready ?: return
        val videoItem = ready.media.videos.getOrNull(ready.selectedVideoIndex) ?: ready.media.videos.first()
        val variant = videoItem.variants.firstOrNull { it.id == ready.selectedVariantId }
            ?: videoItem.variants.first()

        cancelFlag.set(false)
        val processId = "dl_${UUID.randomUUID()}"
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
                history = prefsRepo.loadHistory()
                uiState = DownloadUiState.Completed(ready.media, variant, saved)
            } catch (ce: CancellationException) {
                uiState = DownloadUiState.Idle
                throw ce
            } catch (_: InterruptedException) {
                uiState = DownloadUiState.Idle
                Toast.makeText(context, "İndirme iptal edildi.", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                uiState = DownloadUiState.Error(
                    message = t.localizedMessage ?: "İndirme sırasında hata oluştu.",
                    canTryYtDlp = true
                )
            } finally {
                activeProcessId = null
            }
        }
    }

    fun cancelDownload() {
        cancelFlag.set(true)
        activeProcessId?.let { YtDlpEngine.cancelProcess(it) }
        activeJob?.cancel()
        uiState = DownloadUiState.Idle
    }

    Scaffold(
        containerColor = OledBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OledBackground),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_app_logo),
                            contentDescription = "X Local DL",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column {
                            Text(
                                text = "X Local DL",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Reklamsız • %100 Yerel • Sadece HTTPS",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = OledSurface,
                tonalElevation = 0.dp
            ) {
                AppTab.entries.forEachIndexed { index, tab ->
                    val icon = when (tab) {
                        AppTab.DOWNLOAD -> Icons.Rounded.Download
                        AppTab.HISTORY -> Icons.Rounded.History
                        AppTab.SECURITY -> Icons.Rounded.VerifiedUser
                    }
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = {
                            selectedTab = index
                            if (index == 1) history = prefsRepo.loadHistory()
                        },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = XBluePrimary,
                            selectedTextColor = XBluePrimary,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = XBluePrimary.copy(alpha = 0.14f)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            0 -> DownloadTabContent(
                modifier = Modifier.padding(innerPadding),
                urlInput = urlInput,
                onUrlChange = { urlInput = it },
                onPasteClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clip = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (clip.isNotBlank()) {
                        urlInput = clip
                    } else {
                        Toast.makeText(context, "Pano boş.", Toast.LENGTH_SHORT).show()
                    }
                },
                onAnalyzeClick = { startAnalyze(forceYtDlp = false) },
                uiState = uiState,
                onSelectVideo = { idx ->
                    val ready = uiState as? DownloadUiState.Ready ?: return@DownloadTabContent
                    val video = ready.media.videos.getOrNull(idx) ?: return@DownloadTabContent
                    val preferred = manager.pickPreferredVariant(video.variants, prefs.qualityPreference)
                    uiState = ready.copy(selectedVideoIndex = idx, selectedVariantId = preferred.id)
                },
                onSelectVariant = { varId ->
                    val ready = uiState as? DownloadUiState.Ready ?: return@DownloadTabContent
                    uiState = ready.copy(selectedVariantId = varId)
                },
                onStartDownload = { startDownload() },
                onCancelDownload = { cancelDownload() },
                onRetry = { startAnalyze(forceYtDlp = false) },
                onTryYtDlp = { startAnalyze(forceYtDlp = true) },
                onOpenVideo = { uri -> FormatUtils.openVideo(context, uri) },
                onResetCard = { uiState = DownloadUiState.Idle }
            )

            1 -> HistoryTabContent(
                modifier = Modifier.padding(innerPadding),
                items = history,
                onOpen = { FormatUtils.openVideo(context, it.contentUri) },
                onShare = { FormatUtils.shareVideo(context, it.contentUri) },
                onDelete = { item ->
                    prefsRepo.removeHistoryItem(item.id)
                    history = prefsRepo.loadHistory()
                },
                onClearAll = {
                    prefsRepo.clearHistory()
                    history = emptyList()
                }
            )

            2 -> SecuritySettingsTabContent(
                modifier = Modifier.padding(innerPadding),
                prefs = prefs,
                onAutoDownloadChange = { enabled ->
                    prefsRepo.setAutoDownloadOnShare(enabled)
                    prefs = prefs.copy(autoDownloadOnShare = enabled)
                },
                onQualityChange = { q ->
                    prefsRepo.setQualityPreference(q)
                    prefs = prefs.copy(qualityPreference = q)
                },
                onEngineChange = { mode ->
                    prefsRepo.setEngineMode(mode)
                    prefs = prefs.copy(engineMode = mode)
                },
                isUpdatingYtDlp = isUpdatingYtDlp,
                updateStatusMessage = updateStatusMessage,
                onManualUpdateYtDlp = {
                    if (isUpdatingYtDlp) return@SecuritySettingsTabContent
                    isUpdatingYtDlp = true
                    updateStatusMessage = "yt-dlp motoru kontrol ediliyor..."
                    scope.launch {
                        val res = YtDlpEngine.manualUpdateYtDlp(context)
                        updateStatusMessage = when (res) {
                            YtDlpUpdateResult.Updated -> "yt-dlp başarıyla güncellendi."
                            YtDlpUpdateResult.AlreadyUpToDate -> "yt-dlp zaten en güncel sürümde."
                            is YtDlpUpdateResult.Failed -> "Güncelleme hatası: ${res.message}"
                        }
                        isUpdatingYtDlp = false
                    }
                }
            )
        }
    }
}

@Composable
private fun DownloadTabContent(
    modifier: Modifier,
    urlInput: String,
    onUrlChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onAnalyzeClick: () -> Unit,
    uiState: DownloadUiState,
    onSelectVideo: (Int) -> Unit,
    onSelectVariant: (String) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRetry: () -> Unit,
    onTryYtDlp: () -> Unit,
    onOpenVideo: (String) -> Unit,
    onResetCard: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PrivacyBadgeRow(text = "Sıfır reklam • Sıfır 3. parti sunucu • Cihaz içi")

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = OledSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "X Video Bağlantısı",
                    style = MaterialTheme.typography.titleMedium
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://x.com/kullanici/status/...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = XBluePrimary,
                        unfocusedBorderColor = OutlineSubtle,
                        focusedContainerColor = OledSurfaceElevated,
                        unfocusedContainerColor = OledSurfaceElevated
                    ),
                    trailingIcon = {
                        if (urlInput.isNotEmpty()) {
                            IconButton(onClick = { onUrlChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Temizle")
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onPasteClick,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OutlineSubtle)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Yapıştır")
                    }

                    Button(
                        onClick = onAnalyzeClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = XBluePrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Analiz Et / İndir", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        DownloadStateCard(
            state = uiState,
            onSelectVideo = onSelectVideo,
            onSelectVariant = onSelectVariant,
            onStartDownload = onStartDownload,
            onCancelDownload = onCancelDownload,
            onRetry = onRetry,
            onTryYtDlp = onTryYtDlp,
            onOpenVideo = onOpenVideo,
            onClose = if (uiState is DownloadUiState.Completed || uiState is DownloadUiState.Ready) onResetCard else null
        )

        // How to use directly from X
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = OledSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "X'te Çıkmadan Direkt İndirme",
                    style = MaterialTheme.typography.titleMedium
                )
                InstructionRow("1", "X'te videonun altındaki Paylaş simgesine dokun.")
                InstructionRow("2", "Açılan menüden \"X Local DL\" uygulamasını seç.")
                InstructionRow("3", "X'te kaldığın yeri kaybetmeden kaliteyi seç ve indir.")
                Text(
                    text = "Videolar doğrudan Movies/XLocalDL klasörüne kaydedilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecurityEmerald
                )
            }
        }
    }
}

@Composable
private fun InstructionRow(step: String, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(XBluePrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelMedium,
                color = XBluePrimary,
                fontWeight = FontWeight.Bold
            )
        }
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun HistoryTabContent(
    modifier: Modifier,
    items: List<DownloadHistoryItem>,
    onOpen: (DownloadHistoryItem) -> Unit,
    onShare: (DownloadHistoryItem) -> Unit,
    onDelete: (DownloadHistoryItem) -> Unit,
    onClearAll: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Yerel İndirme Geçmişi", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Yalnızca bu cihazda saklanır (${items.size})",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (items.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text("Tümünü Temizle", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text("Henüz indirme yok", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "X'ten paylaştığın videolar burada listelenir.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OledSurface,
                        border = BorderStroke(1.dp, OutlineSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.qualityLabel} • ${FormatUtils.formatBytes(item.fileSizeBytes)} • ${item.engineUsed} • ${FormatUtils.formatDate(item.timestampMs)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onOpen(item) },
                                    modifier = Modifier.height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = XBluePrimary)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Aç", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = { onShare(item) },
                                    modifier = Modifier.height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, OutlineSubtle)
                                ) {
                                    Icon(Icons.Rounded.Share, null, Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Paylaş", style = MaterialTheme.typography.labelMedium)
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { onDelete(item) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Listeden Kaldır",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecuritySettingsTabContent(
    modifier: Modifier,
    prefs: AppPreferences,
    onAutoDownloadChange: (Boolean) -> Unit,
    onQualityChange: (QualityPreference) -> Unit,
    onEngineChange: (DownloadEngineMode) -> Unit,
    isUpdatingYtDlp: Boolean,
    updateStatusMessage: String?,
    onManualUpdateYtDlp: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Active security audit card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SecurityEmerald.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, SecurityEmerald.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = SecurityEmerald
                    )
                    Text(
                        text = "Güvenlik Denetimi Kartı",
                        style = MaterialTheme.typography.titleMedium,
                        color = SecurityEmerald
                    )
                }
                SecurityCheckItem("Sadece HTTPS (TLS 1.2+) — şifresiz HTTP kapalı")
                SecurityCheckItem("Alan adı kilidi: yalnızca x.com, twitter.com, t.co, *.twimg.com")
                SecurityCheckItem("İzleme parametreleri (?s=, ?t=) otomatik silinir")
                SecurityCheckItem("Çerez (cookie), X girişi veya Erişilebilirlik izni yok")
                SecurityCheckItem("Reklam, analitik, Firebase ve 3. parti sunucu yok")
                SecurityCheckItem("Bulut yedekleme kapalı (allowBackup=false)")
                SecurityCheckItem("Scoped Storage (MediaStore) — diğer dosyalara erişim yok")
            }
        }

        // Preferences card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = OledSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("İndirme Tercihleri", style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Paylaşımda Otomatik İndir", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Açıkken X'ten paylaşınca onay beklemeden varsayılan kalitede indirir.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = prefs.autoDownloadOnShare,
                        onCheckedChange = onAutoDownloadChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = XBluePrimary)
                    )
                }

                HorizontalDivider(color = OutlineSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Varsayılan Kalite", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QualityPreference.entries.forEach { q ->
                            FilterChip(
                                selected = prefs.qualityPreference == q,
                                onClick = { onQualityChange(q) },
                                label = { Text(q.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = XBluePrimary,
                                    selectedLabelColor = Color.White,
                                    containerColor = OledSurfaceElevated
                                )
                            )
                        }
                    }
                }

                HorizontalDivider(color = OutlineSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("İndirme Motoru", style = MaterialTheme.typography.bodyMedium)
                    DownloadEngineMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = prefs.engineMode == mode,
                                onClick = { onEngineChange(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = XBluePrimary)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                                Text(mode.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // Manual yt-dlp update card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = OledSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Yerel yt-dlp Motoru", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Güvenlik gereği uygulama açılışta asla otomatik güncelleme yapmaz. X video yapısını değiştirirse yalnızca sen istediğinde manuel güncelleyebilirsin.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = onManualUpdateYtDlp,
                    enabled = !isUpdatingYtDlp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OledSurfaceElevated, contentColor = TextPrimary)
                ) {
                    if (isUpdatingYtDlp) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Kontrol ediliyor...")
                    } else {
                        Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("yt-dlp Motorunu Güncelle")
                    }
                }
                if (!updateStatusMessage.isNullOrBlank()) {
                    Text(
                        text = updateStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecurityEmerald
                    )
                }
            }
        }
    }
}

@Composable
private fun SecurityCheckItem(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = SecurityEmerald,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary
        )
    }
}
