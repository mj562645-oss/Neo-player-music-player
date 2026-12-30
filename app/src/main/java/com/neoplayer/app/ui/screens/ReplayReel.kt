package com.neoplayer.app.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neoplayer.app.playback.CrossfadeStoryAudioController
import com.neoplayer.app.playback.ReplaySessionHandoff
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.pager.rememberPagerState
import com.neoplayer.app.ui.stats.ReplaySlide as ReplayAudioSlide
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.stats.exportReplayPoster
import com.neoplayer.app.ui.theme.*
import kotlinx.coroutines.*

@Composable
internal fun HighlightReelScreen(report: ReplayReport, library: List<com.neoplayer.app.data.local.TrackEntity>, pauseLibrary: suspend () -> ((Boolean) -> Unit), onDismiss: () -> Unit,
    analytics: com.neoplayer.app.ui.stats.NeoReplayAnalytics? = null,
    history: List<com.neoplayer.app.data.local.PlayEventEntity> = emptyList()) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val audio = remember { CrossfadeStoryAudioController(context, scope) }
    val handoff = remember { ReplaySessionHandoff() }
    val storyboard = remember { com.neoplayer.app.ui.stats.buildNeoReplayStoryboard(report, library) }
    val detector = remember { com.neoplayer.app.playback.HookDetector(context,
        com.neoplayer.app.data.local.NeoPlayerDatabase.getInstance(context)) }
    var audioLoading by remember { mutableStateOf(false) }
    val hookStarts = remember { mutableMapOf<Long, Long>() }
    val interactiveTracks = remember { mutableStateMapOf<Int, com.neoplayer.app.data.local.TrackEntity>() }

    val currentPause by rememberUpdatedState(pauseLibrary)
    var ready by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { REPLAY_STORY_PAGES })
    val slide = pagerState.currentPage
    val haptics = LocalHapticFeedback.current
    var lastSettled by remember { mutableIntStateOf(0) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != lastSettled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        lastSettled = pagerState.settledPage
    }
    var editorial by remember { mutableStateOf(false) }
    var editorialPaused by remember { mutableStateOf(true) }
    var previewRevision by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var navigationRevision by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var allowRestore by remember { mutableStateOf(true) }
    var closing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var previewAllowed by remember { mutableStateOf(true) }
    val reduced = LocalNeoTheme.current.reducedMotion
    val paused by rememberUpdatedState(held || !foreground || sharing || finished || !ready || audioLoading || (editorial && editorialPaused))
    val latestMuted by rememberUpdatedState(muted)
    fun dismiss(normal: Boolean) { if (!closing) { closing = true; allowRestore = normal; onDismiss() } }
    fun go(next: Int) {
        if (next >= REPLAY_STORY_PAGES) { finished = true; progress = 1f }
        else {
            progress = 0f; finished = false; navigationRevision++
            scope.launch { if (reduced) pagerState.scrollToPage(next.coerceIn(0, REPLAY_STORY_PAGES - 1))
                else pagerState.animateScrollToPage(next.coerceIn(0, REPLAY_STORY_PAGES - 1), animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) }
        }
    }
    DisposableEffect(audio, lifecycle, handoff) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> foreground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    foreground = false
                    audio.setPaused(true) // Synchronous: do not wait for a recomposition to silence audio.
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            val safe = allowRestore && foreground && audio.canRestoreLibrary
            audio.close() // Both preview decks are released before main MediaSession restoration.
            handoff.close(safe)
        }
    }
    LaunchedEffect(handoff) {
        try {
            // Acquire exactly once, even if disposal races the async MediaController connection.
            withContext(NonCancellable) { handoff.attach(currentPause()) }
            ensureActive()
            ready = true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            muted = true; previewAllowed = false; ready = true
            error = "Library playback could not be paused. Audio previews are disabled."
        }
    }
    LaunchedEffect(muted, held, foreground, sharing, ready, finished, previewAllowed, editorial, editorialPaused) {
        audio.setPaused(held || !foreground || sharing || finished || !ready || !previewAllowed || (editorial && editorialPaused))
        audio.setMuted(muted)
    }
    LaunchedEffect(slide, navigationRevision) {
        progress = 0f
        finished = false
        var previous = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            if (!paused && !editorial) progress = (progress + ((now - previous).coerceIn(0, 100_000_000) / 15_000_000_000f)).coerceAtMost(1f)
            previous = now
        }
        if (slide < REPLAY_STORY_PAGES - 1) go(slide + 1) else finished = true
    }
    LaunchedEffect(pagerState.currentPage, interactiveTracks[pagerState.currentPage]?.id, ready, previewAllowed, previewRevision) {
        if (ready && previewAllowed) {
            val page = pagerState.currentPage
            val track = interactiveTracks[page] ?: storyboard.getOrNull(page)
            audioLoading = true
            try {
                val start = track?.let { hookStarts[it.id] ?: detector.detect(it).also { start -> hookStarts[it.id] = start } } ?: 0L
                val item = track?.let { ReplayAudioSlide("replay-$page", it.id, android.net.Uri.parse(it.contentUri), start, it.durationMs) }
                audio.onSlideChanged(item, latestMuted)
                storyboard.getOrNull(page + 1)?.let { next -> scope.launch {
                    try { if (next.id !in hookStarts) hookStarts[next.id] = detector.detect(next) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Next slide can retry. */ }
                } }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                error = "Audio preview unavailable. Your reel is still ready to view."
                audio.onSlideChanged(null, latestMuted)
            } finally { audioLoading = false }
        }
    }
    Dialog(onDismissRequest = { dismiss(true) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().background(Color.Black.copy(alpha = 0.85f)).navigationBarsPadding(), contentAlignment = Alignment.Center) {
            val floating = maxWidth > maxHeight || maxWidth >= 600.dp
            val frame = if (floating) Modifier.width(minOf(420.dp, maxWidth, maxHeight * 9f / 16f)).aspectRatio(9f / 16f) else Modifier.fillMaxSize()
            Box(frame.clip(RoundedCornerShape(if (floating) 28.dp else 0.dp)).testTag("replay_reel")
                .pointerInput(editorial) {
                    if (!editorial) detectTapGestures(onPress = { held = true; try { tryAwaitRelease() } finally { held = false } },
                        onTap = { if (it.x < size.width * 0.3f) go(pagerState.currentPage - 1) else go(pagerState.currentPage + 1) })
                }) {
                val artwork = report.albums.firstOrNull()?.artwork ?: report.songs.firstOrNull()?.artwork
                ReplayAmbient(artwork, Modifier.matchParentSize(), paused = paused)
                Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(REPLAY_STORY_PAGES) { index -> LinearProgressIndicator(progress = { when { index < slide -> 1f; index == slide -> progress; else -> 0f } },
                            modifier = Modifier.weight(1f).height(3.dp), color = ReplayCoral, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Neo Replay ${if (report.period.range == com.neoplayer.app.ui.stats.ReplayRange.ALL_TIME) "∞" else "’${report.period.year % 100}"}", Modifier.weight(1f), letterSpacing = 1.5.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                        IconButton(onClick = { muted = !muted }, modifier = Modifier.liquidGlass(CircleShape, style = GlassStyle.FROSTED, backdropBlur = 24f)) { Icon(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, if (muted) "Unmute preview" else "Mute preview") }
                        IconButton(onClick = { dismiss(true) }, modifier = Modifier.liquidGlass(CircleShape, style = GlassStyle.FROSTED, backdropBlur = 24f).testTag("replay_close")) { Icon(Icons.Filled.Close, "Close reel") }
                    }
                    Row {
                        TextButton(onClick = {
                            editorial = !editorial
                            finished = false
                            editorialPaused = true
                        }) { Text(if (editorial) "Back to story" else "Editorial gallery") }
                    }
                    if (editorial) Box(Modifier.weight(1f).fillMaxWidth()) {
                        ReplayEditorialGallery(report, analytics,
                            preview = { track ->
                                if (ready && foreground && previewAllowed && !sharing) {
                                    interactiveTracks[slide] = track
                                    previewRevision++
                                    editorialPaused = false
                                }
                            }, stop = { editorialPaused = true; audio.setPaused(true) }, audioLevel = audio::audioLevel,
                            stagePreset = audio::setStagePreset)
                    } else VerticalPager(state = pagerState,
                        flingBehavior = PagerDefaults.flingBehavior(state = pagerState,
                            snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)), key = { "replay-$it" },
                        modifier = Modifier.weight(1f).fillMaxWidth().testTag("replay_pager")) { page ->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ReplayExperienceCard(page, report, analytics, history,
                                active = page == slide, paused = paused || page != slide,
                                preview = { track -> if (page == slide) interactiveTracks[page] = track }, audioLevel = audio::audioLevel,
                                sharingChanged = { sharing = it })
                        }
                    }
                    if (slide != REPLAY_STORY_PAGES - 1) TextButton(onClick = { editorial = false; go(REPLAY_STORY_PAGES - 1) }) { Text("Summary & share") }
                    error?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text(if(editorial) "Editorial gallery · Close with ×" else "${slide + 1} / $REPLAY_STORY_PAGES · Hold to pause · Swipe up or down · Close with ×", style = tabularNumericStyle(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    (interactiveTracks[slide] ?: storyboard.getOrNull(slide))?.let { track -> Text("Preview · ${track.title} — ${track.artist}", fontSize = 10.sp, maxLines = 1) }
                    Text(if (audioLoading) "Finding an offline hook…" else "Local excerpts · Offline hook estimate", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
