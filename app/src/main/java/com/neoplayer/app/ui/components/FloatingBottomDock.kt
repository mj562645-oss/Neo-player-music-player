package com.neoplayer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.theme.LiveEqualizerBars
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.liquidGlassLensBubble
import kotlin.math.abs
import com.neoplayer.app.ui.theme.autoInk

enum class DockTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    ALBUMS("Albums", Icons.Filled.Album, Icons.Outlined.Album),
    SONGS("Songs", Icons.Filled.MusicNote, Icons.Outlined.MusicNote),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic),
    ARTISTS("Artists", Icons.Filled.People, Icons.Outlined.People),
    SIDE("Side", NeoStudioIcons.SidebarFilled, NeoStudioIcons.SidebarOutline)
}

@Composable
fun UnifiedFloatingBottomDock(
    playbackState: PlaybackUiState,
    showMiniPlayer: Boolean,
    selectedTab: DockTab,
    isDrawerOpen: Boolean = false,
    onSelectTab: (DockTab) -> Unit,
    onOpenDrawer: () -> Unit = {},
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    editorial: Boolean = false,
    onSearch: () -> Unit = {},
    onRadio: () -> Unit = {}, onLibrary: () -> Unit = {}, radioSelected: Boolean = false, librarySelected: Boolean = false,
    onStats: () -> Unit = {}, statsSelected: Boolean = false
) {
    if (editorial) {
        PortraitEditorialDock(playbackState, showMiniPlayer, selectedTab, onSelectTab, onOpenNowPlaying,
            onTogglePlayPause, onNext, onSearch, modifier, onRadio, onLibrary, radioSelected, librarySelected, onStats, statsSelected)
        return
    }
    val neo = LocalNeoTheme.current
    val metrics = LocalScreenMetrics.current
    val track = playbackState.currentTrack
    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val bgScrimColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.38f to bgScrimColor.copy(alpha = 0.55f),
                        1.0f to (if (neo.isDark) Color(0xFF0E0E12) else bgScrimColor).copy(alpha = 0.88f)
                    )
                )
            }
            .padding(horizontal = if (metrics.veryCompactWidth) 8.dp else 14.dp, vertical = 6.dp)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Live Album-Art & Glassmorphic Phaser Mini-Player Pill
            if (showMiniPlayer && track != null) {
                val haptics = LocalHapticFeedback.current
                var pillDragX by remember(track.id) { mutableFloatStateOf(0f) }
                val animatedPillX by animateFloatAsState(
                    targetValue = pillDragX,
                    animationSpec = spring(dampingRatio = 0.74f, stiffness = 460f),
                    label = "pillDragOffset"
                )

                val pillShape = RoundedCornerShape(50)

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationX = animatedPillX
                            alpha = (1f - abs(animatedPillX) / 300f).coerceIn(0.70f, 1f)
                        }
                        .liquidGlass(
                            shape = pillShape,
                            highlightBorder = playbackState.isPlaying,
                            elevated = true
                        )
                        .glassmorphicPhaser(
                            enabled = playbackState.isPlaying,
                            intensity = 0.95f
                        )
                        .pointerInput(track.id) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (pillDragX < -58f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onNext()
                                    } else if (pillDragX > 58f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPrevious()
                                    }
                                    pillDragX = 0f
                                },
                                onDragCancel = { pillDragX = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    pillDragX = (pillDragX + dragAmount * 0.65f).coerceIn(-160f, 160f)
                                }
                            )
                        }
                        .clickable(onClick = onOpenNowPlaying)
                        .background(if (neo.isDark) Color(0xFF18181E).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.78f), pillShape)
                        .testTag("mini_player_bar")
                ) {
                    // On a narrow phone the pill keeps art + title + play; every extra icon is a
                    // few dp stolen from the song title.
                    val showExtendedControls = maxWidth >= 500.dp && !metrics.veryCompactWidth

                    // Subtle live song album art wash inside the pill so it feels alive with the song
                    if (!track.artworkUri.isNullOrBlank()) {
                        AsyncImage(
                            model = track.artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer { alpha = if (neo.isDark) 0.24f else 0.14f }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            neo.chameleonSurfaceTint.copy(alpha = if (neo.isDark) 0.36f else 0.16f),
                                            neo.activeAccent.copy(alpha = if (neo.isDark) 0.14f else 0.06f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.78f, size.height * 0.5f),
                                        radius = size.width * 0.55f
                                    )
                                )
                            }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = if (metrics.veryCompactWidth) 7.dp else 9.dp,
                                end = if (metrics.veryCompactWidth) 8.dp else 14.dp,
                                top = if (metrics.compactWidth) 6.dp else 8.dp,
                                bottom = if (metrics.compactWidth) 6.dp else 8.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val artSize = if (metrics.veryCompactWidth) 40.dp else 48.dp
                        Box(
                            modifier = Modifier.size(artSize),
                            contentAlignment = Alignment.Center
                        ) {
                            NeoAlbumArtwork(
                                artworkUri = track.artworkUri,
                                seed = "${track.album}-${track.artist}",
                                modifier = Modifier.size(artSize - 4.dp),
                                isCircular = true
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.18f),
                                    style = Stroke(width = 1.6.dp.toPx())
                                )
                                if (progress > 0.005f) {
                                    drawArc(
                                        color = neo.activeAccent,
                                        startAngle = -90f,
                                        sweepAngle = 360f * progress,
                                        useCenter = false,
                                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(if (metrics.veryCompactWidth) 8.dp else 12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (playbackState.isPlaying) {
                                    LiveEqualizerBars(
                                        isPlaying = true,
                                        color = neo.activeAccent,
                                        barCount = 3,
                                        barWidth = 2.dp,
                                        modifier = Modifier.height(11.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (showExtendedControls) {
                            IconButton(onClick = onCycleRepeat, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = if (playbackState.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                    contentDescription = "Cycle Repeat",
                                    tint = if (playbackState.repeatMode > 0) neo.activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = if (track.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "Toggle Like",
                                    tint = if (track.isFavourite) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onPrevious, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else {
                            IconButton(onClick = onOpenQueue, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Playing Queue",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(4.dp))

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onTogglePlayPause)
                                .testTag("mini_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (playbackState.isBuffering && !playbackState.isPlaying) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.autoInk,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.autoInk,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        if (showExtendedControls) {
                            IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = "Next",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(onClick = onOpenQueue, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Playing Queue",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Full-Capsule Liquid Glass Bottom Navigation Dock
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bottom_navigation_pill").liquidGlass(
                        shape = RoundedCornerShape(50),
                        elevated = true
                    )
                    .padding(horizontal = if (metrics.veryCompactWidth) 6.dp else 10.dp, vertical = 7.dp)
            ) {
                val wideLabels = maxWidth >= 540.dp && !metrics.compactWidth

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockTab.entries.forEach { tab ->
                        val active = if (tab == DockTab.SIDE) isDrawerOpen else (tab == selectedTab && !isDrawerOpen)

                        if (wideLabels) {
                            val itemMod = if (active) {
                                Modifier.liquidGlassLensBubble(shape = RoundedCornerShape(50))
                            } else {
                                Modifier.clip(RoundedCornerShape(50))
                            }
                            Row(
                                modifier = itemMod
                                    .clickable {
                                        if (tab == DockTab.SIDE) onOpenDrawer()
                                        else onSelectTab(tab)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                                    .testTag("nav_tab_${tab.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (active) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = if (active) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = tab.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        } else {
                            val bubbleSize = when {
                                metrics.veryCompactWidth -> 40.dp
                                metrics.compactWidth -> 43.dp
                                else -> 46.dp
                            }
                            val bubbleMod = if (active) {
                                Modifier
                                    .size(bubbleSize)
                                    .liquidGlassLensBubble(shape = CircleShape)
                            } else {
                                Modifier
                                    .size(bubbleSize)
                                    .clip(CircleShape)
                            }
                            Box(
                                modifier = bubbleMod
                                    .clickable {
                                        if (tab == DockTab.SIDE) onOpenDrawer()
                                        else onSelectTab(tab)
                                    }
                                    .testTag("nav_tab_${tab.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (active) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = if (active) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (metrics.veryCompactWidth) 20.dp else 22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
