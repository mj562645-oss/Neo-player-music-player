package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.LocalNeoTheme

/** Frame the expanded player, not just its controls. Consuming safe insets here also prevents
 * the player's internal chrome from applying the same system-bar padding a second time.
 * Playback and the existing portrait/wide/lyrics layouts remain owned by NowPlayingScreen.
 */
@Composable
internal fun NowPlayingPanel(
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.safeDrawing,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(LocalNeoTheme.current.cornerStyle.cardRadius + 6.dp)
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f))) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(insets).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Box(Modifier.fillMaxSize().shadow(16.dp, shape).clip(shape)
                .border(1.dp, Color.White.copy(alpha = 0.14f), shape).testTag("now_playing_panel")) {
                content()
            }
        }
    }
}
