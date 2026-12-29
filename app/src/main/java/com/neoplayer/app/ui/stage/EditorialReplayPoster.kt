package com.neoplayer.app.ui.stage

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import kotlin.math.sin

/** Supply measured facts only. Null facts display as unavailable, never synthesized. */
data class ReplayLinerNotes(val firstPlayed: String? = null, val longestNightSession: String? = null,
    val repeats: Int? = null, val bpm: Int? = null)

/** Bridge to the existing focus-aware 15s preview owner, not a new independent player. */
interface EditorialPreviewHook {
    fun previewMonth(index: Int)
    fun stop()
}

/** First runnable opt-in gallery component. No chart library, new player, FFT or mic permission. */
@Composable
fun EditorialReplayPoster(
    title: String,
    figure: String,
    timeframe: String,
    backdrop: AdaptiveElementBackdrop,
    notes: ReplayLinerNotes,
    monthlyIntensity: List<Float>,
    preview: EditorialPreviewHook,
    modifier: Modifier = Modifier,
    beatEnergy: () -> Float = { 0f },
    reduceEffects: Boolean = false,
    onTimeframeClick: (() -> Unit)? = null,
    monthLabels: List<String> = emptyList()
) {
    var flipped by remember(title) { mutableStateOf(false) }
    var selected by remember(title) { mutableIntStateOf(-1) }
    val angle by animateFloatAsState(if (flipped) 180f else 0f,
        if (reduceEffects) androidx.compose.animation.core.snap() else spring(dampingRatio=Spring.DampingRatioNoBouncy, stiffness=Spring.StiffnessLow),label="linerFlip")
    val tilt by rememberGyroSpecularTilt(!reduceEffects)
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestEnergy by rememberUpdatedState(beatEnergy)
    var measuredEnergy by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lifecycle, reduceEffects) {
        measuredEnergy = 0f
        if (!reduceEffects) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                withFrameNanos { }
                measuredEnergy = latestEnergy().takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f
            }
        }
    }
    DisposableEffect(preview,lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) preview.stop() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); preview.stop() }
    }
    fun detent() { view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    Column(modifier.background(Color.Black).padding(16.dp)) {
        LiquidGlassContainer(backdrop,glassClarity=.65f,tilt=tilt,reduceEffects=reduceEffects) {
            if (onTimeframeClick != null) TextButton(onClick=onTimeframeClick) { Text(timeframe, color=androidx.compose.material3.LocalContentColor.current) }
            else Text(timeframe,Modifier.padding(12.dp),color=androidx.compose.material3.LocalContentColor.current)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().weight(1f).graphicsLayer {
            rotationY=angle; cameraDistance=16*density
        }) {
            if (angle < 90f) {
                Image(backdrop.bitmap.asImageBitmap(),null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha=.25f),Color.Black.copy(alpha=.90f)))))
                Canvas(Modifier.matchParentSize()) {
                    val energy=measuredEnergy
                    repeat(18) { row ->
                        val path=Path()
                        for (x in 0..100) {
                            val fraction=x/100f
                            val index=(fraction*(monthlyIntensity.size-1).coerceAtLeast(0)).toInt()
                            val intensity=monthlyIntensity.getOrNull(index)?.takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f
                            val y=size.height*(.4f+row*.025f)-sin(fraction*6.283f+row*.12f)*intensity*size.height*.13f
                            if(x==0) path.moveTo(0f,y) else path.lineTo(fraction*size.width,y)
                        }
                        drawPath(path,Color.White.copy(alpha=.10f+energy*.15f),style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    }
                }
                Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.SpaceBetween) {
                    Text(title,color=Color.White,fontSize=44.sp,fontWeight=FontWeight.Bold,letterSpacing=(-2).sp)
                    LiquidGlassContainer(backdrop,tilt=tilt,reduceEffects=reduceEffects) {
                        Text(figure,Modifier.padding(20.dp),fontSize=38.sp,fontWeight=FontWeight.Bold)
                    }
                }
            } else Column(Modifier.fillMaxSize().graphicsLayer { rotationY=180f }.background(Color(0xFF111111)).padding(24.dp)) {
                Text("LINER NOTES",color=Color.White,fontFamily=FontFamily.Monospace,fontSize=24.sp)
                Spacer(Modifier.height(24.dp))
                val facts=listOf("FIRST PLAYED" to notes.firstPlayed,"LONGEST NIGHT" to notes.longestNightSession,
                    "REPEAT COUNT" to notes.repeats?.toString(),"BPM" to notes.bpm?.toString())
                facts.forEach { (key,value) -> Text("$key\n${value ?: "Not available"}\n",color=Color.White,fontFamily=FontFamily.Monospace) }
            }
        }
        TextButton(onClick={ flipped=!flipped; detent() }) { Text(if(flipped) "Show poster" else "Flip to liner notes",color=Color.White) }
        Text(if(selected>=0) monthLabels.getOrNull(selected) ?: "Month ${selected+1}" else "Drag to audition a month",color=Color.White)
        Box(Modifier.fillMaxWidth().height(44.dp).pointerInput(monthlyIntensity, preview) {
            detectDragGestures(onDragEnd={preview.stop()},onDragCancel={preview.stop()}) { change, _ ->
                change.consume()
                if(monthlyIntensity.isNotEmpty() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    val index=(change.position.x/size.width.coerceAtLeast(1)*monthlyIntensity.size).toInt().coerceIn(0,monthlyIntensity.lastIndex)
                    if(index!=selected) { selected=index; detent(); preview.previewMonth(index) }
                }
            }
        }) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) { monthlyIntensity.indices.forEach { index ->
                TextButton(onClick={ selected=index; detent(); preview.previewMonth(index) },modifier=Modifier.widthIn(min=48.dp)) { Text(monthLabels.getOrNull(index) ?: "${index+1}",color=Color.White) }
            } }
        }
    }
}
