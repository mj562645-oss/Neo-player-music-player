package com.neoplayer.app.ui.replaystory

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.*
import androidx.compose.material3.windowsizeclass.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

internal data class ReplayPanes(val main: Rect,val supporting: Rect?=null)
/** Physical pane coordinates: no text or touch target is allowed inside a separating fold. */
internal fun replayPanes(width: Float,height: Float,gap: Float,split: Boolean,hinge: Rect?,mainFraction: Float=.55f): ReplayPanes {
    if(hinge!=null && hinge.left<width && hinge.top<height && hinge.right>=0 && hinge.bottom>=0) {
        if(hinge.width>hinge.height) {
            val top=Rect(0f,0f,width,(hinge.top-gap/2).coerceIn(0f,height))
            val bottom=Rect(0f,(hinge.bottom+gap/2).coerceIn(0f,height),width,height)
            return if(top.height<120) ReplayPanes(bottom) else if(bottom.height<120) ReplayPanes(top) else ReplayPanes(top,bottom)
        }
        val left=Rect(0f,0f,(hinge.left-gap/2).coerceIn(0f,width),height)
        val right=Rect((hinge.right+gap/2).coerceIn(0f,width),0f,width,height)
        return if(left.width<120) ReplayPanes(right) else if(right.width<120) ReplayPanes(left) else ReplayPanes(left,right)
    }
    return if(split) ReplayPanes(Rect(0f,0f,width*mainFraction-gap/2,height),Rect(width*mainFraction+gap/2,0f,width,height))
        else ReplayPanes(Rect(0f,0f,width,height))
}
private fun Context.activity(): Activity? = when(this) {
    is Activity -> this
    is ContextWrapper -> if(baseContext!==this) baseContext.activity() else null
    else -> null
}
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
internal fun rememberWindowSizeClass(width: Dp,height: Dp): WindowSizeClass =
    remember(width,height) { WindowSizeClass.calculateFromSize(DpSize(width,height)) }

@Composable
internal fun ReplayAdaptiveFrame(modifier: Modifier=Modifier,main: @Composable (Boolean)->Unit,supporting: @Composable ()->Unit) {
    val context=LocalContext.current
    val activity=remember(context) { context.activity() }
    val fold by produceState<FoldingFeature?>(null,activity) {
        if(activity!=null) WindowInfoTracker.getOrCreate(context).windowLayoutInfo(activity).collect { info ->
            value=info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { it.isSeparating || it.state==FoldingFeature.State.HALF_OPENED }
        }
    }
    var windowBounds by remember { mutableStateOf(Rect.Zero) }
    val density=LocalDensity.current
    BoxWithConstraints(modifier.onGloballyPositioned { windowBounds=it.boundsInWindow() }) {
        val sizeClass=rememberWindowSizeClass(maxWidth,maxHeight)
        val split=sizeClass.widthSizeClass!=WindowWidthSizeClass.Compact || (maxWidth>maxHeight && maxWidth>=480.dp)
        val hinge=fold?.bounds?.let { Rect(it.left-windowBounds.left,it.top-windowBounds.top,it.right-windowBounds.left,it.bottom-windowBounds.top) }
        val panes=with(density) { replayPanes(maxWidth.toPx(),maxHeight.toPx(),24.dp.toPx(),split,hinge,if(maxWidth>maxHeight && maxWidth<840.dp) .45f else .55f) }
        @Composable fun pane(rect: Rect,content: @Composable ()->Unit) {
            Box(Modifier.absoluteOffset { IntOffset(rect.left.toInt(),rect.top.toInt()) }
                .size(with(density) {rect.width.toDp()},with(density) {rect.height.toDp()})) { content() }
        }
        pane(panes.main) { main(panes.supporting!=null) }
        panes.supporting?.let { pane(it,supporting) }
    }
}
