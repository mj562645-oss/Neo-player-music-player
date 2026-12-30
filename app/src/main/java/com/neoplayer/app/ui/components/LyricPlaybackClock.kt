package com.neoplayer.app.ui.components

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.neoplayer.app.playback.LyricPlaybackSample
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Injected by the AppContainer-backed shell; previews/tests can keep their explicit position. */
internal val LocalLyricPlaybackReader = staticCompositionLocalOf<((Long?) -> LyricPlaybackSample?)?> { null }

/** One visible-lyrics clock. No wall-clock extrapolation, global 60Hz state or background polling. */
@Composable
internal fun rememberLyricPlaybackPosition(trackId: Long?, fallbackPositionMs: Long, isPlaying: Boolean): State<Long> {
    val fallback = rememberUpdatedState(fallbackPositionMs)
    val reader = LocalLyricPlaybackReader.current ?: return fallback
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val position = remember(trackId) { mutableLongStateOf(fallbackPositionMs) }
    SideEffect {
        if (!isPlaying) position.longValue = reader(trackId)?.positionMs ?: fallbackPositionMs
    }
    LaunchedEffect(trackId, reader, lifecycle, isPlaying) {
        if (trackId == null || !isPlaying) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                // The source is Media3 currentPosition, including seeks, speed, pauses and buffering.
                position.longValue = reader(trackId)?.positionMs ?: fallback.value
                delay(16L)
            }
        }
    }
    return position
}
