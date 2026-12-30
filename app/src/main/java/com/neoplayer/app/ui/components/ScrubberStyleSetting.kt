package com.neoplayer.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ScrubberSegment(selected: ScrubberStyle,onSelect: (ScrubberStyle)->Unit) {
    val ink=MaterialTheme.colorScheme.onSurface
    val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
    val duration=if(com.neoplayer.app.ui.theme.LocalNeoTheme.current.reducedMotion) 0 else 180
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal=12.dp),horizontalArrangement=Arrangement.SpaceBetween) {
        Text("Scrubber",Modifier.padding(vertical=14.dp),style=MaterialTheme.typography.bodyLarge)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.widthIn(max=(164f*scale).dp).fillMaxWidth().heightIn(min=48.dp),contentAlignment=androidx.compose.ui.Alignment.Center) {
            val cell=maxWidth/2
            val offset by androidx.compose.animation.core.animateDpAsState(if(selected==ScrubberStyle.CLASSIC) 0.dp else cell,
                androidx.compose.animation.core.tween(duration),label="scrubberSegmentThumb")
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height((28f*scale.coerceAtLeast(1f)).dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(ink.copy(alpha=.1f))) {
                androidx.compose.foundation.layout.Box(Modifier.offset(x=offset).width(cell).fillMaxHeight().padding(2.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(ink.copy(alpha=.18f)))
                androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                    ScrubberStyle.entries.forEach { style ->
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f).fillMaxHeight()
                            .selectable(selected==style,onClick={onSelect(style)},role=androidx.compose.ui.semantics.Role.RadioButton)
                            .testTag("scrubber_style_${style.name.lowercase()}"),contentAlignment=androidx.compose.ui.Alignment.Center) {
                            Text(style.label,style=MaterialTheme.typography.labelMedium,color=ink)
                        }
                    }
                }
            }
        }
    }
}
