package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.theme.*

/** Open-canvas artist anatomy shared by phone and tablet. No card container or fabricated counts. */
@Composable
internal fun EditorialArtistPortrait(name: String, artwork: String?, stats: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("artist_portrait_$name"), horizontalAlignment = Alignment.CenterHorizontally) {
        NeoAlbumArtwork(artwork, name, Modifier.widthIn(max = 144.dp).fillMaxWidth().aspectRatio(1f), isCircular = true)
        Text(name, Modifier.fillMaxWidth().padding(top = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(stats, Modifier.fillMaxWidth(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun FeaturedAlbumsShelf(albums: List<WideLibraryCollection>, onOpen: (WideLibraryCollection) -> Unit) {
    if (albums.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp).testTag("featured_albums")) {
        TextButton(onClick = { onOpen(albums.first()) }, contentPadding = PaddingValues(0.dp)) {
            Text("Featured Albums", color = MaterialTheme.colorScheme.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(" ›", color = LocalNeoTheme.current.activeAccent, fontSize = 22.sp)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = if (maxWidth < 600.dp) maxWidth * 0.67f else 236.dp
            val state = rememberLazyListState()
            LazyRow(state = state, flingBehavior = rememberSnapFlingBehavior(state), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(albums.sortedByDescending { it.tracks.maxOfOrNull { track -> track.dateAdded } ?: 0L }.take(8), key = { it.key }) { album ->
                    Column(Modifier.width(cardWidth)) {
                        Text("Recently Added", Modifier.padding(bottom = 6.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        AdaptiveArtworkTheme(album.artwork, album.key, systemBars = false) {
                            Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(16.dp)).clickable { onOpen(album) }) {
                                ArtworkMesh(Modifier.fillMaxSize())
                                NeoAlbumArtwork(album.artwork, album.title, Modifier.padding(16.dp).fillMaxWidth().aspectRatio(1f), cornerRadius = 10.dp)
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.40f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.83f))))
                                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                                    Text(album.title, color = Color.White, fontSize = 22.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(listOf(album.subtitle, album.tracks.maxOfOrNull { it.year }?.takeIf { it > 0 }?.toString()).filterNotNull().joinToString(" · "),
                                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
