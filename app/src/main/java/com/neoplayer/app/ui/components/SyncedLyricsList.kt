package com.neoplayer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shadow
import com.neoplayer.app.ui.theme.LocalPlaybackForeground
import com.neoplayer.app.ui.theme.playbackTextBlend
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.neoplayer.app.data.media.EnhancedLrcParser
import com.neoplayer.app.data.media.LrcParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.media.LrcLine
import com.neoplayer.app.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlin.math.abs

/** Focus is discrete per line change: no per-frame Gaussian shader/radius allocation. */
internal fun cinematicLyricAlpha(distance: Int, previous: Boolean): Float = when {
    distance <= 0 -> 1f
    distance == 1 -> if (previous) .34f else .44f
    distance == 2 -> if (previous) .22f else .30f
    distance == 3 -> .16f
    else -> .10f
}

internal fun cinematicLyricBlur(distance: Int, reducedMotion: Boolean): Float = when {
    distance <= 0 || reducedMotion -> 0f
    distance == 1 -> 1.5f
    distance == 2 -> 2f
    distance == 3 -> 3f
    else -> 4f
}

/** One follow owner. A finger drag cancels following without fighting the user/fling; resume
 * explicitly, by tapping a line, or after five idle seconds while playing. Paused browsing stays put.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun SyncedLyricsList(
    trackId: Long?,
    lines: List<LrcLine>,
    activeIndex: Int,
    isPlaying: Boolean,
    reducedMotion: Boolean,
    fontSize: TextUnit,
    lineGap: Dp,
    ink: Color,
    onSeekTo: (Long) -> Unit,
    resyncRequest: Int = 0,
    modifier: Modifier = Modifier,
    softenInactive: Boolean = false,
    centerActive: Boolean = false,
    positionMs: Long = 0L,
    durationMs: Long = 0L
) {
    val timedLines = remember(lines, durationMs) { EnhancedLrcParser.fromLines(lines, durationMs) }
    val hasEnhancedWords = remember(timedLines) { timedLines.any { it.words.isNotEmpty() } }
    // Standard-only files keep their existing coarse line clock and avoid unnecessary 16ms polling.
    val reader = LocalLyricPlaybackReader.current
    val position = if (hasEnhancedWords) rememberLyricPlaybackPosition(trackId, positionMs, isPlaying)
        else androidx.compose.runtime.rememberUpdatedState(positionMs)
    val readPosition = remember(position) { { position.value } }
    val effectiveActiveIndex by remember(lines, position, activeIndex, reader) {
        derivedStateOf { if (hasEnhancedWords && reader != null) LrcParser.findActiveIndex(lines, position.value) else activeIndex }
    }
    val shareLyrics=LocalLyricShareRequest.current
    val shareHaptics=LocalHapticFeedback.current
    val foreground = LocalPlaybackForeground.current
    val light = foreground != null
    val list = key(trackId, lines) { rememberLazyListState() }
    val dragging by list.interactionSource.collectIsDraggedAsState()
    val viewportHeight by remember(list) { derivedStateOf { list.layoutInfo.viewportSize.height } }
    var following by rememberSaveable(trackId, lines) { mutableStateOf(true) }
    var positioned by remember(trackId, lines) { mutableStateOf(false) }
    var tappedIndex by remember(trackId, lines) { mutableStateOf<Int?>(null) }
    LaunchedEffect(tappedIndex) {
        if (tappedIndex != null) { delay(1_500); tappedIndex = null }
    }
    LaunchedEffect(effectiveActiveIndex) { if (tappedIndex == effectiveActiveIndex) tappedIndex = null }

    LaunchedEffect(list.interactionSource, trackId) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) following = false }
    }
    // Initial composition/restoration is not a new scrub request. Do not overwrite a saved
    // manual-browse choice just because the effect restarts after Activity recreation.
    var previousResyncRequest by remember(trackId, lines) { mutableStateOf(resyncRequest) }
    LaunchedEffect(resyncRequest) {
        if (previousResyncRequest != resyncRequest) {
            previousResyncRequest = resyncRequest
            tappedIndex = null
            following = true
        }
    }
    LaunchedEffect(following, dragging, list.isScrollInProgress, isPlaying) {
        if (!following && !dragging && !list.isScrollInProgress && isPlaying) {
            delay(5_000)
            following = true
        }
    }
    LaunchedEffect(trackId, lines, effectiveActiveIndex, tappedIndex, following, dragging, reducedMotion, centerActive, viewportHeight) {
        val target = tappedIndex ?: effectiveActiveIndex
        if (!following || dragging || target !in lines.indices) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it == lines.size }
        var targetInfo = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        if (centerActive && targetInfo == null) {
            // Materialize a far seek's target once; only composed/visible lines are measured.
            list.scrollToItem(target)
            targetInfo = snapshotFlow { list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target } }.first { it != null }
        }
        val offset = if (centerActive && targetInfo != null)
            list.layoutInfo.beforeContentPadding - (viewportHeight - targetInfo.size) / 2 else 0
        if (!positioned || reducedMotion || (tappedIndex == null && abs(target - list.firstVisibleItemIndex) > 8)) {
            list.scrollToItem(target, offset)
        } else {
            list.animateScrollToItem(target, offset)
        }
        positioned = true
    }

    BoxWithConstraints(modifier) {
        // Stable typography prevents each active-line transition from reflowing the list.
        // Padding leaves context above the sung line and lets the last line reach the same anchor.
        LazyColumn(state = list,
            contentPadding = PaddingValues(start = 16.dp, end = maxWidth * 0.07f + 16.dp, top = maxHeight * (if (centerActive) 0.5f else 0.24f), bottom = maxHeight * (if (centerActive) 0.5f else 0.76f)),
            verticalArrangement = Arrangement.spacedBy(lineGap),
            modifier = Modifier.fillMaxSize().testTag("synced_lyrics_list")) {
            itemsIndexed(lines, key = { index, _ -> index }) { index, line ->
                val active = index == effectiveActiveIndex || (effectiveActiveIndex in lines.indices &&
                    line.timeMs == lines[effectiveActiveIndex].timeMs)
                val distance = if (effectiveActiveIndex < 0) 2 else abs(index - effectiveActiveIndex)
                val alpha by animateFloatAsState(when {
                    active -> 1f
                    light -> cinematicLyricAlpha(distance, index < effectiveActiveIndex)
                    foreground != null -> foreground.inactiveLyric.alpha; com.neoplayer.app.ui.theme.LocalArtworkColors.current != null -> if (com.neoplayer.app.ui.theme.LocalArtworkColors.current!!.bright) 0.35f else 0.45f; centerActive -> 0.35f; distance == 1 -> 0.72f; else -> if (softenInactive) 0.30f else 0.42f },
                    tween(if (reducedMotion) 0 else 240), label = "lyricEmphasis")
                val scale by animateFloatAsState(if (light) { if (active && !reducedMotion) 1.02f else 1f } else if (active) 1f else 0.97f,
                    if(reducedMotion) tween(0) else spring(dampingRatio=.85f,stiffness=450f), label = "lyricScale")
                val lightBlur = if (light) cinematicLyricBlur(if (active) 0 else distance, reducedMotion) else 0f
                val rowModifier = Modifier.fillMaxWidth().then(if (!active) Modifier.playbackTextBlend(foreground) else Modifier).graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0.5f) }
                        .then(if (light && android.os.Build.VERSION.SDK_INT >= 31) Modifier.blur(lightBlur.dp)
                            else if (softenInactive && !reducedMotion && android.os.Build.VERSION.SDK_INT >= 31 && distance >= 2)
                            Modifier.blur(if (distance == 2) 0.6.dp else 1.2.dp) else Modifier)
                        .combinedClickable(role = Role.Button,
                            onLongClickLabel=if(shareLyrics!=null) "Share lyrics" else null,
                            onLongClick=if(shareLyrics!=null && trackId!=null) ({ shareHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove);shareLyrics(trackId,index) }) else null,
                            onClick={ tappedIndex = index.takeUnless { it == effectiveActiveIndex }; following = true; onSeekTo(line.timeMs) })
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .semantics { selected = active }.testTag("lyrics_line_$index")
                val style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = if(light) 28.sp else fontSize, lineHeight = if(light) 35.sp else fontSize * 1.3f,
                    fontWeight = if (light) FontWeight.Bold else FontWeight.Bold,
                    shadow = if (light && active) Shadow(Color.White.copy(alpha = .38f), blurRadius=10f) else null)
                val rowInk = if (!active && foreground != null) foreground.inactiveLyric.copy(alpha = 1f) else ink
                val timed = timedLines[index]
                if (timed.words.isNotEmpty()) {
                    SyncedLyricWords(timed, readPosition, active, style, rowInk,
                        foreground?.inactiveLyric ?: ink.copy(alpha = 0.35f), reducedMotion, light,
                        modifier = rowModifier)
                } else {
                    Text(line.text.ifBlank { "♪" }, style = style,
                        color = rowInk, textAlign = if (line.isSecondaryVocal) TextAlign.Right else TextAlign.Start,
                        modifier = rowModifier)
                }
            }
        }
        if (!following) TextButton(onClick = { following = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).liquidGlass(RoundedCornerShape(50)).testTag("lyrics_resume_sync")) {
            Text("Resume sync")
        }
    }
}

/** Only real Enhanced LRC word onsets illuminate separately. Ordinary LRC stays line-synced. */
internal fun timedLyricText(line: LrcLine, active: Boolean, positionMs: Long, ink: Color, inactiveInk: Color = ink.copy(alpha = 0.35f), light: Boolean = false): AnnotatedString = buildAnnotatedString {
    append(line.text.ifBlank { "♪" })
    if (active && line.words.isNotEmpty()) {
        addStyle(SpanStyle(color = inactiveInk), 0, length)
        val current = line.words.indexOfLast { positionMs >= it.timeMs }
        line.words.forEachIndexed { index, word ->
            if (index <= current) addStyle(SpanStyle(color = ink,
                shadow = if (index == current) if (light) Shadow(Color.White.copy(alpha=.38f), blurRadius=14f) else Shadow(color = ink.copy(alpha = 0.35f), blurRadius = 12f) else null), word.start, word.end)
        }
    }
}
