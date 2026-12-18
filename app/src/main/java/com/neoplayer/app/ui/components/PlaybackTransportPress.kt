package com.neoplayer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.LocalPlaybackForeground

internal fun playbackPressTint(light: Boolean): Color =
    (if (light) Color.Black else Color.White).copy(alpha = 0.08f)

/** One click owner. An inset tint, rather than a new outline/ripple, preserves the glass rim. */
internal fun Modifier.playbackTransportClick(onLightSurface: Boolean = false, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalNeoTheme.current.reducedMotion
    val strength by animateFloatAsState(if (pressed) 1f else 0f,
        tween(if (reduced) 0 else 100), label = "transportPressTint")
    val tint = playbackPressTint(onLightSurface || LocalPlaybackForeground.current?.deepInk == true)
    this.drawBehind {
        if (strength > 0f) drawCircle(tint.copy(alpha = tint.alpha * strength))
    }.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
}
