package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TrackEntity
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.liquidGlass

@Composable
fun NeoDrawerContent(
    currentTrack: TrackEntity?,
    libraryCount: Int,
    queueCount: Int,
    unreadRadarCount: Int,
    themeMode: ThemeMode,
    activeRouteKey: String,
    onClose: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onImportFolders: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onNavigateStats: () -> Unit,
    onNavigateRadar: () -> Unit,
    onOpenLyrics: () -> Unit,
    onScanMedia: () -> Unit,
    onNavigateSettings: () -> Unit,
    onShowAbout: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit
) {
    val neo = LocalNeoTheme.current

    ModalDrawerSheet(
        modifier = Modifier.width(300.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        drawerContentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeoAlbumArtwork(
                    artworkUri = currentTrack?.artworkUri,
                    seed = currentTrack?.album ?: "Neo Player",
                    modifier = Modifier.size(44.dp),
                    cornerRadius = 12.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTrack?.title ?: "Neo Player",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentTrack?.artist ?: "Hi-Fi Local Studio",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Menu")
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrawerRowItem(
                    icon = Icons.Filled.LibraryMusic,
                    label = "Library",
                    badgeText = libraryCount.takeIf { it > 0 }?.toString(),
                    selected = activeRouteKey == "library",
                    onClick = { onClose(); onNavigateLibrary() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.FolderOpen,
                    label = "Folders / Import",
                    onClick = { onClose(); onImportFolders() }
                )
                DrawerRowItem(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    label = "Playing queue",
                    badgeText = queueCount.takeIf { it > 0 }?.toString(),
                    onClick = { onClose(); onOpenQueue() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.Equalizer,
                    label = "Equalizer",
                    onClick = { onClose(); onOpenEqualizer() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.BarChart,
                    label = "Listening stats",
                    selected = activeRouteKey == "stats",
                    onClick = { onClose(); onNavigateStats() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.Radar,
                    label = "Music Radar",
                    badgeText = if (unreadRadarCount > 9) "9+" else unreadRadarCount.takeIf { it > 0 }?.toString(),
                    badgeHighlighted = unreadRadarCount > 0,
                    selected = activeRouteKey == "discover",
                    onClick = { onClose(); onNavigateRadar() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.Lyrics,
                    label = "Lyrics",
                    onClick = { onClose(); onOpenLyrics() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.Search,
                    label = "Scan media",
                    onClick = { onClose(); onScanMedia() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.Settings,
                    label = "Settings",
                    selected = activeRouteKey == "settings",
                    onClick = { onClose(); onNavigateSettings() }
                )
                DrawerRowItem(
                    icon = Icons.Filled.Info,
                    label = "About",
                    onClick = { onClose(); onShowAbout() }
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf(
                    Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                    Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                    Triple(ThemeMode.SYSTEM, "System", Icons.Filled.Smartphone)
                ).forEach { (mode, label, icon) ->
                    val selected = themeMode == mode
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                            )
                            .clickable { onSelectThemeMode(mode) }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            modifier = Modifier.size(14.dp),
                            tint = if (selected) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerRowItem(
    icon: ImageVector,
    label: String,
    badgeText: String? = null,
    badgeHighlighted: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val neo = LocalNeoTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) neo.palette.accent.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
            modifier = Modifier.weight(1f)
        )
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (badgeHighlighted) neo.palette.accent else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (badgeHighlighted) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
