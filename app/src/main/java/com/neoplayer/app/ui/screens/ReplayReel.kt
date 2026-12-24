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
internal fun ReplayReel(report: ReplayReport, pauseLibrary: suspend () -> ((Boolean) -> Unit), onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val audio = remember { ReplayPreviewAudio(context, scope) }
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
    val paused by rememberUpdatedState(held || !foreground || sharing || finished || !ready)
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
            if (!paused) progress = (progress + ((now - previous).coerceIn(0, 100_000_000) / 6_000_000_000f)).coerceAtMost(1f)
            previous = now
        }
        if (slide < 5) go(slide + 1) else finished = true
    }
    LaunchedEffect(slide, muted, held, foreground, sharing, ready, finished) {
        if (!ready || !previewAllowed || muted || held || !foreground || sharing || finished) audio.pause()
        else runCatching {
            if (loadedSlide != slide) { audio.sample(report.slideTracks.getOrNull(slide)); loadedSlide = slide }
            else audio.resume()
        }.onFailure { error = "Audio preview unavailable. Your reel is still ready to view."; audio.pause() }
    }
    Dialog(onDismissRequest = { dismiss(true) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            val floating = maxWidth > maxHeight || maxWidth >= 600.dp
            val frame = if (floating) Modifier.height(maxHeight).aspectRatio(9f / 16f) else Modifier.fillMaxSize()
            Box(frame.clip(RoundedCornerShape(if (floating) 28.dp else 0.dp)).testTag("replay_reel")
                .pointerInput(Unit) {
                    detectTapGestures(onPress = { held = true; try { tryAwaitRelease() } finally { held = false } },
                        onTap = { if (it.x < size.width * 0.3f) go(slide - 1) else go(slide + 1) })
                }.pointerInput(Unit) {
                    var drag = 0f
                    detectVerticalDragGestures(onDragStart = { drag = 0f }, onVerticalDrag = { change, amount -> change.consume(); drag += amount },
                        onDragEnd = { if (drag > 90.dp.toPx()) dismiss(true) })
                }) {
                val artwork = when (slide) { 1 -> report.artists.firstOrNull()?.artwork; 3 -> report.albums.firstOrNull()?.artwork; else -> report.songs.firstOrNull()?.artwork }
                ReplayAmbient(artwork, Modifier.matchParentSize())
                Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(6) { index -> LinearProgressIndicator(progress = { when { index < slide -> 1f; index == slide -> progress; else -> 0f } },
                            modifier = Modifier.weight(1f).height(3.dp), color = ReplayCoral, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("NEO REPLAY", Modifier.weight(1f), letterSpacing = 1.5.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { muted = !muted }, modifier = Modifier.liquidGlass(CircleShape)) { Icon(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, if (muted) "Unmute preview" else "Mute preview") }
                        IconButton(onClick = { dismiss(true) }, modifier = Modifier.liquidGlass(CircleShape).testTag("replay_close")) { Icon(Icons.Filled.Close, "Close reel") }
                    }
                    AnimatedContent(slide, modifier = Modifier.weight(1f).fillMaxWidth(), transitionSpec = { fadeIn(tween(if (reduced) 0 else 350)) togetherWith fadeOut(tween(if (reduced) 0 else 200)) }, label = "replaySlide") { page ->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ReplaySlide(page, report, reduced)
                            if (page == 5) {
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
                        }
                    }
                    error?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text("${slide + 1} / 6 · Hold to pause · Swipe down to close", style = tabularNumericStyle(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Local song excerpts · Estimated segment, not verified chorus", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable private fun ReplaySlide(page: Int, report: ReplayReport, reduced: Boolean) {
    val topArtist = report.artists.firstOrNull()
    val topAlbum = report.albums.firstOrNull()
    when (page) {
        0 -> {
            Spacer(Modifier.height(28.dp))
            Text("You made time\nfor music.", fontSize = 34.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold)
            var reveal by remember { mutableStateOf(reduced) }
            LaunchedEffect(Unit) { reveal = true }
            val value by animateFloatAsState(if (reveal) report.minutes.toFloat() else 0f, tween(if (reduced) 0 else 900), label = "minutesReveal")
            Text("${value.toLong()}", style = tabularNumericStyle(66f), fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp, color = ReplayCoral)
            Text("MINUTES LISTENED", letterSpacing = 1.2.sp, fontSize = 12.sp)
            Text("${report.minutes / 60} hours · ${report.minutes / 1440} days of music", style = tabularNumericStyle(16f))
            ReplayGroup { Text("Your personal milestone", fontWeight = FontWeight.Bold); Text("${report.plays} qualifying plays. A soundtrack only you could make.") }
        }
        1 -> {
            Text("Your #1 Artist", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.size(232.dp).border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape).padding(12.dp)
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), CircleShape).padding(12.dp)) {
                NeoAlbumArtwork(topArtist?.artwork, topArtist?.title ?: "Artist", Modifier.fillMaxSize(), isCircular = true)
            }
            Text(topArtist?.title ?: "Your next discovery", fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Text("${topArtist?.plays ?: 0} plays • ${topArtist?.minutes ?: 0} minutes", style = tabularNumericStyle(18f))
            Text("On repeat: ${report.songs.firstOrNull { it.subtitle == topArtist?.title }?.title ?: "—"}")
        }
        2 -> {
            Text("The songs\nyou came back to.", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
            var revealed by remember { mutableIntStateOf(if (reduced) 5 else 0) }
            LaunchedEffect(Unit) { repeat(5) { delay(if (reduced) 0 else 400); revealed = it + 1 } }
            report.songs.take(5).forEachIndexed { index, song ->
                AnimatedVisibility(revealed >= minOf(5, report.songs.size) - index) {
                    ReplayGroup {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("${index + 1}", style = tabularNumericStyle(24f, ReplayCoral), fontWeight = FontWeight.Bold)
                            NeoAlbumArtwork(song.artwork, song.title, Modifier.size(40.dp), cornerRadius = 8.dp)
                            Column(Modifier.weight(1f)) { Text(song.title, fontWeight = FontWeight.SemiBold); Text("${song.plays} plays", style = tabularNumericStyle(12f)) }
                        }
                    }
                }
            }
        }
        3 -> {
            Text("An album.\nA whole world.", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
            NeoAlbumArtwork(topAlbum?.artwork, topAlbum?.title ?: "Album", Modifier.size(230.dp).graphicsLayer { rotationY = -12f; rotationZ = -5f; cameraDistance = 12 * density }, cornerRadius = 14.dp)
            Text(topAlbum?.title ?: "—", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("${topAlbum?.plays ?: 0} plays", style = tabularNumericStyle(18f))
            ReplayGroup { Text("Your sound: ${report.genres.firstOrNull()?.name ?: "Other"}", fontWeight = FontWeight.SemiBold); Text("${report.genres.firstOrNull()?.percent ?: 0}% of listening time", style = tabularNumericStyle(16f)) }
        }
        4 -> {
            Text("Music found\nits rhythm in your life.", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
            ReplayGroup { Text("Your biggest month", style = MaterialTheme.typography.labelMedium); Text(report.peakMonth ?: "—", fontSize = 26.sp, fontWeight = FontWeight.Bold) }
            ReplayGroup { Text("Longest daily streak"); Text("${report.streak} days", style = tabularNumericStyle(38f), fontWeight = FontWeight.Bold) }
            ReplayGroup { Text(if ((report.peakHour ?: 12) in 22..23 || (report.peakHour ?: 12) in 0..4) "Late Night Listener" else "Your peak listening hour", fontWeight = FontWeight.Bold)
                Text(report.peakHour?.let { "Peak ${if (it % 12 == 0) 12 else it % 12} ${if (it < 12) "AM" else "PM"}" } ?: "—", style = tabularNumericStyle(22f)) }
        }
        else -> {
            Text("Your ${report.period.label}\nReplay", fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
            Text("${report.minutes} minutes", style = tabularNumericStyle(40f, ReplayCoral), fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                NeoAlbumArtwork(topArtist?.artwork, topArtist?.title ?: "Replay", Modifier.size(96.dp), cornerRadius = 14.dp)
                Column(Modifier.weight(1f)) { Text("TOP ARTIST", fontSize = 11.sp); Text(topArtist?.title ?: "—", fontSize = 24.sp, fontWeight = FontWeight.Bold) }
            }
            ReplayGroup {
                report.songs.take(5).forEachIndexed { index, song -> Text("${index + 1}  ${song.title}", fontWeight = FontWeight.Medium) }
                HorizontalDivider()
                Text("TOP ALBUM · ${topAlbum?.title ?: "—"}")
                Text("NEO PLAYER · PRIVATE, ON-DEVICE REPLAY", fontSize = 10.sp, letterSpacing = 0.6.sp)
            }
        }
    }
}
