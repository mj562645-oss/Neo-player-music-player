package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * How long the intro takes. Small on purpose: this is a lap of polish while the library reads its
 * first frame behind it, not a loading screen with a progress bar.
 */
object IntroTiming {
    /** Time for the mark to draw itself in. */
    const val DRAW_MS = 620
    /** How long the finished mark is held. */
    const val HOLD_MS = 460
    /** Total, including the dissolve. */
    const val TOTAL_MS = DRAW_MS + HOLD_MS + 380
}

/** Tag on the intro overlay, so UI tests can wait it out instead of racing it. */
const val INTRO_TEST_TAG = "intro_overlay"

/**
 * The launch intro: the Neo mark drawing itself, then dissolving into the app.
 *
 * Drawn in a [Canvas] rather than from a bitmap so it stays crisp at every density, follows the
 * listener's accent colour, and costs one composable instead of a set of assets.
 */
@Composable
fun NeoIntro(
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFFFF2D55),
    onFinished: () -> Unit
) {
    val drawProgress = remember { Animatable(0f) }
    val markAlpha = remember { Animatable(1f) }
    val veilAlpha = remember { Animatable(1f) }
    val finished = rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        drawProgress.animateTo(1f, tween(IntroTiming.DRAW_MS, easing = LinearEasing))
        delay(IntroTiming.HOLD_MS.toLong())
        // The mark fades a beat before the veil does, so the hand-off is a dissolve rather than a
        // panel being lifted away.
        markAlpha.animateTo(0f, tween(180))
        veilAlpha.animateTo(0f, tween(260))
        finished.value()
    }

    val bg = Color(0xFF0B0F18)
    val ink = Color(0xFFF6F7FB)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(INTRO_TEST_TAG)
            .semantics { contentDescription = "Neo Player is starting" }
            .background(bg.copy(alpha = veilAlpha.value))
    ) {
        // One soft bloom behind the mark so the navy is not perfectly flat. Very low contrast on
        // purpose - a launch should be calm.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.10f * veilAlpha.value), Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }

        Canvas(
            modifier = Modifier
                .align(Alignment.Center)
                .size(120.dp)
        ) {
            val unit = size.minDimension
            val stroke = unit * 0.072f
            val progress = drawProgress.value.coerceIn(0f, 1f)
            val alpha = markAlpha.value * veilAlpha.value
            val markColor = ink.copy(alpha = alpha)
            val accentColor = accent.copy(alpha = alpha)

            // Same geometry as the launcher icon, so the icon and the intro are visibly the same
            // mark rather than two people's guesses at a logo.
            val x0 = unit * 0.365f
            val x1 = unit * 0.635f
            val y0 = unit * 0.315f
            val y1 = unit * 0.685f

            fun segment(from: Offset, to: Offset, portion: Float) {
                if (portion <= 0f) return
                drawLine(
                    color = markColor,
                    start = from,
                    end = Offset(
                        from.x + (to.x - from.x) * portion,
                        from.y + (to.y - from.y) * portion
                    ),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }

            // Left stem, diagonal, right stem - traced the way the mark reads.
            segment(Offset(x0, y1), Offset(x0, y0), (progress / 0.34f).coerceIn(0f, 1f))
            segment(Offset(x0, y0), Offset(x1, y1), ((progress - 0.34f) / 0.36f).coerceIn(0f, 1f))
            segment(Offset(x1, y1), Offset(x1, y0), ((progress - 0.70f) / 0.30f).coerceIn(0f, 1f))

            // The accent dot lands last, with a faint ring that expands away from it.
            val dotP = ((progress - 0.86f) / 0.14f).coerceIn(0f, 1f)
            if (dotP > 0f) {
                val dotCenter = Offset(unit * 0.735f, unit * 0.345f)
                val dotRadius = unit * 0.032f
                val landed = 0.6f + 0.4f * dotP
                drawCircle(
                    color = accentColor,
                    radius = dotRadius * landed,
                    center = dotCenter
                )
                if (dotP < 1f) {
                    drawCircle(
                        color = accentColor.copy(alpha = alpha * (1f - dotP) * 0.5f),
                        radius = dotRadius * (1f + 1.6f * dotP),
                        center = dotCenter,
                        style = Stroke(width = unit * 0.006f)
                    )
                }
            }
        }
    }
}

/**
 * Shows the intro once per launch, on top of the already-composed app.
 *
 * Drawing over the shell matters: the library is reading its first frame underneath while the intro
 * plays, so the intro costs the listener nothing and the first screen is never a spinner waiting for
 * an animation.
 */
@Composable
fun IntroHost(
    accent: Color = Color(0xFFFF2D55),
    content: @Composable () -> Unit
) {
    var showIntro by remember { mutableStateOf(true) }
    Box(modifier = Modifier.fillMaxSize()) {
        content()
        if (showIntro) {
            NeoIntro(accent = accent, onFinished = { showIntro = false })
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0F18)
@Composable
private fun NeoIntroPreview() {
    NeoIntro(onFinished = {})
}
