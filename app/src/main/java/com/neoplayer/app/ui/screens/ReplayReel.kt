package com.neoplayer.app.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import coil.compose.AsyncImage
import com.neoplayer.app.playback.ReplayPreviewAudio
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.stats.exportReplayPoster
import com.neoplayer.app.ui.theme.*
import kotlinx.coroutines.*

@Composable
internal fun ReplayReel(report: ReplayReport, library: List<com.neoplayer.app.data.local.TrackEntity>, pauseLibrary: suspend () -> ((Boolean) -> Unit), onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val audio = remember { ReplayPreviewAudio(context, scope) }
    val storyboard = remember { com.neoplayer.app.ui.stats.randomizedReplayTracks(report, library) }
    val detector = remember { com.neoplayer.app.playback.HookDetector(context,
        com.neoplayer.app.data.local.NeoPlayerDatabase.getInstance(context)) }
    var audioLoading by remember { mutableStateOf(false) }
    val hookStarts = remember { mutableMapOf<Long, Long>() }

    val currentPause by rememberUpdatedState(pauseLibrary)
    var ready by remember { mutableStateOf(false) }
    var slide by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var navigationRevision by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var allowRestore by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedSlide by remember { mutableIntStateOf(-1) }
    var previewAllowed by remember { mutableStateOf(true) }
    val reduced = LocalNeoTheme.current.reducedMotion
    val paused by rememberUpdatedState(held || !foreground || sharing || finished || !ready || audioLoading)
    SideEffect { audio.setSlideRemaining(((1f - progress) * 15_000).toLong()) }
    fun dismiss(normal: Boolean) { if (!closing) { closing = true; allowRestore = normal; onDismiss() } }
    fun go(next: Int) {
        if (next > 5) { finished = true; progress = 1f }
        else { slide = next.coerceIn(0, 5); progress = 0f; finished = false; navigationRevision++ }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            foreground = event == Lifecycle.Event.ON_RESUME || (event != Lifecycle.Event.ON_PAUSE && event != Lifecycle.Event.ON_STOP && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            if (event == Lifecycle.Event.ON_STOP) dismiss(false)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        var release: ((Boolean) -> Unit)? = null
        try {
            try {
                release = currentPause()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                muted = true
                previewAllowed = false
                error = "Library playback could not be paused. Audio previews are disabled."
            }
            ready = true
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                val safe = allowRestore && foreground && audio.canRestoreLibrary
                audio.close()
                release?.invoke(safe)
            }
        }
    }
    LaunchedEffect(slide, navigationRevision) {
        var previous = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            if (!paused) progress = (progress + ((now - previous).coerceIn(0, 100_000_000) / 15_000_000_000f)).coerceAtMost(1f)
            previous = now
        }
        if (slide < 5) go(slide + 1) else finished = true
    }
    LaunchedEffect(slide, muted, held, foreground, sharing, ready, finished) {
        if (!ready || !previewAllowed || muted || held || !foreground || sharing || finished) audio.pause()
        else runCatching {
            if (loadedSlide != slide) {
                val track = storyboard.getOrNull(slide)
                audioLoading = true
                try {
                    val start = track?.let { hookStarts[it.id] ?: detector.detect(it).also { start -> hookStarts[it.id] = start } } ?: 0L
                    audio.sample(track, start)
                    loadedSlide = slide
                    // Analyze the next local excerpt off the UI thread before its slide activates.
                    storyboard.getOrNull(slide + 1)?.let { next -> scope.launch {
                        try { if (next.id !in hookStarts) hookStarts[next.id] = detector.detect(next) }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { /* Current preview remains usable; next slide can retry. */ }
                    } }
                } finally { audioLoading = false }
            } else audio.resume()
        }.onFailure { if (it is CancellationException) throw it; error = "Audio preview unavailable. Your reel is still ready to view."; audio.pause() }
    }
    Dialog(onDismissRequest = { dismiss(true) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            val floating = maxWidth > maxHeight || maxWidth >= 600.dp
            val frame = if (floating) Modifier.width(minOf(420.dp, maxWidth, maxHeight * 9f / 16f)).aspectRatio(9f / 16f) else Modifier.fillMaxSize()
            Box(frame.clip(RoundedCornerShape(if (floating) 28.dp else 0.dp)).testTag("replay_reel")
                .pointerInput(Unit) {
                    detectTapGestures(onPress = { held = true; try { tryAwaitRelease() } finally { held = false } },
                        onTap = { if (it.x < size.width * 0.3f) go(slide - 1) else go(slide + 1) })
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

                        IconButton(onClick = { dismiss(true) }, modifier = Modifier.liquidGlass(CircleShape, style = GlassStyle.FROSTED, backdropBlur = 24f).testTag("replay_close")) { Icon(Icons.Filled.Close, "Close reel") }
                    }
                    AnimatedContent(slide, modifier = Modifier.weight(1f).fillMaxWidth(), transitionSpec = { fadeIn(tween(if (reduced) 0 else 350)) togetherWith fadeOut(tween(if (reduced) 0 else 200)) }, label = "replaySlide") { page ->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ReplaySlide(page, report, paused)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { muted = !muted }, modifier = Modifier.liquidGlass(CircleShape, style = GlassStyle.FROSTED, backdropBlur = 24f)) { Icon(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, if (muted) "Unmute preview" else "Mute preview") }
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
                    Text(if (audioLoading) "Finding an offline hook…" else "Local excerpts · Offline hook estimate", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
