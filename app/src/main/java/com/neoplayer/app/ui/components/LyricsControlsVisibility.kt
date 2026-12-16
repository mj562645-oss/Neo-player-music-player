package com.neoplayer.app.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay

internal class LyricsControlsVisibility {
    var shown by mutableStateOf(true)
        private set
    var holding by mutableStateOf(false)
        private set
    var activity by mutableIntStateOf(0)
        private set
    fun reveal() { shown = true; activity++ }
    fun beginTouch() { holding = true; reveal() }
    fun endTouch() { holding = false; activity++ }
    fun hide() { shown = false }
    fun visible(lyrics: Boolean, playing: Boolean, buffering: Boolean): Boolean =
        !lyrics || !playing || buffering || holding || shown
}

@Composable
internal fun rememberLyricsControlsVisibility(
    lyrics: Boolean, playing: Boolean, buffering: Boolean, trackId: Long?
): LyricsControlsVisibility {
    val state = remember { LyricsControlsVisibility() }
    LaunchedEffect(lyrics, playing, buffering, trackId) { state.reveal() }
    LaunchedEffect(lyrics, playing, buffering, trackId, state.activity, state.holding) {
        if (lyrics && playing && !buffering && !state.holding && state.shown) {
            delay(3_000)
            state.hide()
        }
    }
    return state
}

/** Observe without consuming any pointer changes. Sliders, line taps and vertical list drags keep
 * their gestures; holding a thumb on either slider cannot time out and remove it from the screen.
 */
internal fun Modifier.lyricsControlTouches(
    state: LyricsControlsVisibility, playing: Boolean, buffering: Boolean
): Modifier = pointerInput(state, playing, buffering) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // Every touch reveals; tapping an already visible background renews the grace period,
        // never unexpectedly hides transport. Children retain ownership of the gesture.
        state.beginTouch()
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Final)
            } while (event.changes.any { it.pressed })
        } finally { state.endTouch() }
    }
}
