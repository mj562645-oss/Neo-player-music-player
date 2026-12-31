package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.LocalNeoTheme

internal fun dockFadeStops(dark: Boolean): Array<Pair<Float, Color>> {
    val base = if(dark) com.neoplayer.app.ui.theme.NeoBases.darkBackground else com.neoplayer.app.ui.theme.NeoBases.lightBackground
    return arrayOf(0f to base.copy(alpha = 0f), 0.55f to base.copy(alpha = if (dark) 0.82f else 0.85f), 1f to base.copy(alpha = 0.96f))
}

/** Draw-only sibling behind the dock: never a hit target, never changes dock measurements. */
@Composable
internal fun DockBottomFade(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(155.dp).background(Brush.verticalGradient(*dockFadeStops(LocalNeoTheme.current.isDark))).testTag("dock_bottom_fade"))
}
