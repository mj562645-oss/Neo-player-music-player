package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ArtistEntity
import com.example.data.local.ArtistRadarEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.liquidGlass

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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 186.dp),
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
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(14.dp))
                        } else {
                            Icon(Icons.Filled.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text("Sync Radar", color = Color.White, fontSize = 12.sp)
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
                                            color = if (artist.isFollowed) Color.White else MaterialTheme.colorScheme.onSurface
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
    onDismiss: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenRadar: () -> Unit,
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
                    .liquidGlass(shape = RoundedCornerShape(26.dp))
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
                            "Radar Notifications",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Trending songs and latest releases from your followed and top artists",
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

                if (items.isEmpty()) {
                    Text(
                        "No radar updates yet. Open Music Radar and tap Sync to fetch charts and new releases.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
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
                        Text("Open Radar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(
                width = 1.dp,
                color = if (!item.isRead) neo.palette.accent.copy(alpha = 0.52f) else Color.White.copy(alpha = 0.09f),
                shape = RoundedCornerShape(16.dp)
            )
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Tune In", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
