package com.neoplayer.app.ui.replaystory

import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.input.pointer.*
import com.neoplayer.app.ui.theme.LocalNeoTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** The slide identity, never a shuffled or fabricated artwork URL. */
internal fun replayArtwork(data: ReplayData,slide: ReplaySlide): String? = when(slide) {
    ReplaySlide.ARTIST,ReplaySlide.PERSONALITY -> data.topArtist?.imageUrl
    ReplaySlide.ALBUMS -> data.topAlbums.firstOrNull()?.coverUrl
    ReplaySlide.SONGS -> data.topSongs.firstOrNull()?.coverUrl
    else -> data.topAlbums.firstOrNull()?.coverUrl ?: data.topSongs.firstOrNull()?.coverUrl
} ?: data.topArtist?.imageUrl ?: data.topSongs.firstOrNull()?.coverUrl ?: data.topAlbums.firstOrNull()?.coverUrl

internal data class ReplayBackdrop(val bitmap: Bitmap?=null,val blurred: Bitmap?=null,
    val colors: List<Color> = listOf(Color(0xFF3E6B9E),Color(0xFF2B4C8C)),val light: Boolean=false,
    val imageError: String?=null) {
    val ink: Color get()=if(light) Color(0xFF0A0A0C) else Color.White
    val canvas: Color get()=if(light) Color(0xFFF5F5F7) else Color(0xFF050507)
}
internal val LocalReplayBackdrop=staticCompositionLocalOf { ReplayBackdrop() }
internal val LocalReplaySolid=staticCompositionLocalOf { false }
internal class ReplayBackdropBounds { var bounds by mutableStateOf(Rect.Zero) }
private val LocalReplayBounds=staticCompositionLocalOf { ReplayBackdropBounds() }

/** Tiny box-blurred copy, computed only when art changes. Never blur a live frame or foreground. */
private fun replayBlur(source: Bitmap, radius: Int = 6): Bitmap {
    val w=32
    val h=(source.height.toLong()*w/source.width).toInt().coerceIn(1,192)
    val tiny=Bitmap.createScaledBitmap(source,w,h,true)
    val pixels=IntArray(w*h);tiny.getPixels(pixels,0,w,0,0,w,h)
    val horizontal=IntArray(w*h);val output=IntArray(w*h)
    fun pass(input: IntArray,out: IntArray,vertical: Boolean) {
        for(y in 0 until h) for(x in 0 until w) {
            var r=0;var g=0;var b=0
            for(d in -radius..radius) {
                val c=input[(if(vertical) (y+d).coerceIn(0,h-1) else y)*w+(if(vertical) x else (x+d).coerceIn(0,w-1))]
                r+=android.graphics.Color.red(c);g+=android.graphics.Color.green(c);b+=android.graphics.Color.blue(c)
            }
            out[y*w+x]=android.graphics.Color.rgb(r/(radius*2+1),g/(radius*2+1),b/(radius*2+1))
        }
    }
    pass(pixels,horizontal,false);pass(horizontal,output,true)
    if(tiny!==source) tiny.recycle()
    return Bitmap.createBitmap(output,w,h,Bitmap.Config.ARGB_8888)
}

@Composable
internal fun rememberReplayBackdrop(artwork: String?,light: Boolean=false,retainWhileLoading: Boolean=false): ReplayBackdrop {
    val context=LocalContext.current
    val fallback=remember(light) { ReplayBackdrop(light=light) }
    val loaded by produceState<Pair<String,ReplayBackdrop>?>(null,artwork,light) {
        value=null
        if(artwork!=null) {
            val result=context.imageLoader.execute(ImageRequest.Builder(context).data(artwork).size(1024)
                .allowHardware(false).memoryCachePolicy(CachePolicy.ENABLED).diskCachePolicy(CachePolicy.ENABLED).build())
            val bitmap=result.drawable?.toBitmap()
            if(result is coil.request.ErrorResult) value=artwork to fallback.copy(imageError=result.throwable.toString())
            if(bitmap!=null) value=artwork to withContext(Dispatchers.Default) {
                val palette=Palette.from(bitmap).clearFilters().maximumColorCount(8).resizeBitmapArea(4096).generate()
                fun dim(argb: Int, ceiling: Double): Color {
                    var c=argb
                    while(ColorUtils.calculateLuminance(c)>ceiling) c=ColorUtils.blendARGB(c,android.graphics.Color.BLACK,.05f)
                    return Color(c)
                }
                val colors=if(light) listOf(Color(0xFFCAD5E2),Color(0xFFE4E7ED)) else listOf(
                    dim(palette.vibrantSwatch?.rgb ?: palette.dominantSwatch?.rgb ?: 0xFF3E6B9E.toInt(),.22),
                    dim(palette.darkVibrantSwatch?.rgb ?: palette.dominantSwatch?.rgb ?: 0xFF2B4C8C.toInt(),.16))
                ReplayBackdrop(bitmap,replayBlur(bitmap),colors,light)
            }
        }
    }
    val current=loaded?.takeIf { it.first==artwork && it.second.light==light }?.second
    var displayed by remember(light) { mutableStateOf(fallback) }
    SideEffect { if(current!=null) displayed=current }
    // Story transitions retain the outgoing mood until the incoming artwork can crossfade.
    // Collection/detail callers retain the original immediate-identity fallback contract.
    return current ?: if(retainWhileLoading) displayed else fallback
}

/** Frame-filling artwork with a mathematical worst-case text contrast floor, not average luminance. */
@Composable
internal fun ReplayArtworkBackground(backdrop: ReplayBackdrop,modifier: Modifier=Modifier,reduced: Boolean=true,allTime: Boolean=false,recordBounds: Boolean=true,slideProgress: Float?=null) {
    val ambientDrift=com.neoplayer.app.ui.screens.replayMotion(paused=reduced,periodMillis=20000f)
    val drift=slideProgress?.coerceIn(0f,1f) ?: ambientDrift
    val duration=if(reduced) 0 else 450
    val first by animateColorAsState(backdrop.colors.first(),tween(duration,easing=FastOutSlowInEasing),label="Recap vibrant")
    val second by animateColorAsState(backdrop.colors.last(),tween(duration,easing=FastOutSlowInEasing),label="Recap dark vibrant")
    val bounds=LocalReplayBounds.current
    val base=if(backdrop.light) backdrop.canvas else Color(0xFF111113)
    val grain=remember { val random=kotlin.random.Random(26);List(1200) { Offset(random.nextFloat(),random.nextFloat()) } }
    Box(modifier.background(base).onGloballyPositioned { if(recordBounds) bounds.bounds=it.boundsInRoot() }) {
        Canvas(Modifier.matchParentSize()) {
            val radius=size.maxDimension*.95f
            val top=Offset(size.width*(.08f+drift*.12f),size.height*.12f)
            val bottom=Offset(size.width*(.92f-drift*.12f),size.height*.90f)
            drawRect(Brush.radialGradient(listOf(first,Color.Transparent),top,radius))
            drawRect(Brush.radialGradient(listOf(second,Color.Transparent),bottom,radius))
            grain.forEach { drawCircle(Color.White.copy(alpha=.025f),.6f,Offset(it.x*size.width,it.y*size.height)) }
        }
        Crossfade(targetState=if(android.os.Build.VERSION.SDK_INT>=31) backdrop.bitmap else backdrop.blurred,
            animationSpec=tween(duration),label="Recap artwork",modifier=Modifier.matchParentSize()) { bitmap ->
            bitmap?.let {
                Image(it.asImageBitmap(),null,Modifier.fillMaxSize().graphicsLayer {
                    scaleX=1.08f+drift*.02f;scaleY=scaleX
                    translationX=drift*10.dp.toPx();translationY=drift*6.dp.toPx();alpha=if(backdrop.light) .12f else .30f
                    if(android.os.Build.VERSION.SDK_INT>=31) renderEffect=android.graphics.RenderEffect.createBlurEffect(
                        28f,28f,android.graphics.Shader.TileMode.CLAMP).asComposeRenderEffect()
                },contentScale=ContentScale.Crop)
            }
        }
        Box(Modifier.matchParentSize().background(if(backdrop.light) Brush.verticalGradient(listOf(Color.White.copy(alpha=.8f),Color.White.copy(alpha=.86f)))
            else Brush.verticalGradient(0f to base.copy(alpha=.65f),.30f to base.copy(alpha=.30f),.67f to base.copy(alpha=.85f),1f to base.copy(alpha=.92f))))
    }
}

/** Shared static-art frost. Samples the aligned preblurred image; never blurs text or sibling UI. */
internal fun Modifier.liquidGlass(shape: Shape=RoundedCornerShape(999.dp),tint: Color?=null,
    rimAlpha: Float=.35f,blurRadius: Dp=24.dp,shadow: Dp=12.dp): Modifier=composed {
    val backdrop=LocalReplayBackdrop.current
    val solid=LocalReplaySolid.current
    val frame=LocalReplayBounds.current
    val density=LocalDensity.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var pressed by remember { mutableStateOf(false) }
    val reduced=LocalNeoTheme.current.reducedMotion || !android.animation.ValueAnimator.areAnimatorsEnabled()
    val pressScale by animateFloatAsState(if(pressed && !reduced) .97f else 1f,
        spring(dampingRatio=.85f,stiffness=300f),label="glassPress")
    val fill=tint ?: if(solid) (if(backdrop.light) Color.White else Color(0xFF16161B)).copy(alpha=.92f)
        else if(backdrop.light) Color.White.copy(alpha=.65f) else Color.White.copy(alpha=.12f)
    this.graphicsLayer { scaleX=pressScale;scaleY=pressScale }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while(true) {
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    pressed=event.changes.any { it.pressed }
                }
            }
        }.shadow(if(solid) 0.dp else shadow,shape,clip=false).clip(shape)
        .onGloballyPositioned { bounds=it.boundsInRoot() }.drawBehind {
            val image=backdrop.blurred
            val root=frame.bounds
            if(!solid && blurRadius>0.dp && image!=null && root.width>0 && root.height>0) {
                val scale=max(root.width/image.width,root.height/image.height)
                val left=((image.width-root.width/scale)/2+(bounds.left-root.left)/scale).roundToInt().coerceIn(0,image.width-1)
                val top=((image.height-root.height/scale)/2+(bounds.top-root.top)/scale).roundToInt().coerceIn(0,image.height-1)
                val width=(size.width/scale).roundToInt().coerceIn(1,image.width-left)
                val height=(size.height/scale).roundToInt().coerceIn(1,image.height-top)
                drawImage(image.asImageBitmap(),srcOffset=IntOffset(left,top),srcSize=IntSize(width,height),dstSize=IntSize(size.width.roundToInt().coerceAtLeast(1),size.height.roundToInt().coerceAtLeast(1)),alpha=if(backdrop.light) .14f else .16f)
            }
            if(!backdrop.light && !solid) drawRect(Color.Black.copy(alpha=if(pressed) .75f else .65f))
            drawRect(fill)
            if(pressed) drawRect(Color.White.copy(alpha=.1f))
            if(!solid) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha=if(backdrop.light) .18f else .10f),Color.Transparent),endY=size.height*.45f))
        }.border(BorderStroke(with(density) { 1f.toDp() },Brush.linearGradient(listOf(Color.White.copy(alpha=if(backdrop.light) .85f else rimAlpha),Color.White.copy(alpha=.08f)))),shape)
}

@Composable
internal fun ReplayBackdropProvider(backdrop: ReplayBackdrop,solid: Boolean,content: @Composable ()->Unit) {
    val frame=remember { ReplayBackdropBounds() }
    CompositionLocalProvider(LocalReplayBackdrop provides backdrop,LocalReplaySolid provides solid,LocalReplayBounds provides frame,content=content)
}

/** Per-slide procedural color field, box-blurred once at an effective 70dp radius, including API29. */
@Composable
internal fun rememberReplayMeshBackdrop(source: ReplayBackdrop, slide: Int): ReplayBackdrop {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val widthDp = configuration.screenWidthDp.coerceAtLeast(1)
    val heightDp = configuration.screenHeightDp.coerceAtLeast(1)
    val colors = remember(source.colors, slide) {
        val rotated = source.colors.drop(slide % source.colors.size) + source.colors.take(slide % source.colors.size)
        listOf(androidx.compose.ui.graphics.lerp(rotated.first(), Color(0xFFFA2D48), .3f)) + rotated
    }
    val mesh by produceState<Bitmap?>(null, colors, widthDp, heightDp) {
        value = withContext(Dispatchers.Default) {
            val width = 96
            val height = (heightDp.toFloat() / widthDp * width).roundToInt().coerceIn(1, 192)
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(image)
            canvas.drawColor(colors.last().toArgb())
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            colors.forEachIndexed { index, color ->
                paint.shader = android.graphics.RadialGradient(
                    width * ((index * 37 + slide * 11) % 100) / 100f,
                    height * ((index * 61 + slide * 17) % 100) / 100f,
                    max(width, height) * .85f,
                    intArrayOf(color.toArgb(), color.copy(alpha = 0f).toArgb()), null,
                    android.graphics.Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            }
            val result = replayBlur(image, (70f * width / widthDp).roundToInt().coerceIn(1, 32))
            image.recycle()
            result
        }
    }
    return source.copy(bitmap = mesh, blurred = mesh, colors = colors)
}
