package com.neoplayer.app.ui.screens

import com.neoplayer.app.ui.theme.BrowseBottomSheet

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.EnrichmentDiff
import com.neoplayer.app.data.media.NeoSonicCurator
import com.neoplayer.app.data.media.SongDescription
import com.neoplayer.app.data.media.SongMatchCandidate
import com.neoplayer.app.data.media.TagEditRequest
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.NeoFluidSwitch
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import java.util.Locale
import com.neoplayer.app.ui.theme.autoInk

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMetadataSheet(
    track: TrackEntity,
    isEnriching: Boolean,
    enrichmentDiff: EnrichmentDiff?,
    canUndo: Boolean,
    candidateMatches: List<SongMatchCandidate> = emptyList(),
    isSearchingCandidates: Boolean = false,
    candidateSearchNotice: String? = null,
    songDescription: SongDescription = SongDescription(),
    existingLyrics: LyricsEntity? = null,
    initialTabIndex: Int = 0,
    onDismiss: () -> Unit,
    onSave: (TagEditRequest) -> Unit,
    onRequestEnrich: (TrackEntity) -> Unit,
    onApplyEnrichDiff: (EnrichmentDiff) -> Unit,
    onDismissDiff: () -> Unit,
    onUndo: (Long) -> Unit,
    onSearchCandidates: (TrackEntity, String?) -> Unit = { _, _ -> },
    onDescribeTrack: (TrackEntity) -> Unit = {},
    onApplyCandidateFix: (TrackEntity, SongMatchCandidate) -> Unit = { _, _ -> },
    onFetchLyricsOnline: (TrackEntity) -> Unit = {}
) {
    val neo = LocalNeoTheme.current
    // Full height, not half: a form you cannot reach the bottom of is the same as a form
    // with missing fields.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.94f).dp

    // 0 = Online Song Matcher (20+ options + search), 1 = Manual Tags, Lyrics & File Rename
    var activeTab by remember(track.id, initialTabIndex) { mutableIntStateOf(initialTabIndex) }

    var title by remember(track.id, track.title) { mutableStateOf(track.title) }
    var artist by remember(track.id, track.artist) { mutableStateOf(track.artist) }
    var album by remember(track.id, track.album) { mutableStateOf(track.album) }
    var albumArtist by remember(track.id, track.albumArtist) { mutableStateOf(track.albumArtist) }
    var genre by remember(track.id, track.genre) { mutableStateOf(track.genre) }
    var year by remember(track.id, track.year) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }
    var trackNum by remember(track.id, track.trackNumber) {
        mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "")
    }
    var moodTag by remember(track.id, track.moodTag) { mutableStateOf(track.moodTag) }
    var situationTag by remember(track.id, track.situationTag) { mutableStateOf(track.situationTag) }
    var artworkUri by remember(track.id, track.artworkUri) { mutableStateOf(track.artworkUri) }
    var renameFileOnSave by remember(track.id) { mutableStateOf(true) }

    val initialLyricsText = remember(track.id, existingLyrics?.syncedLrc, existingLyrics?.plainLyrics) {
        existingLyrics?.syncedLrc?.takeIf { it.isNotBlank() }
            ?: existingLyrics?.plainLyrics.orEmpty()
    }
    var editableLyrics by remember(track.id, initialLyricsText) { mutableStateOf(initialLyricsText) }

    val defaultQuery = remember(track.id) {
        val cleanArtist = track.artist.takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
        val cleanTitle = if (track.title.startsWith("Unknown", ignoreCase = true)) {
            track.originalFileName.ifBlank { track.currentFileName }.substringBeforeLast('.')
        } else track.title
        "$cleanArtist $cleanTitle".trim()
    }
    var manualSearchQuery by remember(track.id) { mutableStateOf(defaultQuery) }

    // Describe the file straight away, then auto-load all candidate matches when the Matcher tab
    // opens. The description is seeded locally so the line is never blank while Apple answers.
    LaunchedEffect(track.id) {
        onDescribeTrack(track)
    }
    LaunchedEffect(track.id, activeTab) {
        if (activeTab == 0 && candidateMatches.isEmpty() && !isSearchingCandidates) {
            onSearchCandidates(track, null)
        }
    }

    val fileExtension = remember(track.currentFileName, track.filePath, track.mimeType) {
        track.currentFileName.substringAfterLast('.', "")
            .ifBlank { track.filePath.substringAfterLast('.', "") }
            .ifBlank {
                when {
                    track.mimeType.contains("flac", true) -> "flac"
                    track.mimeType.contains("m4a", true) || track.mimeType.contains("mp4", true) -> "m4a"
                    track.mimeType.contains("wav", true) -> "wav"
                    track.mimeType.contains("ogg", true) -> "ogg"
                    else -> "mp3"
                }
            }
    }
    val currentDisplayFileName = remember(track.currentFileName, track.filePath, track.title, fileExtension) {
        track.currentFileName
            .ifBlank { track.filePath.replace('\\', '/').substringAfterLast('/') }
            .ifBlank { "${track.title}.$fileExtension" }
    }
    val previousOriginalFileName = remember(track.originalFileName, currentDisplayFileName) {
        track.originalFileName.ifBlank { currentDisplayFileName }
    }
    val previewTargetFileName = remember(artist, title, fileExtension) {
        NeoSonicCurator.sanitizeAudioFileName(artist, title, fileExtension)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            artworkUri = uri.toString()
        }
    }

    BrowseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 700.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.91f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = LocalScreenMetrics.current.gutter, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Header + Undo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Neo Song Fixer & Tag Studio",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Embeds ID3/FLAC/M4A tags, cover art, lyrics & renames file",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (canUndo) {
                        LiquidGlassButton(onClick = { onUndo(track.id) }) {
                            Icon(Icons.Filled.Undo, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Undo", fontSize = 12.sp)
                        }
                    }
                }

                // "This song is…" — the plain-language identity of the file, filled from Deezer.
                val describeLine = songDescription.describe()
                if (describeLine.isNotBlank()) {
                    LiquidGlassCard(shape = RoundedCornerShape(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = neo.activeAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "THIS SONG IS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp
                                    ),
                                    color = neo.activeAccent
                                )
                                Text(
                                    text = describeLine,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // File Identity Card: Previous File Name + Current/Target File Name!
                LiquidGlassCard(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.45f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = neo.activeAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "FILE IDENTITY & AUTO-RENAME",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp
                                ),
                                color = neo.activeAccent
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "Previous file name:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = previousOriginalFileName,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "Current file name:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = currentDisplayFileName,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = if (currentDisplayFileName != previousOriginalFileName) neo.palette.secondary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (renameFileOnSave && previewTargetFileName != currentDisplayFileName) {
                            Text(
                                text = "Will rename on save -> $previewTargetFileName",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = neo.activeAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Segmented Liquid Glass Mode Capsule: [Online Song Matcher (20+ Options)] | [Manual Tags & Lyrics]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(50), elevated = true)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LiquidGlassChip(
                        selected = activeTab == 0,
                        insideCapsuleTrack = true,
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = 0 }
                    ) {
                        Icon(
                            Icons.Filled.AutoFixHigh,
                            null,
                            tint = if (activeTab == 0) MaterialTheme.colorScheme.autoInk else neo.activeAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (candidateMatches.isNotEmpty()) {
                                "Match Online (${candidateMatches.size})"
                            } else {
                                "Find All Matches"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeTab == 0) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LiquidGlassChip(
                        selected = activeTab == 1,
                        insideCapsuleTrack = true,
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = 1 }
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            null,
                            tint = if (activeTab == 1) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Edit Tags & Lyrics",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeTab == 1) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (activeTab == 0) {
                    // ---- TAB 0: MULTI-OPTION INTERACTIVE SONG MATCHER (20+ CANDIDATES + MANUAL SEARCH) ----
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualSearchQuery,
                            onValueChange = { manualSearchQuery = it },
                            label = { Text("Search any song, artist, remix or album") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { onSearchCandidates(track, manualSearchQuery) }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        LiquidGlassButton(
                            isPrimary = true,
                            onClick = { onSearchCandidates(track, manualSearchQuery) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            if (isSearchingCandidates || isEnriching) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Search, contentDescription = "Search Matches", tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text("Search", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        text = when {
                            isSearchingCandidates ->
                                "Searching Apple Music, then Deezer, for every matching edition..."
                            candidateSearchNotice != null -> candidateSearchNotice
                            candidateMatches.isNotEmpty() ->
                                "${candidateMatches.size} candidate songs found — pick the exact match to embed tags, cover art, synced lyrics & rename the file:"
                            else -> "Type the song or artist name above and tap Search to browse all matches."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (enrichmentDiff != null && enrichmentDiff.trackId == track.id && candidateMatches.isEmpty()) {
                        LiquidGlassCard(highlightBorder = true) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Quick Suggested Fix (${enrichmentDiff.sourceLabel})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = neo.activeAccent
                                )
                                // Be honest about how sure the match is. An unverified hit keeps
                                // this file's title and only offers artwork/lyrics.
                                Text(
                                    text = if (enrichmentDiff.titleVerified) {
                                        "Match confidence ${enrichmentDiff.matchScore}% · title verified"
                                    } else {
                                        "Title not verified · only artwork & lyrics will be suggested, " +
                                            "your title, artist and album stay as they are"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (enrichmentDiff.titleVerified) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        neo.activeAccent
                                    }
                                )
                                DiffRow("Title", track.title, enrichmentDiff.suggestedTitle)
                                DiffRow("Artist", track.artist, enrichmentDiff.suggestedArtist)
                                DiffRow("Album", track.album, enrichmentDiff.suggestedAlbum)
                                if (enrichmentDiff.suggestedGenre.isNotBlank()) {
                                    DiffRow("Genre", track.genre, enrichmentDiff.suggestedGenre)
                                }
                                if (enrichmentDiff.reasoning.isNotEmpty()) {
                                    Text(
                                        enrichmentDiff.reasoning.joinToString(" "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (enrichmentDiff.duplicateWarning.isNotBlank()) {
                                    Text(
                                        "Duplicate warning: ${enrichmentDiff.duplicateWarning}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = neo.activeAccent
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = onDismissDiff) { Text("Discard") }
                                    Spacer(Modifier.width(8.dp))
                                    LiquidGlassButton(isPrimary = true, onClick = { onApplyEnrichDiff(enrichmentDiff) }) {
                                        Text("Fix File & Embed Lyrics", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (candidateMatches.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 260.dp, max = 430.dp)
                                .liquidGlass(shape = RoundedCornerShape(20.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(candidateMatches, key = { it.id }) { cand ->
                                val durText = if (cand.durationMs > 0L) {
                                    val totalSec = (cand.durationMs / 1000L).toInt()
                                    String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
                                } else ""
                                val isCloseLength = cand.durationDeltaSec <= 5

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(15.dp))
                                        .background(
                                            if (isCloseLength) neo.activeAccent.copy(alpha = 0.11f)
                                            else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.04f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isCloseLength) neo.activeAccent.copy(alpha = 0.42f)
                                            else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.09f),
                                            shape = RoundedCornerShape(15.dp)
                                        )
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = cand.artworkUrl,
                                        seed = "${cand.album}-${cand.artist}",
                                        modifier = Modifier.size(54.dp),
                                        cornerRadius = 12.dp
                                    )
                                    Spacer(Modifier.width(11.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cand.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${cand.artist} · ${cand.album}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val metaBits = buildList {
                                            add(cand.provider)
                                            if (cand.year > 0) add(cand.year.toString())
                                            if (cand.genre.isNotBlank()) add(cand.genre)
                                            if (durText.isNotBlank()) add(durText)
                                            if (isCloseLength) add("Exact length")
                                        }.joinToString(" · ")
                                        Text(
                                            text = metaBits,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isCloseLength) neo.activeAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    LiquidGlassButton(
                                        isPrimary = true,
                                        onClick = {
                                            if (!isEnriching) {
                                                onApplyCandidateFix(track, cand)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Fix File", color = MaterialTheme.colorScheme.autoInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // ---- TAB 1: MANUAL TAGS, EMBEDDED LYRICS & FILE RENAME ----
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NeoAlbumArtwork(
                            artworkUri = artworkUri,
                            seed = "$album-$artist",
                            modifier = Modifier.size(84.dp),
                            cornerRadius = 16.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LiquidGlassButton(onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) {
                                    Icon(Icons.Filled.Image, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Pick Cover", fontSize = 12.sp)
                                }
                                LiquidGlassButton(onClick = { onFetchLyricsOnline(track) }) {
                                    Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Fetch Lyrics", fontSize = 12.sp)
                                }
                            }
                            Text(
                                text = "Writes ID3/FLAC/M4A tags, front cover & LYRICS into the file",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rename audio file when saving tags",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Target: $previewTargetFileName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        NeoFluidSwitch(
                            checked = renameFileOnSave,
                            onCheckedChange = { renameFileOnSave = it }
                        )
                    }

                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = albumArtist, onValueChange = { albumArtist = it }, label = { Text("Album Artist") }, modifier = Modifier.fillMaxWidth())

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Year") }, modifier = Modifier.weight(0.6f))
                        OutlinedTextField(value = trackNum, onValueChange = { trackNum = it }, label = { Text("Track #") }, modifier = Modifier.weight(0.6f))
                    }

                    OutlinedTextField(
                        value = moodTag,
                        onValueChange = { moodTag = it },
                        label = { Text("Mood / Vibe (e.g. Sad Vibes, Late Night Drive, Workout & Hype)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = situationTag,
                        onValueChange = { situationTag = it },
                        label = { Text("Situation (e.g. Rainy window, heartbreak & 2 AM thoughts)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = editableLyrics,
                        onValueChange = { editableLyrics = it },
                        label = { Text("Embedded Lyrics (Plain or [mm:ss.xx] Synced LRC — saved inside audio file)") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 18.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Spacer(Modifier.width(10.dp))
                        LiquidGlassButton(
                            isPrimary = true,
                            onClick = {
                                val isSynced = editableLyrics.contains(Regex("\\[\\d{1,2}:\\d{2}"))
                                val plainOut = editableLyrics
                                    .replace(Regex("\\[\\d{1,2}:\\d{2}(?:\\.\\d{1,3})?]"), "")
                                    .trim()
                                    .takeIf { it.isNotBlank() }
                                onSave(
                                    TagEditRequest(
                                        trackId = track.id,
                                        title = title,
                                        artist = artist,
                                        album = album,
                                        albumArtist = albumArtist,
                                        genre = genre,
                                        year = year.toIntOrNull() ?: 0,
                                        trackNumber = trackNum.toIntOrNull() ?: 0,
                                        moodTag = moodTag,
                                        situationTag = situationTag,
                                        newArtworkUri = artworkUri,
                                        plainLyrics = plainOut,
                                        syncedLrc = if (isSynced) editableLyrics else null,
                                        lyricsSource = if (editableLyrics.isNotBlank()) "Embedded" else "Local",
                                        renameFile = renameFileOnSave
                                    )
                                )
                            }
                        ) {
                            Text(
                                text = if (renameFileOnSave) "Save, Embed Lyrics & Rename" else "Save & Embed Tags",
                                color = MaterialTheme.colorScheme.autoInk,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffRow(label: String, current: String, suggested: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp))
        Text(current, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text("→ $suggested", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
    }
}
