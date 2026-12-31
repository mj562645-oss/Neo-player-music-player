package com.neoplayer.app.ui.theme

import dev.chrisbanes.haze.hazeEffect
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

internal val LocalNeoHazeState = androidx.compose.runtime.staticCompositionLocalOf<dev.chrisbanes.haze.HazeState?> { null }

/** Controls/navigation only. Samples a separately recorded content layer, never self-blurs.
 * API29/30 get an honest translucent gradient fallback; Reduce Effects gets a solid surface.
 */
fun Modifier.neoGlass(shape: Shape = RoundedCornerShape(50), strongHighlight: Boolean = false): Modifier = composed {
    val colors = LocalNeoColors.current
    val source = LocalNeoHazeState.current
    val realBlur = Build.VERSION.SDK_INT >= 31 && !colors.reduceEffects && !colors.highContrast && source != null
    this.shadow(6.dp, shape, ambientColor=colors.shadow, spotColor=colors.shadow)
        .clip(shape)
        .then(if(realBlur) Modifier.hazeEffect(source) {
            blurRadius = 28.dp
            backgroundColor = colors.background
            noiseFactor = 0f
            tints = emptyList()
            fallbackTint = dev.chrisbanes.haze.HazeTint(Color.Transparent)
        } else Modifier)
        .background(Brush.verticalGradient(listOf(
            colors.glassTint, if(colors.reduceEffects || colors.highContrast) colors.surface else colors.glassTint.copy(alpha=.44f)
        )), shape)
        .border(1.dp, Brush.linearGradient(listOf(colors.glassHighlight,
            colors.glassHighlight.copy(alpha=if(strongHighlight) .55f else .22f))), shape)
}
