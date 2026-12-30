package com.neoplayer.app.data.media

import android.content.Context
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only Coil's disposable caches. Never recursively clear app cacheDir: downloads, edits,
 * exports and transient selection snapshots can be active there. Source artwork stays intact.
 */
suspend fun clearImageCaches(context: Context) = withContext(Dispatchers.IO) {
    val loader=context.imageLoader
    loader.memoryCache?.clear()
    loader.diskCache?.clear()
    Unit
}
