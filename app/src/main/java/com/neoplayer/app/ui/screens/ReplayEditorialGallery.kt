package com.neoplayer.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.stage.*
import com.neoplayer.app.ui.stats.*
import com.neoplayer.app.ui.theme.LocalNeoTheme
import coil.imageLoader
import coil.request.ImageRequest
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Replay-only bridge. Reuses the reel's existing focus-aware decks and immutable ledger. */
@Composable
internal fun ReplayEditorialGallery(report: ReplayReport, analytics: NeoReplayAnalytics?,
    preview: (TrackEntity) -> Unit, stop: () -> Unit, audioLevel: () -> Float,
    stagePreset: (NeoStagePreset?) -> Unit) {
    val context = LocalContext.current
    val artwork = report.albums.firstOrNull()?.artwork ?: report.songs.firstOrNull()?.artwork
    val fallback = remember { Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF19191D.toInt()) } }
    var bitmap by remember(artwork) { mutableStateOf(fallback) }
    LaunchedEffect(artwork) {
        if (artwork != null) {
            val result = context.imageLoader.execute(ImageRequest.Builder(context).data(artwork).size(1080).allowHardware(false).build())
            bitmap = result.drawable?.toBitmap() ?: fallback
        }
    }
    val events = analytics?.events.orEmpty()
    val zone = remember { ZoneId.systemDefault() }
    val months = remember(events) { events.groupBy { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) }.toSortedMap().entries.toList() }
    val peak = months.maxOfOrNull { it.value.sumOf { event -> event.durationPlayedMs } }?.coerceAtLeast(1L) ?: 1L
    val playable = remember(report) { report.songs.flatMap { it.tracks }.associateBy { it.id } }
    val scope = rememberCoroutineScope()
    var previewExpiry by remember { mutableStateOf<Job?>(null) }
    val latestPreview by rememberUpdatedState(preview)
    val latestStop by rememberUpdatedState(stop)
    val hook = remember(months, playable) { object : EditorialPreviewHook {
        override fun previewMonth(index: Int) {
            val track = months.getOrNull(index)?.value?.groupBy { it.trackId }?.entries
                ?.sortedWith(compareByDescending<Map.Entry<Long,List<com.neoplayer.app.data.local.PlayEventEntity>>> { row -> row.value.sumOf { it.durationPlayedMs } }.thenBy { it.key })
                ?.firstNotNullOfOrNull { playable[it.key] }
            previewExpiry?.cancel()
            if (track != null) {
                latestPreview(track)
                previewExpiry = scope.launch { delay(15_000); latestStop() }
            } else latestStop()
        }
        override fun stop() { previewExpiry?.cancel(); latestStop() }
    } }
    val notes = remember(events) { ReplayLinerNotes(
        firstPlayed = events.minOfOrNull { it.timestamp }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() }
        // Session boundaries, actual repeat counts and BPM are not inferred from aggregate events.
    ) }
    var stage by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var room by remember { mutableStateOf(NeoStagePreset.suggest(report.genres.firstOrNull()?.name.orEmpty())) }
    val latestStagePreset by rememberUpdatedState(stagePreset)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) latestStagePreset(null)
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && stage) latestStagePreset(room)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); latestStagePreset(null) }
    }
    LaunchedEffect(stage, room) { latestStagePreset(if(stage) room else null) }
    LaunchedEffect(report.genres, locked) {
        if (!locked) room = NeoStagePreset.suggest(report.genres.firstOrNull()?.name.orEmpty())
    }
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Row {
            androidx.compose.material3.TextButton(onClick={stage=!stage}) { androidx.compose.material3.Text(if(stage) "Back to poster" else "Neo Stage") }
            if(stage) androidx.compose.material3.TextButton(onClick={locked=!locked}) { androidx.compose.material3.Text(if(locked) "Stage locked" else "Auto-suggest") }
        }
        if(stage) androidx.compose.foundation.layout.Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            androidx.compose.material3.TextButton(onClick={
                val track = report.songs.firstOrNull()?.tracks?.firstOrNull()
                previewExpiry?.cancel()
                if(track != null) {
                    latestPreview(track)
                    previewExpiry = scope.launch { delay(15_000); latestStop() }
                }
            }, enabled=report.songs.firstOrNull()?.tracks?.isNotEmpty() == true) {
                androidx.compose.material3.Text("Preview top song in this room")
            }
            var menu by remember { mutableStateOf(false) }
            androidx.compose.foundation.layout.Box {
                androidx.compose.material3.TextButton(onClick={menu=true}) { androidx.compose.material3.Text(room.title) }
                com.neoplayer.app.ui.components.NativeMenu(expanded=menu,onDismissRequest={menu=false}) {
                    NeoStagePreset.all.forEach { preset -> androidx.compose.material3.DropdownMenuItem(text={androidx.compose.material3.Text(preset.title)},onClick={room=preset;locked=true;menu=false}) }
                }
            }
            ReplaySpatialScene(report, if(room == NeoStagePreset.Penthouse) "Rain-slicked midnight balcony" else "${room.title} listening room", true, audioLevel,
                textureResource = when(room) {
                    NeoStagePreset.Penthouse -> com.neoplayer.app.R.drawable.stage_midnight_balcony
                    NeoStagePreset.Garage -> com.neoplayer.app.R.drawable.stage_concrete_room
                    else -> null
                })
            androidx.compose.material3.Text("Shared panorama · room-specific audio tuning where supported", style=androidx.compose.material3.MaterialTheme.typography.bodySmall)
        } else androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
    EditorialReplayPoster(if(report.period.range == ReplayRange.ALL_TIME) "Your All-Time Neo" else "Your Neo Replay",
        "${report.minutes} min", report.period.label, AdaptiveElementBackdrop(bitmap), notes,
        months.map { it.value.sumOf { event -> event.durationPlayedMs }.toFloat()/peak }, hook,
        Modifier.fillMaxSize(), beatEnergy=audioLevel, reduceEffects=LocalNeoTheme.current.reducedMotion,
        monthLabels=months.map { it.key.toString() })
        }
    }
}
