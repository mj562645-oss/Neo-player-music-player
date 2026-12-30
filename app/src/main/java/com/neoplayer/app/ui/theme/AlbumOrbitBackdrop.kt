package com.neoplayer.app.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

// Moderate artwork diffusion; broad color masks retain their smooth 80dp diffusion.
internal const val ALBUM_ARTWORK_BLUR_DP = 36f

internal val LocalPlaybackAlbumSwatches=staticCompositionLocalOf<ChameleonSwatches?> { null }

internal data class AlbumOrbitMotion(val periodMs: Int,val minimumScale: Float,val maximumScale: Float,val panDp: Float,val rotation: Float)

internal fun albumOrbitMotion(dominant: Int): AlbumOrbitMotion {
    val hsl=FloatArray(3).also { ColorUtils.colorToHSL(dominant,it) }
    val warm=hsl[0]<75f || hsl[0]>300f
    return if(hsl[1]>.55f && warm) AlbumOrbitMotion(10_000,1.12f,1.24f,16f,4f)
        else AlbumOrbitMotion(18_000,1.10f,1.16f,8f,0f)
}

/** Bounded ambient INPUT luminance, before the contrast shade. Not HSV brightness. */
internal fun albumAmbientColor(argb: Int): Int {
    val hsl=FloatArray(3).also { ColorUtils.colorToHSL(argb,it) }
    val target=ColorUtils.calculateLuminance(argb).coerceIn(.16,.22)
    var low=0f;var high=1f
    repeat(18) {
        hsl[2]=(low+high)/2
        if(ColorUtils.calculateLuminance(ColorUtils.HSLToColor(hsl))<target) low=hsl[2] else high=hsl[2]
    }
    hsl[2]=(low+high)/2
    return ColorUtils.HSLToColor(hsl)
}

internal fun albumOrbitPalette(swatches: ChameleonSwatches): List<Int> {
    val raw=swatches.playbackMeshArgb.take(4).let { if(it.size==4) it else List(4) {swatches.playbackDominantArgb} }
    val hsl=raw.map { c -> FloatArray(3).also {ColorUtils.colorToHSL(c,it)} }
    val base=FloatArray(3).also {ColorUtils.colorToHSL(swatches.playbackDominantArgb,it)}
    val monochrome=hsl.all {it[1]<.12f} || hsl.all { minOf(abs(it[0]-base[0]),360-abs(it[0]-base[0]))<16f }
    return raw.mapIndexed { index,c ->
        val hue=if(monochrome) {
            val offsets=floatArrayOf(0f,30f,180f,210f)
            ColorUtils.HSLToColor(floatArrayOf((base[0]+offsets[index])%360f,base[1].coerceIn(.30f,.70f),.5f))
        } else c
        albumAmbientColor(hue)
    }
}

/** Fixed, separable Gaussian on a 32px plane; callers run this on Default, never per frame. */
private fun gaussianPlane(source: FloatArray,sigmaX: Float,sigmaY: Float): FloatArray {
    val n=32
    fun pass(input: FloatArray,sigma: Float,horizontal: Boolean): FloatArray {
        val s=sigma.coerceIn(.5f,10f)
        val r=ceil(s*3).toInt().coerceAtMost(31)
        val kernel=FloatArray(r*2+1) { exp(-((it-r)*(it-r))/(2*s*s)) }
        val total=kernel.sum()
        for(i in kernel.indices) kernel[i]/=total
        return FloatArray(n*n) { index ->
            val x=index%n;val y=index/n
            var value=0f
            for(k in -r..r) {
                val sx=if(horizontal) (x+k).coerceIn(0,n-1) else x
                val sy=if(horizontal) y else (y+k).coerceIn(0,n-1)
                value+=input[sy*n+sx]*kernel[k+r]
            }
            value
        }
    }
    return pass(pass(source,sigmaX,true),sigmaY,false)
}

internal suspend fun albumGlimpseBitmap(input: Bitmap,viewportDp: Float): Bitmap = withContext(Dispatchers.Default) {
    val n=32
    val tiny=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888)
    val side=minOf(input.width,input.height)
    val x=(input.width-side)/2;val y=(input.height-side)/2
    Canvas(tiny).apply {
        drawColor(android.graphics.Color.BLACK)
        drawBitmap(input,Rect(x,y,x+side,y+side),Rect(0,0,n,n),Paint(Paint.FILTER_BITMAP_FLAG))
    }
    val pixels=IntArray(n*n)
    tiny.getPixels(pixels,0,n,0,0,n,n)
    val sigma=ALBUM_ARTWORK_BLUR_DP*n/viewportDp.coerceAtLeast(32f)
    val channels=(0..2).map { channel ->
        gaussianPlane(FloatArray(n*n) { ((pixels[it] ushr (16-channel*8)) and 255).toFloat() },sigma,sigma)
    }
    for(i in pixels.indices) pixels[i]=albumAmbientColor(android.graphics.Color.rgb(
        channels[0][i].roundToInt().coerceIn(0,255),channels[1][i].roundToInt().coerceIn(0,255),channels[2][i].roundToInt().coerceIn(0,255)))
    tiny.setPixels(pixels,0,n,0,0,n,n)
    tiny
}

private class AlbumGlimpseBlur(private val viewportDp: Float): Transformation {
    override val cacheKey="neo-glimpse-32-gaussian36-luma16-22-v4:$viewportDp"
    override suspend fun transform(input: Bitmap,size: Size): Bitmap=albumGlimpseBitmap(input,viewportDp)
}

private suspend fun orbitMasks(widthDp: Float,heightDp: Float): List<ImageBitmap> = withContext(Dispatchers.Default) {
    val positions=listOf(.14f to .16f,.90f to .35f,.22f to .80f,.85f to .75f)
    positions.map { (cx,cy) ->
        val field=FloatArray(32*32) { index ->
            val dx=(index%32/31f-cx);val dy=(index/32/31f-cy)
            (1f-sqrt(dx*dx+dy*dy)/.85f).coerceIn(0f,1f)
        }
        val blurred=gaussianPlane(field,80f*32/widthDp.coerceAtLeast(32f),80f*32/heightDp.coerceAtLeast(32f))
        val argb=IntArray(field.size) { ((blurred[it]*255).roundToInt().coerceIn(0,255) shl 24) or 0x00ffffff }
        Bitmap.createBitmap(argb,32,32,Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

internal fun moodyAlbumShadeStops(): Array<Pair<Float,Color>> {
    val shade=Color(0xFF111010)
    return arrayOf(0f to shade.copy(alpha=.22f),.35f to shade.copy(alpha=.28f),
        .65f to shade.copy(alpha=.54f),1f to shade.copy(alpha=.74f))
}

/** Background-only slot. No layout, gesture, playback or foreground animation ownership. */
@Composable
internal fun AlbumOrbitBackdrop(artworkUri: String?,modifier: Modifier=Modifier) {
    val fallback=remember { DominantColorExtractor.fallbackChameleonSwatches("neo-player-background") }
    val swatches=LocalPlaybackAlbumSwatches.current ?: fallback
    val target=remember(swatches) { albumOrbitPalette(swatches) }
    val reduced=LocalNeoTheme.current.reducedMotion
    val motion=remember(swatches.playbackDominantArgb) { albumOrbitMotion(swatches.playbackDominantArgb) }
    val animated=target.mapIndexed { index,c ->
        val color by animateColorAsState(Color(c),tween(if(reduced) 0 else 600,easing=FastOutSlowInEasing),label="albumBlobColor$index")
        color
    }
    val phase=if(!reduced) {
        val transition=rememberInfiniteTransition(label="albumOrbit")
        val angle by transition.animateFloat(0f,(2*PI).toFloat(),infiniteRepeatable(tween(motion.periodMs,easing=LinearEasing)),label="orbitPhase")
        angle
    } else 0f
    val context=LocalContext.current
    BoxWithConstraints(modifier.clipToBounds().background(Color(0xFF111010)).testTag("now_playing_orbit_background")) {
        val width=maxWidth.value;val height=maxHeight.value
        val viewport=maxOf(width,height)
        var previousKey by remember { mutableStateOf<String?>(null) }
        val key="$artworkUri:glimpse32-blur36-v4:$viewport"
        val request=remember(artworkUri,viewport,reduced) {
            ImageRequest.Builder(context).data(artworkUri).allowHardware(false).size(32,32)
                .transformations(AlbumGlimpseBlur(viewport)).memoryCacheKey(key)
                .placeholderMemoryCacheKey(previousKey).crossfade(if(reduced) 0 else 450).build()
        }
        SideEffect { previousKey=key }
        if(!artworkUri.isNullOrBlank()) AsyncImage(request,null,Modifier.fillMaxSize()
            .testTag("now_playing_ambient_artwork").graphicsLayer {scaleX=1.20f;scaleY=1.20f},contentScale=ContentScale.Crop,filterQuality=FilterQuality.Low)
        val masks by produceState<List<ImageBitmap>>(emptyList(),width,height) {value=orbitMasks(width,height)}
        for(index in 0..3) {
            val angle=phase+index*(PI.toFloat()/2)
            val mask=masks.getOrNull(index)
            if(mask!=null) Image(mask,null,Modifier.fillMaxSize().graphicsLayer {
                alpha=.48f
                val scale=if(reduced) 1.12f else motion.minimumScale+(motion.maximumScale-motion.minimumScale)*(sin(angle)+1f)/2
                scaleX=scale;scaleY=scale
                translationX=if(reduced) 0f else cos(angle)*motion.panDp.dp.toPx()
                translationY=if(reduced) 0f else sin(angle)*motion.panDp.dp.toPx()
                rotationZ=if(reduced) 0f else sin(angle)*motion.rotation
            },colorFilter=ColorFilter.tint(animated[index]),contentScale=ContentScale.FillBounds,filterQuality=FilterQuality.Low)
        }
        // Ambient input bounds are not the final text-zone luminance. The bounded artwork
        // and swatches are shaded again for white foreground contrast; no frame readbacks.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*moodyAlbumShadeStops()))
            .testTag("now_playing_artwork_shade"))
    }
}
