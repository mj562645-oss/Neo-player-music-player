package com.neoplayer.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

internal object NeoBases {
    val lightBackground = Color(0xFFF2F2F7)
    val darkBackground = Color(0xFF0E0E12)
}

/** Semantic app chrome/content roles. Artwork pixels and on-image white are intentionally separate. */
data class NeoColors(
    val background: Color, val backgroundGrouped: Color, val surface: Color,
    val glassTint: Color, val glassHighlight: Color, val border: Color,
    val textPrimary: Color, val textSecondary: Color, val divider: Color,
    val accent: Color, val accentText: Color, val accentSoft: Color, val shadow: Color,
    val highContrast: Boolean = false, val reduceEffects: Boolean = false
)

internal fun contrastAccent(accent: Color, background: Color, minimum: Double = 4.5): Color {
    if (ColorUtils.calculateContrast(accent.copy(alpha=1f).toArgb(), background.toArgb()) >= minimum) return accent.copy(alpha=1f)
    val target = if (ColorUtils.calculateLuminance(background.toArgb()) > .5) Color.Black else Color.White
    var low=0f; var high=1f
    repeat(20) {
        val mid=(low+high)/2
        if (ColorUtils.calculateContrast(lerp(accent,target,mid).toArgb(),background.toArgb()) < minimum) low=mid else high=mid
    }
    return lerp(accent,target,high)
}

internal fun neoColors(dark: Boolean, accent: Color = Color(0xFFF43F5E),
    highContrast: Boolean = false, reduceEffects: Boolean = false): NeoColors {
    val background = if (dark) NeoBases.darkBackground else NeoBases.lightBackground
    val surface = if (dark) Color(0xFF1C1C1E) else Color.White
    val link = if (!dark && accent == Color(0xFFF43F5E)) Color(0xFFD92D4B) else accent
    return NeoColors(
        background, background, surface,
        if (reduceEffects || highContrast) surface else if (dark) surface.copy(alpha=.62f) else Color.White.copy(alpha=.30f),
        Color.White.copy(alpha=if(dark) .30f else .92f),
        (if(dark) Color.White else Color.Black).copy(alpha=if(highContrast) .32f else .06f),
        if(dark) Color.White else Color(0xFF1C1C1E),
        if(highContrast) (if(dark) Color.White else Color(0xFF3A3A3C)) else if(dark) Color(0xFFAEAEB2) else Color(0xFF6C6C70),
        (if(dark) Color.White else Color(0xFF3C3C43)).copy(alpha=if(highContrast) .30f else .12f),
        accent, contrastAccent(link, if(dark) surface else background, if(highContrast) 7.0 else 4.5),
        accent.copy(alpha=if(highContrast) .20f else .12f), Color.Black.copy(alpha=if(dark) .30f else .09f),
        highContrast, reduceEffects
    )
}

val LocalNeoColors = staticCompositionLocalOf { neoColors(dark=true) }
