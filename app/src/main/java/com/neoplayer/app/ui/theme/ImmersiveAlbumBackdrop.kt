package com.neoplayer.app.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Compatibility host: foreground switches never replace the paired-image backdrop. */
@Composable
internal fun ImmersiveAlbumBackdrop(artworkUri: String?, showArtwork: Boolean,
    modifier: Modifier = Modifier, seed: String = artworkUri.orEmpty()) {
    Box(modifier.testTag("immersive_album_environment")) {
        NowPlayingArtworkBackdrop(artworkUri, seed, showArtwork,
            Modifier.fillMaxSize().recordWideGlassBackdrop(LocalWideGlassBackdrop.current))
    }
}
