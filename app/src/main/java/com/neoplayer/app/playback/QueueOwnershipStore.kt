package com.neoplayer.app.playback

import android.content.Context
import android.os.Bundle
import androidx.media3.common.MediaItem
import org.json.JSONArray
import org.json.JSONObject

/** Separate from Room's local-ID resume projection; no URI, lyric or account data is stored here. */
internal class QueueOwnershipStore(context: Context) {
    private val preferences = context.getSharedPreferences("queue_ownership", Context.MODE_PRIVATE)
    fun save(items: List<MediaItem>) {
        val local = items.withIndex().filter { it.value.mediaId.toLongOrNull()?.let { id -> id > 0 } == true }
        val array = JSONArray()
        local.forEach { (index, item) ->
            val extras = item.mediaMetadata.extras
            array.put(JSONObject().put("id", item.mediaId)
                .put("token", extras?.getString(QUEUE_TOKEN) ?: "restored:$index:${item.mediaId}")
                .put("manual", extras?.getBoolean(QUEUE_MANUAL) == true)
                .put("source", extras?.getString(QUEUE_SOURCE) ?: "Restored queue")
                .put("playlistId", extras?.getLong(QUEUE_PLAYLIST, 0L) ?: 0L))
        }
        preferences.edit().putString("snapshot", array.toString()).apply()
    }
    fun restore(items: List<MediaItem>): List<MediaItem> = restoreOwnership(items, preferences.getString("snapshot", null))
}

/** Exact occurrence sequence, not a track-ID map: duplicate songs may have different owners. */
internal fun restoreOwnership(items: List<MediaItem>, snapshot: String?): List<MediaItem> {
    val array = runCatching { JSONArray(snapshot ?: "[]") }.getOrNull()
    val matches = array != null && array.length() == items.size && items.indices.all {
        array.optJSONObject(it)?.optString("id") == items[it].mediaId
    }
    if (!matches) return items.map { it.ownedQueueItem(false, "Restored queue") }
    return items.mapIndexed { index, item ->
        val row = array!!.getJSONObject(index)
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
            putString(QUEUE_TOKEN, row.optString("token").ifBlank { "restored:$index:${item.mediaId}" })
            putBoolean(QUEUE_MANUAL, row.optBoolean("manual"))
            putString(QUEUE_SOURCE, row.optString("source", "Restored queue"))
            remove(QUEUE_PLAYLIST)
            row.optLong("playlistId").takeIf { it > 0 }?.let { putLong(QUEUE_PLAYLIST, it) }
        }
        item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }
}
