package com.neoplayer.app.ui.screens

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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.components.FluidTrackSlider
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.NeoStudioIcons
import com.neoplayer.app.ui.theme.AmbientChromaticCanvas
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.tabularNumericStyle
import com.neoplayer.app.ui.theme.autoInk
import kotlin.math.abs
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.AutoFixHigh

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
    onOpenTrackOptions: () -> Unit,
    /** One tap: look the track up and fix it. The result is announced by the shell. */
    onAutoFix: () -> Unit = {},
    /** Long press: the undo and the manual search, without cluttering the tap. */
    onOpenFixSheet: () -> Unit = {},
    isAutoFixing: Boolean = false,
    canUndoFix: Boolean = false,
    onOpenEditMetadata: (TrackEntity) -> Unit,
    onOpenAudioOutput: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    val neo = LocalNeoTheme.current
    val track = playbackState.currentTrack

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
    val currentFraction = if (isScrubbing) {
        scrubFraction
    } else {
        (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }
    val displayPositionMs = if (isScrubbing) {
        (scrubFraction * duration).toLong()
    } else {
        playbackState.positionMs
    }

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
        if (track != null && track.artworkUri.isNullOrBlank()) {
            NeoAlbumArtwork(
                artworkUri = null,
                seed = "${track.album}-${track.artist}",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = 0.72f
                        scaleX = 1.05f
                        scaleY = 1.05f
                    },
                cornerRadius = 0.dp
            )
        }

        AmbientChromaticCanvas(
            modifier = if (track != null && track.artworkUri.isNullOrBlank()) {
                Modifier.fillMaxSize().graphicsLayer { alpha = 0.72f }
            } else {
                Modifier.fillMaxSize()
            },
            artworkUri = track?.artworkUri,
            forceNowPlayingArtwork = true,
            gentleArtBlur = true
        )

        // The original glass design, in whichever theme is active: no artwork-specific ink or
        // surface override on this screen any more.
        run {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            // Full-width adaptive top bar (matches phone & tablet screenshots)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (LocalScreenMetrics.current.compactWidth) 12.dp else 20.dp,
                        vertical = 4.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassCircleIconButton(
                    icon = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Collapse Now Playing",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("now_playing_collapse_button")
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = track?.album?.takeIf { it.isNotBlank() } ?: "Neo Player",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                GlassCircleIconButton(
                    icon = Icons.Filled.MoreHoriz,
                    contentDescription = "Track & Playback Options",
                    onClick = onOpenTrackOptions
                )
            }

            // Centered Responsive Studio Player Stage
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val metrics = LocalScreenMetrics.current
                val compactHeight = metrics.compactHeight || maxHeight < 620.dp
                val veryCompactHeight = metrics.veryCompactHeight || maxHeight < 520.dp
                // On a 480dp-tall screen the art has to yield to the transport row, otherwise the
                // play button is the thing that scrolls off.
                // Large system fonts need vertical room, and the title and controls are the part
                // that must never be clipped: the artwork is what gives way.
                val artFraction = when {
                    metrics.hugeFont -> 0.26f
                    metrics.largeFont -> if (veryCompactHeight) 0.26f else 0.30f
                    veryCompactHeight -> 0.30f
                    compactHeight -> 0.36f
                    else -> 0.43f
                }
                val artFloor = when {
                    metrics.hugeFont -> 120.dp
                    metrics.compactWidth -> 150.dp
                    else -> 180.dp
                }
                // Never taller than the stage it was given: on a landscape phone that stage is a few
                // dozen dp, and a floored 150dp cover was painted straight over the title and the
                // transport.
                val maxArtSize = (maxHeight * artFraction)
                    .coerceIn(minOf(artFloor, maxHeight), 380.dp)
                    .coerceAtMost(maxHeight)

                Column(
                    modifier = Modifier
                        .widthIn(max = 436.dp)
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (metrics.compactWidth) 14.dp else 24.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Hero Album Art / Spinning Vinyl
                    Box(
                        modifier = Modifier
                            .size(maxArtSize)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                translationX = animatedSwipeX
                                rotationZ = (animatedSwipeX / 28f).coerceIn(-7f, 7f)
                                alpha = (1f - abs(animatedSwipeX) / 420f).coerceIn(0.65f, 1f)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (artworkMode == ArtworkMode.SPINNING_VINYL) {
                            SpinningVinylView(
                                artworkUri = track?.artworkUri,
                                seed = track?.album ?: "Vinyl",
                                isPlaying = playbackState.isPlaying && !neo.reducedMotion,
                                accentColor = neo.activeAccent,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(onClick = onToggleArtworkMode)
                            )
                        } else {
                            NeoAlbumArtwork(
                                artworkUri = track?.artworkUri,
                                seed = "${track?.album ?: "Neo"}-${track?.artist ?: "Player"}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(
                                        elevation = 16.dp,
                                        shape = RoundedCornerShape(22.dp),
                                        ambientColor = Color.Black.copy(alpha = 0.40f),
                                        spotColor = Color.Black.copy(alpha = 0.40f)
                                    )
                                    .clip(RoundedCornerShape(22.dp)),
                                cornerRadius = 22.dp
                            )
                        }
                    }

                    Spacer(Modifier.height(if (compactHeight) 18.dp else 28.dp))

                    // "This song is…" without a network call: the open track's own identity, minus
                    // the fields that would just be noise (unknown album, year 0, genre "Other").
                    val describeLine = remember(track?.album, track?.artist, track?.year, track?.genre) {
                        com.neoplayer.app.data.media.SongDescription(
                            album = track?.album
                                ?.takeUnless { it.isBlank() || it.equals("Unknown Album", ignoreCase = true) }
                                .orEmpty(),
                            artist = track?.artist
                                ?.takeUnless { it.isBlank() || it.equals("Unknown Artist", ignoreCase = true) }
                                .orEmpty(),
                            year = track?.year ?: 0,
                            genre = track?.genre
                                ?.takeUnless {
                                    it.isBlank() || it.equals("Other", ignoreCase = true) ||
                                        it.equals("Unknown", ignoreCase = true)
                                }
                                .orEmpty()
                        ).describe()
                    }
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

                    playbackState.playbackError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelMedium,
                            color = neo.palette.accent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    // Track Title + Subtitle + Circular Like & Options Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track?.title ?: "No Track Selected",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.autoInk,
                                // A raised system font would otherwise cut a long title to one
                                // squeezed line; two lines keeps it readable without moving the
                                // controls.
                                maxLines = if (LocalScreenMetrics.current.largeFont) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = when {
                                    track == null -> "Scan or import music to play"
                                    describeLine.isNotBlank() -> describeLine
                                    else -> track.artist
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.68f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (track != null && describeLine.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = codecLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.48f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.width(10.dp))

                        GlassCircleIconButton(
                            icon = if (track?.isFavourite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Like Track",
                            tint = if (track?.isFavourite == true) neo.palette.accent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.90f),
                            size = 38.dp,
                            iconSize = 17.dp,
                            onClick = onToggleLike,
                            modifier = Modifier.testTag("now_playing_like_button")
                        )

                        Spacer(Modifier.width(8.dp))

                        // The fix button. Now Playing had the same three-dot twice - once in the
                        // header and once here - so this slot does the thing people actually reach
                        // for: one tap fixes the song that is playing, and a long press opens the
                        // undo and the manual search instead of hiding them behind the tap.
                        Box(Modifier.testTag("now_playing_more_button")) {
                        AutoFixGlassButton(
                            isWorking = isAutoFixing,
                            canUndo = canUndoFix,
                            onClick = onAutoFix,
                            onLongClick = onOpenFixSheet,
                            modifier = Modifier.testTag("now_playing_autofix_button")
                        )
                        }
                    }

                    Spacer(Modifier.height(if (compactHeight) 10.dp else 16.dp))

                    // Sleek Fluid Seek Bar & Tabular Timestamps
                    FluidTrackSlider(
                        value = currentFraction,
                        onValueChange = {
                            isScrubbing = true
                            scrubFraction = it
                        },
                        onValueChangeFinished = {
                            onSeekTo((scrubFraction * duration).toLong())
                            isScrubbing = false
                        },
                        activeTrackColor = MaterialTheme.colorScheme.autoInk,
                        inactiveTrackColor = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.30f),
                        thumbColor = MaterialTheme.colorScheme.autoInk,
                        trackHeight = 4.dp,
                        thumbRadius = 6.5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("now_playing_seek_slider")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = LrcParser.formatTimestamp(displayPositionMs),
                            style = tabularNumericStyle(11.5f, MaterialTheme.colorScheme.autoInk.copy(alpha = 0.65f))
                        )
                        Text(
                            text = if (showRemainingTime) {
                                LrcParser.formatSignedRemaining(displayPositionMs, duration)
                            } else {
                                LrcParser.formatTimestamp(duration)
                            },
                            style = tabularNumericStyle(11.5f, MaterialTheme.colorScheme.autoInk.copy(alpha = 0.65f))
                        )
                    }

                    Spacer(Modifier.height(if (compactHeight) 10.dp else 16.dp))

                    // Transport Controls Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                // Glassmorphic disc; the active state is a tinted wash inside it, not
                                // a flat accent fill.
                                .liquidGlass(shape = CircleShape, borderWidth = 1.dp, elevated = true)
                                .background(
                                    if (playbackState.shuffleEnabled) neo.palette.accent.copy(alpha = 0.22f)
                                    else Color.Transparent
                                )
                                .clickable(onClick = onToggleShuffle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shuffle,
                                contentDescription = "Toggle Shuffle",
                                tint = if (playbackState.shuffleEnabled) neo.palette.accent
                                else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.78f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = onPrevious,
                            modifier = Modifier
                                .size(48.dp)
                                .liquidGlass(shape = CircleShape, borderWidth = 1.dp, elevated = true)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipPrevious,
                                contentDescription = "Previous Track",
                                tint = MaterialTheme.colorScheme.autoInk,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        val playScale by animateFloatAsState(
                            targetValue = if (playbackState.isPlaying) 1.0f else 0.96f,
                            animationSpec = spring(),
                            label = "playScale"
                        )
                        // Glass look kept: the disc is autoInk. The glyph is derived from the disc
                        // instead of hard-coded, so light mode cannot paint a near-black icon on a
                        // near-black circle.
                        val playDiscColor = MaterialTheme.colorScheme.autoInk
                        val playGlyphColor = if (playDiscColor.luminance() > 0.5f) {
                            Color(0xFF0A0C12)
                        } else {
                            Color.White
                        }
                        Box(
                            modifier = Modifier
                                .size((66 * playScale).dp)
                                .shadow(16.dp, CircleShape)
                                .clip(CircleShape)
                                // Solid ink disc with a glass rim over it: the primary control stays
                                // unmistakable while reading as part of the glass family.
                                .liquidGlass(shape = CircleShape, borderWidth = 0.dp, elevated = false)
                                .background(playDiscColor)
                                .clickable(onClick = onTogglePlayPause)
                                .testTag("now_playing_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            // While an online stream is being fetched, spin instead of showing a
                            // play icon that looks like nothing is happening.
                            if (playbackState.isBuffering && !playbackState.isPlaying) {
                                CircularProgressIndicator(
                                    color = playGlyphColor,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                    tint = playGlyphColor,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .size(48.dp)
                                .liquidGlass(shape = CircleShape, borderWidth = 1.dp, elevated = true)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = "Next Track",
                                tint = MaterialTheme.colorScheme.autoInk,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .liquidGlass(shape = CircleShape, borderWidth = 1.dp, elevated = true)
                                .background(
                                    if (playbackState.repeatMode > 0) neo.palette.accent.copy(alpha = 0.24f)
                                    else Color.Transparent
                                )
                                .clickable(onClick = onCycleRepeat),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playbackState.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                contentDescription = "Cycle Repeat",
                                tint = if (playbackState.repeatMode > 0) neo.palette.accent
                                else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.78f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // On a very short window (landscape) the volume row is the one control that can
                    // go: the device's own volume keys do the same thing, and keeping the row pushed
                    // the four utility pills off the bottom of the screen.
                    if (!veryCompactHeight) {
                        Spacer(Modifier.height(if (compactHeight) 10.dp else 16.dp))

                        // Sleek Fluid Volume Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Volume",
                                tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.65f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            FluidTrackSlider(
                                value = playbackState.mediaVolumeRatio,
                                onValueChange = onVolumeChange,
                                activeTrackColor = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.96f),
                                inactiveTrackColor = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.30f),
                                thumbColor = MaterialTheme.colorScheme.autoInk,
                                trackHeight = 4.dp,
                                thumbRadius = 6.dp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(if (compactHeight) 10.dp else 14.dp))

                    // Bottom 4 Chameleon Fluid Glass Utility Pills: Lyrics | EQ | Queue | More
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UtilityPill(
                            icon = NeoStudioIcons.LyricsQuote,
                            label = "Lyrics",
                            onClick = onOpenLyrics,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("now_playing_lyrics_btn")
                        )
                        UtilityPill(
                            icon = NeoStudioIcons.SlidersHorizontal,
                            label = "EQ",
                            onClick = onOpenEqualizer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("now_playing_eq_btn")
                        )
                        UtilityPill(
                            icon = Icons.AutoMirrored.Filled.QueueMusic,
                            label = "Queue",
                            onClick = onOpenQueue,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("now_playing_queue_btn")
                        )
                        UtilityPill(
                            icon = Icons.Filled.MoreHoriz,
                            label = when {
                                playbackState.sleepRemainingSeconds > 0 ->
                                    "${(playbackState.sleepRemainingSeconds + 59) / 60}m"
                                playbackState.playbackSpeed != 1.0f ->
                                    "${playbackState.playbackSpeed}x"
                                else -> "More"
                            },
                            onClick = onOpenTrackOptions,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        }
    }
}

/**
 * The one-tap fix control.
 *
 * A tap runs the fix; a long press opens the sheet with undo and manual search. Both are on the
 * same target, so the label has to say so - a button that does two different things with no hint is
 * a button people are afraid to press. It also reports its own state: spinning while a lookup is
 * running, and a small accent dot when there is an edit that can still be undone.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun AutoFixGlassButton(
    isWorking: Boolean,
    canUndo: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neo = LocalNeoTheme.current
    Box(
        modifier = modifier
            .size(38.dp)
            .liquidGlass(shape = CircleShape, borderWidth = 1.15.dp, elevated = true)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = "Fix options: undo or search"
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isWorking) {
            CircularProgressIndicator(
                color = neo.activeAccent,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(15.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Filled.AutoFixHigh,
                contentDescription = "Fix tags for this song. Long press for undo and search.",
                tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.90f),
                modifier = Modifier.size(17.dp)
            )
        }
        // An edit that can still be undone: a dot, not a badge, so it does not shout.
        if (canUndo && !isWorking) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(neo.activeAccent)
            )
        }
    }
}

@Composable
internal fun GlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.94f),
    size: Dp = 42.dp,
    iconSize: Dp = 19.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .liquidGlass(shape = CircleShape, borderWidth = 1.15.dp, elevated = true)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun UtilityPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .liquidGlass(shape = RoundedCornerShape(50), borderWidth = 1.1.dp, elevated = true)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.92f),
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.95f),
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
            // Resolve the ink outside the Canvas draw scope — MaterialTheme is @Composable.
            val recordInk = MaterialTheme.colorScheme.autoInk
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                listOf(0.86f, 0.74f, 0.62f, 0.50f).forEach { factor ->
                    drawCircle(
                        color = recordInk.copy(alpha = 0.08f),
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

        // Same reason as above: this Canvas is a draw scope, not a composable scope.
        val tonearmInk = MaterialTheme.colorScheme.autoInk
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
            drawCircle(color = tonearmInk.copy(alpha = 0.75f), radius = 10f, center = pivot)
            drawLine(
                color = tonearmInk.copy(alpha = 0.85f),
                start = pivot,
                end = tip,
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
            drawCircle(color = accentColor, radius = 7f, center = tip)
        }
    }
}
