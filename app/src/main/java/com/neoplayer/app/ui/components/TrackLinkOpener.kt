package com.neoplayer.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Opens a licensed catalogue page (currently always Deezer) for the *whole* song.
 *
 * This exists because the app is only allowed to stream Deezer's 30-second preview: when a
 * listener wants the full track, the honest route is Deezer's own player, which has the licence
 * and pays the artist. Nothing here fetches, caches or saves audio — it hands off a track page.
 */
class TrackLinkOpener(private val context: Context) {

    /** Deezer's own package, so the track opens in the installed app when there is one. */
    private val deezerPackages = listOf("deezer.android.app")

    fun open(url: String) {
        if (url.isBlank()) return
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return

        // 1. Try Deezer itself. Starting the intent is the cheapest existence check: if the app is
        //    missing this throws ActivityNotFoundException and we fall straight through.
        for (pkg in deezerPackages) {
            val handled = runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri)
                        .addCategory(Intent.CATEGORY_BROWSABLE)
                        .setPackage(pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
            if (handled) return
        }

        // 2. Otherwise the browser / deezer.com.
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri)
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

@Composable
fun rememberTrackLinkOpener(): TrackLinkOpener {
    val context = LocalContext.current
    return remember(context) { TrackLinkOpener(context) }
}
