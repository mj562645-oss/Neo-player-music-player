package com.neoplayer.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.ScrubberStyle

@Composable
internal fun ScrubberStyleSetting(selected: ScrubberStyle, onSelect: (ScrubberStyle) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Now Playing scrubber", style = MaterialTheme.typography.titleSmall)
        Text("Change the seek display without changing your playback position.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        // A column also accommodates large text and narrow landscape side panels without clipping.
        ScrubberStyle.entries.forEach { style ->
            FilterChip(selected = selected == style, onClick = { onSelect(style) },
                label = { Text(style.label) }, modifier = Modifier.testTag("scrubber_style_${style.name.lowercase()}"))
        }
    }
}

/** The saved CLASSIC key remains stable for existing installations; its display name is Capsule. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ScrubberSegment(selected: ScrubberStyle,onSelect: (ScrubberStyle)->Unit) {
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),
        horizontalArrangement=Arrangement.SpaceBetween,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text("Scrubber",Modifier.padding(vertical=8.dp),style=MaterialTheme.typography.bodyLarge)
        androidx.compose.material3.SingleChoiceSegmentedButtonRow {
            ScrubberStyle.entries.forEachIndexed { index,style ->
                androidx.compose.material3.SegmentedButton(selected=selected==style,onClick={onSelect(style)},
                    shape=androidx.compose.material3.SegmentedButtonDefaults.itemShape(index,2),icon={}) {
                    Text(style.label,style=MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
