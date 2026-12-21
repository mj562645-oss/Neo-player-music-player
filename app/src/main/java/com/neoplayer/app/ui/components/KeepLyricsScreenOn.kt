package com.neoplayer.app.ui.components

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import java.util.WeakHashMap

/** View flags apply only while visible; no wake lock or background screen wake permission. */
@Composable
internal fun KeepLyricsScreenOn(enabled: Boolean = true) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val release = if (enabled) LyricsScreenAwake.acquire(view) else ({})
        onDispose { release() }
    }
}

/** Reference-count overlapping sheet/player compositions so one cannot clear the other's flag. */
internal object LyricsScreenAwake {
    private data class Lease(val original: Boolean, var owners: Int)
    private val leases = WeakHashMap<View, Lease>()

    fun acquire(view: View): () -> Unit {
        val lease = leases.getOrPut(view) { Lease(view.keepScreenOn, 0) }
        lease.owners++
        view.keepScreenOn = true
        var released = false
        return {
            if (!released) {
                released = true
                lease.owners--
                if (lease.owners == 0) {
                    view.keepScreenOn = lease.original
                    leases.remove(view)
                }
            }
        }
    }
}
