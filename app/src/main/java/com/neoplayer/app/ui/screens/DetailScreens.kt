package com.neoplayer.app.ui.screens

import com.neoplayer.app.ui.theme.BrowseBottomSheet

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
    onFixCollection: (suspend (List<Long>, (Int, Int) -> Unit) -> String)? = null,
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
    onDeleteTrack: (Long) -> Unit,
    onAppendTracks: ((List<TrackEntity>) -> Unit)? = null,
    onDeleteCollectionTracks: ((List<Long>) -> Unit)? = null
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
                                indexNumber = if (isCircularArtwork) null else idx + 1,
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

    AdaptiveCollectionContent(
        title, subtitle, resolvedHeroArtwork, isCircularArtwork, artistProfileDetails, tracks, isArtistFollowed,
        onBack, { onPlayAll(tracks, 0) }, { onShuffleAll(tracks.shuffled()) }, onToggleFollowArtist,
        if (allowRemoteArtistContent) onRefreshArtistProfile else null, onAddToPlaylist,
        onRelease = { release ->
            if (release.id.startsWith("local:")) onOpenAlbumFromDiscography?.invoke(release.title, release.artistName)
            else onOpenDiscographyRelease?.invoke(release)
        },
        onRename = if (onRenamePlaylist != null) ({ showRenameDialog = true }) else null,
        onDelete = onDeletePlaylist ?: onDeleteCollectionTracks?.let { remove -> { remove(tracks.map { it.id }) } },
        onCover = if (playlist != null) ({ coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) else null,
        onSearch = if (isCircularArtwork && allowRemoteArtistContent) ({ onSearchArtistOnline(title) }) else null,
        onFavourite = { val target=!tracks.all { it.isFavourite }; tracks.filter { it.id>0 && it.isFavourite!=target }.forEach { onToggleFavourite(it.id,it.isFavourite) } },
        onNext = { tracks.asReversed().forEach(onPlayNext) },
        onAppend = onAppendTracks?.let { append -> { append(tracks) } },
        onEdit = tracks.singleOrNull()?.let { song -> { onEditMetadata(song) } },
        onFix = onFixCollection,
        extra = {
            if (playbackError != null) {
                Text(playbackError, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetryPlayback) { Text("Retry") }
            }
            if (isSearchingArtistOnline) CircularProgressIndicator(Modifier.padding(16.dp))
            artistOnlineResults.forEach { onlineItem ->
                OnlineTrackActionRow(item = onlineItem, downloadState = activeDownloads[onlineItem.id],
                    alreadyInLocalLibrary = false, isResolvingStream = isResolvingOnlineStream && resolvingVideoId == onlineItem.id,
                    streamError = streamingErrors[onlineItem.id], onPlay = { onPlayOnlineItem(onlineItem) },
                    onDownload = { onDownloadOnlineItem(onlineItem) })
            }
        }, row = { idx, track -> detailTrack(idx, track) }
    )

    // Playable & Downloadable Artist Discography Release Modal Sheet
    if (allowRemoteArtistContent && selectedDiscographyRelease != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        BrowseBottomSheet(
            onDismissRequest = onCloseDiscographyRelease,
            sheetState = sheetState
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
                                            dlState?.status == DownloadStatus.FAILED -> neo.activeAccent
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
        com.neoplayer.app.ui.components.NativeAlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Playlist") },
            text = {
                com.neoplayer.app.ui.components.NativeTextField(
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
                    streamError != null && !isDone -> neo.activeAccent
                    isDone -> Color(0xFF30D158)
                    downloadFailed -> neo.activeAccent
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
