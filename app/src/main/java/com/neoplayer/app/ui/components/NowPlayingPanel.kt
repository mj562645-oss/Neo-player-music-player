package com.neoplayer.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Only the foreground consumes these insets. The ambient layer must remain edge to edge. */
internal val LocalPlayerSafeInsets = staticCompositionLocalOf<WindowInsets?> { null }

@Composable
internal fun NowPlayingPanel(
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.safeDrawing,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalPlayerSafeInsets provides insets) {
        Box(modifier.fillMaxSize().testTag("now_playing_panel")) { content() }
    }
}
