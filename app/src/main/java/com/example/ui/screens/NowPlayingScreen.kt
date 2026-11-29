package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import com.example.data.local.TrackEntity
import com.example.data.media.LrcParser
import com.example.playback.PlaybackUiState
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.AmbientChromaticCanvas
import com.example.ui.theme.ArtworkMode
import com.example.ui.theme.GlassmorphicPhaserHalo
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.GlassStyle
import com.example.ui.theme.liquidGlass
import com.example.ui.theme.tabularNumericStyle

@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    showRemainingTime: Boolean,
    artworkMode: ArtworkMode,
    onToggleArtworkMode: () -> Unit,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEditMetadata: (TrackEntity) -> Unit,
    onOpenAudioOutput: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    val neo = LocalNeoTheme.current
    val track = playbackState.currentTrack
    var showMoreMenu by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val haptics = LocalHapticFeedback.current
    var swipeDragX by remember(track?.id) { mutableFloatStateOf(0f) }
    val animatedSwipeX by animateFloatAsState(
        targetValue = swipeDragX,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
        label = "nowPlayingSwipeX"
    )

    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val currentFraction = if (isScrubbing) scrubFraction else (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPositionMs = if (isScrubbing) (scrubFraction * duration).toLong() else playbackState.positionMs

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(track?.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (swipeDragX < -85f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        } else if (swipeDragX > 85f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        }
                        swipeDragX = 0f
                    },
                    onDragCancel = { swipeDragX = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        swipeDragX = (swipeDragX + dragAmount * 0.7f).coerceIn(-220f, 220f)
                    }
                )
            }
    ) {
        AmbientChromaticCanvas(
            modifier = Modifier.fillMaxSize(),
            artworkUri = track?.artworkUri,
            forceNowPlayingArtwork = true
        )
        // Preserve adaptive artwork colours while keeping the reference's dark cinematic contrast.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF071018).copy(alpha = 0.24f),
                        0.48f to Color.Transparent,
                        1f to Color(0xFF031014).copy(alpha = 0.58f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .liquidGlass(shape = CircleShape)
                        .clickable(onClick = onDismiss)
                        .testTag("now_playing_collapse_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Collapse Now Playing",
                        tint = Color.White
                    )
                }

                Text(
                    text = track?.album ?: "Neo Player",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                )

                Box {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .liquidGlass(shape = CircleShape)
                            .clickable { showMoreMenu = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreHoriz,
                            contentDescription = "Track Options",
                            tint = Color.White
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (artworkMode == ArtworkMode.ALBUM_COVER) "Switch to Spinning Vinyl" else "Switch to Album Cover") },
                            leadingIcon = { Icon(Icons.Filled.Album, null) },
                            onClick = { showMoreMenu = false; onToggleArtworkMode() }
                        )
                        if (track != null) {
                            DropdownMenuItem(
                                text = { Text("Edit Tags & Cover Art") },
                                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                onClick = { showMoreMenu = false; onOpenEditMetadata(track) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Audio Output Device") },
                            leadingIcon = { Icon(Icons.Filled.Cast, null) },
                            onClick = { showMoreMenu = false; onOpenAudioOutput() }
                        )
                        DropdownMenuItem(
                            text = { Text("Speed & Sleep Timer") },
                            leadingIcon = { Icon(Icons.Filled.Bedtime, null) },
                            onClick = { showMoreMenu = false; onOpenEqualizer() }
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.55f))

            // Cover Art or Spinning Vinyl with live swipe follow
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .widthIn(max = 320.dp)
                    .aspectRatio(1f)
                    .liquidGlass(
                        shape = RoundedCornerShape(30.dp),
                        style = GlassStyle.CLEAR,
                        highlightBorder = true
                    )
                    .padding(5.dp)
                    .graphicsLayer {
                        translationX = animatedSwipeX
                        rotationZ = (animatedSwipeX / 28f).coerceIn(-7f, 7f)
                        alpha = (1f - abs(animatedSwipeX) / 420f).coerceIn(0.65f, 1f)
                    },
                contentAlignment = Alignment.Center
            ) {
                GlassmorphicPhaserHalo(
                    isPlaying = playbackState.isPlaying,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.15f
                            scaleY = 1.15f
                        }
                )
                if (artworkMode == ArtworkMode.SPINNING_VINYL) {
                    SpinningVinylView(
                        artworkUri = track?.artworkUri,
                        seed = track?.album ?: "Vinyl",
                        isPlaying = playbackState.isPlaying && !neo.reducedMotion,
                        accentColor = neo.palette.accent,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    NeoAlbumArtwork(
                        artworkUri = track?.artworkUri,
                        seed = "${track?.album ?: "Neo"}-${track?.artist ?: "Player"}",
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(24.dp, RoundedCornerShape(26.dp)),
                        cornerRadius = 26.dp
                    )
                }
            }

            Spacer(Modifier.weight(0.55f))

            // Track Info + Like & Menu
            val codecLabel = remember(track?.mimeType) {
                val m = track?.mimeType.orEmpty()
                when {
                    m.contains("flac", true) -> "FLAC"
                    m.contains("mp4", true) || m.contains("m4a", true) -> "M4A"
                    m.contains("wav", true) -> "WAV"
                    m.contains("ogg", true) -> "OGG"
                    else -> "MP3"
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(24.dp), style = GlassStyle.FROSTED)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track?.title ?: "No Track Selected",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (track != null) "${track.artist} · $codecLabel" else "Scan or pick songs to play",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .liquidGlass(shape = CircleShape)
                        .clickable(onClick = onToggleLike)
                        .testTag("now_playing_like_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (track?.isFavourite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Like Track",
                        tint = if (track?.isFavourite == true) neo.palette.accent else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .liquidGlass(shape = CircleShape)
                        .clickable {
                            if (track != null) onOpenEditMetadata(track)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreHoriz,
                        contentDescription = "Edit Track Metadata",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Seek Slider & Tabular Timestamps
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(22.dp), style = GlassStyle.CLEAR)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
            Slider(
                value = currentFraction,
                onValueChange = {
                    isScrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    onSeekTo((scrubFraction * duration).toLong())
                    isScrubbing = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("now_playing_seek_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = LrcParser.formatTimestamp(displayPositionMs),
                    style = tabularNumericStyle(12f, Color.White.copy(alpha = 0.72f))
                )
                Text(
                    text = if (showRemainingTime) {
                        LrcParser.formatSignedRemaining(displayPositionMs, duration)
                    } else {
                        LrcParser.formatTimestamp(duration)
                    },
                    style = tabularNumericStyle(12f, Color.White.copy(alpha = 0.72f))
                )
            }

            }

            Spacer(Modifier.height(12.dp))

            // Transport Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(28.dp), style = GlassStyle.FROSTED)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier
                        .size(48.dp)
                        .liquidGlass(shape = CircleShape, style = if (playbackState.shuffleEnabled) GlassStyle.TINTED else GlassStyle.CLEAR)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Toggle Shuffle",
                        tint = if (playbackState.shuffleEnabled) neo.palette.accent else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .size(52.dp)
                        .liquidGlass(shape = CircleShape, style = GlassStyle.CLEAR)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous Track",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                val playScale by animateFloatAsState(
                    targetValue = if (playbackState.isPlaying) 1.0f else 0.96f,
                    animationSpec = spring(),
                    label = "playScale"
                )
                Box(
                    modifier = Modifier
                        .size((68 * playScale).dp)
                        .liquidGlass(
                            shape = CircleShape,
                            style = GlassStyle.TINTED,
                            highlightBorder = true
                        )
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("now_playing_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier
                        .size(52.dp)
                        .liquidGlass(shape = CircleShape, style = GlassStyle.CLEAR)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next Track",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .liquidGlass(
                            shape = CircleShape,
                            style = if (playbackState.repeatMode > 0) GlassStyle.TINTED else GlassStyle.CLEAR
                        )
                        .clickable(onClick = onCycleRepeat),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "Cycle Repeat",
                        tint = if (playbackState.repeatMode > 0) neo.palette.accent else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Volume Control Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(20.dp), style = GlassStyle.CLEAR)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Volume",
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = playbackState.mediaVolumeRatio,
                    onValueChange = onVolumeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            // Bottom Quick Utility Row: Lyrics | EQ | Queue | More
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(22.dp), style = GlassStyle.FROSTED)
                    .padding(7.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                UtilityPill(
                    icon = Icons.Filled.Lyrics,
                    label = "Lyrics",
                    onClick = onOpenLyrics,
                    modifier = Modifier.weight(1f).testTag("now_playing_lyrics_btn")
                )
                UtilityPill(
                    icon = Icons.Filled.Equalizer,
                    label = "EQ",
                    onClick = onOpenEqualizer,
                    modifier = Modifier.weight(1f).testTag("now_playing_eq_btn")
                )
                UtilityPill(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    label = "Queue",
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f).testTag("now_playing_queue_btn")
                )
                UtilityPill(
                    icon = Icons.Filled.Speed,
                    label = if (playbackState.sleepRemainingSeconds > 0) {
                        "${playbackState.sleepRemainingSeconds / 60}m"
                    } else if (playbackState.playbackSpeed != 1.0f) {
                        "${playbackState.playbackSpeed}x"
                    } else {
                        "More"
                    },
                    onClick = { showMoreMenu = true },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun UtilityPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                style = GlassStyle.CLEAR
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1
        )
    }
}

@Composable
private fun SpinningVinylView(
    artworkUri: String?,
    seed: String,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "vinylSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinylAngle"
    )
    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 24f else 4f,
        animationSpec = spring(),
        label = "tonearmAngle"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize(0.92f)
                .rotate(if (isPlaying) spinAngle else 0f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1F2129), Color(0xFF0A0B0E), Color(0xFF1A1C24))
                    )
                )
                .border(2.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                listOf(0.86f, 0.74f, 0.62f, 0.50f).forEach { factor ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.08f),
                        radius = r * factor,
                        style = Stroke(width = 1.5f)
                    )
                }
            }

            NeoAlbumArtwork(
                artworkUri = artworkUri,
                seed = seed,
                modifier = Modifier
                    .fillMaxSize(0.42f)
                    .border(2.dp, accentColor.copy(alpha = 0.65f), CircleShape),
                isCircular = true
            )

            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0B0C10))
                    .border(2.dp, Color.White.copy(alpha = 0.4f), CircleShape)
            )
        }

        // Tonearm overlay
        Canvas(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(110.dp)
        ) {
            val pivot = Offset(size.width * 0.82f, size.height * 0.18f)
            val rad = Math.toRadians(tonearmAngle.toDouble() + 110.0)
            val tip = Offset(
                x = pivot.x + (size.width * 0.72f * kotlin.math.cos(rad)).toFloat(),
                y = pivot.y + (size.height * 0.72f * kotlin.math.sin(rad)).toFloat()
            )
            drawCircle(color = Color.White.copy(alpha = 0.75f), radius = 10f, center = pivot)
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = pivot,
                end = tip,
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
            drawCircle(color = accentColor, radius = 7f, center = tip)
        }
    }
}
