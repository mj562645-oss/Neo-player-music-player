package com.neoplayer.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.playback.SleepTimerOption
import com.neoplayer.app.ui.components.FluidTrackSlider
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.NeoFluidSwitch
import com.neoplayer.app.ui.components.NeoStudioIcons
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.tabularNumericStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import com.neoplayer.app.ui.theme.autoInk

@Composable
fun TrackOptionsModal(
    playbackState: PlaybackUiState,
    playlists: List<PlaylistEntity>,
    isArtistFollowed: Boolean,
    crossfadeSeconds: Int,
    nowPlayingArtBackground: Boolean,
    artworkMode: ArtworkMode,
    onDismiss: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleFollowArtist: () -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onFetchLyrics: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSetCrossfadeSeconds: (Int) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onAddTrackToPlaylist: (Long, Long) -> Unit,
    onCreatePlaylistForTrack: (Long) -> Unit,
    onSetNowPlayingArtBg: (Boolean) -> Unit,
    onToggleArtworkMode: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onAutoFixTags: (TrackEntity) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onSetScrubberStyle: (com.neoplayer.app.ui.theme.ScrubberStyle) -> Unit = {}
) {
    val neo = LocalNeoTheme.current
    val context = LocalContext.current
    val track = playbackState.currentTrack
    val speeds = listOf(0.75f, 1.0f, 1.15f, 1.25f, 1.5f, 2.0f)

    val codec = remember(track?.mimeType) {
        val m = track?.mimeType.orEmpty()
        when {
            m.contains("flac", true) -> "FLAC"
            m.contains("mp4", true) || m.contains("m4a", true) -> "M4A"
            m.contains("wav", true) -> "WAV"
            m.contains("ogg", true) -> "OGG"
            else -> "MP3"
        }
    }

    val repeatLabel = when (playbackState.repeatMode) {
        1 -> "Repeat: All"
        2 -> "Repeat: One"
        else -> "Repeat: Off"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 470.dp)
                    .fillMaxWidth()
                    .heightIn(max = 760.dp)
                    .liquidGlass(shape = RoundedCornerShape(26.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Track & Playback Options",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Track Summary Glass Card
                    if (track != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                .padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeoAlbumArtwork(
                                artworkUri = track.artworkUri,
                                seed = "${track.album}-${track.artist}",
                                modifier = Modifier.size(48.dp),
                                cornerRadius = 11.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist} · ${track.album}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "$codec  ·  ${LrcParser.formatTimestamp(track.durationMs)}" +
                                        if (track.moodTag.isNotBlank()) "  ·  ${track.moodTag}" else "",
                                    style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val prevFile = track.originalFileName
                                    .ifBlank { track.currentFileName }
                                    .ifBlank { track.filePath.replace('\\', '/').substringAfterLast('/') }
                                if (prevFile.isNotBlank()) {
                                    Text(
                                        text = if (track.currentFileName.isNotBlank() && track.currentFileName != prevFile) {
                                            "Prev file: $prevFile  →  ${track.currentFileName}"
                                        } else {
                                            "File: $prevFile"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = neo.activeAccent.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 2-Column Quick Actions Grid
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OptionActionTile(
                                icon = Icons.Filled.Shuffle,
                                label = if (playbackState.shuffleEnabled) "Shuffle: On" else "Shuffle: Off",
                                highlighted = playbackState.shuffleEnabled,
                                onClick = onToggleShuffle,
                                modifier = Modifier.weight(1f)
                            )
                            OptionActionTile(
                                icon = if (playbackState.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                label = repeatLabel,
                                highlighted = playbackState.repeatMode > 0,
                                onClick = onCycleRepeat,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OptionActionTile(
                                icon = if (track?.isFavourite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                label = if (track?.isFavourite == true) "Liked Song" else "Like Song",
                                highlighted = track?.isFavourite == true,
                                onClick = onToggleLike,
                                modifier = Modifier.weight(1f)
                            )
                            OptionActionTile(
                                icon = NeoStudioIcons.UserPlus,
                                label = if (isArtistFollowed) "Following Artist" else "Follow Artist",
                                highlighted = isArtistFollowed,
                                onClick = onToggleFollowArtist,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (track != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OptionActionTile(
                                    icon = Icons.Outlined.QueuePlayNext,
                                    label = "Play Next",
                                    onClick = { onPlayNext(track); onDismiss() },
                                    modifier = Modifier.weight(1f)
                                )
                                OptionActionTile(
                                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                                    label = "Add to Queue",
                                    onClick = { onAddToQueue(track); onDismiss() },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OptionActionTile(
                                icon = Icons.Filled.CloudDownload,
                                label = "Fetch Lyrics",
                                onClick = { onFetchLyrics(); onDismiss() },
                                modifier = Modifier.weight(1f)
                            )
                            OptionActionTile(
                                icon = NeoStudioIcons.ShareNodes,
                                label = "Share / Copy",
                                onClick = {
                                    if (track != null) {
                                        val shareText = "${track.title} — ${track.artist} (${track.album})"
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(send, "Share Track"))
                                        }
                                    }
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    com.neoplayer.app.ui.components.ScrubberStyleSetting(neo.scrubberStyle, onSetScrubberStyle)

                    // Playback Speed
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Speed,
                                    null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Playback Speed",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val speedDisplay = if (playbackState.playbackSpeed == 1.0f) "1x" else "${playbackState.playbackSpeed}x"
                            Text(speedDisplay, style = tabularNumericStyle(11.5f, MaterialTheme.colorScheme.onSurfaceVariant))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            speeds.forEach { spd ->
                                val selected = abs(playbackState.playbackSpeed - spd) < 0.02f
                                val lbl = if (spd == 1.0f) "1x" else if (spd == 2.0f) "2x" else "${spd}x"
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) neo.activeAccent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.05f))
                                        .border(
                                            1.dp,
                                            if (selected) neo.activeAccent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.10f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onSelectSpeed(spd) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lbl,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // Crossfade Slider
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Overlaps local songs on automatic transitions. Off for streams and end-of-track sleep.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    NeoStudioIcons.Waveform,
                                    null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Crossfade",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (crossfadeSeconds <= 0) "Off" else "${crossfadeSeconds}s",
                                style = tabularNumericStyle(
                                    11.5f,
                                    if (crossfadeSeconds > 0) neo.activeAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Off", style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant))
                            Spacer(Modifier.width(10.dp))
                            FluidTrackSlider(
                                value = crossfadeSeconds.toFloat(),
                                valueRange = 0f..12f,
                                onValueChange = { onSetCrossfadeSeconds(it.roundToInt()) },
                                activeTrackColor = MaterialTheme.colorScheme.autoInk,
                                inactiveTrackColor = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.18f),
                                thumbColor = MaterialTheme.colorScheme.autoInk,
                                trackHeight = 4.dp,
                                thumbRadius = 6.dp,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("12s", style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                    }

                    // Sleep Timer 3x2 Grid
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Bedtime,
                                    null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Sleep Timer",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (playbackState.sleepRemainingSeconds > 0) {
                                Text(
                                    text = "%d:%02d left".format(
                                        playbackState.sleepRemainingSeconds / 60,
                                        playbackState.sleepRemainingSeconds % 60
                                    ),
                                    style = tabularNumericStyle(11.5f, neo.activeAccent)
                                )
                            }
                        }

                        SleepTimerOption.entries.chunked(3).forEach { rowOpts ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowOpts.forEach { opt ->
                                    val selected = playbackState.sleepTimerOption == opt
                                    val bg = when {
                                        selected && opt == SleepTimerOption.OFF -> MaterialTheme.colorScheme.autoInk
                                        selected -> neo.activeAccent
                                        else -> MaterialTheme.colorScheme.autoInk.copy(alpha = 0.05f)
                                    }
                                    val fg = when {
                                        selected && opt == SleepTimerOption.OFF -> Color(0xFF0C0E14)
                                        selected -> MaterialTheme.colorScheme.autoInk
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(bg)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(11.dp))
                                            .clickable { onSelectSleepTimer(opt) }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = opt.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = fg,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Add to Playlist 2-Column Grid
                    if (track != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                text = "Add to Playlist",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val shownPlaylists = playlists.take(5)
                            val tiles = shownPlaylists.map { pl ->
                                Triple(pl.name, false) {
                                    onAddTrackToPlaylist(pl.id, track.id)
                                    onDismiss()
                                }
                            } + Triple("New Playlist", true) {
                                onDismiss()
                                onCreatePlaylistForTrack(track.id)
                            }

                            tiles.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { (label, isCreate, action) ->
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                                .clickable(onClick = action)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = if (isCreate) neo.activeAccent else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = if (isCreate) Icons.Filled.Add else Icons.AutoMirrored.Filled.PlaylistAdd,
                                                contentDescription = null,
                                                tint = if (isCreate) neo.activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Album Art Background Toggle Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = null,
                            tint = neo.activeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Album Art Background",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Harmonized to Dark mode & Neo Player palette",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        NeoFluidSwitch(
                            checked = nowPlayingArtBackground,
                            onCheckedChange = onSetNowPlayingArtBg
                        )
                    }

                    // Secondary Studio Utilities Row (Vinyl Mode + Audio Output)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OptionActionTile(
                            icon = Icons.Filled.Album,
                            label = if (artworkMode == ArtworkMode.ALBUM_COVER) "Spinning Vinyl" else "Album Cover",
                            onClick = { onToggleArtworkMode(); onDismiss() },
                            modifier = Modifier.weight(1f)
                        )
                        OptionActionTile(
                            icon = Icons.Filled.Cast,
                            label = "Output Route",
                            onClick = { onDismiss(); onOpenAudioOutput() },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Auto-Fix Tags & Edit Track Info
                    if (track != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OptionActionTile(
                                icon = Icons.Filled.AutoFixHigh,
                                label = "Auto-Fix Tags & Cover",
                                highlighted = true,
                                onClick = {
                                    onDismiss()
                                    onAutoFixTags(track)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            OptionActionTile(
                                icon = Icons.Filled.Edit,
                                label = "Edit Track Info",
                                onClick = {
                                    onDismiss()
                                    onEditTrackInfo(track)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val neo = LocalNeoTheme.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (highlighted) neo.activeAccent.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.05f)
            )
            .border(
                1.dp,
                if (highlighted) neo.activeAccent.copy(alpha = 0.36f)
                else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.10f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) neo.activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = if (highlighted) neo.activeAccent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start
        )
    }
}
