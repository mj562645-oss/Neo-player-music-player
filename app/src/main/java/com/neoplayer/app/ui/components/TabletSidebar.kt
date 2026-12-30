package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.theme.*

/** Tablet navigation is persistent; it never opens a second mobile drawer. */
@Composable
internal fun TabletSidebar(active: String, unread: Int, theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit, onNavigate: (String) -> Unit,
    onEqualizer: () -> Unit, onSettings: () -> Unit) {
    val neo = LocalNeoTheme.current
    val accent = Color(0xFFFA2D48)
    var libraryExpanded by rememberSaveable { mutableStateOf(true) }
    var playlistsExpanded by rememberSaveable { mutableStateOf(true) }
    val surface = if (neo.isDark) Color(0xFF16161A) else Color.White
    Column(Modifier.width(270.dp).fillMaxHeight()
        .liquidGlass(RoundedCornerShape(0.dp), style = GlassStyle.FROSTED, smokeAlpha = 0.78f, backdropBlur = 36f, backdropSaturation = 1.6f)
        .background(surface.copy(alpha = 0.78f))
        .drawBehind { drawLine(Color.White.copy(alpha = 0.12f), Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, size.height), 1f) }
        .navigationBarsPadding().padding(horizontal = 14.dp).testTag("tablet_sidebar")) {
        @Composable fun entry(key: String, label: String, icon: ImageVector, badge: Boolean = false) {
            val chosen = active == key
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(if (chosen) accent.copy(alpha = 0.16f) else Color.Transparent)
                .semantics { selected = chosen }.clickable(role = Role.Tab) { onNavigate(key) }
                .padding(horizontal = 12.dp, vertical = 11.dp).testTag("tablet_nav_$key"), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(20.dp), tint = if (chosen) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(label, Modifier.weight(1f), fontSize = 15.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (chosen) accent else MaterialTheme.colorScheme.onSurface)
                if (badge && unread > 0) Badge(containerColor = accent, contentColor = Color.White) { Text(if (unread > 9) "9+" else "$unread") }
            }
        }
        @Composable fun group(label: String, expanded: Boolean, onToggle: () -> Unit) {
            TextButton(onClick = onToggle, modifier = Modifier.fillMaxWidth().testTag("tablet_group_$label")) {
                Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    if (expanded) "Collapse $label" else "Expand $label", Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 16.dp)) {
            entry("search", "Search", Icons.Filled.Search)
            entry("home", "Home", Icons.Filled.Home)
            entry("library", "Library", Icons.Filled.LibraryMusic)
            entry("radar", "Music Radar", Icons.Filled.Radar, true)
            Spacer(Modifier.height(14.dp))
            group("Library", libraryExpanded) { libraryExpanded = !libraryExpanded }
            if (libraryExpanded) {
                entry("pins", "Pins", Icons.Filled.PushPin)
                entry("added", "Recently Added", Icons.Filled.Schedule)
                entry("tracks", "Tracks", Icons.Filled.MusicNote)
                entry("albums", "Albums", Icons.Filled.Album)
                entry("artists", "Artists", Icons.Filled.People)
                entry("folders", "Folders / Import", DrawerGlyphs.FolderPlus)
                entry("downloads", "Downloads", Icons.Filled.Download)
                entry("stats", "Listening Stats", Icons.Filled.BarChart)
            }
            group("Playlists", playlistsExpanded) { playlistsExpanded = !playlistsExpanded }
            if (playlistsExpanded) {
                entry("playlists", "All Playlists", Icons.Filled.PlaylistPlay)
                entry("mixes", "Made For You · By Neo", Icons.Filled.AutoAwesome)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
        // Footer may wrap at large font sizes rather than stealing width from the main canvas.
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))) {
                ThemeMode.entries.forEach { mode ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (theme == mode) accent.copy(alpha = 0.18f) else Color.Transparent)
                        .semantics { selected = theme == mode }.clickable { onTheme(mode) }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text(mode.label, fontSize = 11.sp, color = if (theme == mode) accent else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            IconButton(onClick = onEqualizer, modifier = Modifier.size(40.dp)) { Icon(DrawerGlyphs.Faders, "Equalizer", Modifier.size(20.dp)) }
            IconButton(onClick = onSettings, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.Settings, "Settings", Modifier.size(20.dp)) }
        }
    }
}
