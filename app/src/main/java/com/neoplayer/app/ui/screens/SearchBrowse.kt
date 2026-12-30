package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.AlbumEntity
import com.neoplayer.app.data.local.ArtistEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.readableType
import kotlin.math.absoluteValue

/**
 * A shortcut tile on the browse half of Search.
 *
 * Every tile is a view of the listener's own library - a genre, a mood mix, a saved playlist - so
 * tapping one opens something real rather than a dead "content coming soon" page. Spotify's scheme
 * colours are the reference for the shape; the colour here is derived from the tile's own key so it
 * is stable between launches without anybody maintaining a palette.
 */
data class BrowseTile(
    val key: String,
    val title: String,
    val subtitle: String,
    val artworkUri: String? = null,
    val playlistId: Long? = null,
    val genre: String? = null
)

/**
 * The colour pair behind a tile.
 *
 * Derived rather than stored: the same genre is the same colour tomorrow, and adding a genre needs no
 * palette edit. Hues are pushed away from the muddy middle band (yellow-green reads as "unwell"
 * behind white text) and kept deep enough that white type stays legible on top.
 */
/**
 * The hues a tile may use.
 *
 * A raw hash across 360 degrees only spreads tiles by luck: in practice "Pop" and "R&B" both landed
 * on the same green. This is a fixed wheel of hues that are distinguishable from each other, all deep
 * enough for white type, and none in the olive/mustard band that looks like a mistake behind a label.
 * Indexing it by hash keeps each tile's colour stable between launches.
 */
private val tileHueWheel = listOf(346f, 268f, 212f, 176f, 24f, 300f, 196f, 8f, 240f, 152f)

fun browseTileColors(key: String): Pair<Color, Color> {
    var h = 0
    key.forEach { c -> h = (h * 31 + c.code) and 0x7FFFFFFF }
    val hue = tileHueWheel[h % tileHueWheel.size]
    val primary = hslToColor(hue, 0.60f, 0.34f)
    val secondary = hslToColor((hue + 26f) % 360f, 0.68f, 0.20f)
    return primary to secondary
}

/** HSL -> sRGB. Kept local so a tile never depends on the album-art palette cache. */
fun hslToColor(hueDegrees: Float, saturation: Float, lightness: Float): Color {
    val h = ((hueDegrees % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - (2f * l - 1f).absoluteValue) * s
    val x = c * (1f - (((h / 60f) % 2f) - 1f).absoluteValue)
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r + m, g + m, b + m, 1f)
}

/**
 * Builds the browse tiles from what the listener actually has.
 *
 * Genres come first because they are the broadest cut, then moods, then saved playlists - so the
 * tiles read from general to specific.
 */
fun buildBrowseTiles(
    tracks: List<TrackEntity>,
    artists: List<ArtistEntity>,
    playlists: List<com.neoplayer.app.data.local.PlaylistEntity>,
    limit: Int = 8
): List<BrowseTile> {
    val out = mutableListOf<BrowseTile>()

    // Genres, by how much there is to hear. "Other" is deliberately last: it is the bucket for files
    // whose tags never said, so offering it as a marquee tile would be a dead end for most people.
    tracks.groupBy { it.genre.ifBlank { "Other" } }
        .filterKeys { it.isNotBlank() }
        .toList()
        .sortedWith(
            compareByDescending<Pair<String, List<TrackEntity>>> { it.first != "Other" }
                .thenByDescending { it.second.size }
        )
        .take(4)
        .forEach { (genre, list) ->
            out += BrowseTile(
                key = "genre:$genre",
                title = genre,
                subtitle = "${list.size} ${if (list.size == 1) "song" else "songs"}",
                artworkUri = list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                genre = genre
            )
        }

    // Saved / curated mixes.
    playlists.take(2).forEach { pl ->
        out += BrowseTile(
            key = "playlist:${pl.id}",
            title = pl.name,
            subtitle = if (pl.isSmart) "Mix" else "Playlist",
            artworkUri = pl.artworkUri,
            playlistId = pl.id
        )
    }

    // Artists, as the "who you actually listen to" row. Circular art also breaks up the tile shapes.
    artists.sortedByDescending { it.trackCount }.take(2).forEach { artist ->
        out += BrowseTile(
            key = "artist:${artist.name}",
            title = artist.name,
            subtitle = "${artist.trackCount} songs",
            artworkUri = artist.artworkUri
        )
    }

    return out.take(limit)
}

/**
 * One browse tile: a coloured glass panel with a tilted artwork spill, the way the reference does it
 * but frosted rather than flat.
 *
 * Nothing here is a third of the screen tall. The tiles are sized by the text they hold and by the
 * screen width, so on a 320dp phone two fit across without the labels being squeezed to a sliver.
 */
@Composable
fun BrowseTileCard(
    tile: BrowseTile,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 92.dp,
    onClick: () -> Unit
) {
    val (primary, secondary) = browseTileColors(tile.key)
    val shape = RoundedCornerShape(18.dp)

    BoxWithConstraints(modifier = modifier.height(height)) {
    // On a narrow card the artwork spill leaves roughly 60dp for a two-word genre, so below this
    // width the label takes the whole tile: legibility beats the flourish.
    val showArt = !tile.artworkUri.isNullOrBlank() && maxWidth >= 150.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            // A coloured wash first, then the glass on top of it: the colour is what identifies the
            // tile, the glass is what makes it part of this app rather than a flat Spotify panel.
            .background(Brush.linearGradient(listOf(primary, secondary)))
            .liquidGlass(shape = shape, borderWidth = 1.dp, elevated = true)
            .clickable(onClick = onClick)
    ) {
        // Artwork spill: a square of the tile's own cover, rotated and clipped by the card, sitting
        // behind the label. Drawn as a plain box so it costs nothing beyond drawing the image.
        if (showArt) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
                    .size(height * 0.78f)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                NeoAlbumArtwork(
                    artworkUri = tile.artworkUri,
                    seed = tile.key,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 10.dp
                )
                // Fade the spill into the tile so it reads as artwork behind glass, not a sticker.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(primary.copy(alpha = 0.92f), primary.copy(alpha = 0.18f))
                            )
                        )
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth(if (showArt) 0.62f else 1f)
        ) {
            Text(
                text = tile.title,
                style = readableType(14f, FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = tile.subtitle,
                style = readableType(11.5f),
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    }
}

/**
 * A shortcut chip that goes straight to a job rather than to a page: the library, the importer, the
 * player, the downloader.
 *
 * This is the plus button from the reference, spread into a row - a single "+" on a phone is a menu
 * you have to open, whereas four chips are four things you can do immediately.
 */
@Composable
fun QuickActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val neo = LocalNeoTheme.current
    Row(
        modifier = modifier
            .liquidGlass(shape = RoundedCornerShape(50), highlightBorder = true, elevated = true)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = neo.activeAccent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = readableType(12.5f, FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * The browse half of Search: what you see before you type.
 *
 * Layout mirrors the reference - a "Discover something new" shelf of tiles under a row of quick
 * actions - but every tile is a door into the listener's library instead of a marketing page, and the
 * whole thing is glass rather than flat colour.
 */
@Composable
fun SearchBrowseSection(
    tracks: List<TrackEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<com.neoplayer.app.data.local.PlaylistEntity>,
    onOpenGenre: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDownloads: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tiles = remember(tracks, artists, playlists) {
        // An empty library would otherwise produce an "Other" genre tile built from the empty list.
        if (tracks.isEmpty()) emptyList() else buildBrowseTiles(tracks, artists, playlists)
    }
    val playableTracks = remember(tracks) { tracks.filter { it.availability == "AVAILABLE" && !it.isExcluded } }
    val recentlyAdded = remember(playableTracks) {
        playableTracks.sortedByDescending { it.dateAdded }.take(12)
    }
    val mostPlayed = remember(playableTracks) {
        playableTracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(12)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Quick actions: the reference's "+", opened out into the things people actually do.
        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                QuickActionPill("Library", Icons.Filled.LibraryMusic, onClick = onOpenLibrary)
            }
            item {
                QuickActionPill("Import", Icons.Filled.UploadFile, onClick = onOpenImport)
            }
            item {
                QuickActionPill("Play", Icons.Filled.PlayArrow, onClick = onOpenPlayer)
            }
            item {
                QuickActionPill("Downloads", Icons.Filled.Add, onClick = onOpenDownloads)
            }
        }

        Spacer(Modifier.height(18.dp))

        if (tiles.isNotEmpty()) {
            SectionLabel("Discover something new")
            Spacer(Modifier.height(10.dp))
            tiles.chunked(2).forEach { rowTiles ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowTiles.forEach { tile ->
                        BrowseTileCard(
                            tile = tile,
                            modifier = Modifier.weight(1f),
                            height = 88.dp
                        ) {
                            when {
                                tile.genre != null -> onOpenGenre(tile.genre)
                                tile.playlistId != null -> onOpenPlaylist(tile.playlistId)
                                else -> onOpenArtist(tile.title)
                            }
                        }
                    }
                    // Keep the last row's tiles the same width as the rows above it.
                    if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (recentlyAdded.isNotEmpty()) {
            SectionLabel("Added recently")
            Spacer(Modifier.height(10.dp))
            LazyRow(Modifier.testTag("search_recent_shelf"), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(recentlyAdded, key = { _, track -> "recent-${track.id}" }) { index, track ->
                    ShelfCard(
                        title = track.title,
                        subtitle = track.artist,
                        artworkUri = track.artworkUri,
                        seed = track.title,
                        badge = Icons.Filled.PlayArrow,
                        tag = "search_recent_card_${track.id}",
                        onClick = { onPlayTracks(recentlyAdded, index) }
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (mostPlayed.isNotEmpty()) {
            SectionLabel("On repeat")
            Spacer(Modifier.height(10.dp))
            LazyRow(Modifier.testTag("search_repeat_shelf"), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(mostPlayed, key = { _, track -> "top-${track.id}" }) { index, track ->
                    ShelfCard(
                        title = track.title,
                        subtitle = track.artist,
                        artworkUri = track.artworkUri,
                        seed = track.artist,
                        circular = true,
                        tag = "search_repeat_card_${track.id}",
                        onClick = { onPlayTracks(mostPlayed, index) }
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // Empty library: the browse shelves would be a void, so say what to do instead.
        if (tracks.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = LocalNeoTheme.current.activeAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Type above to search Deezer, or import your own files to fill this page.",
                    style = readableType(12.5f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = readableType(15f, FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 2.dp)
    )
}

/**
 * A shelf card: square art, two lines of label. Deliberately not a tile - the shelves are for
 * scanning, so the art does the talking and the text stays out of its way.
 */
@Composable
private fun ShelfCard(
    title: String,
    subtitle: String,
    artworkUri: String?,
    seed: String,
    badge: androidx.compose.ui.graphics.vector.ImageVector? = null,
    circular: Boolean = false,
    tag: String,
    onClick: () -> Unit
) {
    // One click owner for artwork, play badge and captions; keyboard/TalkBack can play it too.
    Column(modifier = Modifier.width(118.dp).testTag(tag)
        .clickable(role = Role.Button, onClickLabel = "Play $title", onClick = onClick)) {
        Box(modifier = Modifier.size(118.dp).testTag("${tag}_artwork")) {
            NeoAlbumArtwork(
                artworkUri = artworkUri,
                seed = seed,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = if (circular) 59.dp else 12.dp,
                isCircular = circular
            )
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .liquidGlass(shape = CircleShape, borderWidth = 1.dp, elevated = true),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(badge, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = title,
            style = readableType(12.5f, FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = readableType(11f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
