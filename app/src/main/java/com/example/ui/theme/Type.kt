package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

fun buildNeoTypography(preset: FontPreset): Typography {
    val (displayFamily, bodyFamily) = fontFamilyFor(preset)
    return Typography(
        displayLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            lineHeight = 46.sp,
            letterSpacing = (-0.5).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.3).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            lineHeight = 12.sp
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
