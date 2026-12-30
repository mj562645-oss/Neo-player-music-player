package com.neoplayer.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.neoplayer.app.R

object NeoFontFamilies {
    /**
     * Figtree - the default face.
     *
     * The Spotify look is a geometric sans with a large lowercase and open counters. Their own face
     * (Spotify Mix) is exclusive and cannot be licensed at all, and the Circular it replaced is a
     * commercial Lineto typeface, so neither can ship inside an app. Figtree is the closest freely
     * licensed equivalent (SIL Open Font License 1.1): same family of shapes, same friendly
     * geometry, same willingness to be set small on a phone screen. The licence travels with it in
     * `assets/licenses/figtree_OFL.txt`, which the OFL requires.
     *
     * Registered at four real weights from instanced static files, because a variable font resolved
     * from one file makes Compose synthesise the bold weights by smearing the regular - which is
     * exactly where a "Spotify-like" look falls apart in small labels.
     */
    val Figtree = FontFamily(
        Font(R.font.figtree_regular, FontWeight.Normal),
        Font(R.font.figtree_medium, FontWeight.Medium),
        Font(R.font.figtree_semibold, FontWeight.SemiBold),
        Font(R.font.figtree_bold, FontWeight.Bold)
    )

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
        FontPreset.FIGTREE -> NeoFontFamilies.Figtree to NeoFontFamilies.Figtree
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

/**
 * Type for a label that has to stay legible on a cheap 4.7" screen.
 *
 * Hard-coded `fontSize = 9.sp` badges are unreadable at arm's length, so the requested size is
 * clamped to a legibility floor. Note the unit: this is **specified sp**, and Compose already
 * multiplies sp by the user's system font size when it draws. The floor is therefore applied to the
 * design value only — scaling by `fontScale` here as well would render a 19sp label at 38sp and
 * reintroduce the clipping this is meant to prevent.
 */
@Composable
@ReadOnlyComposable
fun readableSp(sizeSp: Float, minSp: Float = ScreenMetrics.MICRO_TYPE_FLOOR_SP): TextUnit =
    sizeSp.coerceAtLeast(minSp).sp

/** [readableSp] plus a line height that keeps descenders clear of the line above. */
@Composable
@ReadOnlyComposable
fun readableType(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Medium,
    fontFamily: FontFamily? = null,
    minSp: Float = ScreenMetrics.MICRO_TYPE_FLOOR_SP,
    lineHeightMultiplier: Float = 1.3f
): TextStyle {
    val resolved = sizeSp.coerceAtLeast(minSp)
    return TextStyle(
        fontFamily = fontFamily,
        fontWeight = weight,
        fontSize = resolved.sp,
        lineHeight = (resolved * lineHeightMultiplier).sp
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
