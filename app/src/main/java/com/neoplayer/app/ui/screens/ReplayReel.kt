package com.neoplayer.app.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.neoplayer.app.ui.stats.ReplaySlide as ReplayAudioSlide
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.stats.exportReplayPoster
import com.neoplayer.app.ui.theme.*
import kotlinx.coroutines.*

@Composable
internal fun HighlightReelScreen(report: ReplayReport, library: List<com.neoplayer.app.data.local.TrackEntity>, pauseLibrary: suspend () -> ((Boolean) -> Unit), onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val audio = remember { CrossfadeStoryAudioController(context, scope) }
    val handoff = remember { ReplaySessionHandoff() }
    val storyboard = remember { com.neoplayer.app.ui.stats.buildReplayStoryboard(report, library) }
    val detector = remember { com.neoplayer.app.playback.HookDetector(context,
        com.neoplayer.app.data.local.NeoPlayerDatabase.getInstance(context)) }
    var audioLoading by remember { mutableStateOf(false) }
    val hookStarts = remember { mutableMapOf<Long, Long>() }

    val currentPause by rememberUpdatedState(pauseLibrary)
    var ready by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { 6 })
    val slide = pagerState.currentPage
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
    val paused by rememberUpdatedState(held || !foreground || sharing || finished || !ready || audioLoading)
    val latestMuted by rememberUpdatedState(muted)
    fun dismiss(normal: Boolean) { if (!closing) { closing = true; allowRestore = normal; onDismiss() } }
    fun go(next: Int) {
        if (next > 5) { finished = true; progress = 1f }
        else {
            progress = 0f; finished = false; navigationRevision++
            scope.launch { if (reduced) pagerState.scrollToPage(next.coerceIn(0, 5))
                else pagerState.animateScrollToPage(next.coerceIn(0, 5)) }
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
    LaunchedEffect(muted, held, foreground, sharing, ready, finished, previewAllowed) {
        audio.setPaused(held || !foreground || sharing || finished || !ready || !previewAllowed)
        audio.setMuted(muted)
    }
    LaunchedEffect(slide, navigationRevision) {
        progress = 0f
        finished = false
        var previous = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            if (!paused) progress = (progress + ((now - previous).coerceIn(0, 100_000_000) / 15_000_000_000f)).coerceAtMost(1f)
            previous = now
        }
        if (slide < 5) go(slide + 1) else finished = true
    }
    LaunchedEffect(pagerState.currentPage, ready, previewAllowed) {
        if (ready && previewAllowed) {
            val page = pagerState.currentPage
            val track = storyboard.getOrNull(page)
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
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            val floating = maxWidth > maxHeight || maxWidth >= 600.dp
            val frame = if (floating) Modifier.width(minOf(420.dp, maxWidth, maxHeight * 9f / 16f)).aspectRatio(9f / 16f) else Modifier.fillMaxSize()
            Box(frame.clip(RoundedCornerShape(if (floating) 28.dp else 0.dp)).testTag("replay_reel")
                .pointerInput(Unit) {
                    detectTapGestures(onPress = { held = true; try { tryAwaitRelease() } finally { held = false } },
                        onTap = { if (it.x < size.width * 0.3f) go(pagerState.currentPage - 1) else go(pagerState.currentPage + 1) })
                }.pointerInput(Unit) {
                    var drag = 0f
                    detectVerticalDragGestures(onDragStart = { drag = 0f }, onVerticalDrag = { change, amount -> change.consume(); drag += amount },
                        onDragEnd = { if (drag > 90.dp.toPx()) dismiss(true) })
                }) {
                val artwork = when (slide) { 3 -> report.artists.firstOrNull()?.artwork; 4 -> report.albums.firstOrNull()?.artwork; else -> report.songs.firstOrNull()?.artwork }
                ReplayAmbient(artwork, Modifier.matchParentSize(), paused = paused)
                Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(6) { index -> LinearProgressIndicator(progress = { when { index < slide -> 1f; index == slide -> progress; else -> 0f } },
                            modifier = Modifier.weight(1f).height(3.dp), color = ReplayCoral, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Neo Replay ${if (report.period.range == com.neoplayer.app.ui.stats.ReplayRange.ALL_TIME) "∞" else "’${report.period.year % 100}"}", Modifier.weight(1f), letterSpacing = 1.5.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                        IconButton(onClick = { muted = !muted }, modifier = Modifier.liquidGlass(CircleShape, style = GlassStyle.FROSTED, backdropBlur = 24f)) { Icon(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, if (muted) "Unmute preview" else "Mute preview") }
                        IconButton(onClick = { dismiss(true) }, modifier = Modifier.liquidGlass(CircleShape, style = GlassStyle.FROSTED, backdropBlur = 24f).testTag("replay_close")) { Icon(Icons.Filled.Close, "Close reel") }
                    }
                    HorizontalPager(state = pagerState, key = { "replay-$it" },
                        modifier = Modifier.weight(1f).fillMaxWidth().testTag("replay_pager")) { page ->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ReplaySlide(page, report, paused || page != slide)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                Button(enabled = !sharing, colors = ButtonDefaults.buttonColors(containerColor = ReplayCoral), onClick = {
                                    sharing = true
                                    scope.launch {
                                        try {
                                            val uri = exportReplayPoster(context, report)
                                            val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            intent.clipData = ClipData.newUri(context.contentResolver, "Neo Replay", uri)
                                            context.startActivity(Intent.createChooser(intent, "Share your Replay"))
                                        } catch (_: Exception) { error = "Could not share the poster. Please try again." }
                                        finally { sharing = false }
                                    }
                                }, modifier = Modifier.testTag("replay_share")) { Icon(Icons.Filled.Share, null); Text(if (sharing) "Creating poster…" else "Share Story") }
                    }
                    error?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text("${slide + 1} / 6 · Hold to pause · Swipe down to close", style = tabularNumericStyle(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    storyboard.getOrNull(slide)?.let { track -> Text("Preview · ${track.title} — ${track.artist}", fontSize = 10.sp, maxLines = 1) }
                    Text(if (audioLoading) "Finding an offline hook…" else "Local excerpts · Offline hook estimate", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
