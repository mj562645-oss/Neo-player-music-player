package com.neoplayer.app.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.ColorUtils
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun needsEditorialScrim(lowerLuminance: Double): Boolean = lowerLuminance > .72

/** A cached 64px decode, sampled once per artwork, never in a draw or playback-position loop. */
@Composable
internal fun rememberLowerArtworkLuminance(uri: String?): Double {
    val context=LocalContext.current
    val value by produceState(0.0,uri) {
        value=if(uri.isNullOrBlank()) 0.0 else withContext(Dispatchers.IO) {
            try {
                val drawable=context.imageLoader.execute(ImageRequest.Builder(context).data(uri).size(64).allowHardware(false).build()).drawable
                val bitmap=drawable?.toBitmap(64,64)
                if(bitmap==null) 0.0 else {
                    var sum=0.0;var count=0
                    for(y in 32 until 64 step 2) for(x in 0 until 64 step 2) {
                        sum+=ColorUtils.calculateLuminance(bitmap.getPixel(x,y));count++
                    }
                    sum/count
                }
            } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(_: Exception) { 0.0 }
        }
    }
    return value
}
