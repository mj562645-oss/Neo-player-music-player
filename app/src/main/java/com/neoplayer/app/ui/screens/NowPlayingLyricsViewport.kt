package com.neoplayer.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.ui.components.SyncedLyricsList
import com.neoplayer.app.ui.theme.LocalScreenMetrics

@Composable
internal fun NowPlayingLyricsViewport(
    trackId: Long?, lyrics: LyricsEntity?, positionMs: Long,
    playing: Boolean, fetching: Boolean, reducedMotion: Boolean, resyncRequest: Int,
    onSeek: (Long) -> Unit, onFetch: () -> Unit, onTools: () -> Unit, modifier: Modifier = Modifier,
    wide: Boolean = false, durationMs: Long = 0L
) {
    // The track may change one frame before the Room lyrics/parsed flow catches up. Never offer
    // stale timestamps or another song's plain words in that window.
    val current = lyrics?.takeIf { it.trackId == trackId }
    val lines = remember(current?.syncedLrc) { LrcParser.parse(current?.syncedLrc.orEmpty()) }
    Box(modifier.then(if (wide && com.neoplayer.app.ui.theme.LocalPlaybackForeground.current?.deepInk != true) Modifier.lyricsEdgeFade() else Modifier)) {
        when {
            current != null && lines.isNotEmpty() -> SyncedLyricsList(
                trackId, lines, LrcParser.findActiveIndex(lines, positionMs), playing, reducedMotion,
                (if (LocalScreenMetrics.current.compactWidth) 25 else 30).sp, 18.dp, MaterialTheme.colorScheme.onSurface,
                onSeek, resyncRequest, Modifier.fillMaxSize(), softenInactive = true, centerActive = wide, positionMs = positionMs, durationMs = durationMs)
            !current?.plainLyrics.isNullOrBlank() -> LazyColumn(Modifier.fillMaxSize().testTag("now_playing_plain_lyrics")) {
                item { Text(current?.plainLyrics.orEmpty(), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    fontSize = 25.sp, lineHeight = 34.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)) }
                item { TextButton(onClick = onTools) { Text("Lyrics tools", color = MaterialTheme.colorScheme.onSurface) } }
            }
            else -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (fetching) {
                    if (!reducedMotion) CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurface)
                    Text("Finding lyrics…", color = MaterialTheme.colorScheme.onSurface)
                } else {
                    Text(if (trackId == null) "Play a song to view lyrics" else "No lyrics for this song yet", color = MaterialTheme.colorScheme.onSurface)
                    if (trackId != null) TextButton(onClick = onFetch, modifier = Modifier.testTag("now_playing_fetch_lyrics")) {
                        Text("Find lyrics", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                TextButton(onClick = onTools, modifier = Modifier.testTag("now_playing_lyrics_tools")) {
                    Text("Search, import or edit lyrics", color = com.neoplayer.app.ui.theme.LocalPlaybackForeground.current?.takeIf { it.deepInk }?.metadata ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f))
                }
            }
        }
    }
}

/** One bounded offscreen layer for the pane, not a backdrop blur or a layer per lyric word. */
internal fun Modifier.lyricsEdgeFade(): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithCache {
    val mask = Brush.verticalGradient(0f to Color.Transparent, 0.10f to Color.Black,
        0.90f to Color.Black, 1f to Color.Transparent)
    onDrawWithContent { drawContent(); drawRect(mask, blendMode = BlendMode.DstIn) }
}
