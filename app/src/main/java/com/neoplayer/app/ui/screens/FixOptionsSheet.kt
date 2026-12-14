package com.neoplayer.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.autoInk
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.readableType

/**
 * What a long press on the fix button opens.
 *
 * The tap already does the fix, so this is only the two things a tap cannot express: undoing a fix
 * that just went wrong, and searching by hand when the catalogue did not find the right song. It is
 * deliberately short - three rows, no scrolling - because it exists to get someone out of trouble,
 * not to be a settings page.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FixOptionsSheet(
    track: TrackEntity?,
    canUndo: Boolean,
    isFixing: Boolean,
    onFixNow: () -> Unit,
    onSearchManually: () -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Fix this song",
                style = readableType(17f, FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = track?.let { "${it.title} — ${it.artist}" }
                    ?: "Nothing is playing right now.",
                style = readableType(12.5f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(2.dp))

            FixOptionRow(
                icon = Icons.Filled.AutoFixHigh,
                title = if (isFixing) "Fixing…" else "Fix automatically",
                subtitle = "Look the song up on Apple Music, then Deezer, and write the tags",
                enabled = track != null && !isFixing,
                accent = true,
                onClick = onFixNow,
                modifier = Modifier.testTag("fix_sheet_auto")
            )
            FixOptionRow(
                icon = Icons.Filled.Search,
                title = "Search manually",
                subtitle = "Choose from every matching edition, then apply the one that is right",
                enabled = track != null && !isFixing,
                onClick = onSearchManually,
                modifier = Modifier.testTag("fix_sheet_search")
            )
            FixOptionRow(
                icon = Icons.Filled.Undo,
                title = "Undo last fix",
                // Said plainly, because it is the one row that is often disabled and a disabled
                // control with no explanation reads like a bug.
                subtitle = if (canUndo) {
                    "Put this song's tags back the way they were"
                } else {
                    "Nothing to undo yet — this song has not been fixed in this session"
                },
                enabled = canUndo,
                onClick = onUndo,
                modifier = Modifier.testTag("fix_sheet_undo")
            )
        }
    }
}

@Composable
private fun FixOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    val neo = LocalNeoTheme.current
    val ink = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(16.dp), elevated = enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> ink
                accent -> neo.activeAccent
                else -> MaterialTheme.colorScheme.autoInk.copy(alpha = 0.90f)
            },
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                style = readableType(13.5f, FontWeight.SemiBold),
                color = ink
            )
            Text(
                text = subtitle,
                style = readableType(11.5f),
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                }
            )
        }
    }
}
