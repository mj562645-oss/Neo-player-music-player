package com.neoplayer.app.ui.theme

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

/** API 33 mesh treatment: refracts its input image and varies blur radius across the surface.
 * This samples the Replay mesh, not foreground text, and does not claim to blur unrelated windows.
 */
internal fun Modifier.replayGlassEffect(enabled: Boolean): Modifier = if (!enabled || Build.VERSION.SDK_INT < 33) this
    else then(api33ReplayGlass())

@RequiresApi(33)
private fun api33ReplayGlass(): Modifier = Modifier.composed {
    val shader = remember { runCatching { android.graphics.RuntimeShader("""
        uniform shader content;
        uniform float2 resolution;
        half4 main(float2 p) {
            float2 uv = p / max(resolution, float2(1.0));
            float radius = 5.0 + 24.0 * smoothstep(0.0, 1.0, uv.y);
            float2 bend = float2(sin(uv.y * 6.283), cos(uv.x * 6.283)) * 7.0;
            float2 q = clamp(p + bend, float2(0.0), resolution);
            half4 c = content.eval(q) * 0.24;
            c += content.eval(clamp(q + float2(radius, 0.0), float2(0.0), resolution)) * 0.12;
            c += content.eval(clamp(q - float2(radius, 0.0), float2(0.0), resolution)) * 0.12;
            c += content.eval(clamp(q + float2(0.0, radius), float2(0.0), resolution)) * 0.12;
            c += content.eval(clamp(q - float2(0.0, radius), float2(0.0), resolution)) * 0.12;
            c += content.eval(clamp(q + float2(radius, radius), float2(0.0), resolution)) * 0.07;
            c += content.eval(clamp(q - float2(radius, radius), float2(0.0), resolution)) * 0.07;
            c += content.eval(clamp(q + float2(radius, -radius), float2(0.0), resolution)) * 0.07;
            c += content.eval(clamp(q + float2(-radius, radius), float2(0.0), resolution)) * 0.07;
            float rim = pow(1.0 - clamp(min(min(uv.x, 1.0-uv.x), min(uv.y, 1.0-uv.y))*12.0, 0.0, 1.0), 3.0);
            return half4(c.rgb + half3(rim * 0.035), c.a);
        }
    """) }.getOrNull() } ?: return@composed Modifier
    val effect = remember(shader) { android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect() }
    graphicsLayer {
        shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        renderEffect = effect
    }
}
