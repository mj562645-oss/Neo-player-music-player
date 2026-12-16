package com.neoplayer.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/** A single artwork, header, transport and pill bar throughout the morph; no screenshot copies or
 * duplicate players. Controls overlay the lyric viewport instead of resizing its scroll anchor.
 */
@Composable
internal fun MorphingPlayerStage(
    progress: Float,
    heroSize: Dp,
    modifier: Modifier = Modifier,
    artwork: @Composable () -> Unit,
    metadata: @Composable () -> Unit,
    lyrics: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    pills: @Composable () -> Unit
) {
    Layout(modifier = modifier, content = {
        Box { artwork() }
        Box { metadata() }
        Box { lyrics() }
        Box { controls() }
        Box { pills() }
    }) { slots, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val p = progress.coerceIn(0f, 1f)
        val gap = 12.dp.roundToPx()
        fun mix(a: Int, b: Int) = (a + (b - a) * p).roundToInt()
        fun width(width: Int) = Constraints(minWidth = width, maxWidth = width, maxHeight = h)
        val pill = slots[4].measure(width(w))
        val inset = mix(0, 60.dp.roundToPx().coerceAtMost(w))
        val header = slots[1].measure(width((w - inset).coerceAtLeast(0)))
        // Short landscape/large text: constrain the overlay below the sticky header. Its scroll
        // container keeps every transport/volume action reachable rather than covering the header.
        val lyricControlHeight = (h - pill.height - max(48.dp.roundToPx(), header.height) - gap * 2).coerceAtLeast(0)
        val transport = slots[3].measure(Constraints(minWidth = w, maxWidth = w,
            maxHeight = mix(h, lyricControlHeight)))
        val hero = minOf(heroSize.roundToPx(), w,
            (h - header.height - transport.height - pill.height - gap * 3).coerceAtLeast(0))
        val thumbnail = minOf(48.dp.roundToPx(), w, h)
        val side = mix(hero, thumbnail)
        val art = slots[0].measure(Constraints.fixed(side, side))
        val mainHeight = hero + header.height + transport.height + pill.height + gap * 3
        val mainTop = ((h - mainHeight) / 2).coerceAtLeast(0)
        val artX = mix((w - hero) / 2, 0)
        val artY = mix(mainTop, 0)
        val headerY = mix(mainTop + hero + gap, ((max(thumbnail, header.height) - header.height) / 2))
        val pillY = mix(mainTop + mainHeight - pill.height, h - pill.height).coerceAtLeast(0)
        val controlsY = mix(mainTop + hero + header.height + gap * 2, h - pill.height - gap - transport.height).coerceAtLeast(0)
        val lyricY = (max(artY + art.height, headerY + header.height) + gap).coerceAtMost(h)
        val lyricHeight = (pillY - gap - lyricY).coerceAtLeast(0)
        val viewport = slots[2].measure(Constraints.fixed(w, lyricHeight))
        layout(w, h) {
            viewport.placeRelative(0, lyricY)
            art.placeRelative(artX, artY)
            header.placeRelative(inset, headerY)
            transport.placeRelative(0, controlsY)
            pill.placeRelative(0, pillY)
        }
    }
}
