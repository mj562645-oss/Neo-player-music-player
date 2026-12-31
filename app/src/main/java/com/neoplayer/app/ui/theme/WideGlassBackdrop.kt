package com.neoplayer.app.ui.theme

import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/** Record only the shared ambient background, never the foreground hierarchy (no feedback loop).
 * Visible glass surfaces sample that one layer at their real root coordinates. Text is drawn after
 * the sample, so a surface's 30px blur cannot soften its controls. No bitmap copies/readbacks.
 */
internal class WideGlassBackdrop(val layer: GraphicsLayer) {
    var recording: Boolean = false
    var origin by mutableStateOf(Offset.Zero)
    var screenOrigin by mutableStateOf(Offset.Zero)
}
internal fun supportsWideGlassSampling(sdk: Int): Boolean = sdk >= Build.VERSION_CODES.S

internal val LocalWideGlassBackdrop = staticCompositionLocalOf<WideGlassBackdrop?> { null }

internal fun Modifier.recordWideGlassBackdrop(backdrop: WideGlassBackdrop?, underlay: WideGlassBackdrop? = null, drawLiveContent: Boolean = false): Modifier =
    if (backdrop == null) this else this
        .onGloballyPositioned { backdrop.origin = it.positionInRoot(); backdrop.screenOrigin = it.localToScreen(Offset.Zero) }
        .drawWithContent {
            if(!drawContext.canvas.nativeCanvas.isHardwareAccelerated) { drawContent(); return@drawWithContent }
            if (backdrop.recording) { drawContent(); return@drawWithContent }
            backdrop.recording = true
            try { backdrop.layer.record {
                // Lyric blur needs an opaque snapshot of art + text. Blurring transparent text
                // alone would leave the original sharp glyphs visible through its empty pixels.
                // The underlay is the already recorded artwork, never this layer or controls.
                if (underlay != null && underlay !== backdrop) {
                    translate(underlay.origin.x - backdrop.origin.x, underlay.origin.y - backdrop.origin.y) {
                        drawLayer(underlay.layer)
                    }
                }
                this@drawWithContent.drawContent()
            }
            } finally { backdrop.recording = false }
            if (drawLiveContent) drawContent() else drawLayer(backdrop.layer)
        }

internal fun Modifier.sampleWideGlassBackdrop(radius: Float = 32f, saturation: Float = 1.6f, contrast: Float = 1f): Modifier = composed {
    val backdrop = LocalWideGlassBackdrop.current
    if (backdrop == null || !supportsWideGlassSampling(Build.VERSION.SDK_INT)) this else {
        val sample = rememberGraphicsLayer()
        var origin by remember { mutableStateOf(Offset.Zero) }
        sample.renderEffect = remember(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
        sample.colorFilter = remember(saturation, contrast) { ColorFilter.colorMatrix(ColorMatrix().apply {
            setToSaturation(saturation)
            for (row in 0..2) {
                for (col in 0..3) values[row * 5 + col] *= contrast
                values[row * 5 + 4] = 128f * (1f - contrast)
            }
        }) }
        this.onGloballyPositioned { origin = it.positionInRoot() }.drawWithContent {
            if(!drawContext.canvas.nativeCanvas.isHardwareAccelerated) { drawContent(); return@drawWithContent }
            sample.record {
                translate(backdrop.origin.x - origin.x, backdrop.origin.y - origin.y) { drawLayer(backdrop.layer) }
            }
            drawLayer(sample)
            drawContent()
        }
    }
}
