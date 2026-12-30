package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.autoInk
import com.neoplayer.app.ui.theme.readableSp
import com.neoplayer.app.ui.theme.LocalScreenMetrics

@Composable
fun TopSearchHeader(
    unreadRadarCount: Int,
    isMusicPlaying: Boolean = false,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenRadarAlerts: () -> Unit,
    modifier: Modifier = Modifier,
    showMenu: Boolean = true,
    showNotifications: Boolean = true,
    includeStatusBarInsets: Boolean = true,
    onOpenProfile: () -> Unit = onOpenDrawer
) {
    val neo = LocalNeoTheme.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (includeStatusBarInsets) Modifier.statusBarsPadding() else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 980.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showMenu) Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha=.12f))
                    .clickable(onClick = onOpenDrawer)
                    .testTag("open_drawer_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "Open Menu",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(19.dp)
                )
            }

            if (showMenu) Spacer(Modifier.width(10.dp))

            Row(
                modifier = Modifier
                    .weight(1f)
                    // Grows with the system font size: a fixed 44dp bar clipped the placeholder
                    // and the typed query as soon as the user raised their text size.
                    .height(LocalScreenMetrics.current.rowHeight(36.dp))
                    .clip(RoundedCornerShape(10.dp)).background(if(neo.isDark) androidx.compose.ui.graphics.Color(0xFF1C1C1E) else androidx.compose.ui.graphics.Color(0xFFEEEEF0))
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 16.dp)
                    .testTag("top_search_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "Search your music",
                    maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = onOpenAudioOutput,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cast,
                        contentDescription = "Audio Output Device",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (showNotifications) {
            Spacer(Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(44.dp)
.clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha=.12f))
                    .clickable(onClick = onOpenRadarAlerts)
                    .testTag("radar_bell_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = "Radar Notifications",
                    tint = if (isMusicPlaying) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(19.dp)
                )
                if (unreadRadarCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-1).dp, y = 1.dp)
                            .clip(CircleShape)
                            .background(com.neoplayer.app.ui.theme.LocalNeoTheme.current.activeAccent)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (unreadRadarCount > 9) "9+" else unreadRadarCount.toString(),
                            color = MaterialTheme.colorScheme.autoInk,
                            fontSize = readableSp(9f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (isMusicPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-3).dp, y = 3.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(neo.activeAccent)
                    )
                }
            }
            }
            if (com.neoplayer.app.ui.screens.LocalListenerProfile.current != null) {
                com.neoplayer.app.ui.screens.ProfileAvatar(com.neoplayer.app.ui.screens.LocalListenerProfile.current, 36.dp,
                    Modifier.clickable(onClick = onOpenProfile).testTag("header_profile_avatar"))
            }
        }
    }
}
