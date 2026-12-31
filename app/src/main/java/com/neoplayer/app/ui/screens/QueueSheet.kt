package com.neoplayer.app.ui.screens

import com.neoplayer.app.ui.theme.BrowseBottomSheet

import com.neoplayer.app.ui.theme.LocalPlaybackForeground
import com.neoplayer.app.ui.theme.playbackTextBlend

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.playback.UpcomingQueueEntry
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.LocalNeoTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(playbackState: PlaybackUiState, crossfade: Int, onDismiss: () -> Unit,
    onPlay: (String) -> Unit, onMove: (String, String) -> Unit, onRemove: (String) -> Unit, onClearManual: () -> Unit,
    onTogglePlayPause: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onSeek: (Long) -> Unit,
    onShuffle: () -> Unit, onRepeat: () -> Unit, onVolume: (Float) -> Unit, onLike: () -> Unit,
    onWand: () -> Unit, onCrossfade: () -> Unit, onAutoplay: () -> Unit,
    onLyrics: () -> Unit, onEqualizer: () -> Unit, onMore: () -> Unit,
    embedded: Boolean = false) {

    val content: @Composable () -> Unit = {
        QueueContent(playbackState, crossfade, onDismiss, onPlay, onMove, onRemove, onClearManual,
            onTogglePlayPause, onPrevious, onNext, onSeek, onShuffle, onRepeat, onVolume, onLike,
            onWand, onCrossfade, onAutoplay, onLyrics, onEqualizer, onMore, embedded)
    }
    if (embedded) content() else BrowseBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null, contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }, modifier = Modifier.fillMaxSize()) { content() }
}

@Composable
private fun QueueContent(playbackState: PlaybackUiState, crossfade: Int, onDismiss: () -> Unit,
    onPlay: (String) -> Unit, onMove: (String, String) -> Unit, onRemove: (String) -> Unit, onClearManual: () -> Unit,
    onTogglePlayPause: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onSeek: (Long) -> Unit,
    onShuffle: () -> Unit, onRepeat: () -> Unit, onVolume: (Float) -> Unit, onLike: () -> Unit,
    onWand: () -> Unit, onCrossfade: () -> Unit, onAutoplay: () -> Unit,
    onLyrics: () -> Unit, onEqualizer: () -> Unit, onMore: () -> Unit, embedded: Boolean) {
    val queue = playbackState.queuePresentation
    val track = playbackState.currentTrack
    val list = rememberLazyListState()
    var visible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    LaunchedEffect(list.isScrollInProgress) { if (!embedded && list.isScrollInProgress) visible = false }
    LaunchedEffect(visible, interaction, playbackState.isPlaying) { if (!embedded && visible && playbackState.isPlaying) { delay(5000); visible = false } }
        BoxWithConstraints(Modifier.fillMaxSize()
            .testTag("neo_queue")) {
            val wide = maxWidth >= 700.dp && maxWidth > maxHeight
            val rowPx = with(LocalDensity.current) { 58.dp.toPx() }
            val upcoming = queue.manual + queue.context
            @Composable fun modes() {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Triple("Shuffle", playbackState.shuffleEnabled, onShuffle), Triple("Repeat", playbackState.repeatMode > 0, onRepeat),
                        Triple("Autoplay", playbackState.autoplayEnabled, onAutoplay), Triple("Crossfade", crossfade > 0, onCrossfade)).forEach { (label, selected, click) ->
                        Box(Modifier.weight(1f).height(36.dp).liquidGlass(RoundedCornerShape(18.dp)).background(if (selected) LocalNeoTheme.current.activeAccent.copy(alpha = 0.17f) else Color.Transparent)
                            .clickable(onClick = click), contentAlignment = Alignment.Center) { Text(label, color = if (selected) LocalNeoTheme.current.activeAccent else MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, maxLines = 1) }
                    }
                }
            }
            @Composable fun controls() {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clickable { visible = true; interaction++ }) {
                    NowPlayingControlStack(playbackState, true, true, false, false,
                        onTogglePlayPause, onPrevious, onNext, onSeek, onShuffle, onRepeat, onVolume, dense = true, forceWhite = true)
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Lyrics" to onLyrics, "EQ" to onEqualizer, "Queue" to { if (embedded) onDismiss() else { visible = !visible; interaction++ }; Unit }, "More" to onMore).forEach { (label, click) ->
                            Box(Modifier.weight(1f).height(38.dp).liquidGlass(RoundedCornerShape(19.dp)).clickable(onClick = click), contentAlignment = Alignment.Center) {
                                Text(label, color = if (label == "Queue") LocalNeoTheme.current.activeAccent else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            @Composable fun header() {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.KeyboardArrowDown, "Back to cover") }
                    NeoAlbumArtwork(track?.artworkUri, track?.title.orEmpty(), Modifier.size(40.dp), cornerRadius = 8.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track?.title ?: "Nothing playing", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track?.artist.orEmpty(), modifier = Modifier.playbackTextBlend(LocalPlaybackForeground.current), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (track?.id?.let { it < 0 } == true) "Streaming" else "Local file", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onLike, Modifier.size(36.dp)) { Icon(if (track?.isFavourite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like current track", Modifier.size(20.dp)) }
                    IconButton(onClick = onWand, Modifier.size(36.dp)) { Icon(Icons.Filled.AutoFixHigh, "Fix current track", Modifier.size(20.dp)) }
                }
            }
            @Composable fun feed(modifier: Modifier) {
                Box(modifier.background(Color.Black.copy(alpha = .10f))) {
                    LazyColumn(state = list, modifier = Modifier.fillMaxSize().testTag("upcoming_queue"), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 64.dp)) {
                        item { modes() }
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Queue", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                TextButton(onClick = onClearManual, enabled = queue.manual.isNotEmpty(), modifier = Modifier.testTag("clear_manual_queue")) { Text("Clear") }
                            }
                            if (queue.manual.isEmpty()) Text("Add songs with Play Next or Add to queue", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                        }
                        items(queue.manual, key = { it.token }) { entry -> QueueUpcomingRow(entry, upcoming, rowPx, onPlay, onMove, onRemove) }
                        item {
                            Column(Modifier.padding(top = 22.dp, bottom = 12.dp)) {
                                Text("Continue Playing", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Text(queue.source, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        items(queue.context, key = { it.token }) { entry -> QueueUpcomingRow(entry, upcoming, rowPx, onPlay, onMove, onRemove) }
                        if (queue.context.isEmpty()) item { Text("End of this source", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)) }
                    }
                }
            }
            Column(Modifier.fillMaxSize().then(if (embedded) Modifier else Modifier.statusBarsPadding()).navigationBarsPadding()) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 6.dp).size(36.dp, 4.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), CircleShape))
                if (wide && !embedded) Row(Modifier.fillMaxWidth().weight(1f)) {
                    Column(Modifier.weight(0.42f).fillMaxHeight()) {
                        NeoAlbumArtwork(track?.artworkUri, track?.title.orEmpty(), Modifier.align(Alignment.CenterHorizontally).weight(1f).aspectRatio(1f), cornerRadius = 16.dp)
                        header(); controls()
                    }
                    feed(Modifier.weight(0.58f).fillMaxHeight())
                } else {
                    header()
                    feed(Modifier.weight(1f).fillMaxWidth())
                    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) { controls() }
                    if (!visible && !embedded) TextButton(onClick = { visible = true; interaction++ }, modifier = Modifier.align(Alignment.CenterHorizontally).height(36.dp)) { Text("Show player controls", color = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
}

@Composable
private fun QueueUpcomingRow(entry: UpcomingQueueEntry, all: List<UpcomingQueueEntry>, rowPx: Float,
    onPlay: (String) -> Unit, onMove: (String, String) -> Unit, onRemove: (String) -> Unit) {
    var swipe by remember(entry.token) { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var accumulated by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 80.dp.toPx() }
    Row(Modifier.fillMaxWidth().height(58.dp).graphicsLayer { translationX = swipe }
        .background(if (dragging) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(12.dp))
        .semantics { customActions = listOf(CustomAccessibilityAction("Remove from queue") { onRemove(entry.token); true },
            CustomAccessibilityAction("Move up") { val i = all.indexOf(entry); if (i > 0) onMove(entry.token, all[i - 1].token); true },
            CustomAccessibilityAction("Move down") { val i = all.indexOf(entry); if (i < all.lastIndex) onMove(entry.token, all[i + 1].token); true }) }
        .pointerInput(entry.token) { detectHorizontalDragGestures(onDragEnd = { if (swipe < -threshold) onRemove(entry.token); swipe = 0f }, onDragCancel = { swipe = 0f }) { change, amount -> change.consume(); swipe = (swipe + amount).coerceIn(-threshold * 1.5f, 0f) } }
        .clickable { onPlay(entry.token) }.testTag("queue_occurrence_${entry.token}"), verticalAlignment = Alignment.CenterVertically) {
        NeoAlbumArtwork(entry.track.artworkUri, entry.track.title, Modifier.size(44.dp), cornerRadius = 8.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(entry.track.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.track.artist, modifier = Modifier.playbackTextBlend(LocalPlaybackForeground.current), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Filled.DragHandle, "Long press to reorder", Modifier.size(36.dp).padding(7.dp).pointerInput(entry.token, all) {
            detectDragGesturesAfterLongPress(onDragStart = { dragging = true }, onDragCancel = { dragging = false; accumulated = 0f },
                onDragEnd = { dragging = false; accumulated = 0f }) { change, amount ->
                change.consume(); accumulated += amount.y
                if (kotlin.math.abs(accumulated) >= rowPx) {
                    val section = all.filter { it.manual == entry.manual }
                    val target = (section.indexOf(entry) + if (accumulated > 0) 1 else -1).coerceIn(0, section.lastIndex)
                    if (section[target].token != entry.token) onMove(entry.token, section[target].token)
                    accumulated = 0f
                }
            }
        }, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))
    }
    HorizontalDivider(Modifier.padding(start = 56.dp), thickness = .5.dp, color = Color.White.copy(alpha = .12f))
}
