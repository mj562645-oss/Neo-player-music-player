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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = metrics.gutter,
                end = metrics.gutter,
                bottom = if (metrics.compactHeight) 172.dp else 186.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Discover & Radar", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = "Followed artist drops & regional charts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LiquidGlassButton(isPrimary = true, onClick = onSyncRadar) {
                        if (isSyncing) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(14.dp))
                        } else {
                            Icon(Icons.Filled.Refresh, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text("Sync Radar", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp)
                    }
                }
            }

            item {
                LiquidGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Trending Chart Region", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            Text("Choose which country's charts to track", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            val regionLabel = RadarRegions.firstOrNull { it.first == selectedRegion }?.second ?: selectedRegion
                            LiquidGlassButton(onClick = { showRegionMenu = true }) {
                                Text(regionLabel, fontSize = 12.sp)
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Filled.KeyboardArrowDown, null, modifier = Modifier.size(15.dp))
                            }
                            DropdownMenu(expanded = showRegionMenu, onDismissRequest = { showRegionMenu = false }) {
                                RadarRegions.forEach { (code, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onSelectRegion(code)
                                            showRegionMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (artists.isNotEmpty()) {
                item {
                    Text("Your Artists", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(artists.take(15), key = { it.name }) { artist ->
                            LiquidGlassCard(
                                onClick = { onOpenArtist(artist) },
                                contentPadding = PaddingValues(12.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(108.dp)) {
                                    NeoAlbumArtwork(
                                        artworkUri = artist.artworkUri,
                                        seed = artist.name,
                                        modifier = Modifier.size(66.dp),
                                        isCircular = true
                                    )
                                    Spacer(Modifier.height(7.dp))
                                    Text(artist.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(6.dp))
                                    LiquidGlassChip(
                                        selected = artist.isFollowed,
                                        onClick = { onToggleFollowArtist(artist.name, artist.isFollowed) }
                                    ) {
                                        Text(
                                            text = if (artist.isFollowed) "Following" else "Follow",
                                            fontSize = 11.sp,
                                            color = if (artist.isFollowed) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                item {
                    LiquidGlassCard(onClick = { onPlaySmartMix(tracks.shuffled().take(25)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Radar, null, tint = neo.palette.accent, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Generate Smart Discovery Mix", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text("Shuffled deep cuts from your local artists", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Filled.PlayArrow, null, tint = neo.palette.accent)
                        }
                    }
                }
            }

            item {
                Text("Radar Feed & Regional Charts", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }

            if (radarItems.isEmpty()) {
                item {
                    LiquidGlassCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No radar alerts cached yet", style = MaterialTheme.typography.titleSmall)
                            Text("Tap Sync Radar to fetch regional charts and updates for your followed artists.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(radarItems, key = { it.id }) { item ->
                    RadarRowCard(
                        item = item,
                        onTuneIn = {
                            onMarkRadarRead(item.id)
                            val matching = tracks.filter {
                                it.artist.contains(item.artistName, true) || it.title.contains(item.title, true)
                            }
                            if (matching.isNotEmpty()) onPlaySmartMix(matching)
                        }
                    )
                }
            }
        }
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
                        tint = if (track.isFavourite) neo.palette.accent else MaterialTheme.colorScheme.autoInk,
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
private fun RadarRowCard(
    item: ArtistRadarEntity,
    onTuneIn: () -> Unit
) {
    val neo = LocalNeoTheme.current
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(
                width = 1.dp,
                color = if (!item.isRead) neo.palette.accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.14f),
                shape = shape
            )
    ) {
        if (!item.artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = item.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xDE0C0F17),
                            Color(0xB80C0F17),
                            Color(0x880C0F17)
                        )
                    )
                )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeoAlbumArtwork(
                artworkUri = item.artworkUri,
                seed = "${item.artistName}-${item.title}",
                modifier = Modifier.size(42.dp),
                cornerRadius = 9.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val headline = if (item.isTrending && item.chartRank > 0) {
                    "#${item.chartRank} Trending: ${item.title}"
                } else {
                    "${item.artistName}: ${item.title}"
                }
                Text(
                    headline,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.autoInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val regionName = RadarRegions.firstOrNull { it.first == item.region }?.second
                    ?.substringBefore(" (") ?: item.region
                val sub = if (item.isTrending) {
                    "${item.artistName} is charting in $regionName Top Songs"
                } else {
                    "Latest release (${item.releaseDate}) ready to tune in"
                }
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            LiquidGlassButton(
                isPrimary = true,
                onClick = onTuneIn,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Tune In", color = MaterialTheme.colorScheme.autoInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
