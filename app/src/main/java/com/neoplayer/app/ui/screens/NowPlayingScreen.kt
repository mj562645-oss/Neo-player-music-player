package com.neoplayer.app.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxHeight
import com.neoplayer.app.ui.theme.AdaptiveArtworkTheme
import com.neoplayer.app.ui.theme.LocalArtworkColors
import com.neoplayer.app.ui.theme.ArtworkMesh
import com.neoplayer.app.ui.theme.editorialDissolve
import com.neoplayer.app.ui.theme.LightPlaybackStyle
import com.neoplayer.app.ui.components.GlassMenuAction
import com.neoplayer.app.ui.components.LiquidGlassPopover
import com.neoplayer.app.ui.components.NeoActionIcons
import com.neoplayer.app.ui.components.rememberLowerArtworkLuminance
import com.neoplayer.app.ui.components.needsEditorialScrim

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.layout
import com.neoplayer.app.ui.theme.WideGlassBackdrop
import com.neoplayer.app.ui.theme.LocalWideGlassBackdrop
import com.neoplayer.app.ui.theme.recordWideGlassBackdrop
import com.neoplayer.app.ui.theme.supportsWideGlassSampling
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.neoplayer.app.ui.components.PlayerChromeLayout
import com.neoplayer.app.ui.components.useWidePlayerLayout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.neoplayer.app.ui.components.MorphingPlayerStage
import com.neoplayer.app.ui.components.rememberLyricsControlsVisibility
import com.neoplayer.app.ui.components.lyricsControlTouches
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import com.neoplayer.app.ui.components.LocalPlayerSafeInsets
import com.neoplayer.app.ui.components.LyricsControlScrim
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
import androidx.compose.ui.layout.onSizeChanged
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
import com.neoplayer.app.ui.components.playbackTransportClick
import com.neoplayer.app.ui.components.PlaybackScrubber
import com.neoplayer.app.ui.components.WaveformSideInset
import com.neoplayer.app.ui.theme.ScrubberStyle
import com.neoplayer.app.ui.components.FluidTrackSlider
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.NeoStudioIcons
import com.neoplayer.app.ui.theme.AmbientChromaticCanvas
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.tabularNumericStyle
import com.neoplayer.app.ui.theme.LocalPlaybackForeground
import com.neoplayer.app.ui.theme.playbackTextBlend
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
    modifier: Modifier = Modifier,
    lyricsMode: Boolean = false,
    lyrics: com.neoplayer.app.data.local.LyricsEntity? = null,
    isFetchingLyrics: Boolean = false,
    onFetchLyrics: () -> Unit = {},
    glassQuickActions: List<GlassMenuAction> = emptyList(),
    glassMenuActions: List<GlassMenuAction> = emptyList(),
    onManageLyrics: () -> Unit = onOpenLyrics
) {
    com.neoplayer.app.ui.components.KeepLyricsScreenOn(lyricsMode)
    // Both appearances share this artwork-first composition and controls; light uses tinted ink.
    AdaptiveArtworkTheme(playbackState.currentTrack?.artworkUri, "${playbackState.currentTrack?.album}-${playbackState.currentTrack?.artist}", playbackState.currentTrack?.dominantColorArgb, playbackState.currentTrack?.secondaryColorArgb, followAppearance = true) {

    BoxWithConstraints(modifier.fillMaxSize()) {
        val artworkScrimStart=maxHeight*.36f
        val widePlayer = useWidePlayerLayout(maxWidth, maxHeight)
        val wideLyrics = lyricsMode && widePlayer
        val wideMorph by animateFloatAsState(if (widePlayer) 1f else 0f,
            tween(if (LocalNeoTheme.current.reducedMotion) 0 else 420, easing = FastOutSlowInEasing), label = "widePlayerMorph")
        BackHandler { if (lyricsMode) onOpenLyrics() else onDismiss() }
        val neo = LocalNeoTheme.current
        val track = playbackState.currentTrack
        var glassMenu by remember(track?.id) { mutableStateOf(false) }
        val lowerLuminance=rememberLowerArtworkLuminance(track?.artworkUri)
        val sceneLayer=rememberGraphicsLayer()
        val scene=remember(sceneLayer) { WideGlassBackdrop(sceneLayer) }
        val haptics = LocalHapticFeedback.current
        val controls = rememberLyricsControlsVisibility(lyricsMode && !wideLyrics, playbackState.isPlaying, playbackState.isBuffering, track?.id)
        val controlsVisible = controls.visible(lyricsMode && !wideLyrics, playbackState.isPlaying, playbackState.isBuffering)
        val pillOpacity by animateFloatAsState(if (!lyricsMode || controlsVisible) 1f else 0f,
            tween(if (neo.reducedMotion) 0 else 220), label = "lyricsPillFade")
        val morph by animateFloatAsState(if (lyricsMode) 1f else 0f,
            tween(if (neo.reducedMotion) 0 else 420, easing = FastOutSlowInEasing), label = "playerLyricsMorph")
        var lyricSeekVersion by remember(track?.id) { mutableIntStateOf(0) }
        var swipeDragX by remember(track?.id) { mutableFloatStateOf(0f) }
        val animatedSwipeX by animateFloatAsState(swipeDragX,
            spring(dampingRatio = 0.74f, stiffness = 420f), label = "nowPlayingSwipeX")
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


        val swipeModifier = if (lyricsMode) Modifier.lyricsControlTouches(controls, playbackState.isPlaying, playbackState.isBuffering)
        else Modifier.pointerInput(track?.id) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (swipeDragX < -85f) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onNext() }
                    else if (swipeDragX > 85f) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPrevious() }
                    swipeDragX = 0f
                }, onDragCancel = { swipeDragX = 0f },
                onHorizontalDrag = { _, amount -> swipeDragX = (swipeDragX + amount * 0.7f).coerceIn(-220f, 220f) })
        }
        val artworkBackdrop = LocalWideGlassBackdrop.current
        val lyricLayer = rememberGraphicsLayer()
        val lyricBackdrop = remember(lyricLayer) {
            if (supportsWideGlassSampling(android.os.Build.VERSION.SDK_INT)) WideGlassBackdrop(lyricLayer) else null
        }
        val safeInsets = LocalPlayerSafeInsets.current ?: WindowInsets.safeDrawing
        val direction = LocalLayoutDirection.current
        val leftExtension = with(LocalDensity.current) { safeInsets.getLeft(this, direction).toDp() }
        val rightExtension = with(LocalDensity.current) { safeInsets.getRight(this, direction).toDp() }
        val bottomExtension = with(LocalDensity.current) { safeInsets.getBottom(this).toDp() } + if (widePlayer) 4.dp else 8.dp
        Box(Modifier.fillMaxSize().then(swipeModifier).semantics {
            if (lyricsMode) customActions = listOf(CustomAccessibilityAction("Show playback controls") { controls.reveal(); true })
        }.testTag("now_playing_surface")) {
            Box(Modifier.fillMaxSize().recordWideGlassBackdrop(scene)) {
                if(lyricsMode) AmbientChromaticCanvas(Modifier.fillMaxSize(),track?.artworkUri,forceNowPlayingArtwork=true,gentleArtBlur=false,readingSurface=true)
                else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                    LocalArtworkColors.current?.primary ?: MaterialTheme.colorScheme.background,
                    LocalArtworkColors.current?.canvas ?: MaterialTheme.colorScheme.background))))
                if(!lyricsMode) NeoAlbumArtwork(track?.artworkUri,"${track?.album}-${track?.artist}",
                    Modifier.fillMaxWidth().fillMaxHeight(.60f).editorialDissolve(50.dp),cornerRadius=0.dp)
                if(!lyricsMode) Box(Modifier.fillMaxSize().background(
                    if(!neo.isDark) Brush.verticalGradient(*LightPlaybackStyle.shadeStops(false))
                    else Brush.verticalGradient(listOf(Color.Black.copy(alpha=.10f),Color.Transparent)))
                    .testTag(if(!neo.isDark) "light_playback_artwork_shade" else "now_playing_artwork_shade"))
                if(!lyricsMode && needsEditorialScrim(lowerLuminance) && neo.isDark) Box(Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.60f)),startY=with(LocalDensity.current) { artworkScrimStart.toPx() })))
            }


            PlayerChromeLayout(wideProgress = wideMorph,
                modifier = Modifier.fillMaxSize().windowInsetsPadding(LocalPlayerSafeInsets.current ?: WindowInsets.safeDrawing)
                    .padding(top = 12.dp, bottom = if (widePlayer) 4.dp else 8.dp)
                    .testTag("now_playing_foreground_safe_area"),
                topBar = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (LocalScreenMetrics.current.compactWidth) 12.dp else 20.dp,
                                vertical = if (widePlayer) 0.dp else 4.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        GlassCircleIconButton(
                            icon = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Collapse Now Playing",
                            onClick = { if (lyricsMode) onOpenLyrics() else onDismiss() },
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
                                    .testTag("now_playing_drag_handle")
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.autoInk.copy(alpha = 0.28f))
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = "Now Playing",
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

                        Box {
                            GlassCircleIconButton(Icons.Filled.MoreHoriz,"Track & Playback Options", {
                                if(glassMenuActions.isEmpty()) onOpenTrackOptions() else glassMenu=true
                            },Modifier.testTag("now_playing_top_options_button"))
                            CompositionLocalProvider(LocalWideGlassBackdrop provides scene) {
                                LiquidGlassPopover(glassMenu,{glassMenu=false},glassQuickActions,glassMenuActions)
                            }
                        }
                    }
            }, content = {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val metrics = LocalScreenMetrics.current
                    val compactHeight = metrics.compactHeight || maxHeight < 620.dp
                    val veryCompactHeight = metrics.veryCompactHeight || maxHeight < 520.dp
                    val denseWideControls = widePlayer && maxHeight < 440.dp
                    val fraction = when {
                        metrics.hugeFont -> 0.26f
                        metrics.largeFont -> if (veryCompactHeight) 0.26f else 0.30f
                        veryCompactHeight -> 0.30f
                        compactHeight -> 0.36f
                        else -> 0.43f
                    }
                    val floor = if (metrics.hugeFont) 120.dp else if (metrics.compactWidth) 150.dp else 180.dp
                    val heroSize = (maxHeight * fraction).coerceIn(minOf(floor, maxHeight), 380.dp).coerceAtMost(maxHeight)
                    MorphingPlayerStage(progress = morph, heroSize = heroSize, wideProgress = wideMorph,
                        horizontalInset = if (metrics.compactWidth) 14.dp else 24.dp, scrimBottomInset = bottomExtension,
                        scrimLeftInset = leftExtension, scrimRightInset = rightExtension,
                        modifier = Modifier.widthIn(max = 1400.dp).fillMaxSize().testTag("now_playing_stage"),
                        artwork = {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).testTag("now_playing_artwork").graphicsLayer {
                                translationX = if (lyricsMode) 0f else animatedSwipeX
                                rotationZ = if (lyricsMode) 0f else (animatedSwipeX / 28f).coerceIn(-7f, 7f)
                            }) {
                                if (artworkMode == ArtworkMode.SPINNING_VINYL && !lyricsMode) {
                                    SpinningVinylView(track?.artworkUri, track?.album ?: "Vinyl",
                                        playbackState.isPlaying && !neo.reducedMotion, neo.activeAccent,
                                        Modifier.fillMaxSize().clickable(onClick = onToggleArtworkMode))
                                } else {
                                    val corner = 24.dp
                                    if(widePlayer || lyricsMode) NeoAlbumArtwork(track?.artworkUri, "${track?.album ?: "Neo"}-${track?.artist ?: "Player"}",
                                        Modifier.fillMaxSize().shadow(16.dp, RoundedCornerShape(corner),
                                            ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
                                            .clip(RoundedCornerShape(corner)), cornerRadius = corner)
                                }
                            }
                        },
                        metadata = {
                            val ink = MaterialTheme.colorScheme.autoInk
                            val textMorph = morph * (1f - 0.45f * wideMorph)
                            Column(Modifier.fillMaxWidth().testTag("now_playing_track_header")) {
                                playbackState.playbackError?.let { Text(it, style = MaterialTheme.typography.labelSmall,
                                    color = neo.activeAccent, modifier = Modifier.padding(bottom = 6.dp)) }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(track?.title ?: "No Track Selected",
                                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = (23f - 8f * textMorph).sp,
                                                fontWeight = FontWeight.Bold, lineHeight = (29f - 11f * textMorph).sp), color = ink,
                                            maxLines = if (metrics.largeFont && !lyricsMode) 2 else 1, overflow = TextOverflow.Ellipsis)
                                        Spacer(Modifier.height(3.dp))
                                        Text(when { track == null -> "Scan or import music to play"; describeLine.isNotBlank() -> describeLine; else -> track.artist },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = (14f - 3f * textMorph).sp, lineHeight = (20f - 6f * textMorph).sp),
                                            modifier = Modifier.playbackTextBlend(LocalPlaybackForeground.current),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (lyricsMode) 1 else 2, overflow = TextOverflow.Ellipsis)

                                    }
                                    Spacer(Modifier.width(10.dp))
                                    GlassCircleIconButton(if (track?.isFavourite == true) NeoActionIcons.StarFilled else NeoActionIcons.Star,
                                        "Like Track", onToggleLike, Modifier.testTag("now_playing_like_button"),
                                        tint = if (track?.isFavourite == true) neo.activeAccent else ink.copy(alpha = 0.9f), size = 38.dp, iconSize = 17.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Box(Modifier.testTag("now_playing_more_button")) {
                                        AutoFixGlassButton(isAutoFixing, canUndoFix, onAutoFix, onOpenFixSheet,
                                            Modifier.testTag("now_playing_autofix_button"))
                                    }
                                }
                            }
                        },
                        lyrics = {
                            if (lyricsMode || morph > 0f) {
                                NowPlayingLyricsViewport(track?.id, lyrics, playbackState.positionMs,
                                    playbackState.isPlaying, isFetchingLyrics, neo.reducedMotion, lyricSeekVersion,
                                    onSeekTo, onFetchLyrics, onManageLyrics,
                                    Modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = morph }
                                        .recordWideGlassBackdrop(lyricBackdrop, underlay = artworkBackdrop).testTag("now_playing_lyrics_viewport"),
                                    wide = wideLyrics, durationMs = playbackState.durationMs)
                            }
                        },
                        controls = {
                            // One opacity clock for controls, tabs and shadow. Keep controls measured
                            // while hidden so neither lyric anchors nor scrim coverage can jump.
                            Box(Modifier.graphicsLayer { alpha = pillOpacity }
                                .layout { measurable, constraints ->
                                    val child = measurable.measure(constraints)
                                    layout(child.width, child.height) { if (pillOpacity > 0f) child.place(0, 0) }
                                }
                                .then(if (lyricsMode && !controlsVisible) Modifier.clearAndSetSemantics { } else Modifier)) {
                                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                    .padding(top = if (lyricsMode && !wideLyrics) 16.dp else 0.dp)) {
                                    NowPlayingControlStack(playbackState, showRemainingTime || widePlayer, compactHeight,
                                        veryCompactHeight && !lyricsMode && !widePlayer, lyricsMode,
                                        onTogglePlayPause, onPrevious, onNext, { time -> lyricSeekVersion++; onSeekTo(time) },
                                        onToggleShuffle, onCycleRepeat, onVolumeChange, dense = denseWideControls, forceWhite = widePlayer)
                                }
                            }
                        },
                        controlScrim = { if (lyricsMode) LyricsControlScrim(pillOpacity, lyricBackdrop, Modifier.fillMaxSize()) },
                        pills = {
                            // Keep the slot measured while hidden: fading must not move lyric anchors.
                            Box(Modifier.fillMaxWidth().graphicsLayer { alpha = pillOpacity }
                                .then(if (lyricsMode && !controlsVisible) Modifier.clearAndSetSemantics { } else Modifier)) {
                            Row(Modifier.fillMaxWidth().testTag("now_playing_pills"), horizontalArrangement = Arrangement.spacedBy(if (widePlayer) 4.dp else 8.dp)) {
                                UtilityPill(NeoStudioIcons.LyricsQuote, "Lyrics", onOpenLyrics,
                                    Modifier.weight(1f).testTag("now_playing_lyrics_btn"), active = lyricsMode, onLongClick = onManageLyrics, compact = widePlayer, enabled = !lyricsMode || controlsVisible)
                                UtilityPill(NeoStudioIcons.SlidersHorizontal, "EQ", onOpenEqualizer,
                                    Modifier.weight(1f).testTag("now_playing_eq_btn"), compact = widePlayer, enabled = !lyricsMode || controlsVisible)
                                UtilityPill(Icons.AutoMirrored.Filled.QueueMusic, "Queue", onOpenQueue,
                                    Modifier.weight(1f).testTag("now_playing_queue_btn"), compact = widePlayer, enabled = !lyricsMode || controlsVisible)
                                UtilityPill(NeoActionIcons.AudioOutput, "Audio output", onOpenAudioOutput, Modifier.weight(1f).testTag("now_playing_options_btn"), compact = widePlayer, enabled = !lyricsMode || controlsVisible)
                            }
                            }
                        })
                }
            })
        }
    }
    }
}

@Composable
internal fun NowPlayingControlStack(
    playbackState: PlaybackUiState, showRemainingTime: Boolean,
    compactHeight: Boolean, veryCompactHeight: Boolean, lyricsMode: Boolean,
    onTogglePlayPause: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onSeekTo: (Long) -> Unit, onToggleShuffle: () -> Unit, onCycleRepeat: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    dense: Boolean = false,
    forceWhite: Boolean = false
) {
    val neo = LocalNeoTheme.current
    val ink = MaterialTheme.colorScheme.autoInk
    Column(Modifier.fillMaxWidth().testTag("now_playing_controls")) {
        PlaybackScrubber(
            trackKey = playbackState.currentTrack?.let { "${it.id}:${it.contentUri}" } ?: "empty",
            positionMs = playbackState.positionMs, durationMs = playbackState.durationMs,
            isPlaying = playbackState.isPlaying, onSeek = onSeekTo, showRemaining = true, compact = dense,
            modifier = if (neo.scrubberStyle == ScrubberStyle.WAVEFORM) Modifier.padding(horizontal = WaveformSideInset) else Modifier)

        Spacer(Modifier.height(if (dense) 2.dp else if (compactHeight) 10.dp else 16.dp))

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
                    .size(48.dp)
                    // Glassmorphic disc; the active state is a tinted wash inside it, not
                    // a flat accent fill.

                    .background(
                        if (playbackState.shuffleEnabled) neo.activeAccent.copy(alpha = 0.22f)
                        else Color.Transparent
                    )
                    .clickable(onClick = onToggleShuffle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Toggle Shuffle",
                    tint = if (playbackState.shuffleEnabled) neo.activeAccent
                    else LocalPlaybackForeground.current?.inactiveIcon ?: ink.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier.size(48.dp)

                    .playbackTransportClick(onClick = onPrevious),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous Track",
                    tint = ink,
                    modifier = Modifier.size(32.dp)
                )
            }

            val playScale by animateFloatAsState(
                targetValue = if (playbackState.isPlaying) 1.0f else 0.96f,
                animationSpec = tween(if (neo.reducedMotion) 0 else 180),
                label = "playScale"
            )
            // Glass look kept: the disc is autoInk. The glyph is derived from the disc
            // instead of hard-coded, so light mode cannot paint a near-black icon on a
            // near-black circle.
            val playDiscColor = if (LocalPlaybackForeground.current?.deepInk == true) MaterialTheme.colorScheme.background else ink
            val playGlyphColor = LocalPlaybackForeground.current?.onPlay ?: if (playDiscColor.luminance() > 0.5f) {
                Color(0xFF0E0E12)
            } else {
                Color.White
            }
            Box(Modifier.then(if (lyricsMode) Modifier.testTag("lyrics_play_pause_button") else Modifier)) {
            Box(
                modifier = Modifier
                    .size((66 * playScale).dp)


                    // Solid ink disc with a glass rim over it: the primary control stays
                    // unmistakable while reading as part of the glass family.


                    .playbackTransportClick(onLightSurface = playDiscColor.luminance() > 0.5f, onClick = onTogglePlayPause)
                    .testTag("now_playing_play_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                // While an online stream is being fetched, spin instead of showing a
                // play icon that looks like nothing is happening.
                if (playbackState.isBuffering && !playbackState.isPlaying) {
                    CircularProgressIndicator(
                        color = ink,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        tint = ink,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            }

            Box(
                modifier = Modifier.size(48.dp)

                    .playbackTransportClick(onClick = onNext),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next Track",
                    tint = ink,
                    modifier = Modifier.size(32.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)

                    .background(
                        if (playbackState.repeatMode > 0) neo.activeAccent.copy(alpha = 0.24f)
                        else Color.Transparent
                    )
                    .clickable(onClick = onCycleRepeat),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playbackState.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = "Cycle Repeat",
                    tint = if (playbackState.repeatMode > 0) neo.activeAccent
                    else LocalPlaybackForeground.current?.inactiveIcon ?: ink.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // On a very short window (landscape) the volume row is the one control that can
        // go: the device's own volume keys do the same thing, and keeping the row pushed
        // the four utility pills off the bottom of the screen.
        if (!veryCompactHeight) {
            Spacer(Modifier.height(if (dense) 2.dp else if (compactHeight) 10.dp else 16.dp))

            // Sleek Fluid Volume Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Volume",
                    tint = LocalPlaybackForeground.current?.metadata ?: ink.copy(alpha = 0.65f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(10.dp))
                FluidTrackSlider(
                    value = playbackState.mediaVolumeRatio,
                    onValueChange = onVolumeChange,
                    activeTrackColor = LocalPlaybackForeground.current?.played ?: LocalNeoTheme.current.activeAccent,
                    inactiveTrackColor = LocalPlaybackForeground.current?.unplayed ?: ink.copy(alpha = 0.20f),
                    thumbColor = ink,
                    trackHeight = 4.dp,
                    thumbRadius = 6.dp,
                    modifier = Modifier.weight(1f).testTag("now_playing_volume_slider")
                        .then(if (LocalPlaybackForeground.current?.deepInk == true) Modifier.playbackTextBlend(LocalPlaybackForeground.current) else Modifier)
                )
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
                imageVector = NeoActionIcons.Sparkles,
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun UtilityPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    compact: Boolean = false,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .semantics { selected = active }
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = if (onLongClick != null) "Lyrics tools: search, import or edit" else null)
            .heightIn(min=48.dp).padding(vertical=8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.92f),
            modifier = Modifier.size(23.dp)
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
