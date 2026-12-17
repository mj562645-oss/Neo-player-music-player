package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.ArtistEntity
import com.neoplayer.app.data.local.ArtistRadarEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LiveEqualizerBars
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.tabularNumericStyle
import com.neoplayer.app.ui.theme.autoInk
import com.neoplayer.app.ui.theme.readableSp

val RadarRegions = listOf(
    "US" to "United States (US)",
    "GB" to "United Kingdom (GB)",
    "ZW" to "Zimbabwe (ZW)",
    "ZA" to "South Africa (ZA)",
    "NG" to "Nigeria (NG)",
    "DE" to "Germany (DE)",
    "FR" to "France (FR)",
    "JP" to "Japan (JP)",
    "BR" to "Brazil (BR)"
)

@Composable
fun DiscoverScreen(
    artists: List<ArtistEntity>,
    tracks: List<TrackEntity>,
    radarItems: List<ArtistRadarEntity>,
    selectedRegion: String,
    isSyncing: Boolean,
    onSelectRegion: (String) -> Unit,
    onSyncRadar: () -> Unit,
    onToggleFollowArtist: (String, Boolean) -> Unit,
    onPlaySmartMix: (List<TrackEntity>) -> Unit,
    onMarkRadarRead: (Long) -> Unit,
    onOpenArtist: (ArtistEntity) -> Unit
) {
    val neo = LocalNeoTheme.current
    var showRegionMenu by remember { mutableStateOf(false) }
    val metrics = LocalScreenMetrics.current
    val featured = remember(radarItems) { radarItems.filterNot { it.isTrending }.take(12) }
    fun tune(item: ArtistRadarEntity) {
        onMarkRadarRead(item.id)
        val matching = tracks.filter { it.artist.equals(item.artistName, true) || it.title.equals(item.title, true) }
        if (matching.isNotEmpty()) onPlaySmartMix(matching)
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp,
            bottom = metrics.bottomContentPadding() + 32.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Discover & Radar", fontSize = 33.sp, lineHeight = 35.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.6).sp)
                        Text("Followed artist drops & regional charts", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = onSyncRadar, enabled = !isSyncing, contentPadding = PaddingValues(start = 8.dp)) {
                        if (isSyncing) CircularProgressIndicator(Modifier.size(14.dp), color = neo.activeAccent, strokeWidth = 1.5.dp)
                        Text(if (isSyncing) "Syncing…" else "Sync Radar", color = neo.activeAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, softWrap = false)
                    }
                }
            }
            item {
                Column {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Trending Chart Region", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box {
                            TextButton(onClick = { showRegionMenu = true }, contentPadding = PaddingValues(start = 6.dp)) {
                                Text(RadarRegions.firstOrNull { it.first == selectedRegion }?.second ?: selectedRegion,
                                    color = neo.activeAccent, fontSize = 12.sp, maxLines = 1, softWrap = false)
                                Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(16.dp), tint = neo.activeAccent)
                            }
                            DropdownMenu(showRegionMenu, { showRegionMenu = false }) {
                                RadarRegions.forEach { (code, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { onSelectRegion(code); showRegionMenu = false }) }
                            }
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.outline)
                }
            }
            if (artists.isNotEmpty()) item {
                Text("Your Artists", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(artists.take(15), key = { it.name }) { artist ->
                        Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            NeoAlbumArtwork(artist.artworkUri, artist.name, Modifier.size(112.dp).clickable { onOpenArtist(artist) }, isCircular = true)
                            Text(artist.name, Modifier.padding(top = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { onToggleFollowArtist(artist.name, artist.isFollowed) }, contentPadding = PaddingValues(0.dp)) {
                                Text(if (artist.isFollowed) "Following" else "Follow", color = neo.activeAccent, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            if (tracks.isNotEmpty()) item {
                Column {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onPlaySmartMix(tracks.shuffled().take(25)) }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).background(neo.activeAccent.copy(alpha = 0.12f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Radar, null, tint = neo.activeAccent)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text("Generate Smart Discovery Mix", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Shuffled deep cuts from your local artists", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Filled.PlayArrow, "Play discovery mix", tint = neo.activeAccent)
                    }
                    androidx.compose.material3.HorizontalDivider(thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.outline)
                }
            }
            if (featured.isNotEmpty()) item {
                Text("Featured Releases", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(featured, key = { it.id }) { release -> Column(Modifier.width(144.dp).clickable { tune(release) }) {
                        NeoAlbumArtwork(release.artworkUri, release.title, Modifier.size(144.dp), cornerRadius = 10.dp)
                        Text(release.title, Modifier.padding(top = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${release.artistName} · ${release.releaseDate}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } }
                }
            }
            item { Text("Radar Feed & Regional Charts", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            if (radarItems.isEmpty()) item {
                Text("No radar alerts cached yet. Sync Radar to fetch regional charts and updates for your followed artists.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
            }
            items(radarItems, key = { it.id }) { item -> RadarRowCard(item) { tune(item) } }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(32.dp).background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
    }
}

@Composable
fun RadarNotificationsDialog(
    items: List<ArtistRadarEntity>,
    tracks: List<TrackEntity>,
    playbackState: PlaybackUiState = PlaybackUiState(),
    onDismiss: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenRadar: () -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onToggleLike: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onTuneIn: (ArtistRadarEntity, List<TrackEntity>) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .heightIn(max = 760.dp)
                    .liquidGlass(shape = RoundedCornerShape(26.dp), elevated = true)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Live Music & Radar Notifications",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Active playback session & latest drops from your artists",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                // Live Now-Playing Music Notification Item with Playing Song's Album Art Background
                playbackState.currentTrack?.let { activeTrack ->
                    LiveMusicNotificationItem(
                        track = activeTrack,
                        playbackState = playbackState,
                        onTogglePlayPause = onTogglePlayPause,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onToggleLike = onToggleLike,
                        onOpenNowPlaying = {
                            onDismiss()
                            onOpenNowPlaying()
                        }
                    )
                }

                if (items.isEmpty()) {
                    Text(
                        "No radar updates yet. Open Music Radar and tap Sync to fetch charts and new releases.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(items.take(15), key = { it.id }) { item ->
                            RadarRowCard(
                                item = item,
                                onTuneIn = {
                                    val matching = tracks.filter {
                                        it.artist.contains(item.artistName, true) || it.title.contains(item.title, true)
                                    }
                                    onTuneIn(item, matching)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onMarkAllRead) {
                        Text(
                            "Mark All Read",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.5.sp
                        )
                    }
                    LiquidGlassButton(
                        isPrimary = true,
                        onClick = {
                            onDismiss()
                            onOpenRadar()
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text("Open Radar", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMusicNotificationItem(
    track: TrackEntity,
    playbackState: PlaybackUiState,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val neo = LocalNeoTheme.current
    val shape = RoundedCornerShape(20.dp)
    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.1.dp, Color.White.copy(alpha = 0.28f), shape)
            .glassmorphicPhaser(enabled = playbackState.isPlaying, intensity = 1.0f)
            .clickable(onClick = onOpenNowPlaying)
    ) {
        // Full-bleed Album Art of the currently playing song as background image
        NeoAlbumArtwork(
            artworkUri = track.artworkUri,
            seed = "${track.album}-${track.artist}",
            modifier = Modifier.matchParentSize(),
            cornerRadius = 0.dp
        )
        if (!track.artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = track.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }

        // Sleek horizontal glass gradient so song art shines vividly while text stays razor-sharp
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xD9090B12),
                        0.58f to Color(0x9E090B12),
                        1.0f to Color(0x66090B12)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiveEqualizerBars(
                        isPlaying = playbackState.isPlaying,
                        color = if (playbackState.isPlaying) neo.activeAccent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.7f),
                        barCount = 4,
                        barWidth = 2.5.dp,
                        modifier = Modifier.height(11.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (playbackState.isPlaying) "LIVE NOW PLAYING" else "PAUSED",
                        fontSize = readableSp(9.5f),
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.autoInk
                    )
                }

                Text(
                    text = "${LrcParser.formatTimestamp(playbackState.positionMs)} / ${LrcParser.formatTimestamp(playbackState.durationMs)}",
                    style = tabularNumericStyle(11f, MaterialTheme.colorScheme.autoInk.copy(alpha = 0.85f))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeoAlbumArtwork(
                    artworkUri = track.artworkUri,
                    seed = "${track.album}-${track.artist}",
                    modifier = Modifier
                        .size(46.dp)
                        .border(1.2.dp, Color.White.copy(alpha = 0.40f), CircleShape),
                    isCircular = true
                )
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.autoInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} · ${track.album}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (track.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (track.isFavourite) neo.activeAccent else MaterialTheme.colorScheme.autoInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.SkipPrevious, "Previous", tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.autoInk)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color(0xFF0B0D13),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.SkipNext, "Next", tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(20.dp))
                }
            }

            // Live track progress hairline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.20f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(neo.activeAccent)
                )
            }
        }
    }
}

@Composable
private fun RadarRowCard(item: ArtistRadarEntity, onTuneIn: () -> Unit) {
    var options by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onTuneIn), verticalAlignment = Alignment.CenterVertically) {
            if (item.chartRank > 0) Text("${item.chartRank}", Modifier.width(28.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            NeoAlbumArtwork(item.artworkUri, item.title, Modifier.size(44.dp), cornerRadius = 8.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.artistName, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box {
                IconButton(onClick = { options = true }) { Icon(Icons.Filled.MoreHoriz, "Release options") }
                DropdownMenu(options, { options = false }) {
                    DropdownMenuItem(text = { Text("Play matching library songs") }, onClick = { options = false; onTuneIn() })
                }
            }
        }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 56.dp), thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.outline)
    }
}
