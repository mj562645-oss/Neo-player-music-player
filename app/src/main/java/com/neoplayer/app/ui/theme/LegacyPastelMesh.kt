package com.neoplayer.app.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt

/** Android 10/11: one tiny worker-thread raster per palette/size, never a per-frame readback.
 * Separable Gaussian; 65dp is mapped independently onto each axis of the 120px texture.
 */
internal fun pastelMeshBitmap(colors: List<Int>,widthDp: Float,heightDp: Float,baseArgb: Int=android.graphics.Color.WHITE): Bitmap {
    val n=120
    val bitmap=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    canvas.drawColor(baseArgb)
    val positions=listOf(.1f to .18f,.95f to .48f,.2f to .65f,.8f to .8f,.5f to .35f,.4f to .9f)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    colors.take(6).forEachIndexed { index,color ->
        val (x,y)=positions[index]
        paint.shader=RadialGradient(n*x,n*y,n*.85f,intArrayOf(color,color and 0x00ffffff),null,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,n.toFloat(),n.toFloat(),paint)
    }
    var pixels=IntArray(n*n)
    bitmap.getPixels(pixels,0,n,0,0,n,n)
    fun pass(source: IntArray,sigma: Float,horizontal: Boolean): IntArray {
        val radius=ceil(3*sigma).toInt().coerceIn(1,119)
        val weights=FloatArray(2*radius+1) { i -> exp(-((i-radius)*(i-radius))/(2f*sigma*sigma)) }
        val total=weights.sum()
        val result=IntArray(source.size)
        for(y in 0 until n) for(x in 0 until n) {
            var r=0f;var g=0f;var b=0f
            for(k in -radius..radius) {
                val c=source[(if(horizontal) y else (y+k).coerceIn(0,n-1))*n+(if(horizontal) (x+k).coerceIn(0,n-1) else x)]
                val w=weights[k+radius]/total
                r+=((c ushr 16) and 255)*w;g+=((c ushr 8) and 255)*w;b+=(c and 255)*w
            }
            result[y*n+x]=android.graphics.Color.rgb(r.roundToInt().coerceIn(0,255),g.roundToInt().coerceIn(0,255),b.roundToInt().coerceIn(0,255))
        }
        return result
    }
    pixels=pass(pixels,(65f*n/widthDp.coerceAtLeast(120f)).coerceAtLeast(.5f),true)
    pixels=pass(pixels,(65f*n/heightDp.coerceAtLeast(120f)).coerceAtLeast(.5f),false)
    bitmap.setPixels(pixels,0,n,0,0,n,n)
    return bitmap
}

@Composable
internal fun LegacyPastelMesh(colors: List<Color>,drift: Float,modifier: Modifier=Modifier,base: Color=Color.White) {
    BoxWithConstraints(modifier) {
        val width=maxWidth.value;val height=maxHeight.value
        val palette=remember(colors) { colors.map { it.toArgb() } }
        val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null,palette,width,height,base) {
            value=withContext(Dispatchers.Default) { pastelMeshBitmap(palette,width,height,base.toArgb()).asImageBitmap() }
        }
        image?.let { Image(it,null,Modifier.fillMaxSize().graphicsLayer {
            scaleX=1.12f;scaleY=1.12f
            translationX=(drift-.5f)*size.width*.06f
            translationY=(.5f-drift)*size.height*.04f
        },contentScale=ContentScale.FillBounds) }
    }
}
