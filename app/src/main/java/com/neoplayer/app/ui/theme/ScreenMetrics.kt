package com.neoplayer.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * Live height, in pixels, of the floating player dock when it is on screen - zero when it is not.
 *
 * Provided by the shell and measured from the dock itself. Any screen with its own scroll can read
 * this and reserve it at the bottom rather than guessing, which is what stops the pill from sitting
 * on top of the last row of a list.
 */
val LocalBottomBarHeight = androidx.compose.runtime.compositionLocalOf { 0 }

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
    val factor: Float = 1f,
    /**
     * The user's system font size, as a multiplier. 1.0 is the default; Android allows up to 2.0 in
     * Accessibility settings, and every screen has to survive that.
     *
     * Unlike [factor], which shrinks type to fit a cramped phone, this one **only ever grows** the
     * layout budget: it never reduces a control's tap area or clipping allowance, it increases them.
     */
    val fontScale: Float = 1f
) {
    /** Android's larger text settings. At 1.15 layouts start needing extra room, at 1.3 they must. */
    val largeFont: Boolean get() = fontScale >= 1.15f

    /** The accessibility settings where a fixed-height row will clip or a tight row will wrap. */
    val hugeFont: Boolean get() = fontScale >= 1.3f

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

    /**
     * Space a scrolling screen must leave at the bottom so its last row is not under the floating
     * player pill.
     *
     * The pill is a measured overlay, not part of the layout, so a guessed number is always wrong by
     * however much the pill grew - which at large system font sizes is a lot. [dockHeightPx] is the
     * dock's real measured height, handed to every screen through [LocalBottomBarHeight]; when no
     * dock is on screen it is zero and this is just the ordinary gutter.
     *
     * Pixels rather than dp on purpose: the dock's height already accounts for the user's font size,
     * so converting it to dp would divide that out again and under-reserve exactly where it matters.
     */
    @Composable
    fun bottomContentPadding(): Dp {
        val dockPx = LocalBottomBarHeight.current
        val dock = with(LocalDensity.current) { dockPx.toDp() }
        return dockContentClearance(dock, screenBottomPadding)
    }

    /**
     * The smallest legible type in the app.
     *
     * Badges and micro-labels were hard-coded at 8.5–10sp, which is below Material's floor and turns
     * to mush on a 4.7" screen. Callers still ask for a small size; this is the floor it can land on.
     */
    val typeFloor: Float get() = MICRO_TYPE_FLOOR_SP

    /**
     * A height that grows with the user's font size.
     *
     * A row sized `height(44.dp)` clips as soon as the system font is set above default. Anything
     * that contains text and has a fixed height should use this instead, so the box grows with the
     * words inside it.
     */
    fun rowHeight(base: Dp, grow: Float = 0.55f): Dp =
        (base.value + ((fontScale - 1f).coerceAtLeast(0f) * base.value * grow)).dp

    /** Grows a control's minimum tap size with the font setting, never shrinks it. */
    fun tapTarget(base: Dp): Dp = if (hugeFont) maxOf(base, 48.dp) else base

    companion object {
        /** Nothing in the UI may render smaller than this, per Material's type guidance. */
        const val MICRO_TYPE_FLOOR_SP: Float = 10.5f
    }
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
    // The system font size is part of "how much room do I have" too: on a 2.0 font scale the same
    // 800dp-tall screen has far less usable height than the density suggests.
    val fontScale = configuration.fontScale.coerceIn(0.85f, 2.2f)
    val height = (configuration.screenHeightDp / maxOf(1f, fontScale / 1.15f)).toInt()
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
        factor = min(widthFactor, heightFactor),
        fontScale = fontScale
    )
}

/** Minimum requested scroll tail, expanded when the measured/accessibility dock is taller. */
internal fun dockContentClearance(dock: Dp, extra: Dp = 24.dp): Dp = maxOf(160.dp, dock + extra)
