package com.neoplayer.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.LrcLibResponse
import com.neoplayer.app.data.media.LrcLine
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.components.FluidTrackSlider
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.NeoStudioIcons
import com.neoplayer.app.ui.theme.AmbientChromaticCanvas
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.tabularNumericStyle
import kotlin.math.abs
import com.neoplayer.app.ui.theme.autoInk

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsSheet(
    track: TrackEntity?,
    playbackState: PlaybackUiState,
    showRemainingTime: Boolean = true,
    lyrics: LyricsEntity?,
    parsedLines: List<LrcLine>,
    positionMs: Long,
    isFetching: Boolean,
    searchResults: List<LrcLibResponse>,
    onDismiss: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onToggleLike: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenTrackOptions: () -> Unit = {},
    onAutoFetchLrcLib: () -> Unit,
    onSearchLrcLib: (String) -> Unit,
    onApplyCandidate: (LrcLibResponse) -> Unit,
    onSaveManualLyrics: (String, String) -> Unit,
    onReloadEmbeddedLyrics: () -> Unit = {},
    isReadingFile: Boolean = false,
    fileLyricsNotice: String? = null
) {
    BackHandler(onBack = onDismiss)

    val neo = LocalNeoTheme.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    // ---- Small-screen layout -------------------------------------------------------------
    // The lyrics view is the most text-dense surface in the app, so it gets its own explicit
    // measurements instead of fixed 24sp lines: a 320dp-wide / 480dp-tall phone has to show the
    // header, the toolbar, several lyric lines and the transport without any of them being clipped.
    val metrics = LocalScreenMetrics.current
    val compactWidth = metrics.compactWidth
    val veryCompactWidth = metrics.veryCompactWidth
    val compactHeight = metrics.compactHeight
    val veryCompactHeight = metrics.veryCompactHeight
    // Vertical breathing room compresses much harder than type does: margins can go, words cannot.
    val spaceScale = when {
        veryCompactHeight -> 0.50f
        compactHeight -> 0.70f
        compactWidth -> 0.85f
        else -> 1f
    }
    fun vspace(base: androidx.compose.ui.unit.Dp) =
        (base.value * spaceScale).dp.coerceAtLeast(2.dp)

    // The sung line is the headline; everything else steps down proportionally. Roughly a fifth
    // larger than the first pass: the words are the whole point of this screen.
    val activeLyricSp = (if (compactWidth) 25f else 32f) * metrics.factor
    val inactiveLyricSp = (if (compactWidth) 19f else 23f) * metrics.factor
    val lyricGap = if (compactHeight) 10.dp else 18.dp
    val headerArtSize = if (veryCompactWidth) 34.dp else 42.dp
    val transportButton = if (compactHeight) 34.dp else 38.dp
    val transportBigButton = if (compactHeight) 40.dp else 42.dp
    val playButton = if (veryCompactHeight) 42.dp else if (compactHeight) 46.dp else 52.dp
    val playIconSize = if (veryCompactHeight) 21.dp else if (compactHeight) 24.dp else 26.dp

    // The disc stays autoInk (the glass design); its glyph is the inverse so it can never collide.
    val lyricsDiscColor = MaterialTheme.colorScheme.autoInk
    val playGlyphColor = if (lyricsDiscColor.luminance() > 0.5f) Color(0xFF0A0C12) else Color.White

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember(track?.id) {
        mutableStateOf("${track?.title.orEmpty()} ${track?.artist.orEmpty()}".trim())
    }
    var showEditor by remember { mutableStateOf(false) }
    var editSynced by remember(lyrics) { mutableStateOf(lyrics?.syncedLrc.orEmpty()) }
    var editPlain by remember(lyrics) { mutableStateOf(lyrics?.plainLyrics.orEmpty()) }

    val lrcImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull().orEmpty()
            if (content.isNotBlank()) {
                if (content.contains("[0")) {
                    onSaveManualLyrics(lyrics?.plainLyrics.orEmpty(), content)
                } else {
                    onSaveManualLyrics(content, lyrics?.syncedLrc.orEmpty())
                }
            }
        }
    }

    val activeIndex = remember(parsedLines, positionMs) {
        LrcParser.findActiveIndex(parsedLines, positionMs)
    }

    // Auto-follow, unconditionally. If you scroll away, the next sung line brings the current line
    // back to the top — including while you are mid-drag, so the list never argues with the song.
    var lastAutoScrollTarget by remember { mutableIntStateOf(-1) }

    // A jump in the position means the listener seeked (or the track restarted). Re-take the top at
    // once, even if the sung line index has not changed yet.
    var previousPositionMs by remember { mutableLongStateOf(positionMs) }
    var resnapTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(positionMs) {
        val jump = positionMs - previousPositionMs
        previousPositionMs = positionMs
        if (jump > 2_000L || jump < -2_000L) {
            lastAutoScrollTarget = -1
            resnapTick++
        }
    }

    LaunchedEffect(activeIndex, resnapTick) {
        // The sung line sits at the TOP of the viewport, with what is coming up underneath it:
        // each line takes that slot in turn as it is sung.
        val target = activeIndex.coerceAtLeast(0)
        if (activeIndex < 0 || showEditor || showSearch) return@LaunchedEffect
        if (target == lastAutoScrollTarget) return@LaunchedEffect
        // A manual scroll does not switch following off, but it can leave the viewport somewhere
        // else for the *current* line; snapping back to it is instant rather than animated, because
        // an animation racing a finger produces a tug-of-war.
        val needsSnap = listState.firstVisibleItemIndex != target ||
            listState.firstVisibleItemScrollOffset > 0
        lastAutoScrollTarget = target
        // Guarded: LazyListState throws if asked to scroll before its items are laid out, which is
        // what a fast seek onto a long lyric list used to do.
        runCatching {
            if (needsSnap) {
                listState.scrollToItem(target)
            } else {
                listState.animateScrollToItem(target)
            }
        }
    }

    // The instant the finger lifts, if the list was left somewhere other than the sung line, bring
    // it back — waiting for the next line to be sung would leave the lyrics parked where you dragged
    // them. This also covers a cancelled follow animation.
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) return@LaunchedEffect
        val target = activeIndex
        if (target < 0) return@LaunchedEffect
        if (listState.firstVisibleItemIndex != target || listState.firstVisibleItemScrollOffset > 0) {
            runCatching { listState.scrollToItem(target) }
        }
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val currentFraction = if (isScrubbing) {
        scrubFraction
    } else {
        (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }
    val displayPositionMs = if (isScrubbing) (scrubFraction * duration).toLong() else positionMs

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed Chameleon Fluid Backdrop matching Now Playing
        AmbientChromaticCanvas(
            modifier = Modifier.fillMaxSize(),
            artworkUri = track?.artworkUri,
            forceNowPlayingArtwork = true,
            gentleArtBlur = false
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Chrome Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (LocalScreenMetrics.current.compactWidth) 12.dp else 20.dp,
                        vertical = 4.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassCircleIconButton(
                    icon = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Collapse Lyrics",
                    onClick = onDismiss
                )

                Text(
                    text = if (compactHeight) "Lyrics" else "Synchronized Lyrics",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = if (compactWidth) 12.5.sp else 13.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                GlassCircleIconButton(
                    icon = Icons.Filled.MoreHoriz,
                    contentDescription = "Track Options",
                    onClick = onOpenTrackOptions
                )
            }

            Spacer(Modifier.height(8.dp))

            // Centered Responsive Stage Column
            Column(
                modifier = Modifier
                    .widthIn(max = 780.dp)
                    .fillMaxSize()
                    .padding(horizontal = LocalScreenMetrics.current.gutter),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact Track Header Pill Card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(18.dp))
                        .padding(
                            horizontal = if (compactWidth) 9.dp else 12.dp,
                            vertical = if (compactHeight) 7.dp else 9.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoAlbumArtwork(
                        artworkUri = track?.artworkUri,
                        seed = "${track?.album ?: "Neo"}-${track?.artist ?: "Player"}",
                        modifier = Modifier.size(headerArtSize),
                        cornerRadius = 10.dp
                    )
                    Spacer(Modifier.width(if (compactWidth) 8.dp else 12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track?.title ?: "No Track Selected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.autoInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (track != null) {
                                // Album is the first thing to go when the pill gets narrow.
                                if (veryCompactWidth || track.album.isBlank()) {
                                    track.artist
                                } else {
                                    "${track.artist} · ${track.album}"
                                }
                            } else {
                                "Play a song to view synced lyrics"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = if (compactWidth) 11.sp else 12.sp
                            ),
                            color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // On a narrow pill the like heart is redundant with the transport row's
                    // actions, so the title/artist gets that space instead.
                    if (!veryCompactWidth) {
                        Spacer(Modifier.width(6.dp))
                        GlassCircleIconButton(
                            icon = if (track?.isFavourite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Like Song",
                            tint = if (track?.isFavourite == true) neo.palette.accent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.85f),
                            size = 34.dp,
                            iconSize = 16.dp,
                            onClick = onToggleLike
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    GlassCircleIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = "Close Lyrics",
                        tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.85f),
                        size = 34.dp,
                        iconSize = 16.dp,
                        onClick = onDismiss
                    )
                }

                // Main Frosted Chameleon Lyrics Stage Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .liquidGlass(shape = RoundedCornerShape(24.dp))
                        .padding(
                            horizontal = if (veryCompactWidth) 10.dp else 16.dp,
                            vertical = if (compactHeight) 8.dp else 14.dp
                        )
                ) {
                    // Streamlined Lyrics Action Toolbar
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                showSearch -> "Search LRCLIB Synced Database"
                                showEditor -> "Manual LRC & Lyrics Editor"
                                isReadingFile -> "Reading lyrics embedded in the file..."
                                fileLyricsNotice != null -> "$fileLyricsNotice · tap any line to seek"
                                !lyrics?.source.isNullOrBlank() && lyrics?.source != "Local" ->
                                    "${lyrics?.source} · tap any line to seek"
                                parsedLines.isNotEmpty() -> "Synchronized LRC · Tap any line to seek"
                                else -> "Lyrics Studio"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.60f),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LyricsToolbarPill(
                                compact = compactWidth,
                                icon = Icons.Filled.CloudDownload,
                                label = "Refresh",
                                active = isFetching && !showSearch,
                                onClick = {
                                    showSearch = false
                                    showEditor = false
                                    onAutoFetchLrcLib()
                                }
                            )
                            LyricsToolbarPill(
                                compact = compactWidth,
                                icon = Icons.Filled.Search,
                                label = "Matches",
                                active = showSearch,
                                onClick = {
                                    showSearch = !showSearch
                                    showEditor = false
                                    if (showSearch && searchResults.isEmpty() && searchQuery.isNotBlank()) {
                                        onSearchLrcLib(searchQuery)
                                    }
                                }
                            )
                            LyricsToolbarPill(
                                compact = compactWidth,
                                icon = NeoStudioIcons.UploadArrow,
                                label = "Import",
                                active = false,
                                onClick = { lrcImportLauncher.launch(arrayOf("*/*")) }
                            )
                            LyricsToolbarPill(
                                compact = compactWidth,
                                icon = Icons.Filled.Edit,
                                label = "Edit",
                                active = showEditor,
                                onClick = {
                                    showEditor = !showEditor
                                    showSearch = false
                                }
                            )
                            LyricsToolbarPill(
                                compact = compactWidth,
                                icon = Icons.Filled.Refresh,
                                label = "From File",
                                active = isReadingFile,
                                onClick = {
                                    showSearch = false
                                    showEditor = false
                                    onReloadEmbeddedLyrics()
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Body Content: Search | Editor | Synced Lines | Plain | Empty
                    when {
                        showSearch -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Song title & artist...") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                LiquidGlassButton(isPrimary = true, onClick = { onSearchLrcLib(searchQuery) }) {
                                    Text("Search", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            if (isFetching) {
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = neo.palette.accent)
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(searchResults) { _, item ->
                                        LiquidGlassCard(onClick = {
                                            onApplyCandidate(item)
                                            showSearch = false
                                        }) {
                                            Column {
                                                Text(
                                                    text = "${item.trackName ?: "Unknown"} — ${item.artistName ?: ""}",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(item.albumName ?: "Single")
                                                        if (!item.syncedLyrics.isNullOrBlank()) append(" · Synced LRC")
                                                        else append(" · Plain Lyrics")
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = neo.palette.accent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        showEditor -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = editSynced,
                                    onValueChange = { editSynced = it },
                                    label = { Text("Synced LRC ([mm:ss.xx] line)") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                )
                                OutlinedTextField(
                                    value = editPlain,
                                    onValueChange = { editPlain = it },
                                    label = { Text("Plain Lyrics") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { showEditor = false }) { Text("Cancel") }
                                    Spacer(Modifier.width(8.dp))
                                    LiquidGlassButton(
                                        isPrimary = true,
                                        onClick = {
                                            onSaveManualLyrics(editPlain, editSynced)
                                            showEditor = false
                                        }
                                    ) {
                                        Text("Save Lyrics", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        parsedLines.isNotEmpty() -> {
                            LazyColumn(
                                state = listState,
                                // The current line is pinned to the top, so the space above it is a
                                // small header gap, not a viewport third. The bottom keeps room for
                                // the lines coming up.
                                contentPadding = PaddingValues(
                                    top = if (compactHeight) 6.dp else 10.dp,
                                    bottom = if (compactHeight) 56.dp else 80.dp
                                ),
                                // Lines above the sung one (only reachable by scrolling back) tuck
                                // under it; the ones after it queue beneath with a little more air,
                                // so the current line reads as the head of the list and the rest as
                                // what is coming.
                                verticalArrangement = Arrangement.spacedBy(lyricGap),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                // Fully opaque at the top so the pinned current
                                                // line is never faded out by the mask.
                                                0.0f to Color.Black,
                                                0.72f to Color.Black,
                                                1.0f to Color.Transparent
                                            ),
                                            blendMode = BlendMode.DstIn
                                        )
                                    }
                            ) {
                                itemsIndexed(parsedLines) { idx, line ->
                                    val isActive = idx == activeIndex
                                    val dist = if (activeIndex >= 0) abs(idx - activeIndex) else 2
                                    // The line coming up stays clearly readable (it is what the
                                    // listener is about to sing); everything further away recedes.
                                    val lineAlpha = when {
                                        isActive -> 1f
                                        dist == 1 -> 0.70f
                                        dist == 2 -> 0.46f
                                        else -> 0.26f
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            // The sung line gets extra air beneath it that the
                                            // others do not, which is what makes it read as the head
                                            // of the list rather than just another row.
                                            .padding(bottom = if (isActive) (lyricGap.value * 0.6f).dp else 0.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSeekTo(line.timeMs)
                                            }
                                            .padding(vertical = 4.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = line.text.ifBlank { "♪" },
                                            style = if (isActive) {
                                                MaterialTheme.typography.headlineMedium.copy(
                                                    fontSize = activeLyricSp.sp,
                                                    // 1.28x the font size keeps descenders clear at every scale.
                                                    lineHeight = (activeLyricSp * 1.28f).sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.autoInk,
                                                    shadow = Shadow(
                                                        color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.36f),
                                                        blurRadius = if (compactHeight) 12f else 18f
                                                    )
                                                )
                                            } else {
                                                MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = inactiveLyricSp.sp,
                                                    lineHeight = (inactiveLyricSp * 1.34f).sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.autoInk.copy(alpha = lineAlpha)
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )

                                        // No timestamp column: the reference layout is pure lyrics,
                                        // and the words get the full width instead.

                                    }
                                }
                            }
                        }

                        !lyrics?.plainLyrics.isNullOrBlank() -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentPadding = PaddingValues(vertical = 16.dp)
                            ) {
                                item {
                                    Text(
                                        text = lyrics?.plainLyrics.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = ((if (compactWidth) 15.5f else 18f) * metrics.factor).sp,
                                            lineHeight = ((if (compactWidth) 25f else 30f) * metrics.factor).sp,
                                            color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.88f)
                                        )
                                    )
                                }
                            }
                        }

                        else -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = NeoStudioIcons.LyricsQuote,
                                        contentDescription = null,
                                        tint = neo.palette.accent,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "No synced lyrics cached yet",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.autoInk
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Fetch time-synced LRC lines from LRCLIB or import a local .lrc file",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.65f)
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    LiquidGlassButton(isPrimary = true, onClick = onAutoFetchLrcLib) {
                                        if (isFetching) {
                                            CircularProgressIndicator(color = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(16.dp))
                                        } else {
                                            Icon(Icons.Filled.CloudDownload, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text("Fetch Synced Lyrics", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                }

                // Bottom Frosted Transport Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(22.dp))
                        .padding(
                            horizontal = if (compactWidth) 10.dp else 18.dp,
                            vertical = if (compactHeight) 8.dp else 12.dp
                        )
                ) {
                    FluidTrackSlider(
                        value = currentFraction,
                        onValueChange = {
                            isScrubbing = true
                            scrubFraction = it
                        },
                        onValueChangeFinished = {
                            onSeekTo((scrubFraction * duration).toLong())
                            isScrubbing = false
                        },
                        activeTrackColor = MaterialTheme.colorScheme.autoInk,
                        inactiveTrackColor = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.32f),
                        thumbColor = MaterialTheme.colorScheme.autoInk,
                        trackHeight = 4.dp,
                        thumbRadius = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = LrcParser.formatTimestamp(displayPositionMs),
                            style = tabularNumericStyle(11f, MaterialTheme.colorScheme.autoInk.copy(alpha = 0.65f))
                        )
                        Text(
                            text = if (showRemainingTime) {
                                LrcParser.formatSignedRemaining(displayPositionMs, duration)
                            } else {
                                LrcParser.formatTimestamp(duration)
                            },
                            style = tabularNumericStyle(11f, MaterialTheme.colorScheme.autoInk.copy(alpha = 0.65f))
                        )
                    }

                    Spacer(Modifier.height(vspace(6.dp)))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(transportButton)) {
                            Icon(
                                NeoStudioIcons.SlidersHorizontal,
                                contentDescription = "Equalizer",
                                tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(onClick = onToggleShuffle, modifier = Modifier.size(transportButton)) {
                            Icon(
                                Icons.Filled.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (playbackState.shuffleEnabled) neo.palette.accent
                                else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.72f),
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(onClick = onPrevious, modifier = Modifier.size(transportBigButton)) {
                            Icon(
                                Icons.Filled.SkipPrevious,
                                contentDescription = "Previous",
                                tint = MaterialTheme.colorScheme.autoInk,
                                modifier = Modifier.size(if (compactHeight) 24.dp else 28.dp)
                            )
                        }

                        // Play/pause back in its original place, centred in the transport.
                        Box(
                            modifier = Modifier
                                .size(playButton)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.autoInk)
                                .clickable(onClick = onTogglePlayPause)
                                .testTag("lyrics_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (playbackState.isBuffering && !playbackState.isPlaying) {
                                CircularProgressIndicator(
                                    color = playGlyphColor,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(playIconSize - 6.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                    tint = playGlyphColor,
                                    modifier = Modifier.size(playIconSize)
                                )
                            }
                        }

                        IconButton(onClick = onNext, modifier = Modifier.size(transportBigButton)) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = "Next",
                                tint = MaterialTheme.colorScheme.autoInk,
                                modifier = Modifier.size(if (compactHeight) 24.dp else 28.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(transportButton)
                                .clip(CircleShape)
                                .background(
                                    if (playbackState.repeatMode > 0) neo.palette.accent.copy(alpha = 0.24f)
                                    else Color.Transparent
                                )
                                .clickable(onClick = onCycleRepeat),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playbackState.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                contentDescription = "Repeat",
                                tint = if (playbackState.repeatMode > 0) neo.palette.accent
                                else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.72f),
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(onClick = onOpenQueue, modifier = Modifier.size(transportButton)) {
                            Icon(
                                Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Queue",
                                tint = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.72f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
    }
}

@Composable
private fun LyricsToolbarPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false
) {
    val neo = LocalNeoTheme.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) neo.palette.accent.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.28f))
            .border(
                1.dp,
                if (active) neo.palette.accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.14f),
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 7.dp else 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) neo.palette.accent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.85f),
            modifier = Modifier.size(if (compact) 15.dp else 13.dp)
        )
        // Icon-only on a narrow phone: five labelled pills simply do not fit beside a status line.
        if (!compact) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (active) neo.palette.accent else MaterialTheme.colorScheme.autoInk.copy(alpha = 0.90f)
            )
        }
    }
}
