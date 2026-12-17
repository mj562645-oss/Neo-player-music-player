package com.neoplayer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal data class MiniPlayerSwipe(val gestures: Modifier, val contentMotion: Modifier)

/** Horizontal touch slop locks the axis; taps and vertical gestures are never consumed here. */
@Composable
internal fun rememberMiniPlayerSwipe(trackId: Long, reducedMotion: Boolean,
    onNext: () -> Unit, onPrevious: () -> Unit): MiniPlayerSwipe {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val threshold = with(density) { 56.dp.toPx() }
    val limit = with(density) { 120.dp.toPx() }
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    var drag by remember(trackId) { mutableFloatStateOf(0f) }
    val visual by animateFloatAsState(if (reducedMotion) 0f else drag,
        spring(dampingRatio = 0.82f, stiffness = 550f), label = "miniPlayerSwipe")
    val gestures = Modifier.pointerInput(trackId, threshold, limit) {
        detectHorizontalDragGestures(
            onDragStart = { drag = 0f },
            onDragCancel = { drag = 0f },
            onDragEnd = {
                val displacement = drag
                drag = 0f
                if (abs(displacement) >= threshold) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (displacement < 0f) next() else previous()
                }
            },
            onHorizontalDrag = { change, amount ->
                change.consume()
                drag = (drag + amount).coerceIn(-limit, limit)
            }
        )
    }.semantics {
        customActions = listOf(
            CustomAccessibilityAction("Next track") { next(); true },
            CustomAccessibilityAction("Previous track") { previous(); true }
        )
    }
    return MiniPlayerSwipe(gestures, Modifier.graphicsLayer {
        translationX = visual
        alpha = if (reducedMotion) 1f else (1f - abs(visual) / (limit * 4f)).coerceIn(0.75f, 1f)
    })
}
