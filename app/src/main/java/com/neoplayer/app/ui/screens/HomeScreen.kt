package com.neoplayer.app.ui.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.neoplayer.app.ui.components.NeoMixMediaCard
import com.neoplayer.app.ui.components.MediaCardCaption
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

private data class QuickAccessItem(
    val title: String,
    val subtitle: String,
    val artworkUri: String?,
    val isHeartTile: Boolean = false,
    val isLivePlaying: Boolean = false,
    val onClick: () -> Unit
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
    wideLayout: Boolean = false,
    onOpenDrawer: () -> Unit = {}, onNotifications: () -> Unit = {}, unreadNotifications: Int = 0,
    showEditorialHeader: Boolean = true,
    onSaveNeoMix: ((NeoGeneratedMix) -> Unit)? = null
) {
    val neo = LocalNeoTheme.current
    val newlyAdded = remember(tracks) { tracks.sortedByDescending { it.dateAdded }.take(12) }

    val timeMixTitle = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Morning Mix"
            in 12..16 -> "Afternoon Mix"
            in 17..20 -> "Evening Mix"
            else -> "Midnight Mix"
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
                        Box(modifier = Modifier.weight(1f).testTag("home_shortcut_${item.title}")
                            .clickable(onClick = item.onClick)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                                    if (item.isHeartTile) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(neo.activeAccent, neo.palette.secondary)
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
                                            cornerRadius = 12.dp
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
                                            fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = item.subtitle,
                                        fontSize = 12.sp, lineHeight = 15.6.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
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
            if (!wideLayout) return 152.dp
            val available = (maxWidth - 32.dp).coerceAtLeast(0.dp)
            val count = ((available.value + 14f) / (min.value * scale + 14f)).toInt().coerceIn(1, maxColumns)
            return ((available - 14.dp * (count - 1)) / count).coerceAtLeast(1.dp)
        }
        val trackCardWidth = cardWidth(158.dp, 140.dp, 5)
        val mixCardWidth = cardWidth(184.dp, 170.dp, 4)
        val artistCardWidth = cardWidth(114.dp, 112.dp, 6)
        val dockClearance = com.neoplayer.app.ui.theme.dockContentClearance(with(LocalDensity.current) { LocalBottomBarHeight.current.toDp() } + 24.dp)
        val feedState = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(state = feedState,
            modifier = Modifier
                .widthIn(max = if (wideLayout) 1800.dp else 980.dp)
                .fillMaxSize().testTag("home_feed"),
            // 206dp clears the floating dock; a short phone spends that on content instead.
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = dockClearance
            ),
            verticalArrangement = Arrangement.spacedBy(if (metrics.compactHeight) 16.dp else 22.dp)
        ) {
            if (showEditorialHeader) stickyHeader {
                EditorialHomeHeader(collapsed = feedState.firstVisibleItemIndex > 0 || feedState.firstVisibleItemScrollOffset > 24,
                    wide = wideLayout, playing = playbackState.isPlaying, onLive = onOpenNowPlaying,
                    onMenu = onOpenDrawer, onNotifications = onNotifications, unread = unreadNotifications)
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
                                tint = neo.activeAccent,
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
                if (!wideLayout) item { FeaturedNeoCarousel(madeForYouMixes, tracks, onPlayTracks, onSaveNeoMix) }
                item {
                    if (wideLayout && maxWidth >= 900.dp && LocalDensity.current.fontScale <= 1.3f && heroTrack != null) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("home_wide_hero_split"),
                            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(0.45f)) { liveHero() }
                            Box(Modifier.weight(0.55f)) { quickAccess() }
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (wideLayout && heroTrack != null) liveHero()
                        quickAccess()
                    }
                }

                // 3b. Spotify-Style "Made For You · By Neo" Mood & Situation Mixes
                if (madeForYouMixes.isNotEmpty()) {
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
                                NeoMixMediaCard(mix, Modifier.width(mixCardWidth).testTag("home_neo_mix_${mix.id}"),
                                    onSave = onSaveNeoMix?.let { save -> { save(mix) } }) {
                                    if (mix.tracks.isNotEmpty()) onPlayTracks(mix.tracks, 0)
                                }
                            }
                        }
                    }
                }

                // 4. Jump back in
                run {
                    val jumpList = recentTracks.ifEmpty { tracks.take(12) }
                    item {
                        SectionHeader(title = "Jump back in", actionLabel = "All Songs", onAction = onNavigateSongs)
                        Spacer(Modifier.height(14.dp))
                        PortraitMediaShelf(portrait = false, tag = "home_jump_grid") {
                            items(jumpList, key = { it.id }) { track ->
                                val isCurrent = activeTrack?.id == track.id
                                Column(
                                    modifier = Modifier
                                        .width(LocalEditorialCardWidth.current ?: trackCardWidth)
                                        .homeSongActions(track.id, { jumpList.map { it.id } }, sourceKey = "home:jump") { onPlayTracks(jumpList, jumpList.indexOf(track).coerceAtLeast(0)) }
                                ) {
                                    Box {
                                        NeoAlbumArtwork(
                                            artworkUri = track.artworkUri,
                                            seed = "${track.album}-${track.artist}",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                            cornerRadius = 12.dp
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
                                    MediaCardCaption(track.title, track.artist)
                                }
                            }
                        }
                    }
                }

                // 5. Albums featuring songs you like
                if (albums.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Albums featuring songs you like",
                            actionLabel = "All Albums",
                            onAction = onNavigateAlbums
                        )
                        Spacer(Modifier.height(14.dp))
                        PortraitMediaShelf(portrait = false, tag = "home_album_grid") {
                            items(albums.take(14), key = { "${it.title}-${it.artist}" }) { album ->
                                Column(
                                    modifier = Modifier
                                        .width(LocalEditorialCardWidth.current ?: trackCardWidth)
                                        .clickable { onOpenAlbum(album) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = album.artworkUri,
                                        seed = "${album.title}-${album.artist}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f),
                                        cornerRadius = 12.dp
                                    )
                                    MediaCardCaption(album.title, album.artist)
                                }
                            }
                        }
                    }
                }

                // 6. Made For You Smart Mixes
                run {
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
                                        .width(LocalEditorialCardWidth.current ?: trackCardWidth)
                                        .collectionActions(mixName, playList.map { it.id }) { onPlayTracks(playList, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = collageTracks.map { it.artworkUri },
                                        seed = mixName,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f),
                                        cornerRadius = 12.dp
                                    )
                                    val artistsLine = collageTracks.map { it.artist }.distinct().take(2).joinToString(", ")
                                    MediaCardCaption(mixName, if (artistsLine.isNotBlank()) "$artistsLine and more" else "Curated Studio Mix")
                                }
                            }
                        }
                    }
                }

                // 7. Recommended Artists
                if (artists.isNotEmpty()) {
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
                                    MediaCardCaption(artist.name, "Artist")
                                }
                            }
                        }
                    }
                }

                // 8. Rediscover Deep Cuts & Time Capsule
                if (tracks.size >= 4) {
                    item {
                        val deepCuts = remember(tracks) {
                            tracks.sortedBy { it.playCount }.take(20)
                        }
                        val olderGems = remember(tracks) {
                            tracks.sortedBy { it.dateAdded }.take(20)
                        }
                        SectionHeader(title = "Rediscover", actionLabel = "Playlists", onAction = onNavigatePlaylists)
                        Spacer(Modifier.height(14.dp))
                        PortraitMediaShelf(portrait = false, tag = "home_rediscover_grid") {
                            item(key = "rediscover_mix") {
                                Column(
                                    modifier = Modifier
                                        .width(LocalEditorialCardWidth.current ?: trackCardWidth)
                                        .collectionActions("Rediscover Mix", deepCuts.map { it.id }) { onPlayTracks(deepCuts, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = deepCuts.take(4).map { it.artworkUri },
                                        seed = "Rediscover Mix",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 12.dp
                                    )
                                    MediaCardCaption("Rediscover Mix", subtitle = deepCuts.map { it.artist }.distinct().take(2).joinToString(", ") + " and more")
                                }
                            }
                            item(key = "time_capsule") {
                                Column(
                                    modifier = Modifier
                                        .width(LocalEditorialCardWidth.current ?: trackCardWidth)
                                        .collectionActions("Your Time Capsule", olderGems.map { it.id }) { onPlayTracks(olderGems, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = olderGems.take(4).map { it.artworkUri },
                                        seed = "Your Time Capsule",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 12.dp
                                    )
                                    MediaCardCaption("Your Time Capsule", subtitle = olderGems.map { it.artist }.distinct().take(2).joinToString(", ") + " and more")
                                }
                            }
                            items(deepCuts.take(6), key = { "rediscover_${it.id}" }) { gem ->
                                Column(
                                    modifier = Modifier
                                        .width(LocalEditorialCardWidth.current ?: trackCardWidth)
                                        .homeSongActions(gem.id, { deepCuts.map { it.id } }, sourceKey = "home:rediscover") { onPlayTracks(deepCuts, deepCuts.indexOf(gem).coerceAtLeast(0)) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = gem.artworkUri,
                                        seed = "${gem.album}-${gem.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 12.dp
                                    )
                                    MediaCardCaption(gem.title, "Rediscover · ${gem.artist}")
                                }
                            }
                        }
                    }
                }

                // 9. Recently Added Carousel
                if (newlyAdded.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Recently Added", actionLabel = "See All", onAction = onNavigateRecent)
                        Spacer(Modifier.height(14.dp))
                        PortraitMediaShelf(portrait = false, tag = "home_recent_grid") {
                            items(newlyAdded, key = { "recent_${it.id}" }) { track ->
                                Column(
                                    modifier = Modifier
                                        .width(LocalEditorialCardWidth.current ?: trackCardWidth).testTag("home_recent_${track.id}")
                                        .homeSongActions(track.id, { newlyAdded.map { it.id } }, sourceKey = "home:recent") { onPlayTracks(newlyAdded, newlyAdded.indexOf(track).coerceAtLeast(0)) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = track.artworkUri,
                                        seed = "${track.album}-${track.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 12.dp
                                    )
                                    MediaCardCaption(track.title, "${track.artist} · ${com.neoplayer.app.ui.components.trackSourceBadge(track)}")
                                }
                            }
                        }
                    }
                }

                // 10. Listening Insights Card
                item {
                    val weeklyHistory = remember(history) {
                        val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
                        history.filter { it.playedAt >= cutoff }
                    }
                    val totalMin = remember(weeklyHistory) {
                        (weeklyHistory.sumOf { it.durationListenedMs } / 60_000L).toInt()
                    }
                    val topArtistName = remember(weeklyHistory) {
                        weeklyHistory.groupingBy { it.artistName }.eachCount().maxByOrNull { it.value }?.key ?: "—"
                    }
                    val topGenreName = remember(weeklyHistory) {
                        weeklyHistory.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key ?: "—"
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
                                    .background(neo.activeAccent.copy(alpha = 0.20f))
                                    .border(1.dp, neo.activeAccent.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.BarChart, null, tint = neo.activeAccent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Listening Stats & Weekly Report",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${weeklyHistory.size} ${if (weeklyHistory.size == 1) "play" else "plays"} this week · ${totalMin / 60}h ${totalMin % 60}m · Top: $topArtistName ($topGenreName)",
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
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
    var actionsOpen by remember { mutableStateOf(false) }
    val songActions = com.neoplayer.app.ui.components.LocalSongActions.current
    Column(Modifier.fillMaxWidth().padding(horizontal = if (compactWide) 0.dp else 16.dp)
        .combinedClickable(onClick = onCardClick, onLongClick = { actionsOpen = true }, onLongClickLabel = "Playback actions")
        .testTag("home_live_hero")) {
        Box {
            NeoAlbumArtwork(track.artworkUri, "${track.album}-${track.artist}",
                Modifier.fillMaxWidth().aspectRatio(0.75f).testTag("home_live_artwork"), cornerRadius = 12.dp)
            DropdownMenu(actionsOpen, { actionsOpen = false }) {
                DropdownMenuItem(text = { Text(if (isPlaying) "Pause" else "Play") },
                    onClick = { actionsOpen = false; onTogglePlayPause() })
                DropdownMenuItem(text = { Text("Like") }, onClick = { actionsOpen = false; onToggleLike() })
                DropdownMenuItem(text = { Text("Next") }, onClick = { actionsOpen = false; onNext() })
                DropdownMenuItem(text = { Text("Song actions") }, onClick = {
                    actionsOpen = false; songActions.browse(track.title, listOf(track.id))
                })
            }
        }
        MediaCardCaption(track.title, track.artist)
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
