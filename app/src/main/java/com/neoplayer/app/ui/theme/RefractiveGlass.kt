package com.neoplayer.app.ui.theme

import android.os.Build
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

/** Spatial displacement of the recorded backdrop, not a tint or foreground distortion.
 * Android 13+ RuntimeShader; older devices deliberately retain the ordinary glass fallback.
 * Capture excludes the popover itself, preventing recursive feedback and blurred menu text.
 */
internal fun Modifier.refractiveBackdrop(radius: Float = 24f, strength: Float = 12f): Modifier = composed {
    val source = LocalWideGlassBackdrop.current
    if (Build.VERSION.SDK_INT < 33 || source == null) sampleWideGlassBackdrop(28f)
    else refractiveApi33(source, radius, strength)
}

@RequiresApi(33)
@Composable
private fun Modifier.refractiveApi33(source: WideGlassBackdrop, radius: Float, strength: Float): Modifier {
    val layer = rememberGraphicsLayer()
    val shader = remember { RuntimeShader(REFRACTION_SHADER) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.localToScreen(Offset.Zero) }.drawWithContent {
        if(!drawContext.canvas.nativeCanvas.isHardwareAccelerated) { drawContent(); return@drawWithContent }
        shader.setFloatUniform("extent", size.width, size.height)
        shader.setFloatUniform("corner", radius.dp.toPx().coerceAtMost(size.minDimension/2))
        shader.setFloatUniform("bend", strength.dp.toPx())
        layer.renderEffect = RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader, "backdrop"),
            RenderEffect.createBlurEffect(28.dp.toPx(),28.dp.toPx(),android.graphics.Shader.TileMode.CLAMP)
        ).asComposeRenderEffect()
        layer.record {
            translate(source.screenOrigin.x-origin.x, source.screenOrigin.y-origin.y) { drawLayer(source.layer) }
        }
        drawLayer(layer)
        drawContent()
    }
}

// Rounded-rectangle signed distance gives a continuous meniscus around both straight edges
// and corners. The inward sample shift compresses/magnifies real content at the glass edge.
internal const val REFRACTION_SHADER = """
uniform shader backdrop;
uniform float2 extent;
uniform float corner;
uniform float bend;
float sd(float2 p) {
    float2 q = abs(p - extent * 0.5) - (extent * 0.5 - corner);
    return length(max(q,0.0)) + min(max(q.x,q.y),0.0) - corner;
}
half4 main(float2 p) {
    float d = sd(p);
    float2 n = normalize(float2(sd(p+float2(0.5,0.0))-sd(p-float2(0.5,0.0)),
                                sd(p+float2(0.0,0.5))-sd(p-float2(0.0,0.5)))+float2(0.00001));
    float edge = 1.0-smoothstep(0.0, min(corner,32.0), max(-d,0.0));
    float2 samplePoint = clamp(p - n * bend * edge * edge, float2(0.5),extent-float2(0.5));
    return backdrop.eval(samplePoint);
}
"""
