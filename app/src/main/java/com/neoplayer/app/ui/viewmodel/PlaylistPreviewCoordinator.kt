package com.neoplayer.app.ui.viewmodel

import com.neoplayer.app.data.media.NeoGeneratedMix
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlaylistPreviewState(val mix: NeoGeneratedMix? = null, val loading: Boolean = false, val error: String? = null)

/** Latest request wins; editing/dismissal cancels work and invalidates every old completion. */
class PlaylistPreviewCoordinator(private val scope: CoroutineScope, private val generate: suspend (String) -> NeoGeneratedMix) {
    private var revision = 0
    private var job: Job? = null
    private val mutable = MutableStateFlow(PlaylistPreviewState())
    val state = mutable.asStateFlow()
    fun clear() { revision++;job?.cancel();job=null;mutable.value=PlaylistPreviewState() }
    fun preview(prompt: String) {
        clear()
        val request=revision
        mutable.value=PlaylistPreviewState(loading=true)
        job=scope.launch {
            try {
                val mix=withTimeout(20_000) { generate(prompt) }
                ensureActive()
                if(request==revision) mutable.value=PlaylistPreviewState(mix=mix)
            } catch(timeout: TimeoutCancellationException) {
                // Own timeout leaves this job active; a parent's timeout must still cancel us.
                currentCoroutineContext().ensureActive()
                if(request==revision) mutable.value=PlaylistPreviewState(error="Playlist preview timed out. Try fewer filters or retry.")
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(_: Exception) {
                if(request==revision) mutable.value=PlaylistPreviewState(error="Could not build this playlist preview. Your playlists were not changed. Try again.")
            }
        }
    }
}
