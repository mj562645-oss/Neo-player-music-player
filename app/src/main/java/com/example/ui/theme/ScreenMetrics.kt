package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * One description of how cramped the current window is.
 *
 * Neo used to decide "is this a small phone?" separately in every screen, which is how a layout
 * ends up tight on Settings but overflowing on Now Playing. Screens now read this instead and get
 * the same answer everywhere.
 *
 * [factor] shrinks type and fixed component sizes a little on short/narrow devices. It is
 * deliberately gentle (never below 0.90): text that is unreadable fits nowhere.
 */
data class ScreenMetrics(
    val widthDp: Int = 392,
    val heightDp: Int = 800,
    val factor: Float = 1f
) {
    /** Under ~380dp there is no room for a label plus a trailing hint on one line. */
    val compactWidth: Boolean get() = widthDp < 380

    /** Extra tight: the phones where a 48dp touch target plus padding is a real cost. */
    val veryCompactWidth: Boolean get() = widthDp < 345

    /** Short screens: the dock, now-playing art and vertical gaps all have to give something up. */
    val compactHeight: Boolean get() = heightDp < 660

    val veryCompactHeight: Boolean get() = heightDp < 560

    /** Scales a design dp size to this screen. */
    fun dp(base: Dp): Dp = (base.value * factor).dp

    /** Scales a design sp size to this screen. */
    fun sp(base: Float): TextUnit = (base * factor).sp

    /** Horizontal screen gutter: 16dp normally, 10dp when the screen is narrow. */
    val gutter: Dp get() = when {
        veryCompactWidth -> 8.dp
        compactWidth -> 12.dp
        else -> 16.dp
    }

    /** Bottom padding for a scrolling screen (dock-visible screens still add their own). */
    val screenBottomPadding: Dp get() = if (compactHeight) 20.dp else 32.dp
}

val LocalScreenMetrics = staticCompositionLocalOf { ScreenMetrics() }

/** Shortcut for screens that only need the metrics. */
val screenMetrics: ScreenMetrics
    @Composable
    @ReadOnlyComposable
    get() = LocalScreenMetrics.current

/** Builds the metrics from the real window, once per configuration change. */
@Composable
fun rememberScreenMetrics(): ScreenMetrics {
    val configuration = LocalConfiguration.current
    val width = configuration.screenWidthDp
    val height = configuration.screenHeightDp
    val widthFactor = when {
        width >= 400 -> 1f
        width >= 360 -> 0.97f
        width >= 340 -> 0.93f
        else -> 0.90f
    }
    val heightFactor = when {
        height >= 700 -> 1f
        height >= 640 -> 0.97f
        height >= 560 -> 0.94f
        else -> 0.90f
    }
    return ScreenMetrics(
        widthDp = width,
        heightDp = height,
        factor = min(widthFactor, heightFactor)
    )
}
