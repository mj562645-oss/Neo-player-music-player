package com.neoplayer.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.NeoVisualTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

internal fun replayAngle(degrees: Float): Float = ((degrees + 180f) % 360f + 360f) % 360f - 180f

/** Seamless, local equirectangular mood texture. No remote image/privacy dependency. */
internal fun replayPanorama(width: Int, room: Boolean, light: Boolean, rainy: Boolean = true): Bitmap {
    val bitmap = Bitmap.createBitmap(width, width / 2, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val h = bitmap.height.toFloat()
    paint.shader = LinearGradient(0f, 0f, 0f, h, if (light) intArrayOf(0xFFB6BDC7.toInt(), 0xFFE4E1DA.toInt(), 0xFF8D969C.toInt()) else intArrayOf(0xFF0C1422.toInt(), 0xFF303D4E.toInt(), 0xFF0B0D12.toInt()), null, Shader.TileMode.CLAMP)
    canvas.drawPaint(paint); paint.shader = null
    if (room) {
        paint.color = if (light) 0x66565F68 else 0x665B6B7D
        repeat(12) { index ->
            val x = index * width / 12f
            canvas.drawRect(x, h * .12f, x + width / 180f, h * .75f, paint)
        }
        canvas.drawRect(0f, h * .74f, width.toFloat(), h * .76f, paint)
    } else {
        // Periodic skyline; first/last pixel share the same horizon, avoiding seam pops.
        paint.color = if (light) 0x553A4B60 else 0x99202A3C.toInt()
        val path = android.graphics.Path().apply {
            moveTo(0f, h)
            for (x in 0..width step 4) {
                val angle = x * 2.0 * Math.PI / width
                lineTo(x.toFloat(), h * (.55 + .05 * sin(angle * 3) + .025 * cos(angle * 7)).toFloat())
            }
            lineTo(width.toFloat(), h); close()
        }
        canvas.drawPath(path, paint)
        paint.color = if (light) 0x33718191 else 0x447C8FA8
        repeat(if (rainy) 64 else 0) { index ->
            val x = index * width / 64f
            val y = h * (.18f + (index * 17 % 37) / 100f)
            canvas.drawLine(x, y, x - width / 700f, y + h / 45f, paint)
        }
    }
    return bitmap
}

@Composable
internal fun ReplaySpatialScene(report: ReplayReport, place: String?, active: Boolean, audioLevel: () -> Float, textureResource: Int? = null) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val reduce = LocalNeoTheme.current.reducedMotion
    val tier = NeoVisualTier.current(reduce)
    val light = !LocalNeoTheme.current.isDark
    var touchYaw by remember { mutableFloatStateOf(0f) }
    var gyroYaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var texture by remember(tier, place, light, textureResource) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(tier, place, light, textureResource) {
        texture = withContext(Dispatchers.Default) {
            val photo = textureResource?.let { resource ->
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeResource(context.resources, resource, bounds)
                var sample = 1
                while (bounds.outWidth / sample > tier.textureLimit) sample *= 2
                android.graphics.BitmapFactory.decodeResource(context.resources, resource,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = sample; inScaled = false })
            }
            photo ?: replayPanorama(tier.textureLimit, place?.contains("room") == true, light, place?.contains("midnight") == true)
        }
    }
    // Bitmaps are left to GC after their Compose image reference leaves the scene; never recycle
    // a texture while a render-thread display list may still own it.
    DisposableEffect(lifecycle, active, reduce) {
        val manager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var registered = false
        var origin: Float? = null
        val rotation = FloatArray(9); val orientation = FloatArray(3); val remapped = FloatArray(9)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                @Suppress("DEPRECATION")
                val displayRotation = (context.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
                val axes = when (displayRotation) {
                    1 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    2 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    3 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(rotation, axes.first, axes.second, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val yaw = Math.toDegrees(orientation[0].toDouble()).toFloat()
                if (origin == null) origin = yaw - gyroYaw
                gyroYaw = replayAngle(gyroYaw + replayAngle(yaw - origin!! - gyroYaw) * .16f)
                pitch += ((orientation[1] * 16f).coerceIn(-25f, 25f) - pitch) * .12f
            }
        }
        fun stop() { if (registered) manager.unregisterListener(listener); registered = false }
        fun start() { if (active && !reduce && sensor != null && !registered) { origin = null; registered = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME) } }
        val observer = LifecycleEventObserver { _, event ->
            when (event) { Lifecycle.Event.ON_RESUME -> start(); Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> stop(); else -> Unit }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
        onDispose { stop(); lifecycle.removeObserver(observer) }
    }
    val yaw = replayAngle(touchYaw + if (reduce) 0f else gyroYaw)
    var amplitude by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active, reduce) {
        amplitude = 0f
        if (active && !reduce) while (true) {
            withFrameNanos { }
            amplitude += (audioLevel().coerceIn(0f, 1f) - amplitude) * .2f
        }
    }
    Text(place ?: "Your quiet listening room", style = MaterialTheme.typography.titleLarge)
    BoxWithConstraints(Modifier.fillMaxWidth().height(390.dp).pointerInput(Unit) {
        detectDragGestures { change, delta -> change.consume(); touchYaw = replayAngle(touchYaw - delta.x / size.width.coerceAtLeast(1) * 90f) }
    }) {
        val image = texture?.asImageBitmap()
        Canvas(Modifier.matchParentSize()) {
            if (image != null) {
                val w = (size.width * 4f).roundToInt()
                val h = max(size.height.roundToInt() + 100, w / 2)
                val base = -(yaw + 180f) / 360f * w
                for (copy in -1..1) drawImage(image, dstOffset = IntOffset((base + copy * w).roundToInt(), ((size.height - h) / 2 + pitch).roundToInt()), dstSize = IntSize(w, h))
            }
        }
        listOf(-45f to (report.songs.firstOrNull()?.title ?: "Top song"),
            0f to "${report.minutes} minutes", 45f to (report.artists.firstOrNull()?.title ?: "Top artist")).forEach { (angle, label) ->
            val relative = replayAngle(angle - yaw)
            if (abs(relative) < 60f) Box(Modifier.offset { IntOffset(((relative / 90f + .5f) * constraints.maxWidth - 82.dp.toPx()).roundToInt(), (130.dp.toPx() + pitch * .35f).roundToInt()) }.width(164.dp)) {
                Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .85f), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(.5.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = .25f + amplitude * .5f)),
                    shadowElevation = (4f + amplitude * 12f).dp) { Text(label, Modifier.padding(16.dp), maxLines = 3) }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { touchYaw = replayAngle(touchYaw - 30f) }) { Text("Pan left") }
        TextButton(onClick = { touchYaw = replayAngle(touchYaw + 30f) }) { Text("Pan right") }
    }
    Text(if(textureResource == null) "Drag to explore 360° · Tilt to look around · Locally rendered mood scene" else "Drag or tilt to explore · Panoramic illustration, not a spherical room", style = MaterialTheme.typography.bodySmall)
}
