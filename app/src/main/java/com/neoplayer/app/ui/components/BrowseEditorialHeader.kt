package com.neoplayer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.theme.*

/** Open-canvas title in both scroll states. Only individual controls own surfaces;
 *  the 16dp horizontal inset is page alignment, not padding inside a header card. */
@Composable
internal fun BrowseEditorialHeader(title: String, counts: String, collapsed: Boolean, playing: Boolean,
    unread: Int, onMenu: () -> Unit, onAlerts: () -> Unit, onLive: () -> Unit,
    options: (@Composable () -> Unit)? = null) {
    val neo = LocalNeoTheme.current
    val p by animateFloatAsState(if (collapsed) 1f else 0f, tween(if (neo.reducedMotion) 0 else 220), label = "browseTitleCollapse")
    val divider = MaterialTheme.colorScheme.outline
    Row(Modifier.fillMaxWidth().then(if (collapsed) Modifier.liquidGlass(RoundedCornerShape(0.dp))
        .drawWithContent { drawContent(); drawLine(divider, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) } else Modifier).padding(horizontal = 16.dp, vertical = (12f - 5f * p).dp)
        .testTag("browse_editorial_header"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = (34f - 12f * p).sp, lineHeight = (40f - 12f * p).sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p < 0.95f) Text(counts, fontSize = 12.sp, lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (title == "Home") TextButton(onClick = onLive, modifier = Modifier.liquidGlass(CircleShape).testTag("home_live_pill"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
            LiveEqualizerBars(playing, Modifier.height(12.dp), barWidth = 2.dp, barCount = 3)
            Text(" LIVE", fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.testTag("browse_menu_button")) {
            if (options != null) options() else IconButton(onClick = onMenu,
                modifier = Modifier.size(38.dp).liquidGlass(CircleShape).testTag("library_more_button")) {
                Icon(Icons.Filled.MoreHoriz, "Library options", Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(6.dp))
        BadgedBox(badge = { if (unread > 0) Badge(containerColor = neo.activeAccent, contentColor = Color.White) { Text(if (unread > 9) "9+" else "$unread") } }) {
            Box(Modifier.testTag("browse_alerts_button")) {
                IconButton(onClick = onAlerts, modifier = Modifier.size(38.dp).liquidGlass(CircleShape).testTag("radar_bell_button")) {
                    Icon(Icons.Filled.Notifications, "Radar Notifications", Modifier.size(18.dp))
                }
            }
        }
    }
}
