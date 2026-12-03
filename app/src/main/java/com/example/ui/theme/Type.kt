package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R

object NeoFontFamilies {
    val JakartaSans = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
    val Playfair = FontFamily(Font(R.font.playfair_display, FontWeight.Normal))
    val Outfit = FontFamily(Font(R.font.outfit, FontWeight.Normal))
    val Sora = FontFamily(Font(R.font.sora, FontWeight.Normal))
    val DmSans = FontFamily(Font(R.font.dm_sans, FontWeight.Normal))
    val Fraunces = FontFamily(Font(R.font.fraunces, FontWeight.Normal))
    val Lora = FontFamily(Font(R.font.lora, FontWeight.Normal))
    val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
}

fun fontFamilyFor(preset: FontPreset): Pair<FontFamily, FontFamily> {
    return when (preset) {
        FontPreset.JAKARTA_SANS -> NeoFontFamilies.JakartaSans to NeoFontFamilies.JakartaSans
        FontPreset.PLAYFAIR -> NeoFontFamilies.Playfair to NeoFontFamilies.JakartaSans
        FontPreset.MATERIAL_EXPRESSIVE -> NeoFontFamilies.Outfit to NeoFontFamilies.DmSans
        FontPreset.OUTFIT -> NeoFontFamilies.Outfit to NeoFontFamilies.Outfit
        FontPreset.SORA -> NeoFontFamilies.Sora to NeoFontFamilies.Sora
        FontPreset.DM_STUDIO -> NeoFontFamilies.DmSans to NeoFontFamilies.DmSans
        FontPreset.FRAUNCES -> NeoFontFamilies.Fraunces to NeoFontFamilies.JakartaSans
        FontPreset.LORA -> NeoFontFamilies.Lora to NeoFontFamilies.Lora
        FontPreset.JETBRAINS_MONO -> NeoFontFamilies.JetBrainsMono to NeoFontFamilies.JetBrainsMono
    }
}

/**
 * Builds the type scale.
 *
 * [scale] shrinks every size together on a cramped screen, so headlines and body text keep their
 * relationship instead of only one screen's hard-coded override shrinking.
 */
fun buildNeoTypography(preset: FontPreset, scale: Float = 1f): Typography {
    val (displayFamily, bodyFamily) = fontFamilyFor(preset)
    fun fs(size: Number): TextUnit = (size.toFloat() * scale).sp
    return Typography(
        displayLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fs(40),
            lineHeight = fs(46),
            letterSpacing = (-0.5).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fs(30),
            lineHeight = fs(36),
            letterSpacing = (-0.3).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fs(24),
            lineHeight = fs(30)
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = fs(20),
            lineHeight = fs(26)
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = fs(16),
            lineHeight = fs(22)
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = fs(14),
            lineHeight = fs(20)
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = fs(15),
            lineHeight = fs(22)
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = fs(13),
            lineHeight = fs(18)
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = fs(12),
            lineHeight = fs(16)
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = fs(13),
            lineHeight = fs(18)
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = fs(11),
            lineHeight = fs(14)
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = fs(10),
            lineHeight = fs(12)
        )
    )
}

fun tabularNumericStyle(fontSizeSp: Float = 12f, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified): TextStyle {
    return TextStyle(
        fontFamily = NeoFontFamilies.JetBrainsMono,
        fontSize = fontSizeSp.sp,
        fontFeatureSettings = "tnum",
        color = color
    )
}
