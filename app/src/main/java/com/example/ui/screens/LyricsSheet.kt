package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackEntity
import com.example.data.media.LrcLibResponse
import com.example.data.media.LrcLine
import com.example.data.media.LrcParser
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.tabularNumericStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(
    track: TrackEntity?,
    lyrics: LyricsEntity?,
    parsedLines: List<LrcLine>,
    positionMs: Long,
    isFetching: Boolean,
    searchResults: List<LrcLibResponse>,
    onDismiss: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onAutoFetchLrcLib: () -> Unit,
    onSearchLrcLib: (String) -> Unit,
    onApplyCandidate: (LrcLibResponse) -> Unit,
    onSaveManualLyrics: (String, String) -> Unit
) {
    val neo = LocalNeoTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !showEditor && !showSearch) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Synced Lyrics",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = track?.title ?: "No track active",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassButton(onClick = { showSearch = !showSearch; showEditor = false }) {
                        Icon(Icons.Filled.Search, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("LRCLIB", fontSize = 12.sp)
                    }
                    LiquidGlassButton(onClick = { showEditor = !showEditor; showSearch = false }) {
                        Icon(Icons.Filled.Edit, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit", fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (showSearch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                Spacer(Modifier.height(10.dp))
                if (isFetching) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = neo.palette.accent)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(searchResults) { _, item ->
                            LiquidGlassCard(onClick = {
                                onApplyCandidate(item)
                                showSearch = false
                            }) {
                                Column {
                                    Text(
                                        text = "${item.trackName ?: "Unknown"} — ${item.artistName ?: ""}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = buildString {
                                            append(item.albumName ?: "Single")
                                            if (!item.syncedLyrics.isNullOrBlank()) append(" · Synced LRC")
                                            else append(" · Plain")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = neo.palette.accent
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (showEditor) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editSynced,
                        onValueChange = { editSynced = it },
                        label = { Text("Synced LRC ([mm:ss.xx] line)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    OutlinedTextField(
                        value = editPlain,
                        onValueChange = { editPlain = it },
                        label = { Text("Plain Lyrics") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showEditor = false }) { Text("Cancel") }
                        Spacer(Modifier.width(8.dp))
                        LiquidGlassButton(
                            isPrimary = true,
                            onClick = {
                                onSaveManualLyrics(editPlain, editSynced)
                                showEditor = false
                            }
                        ) {
                            Text("Save Lyrics", color = Color.White)
                        }
                    }
                }
            } else if (parsedLines.isNotEmpty()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(parsedLines) { idx, line ->
                        val isActive = idx == activeIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isActive) neo.palette.accent.copy(alpha = 0.16f) else Color.Transparent
                                )
                                .clickable { onSeekTo(line.timeMs) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = LrcParser.formatTimestamp(line.timeMs),
                                style = tabularNumericStyle(
                                    11f,
                                    if (isActive) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.width(46.dp)
                            )
                            Text(
                                text = line.text,
                                style = if (isActive) {
                                    MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = neo.palette.accent
                                    )
                                } else {
                                    MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                    )
                                }
                            )
                        }
                    }
                }
            } else if (!lyrics?.plainLyrics.isNullOrBlank()) {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    item {
                        Text(
                            text = lyrics?.plainLyrics.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Lyrics,
                            contentDescription = null,
                            tint = neo.palette.accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("No lyrics cached for this track", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        LiquidGlassButton(isPrimary = true, onClick = onAutoFetchLrcLib) {
                            if (isFetching) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Filled.CloudDownload, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Fetch Synced Lyrics from LRCLIB", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
