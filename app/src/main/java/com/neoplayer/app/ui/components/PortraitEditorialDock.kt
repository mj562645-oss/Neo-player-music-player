package com.neoplayer.app.ui.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.theme.*
import kotlinx.coroutines.delay

@Composable
internal fun PortraitEditorialDock(state: PlaybackUiState, showMini: Boolean, selected: DockTab, onTab: (DockTab) -> Unit,
    onExpand: () -> Unit, onPlay: () -> Unit, onNext: () -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier,
    onRadio: () -> Unit = {}, onLibrary: () -> Unit = {}, radioSelected: Boolean = false, librarySelected: Boolean = false,
    onStats: () -> Unit = {}, statsSelected: Boolean = false, onPrevious: () -> Unit = {}) {
    val neo = LocalNeoTheme.current
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    var searchOpen by remember { mutableStateOf(false) }
    // Animate the detached capsule into a search bar, then hand input/results to existing Search.
    LaunchedEffect(searchOpen) { if (searchOpen) { delay(if (neo.reducedMotion) 0 else 240); onSearch() } }
    Box(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,
        MaterialTheme.colorScheme.background.copy(alpha = 0.88f))))
        .navigationBarsPadding().displayCutoutPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showMini && state.currentTrack != null) {
                val track = state.currentTrack
                val swipe = rememberMiniPlayerSwipe(track.id, neo.reducedMotion, onNext, onPrevious)
                Box(Modifier.fillMaxWidth().height(maxOf(52.dp, (30f * fontScale + 16f).dp)).liquidGlass(RoundedCornerShape(26.dp), rimTopAlpha = 0.25f, elevated = true)
                    .then(swipe.gestures).clickable(onClick = onExpand).testTag("mini_player_bar")) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).clipToBounds()) {
                            Row(Modifier.fillMaxWidth().then(swipe.contentMotion).testTag("mini_track_content"),
                                verticalAlignment = Alignment.CenterVertically) {
                                NeoAlbumArtwork(track.artworkUri, track.album, Modifier.size(38.dp), cornerRadius = 10.dp)
                                Spacer(Modifier.width(8.dp))
                                LiveEqualizerBars(state.isPlaying, Modifier.height(12.dp), barWidth = 2.dp, barCount = 3)
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(track.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, fontSize = 11.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (neo.isDark) Color.White else Color.Transparent).clickable(onClick = onPlay)
                            .testTag("mini_play_pause_button"), contentAlignment = Alignment.Center) {
                            Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF121218), modifier = Modifier.size(22.dp))
                        }
                        IconButton(onClick = onNext, modifier = Modifier.size(32.dp).testTag("mini_next_button")) { Icon(Icons.Filled.FastForward, "Next") }
                    }
                    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(1.dp).background(neo.activeAccent))
                }
            }
            AnimatedContent(targetState = searchOpen, transitionSpec = {
                val duration = if (neo.reducedMotion) 0 else 240
                fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))
            }, label = "dockSearchExpansion") { expanded ->
                if (expanded) Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).liquidGlass(RoundedCornerShape(28.dp))
                    .padding(horizontal = 16.dp).testTag("dock_expanded_search"), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null); Spacer(Modifier.width(10.dp)); Text("Search your music")
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).height(maxOf(56.dp, (28f + 28f * fontScale).dp)).liquidGlass(RoundedCornerShape(28.dp), rimTopAlpha = 0.25f, elevated = true).testTag("bottom_navigation_pill").padding(4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf("home" to "Home", "library" to "Library", "radar" to "Radar", "stats" to "Stats").forEach { (key, label) ->
                            val active = when (key) {
                                "radar" -> radioSelected
                                "stats" -> statsSelected
                                "library" -> librarySelected && !radioSelected && !statsSelected
                                else -> !radioSelected && !librarySelected && !statsSelected && selected == DockTab.HOME
                            }
                            val ink = if (active) Color(0xFFFA2D48) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(25.dp))
                                .background(if (active) MaterialTheme.colorScheme.onSurface.copy(alpha = if (neo.isDark) 0.14f else 0.06f) else Color.Transparent)
                                .clickable { when (key) {
                                    "home" -> onTab(DockTab.HOME); "library" -> onLibrary()
                                    "radar" -> onRadio(); else -> onStats()
                                } }.semantics { this.selected = active }.padding(vertical = 4.dp).testTag("nav_tab_$key"),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                OpticalDockIcon(key, ink, Modifier.size(22.dp))
                                Text(label, color = ink, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    IconButton(onClick = { searchOpen = true }, modifier = Modifier.size(56.dp).liquidGlass(CircleShape, rimTopAlpha = 0.25f, elevated = true).testTag("dock_search_button").semantics { contentDescription = "Search" }) {
                        OpticalDockIcon("search", if (neo.isDark) Color.White else Color.Black, Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}
