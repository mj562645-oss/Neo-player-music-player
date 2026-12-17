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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    onExpand: () -> Unit, onPlay: () -> Unit, onNext: () -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val neo = LocalNeoTheme.current
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    var searchOpen by remember { mutableStateOf(false) }
    // Animate the detached capsule into a search bar, then hand input/results to existing Search.
    LaunchedEffect(searchOpen) { if (searchOpen) { delay(if (neo.reducedMotion) 0 else 240); onSearch() } }
    Box(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,
        (if (neo.isDark) Color(0xFF0E0E12) else MaterialTheme.colorScheme.background).copy(alpha = 0.90f))))
        .navigationBarsPadding().displayCutoutPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showMini && state.currentTrack != null) {
                val track = state.currentTrack
                Box(Modifier.fillMaxWidth().height(maxOf(56.dp, (30f * fontScale + 16f).dp)).liquidGlass(RoundedCornerShape(28.dp))
                    .clickable(onClick = onExpand).testTag("mini_player_bar")) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        NeoAlbumArtwork(track.artworkUri, track.album, Modifier.size(40.dp), cornerRadius = 8.dp)
                        Spacer(Modifier.width(8.dp))
                        LiveEqualizerBars(state.isPlaying, Modifier.height(12.dp), barWidth = 2.dp, barCount = 3)
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(track.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, fontSize = 11.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White).clickable(onClick = onPlay)
                            .testTag("mini_play_pause_button"), contentAlignment = Alignment.Center) {
                            Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF121218), modifier = Modifier.size(22.dp))
                        }
                        IconButton(onClick = onNext, modifier = Modifier.size(32.dp).testTag("mini_next_button")) { Icon(Icons.Filled.SkipNext, "Next") }
                    }
                    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(1.dp).background(neo.activeAccent))
                }
            }
            AnimatedContent(targetState = searchOpen, transitionSpec = {
                val duration = if (neo.reducedMotion) 0 else 240
                fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))
            }, label = "dockSearchExpansion") { expanded ->
                if (expanded) Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).liquidGlass(RoundedCornerShape(27.dp))
                    .padding(horizontal = 16.dp).testTag("dock_expanded_search"), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null); Spacer(Modifier.width(10.dp)); Text("Search your music")
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).height(maxOf(54.dp, (34f + 12f * fontScale).dp)).liquidGlass(RoundedCornerShape(27.dp)).padding(4.dp)
                        .testTag("bottom_navigation_pill"), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(DockTab.HOME, DockTab.SONGS, DockTab.ALBUMS, DockTab.PLAYLISTS).forEach { tab ->
                            val active = selected == tab
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(23.dp))
                                .background(if (active) neo.activeAccent.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable { onTab(tab) }.padding(vertical = 4.dp).testTag("nav_tab_${tab.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(if (active) tab.selectedIcon else tab.unselectedIcon, tab.label, Modifier.size(18.dp),
                                    tint = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (tab == DockTab.SONGS) "Tracks" else tab.label, fontSize = 9.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    IconButton(onClick = { searchOpen = true }, modifier = Modifier.size(54.dp).liquidGlass(CircleShape).testTag("dock_search_button")) {
                        Icon(Icons.Filled.Search, "Search")
                    }
                }
            }
        }
    }
}
