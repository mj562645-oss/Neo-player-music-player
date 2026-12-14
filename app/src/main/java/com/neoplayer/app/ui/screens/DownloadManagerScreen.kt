package com.neoplayer.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.media.DownloadEntry
import com.neoplayer.app.data.media.DownloadStatus
import com.neoplayer.app.data.media.StorageSummary
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.readableSp

/**
 * Neo Player's own Download Manager: queue, progress, pause/resume, cancel, retry, file size,
 * format, storage information, history and duplicate flags — all inside the app, never handed off
 * to a browser or an external HTTP player.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadManagerScreen(
    entries: List<DownloadEntry>,
    storage: StorageSummary,
    onBack: () -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onRemove: (Long, Boolean) -> Unit,
    onClearFinished: () -> Unit,
    onPlayDownloaded: (Long) -> Unit
) {
    val neo = LocalNeoTheme.current
    val active = entries.filter { it.status.isActive }
    val finished = entries.filter { it.status.isTerminal }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 940.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .liquidGlass(shape = CircleShape, borderWidth = 1.15.dp, elevated = true)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Download Manager",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        "${active.size} active · ${finished.size} in history",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    bottom = LocalScreenMetrics.current.bottomContentPadding()
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LiquidGlassCard(
                        modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.5f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Storage,
                                    contentDescription = null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Storage",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Text(
                                "Downloads: ${storage.usedLabel} · ${storage.completedCount} file(s)",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Free ${storage.freeLabel} of ${storage.totalLabel} on this device",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Saved to Music/NeoPlayer. Files fall back to Download/NeoPlayer when " +
                                    "Android's audio collection rejects the format.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Queue (${active.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (finished.isNotEmpty()) {
                            TextButton(onClick = onClearFinished) {
                                Text("Clear finished", fontSize = 11.5.sp)
                            }
                        }
                    }
                }

                if (active.isEmpty()) {
                    item {
                        LiquidGlassCard {
                            Text(
                                "Nothing downloading right now. Deezer previews stream in-app and are " +
                                    "never saved, so this list fills up only from your own files.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(active, key = { "dl-${it.id}" }) { entry ->
                        DownloadRow(
                            entry = entry,
                            onPause = { onPause(entry.id) },
                            onResume = { onResume(entry.id) },
                            onCancel = { onCancel(entry.id) },
                            onRetry = { onRetry(entry.id) },
                            onRemove = { delete -> onRemove(entry.id, delete) },
                            onPlay = { onPlayDownloaded(entry.id) }
                        )
                    }
                }

                if (finished.isNotEmpty()) {
                    item {
                        Text(
                            "History (${finished.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    items(finished, key = { "hist-${it.id}" }) { entry ->
                        DownloadRow(
                            entry = entry,
                            onPause = { onPause(entry.id) },
                            onResume = { onResume(entry.id) },
                            onCancel = { onCancel(entry.id) },
                            onRetry = { onRetry(entry.id) },
                            onRemove = { delete -> onRemove(entry.id, delete) },
                            onPlay = { onPlayDownloaded(entry.id) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadRow(
    entry: DownloadEntry,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: (Boolean) -> Unit,
    onPlay: () -> Unit
) {
    val neo = LocalNeoTheme.current
    val failed = entry.status == DownloadStatus.FAILED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NeoAlbumArtwork(
                artworkUri = entry.artworkUrl,
                seed = "${entry.title}-${entry.artist}",
                modifier = Modifier.size(46.dp),
                cornerRadius = 10.dp
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    entry.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            when (entry.status) {
                DownloadStatus.RUNNING, DownloadStatus.QUEUED -> IconButton(onClick = onPause) {
                    Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = neo.activeAccent)
                }
                DownloadStatus.PAUSED -> IconButton(onClick = onResume) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Resume", tint = neo.activeAccent)
                }
                DownloadStatus.FAILED -> IconButton(onClick = onRetry) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Retry", tint = neo.activeAccent)
                }
                DownloadStatus.COMPLETED -> IconButton(onClick = onPlay) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "Play", tint = Color(0xFF30D158))
                }
                DownloadStatus.CANCELLED -> IconButton(onClick = onRetry) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Retry", tint = neo.activeAccent)
                }
            }
            if (entry.status.isActive) {
                IconButton(onClick = onCancel) {
                    Icon(
                        Icons.Filled.Cancel,
                        contentDescription = "Cancel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                IconButton(onClick = { onRemove(false) }) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Remove from history",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (entry.status == DownloadStatus.RUNNING || entry.status == DownloadStatus.PAUSED) {
            // A real determinate bar: pausing freezes it at the reached percentage instead of
            // removing it, so the user can see how far the resume will continue from.
            LinearProgressIndicator(
                progress = { (entry.progressPercent / 100f).coerceIn(0.02f, 1f) },
                color = if (entry.status == DownloadStatus.PAUSED) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    neo.activeAccent
                },
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            statusChip(entry.statusMessage.take(60))
            if (entry.sizeLabel.isNotBlank()) statusChip(entry.sizeLabel)
            statusChip(entry.formatLabel)
            if (entry.providerName.isNotBlank()) statusChip(entry.providerName)
            if (entry.licenseLabel.isNotBlank()) statusChip(entry.licenseLabel.take(48))
            if (entry.isDuplicate) statusChip("Already in library")
            if (entry.status == DownloadStatus.COMPLETED) statusChip(entry.collectionLabel)
        }

        if (failed && entry.errorMessage.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = neo.palette.accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    entry.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = neo.palette.accent
                )
            }
        }

        if (entry.status == DownloadStatus.COMPLETED && entry.savedFileName.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${entry.collectionLabel}/${entry.savedFileName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassButton(
                    onClick = { onRemove(true) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Delete file", fontSize = 10.5.sp)
                }
            }
        }
    }
}

@Composable
private fun statusChip(text: String) {
    LiquidGlassChip(selected = false, insideCapsuleTrack = true, onClick = {}) {
        Text(text, fontSize = readableSp(10f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
