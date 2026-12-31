package com.neoplayer.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.components.LocalSongActions
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.stats.*
import com.neoplayer.app.ui.theme.*
import com.neoplayer.app.ui.replaystory.ReplayBackdropProvider
import com.neoplayer.app.ui.replaystory.ReplayArtworkBackground
import com.neoplayer.app.ui.replaystory.rememberReplayBackdrop
import com.neoplayer.app.ui.replaystory.ReplayAdaptiveFrame
import com.neoplayer.app.ui.replaystory.liquidGlass as replayLiquidGlass
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

internal val ReplayCoral = Color(0xFFFA2D48)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun NeoRecapDashboardScreen(history: List<ListeningHistoryEntity>, allTracks: List<TrackEntity>,
    onBack: () -> Unit, onClearHistory: () -> Unit, onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPauseLibrary: suspend () -> ((Boolean) -> Unit), artistArtwork: Map<String, String?> = emptyMap(),
    playEvents: List<com.neoplayer.app.data.local.PlayEventEntity>? = null,
    onSaveReplayPlaylist: (suspend (String, List<Long>) -> Boolean)? = null) {
    val today = LocalDate.now()
    var range by rememberSaveable { mutableStateOf(ReplayRange.YEAR) }
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    var month by rememberSaveable { mutableIntStateOf(today.monthValue) }
    val period = ReplayPeriod(range, year, month)
    val presentation by produceState<ReplayPresentation?>(null, playEvents, allTracks, period, artistArtwork) {
        value = playEvents?.let { rows -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            replayPresentation(rows, allTracks, period, artistArtwork, today.year)
        } }
    }
    val currentPresentation = presentation?.takeIf { it.period == period }
    val analytics = currentPresentation?.analytics
    val loading = playEvents != null && currentPresentation == null
    val fallbackReport = remember(history, allTracks, period, artistArtwork, playEvents == null) {
        replayReport(if (playEvents == null) history else emptyList(), allTracks, period).let { raw ->
            raw.copy(artists = raw.artists.map { it.copy(artwork = artistArtwork[it.title] ?: it.artwork) })
        }
    }
    val report = remember(currentPresentation, fallbackReport) { (currentPresentation?.report ?: fallbackReport).cleanReplayDisplay() }
    val counts = remember(report, analytics) { replayCounts(report, analytics) }
    val rhythm by produceState<List<ReplayRhythmPoint>>(emptyList(), period, analytics, history, allTracks) {
        value = emptyList()
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val durations = allTracks.associate { it.id to it.durationMs }
            val rows = analytics?.events?.map { it.timestamp to it.durationPlayedMs }
                ?: history.filter { com.neoplayer.app.data.local.qualifiesReplayPlay(it.durationListenedMs, durations[it.trackId]?.takeIf { ms -> ms > 0 }) }
                    .map { it.playedAt to it.durationListenedMs }
            replayRhythmPoints(period, rows)
        }
    }
    var reel by remember { mutableStateOf<ReplayReport?>(null) }
    var reset by remember { mutableStateOf(false) }
    var yearMenu by remember { mutableStateOf(false) }
    val years = currentPresentation?.years ?: remember(history, today.year) { (history.map {
        java.time.Instant.ofEpochMilli(it.playedAt).atZone(java.time.ZoneId.systemDefault()).year
    } + today.year).distinct().sortedDescending() }
    val clearance = LocalScreenMetrics.current.bottomContentPadding().coerceAtLeast(120.dp)
    if (reset) com.neoplayer.app.ui.components.NativeAlertDialog(onDismissRequest = { reset = false }, title = { Text("Reset listening history?") },
        text = { Text("Clears history, play counters and Neo learning. Audio, favourites and playlists stay unchanged.") },
        confirmButton = { TextButton(onClick = { reset = false; onClearHistory() }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancel") } })
    val backdrop=rememberReplayBackdrop(report.albums.firstOrNull()?.artwork ?: report.songs.firstOrNull()?.artwork,light=false)
    val context=androidx.compose.ui.platform.LocalContext.current
    val shareScope=rememberCoroutineScope()
    var shareBusy by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }
    val preferences=remember { context.getSharedPreferences("replay_appearance",android.content.Context.MODE_PRIVATE) }
    var solid by remember { mutableStateOf(preferences.getBoolean("reduce_transparency",false)) }
    DisposableEffect(preferences) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs,key ->
            if(key=="reduce_transparency") solid=prefs.getBoolean(key,false)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    ReplayBackdropProvider(backdrop,solid) {
    MaterialTheme(colorScheme=darkColorScheme(primary=ReplayCoral,background=Color(0xFF111113),surface=Color(0xFF1C1C1E),
        onSurface=Color.White,onBackground=Color.White,onSurfaceVariant=Color.White.copy(alpha=.68f))) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF111113)).testTag("replay_dashboard")) {

        @Composable fun header() {
            Column(Modifier.fillMaxWidth().background(Color(0xFF111113))
                .padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text("Neo Recap", Modifier.weight(1f), fontSize = 30.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold)
                    IconButton(enabled=!shareBusy,onClick={
                        shareBusy=true
                        shareScope.launch { try {
                            com.neoplayer.app.ui.replaystory.shareStoryCard(context,exportReplayPoster(context,report))
                        } catch(cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch(_: Exception) { shareError="Could not share Recap. Please try again." }
                        finally { shareBusy=false } }
                    }) { Icon(com.neoplayer.app.ui.components.NeoActionIcons.Share,"Share Recap") }
                    Box {
                        ReplayPill(if (range == ReplayRange.ALL_TIME) "All Time ⌄" else "$year ⌄", false) { yearMenu = true }
                        com.neoplayer.app.ui.components.NativeMenu(yearMenu, { yearMenu = false }) {
                            years.forEach { item -> DropdownMenuItem(text = { Text("$item") }, onClick = { year = item; range = ReplayRange.YEAR; yearMenu = false }) }
                            DropdownMenuItem(text = { Text("All Time") }, onClick = { range = ReplayRange.ALL_TIME; yearMenu = false })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("Reset listening history") }, onClick = { reset = true; yearMenu = false })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("replay_months"), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    @Composable fun tab(label: String, active: Boolean, click: () -> Unit) {
                        Text(label, Modifier.semantics { selected = active }.clickable(onClick = click).heightIn(min=48.dp).padding(vertical = 14.dp),
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (active) 1f else 0.7f))
                    }
                    tab("$year", range == ReplayRange.YEAR) { range = ReplayRange.YEAR }
                    (1..12).forEach { item -> tab(Month.of(item).getDisplayName(TextStyle.SHORT, Locale.getDefault()), range == ReplayRange.MONTHS && month == item) { range = ReplayRange.MONTHS; month = item } }
                }
            }
        }
        @Composable fun intro() {
            if(loading) {
                Text("Preparing your local Recap…",fontSize=22.sp)
                CircularProgressIndicator()
                return
            }
            if (LocalNeoTheme.current.reducedMotion) {
                Text("Reduced motion · Artwork and static frost remain available.",
                    modifier = Modifier.replayLiquidGlass(RoundedCornerShape(20.dp)).padding(12.dp),
                    style = MaterialTheme.typography.bodySmall)

            }
            ReplayHero(report) { reel = report }
            if (!report.unlocked) ReplayGroup {
                Text("Your ${period.label} story is still growing", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("${report.plays} / 15 qualifying plays • ${report.minutes} / 30 minutes", style = tabularNumericStyle(14f), modifier = Modifier.testTag("replay_unlock_progress"))
                LinearProgressIndicator(progress = { report.unlockProgress }, color = ReplayCoral, modifier = Modifier.fillMaxWidth())
                Text("At least 30 seconds per play, or half of a shorter track. Both milestones unlock your reel.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick={reel=report}) { Text("Explore your Recap") }
            }
        }
        @Composable fun footer() {
            Text("Private, on-device Neo Recap · Durable history since this upgrade, plus retained legacy events. Missing older history cannot be recovered. Legacy times may be estimated. Genre shares use listening time. No global listener rankings are collected.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ReplayAdaptiveFrame(Modifier.fillMaxSize(),main={split ->
            LazyColumn(Modifier.fillMaxSize().testTag("replay_dashboard_list"),contentPadding=PaddingValues(bottom=clearance),verticalArrangement=Arrangement.spacedBy(24.dp)) {
                stickyHeader { header() }
                item { Column(Modifier.widthIn(max=680.dp).fillMaxWidth().padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(28.dp)) {
                    intro()
                    if(!loading) { ReplayMetrics(counts); ReplayListeningRhythm(rhythm) }
                    shareError?.let { Text(it,color=Color.White.copy(alpha=.7f)) }
                    if(!split && !loading) {
                        NeoRecapDashboardShelves(report,onPlayTracks);ReplayGenres(report)
                        NeoRecapMonthlyPicks(analytics,allTracks,onPlayTracks)
                        NeoRecapMilestones(report,analytics)
                    }
                    if(split) footer()
                } }
                if(!split && !loading) item { ReplayPlaylist(report,onPlayTracks,onSaveReplayPlaylist) }
                if(!split) item { Column(Modifier.padding(horizontal=24.dp)) { footer() } }
            }
        },supporting={
            LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(top=24.dp,bottom=clearance),verticalArrangement=Arrangement.spacedBy(28.dp)) {
                item { Column(Modifier.widthIn(max=680.dp).fillMaxWidth().padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(28.dp)) {
                    if(loading) Text("Preparing your local Recap…") else {
                    NeoRecapDashboardShelves(report,onPlayTracks);ReplayGenres(report)
                    NeoRecapMonthlyPicks(analytics,allTracks,onPlayTracks)
                    NeoRecapMilestones(report,analytics)
                    }
                } }
                if(!loading) item { ReplayPlaylist(report,onPlayTracks,onSaveReplayPlaylist) }
            }
        })
    }
    reel?.let { com.neoplayer.app.ui.replaystory.NeoRecapStoryScreen(it, analytics, onPauseLibrary, onDismiss = { reel = null }) }
    }
    }
}

@Composable internal fun ReplayPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(label, Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF1C1C1E))
        .background(if (selected) ReplayCoral else Color.Transparent).semantics { this.selected = selected }
        .clickable(onClick = onClick).heightIn(min=48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        color = if (selected) Color(0xFF0A0A0C) else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
}

@Composable internal fun ReplayGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(Color(0xFF1C1C1E),RoundedCornerShape(24.dp))
        .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable private fun ReplayHero(report: ReplayReport, onReel: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 300.dp).clip(RoundedCornerShape(26.dp)).testTag("replay_hero"), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(ReplayCoral,Color(0xFF9D174D),Color(0xFF3D0C31)))))
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.radialGradient(listOf(Color(0xFFCC236C).copy(alpha=.85f),Color.Transparent),
                center=androidx.compose.ui.geometry.Offset(size.width*.8f,size.height*.25f),radius=size.width.coerceAtLeast(1f)*.8f))
        }
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha=.22f)))
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("YOUR ${report.period.label.uppercase()} RECAP", color = Color.White, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
            Text("Replay your year\nin music.", fontSize = 38.sp, lineHeight = 40.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Button(onClick = onReel, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF17171B)), modifier = Modifier.testTag("replay_launch")) { Icon(Icons.Filled.PlayArrow, null); Text("Highlight Reel") }
        }
    }
}

@Composable private fun ReplayMetrics(counts: ReplayCounts) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(counts.minutes to "MINUTES LISTENED", counts.artists.toLong() to "ARTISTS PLAYED", counts.songs.toLong() to "SONGS PLAYED").forEach { (value, label) ->
            Column(Modifier.weight(1f)) {
                Text("$value", style = tabularNumericStyle(32f), fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                Text(label, fontSize = 10.sp, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable private fun ReplayArtists(report: ReplayReport, play: (List<TrackEntity>, Int) -> Unit) {
    var all by remember(report.period) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ReplayHeading("Top Artists", if (all) "Show less" else "See all") { all = !all }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            itemsIndexed(report.artists.take(if (all) 100 else 5)) { index, artist ->
                Box(Modifier.width(180.dp).aspectRatio(3f / 4f).clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF25232B)).clickable(enabled = artist.tracks.isNotEmpty()) { play(artist.tracks, 0) }) {
                    AsyncImage(artist.artwork, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.85f)))))
                    Text("${index + 1}", Modifier.align(Alignment.TopStart).padding(14.dp), style = tabularNumericStyle(64f, Color.White), fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp)
                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        Text(artist.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text("${artist.minutes} minutes", style = tabularNumericStyle(12f, Color.White.copy(alpha = 0.8f)))
                    }
                }
            }
        }
    }
}

@Composable private fun ReplaySongs(report: ReplayReport, play: (List<TrackEntity>, Int) -> Unit) {
    var expanded by remember(report.period) { mutableStateOf(false) }
    val host = LocalSongActions.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ReplayHeading("Top Songs", if (expanded) "Top 5" else "Top 10") { expanded = !expanded }
        report.songs.take(if (expanded) 10 else 5).forEachIndexed { index, song ->
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(enabled = song.tracks.isNotEmpty()) { play(song.tracks.take(1), 0) }, verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", Modifier.width(28.dp), style = tabularNumericStyle(22f, MaterialTheme.colorScheme.onSurface), fontWeight = FontWeight.Bold)
                NeoAlbumArtwork(song.artwork, song.title, Modifier.size(48.dp), cornerRadius = 8.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(song.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${song.plays} plays\n${song.minutes} min", style = tabularNumericStyle(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(enabled = song.tracks.isNotEmpty(), onClick = { song.tracks.firstOrNull()?.let { host.open(it.id, report.playlist.map { row -> row.id }, null, "replay") } }) { Icon(Icons.Filled.MoreHoriz, "Song actions for ${song.title}") }
            }
            if (index < minOf(report.songs.size, if (expanded) 10 else 5) - 1) HorizontalDivider(Modifier.padding(start = 88.dp), thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        }
    }
}

@Composable private fun ReplayAlbums(report: ReplayReport, play: (List<TrackEntity>, Int) -> Unit) {
    val host = LocalSongActions.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Top Albums", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        report.albums.take(5).forEachIndexed { index, album ->
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(enabled = album.tracks.isNotEmpty()) { play(album.tracks, 0) }, verticalAlignment = Alignment.CenterVertically) {
                NeoAlbumArtwork(album.artwork, album.title, Modifier.size(48.dp), cornerRadius = 8.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(album.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${album.plays} plays", style = tabularNumericStyle(11f))
                IconButton(enabled = album.tracks.isNotEmpty(), onClick = { album.tracks.firstOrNull()?.let { host.browse(album.title, album.tracks.map { row -> row.id }) } }) { Icon(Icons.Filled.MoreHoriz, "Album actions for ${album.title}") }
            }
            if (index < minOf(report.albums.size, 5) - 1) HorizontalDivider(Modifier.padding(start = 60.dp), thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        }
    }
}

@Composable private fun ReplayGenres(report: ReplayReport) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your listening palette", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        report.genres.take(12).chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { genre -> Text("${genre.name} · ${genre.percent}%", Modifier.weight(1f).background(Color(0xFF1C1C1E),RoundedCornerShape(18.dp)).padding(12.dp), style = tabularNumericStyle(12f)) }
        } }
    }
}

@Composable private fun ReplayPlaylist(report: ReplayReport, play: (List<TrackEntity>, Int) -> Unit,
    save: (suspend (String, List<Long>) -> Boolean)? = null) {
    val scope = rememberCoroutineScope()
    var saving by remember(report.period) { mutableStateOf(false) }
    var saved by remember(report.period) { mutableStateOf(false) }
    var expanded by remember(report.period) { mutableStateOf(false) }
    val host = LocalSongActions.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().clipToBounds()) {
            ReplayArtworkBackground(rememberReplayBackdrop(report.songs.firstOrNull()?.artwork),Modifier.matchParentSize(),reduced=LocalNeoTheme.current.reducedMotion,allTime=report.period.range==ReplayRange.ALL_TIME,recordBounds=false)
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().height(160.dp).clipToBounds().clearAndSetSemantics {}) {
                    Text(if (report.period.range == ReplayRange.ALL_TIME) "∞" else "’${report.period.year % 100}",
                        modifier=Modifier.offset(x=(-12).dp,y=(-24).dp),style=tabularNumericStyle(196f,Color.White.copy(alpha=.75f)),
                        fontWeight=FontWeight.ExtraBold,letterSpacing=(-8).sp,maxLines=1)
                }
                Text(if(report.period.range==ReplayRange.ALL_TIME) "Neo Recap" else "Neo Recap ’${report.period.year%100}",fontSize=32.sp,fontWeight=FontWeight.Bold,color=Color.White)
                Text(report.playlistTitle, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("${report.playlist.size} available tracks · Updates with your listening", style = tabularNumericStyle(12f, Color.White.copy(alpha = 0.8f)))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { play(report.playlist, 0) }, enabled = report.playlist.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF17171B))) { Icon(Icons.Filled.PlayArrow, null); Text("Play") }
                    OutlinedButton(onClick = { play(report.playlist.shuffled(), 0) }, enabled = report.playlist.isNotEmpty(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Icon(Icons.Filled.Shuffle, null); Text("Shuffle") }
                }
                if (save != null) TextButton(enabled = !saving && !saved && report.playlist.isNotEmpty(),
                    onClick = {
                        saving = true
                        scope.launch {
                            try { saved = save(report.playlistTitle, report.playlist.map { it.id }) }
                            finally { saving = false }
                        }
                    }, modifier = Modifier.testTag("replay_save_playlist")) {
                    Text(if (saved) "Saved to Playlists" else if (saving) "Saving…" else "Save to Playlists", color = Color.White)
                }
            }
        }
        report.playlist.take(if (expanded) 100 else 5).forEachIndexed { index, track ->
            Row(Modifier.fillMaxWidth().clickable { play(report.playlist, index) }.padding(horizontal=24.dp,vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", Modifier.width(32.dp), style = tabularNumericStyle(17f, MaterialTheme.colorScheme.onSurface))
                NeoAlbumArtwork(track.artworkUri, replayLabel(track.album), Modifier.size(48.dp), cornerRadius = 8.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) { Text(replayLabel(track.title), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(replayLabel(track.artist), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = { host.open(track.id, report.playlist.map { it.id }, null, "replay:top100") }) { Icon(Icons.Filled.MoreHoriz, "Recap actions for ${replayLabel(track.title)}") }
            }
            if (index < minOf(report.playlist.size, if (expanded) 100 else 5) - 1) HorizontalDivider(Modifier.padding(start = 92.dp), thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        }
        if (report.playlist.size > 5) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show less" else "Show ranked tracklist", color = MaterialTheme.colorScheme.onSurface) }
    }
}

@Composable private fun ReplayHeading(title: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        TextButton(onClick = onClick) { Text(action, color = MaterialTheme.colorScheme.onSurface) }
    }
}
