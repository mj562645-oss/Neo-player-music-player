package com.neoplayer.app.ui.stage

import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neoplayer.app.ui.theme.replayGlassEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Explicit immutable crop of the element behind this glass. Never captures foreground text. */
data class AdaptiveElementBackdrop(val bitmap: Bitmap, val revision: Long = 0)
private val LocalGlassDepth = staticCompositionLocalOf { 0 }

/** Shared by all glass on a screen; register once, not once per plaque. */
@Composable
fun rememberGyroSpecularTilt(enabled: Boolean = true): State<Offset> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context, lifecycle, enabled) {
        val manager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                val raw = Offset((event.values[0] / 9.81f).coerceIn(-1f, 1f), (event.values[1] / 9.81f).coerceIn(-1f, 1f))
                tilt.value = tilt.value * .85f + raw * .15f
            }
        }
        fun sync() {
            manager?.unregisterListener(listener)
            if (enabled && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && sensor != null)
                manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            else tilt.value = Offset.Zero
        }
        val observer = LifecycleEventObserver { _, _ -> sync() }
        lifecycle.addObserver(observer); sync()
        onDispose { lifecycle.removeObserver(observer); manager?.unregisterListener(listener) }
    }
    return tilt
}

@Composable
fun GyroSpecularHighlight(tilt: Offset, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val start = Offset(size.width * (.5f + tilt.x * .5f), size.height * (.5f + tilt.y * .5f))
        drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha=.65f), Color.White.copy(alpha=.06f)), start,
            Offset(size.width - start.x + 1f, size.height - start.y + 1f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx()), style = Stroke(1.dp.toPx()))
    }
}

/** CPU fallback runs only on backdrop revision/clarity changes, never on tilt or audio frames. */
private fun blurredCopy(source: Bitmap, radius: Int): Bitmap {
    val w = minOf(source.width, 192).coerceAtLeast(1)
    val h = (source.height.toLong() * w / source.width).toInt().coerceIn(1, 192)
    val scaled = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(scaled).drawBitmap(source,null,android.graphics.Rect(0,0,w,h),null)
    val pixels = IntArray(w*h); scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    scaled.recycle()
    val out = IntArray(pixels.size)
    for (y in 0 until h) for (x in 0 until w) {
        var r=0; var g=0; var b=0; var n=0
        for (dy in -radius..radius) for (dx in -radius..radius) {
            val c=pixels[(y+dy).coerceIn(0,h-1)*w+(x+dx).coerceIn(0,w-1)]
            r+=android.graphics.Color.red(c); g+=android.graphics.Color.green(c); b+=android.graphics.Color.blue(c); n++
        }
        out[y*w+x]=android.graphics.Color.rgb(r/n,g/n,b/n)
    }
    return Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
}

@Composable
fun LiquidGlassContainer(
    backdrop: AdaptiveElementBackdrop,
    modifier: Modifier = Modifier,
    glassClarity: Float = .5f,
    tilt: Offset = Offset.Zero,
    reduceEffects: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val depth = LocalGlassDepth.current
    val clarity = glassClarity.takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: .5f
    val budget = depth < 2 && !reduceEffects
    val bucket = (clarity * 6).toInt()
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var bright by remember { mutableStateOf(false) }
    LaunchedEffect(backdrop.bitmap, backdrop.revision, bucket, budget) {
        val result = withContext(Dispatchers.Default) {
            // Small immutable working image also handles hardware-backed source bitmaps.
            val sample = Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(sample).drawBitmap(backdrop.bitmap,null,android.graphics.Rect(0,0,16,16),null)
            val values=IntArray(256); sample.getPixels(values,0,16,0,0,16,16)
            val luminance=values.map { androidx.core.graphics.ColorUtils.calculateLuminance(it) }.average()
            sample.recycle()
            val copy = if (Build.VERSION.SDK_INT < 31 && budget) blurredCopy(backdrop.bitmap, 1+bucket) else backdrop.bitmap
            copy to (luminance > .35)
        }
        image=result.first; bright=result.second
    }
    // Black ink on a white backing >= .88, or white on black >= .70: conservative AA floors
    // even on adversarial source pixels; no assumption that average luminance guarantees contrast.
    val backing = if (bright) Color.Black.copy(alpha=.70f + clarity*.12f) else Color.White.copy(alpha=.88f + clarity*.08f)
    val ink = if (bright) Color.White else Color.Black
    val optical = if (!budget) Modifier else if (Build.VERSION.SDK_INT >= 33) Modifier.replayGlassEffect(true)
        else if (Build.VERSION.SDK_INT >= 31) Modifier.graphicsLayer {
            renderEffect = android.graphics.RenderEffect.createBlurEffect(4f+clarity*20f,4f+clarity*20f,android.graphics.Shader.TileMode.CLAMP).asComposeRenderEffect()
        } else Modifier
    Box(modifier.clip(RoundedCornerShape(24.dp))) {
        image?.let { Image(it.asImageBitmap(),null, Modifier.matchParentSize().then(optical),contentScale=ContentScale.Crop) }
        Box(Modifier.matchParentSize().background(backing))
        CompositionLocalProvider(LocalContentColor provides ink, LocalGlassDepth provides depth+1) { content() }
        GyroSpecularHighlight(if (reduceEffects) Offset.Zero else tilt, Modifier.matchParentSize())
    }
}
