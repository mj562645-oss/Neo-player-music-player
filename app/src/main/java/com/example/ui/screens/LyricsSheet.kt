package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackEntity
import com.example.data.media.LrcLibResponse
import com.example.data.media.LrcLine
import com.example.data.media.LrcParser
import com.example.playback.PlaybackUiState
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.AmbientChromaticCanvas
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.liquidGlass
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.tabularNumericStyle

@Composable
fun LyricsSheet(
    track: TrackEntity?,
    lyrics: LyricsEntity?,
    parsedLines: List<LrcLine>,
    positionMs: Long,
    playbackState: PlaybackUiState,
    isFetching: Boolean,
    searchResults: List<LrcLibResponse>,
    onDismiss: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onAutoFetchLrcLib: () -> Unit,
    onSearchLrcLib: (String) -> Unit,
    onApplyCandidate: (LrcLibResponse) -> Unit,
    onSaveManualLyrics: (String, String) -> Unit
) {
    val neo = LocalNeoTheme.current
    val listState = rememberLazyListState()
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember(track?.id) {
        mutableStateOf("${track?.title.orEmpty()} ${track?.artist.orEmpty()}".trim())
    }
    var showEditor by remember { mutableStateOf(false) }
    var editSynced by remember(lyrics) { mutableStateOf(lyrics?.syncedLrc.orEmpty()) }
    var editPlain by remember(lyrics) { mutableStateOf(lyrics?.plainLyrics.orEmpty()) }
    val activeIndex = remember(parsedLines, positionMs) {
        LrcParser.findActiveIndex(parsedLines, positionMs)
    }
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !showEditor && !showSearch) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            AmbientChromaticCanvas(
                modifier = Modifier.fillMaxSize(),
                artworkUri = track?.artworkUri,
                forceNowPlayingArtwork = true
            )
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassIcon(Icons.Filled.KeyboardArrowDown, "Close lyrics", onDismiss)
                    Text(
                        "Synchronized Lyrics",
                        modifier = Modifier.weight(1f),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                    GlassIcon(Icons.Filled.MoreHoriz, "Lyrics options", onClick = { showSearch = !showSearch })
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .liquidGlass(shape = RoundedCornerShape(22.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoAlbumArtwork(
                        artworkUri = track?.artworkUri,
                        seed = "${track?.album ?: "Neo"}-${track?.artist ?: "Player"}",
                        modifier = Modifier.size(54.dp),
                        cornerRadius = 13.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            track?.title ?: "No track active",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${track?.artist.orEmpty()} · ${track?.album.orEmpty()}",
                            color = Color.White.copy(alpha = 0.62f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassIcon(
                        if (track?.isFavourite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        "Track favourite",
                        onToggleLike
                    )
                    GlassIcon(Icons.Filled.Close, "Close lyrics", onDismiss)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(26.dp))
                        .liquidGlass(shape = RoundedCornerShape(26.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(26.dp))
                        .padding(16.dp)
                ) {
                    if (showSearch) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search LRCLIB") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            LiquidGlassButton(isPrimary = true, onClick = { onSearchLrcLib(searchQuery) }) {
                                Text("Find", color = Color.White)
                            }
                        }
                    } else if (showEditor) {
                        OutlinedTextField(
                            value = editSynced,
                            onValueChange = { editSynced = it },
                            label = { Text("Synced LRC ([mm:ss.xx] line)") },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editPlain,
                            onValueChange = { editPlain = it },
                            label = { Text("Plain lyrics") },
                            modifier = Modifier.fillMaxWidth().height(110.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { showEditor = false }) { Text("Cancel") }
                            LiquidGlassButton(isPrimary = true, onClick = {
                                onSaveManualLyrics(editPlain, editSynced)
                                showEditor = false
                            }) { Text("Save", color = Color.White) }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                "Synchronized LRC · Tap a line to seek",
                                color = Color.White.copy(alpha = 0.58f),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            MiniAction("Refresh", Icons.Filled.Refresh, onAutoFetchLrcLib)
                            MiniAction("Matches", Icons.Filled.Search) { showSearch = true }
                            MiniAction("Import", Icons.Filled.Upload) { showEditor = true }
                            MiniAction("Edit", Icons.Filled.Edit) { showEditor = true }
                        }
                        Spacer(Modifier.height(14.dp))
                        if (showSearch && isFetching) {
                            CircularProgressIndicator(color = neo.palette.accent)
                        } else if (showSearch && searchResults.isNotEmpty()) {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(searchResults) { _, item ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .clickable {
                                                onApplyCandidate(item)
                                                showSearch = false
                                            }
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            "${item.trackName ?: "Unknown"} — ${item.artistName.orEmpty()}",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            item.albumName ?: "Single",
                                            color = neo.palette.accent,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        } else if (parsedLines.isNotEmpty()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(parsedLines) { index, line ->
                                    val active = index == activeIndex
                                    Text(
                                        text = line.text,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(
                                                if (active) Color.White.copy(alpha = 0.13f)
                                                else Color.Transparent
                                            )
                                            .clickable { onSeekTo(line.timeMs) }
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        color = when {
                                            active -> Color.White
                                            index < activeIndex -> Color.White.copy(alpha = 0.40f)
                                            else -> Color.White.copy(alpha = 0.72f)
                                        },
                                        fontSize = if (active) 20.sp else 17.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        lineHeight = if (active) 28.sp else 24.sp
                                    )
                                }
                            }
                        } else if (!lyrics?.plainLyrics.isNullOrBlank()) {
                            LazyColumn(modifier = Modifier.weight(1f)) {
                                item {
                                    Text(
                                        lyrics?.plainLyrics.orEmpty(),
                                        color = Color.White.copy(alpha = 0.82f),
                                        fontSize = 17.sp,
                                        lineHeight = 28.sp
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.CloudDownload, null, tint = neo.palette.accent, modifier = Modifier.size(42.dp))
                                    Spacer(Modifier.height(10.dp))
                                    Text("No lyrics cached for this track", color = Color.White)
                                    Spacer(Modifier.height(10.dp))
                                    LiquidGlassButton(isPrimary = true, onClick = onAutoFetchLrcLib) {
                                        if (isFetching) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White)
                                        else Text("Fetch synchronized lyrics", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .liquidGlass(shape = RoundedCornerShape(24.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Slider(
                        value = progress,
                        onValueChange = { onSeekTo((it * duration).toLong()) },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(LrcParser.formatTimestamp(positionMs), style = tabularNumericStyle(11f, Color.White.copy(alpha = 0.65f)))
                        Text(LrcParser.formatSignedRemaining(positionMs, duration), style = tabularNumericStyle(11f, Color.White.copy(alpha = 0.65f)))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        GlassIcon(Icons.Filled.Equalizer, "Equalizer", onOpenEqualizer)
                        GlassIcon(Icons.Filled.Shuffle, "Shuffle", onToggleShuffle)
                        GlassIcon(Icons.Filled.SkipPrevious, "Previous track", onPrevious)
                        GlassIcon(
                            if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (playbackState.isPlaying) "Pause" else "Play",
                            onTogglePlayPause,
                            primary = true
                        )
                        GlassIcon(Icons.Filled.SkipNext, "Next track", onNext)
                        GlassIcon(
                            if (playbackState.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            "Repeat",
                            onCycleRepeat,
                            active = playbackState.repeatMode > 0
                        )
                        GlassIcon(Icons.Filled.QueueMusic, "Queue", onOpenQueue)
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    active: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(if (primary) 58.dp else 42.dp)
            .clip(CircleShape)
            .background(
                when {
                    primary -> Color.White
                    active -> Color(0xFF8D1748).copy(alpha = 0.72f)
                    else -> Color.White.copy(alpha = 0.07f)
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (primary) Color(0xFF10151B) else Color.White,
            modifier = Modifier.size(if (primary) 30.dp else 20.dp)
        )
    }
}

@Composable
private fun MiniAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.075f))
            .border(1.dp, Color.White.copy(alpha = 0.17f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}
