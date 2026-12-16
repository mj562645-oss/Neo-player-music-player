package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/** Full-bleed expanded player below the top safe area. Only the top inset is consumed here;
 * NowPlayingScreen still protects its controls from side cutouts and bottom system navigation.
 * The ambient canvas, unlike the controls, reaches both sides and the physical bottom edge.
 */
@Composable
internal fun NowPlayingPanel(
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.safeDrawing,
    content: @Composable () -> Unit
) {
    Box(modifier.fillMaxSize().background(Color(0xFF0E0E12))) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(insets.only(WindowInsetsSides.Top))) {
            Box(Modifier.fillMaxSize().testTag("now_playing_panel")) { content() }
        }
    }
}
