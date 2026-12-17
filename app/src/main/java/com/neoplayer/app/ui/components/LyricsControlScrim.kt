package com.neoplayer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.neoplayer.app.ui.theme.LocalNeoTheme

/** A transparent-to-black dissolve, never a blurred copy of the lyric text. */
@Composable
internal fun LyricsControlScrim(visible: Boolean, modifier: Modifier = Modifier) {
    val neo = LocalNeoTheme.current
    val strength by animateFloatAsState(if (visible) 1f else 0f,
        tween(if (neo.reducedMotion) 0 else 220), label = "lyricsControlShadow")
    Box(modifier.testTag("lyrics_control_scrim").background(Brush.verticalGradient(
        0f to Color.Transparent,
        0.46f to Color.Black.copy(alpha = 0.40f * strength),
        1f to Color.Black.copy(alpha = 0.72f * strength)
    )))
}
