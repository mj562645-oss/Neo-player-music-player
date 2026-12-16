package com.neoplayer.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.itemsIndexed
import com.neoplayer.app.ui.components.LocalWideLibrary
import com.neoplayer.app.ui.components.WideStreamingTrackRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.ArtistRadarEntity
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.ArtistDiscographyRelease
import com.neoplayer.app.data.media.ArtistProfileDetails
import com.neoplayer.app.data.media.DiscographyRemoteTrack
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.data.media.DownloadEntry
import com.neoplayer.app.data.media.DownloadManager
import com.neoplayer.app.data.media.DownloadStatus
import com.neoplayer.app.data.media.OnlineMusicRepository
import com.neoplayer.app.data.media.OnlineTrack
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.TrackListRow
import com.neoplayer.app.ui.components.rememberTrackLinkOpener
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.readableSp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionDetailScreen(
    title: String,
    subtitle: String,
    artworkUri: String?,
    isCircularArtwork: Boolean = false,
    allowRemoteArtistContent: Boolean = true,
    tracks: List<TrackEntity>,
    currentTrackId: Long?,
    isArtistFollowed: Boolean? = null,
    artistProfileDetails: ArtistProfileDetails? = null,
    isLoadingArtistProfile: Boolean = false,
    artistRadarReleases: List<ArtistRadarEntity> = emptyList(),
    selectedDiscographyRelease: ArtistDiscographyRelease? = null,
    discographyReleaseTracks: List<DiscographyRemoteTrack> = emptyList(),
    isLoadingDiscographyTracks: Boolean = false,
    isResolvingOnlineStream: Boolean = false,
    artistOnlineResults: List<OnlineTrack> = emptyList(),
    isSearchingArtistOnline: Boolean = false,
    activeDownloads: Map<String, DownloadEntry> = emptyMap(),
    resolvingVideoId: String? = null,
    streamingErrors: Map<String, String> = emptyMap(),
    playbackError: String? = null,
    onDismissPlaybackError: () -> Unit = {},
    onRetryPlayback: () -> Unit = {},
    playlist: PlaylistEntity? = null,
    onBack: () -> Unit,
    onPlayAll: (List<TrackEntity>, Int) -> Unit,
    onShuffleAll: (List<TrackEntity>) -> Unit,
    onToggleFollowArtist: (() -> Unit)? = null,
    onRefreshArtistProfile: (() -> Unit)? = null,
    onOpenAlbumFromDiscography: ((String, String) -> Unit)? = null,
    onOpenDiscographyRelease: ((ArtistDiscographyRelease) -> Unit)? = null,
    onCloseDiscographyRelease: () -> Unit = {},
    onPlayDiscographyTrack: (DiscographyRemoteTrack) -> Unit = {},
    onPlayEntireDiscographyRelease: (List<DiscographyRemoteTrack>) -> Unit = {},
    onDownloadDiscographyTrack: (DiscographyRemoteTrack) -> Unit = {},
    onDownloadEntireDiscographyRelease: (ArtistDiscographyRelease, List<DiscographyRemoteTrack>) -> Unit = { _, _ -> },
    onSearchArtistOnline: (String) -> Unit = {},
    onPlayOnlineItem: (OnlineTrack) -> Unit = {},
    onDownloadOnlineItem: (OnlineTrack) -> Unit = {},
    onRenamePlaylist: ((String, String?) -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: ((Long) -> Unit)? = null,
    onToggleFavourite: (Long, Boolean) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToPlaylist: (List<Long>) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onEnrichTrack: (TrackEntity) -> Unit,
    onDeleteTrack: (Long) -> Unit
) {
    val neo = LocalNeoTheme.current
    val wideLibrary = LocalWideLibrary.current
    val songHost = com.neoplayer.app.ui.components.LocalSongActions.current
    val actionTracks = remember(tracks, wideLibrary) { if (wideLibrary) tracks.filter { it.id > 0 } else tracks }
    androidx.compose.runtime.LaunchedEffect(actionTracks, title, playlist?.id) {
        songHost.refreshSource("detail:$title:${playlist?.id}", actionTracks.map { it.id })
    }
    var showRenameDialog by remember { mutableStateOf(false) }
    var discographyFilter by remember { mutableStateOf("All") }
    var artistYtQuery by remember(title) { mutableStateOf("") }

    val filteredDiscography: List<ArtistDiscographyRelease> = remember(artistProfileDetails, discographyFilter) {
        val all = artistProfileDetails?.releases.orEmpty()
        when (discographyFilter) {
            "Albums" -> all.filter {
                it.recordType.equals("Album", ignoreCase = true) ||
                    it.recordType.equals("Compilation", ignoreCase = true)
            }
            "Singles & EPs" -> all.filter {
                it.recordType.equals("Single", ignoreCase = true) ||
                    it.recordType.equals("EP", ignoreCase = true)
            }
            else -> all
        }
    }

    val resolvedHeroArtwork = artistProfileDetails?.portraitUri?.takeIf { it.isNotBlank() }
        ?: artworkUri
        ?: tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri

    val resolvedSubtitle = artistProfileDetails?.bioSummary?.takeIf { it.isNotBlank() }
        ?: "$subtitle · ${tracks.size} track(s)"

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && playlist != null && onRenamePlaylist != null) {
            onRenamePlaylist(playlist.name, uri.toString())
        }
    }

    @Composable fun detailTrack(idx: Int, track: TrackEntity) {
        if (wideLibrary && track.id < 0) WideStreamingTrackRow(track) { onPlayAll(tracks, idx) }
        else TrackListRow(
                                track = track,
                                indexNumber = idx + 1,
                                collectionTracks = actionTracks,
                                sourcePlaylistId = playlist?.id,
                                sourceKey = "detail:$title:${playlist?.id}",
                                isActive = track.id == currentTrackId,
                                onClick = { onPlayAll(tracks, idx) },
                                onToggleFavourite = { onToggleFavourite(track.id, track.isFavourite) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToPlaylist = { onAddToPlaylist(listOf(track.id)) },
                                onEditMetadata = { onEditMetadata(track) },
                                onEnrich = { onEnrichTrack(track) },
                                onDelete = {
                                    if (onRemoveFromPlaylist != null) onRemoveFromPlaylist(track.id)
                                    else onDeleteTrack(track.id)
                                }
                            )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = LocalScreenMetrics.current.gutter,
                end = LocalScreenMetrics.current.gutter,
                top = 6.dp,
                bottom = LocalScreenMetrics.current.bottomContentPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live playback / stream error, right where the user tapped.
            if (playbackError != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            playbackError,
                            style = MaterialTheme.typography.labelMedium,
                            color = neo.palette.accent,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRetryPlayback) { Text("Retry", fontSize = 11.5.sp) }
                        TextButton(onClick = onDismissPlaybackError) { Text("Dismiss", fontSize = 11.5.sp) }
                    }
                }
            }

            item {
                LiquidGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.5f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (allowRemoteArtistContent && isResolvingOnlineStream) {
                                CircularProgressIndicator(
                                    color = neo.activeAccent,
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                            if (allowRemoteArtistContent && onRefreshArtistProfile != null) {
                                IconButton(onClick = onRefreshArtistProfile) {
                                    if (isLoadingArtistProfile) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Filled.Refresh, contentDescription = "Sync Artist Portrait & Discography")
                                    }
                                }
                            }
                            if (playlist != null) {
                                IconButton(onClick = { showRenameDialog = true }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename Playlist")
                                }
                                if (onDeletePlaylist != null) {
                                    IconButton(onClick = onDeletePlaylist) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete Playlist", tint = neo.palette.accent)
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NeoAlbumArtwork(
                                artworkUri = resolvedHeroArtwork,
                                seed = "$title-$subtitle",
                                // On a short phone the hero art must yield to the title and actions.
                                modifier = Modifier.size(
                                    if (LocalScreenMetrics.current.compactWidth) 132.dp else 168.dp
                                ),
                                cornerRadius = 24.dp,
                                isCircular = isCircularArtwork
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = resolvedSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (playlist != null && playlist.description.isNotBlank()) {
                                Text(
                                    text = playlist.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = neo.activeAccent
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LiquidGlassButton(
                                    isPrimary = true,
                                    onClick = {
                                        if (tracks.isNotEmpty()) {
                                            onPlayAll(tracks, 0)
                                        } else if (artistOnlineResults.any { it.canPlay }) {
                                            onPlayOnlineItem(artistOnlineResults.first { it.canPlay })
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play All", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                LiquidGlassButton(
                                    onClick = { if (tracks.isNotEmpty()) onShuffleAll(tracks.shuffled()) }
                                ) {
                                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Shuffle", fontSize = 13.sp)
                                }
                                if (allowRemoteArtistContent && isArtistFollowed != null && onToggleFollowArtist != null) {
                                    LiquidGlassButton(
                                        isPrimary = isArtistFollowed,
                                        onClick = onToggleFollowArtist
                                    ) {
                                        Text(
                                            text = if (isArtistFollowed) "Alerts On" else "Follow Alerts",
                                            color = if (isArtistFollowed) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                if (playlist != null) {
                                    LiquidGlassButton(onClick = {
                                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }) {
                                        Text("Cover Art", fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Artist Release Radar Alerts Banner (with instant Play / Download via Discography opener)
            if (allowRemoteArtistContent && artistRadarReleases.isNotEmpty()) {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(20.dp),
                        highlightBorder = true,
                        modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.7f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Release Radar Alerts for $title",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = neo.activeAccent
                                )
                            }
                            artistRadarReleases.take(3).forEach { alert ->
                                val asRelease = ArtistDiscographyRelease(
                                    id = "radar_${alert.id}",
                                    title = alert.title,
                                    artistName = alert.artistName,
                                    releaseDate = alert.releaseDate,
                                    year = alert.releaseDate.take(4).toIntOrNull() ?: 2026,
                                    recordType = alert.releaseType,
                                    artworkUrl = alert.artworkUri,
                                    inLibrary = false,
                                    isRecentRelease = true
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenDiscographyRelease?.invoke(asRelease) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = alert.artworkUri,
                                        seed = "${alert.title}-${alert.artistName}",
                                        modifier = Modifier.size(42.dp),
                                        cornerRadius = 9.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = alert.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${alert.releaseType} · ${alert.releaseDate} · Tap to play or download",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Open & Play",
                                        tint = neo.activeAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Full Playable & Downloadable Artist Discography Section (Albums, EPs, Singles)
            if (allowRemoteArtistContent && isCircularArtwork && (isLoadingArtistProfile || !artistProfileDetails?.releases.isNullOrEmpty())) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Album,
                                        contentDescription = null,
                                        tint = neo.activeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = "Discography & Releases",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    text = "Tap any album, EP, or single to stream songs or download to Local Files",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isLoadingArtistProfile) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .liquidGlass(shape = RoundedCornerShape(50), elevated = true)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("All", "Albums", "Singles & EPs").forEach { filter ->
                                val selected = discographyFilter == filter
                                LiquidGlassChip(
                                    selected = selected,
                                    insideCapsuleTrack = true,
                                    onClick = { discographyFilter = filter }
                                ) {
                                    Text(
                                        text = filter,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(filteredDiscography, key = { it.id }) { release ->
                                LiquidGlassCard(
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(10.dp),
                                    onClick = {
                                        if (onOpenDiscographyRelease != null) {
                                            onOpenDiscographyRelease(release)
                                        } else if (release.inLibrary && onOpenAlbumFromDiscography != null) {
                                            onOpenAlbumFromDiscography(release.title, release.artistName)
                                        }
                                    },
                                    modifier = Modifier.width(156.dp)
                                ) {
                                    Column {
                                        Box {
                                            NeoAlbumArtwork(
                                                artworkUri = release.artworkUrl,
                                                seed = "${release.title}-${release.artistName}",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f),
                                                cornerRadius = 13.dp
                                            )
                                            val badgeText = when {
                                                release.inLibrary -> "IN LIBRARY"
                                                release.isRecentRelease -> "NEW"
                                                else -> "PLAY / DL"
                                            }
                                            Text(
                                                text = badgeText,
                                                fontSize = readableSp(9f),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(neo.activeAccent.copy(alpha = 0.90f))
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(7.dp)
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.68f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.38f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Filled.PlayArrow,
                                                    contentDescription = "Open Release",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = release.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val yearPart = if (release.year > 0) "${release.year} · " else ""
                                        Text(
                                            text = "$yearPart${release.recordType}",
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
                }
            }

            // Local-only library mode does not leak remote catalogue/search content.
            if (allowRemoteArtistContent && isCircularArtwork) {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.55f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.CloudDownload,
                                            contentDescription = null,
                                            tint = neo.activeAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            text = "Find $title in Licensed Catalogues",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Text(
                                        text = "Deezer previews stream in-app — nothing is saved to your phone",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSearchingArtistOnline) {
                                    CircularProgressIndicator(
                                        color = neo.activeAccent,
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .liquidGlass(shape = RoundedCornerShape(50), highlightBorder = true)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = neo.activeAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (artistYtQuery.isEmpty()) {
                                            Text(
                                                text = "Search $title tracks across licensed catalogues...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = artistYtQuery,
                                            onValueChange = { artistYtQuery = it },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(neo.activeAccent),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = {
                                                    val q = artistYtQuery.trim().ifBlank { "$title official audio" }
                                                    onSearchArtistOnline(
                                                        if (q.contains(title, true) || q.startsWith("http", true)) q else "$title $q"
                                                    )
                                                }
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (artistYtQuery.isNotEmpty()) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Clear",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { artistYtQuery = "" }
                                        )
                                    }
                                }

                                LiquidGlassButton(
                                    isPrimary = true,
                                    onClick = {
                                        val q = artistYtQuery.trim().ifBlank { "$title official audio" }
                                        onSearchArtistOnline(
                                            if (q.contains(title, true) || q.startsWith("http", true)) q else "$title $q"
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text("Search", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (artistOnlineResults.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    artistOnlineResults.take(10).forEach { onlineItem ->
                                        val downloadKey = DownloadManager.buildRequestKey(
                                            onlineItem.providerId,
                                            onlineItem.cacheKey.substringAfter(':', ""),
                                            onlineItem.title,
                                            onlineItem.artist
                                        )
                                        val dlState = activeDownloads[downloadKey]
                                        val alreadyLocal = tracks.any {
                                            it.title.equals(onlineItem.title, ignoreCase = true)
                                        }
                                        OnlineTrackActionRow(
                                            item = onlineItem,
                                            downloadState = dlState,
                                            alreadyInLocalLibrary = alreadyLocal,
                                            isResolvingStream = isResolvingOnlineStream &&
                                                (resolvingVideoId == null || resolvingVideoId == onlineItem.id),
                                            streamError = streamingErrors[onlineItem.id],
                                            onPlay = { onPlayOnlineItem(onlineItem) },
                                            onDownload = { onDownloadOnlineItem(onlineItem) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty() && wideLibrary) {
                item { Text("${tracks.size} tracks · ${com.neoplayer.app.ui.components.collectionSourceBadge(tracks)}",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                itemsIndexed(tracks, key = { _, track -> track.id }) { idx, track ->
                    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f), RoundedCornerShape(14.dp))) {
                        detailTrack(idx, track)
                    }
                }
            } else if (tracks.isNotEmpty()) {
                item {
                    if (isCircularArtwork) {
                        Text(
                            text = "In Your Local Files (${tracks.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(22.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        tracks.forEachIndexed { idx, track ->
                            detailTrack(idx, track)
                        }
                    }
                }
            }
        }
    }

    // Playable & Downloadable Artist Discography Release Modal Sheet
    if (allowRemoteArtistContent && selectedDiscographyRelease != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseDiscographyRelease,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LocalScreenMetrics.current.gutter)
                    .padding(bottom = LocalScreenMetrics.current.bottomContentPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NeoAlbumArtwork(
                        artworkUri = selectedDiscographyRelease.artworkUrl,
                        seed = "${selectedDiscographyRelease.title}-${selectedDiscographyRelease.artistName}",
                        modifier = Modifier.size(
                            if (LocalScreenMetrics.current.veryCompactWidth) 68.dp else 82.dp
                        ),
                        cornerRadius = 16.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedDiscographyRelease.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val yrLabel = if (selectedDiscographyRelease.year > 0) "${selectedDiscographyRelease.year} · " else ""
                        Text(
                            text = "${selectedDiscographyRelease.artistName} · $yrLabel${selectedDiscographyRelease.recordType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Stream without sign-in or download directly to Local Files",
                            style = MaterialTheme.typography.labelSmall,
                            color = neo.activeAccent
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassButton(
                        isPrimary = true,
                        onClick = { onPlayEntireDiscographyRelease(discographyReleaseTracks) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play Release", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    LiquidGlassButton(
                        onClick = {
                            onDownloadEntireDiscographyRelease(selectedDiscographyRelease, discographyReleaseTracks)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Download, null, tint = neo.activeAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download All", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (isLoadingDiscographyTracks) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = neo.activeAccent)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(discographyReleaseTracks, key = { it.id }) { rTrack ->
                            val discDownloadKey = DownloadManager.buildRequestKey(
                                "disc",
                                rTrack.id,
                                rTrack.title,
                                rTrack.artistName
                            )
                            val dlState = activeDownloads[discDownloadKey]
                            val isSavedLocally = rTrack.localTrack != null || dlState?.status == DownloadStatus.COMPLETED
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlass(shape = RoundedCornerShape(14.dp))
                                    .clickable { onPlayDiscographyTrack(rTrack) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${rTrack.trackNumber}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rTrack.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = when {
                                        dlState != null && dlState.status.isActive ->
                                            "${dlState.statusMessage} (${dlState.progressPercent}%)"
                                        dlState?.status == DownloadStatus.FAILED ->
                                            "Retry · ${dlState.statusMessage}"
                                        isSavedLocally -> "Saved in Local Files"
                                        rTrack.durationMs > 0L -> LrcParser.formatTimestamp(rTrack.durationMs)
                                        else -> "Tap to play · licensed catalogue"
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isSavedLocally -> Color(0xFF30D158)
                                            dlState?.status == DownloadStatus.FAILED -> neo.palette.accent
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                IconButton(
                                    onClick = { onPlayDiscographyTrack(rTrack) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Play Song",
                                        tint = neo.activeAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                when {
                                    dlState != null && dlState.status.isActive -> {
                                        Box(
                                            modifier = Modifier.size(34.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                progress = { (dlState.progressPercent / 100f).coerceIn(0.05f, 1f) },
                                                color = neo.activeAccent,
                                                strokeWidth = 2.5.dp,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    isSavedLocally -> {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "In Local Files",
                                            tint = Color(0xFF30D158),
                                            modifier = Modifier
                                                .padding(horizontal = 6.dp)
                                                .size(20.dp)
                                        )
                                    }
                                    else -> {
                                        IconButton(
                                            onClick = { onDownloadDiscographyTrack(rTrack) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Download,
                                                contentDescription = "Download to Local Files",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog && playlist != null && onRenamePlaylist != null) {
        var newName by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Playlist Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                LiquidGlassButton(isPrimary = true, onClick = {
                    onRenamePlaylist(newName, playlist.artworkUri)
                    showRenameDialog = false
                }) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun OnlineTrackActionRow(
    item: OnlineTrack,
    downloadState: DownloadEntry?,
    alreadyInLocalLibrary: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    isResolvingStream: Boolean = false,
    streamError: String? = null
) {
    val neo = LocalNeoTheme.current
    val isDone = alreadyInLocalLibrary || downloadState?.status == DownloadStatus.COMPLETED
    val activeStatus = downloadState?.status
    val isDownloading = activeStatus != null && activeStatus.isActive
    val downloadFailed = activeStatus == DownloadStatus.FAILED && !isDone
    val playable = item.canPlay || alreadyInLocalLibrary
    val deezerUrl = remember(item.id, item.permalink, item.cacheKey) {
        OnlineMusicRepository.deezerPageUrl(item)
    }
    val opener = rememberTrackLinkOpener()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(15.dp))
            .clickable(enabled = playable, onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NeoAlbumArtwork(
            artworkUri = item.artworkUrl,
            seed = "${item.title}-${item.artist}",
            modifier = Modifier.size(46.dp),
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val detail = when {
                isResolvingStream -> "Preparing audio..."
                streamError != null && !isDone -> "$streamError · tap to retry"
                isDownloading -> "${downloadState?.statusMessage.orEmpty()} (${downloadState?.progressPercent ?: 0}%)"
                downloadFailed -> "Download failed · ${downloadState?.errorMessage.orEmpty().ifBlank { downloadState.statusMessage }}"
                isDone -> "${item.artist} · Saved in Local Files"
                else -> buildString {
                    append(item.artist)
                    if (item.durationMs > 0L) append(" · ${OnlineMusicRepository.formatDuration(item.durationMs)}")
                    append(" · ${item.displaySource}")
                    if (deezerUrl.isNotBlank() && !isDone) append(" · full song on Deezer ↗")
                }
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    isResolvingStream -> neo.activeAccent
                    streamError != null && !isDone -> neo.palette.accent
                    isDone -> Color(0xFF30D158)
                    downloadFailed -> neo.palette.accent
                    !playable -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!playable && item.licenseLabel.isNotBlank()) {
                Text(
                    text = item.licenseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isResolvingStream) {
            Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = neo.activeAccent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(19.dp)
                )
            }
        } else if (playable) {
            IconButton(onClick = onPlay, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = if (item.isPreview) "Play 30s preview" else "Play",
                    tint = neo.activeAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            // Discovery-only row: nothing to play, so no button that would do nothing.
            Icon(
                Icons.Filled.Search,
                contentDescription = "Catalogue only",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(16.dp)
            )
        }

        when {
            isDownloading -> {
                Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { ((downloadState?.progressPercent ?: 5) / 100f).coerceIn(0.05f, 1f) },
                        color = neo.activeAccent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            isDone -> {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Saved to Local Files",
                    tint = Color(0xFF30D158),
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(20.dp)
                )
            }
            item.canDownload -> {
                IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = "Download to Music/NeoPlayer",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            deezerUrl.isNotBlank() -> {
                // The licence forbids saving Deezer audio, so the row offers the licensed route
                // to the whole song: the track page in the Deezer app or deezer.com.
                IconButton(onClick = { opener.open(deezerUrl) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.OpenInNew,
                        contentDescription = "Open the full track in Deezer",
                        tint = neo.activeAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            else -> {
                // Nothing to play or open: say so rather than offer a button that would be refused.
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = "Not downloadable",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(15.dp)
                )
            }
        }
    }
}
