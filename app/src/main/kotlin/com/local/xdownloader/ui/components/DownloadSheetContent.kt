package com.local.xdownloader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.xdownloader.model.DownloadProgress
import com.local.xdownloader.model.EngineSource
import com.local.xdownloader.model.SavedFileResult
import com.local.xdownloader.model.TweetMediaResult
import com.local.xdownloader.model.VideoVariant
import com.local.xdownloader.ui.theme.ErrorRose
import com.local.xdownloader.ui.theme.OledSurface
import com.local.xdownloader.ui.theme.OledSurfaceElevated
import com.local.xdownloader.ui.theme.OutlineSubtle
import com.local.xdownloader.ui.theme.SecurityEmerald
import com.local.xdownloader.ui.theme.TextSecondary
import com.local.xdownloader.ui.theme.XBluePrimary
import com.local.xdownloader.ui.util.FormatUtils

sealed class DownloadUiState {
    data object Idle : DownloadUiState()
    data class Analyzing(val message: String) : DownloadUiState()
    data class Ready(
        val media: TweetMediaResult,
        val selectedVideoIndex: Int = 0,
        val selectedVariantId: String? = null
    ) : DownloadUiState()
    data class Downloading(
        val media: TweetMediaResult,
        val variant: VideoVariant,
        val progress: DownloadProgress
    ) : DownloadUiState()
    data class Completed(
        val media: TweetMediaResult,
        val variant: VideoVariant,
        val saved: SavedFileResult
    ) : DownloadUiState()
    data class Error(
        val message: String,
        val canTryYtDlp: Boolean = true
    ) : DownloadUiState()
}

@Composable
fun PrivacyBadgeRow(
    modifier: Modifier = Modifier,
    text: String = "İzleme linki temizlendi • %100 Yerel"
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = SecurityEmerald.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, SecurityEmerald.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = SecurityEmerald,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = SecurityEmerald
            )
        }
    }
}

@Composable
fun EngineBadge(source: EngineSource) {
    val bg = if (source == EngineSource.SYNDICATION) {
        XBluePrimary.copy(alpha = 0.16f)
    } else {
        SecurityEmerald.copy(alpha = 0.16f)
    }
    val fg = if (source == EngineSource.SYNDICATION) XBluePrimary else SecurityEmerald
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = source.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun DownloadStateCard(
    state: DownloadUiState,
    onSelectVideo: (Int) -> Unit,
    onSelectVariant: (String) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRetry: () -> Unit,
    onTryYtDlp: () -> Unit,
    onOpenVideo: (String) -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (state is DownloadUiState.Idle) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = OledSurface,
        border = BorderStroke(1.dp, OutlineSubtle)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PrivacyBadgeRow()

            when (state) {
                DownloadUiState.Idle -> Unit

                is DownloadUiState.Analyzing -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = XBluePrimary,
                            strokeWidth = 3.dp
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Video analiz ediliyor",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                is DownloadUiState.Ready -> {
                    val safeIndex = state.selectedVideoIndex.coerceIn(0, state.media.videos.lastIndex)
                    val videoItem = state.media.videos[safeIndex]
                    val selectedVariant = videoItem.variants.firstOrNull { it.id == state.selectedVariantId }
                        ?: videoItem.variants.first()

                    TweetHeaderBlock(state.media, FormatUtils.formatDuration(videoItem.durationSec))

                    if (state.media.videos.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Gönderide ${state.media.videos.size} video bulundu",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.media.videos.forEachIndexed { idx, _ ->
                                    FilterChip(
                                        selected = idx == safeIndex,
                                        onClick = { onSelectVideo(idx) },
                                        label = { Text("Video ${idx + 1}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = XBluePrimary.copy(alpha = 0.2f),
                                            selectedLabelColor = XBluePrimary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Kalite Seçimi",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            videoItem.variants.forEach { variant ->
                                FilterChip(
                                    selected = variant.id == selectedVariant.id,
                                    onClick = { onSelectVariant(variant.id) },
                                    label = { Text(variant.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XBluePrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = OledSurfaceElevated
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onStartDownload,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = XBluePrimary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "İndir (${selectedVariant.label})",
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (onClose != null) {
                            OutlinedButton(
                                onClick = onClose,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, OutlineSubtle)
                            ) {
                                Text("Kapat")
                            }
                        }
                    }
                }

                is DownloadUiState.Downloading -> {
                    TweetHeaderBlock(state.media, null)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.progress.statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "%${state.progress.percent}",
                                style = MaterialTheme.typography.labelMedium,
                                color = XBluePrimary
                            )
                        }

                        if (state.progress.percent > 0) {
                            LinearProgressIndicator(
                                progress = { state.progress.percent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = XBluePrimary,
                                trackColor = OledSurfaceElevated
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = XBluePrimary,
                                trackColor = OledSurfaceElevated
                            )
                        }

                        if (state.progress.downloadedBytes > 0L) {
                            val totalLabel = if (state.progress.totalBytes > 0L) {
                                " / ${FormatUtils.formatBytes(state.progress.totalBytes)}"
                            } else {
                                ""
                            }
                            Text(
                                text = "${FormatUtils.formatBytes(state.progress.downloadedBytes)}$totalLabel • Kalite: ${state.variant.label}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRose)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("İptal")
                    }
                }

                is DownloadUiState.Completed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(SecurityEmerald.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = SecurityEmerald,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Galeriye kaydedildi",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Movies/XLocalDL • ${FormatUtils.formatBytes(state.saved.fileSizeBytes)} • ${state.variant.label}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onOpenVideo(state.saved.contentUri) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SecurityEmerald, contentColor = Color(0xFF032116))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Videoyu Aç", fontWeight = FontWeight.SemiBold)
                        }

                        if (onClose != null) {
                            OutlinedButton(
                                onClick = onClose,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, OutlineSubtle)
                            ) {
                                Text("Kapat")
                            }
                        }
                    }
                }

                is DownloadUiState.Error -> {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = ErrorRose,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "İşlem başarısız oldu",
                                style = MaterialTheme.typography.titleMedium,
                                color = ErrorRose
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = XBluePrimary)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tekrar Dene")
                        }
                        if (state.canTryYtDlp) {
                            OutlinedButton(
                                onClick = onTryYtDlp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SecurityEmerald.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SecurityEmerald)
                            ) {
                                Text("yt-dlp Dene", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TweetHeaderBlock(
    media: TweetMediaResult,
    durationLabel: String?
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val authorText = when {
                !media.authorHandle.isNullOrBlank() -> "@${media.authorHandle.removePrefix("@")}"
                !media.authorName.isNullOrBlank() -> media.authorName
                else -> "X Gönderisi"
            }
            Text(
                text = authorText,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            EngineBadge(source = media.engineUsed)
        }

        if (!media.snippet.isNullOrBlank()) {
            Text(
                text = media.snippet,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (durationLabel != null) {
            Text(
                text = "Süre: $durationLabel",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
    }
}
