package com.example.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Wraps content that is drawn **on top of album art** (Now Playing, Lyrics).
 *
 * On those screens the canvas is a dimmed photograph, not the theme background, so the ink has to be
 * white whatever the theme is. Rather than teaching every `autoInk` call site about the artwork, this
 * re-provides a dark background colour for the subtree: `autoInk`, `autoInkMuted` and every glass
 * surface then resolve exactly as they do in dark mode — which is the look the player is built on —
 * while the rest of the app keeps its light theme.
 *
 * It also flags [LocalArtworkSurface] so glass can stay smoked rather than turning white and
 * swallowing its own white text.
 */
@Composable
fun ArtworkSurfaceScope(
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val onArtworkScheme = if (scheme.background.luminance() < 0.4f) {
        scheme
    } else {
        // Only the colours that drive on-artwork ink need to change; the accents stay the user's.
        scheme.copy(
            background = Color(0xFF0B0E14),
            surface = Color(0xFF12151C),
            surfaceVariant = Color(0xFF1A1E27),
            onBackground = Color(0xFFF7F8FC),
            onSurface = Color(0xFFF7F8FC),
            onSurfaceVariant = Color(0xFFB9C0CE),
            outline = Color.White.copy(alpha = 0.16f)
        )
    }
    CompositionLocalProvider(
        LocalArtworkSurface provides true,
        LocalContentColor provides onArtworkScheme.onBackground
    ) {
        MaterialTheme(colorScheme = onArtworkScheme) {
            content()
        }
    }
}
