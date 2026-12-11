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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
            val progress = drawProgress.value.coerceIn(0f, 1f)
            val alpha = markAlpha.value * veilAlpha.value
            val markColor = ink.copy(alpha = alpha)

            // Same geometry as the launcher icon (a 108 unit viewport scaled to the canvas), so the
            // icon and the intro are visibly the same mark rather than two guesses at a logo.
            fun x(v: Float) = unit * (v / 108f)
            fun y(v: Float) = unit * (v / 108f)
            fun pt(vx: Float, vy: Float) = Offset(x(vx), y(vy))

            // The note draws the way it is written: head, then the stem up, then the flag.
            val headP = (progress / 0.30f).coerceIn(0f, 1f)
            val stemP = ((progress - 0.28f) / 0.38f).coerceIn(0f, 1f)
            val flagP = ((progress - 0.62f) / 0.38f).coerceIn(0f, 1f)

            if (headP > 0f) {
                // The head overshoots very slightly as it lands, which is what gives it a bit of
                // weight instead of just fading in.
                val headScale = if (headP >= 1f) 1f else 0.72f + 0.28f * headP
                val headCenter = pt(45f, 67f)
                val headRx = x(13.5f) * headScale
                val headRy = y(10.5f) * headScale
                drawIntoCanvas { canvas ->
                    canvas.save()
                    canvas.rotate(20f, headCenter.x, headCenter.y)
                    drawOval(
                        color = markColor.copy(alpha = alpha * headP),
                        topLeft = Offset(headCenter.x - headRx, headCenter.y - headRy),
                        size = androidx.compose.ui.geometry.Size(headRx * 2f, headRy * 2f)
                    )
                    canvas.restore()
                }
            }

            if (stemP > 0f) {
                val stemBottom = pt(59.3f, 67f)
                val stemTop = pt(59.3f, 67f - 36f * stemP)
                drawLine(
                    color = markColor,
                    start = stemBottom,
                    end = stemTop,
                    strokeWidth = x(6.6f),
                    cap = StrokeCap.Round
                )
            }

            if (flagP > 0f) {
                // The flag sweeps out from the stem: a partial polygon, clipped by the progress.
                val corners = listOf(
                    pt(56f, 31f), pt(75.5f, 40.8f), pt(71f, 52.5f), pt(56f, 45f)
                )
                val path = Path().apply {
                    moveTo(corners[0].x, corners[0].y)
                    // Interpolate the far edge so the flag appears to grow rather than pop.
                    val a = Offset(
                        corners[0].x + (corners[1].x - corners[0].x) * flagP,
                        corners[0].y + (corners[1].y - corners[0].y) * flagP
                    )
                    val b = Offset(
                        corners[0].x + (corners[2].x - corners[0].x) * flagP,
                        corners[0].y + (corners[2].y - corners[0].y) * flagP
                    )
                    lineTo(a.x, a.y)
                    lineTo(b.x, b.y)
                    lineTo(corners[3].x, corners[3].y)
                    close()
                }
                drawPath(path, markColor)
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
