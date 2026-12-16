package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.neoplayer.app.ui.components.songActions
import com.neoplayer.app.ui.components.collectionActions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import com.neoplayer.app.ui.theme.LocalBottomBarHeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.AlbumEntity
import com.neoplayer.app.data.local.ArtistEntity
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.NeoGeneratedMix
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.components.MixCollageArtwork
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.GlassmorphicPhaserHalo
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LiveEqualizerBars
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.tabularNumericStyle
import java.util.Calendar
import com.neoplayer.app.ui.theme.autoInk
import com.neoplayer.app.ui.theme.readableSp

private enum class HomeFilter(val label: String) {
    ALL("All"),
    MUSIC("Music"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

private data class QuickAccessItem(
    val title: String,
    val subtitle: String,
    val artworkUri: String?,
    val isHeartTile: Boolean = false,
    val isLivePlaying: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun HomeScreen(
    tracks: List<TrackEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<PlaylistEntity>,
    favourites: List<TrackEntity>,
    recentTracks: List<TrackEntity>,
    heavyRotation: List<TrackEntity>,
    history: List<ListeningHistoryEntity>,
    madeForYouMixes: List<NeoGeneratedMix> = emptyList(),
    isScanning: Boolean,
    playbackState: PlaybackUiState = PlaybackUiState(),
    onScanDevice: () -> Unit,
    onPickSafFiles: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onToggleLike: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onOpenAlbum: (AlbumEntity) -> Unit,
    onOpenArtist: (ArtistEntity) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onNavigateSongs: () -> Unit,
    onNavigateAlbums: () -> Unit,
    onNavigateArtists: () -> Unit,
    onNavigatePlaylists: () -> Unit,
    onNavigateFavourites: () -> Unit,
    onNavigateRecent: () -> Unit = onNavigateSongs,
    onOpenStats: () -> Unit,
    wideLayout: Boolean = false
) {
    val neo = LocalNeoTheme.current
    var selectedFilter by rememberSaveable { mutableStateOf(HomeFilter.ALL) }
    val newlyAdded = remember(tracks) { tracks.sortedByDescending { it.dateAdded }.take(12) }

    val (greeting, timeMixTitle) = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning" to "Morning Mix"
            in 12..16 -> "Good afternoon" to "Afternoon Mix"
            in 17..20 -> "Good evening" to "Evening Mix"
            else -> "Good night" to "Midnight Mix"
        }
    }

    val activeTrack = playbackState.currentTrack
    val heroTrack = remember(activeTrack, heavyRotation, recentTracks, tracks) {
        activeTrack ?: heavyRotation.firstOrNull() ?: recentTracks.firstOrNull() ?: tracks.firstOrNull()
    }

    val metrics = LocalScreenMetrics.current

    @Composable fun liveHero() {
        val hero = heroTrack ?: return
                        HomeLiveHeroStageCard(
                            track = hero,
                            compactWide = wideLayout,
                            isCurrentTrack = activeTrack?.id == hero.id,
                            isPlaying = activeTrack?.id == hero.id && playbackState.isPlaying,
                            progress = if (activeTrack?.id == hero.id && playbackState.durationMs > 0L) {
                                (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f,
                            timeMixTitle = timeMixTitle,
                            onCardClick = {
                                if (activeTrack?.id == hero.id) {
                                    onOpenNowPlaying()
                                } else {
                                    val idx = tracks.indexOfFirst { it.id == hero.id }.coerceAtLeast(0)
                                    onPlayTracks(tracks, idx)
                                }
                            },
                            onTogglePlayPause = {
                                if (activeTrack?.id == hero.id) {
                                    onTogglePlayPause()
                                } else {
                                    val idx = tracks.indexOfFirst { it.id == hero.id }.coerceAtLeast(0)
                                    onPlayTracks(tracks, idx)
                                }
                            },
                            onNext = {
                                if (activeTrack != null) onNext()
                                else onPlayTracks(tracks.shuffled(), 0)
                            },
                            onToggleLike = {
                                if (activeTrack?.id == hero.id) onToggleLike()
                            }
                        )
    }
    @Composable fun quickAccess() {
                    val topArtist = artists.firstOrNull()
                    val quickItems = remember(
                        tracks,
                        favourites,
                        heavyRotation,
                        recentTracks,
                        artists,
                        timeMixTitle,
                        activeTrack?.id,
                        playbackState.isPlaying
                    ) {
                        buildList {
                            add(
                                QuickAccessItem(
                                    title = "Liked Songs",
                                    subtitle = if (favourites.isEmpty()) "Favourite tracks" else "${favourites.size} liked songs",
                                    artworkUri = favourites.firstOrNull()?.artworkUri,
                                    isHeartTile = favourites.isEmpty(),
                                    onClick = {
                                        if (favourites.isNotEmpty()) onPlayTracks(favourites, 0)
                                        else onNavigateFavourites()
                                    }
                                )
                            )
                            val repeatTop = heavyRotation.firstOrNull() ?: tracks.firstOrNull()
                            add(
                                QuickAccessItem(
                                    title = repeatTop?.title ?: "On Repeat",
                                    subtitle = repeatTop?.artist ?: "Heavy Rotation",
                                    artworkUri = repeatTop?.artworkUri,
                                    isLivePlaying = repeatTop != null && activeTrack?.id == repeatTop.id && playbackState.isPlaying,
                                    onClick = {
                                        val list = heavyRotation.ifEmpty { tracks }
                                        onPlayTracks(list, 0)
                                    }
                                )
                            )
                            val topGenre = tracks.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key
                                ?.takeIf { it.isNotBlank() } ?: "Other"
                            val genreTrack = tracks.firstOrNull { it.genre == topGenre }
                            add(
                                QuickAccessItem(
                                    title = "$topGenre Mix",
                                    subtitle = genreTrack?.artist ?: "Studio Session",
                                    artworkUri = genreTrack?.artworkUri,
                                    onClick = {
                                        val list = tracks.filter { it.genre == topGenre }.ifEmpty { tracks }
                                        onPlayTracks(list, 0)
                                    }
                                )
                            )
                            if (topArtist != null) {
                                add(
                                    QuickAccessItem(
                                        title = topArtist.name,
                                        subtitle = "${topArtist.trackCount} tracks",
                                        artworkUri = topArtist.artworkUri,
                                        isLivePlaying = activeTrack?.artist.equals(topArtist.name, ignoreCase = true) && playbackState.isPlaying,
                                        onClick = { onOpenArtist(topArtist) }
                                    )
                                )
                            }
                            val midTrack = tracks.getOrNull(tracks.size / 2) ?: tracks.firstOrNull()
                            add(
                                QuickAccessItem(
                                    title = "Daily Mix 1",
                                    subtitle = midTrack?.artist ?: "Curated Mix",
                                    artworkUri = midTrack?.artworkUri,
                                    onClick = { onPlayTracks(tracks.shuffled().take(25), 0) }
                                )
                            )
                            val recTrack = recentTracks.firstOrNull() ?: tracks.lastOrNull()
                            add(
                                QuickAccessItem(
                                    title = timeMixTitle,
                                    subtitle = recTrack?.artist ?: "For right now",
                                    artworkUri = recTrack?.artworkUri,
                                    onClick = {
                                        val pool = (recentTracks + tracks).distinctBy { it.id }.take(25)
                                        onPlayTracks(pool, 0)
                                    }
                                )
                            )
                        }.take(6)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (wideLayout) 0.dp else 16.dp).testTag("home_quick_access"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        quickItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { item ->
                                    val tileShape = RoundedCornerShape(20.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f).testTag("home_shortcut_${item.title}")
                                            .liquidGlass(
                                                shape = tileShape,
                                                highlightBorder = item.isLivePlaying
                                            )
                                            .glassmorphicPhaser(
                                                enabled = item.isLivePlaying,
                                                intensity = 0.9f
                                            )
                                            .clickable(onClick = item.onClick)
                                    ) {
                                        // Subtle live artwork color wash inside each tile so it feels colorful & alive!
                                        if (!item.artworkUri.isNullOrBlank()) {
                                            AsyncImage(
                                                model = item.artworkUri,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .graphicsLayer { alpha = if (neo.isDark) 0.22f else 0.12f }
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            listOf(
                                                                Color(0xAD0D1018),
                                                                Color(0x660D1018)
                                                            )
                                                        )
                                                    )
                                            )
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val ringColor = if (item.isLivePlaying) {
                                                neo.activeAccent
                                            } else {
                                                MaterialTheme.colorScheme.autoInk.copy(alpha = 0.28f)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(CircleShape)
                                                    .border(if (item.isLivePlaying) 1.8.dp else 1.dp, ringColor, CircleShape)
                                                    .padding(2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (item.isHeartTile) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(CircleShape)
                                                            .background(
                                                                Brush.linearGradient(
                                                                    listOf(neo.palette.accent, neo.palette.secondary)
                                                                )
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Favorite,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.autoInk,
                                                            modifier = Modifier.size(19.dp)
                                                        )
                                                    }
                                                } else {
                                                    NeoAlbumArtwork(
                                                        artworkUri = item.artworkUri,
                                                        seed = item.title,
                                                        modifier = Modifier.fillMaxSize(),
                                                        isCircular = true
                                                    )
                                                }
                                            }

                                            Spacer(Modifier.width(10.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (item.isLivePlaying) {
                                                        LiveEqualizerBars(
                                                            isPlaying = true,
                                                            color = neo.activeAccent,
                                                            barCount = 3,
                                                            barWidth = 2.dp,
                                                            modifier = Modifier.height(10.dp)
                                                        )
                                                        Spacer(Modifier.width(5.dp))
                                                    }
                                                    Text(
                                                        text = item.title,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(Modifier.height(1.dp))
                                                Text(
                                                    text = item.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        fun cardWidth(default: Dp, min: Dp, maxColumns: Int): Dp {
            if (!wideLayout) return default
            val available = (maxWidth - 32.dp).coerceAtLeast(0.dp)
            val count = ((available.value + 14f) / (min.value * scale + 14f)).toInt().coerceIn(1, maxColumns)
            return ((available - 14.dp * (count - 1)) / count).coerceAtLeast(1.dp)
        }
        val trackCardWidth = cardWidth(158.dp, 140.dp, 5)
        val mixCardWidth = cardWidth(184.dp, 170.dp, 4)
        val artistCardWidth = cardWidth(114.dp, 112.dp, 6)
        val dockClearance = with(LocalDensity.current) { LocalBottomBarHeight.current.toDp() } + 24.dp
        LazyColumn(
            modifier = Modifier
                .widthIn(max = if (wideLayout) 1800.dp else 980.dp)
                .fillMaxSize().testTag("home_feed"),
            // 206dp clears the floating dock; a short phone spends that on content instead.
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = if (wideLayout) dockClearance else if (metrics.compactHeight) 190.dp else 206.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (metrics.compactHeight) 16.dp else 22.dp)
        ) {
            // 1. Living Greeting Header + Sonic Pulse Pill + Capsule Filter Bar
            item {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    val inlineHeader = maxWidth >= 660.dp

                    @Composable
                    fun GreetingAndLiveStatus() {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = greeting,
                                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = when {
                                        activeTrack != null && playbackState.isPlaying ->
                                            "Spinning ${activeTrack.artist} · Chameleon Glass Active"
                                        tracks.isNotEmpty() ->
                                            "${tracks.size} songs · ${albums.size} albums ready for $timeMixTitle"
                                        else ->
                                            "Scan or import music to ignite your studio"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (tracks.isNotEmpty()) {
                                Spacer(Modifier.width(10.dp))
                                Row(
                                    modifier = Modifier
                                        .liquidGlass(
                                            shape = RoundedCornerShape(50),
                                            highlightBorder = playbackState.isPlaying
                                        )
                                        .clickable {
                                            if (activeTrack != null) onOpenNowPlaying()
                                            else onPlayTracks(tracks.shuffled(), 0)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LiveEqualizerBars(
                                        isPlaying = playbackState.isPlaying,
                                        color = neo.activeAccent,
                                        barCount = 4,
                                        barWidth = 2.5.dp,
                                        modifier = Modifier.height(12.dp)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = if (playbackState.isPlaying) "LIVE" else "SHUFFLE",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                        color = MaterialTheme.colorScheme.autoInk
                                    )
                                }
                            }
                        }
                    }

                    @Composable
                    fun GlassFilterCapsule() {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .liquidGlass(shape = RoundedCornerShape(50), elevated = true)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HomeFilter.entries.forEach { filter ->
                                val active = filter == selectedFilter
                                LiquidGlassChip(
                                    selected = active,
                                    insideCapsuleTrack = true,
                                    onClick = { selectedFilter = filter },
                                    modifier = Modifier.testTag("home_filter_${filter.name}").semantics { selected = active }
                                ) {
                                    Text(
                                        text = filter.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        GreetingAndLiveStatus()
                        if (inlineHeader) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                GlassFilterCapsule()
                            }
                        } else {
                            GlassFilterCapsule()
                        }
                    }
                }
            }

            if (tracks.isEmpty()) {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(28.dp),
                        highlightBorder = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .glassmorphicPhaser(enabled = true, intensity = 1.0f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LibraryMusic,
                                contentDescription = null,
                                tint = neo.palette.accent,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "No songs here yet",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                // Say what will happen, not what the button is called. The old copy
                                // asked people to "scan", which sounds like work; nothing here is.
                                text = "Allow access to your files and your music appears here automatically — " +
                                    "and stays up to date as you add more. MP3, FLAC, M4A, WAV, OGG.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LiquidGlassButton(
                                    isPrimary = true,
                                    onClick = onScanDevice,
                                    modifier = Modifier.testTag("empty_scan_button")
                                ) {
                                    Icon(Icons.Filled.Smartphone, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (isScanning) "Adding your songs..." else "Allow Access",
                                        color = MaterialTheme.colorScheme.autoInk
                                    )
                                }
                                LiquidGlassButton(
                                    onClick = onPickSafFiles,
                                    modifier = Modifier.testTag("empty_import_button")
                                ) {
                                    Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick Audio")
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    if (wideLayout && maxWidth >= 900.dp && LocalDensity.current.fontScale <= 1.3f && heroTrack != null && selectedFilter == HomeFilter.ALL) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("home_wide_hero_split"),
                            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(0.45f)) { liveHero() }
                            Box(Modifier.weight(0.55f)) { quickAccess() }
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (heroTrack != null && selectedFilter == HomeFilter.ALL) liveHero()
                        quickAccess()
                    }
                }

                // 3b. Spotify-Style "Made For You · By Neo" Mood & Situation Mixes
                if (madeForYouMixes.isNotEmpty() &&
                    (selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.PLAYLISTS || selectedFilter == HomeFilter.MUSIC)
                ) {
                    item {
                        SectionHeader(
                            title = "Made For You · By Neo",
                            actionLabel = "All Mixes",
                            onAction = onNavigatePlaylists
                        )
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(madeForYouMixes, key = { it.id }) { mix ->
                                LiquidGlassCard(
                                    shape = RoundedCornerShape(22.dp),

                                    contentPadding = PaddingValues(11.dp),
                                    modifier = Modifier
                                        .width(mixCardWidth).testTag("home_neo_mix_${mix.id}")
                                        .collectionActions(mix.title, mix.tracks.map { it.id }) { if (mix.tracks.isNotEmpty()) onPlayTracks(mix.tracks, 0) }
                                        .glassmorphicPhaser(enabled = true, intensity = 0.6f)
                                ) {
                                    Column {
                                        Box {
                                            MixCollageArtwork(
                                                artworkUris = mix.tracks.take(4).map { it.artworkUri },
                                                seed = mix.title,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f),
                                                cornerRadius = 15.dp
                                            )
                                            Text(
                                                text = "BY NEO",
                                                fontSize = readableSp(9f),
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.7.sp,
                                                color = MaterialTheme.colorScheme.autoInk,
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(7.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(neo.activeAccent.copy(alpha = 0.90f))
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(9.dp))
                                        Text(
                                            text = mix.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = mix.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Jump back in
                if (selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.MUSIC) {
                    val jumpList = recentTracks.ifEmpty { tracks.take(12) }
                    item {
                        SectionHeader(title = "Jump back in", actionLabel = "All Songs", onAction = onNavigateSongs)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(jumpList, key = { it.id }) { track ->
                                val isCurrent = activeTrack?.id == track.id
                                Column(
                                    modifier = Modifier
                                        .width(trackCardWidth).then(if (wideLayout) Modifier.liquidGlass(RoundedCornerShape(20.dp)).padding(8.dp) else Modifier)
                                        .homeSongActions(track.id, { jumpList.map { it.id } }, sourceKey = "home:jump") { onPlayTracks(jumpList, jumpList.indexOf(track).coerceAtLeast(0)) }
                                ) {
                                    Box {
                                        NeoAlbumArtwork(
                                            artworkUri = track.artworkUri,
                                            seed = "${track.album}-${track.artist}",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                            cornerRadius = 18.dp
                                        )
                                        if (isCurrent && playbackState.isPlaying) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(8.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.65f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                LiveEqualizerBars(
                                                    isPlaying = true,
                                                    color = neo.activeAccent,
                                                    barCount = 3,
                                                    barWidth = 2.5.dp,
                                                    modifier = Modifier.height(11.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isCurrent) neo.activeAccent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Albums featuring songs you like
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.ALBUMS) && albums.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Albums featuring songs you like",
                            actionLabel = "All Albums",
                            onAction = onNavigateAlbums
                        )
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(albums.take(14), key = { "${it.title}-${it.artist}" }) { album ->
                                Column(
                                    modifier = Modifier
                                        .width(trackCardWidth).then(if (wideLayout) Modifier.liquidGlass(RoundedCornerShape(20.dp)).padding(8.dp) else Modifier)
                                        .clickable { onOpenAlbum(album) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = album.artworkUri,
                                        seed = "${album.title}-${album.artist}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f),
                                        cornerRadius = 18.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = album.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Made For You Smart Mixes
                if (selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.PLAYLISTS) {
                    item {
                        SectionHeader(title = "Made For You", actionLabel = "All Playlists", onAction = onNavigatePlaylists)
                        Spacer(Modifier.height(14.dp))
                        val freshSorted = remember(tracks) { tracks.sortedByDescending { it.dateAdded } }
                        val mixes = remember(tracks, recentTracks, favourites, heavyRotation, timeMixTitle, freshSorted) {
                            listOf(
                                Triple("Daily Mix 1", tracks.take(4), tracks.shuffled().take(25)),
                                Triple(timeMixTitle, (recentTracks + tracks).distinctBy { it.id }.take(4), (recentTracks + tracks).distinctBy { it.id }.take(25)),
                                Triple("Favourites Mix", favourites.ifEmpty { tracks }.take(4), favourites.ifEmpty { tracks }),
                                Triple("Fresh Additions", freshSorted.take(4), freshSorted.take(25)),
                                Triple("Heavy Rotation", heavyRotation.ifEmpty { tracks }.take(4), heavyRotation.ifEmpty { tracks })
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(mixes, key = { it.first }) { (mixName, collageTracks, playList) ->
                                Column(
                                    modifier = Modifier
                                        .width(trackCardWidth).then(if (wideLayout) Modifier.liquidGlass(RoundedCornerShape(20.dp)).padding(8.dp) else Modifier)
                                        .collectionActions(mixName, playList.map { it.id }) { onPlayTracks(playList, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = collageTracks.map { it.artworkUri },
                                        seed = mixName,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f),
                                        cornerRadius = 18.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        text = mixName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val artistsLine = collageTracks.map { it.artist }.distinct().take(2).joinToString(", ")
                                    Text(
                                        text = if (artistsLine.isNotBlank()) "$artistsLine and more" else "Curated Studio Mix",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 7. Recommended Artists
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.ARTISTS) && artists.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Recommended Artists", actionLabel = "All Artists", onAction = onNavigateArtists)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(artists.take(14), key = { it.name }) { artist ->
                                Column(
                                    modifier = Modifier
                                        .width(artistCardWidth).testTag("home_artist_${artist.id}")
                                        .clickable { onOpenArtist(artist) },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = artist.artworkUri,
                                        seed = artist.name,
                                        modifier = if (wideLayout) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(106.dp),
                                        isCircular = true
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Artist",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 8. Rediscover Deep Cuts & Time Capsule
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.PLAYLISTS) && tracks.size >= 4) {
                    item {
                        val deepCuts = remember(tracks) {
                            tracks.sortedBy { it.playCount }.take(20)
                        }
                        val olderGems = remember(tracks) {
                            tracks.sortedBy { it.dateAdded }.take(20)
                        }
                        SectionHeader(title = "Rediscover", actionLabel = "Playlists", onAction = onNavigatePlaylists)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item(key = "rediscover_mix") {
                                Column(
                                    modifier = Modifier
                                        .width(trackCardWidth).then(if (wideLayout) Modifier.liquidGlass(RoundedCornerShape(20.dp)).padding(8.dp) else Modifier)
                                        .collectionActions("Rediscover Mix", deepCuts.map { it.id }) { onPlayTracks(deepCuts, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = deepCuts.take(4).map { it.artworkUri },
                                        seed = "Rediscover Mix",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 18.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text("Rediscover Mix", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    Text(
                                        text = deepCuts.map { it.artist }.distinct().take(2).joinToString(", ") + " and more",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            item(key = "time_capsule") {
                                Column(
                                    modifier = Modifier
                                        .width(trackCardWidth).then(if (wideLayout) Modifier.liquidGlass(RoundedCornerShape(20.dp)).padding(8.dp) else Modifier)
                                        .collectionActions("Your Time Capsule", olderGems.map { it.id }) { onPlayTracks(olderGems, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = olderGems.take(4).map { it.artworkUri },
                                        seed = "Your Time Capsule",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 18.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text("Your Time Capsule", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    Text(
                                        text = olderGems.map { it.artist }.distinct().take(2).joinToString(", ") + " and more",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            items(deepCuts.take(6), key = { "rediscover_${it.id}" }) { gem ->
                                Column(
                                    modifier = Modifier
                                        .width(trackCardWidth).then(if (wideLayout) Modifier.liquidGlass(RoundedCornerShape(20.dp)).padding(8.dp) else Modifier)
                                        .homeSongActions(gem.id, { deepCuts.map { it.id } }, sourceKey = "home:rediscover") { onPlayTracks(deepCuts, deepCuts.indexOf(gem).coerceAtLeast(0)) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = gem.artworkUri,
                                        seed = "${gem.album}-${gem.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 18.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(gem.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Rediscover · ${gem.artist}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // 9. Recently Added Carousel
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.MUSIC) && newlyAdded.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Recently Added", actionLabel = "See All", onAction = onNavigateRecent)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(newlyAdded, key = { "recent_${it.id}" }) { track ->
                                Column(
                                    modifier = Modifier
                                        .width(trackCardWidth).testTag("home_recent_${track.id}").then(if (wideLayout) Modifier.liquidGlass(RoundedCornerShape(20.dp)).padding(8.dp) else Modifier)
                                        .homeSongActions(track.id, { newlyAdded.map { it.id } }, sourceKey = "home:recent") { onPlayTracks(newlyAdded, newlyAdded.indexOf(track).coerceAtLeast(0)) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = track.artworkUri,
                                        seed = "${track.album}-${track.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 18.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(track.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // 10. Listening Insights Card
                item {
                    val totalMin = remember(history) {
                        (history.sumOf { it.durationListenedMs } / 60_000L).toInt()
                    }
                    val topArtistName = remember(history) {
                        history.groupingBy { it.artistName }.eachCount().maxByOrNull { it.value }?.key ?: "—"
                    }
                    val topGenreName = remember(history) {
                        history.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key ?: "—"
                    }

                    LiquidGlassCard(
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .glassmorphicPhaser(enabled = true, intensity = 0.7f)
                            .testTag("home_insights_card"),
                        onClick = onOpenStats
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(neo.palette.accent.copy(alpha = 0.20f))
                                    .border(1.dp, neo.palette.accent.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.BarChart, null, tint = neo.palette.accent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Listening Stats & Weekly Report",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${history.size} plays · ${totalMin / 60}h ${totalMin % 60}m · Top: $topArtistName ($topGenreName)",
                                    style = tabularNumericStyle(11.5f, MaterialTheme.colorScheme.onSurfaceVariant),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open Listening Stats",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-bleed Album-Art Live Hero Stage Card on Home:
 * Paints the playing or featured track's actual album art vividly across the card background,
 * layered with sweeping Glassmorphic Phasers, orbiting GlassmorphicPhaserHalo, live equalizer bars,
 * and instant playback controls so Home feels genuinely alive.
 */
@Composable
private fun HomeLiveHeroStageCard(
    track: TrackEntity,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    progress: Float,
    timeMixTitle: String,
    onCardClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    compactWide: Boolean = false
) {
    val neo = LocalNeoTheme.current
    val shape = RoundedCornerShape(26.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compactWide) 0.dp else 16.dp)
            .liquidGlass(shape).testTag("home_live_hero")
            .clip(shape)
            .border(
                width = 1.1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.autoInk.copy(alpha = 0.42f),
                        neo.activeAccent.copy(alpha = 0.55f),
                        neo.palette.secondary.copy(alpha = 0.38f)
                    )
                ),
                shape = shape
            )
            .glassmorphicPhaser(enabled = true, intensity = 1.15f)
            .homeSongActions(track.id, listOf(track.id), sourceKey = "home:hero", onClick = onCardClick)
    ) {
        // Vivid full-bleed Album Art background (lightly toned for text clarity, NOT heavily blurred!)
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
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 1.03f
                        scaleY = 1.03f
                    }
            )
        }

        // Cinema legibility scrim letting the right/center cover art shine vibrantly
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xDA080A11),
                        0.55f to Color(0x9E080A11),
                        1.0f to Color(0x54080A11)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Album Cover surrounded by orbiting Glassmorphic Phaser Halo
                Box(
                    modifier = Modifier.size(84.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassmorphicPhaserHalo(
                        isPlaying = isPlaying,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.26f
                                scaleY = 1.26f
                            }
                    )
                    NeoAlbumArtwork(
                        artworkUri = track.artworkUri,
                        seed = "${track.album}-${track.artist}",
                        modifier = Modifier
                            .size(72.dp)
                            .border(1.2.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                        isCircular = true
                    )
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveEqualizerBars(
                            isPlaying = isPlaying,
                            color = if (isPlaying) neo.activeAccent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.8f),
                            barCount = 4,
                            barWidth = 2.2.dp,
                            modifier = Modifier.height(10.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                isCurrentTrack && isPlaying -> "LIVE NOW PLAYING"
                                isCurrentTrack -> "READY TO RESUME"
                                else -> "SPOTLIGHT · ${timeMixTitle.uppercase()}"
                            },
                            fontSize = readableSp(9.5f),
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.autoInk
                        )
                    }

                    Spacer(Modifier.height(7.dp))

                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.autoInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "${track.artist} · ${track.album}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.autoInk)
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFF0A0C12),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isCurrentTrack) {
                            IconButton(onClick = onToggleLike, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    imageVector = if (track.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = if (track.isFavourite) neo.palette.accent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.88f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        IconButton(onClick = onNext, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = "Next",
                                tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.90f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            if (isCurrentTrack) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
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
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = actionLabel,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun Modifier.homeSongActions(id: Long, ids: List<Long>, sourceKey: String, onClick: () -> Unit): Modifier =
    if (id > 0) songActions(id, ids.filter { it > 0 }, sourceKey = sourceKey, onClick = onClick) else clickable(onClick = onClick)
private fun Modifier.homeSongActions(id: Long, ids: () -> List<Long>, sourceKey: String, onClick: () -> Unit): Modifier =
    if (id > 0) songActions(id, { ids().filter { it > 0 } }, sourceKey = sourceKey, onClick = onClick) else clickable(onClick = onClick)
