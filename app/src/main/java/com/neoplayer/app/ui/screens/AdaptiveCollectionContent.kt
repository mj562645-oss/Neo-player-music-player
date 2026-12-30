package com.neoplayer.app.ui.screens


import kotlinx.coroutines.launch
import android.content.Intent
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.ArtistDiscographyRelease
import com.neoplayer.app.data.media.ArtistProfileDetails
import com.neoplayer.app.ui.components.*
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.neoplayer.app.ui.theme.*

@Composable
internal fun AdaptiveCollectionContent(title: String, subtitle: String, artwork: String?, artist: Boolean,
    profile: ArtistProfileDetails?, tracks: List<TrackEntity>, followed: Boolean?, onBack: () -> Unit,
    onPlay: () -> Unit, onShuffle: () -> Unit, onFollow: (() -> Unit)?, onRefresh: (() -> Unit)?,
    onAdd: (List<Long>) -> Unit, onRelease: (ArtistDiscographyRelease) -> Unit,
    onRename: (() -> Unit)?, onDelete: (() -> Unit)?, onCover: (() -> Unit)?,
    onSearch: (() -> Unit)?, onFavourite: (() -> Unit)? = null, onNext: (() -> Unit)? = null, onAppend: (() -> Unit)? = null, onEdit: (() -> Unit)? = null, onFix: (suspend (List<Long>, (Int, Int) -> Unit) -> String)? = null, extra: @Composable () -> Unit = {}, row: @Composable (Int, TrackEntity) -> Unit) {

    val sceneLayer=rememberGraphicsLayer()
    val scene=remember(sceneLayer) { WideGlassBackdrop(sceneLayer) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fixing by remember(title) { mutableStateOf(false) }
    var fixMessage by remember(title) { mutableStateOf<String?>(null) }
    var fixProgress by remember(title) { mutableFloatStateOf(0f) }
    LaunchedEffect(fixMessage, fixing) { if (!fixing && fixMessage != null) { kotlinx.coroutines.delay(6500); fixMessage = null } }
    var bio by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var allSongs by remember(title) { mutableStateOf(false) }
    val releases = remember(profile, tracks) { profile?.releases.orEmpty().ifEmpty {
        tracks.groupBy { it.album }.map { (album, songs) -> ArtistDiscographyRelease("local:$album", album, songs.first().artist,
            songs.maxOf { it.year }.takeIf { it > 0 }?.toString().orEmpty(), songs.maxOf { it.year },
            if (songs.size <= 3) "Single" else "Album", songs.firstOrNull()?.artworkUri, true, false) }
    } }
    val latest = releases.maxByOrNull { it.releaseDate }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("adaptive_collection")) {
        val wide = maxWidth >= 840.dp && maxWidth > maxHeight
        val artHeight = if (wide) maxHeight * 0.52f else maxHeight * 0.52f
        val bottom = com.neoplayer.app.ui.theme.dockContentClearance(with(androidx.compose.ui.platform.LocalDensity.current) { LocalBottomBarHeight.current.toDp() }, 28.dp)
        @Composable fun hero() {
            Box(Modifier.fillMaxWidth().height(artHeight + 158.dp).testTag("collection_hero")) {
                NeoAlbumArtwork(artwork, title, Modifier.fillMaxWidth().height(artHeight).editorialDissolve(65.dp), cornerRadius = 0.dp)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.6).sp,
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val caption = if (artist) listOfNotNull(profile?.fanCount?.takeIf { it > 0 }?.let { "${java.text.NumberFormat.getIntegerInstance().format(it)} fans" }, "${tracks.size} in library").joinToString(" · ")
                        else subtitle
                    Text(caption, Modifier.padding(top = 5.dp), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), textAlign = TextAlign.Center, maxLines = 2)
                    if (!artist) Text(listOfNotNull(tracks.maxOfOrNull { it.year }?.takeIf { it > 0 }?.toString(),
                        "${tracks.size} Songs", "${tracks.sumOf { it.durationMs } / 60000} min").joinToString(" · "),
                        fontSize=13.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.75f))
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        DetailCircle(if (artist) Icons.Filled.Info else Icons.Filled.Shuffle, if (artist) "Artist biography" else "Shuffle", 48.dp,
                            onClick = { if (artist) bio = true else onShuffle() })
                        Row(Modifier.widthIn(min=150.dp).heightIn(min=48.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape).clickable(onClick=onPlay).testTag("collection_play").padding(horizontal=32.dp,vertical=10.dp),
                            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                            Icon(NeoActionIcons.Play,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.surface)
                            Spacer(Modifier.width(8.dp)); Text("Play",color=MaterialTheme.colorScheme.surface,fontWeight=FontWeight.SemiBold)
                        }
                        DetailCircle(if (artist) { if (followed == true) Icons.Filled.Star else Icons.Filled.StarBorder } else Icons.Filled.Add,
                            if (artist) "Follow artist" else "Add songs to playlist", 48.dp, onClick = {
                                if (artist) onFollow?.invoke() else onAdd(tracks.filter { it.id > 0 }.map { it.id })
                            })
                    }
                }
            }
        }
        @Composable fun sections() {
            if (artist && latest != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).liquidGlass(RoundedCornerShape(16.dp))
                    .padding(12.dp).testTag("artist_latest_release"), verticalAlignment = Alignment.CenterVertically) {
                    NeoAlbumArtwork(latest.artworkUrl, latest.title, Modifier.size(64.dp), cornerRadius = 10.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(latest.releaseDate.ifBlank { "Latest in your library" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        Text(latest.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(latest.recordType, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                    DetailCircle(Icons.Filled.Add, "Open latest release to add songs", 36.dp, onClick = { onRelease(latest) })
                }
            }
        }
        @Composable fun songs(modifier: Modifier, includeHero: Boolean) {
            LazyColumn(modifier.testTag("collection_feed"), contentPadding = PaddingValues(bottom = bottom)) {
                if (includeHero) item { hero() }
                item { sections() }
                if (artist) item { TextButton(onClick = { allSongs = !allSongs }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(if (allSongs) "Top Songs ‹" else "Top Songs ›", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                    Text("${tracks.size} tracks · ${com.neoplayer.app.ui.components.collectionSourceBadge(tracks)}", Modifier.padding(horizontal = 16.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                itemsIndexed(if (artist && !allSongs) tracks.take(10) else tracks, key = { index, t -> "${t.id}:$index" }) { index, track ->
                    Box(Modifier.padding(horizontal = 6.dp)) { row(index, track) }
                }
                if (tracks.isEmpty()) item { Text("No tracks in this collection yet.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)) }
                if (artist) {
                    listOf("Albums" to releases.filter { !it.recordType.equals("Single", true) && !it.recordType.equals("EP", true) },
                        "Singles & EPs" to releases.filter { it.recordType.equals("Single", true) || it.recordType.equals("EP", true) }).forEach { (label, shelf) ->
                        if (shelf.isNotEmpty()) item {
                            Text("$label ›", Modifier.padding(16.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(shelf, key = { it.id }) { release -> Column(Modifier.width(140.dp).clickable { onRelease(release) }) {
                                    NeoAlbumArtwork(release.artworkUrl, release.title, Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 10.dp)
                                    Text(release.title, Modifier.padding(top = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(release.year.takeIf { it > 0 }?.toString().orEmpty(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                } }
                            }
                        }
                    }
                }
                item { extra() }
            }
        }
        if (wide) Row(Modifier.fillMaxSize().recordWideGlassBackdrop(scene)) {
            Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState())) { hero() }
            songs(Modifier.weight(0.58f).fillMaxHeight().statusBarsPadding().padding(top = 54.dp), false)
        } else songs(Modifier.fillMaxSize().recordWideGlassBackdrop(scene), true)
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DetailCircle(Icons.AutoMirrored.Filled.ArrowBack, "Back", 36.dp, navigation = true, onClick = onBack)
            Spacer(Modifier.weight(1f))
            DetailCircle(Icons.Filled.Share, "Share collection", 36.dp, navigation = true, onClick = {
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "$title\n$subtitle")
                context.startActivity(Intent.createChooser(intent, "Share collection"))
            })
            if (onFix != null) Box(contentAlignment = Alignment.Center) {
                DetailCircle(Icons.Filled.AutoFixHigh, "Fix this collection", 36.dp, navigation = true, onClick = {
                    if (!fixing) {
                        val targetIds = tracks.filter { it.id > 0 }.map { it.id }.distinct().toList()
                        scope.launch {
                            fixing = true; fixMessage = "Fixing ${targetIds.size} tracks in $title…"; fixProgress = 0f
                            try { fixMessage = onFix(targetIds) { done, total -> fixProgress = if (total > 0) done.toFloat() / total else 0f } }
                            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            catch (_: Exception) { fixMessage = "Repair could not finish. Please retry." }
                            finally { fixing = false }
                        }
                    }
                })
                if (fixing) CircularProgressIndicator(progress = { fixProgress }, modifier = Modifier.size(38.dp), color = LocalNeoTheme.current.activeAccent, strokeWidth = 2.dp)
            }
            if (artist && onRefresh != null) DetailCircle(Icons.Filled.Refresh, "Refresh artist", 36.dp, navigation = true, onClick = onRefresh)
            Box {
                DetailCircle(Icons.Filled.MoreHoriz, "Collection options", 36.dp, navigation = true, onClick = { more = true })
                CompositionLocalProvider(LocalWideGlassBackdrop provides scene) {
                    val add=GlassMenuAction("Add",NeoActionIcons.Playlist) { onAdd(tracks.filter { it.id>0 }.map { it.id }) }
                    val share=GlassMenuAction("Share",NeoActionIcons.Share) {
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"$title\n$subtitle"),"Share collection"))
                    }
                    LiquidGlassPopover(more,{more=false},listOfNotNull(add,
                        onFavourite?.let { GlassMenuAction("Favorite",if(tracks.isNotEmpty() && tracks.all { it.isFavourite }) NeoActionIcons.StarFilled else NeoActionIcons.Star,run=it) },share),
                        listOfNotNull(add.copy(label="Add to Playlist"),
                            onNext?.let { GlassMenuAction("Play Next",NeoActionIcons.PlayNext,run=it) },
                            onAppend?.let { GlassMenuAction("Play After",NeoActionIcons.Queue,run=it) },
                            onEdit?.let { GlassMenuAction("Edit Tags",NeoActionIcons.Edit,run=it) },
                            onRename?.let { GlassMenuAction("Rename Playlist",NeoActionIcons.Edit,run=it) },
                            onCover?.let { GlassMenuAction("Change cover art",NeoActionIcons.Album,run=it) },
                            onDelete?.let { GlassMenuAction("Delete",NeoActionIcons.Trash,true,it) }))
                }
            }
        }
        fixMessage?.let { message ->
            Text(message, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp, start = 24.dp, end = 24.dp)
                .liquidGlass(RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 10.dp).testTag("collection_fix_status"),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (bio) com.neoplayer.app.ui.components.NativeAlertDialog(onDismissRequest = { bio = false }, title = { Text(title) }, text = { Text(profile?.bioSummary?.takeIf { it.isNotBlank() } ?: "No biography is cached for this artist. Refresh to check available metadata.") },
        confirmButton = { TextButton(onClick = { bio = false }) { Text("Done") } })
}

@Composable
private fun DetailCircle(icon: ImageVector, description: String, size: androidx.compose.ui.unit.Dp, navigation: Boolean = false, onClick: () -> Unit) {
    val navGlass = if (!LocalNeoTheme.current.isDark) Color.White.copy(alpha = 0.65f) else Color(0xFF1E1E22).copy(alpha = 0.45f)
    IconButton(onClick=onClick,modifier=Modifier.size(size.coerceAtLeast(48.dp))) {
        Box(Modifier.size(if(navigation) size.coerceAtMost(42.dp) else 42.dp).liquidGlass(CircleShape,
            borderWidth=androidx.compose.ui.unit.Dp.Hairline,rimTopAlpha=.28f,backdropBlur=24f)
            .then(if(navigation) Modifier.background(navGlass,CircleShape) else Modifier),contentAlignment=Alignment.Center) {
            Icon(icon,description,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurface)
        }
    }
}
