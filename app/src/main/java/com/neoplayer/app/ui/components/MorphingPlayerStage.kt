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
    pills: @Composable () -> Unit,
    wideProgress: Float = 0f,
    horizontalInset: Dp = 0.dp,
    scrimBottomInset: Dp = 0.dp,
    scrimLeftInset: Dp = 0.dp,
    scrimRightInset: Dp = 0.dp,
    controlScrim: @Composable () -> Unit = {}
) {
    val lightLyrics=com.neoplayer.app.ui.theme.LocalPlaybackForeground.current?.deepInk==true
    Layout(modifier = modifier, content = {
        Box { artwork() }
        Box { metadata() }
        Box { lyrics() }
        Box { controls() }
        Box { pills() }
        Box { controlScrim() }
    }) { slots, constraints ->
        val fullWidth = constraints.maxWidth
        val edge = horizontalInset.roundToPx().coerceIn(0, fullWidth / 2)
        val w = fullWidth - edge * 2
        val h = constraints.maxHeight
        val p = progress.coerceIn(0f, 1f)
        val wide = wideProgress.coerceIn(0f, 1f)
        fun blend(a: Int, b: Int, fraction: Float) = (a + (b - a) * fraction).roundToInt()
        fun mix(a: Int, b: Int) = blend(a, b, p)
        fun across(a: Int, b: Int) = blend(a, b, wide)
        val gap = across(12.dp.roundToPx(), if (h < 420.dp.roundToPx()) 4.dp.roundToPx() else 12.dp.roundToPx())
        val narrowWidth = minOf(w, 388.dp.roundToPx())
        val narrowX = (w - narrowWidth) / 2
        val columnGap = 28.dp.roundToPx().coerceAtMost(w)
        val columnsWidth = (w - columnGap).coerceAtLeast(0)
        val leftWidth = (columnsWidth * 0.42f).roundToInt()
            .coerceIn(minOf(280.dp.roundToPx(), columnsWidth), minOf(500.dp.roundToPx(), columnsWidth))
        val rightX = leftWidth + columnGap
        val rightWidth = (w - rightX).coerceAtLeast(0)
        val halfWidth = columnsWidth / 2
        val widePlayerWidth = mix(halfWidth, leftWidth)
        val playerWidth = across(narrowWidth, widePlayerWidth)
        val widePlayerX = mix(w - halfWidth, 0)
        fun width(width: Int, height: Int = h) = Constraints(minWidth = width, maxWidth = width, maxHeight = height)
        val pill = slots[4].measure(width(playerWidth))
        val inset = across(mix(0, 60.dp.roundToPx().coerceAtMost(narrowWidth)), 0)
        val header = slots[1].measure(width((playerWidth - inset).coerceAtLeast(0)))
        val lyricControlHeight = (h - pill.height - max(48.dp.roundToPx(), header.height) - gap * 2).coerceAtLeast(0)
        // Reserve artwork even in short landscape. The existing transport's scroll container is
        // an escape hatch for extreme multi-window/font sizes, never the artwork or lyric pane.
        val minimumArt = if (h < 360.dp.roundToPx()) 48.dp.roundToPx() else 64.dp.roundToPx()
        val wideLyricControlHeight = (h - pill.height - header.height - minimumArt - gap * 3).coerceAtLeast(0)
        // The standard wide header sits below the floating options button. Unlike lyrics mode,
        // artwork has its own half and does not consume any of the transport's vertical budget.
        val chromeClearance = 48.dp.roundToPx().coerceAtMost(h)
        val wideAlbumControlHeight = (h - chromeClearance - pill.height - header.height - gap * 2).coerceAtLeast(0)
        val wideControlHeight = mix(wideAlbumControlHeight, wideLyricControlHeight)
        val transport = slots[3].measure(width(playerWidth, across(mix(h, lyricControlHeight), wideControlHeight)))
        val hero = minOf(heroSize.roundToPx(), narrowWidth,
            (h - header.height - transport.height - pill.height - gap * 3).coerceAtLeast(0))
        val thumbnail = minOf((if(lightLyrics) 40.dp else 48.dp).roundToPx(), narrowWidth, h)
        val lyricArt = minOf(300.dp.roundToPx(), (leftWidth * 0.72f).roundToInt(),
            (h - header.height - transport.height - pill.height - gap * 3).coerceAtLeast(0))
        val albumArt = minOf(600.dp.roundToPx(), (halfWidth - 32.dp.roundToPx()).coerceAtLeast(0),
            (h - 96.dp.roundToPx()).coerceAtLeast(0))
        val wideArt = mix(albumArt, lyricArt)
        val side = across(mix(hero, thumbnail), wideArt)
        val art = slots[0].measure(Constraints.fixed(side, side))
        val mainHeight = hero + header.height + transport.height + pill.height + gap * 3
        val mainTop = ((h - mainHeight) / 2).coerceAtLeast(0)
        val lyricTop = ((h - lyricArt - header.height - transport.height - pill.height - gap * 3) / 2).coerceAtLeast(0)
        val albumGroupTop = max(chromeClearance, (h - header.height - transport.height - pill.height - gap * 2) / 2)
        val artX = across(narrowX + mix((narrowWidth - hero) / 2, 0), mix((halfWidth - albumArt) / 2, (leftWidth - lyricArt) / 2))
        val artY = across(mix(mainTop, 0), mix((h - albumArt) / 2, lyricTop))
        val headerY = across(mix(mainTop + hero + gap, ((max(thumbnail, header.height) - header.height) / 2)),
            mix(albumGroupTop, lyricTop + lyricArt + gap))
        val pillY = across(mix(mainTop + mainHeight - pill.height, h - pill.height), h - pill.height).coerceAtLeast(0)
        val controlsY = across(mix(mainTop + hero + header.height + gap * 2, h - pill.height - gap - transport.height),
            mix(albumGroupTop + header.height + gap, h - pill.height - gap - transport.height)).coerceAtLeast(0)
        val narrowLyricY = (max(artY + art.height, headerY + header.height) + gap).coerceAtMost(h)
        val lyricY = across(narrowLyricY, 0)
        val lyricHeight = across((pillY - gap - narrowLyricY).coerceAtLeast(0), h)
        val viewport = slots[2].measure(Constraints.fixed(across(narrowWidth, rightWidth), lyricHeight))
        val scrimHeight = max((h * 0.38f).roundToInt(), h - controlsY + 48.dp.roundToPx()).coerceIn(0, h)
        val bottomExtra = scrimBottomInset.roundToPx().coerceAtLeast(0)
        val leftExtra = scrimLeftInset.roundToPx().coerceAtLeast(0)
        val rightExtra = scrimRightInset.roundToPx().coerceAtLeast(0)
        val scrim = slots[5].measure(Constraints.fixed(fullWidth + leftExtra + rightExtra, scrimHeight + bottomExtra))
        layout(fullWidth, h) {
            // Physical left/right as requested; lyric text itself still respects its script's direction.
            viewport.place(edge + across(narrowX, rightX), lyricY)
            scrim.place(-leftExtra, h - scrimHeight)
            art.place(edge + artX, artY)
            header.place(edge + across(narrowX, widePlayerX) + inset, headerY)
            transport.place(edge + across(narrowX, widePlayerX), controlsY)
            pill.place(edge + across(narrowX, widePlayerX), pillY)
        }
    }
}

/** Use actual window constraints, not device orientation or a font-adjusted height heuristic.
 * Narrow split-screen windows retain the portrait presentation even on landscape tablets.
 */
internal fun useWidePlayerLayout(width: Dp, height: Dp): Boolean =
    width >= 840.dp || (width >= 600.dp && width > height)

/** Float chrome above the two-column view; portrait still reserves its measured bar height.
 * The left artwork is horizontally inset beyond the chevron and the right pane has edge fades.
 */
@Composable
internal fun PlayerChromeLayout(
    wideProgress: Float, modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit, content: @Composable () -> Unit
) {
    Layout(modifier = modifier, content = {
        Box { topBar() }
        Box { content() }
    }) { slots, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val chrome = slots[0].measure(Constraints(maxWidth = width, minWidth = width, maxHeight = height))
        val top = (chrome.height * (1f - wideProgress.coerceIn(0f, 1f))).roundToInt()
        val body = slots[1].measure(Constraints.fixed(width, (height - top).coerceAtLeast(0)))
        layout(width, height) {
            body.placeRelative(0, top)
            chrome.placeRelative(0, 0)
        }
    }
}
