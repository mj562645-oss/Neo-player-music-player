package com.neoplayer.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.neoplayer.app.ui.components.WideLibrarySection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.NeoGeneratedMix
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.*

@Composable
internal fun EditorialHomeHeader(collapsed: Boolean, wide: Boolean, playing: Boolean, onLive: () -> Unit,
    onMenu: () -> Unit, onNotifications: () -> Unit, unread: Int) {
    val neo = LocalNeoTheme.current
    val progress by animateFloatAsState(if (collapsed) 1f else 0f, tween(if (neo.reducedMotion) 0 else 260), label = "editorialHeaderCollapse")
    Column(Modifier.fillMaxWidth().then(if (collapsed) Modifier.liquidGlass(RoundedCornerShape(0.dp)) else Modifier)
        .testTag("home_editorial_header")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = (16f - 6f * progress).dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Home", fontSize = (34f - 12f * progress).sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp, color = MaterialTheme.colorScheme.autoInk, maxLines = 1,
                modifier = Modifier.weight(1f).testTag("home_editorial_title"))
            Row(Modifier.liquidGlass(RoundedCornerShape(50)).clickable(onClick = onLive).padding(10.dp).testTag("home_live_pill"),
                verticalAlignment = Alignment.CenterVertically) {
                LiveEqualizerBars(playing, Modifier.height(12.dp), barWidth = 2.dp)
                Text(" LIVE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            if (!wide) {
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onMenu, modifier = Modifier.size(38.dp).liquidGlass(CircleShape).testTag("open_drawer_button")) {
                    Icon(Icons.Filled.Menu, "Open Menu", Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                BadgedBox(badge = { if (unread > 0) Badge(containerColor = neo.activeAccent) { Text(if (unread > 9) "9+" else "$unread") } }) {
                    IconButton(onClick = onNotifications, modifier = Modifier.size(38.dp).liquidGlass(CircleShape).testTag("radar_bell_button")) {
                        Icon(Icons.Filled.Notifications, "Radar Notifications", Modifier.size(18.dp))
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.autoInk.copy(alpha = 0.08f))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun FeaturedNeoCarousel(mixes: List<NeoGeneratedMix>, tracks: List<TrackEntity>, onPlay: (List<TrackEntity>, Int) -> Unit) {
    // Real curator output only. If no generated mixes exist, expose an honest local collection.
    val features = remember(mixes, tracks) { mixes.ifEmpty { listOf(NeoGeneratedMix("local", "Your music, rediscovered", "LOCAL",
        "A fresh moment with the songs in your library.", "Local Files", tracks.take(25))) } }
    Column {
        Text("Featured for You", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val state = rememberLazyListState()
            val width = (maxWidth * 0.62f).coerceAtLeast(180.dp)
            LazyRow(state = state, flingBehavior = rememberSnapFlingBehavior(state), contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.testTag("home_featured_carousel")) {
                items(features, key = { it.id }) { mix ->
                    Column(Modifier.width(width)) {
                        Text(mix.moodCategory.ifBlank { "Your library" }.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp), maxLines = 1)
                        Box(Modifier.fillMaxWidth().aspectRatio(0.75f).liquidGlass(RoundedCornerShape(24.dp))
                            .clickable(enabled = mix.tracks.isNotEmpty()) { onPlay(mix.tracks, 0) }.testTag("home_feature_${mix.id}")) {
                            NeoAlbumArtwork(mix.tracks.firstOrNull()?.artworkUri, mix.title, Modifier.matchParentSize(), cornerRadius = 24.dp)
                            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f)))))
                            Text("NEO MIX", Modifier.padding(14.dp).liquidGlass(RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
                                color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().liquidGlass(RoundedCornerShape(0.dp)).padding(16.dp)) {
                                Text(mix.title, fontSize = 25.sp, lineHeight = 28.sp, color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(8.dp))
                                Text(mix.description, fontSize = 13.sp, color = Color(0xFF9898A2), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Navigation destinations, not the removed All/Music/category content filter. */
@Composable
internal fun EditorialHomeCategories(selected: WideLibrarySection, onSelect: (WideLibrarySection) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        .testTag("home_navigation_strip")) {
        WideLibrarySection.entries.forEach { section ->
            TextButton(onClick = { onSelect(section) }, modifier = Modifier.semantics { this.selected = selected == section }
                .testTag("home_destination_${section.name}")) {
                Text(section.title, color = if (selected == section) LocalNeoTheme.current.activeAccent else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
