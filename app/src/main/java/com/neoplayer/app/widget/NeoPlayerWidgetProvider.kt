package com.neoplayer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.RemoteViews
import com.neoplayer.app.MainActivity
import com.neoplayer.app.R
import com.neoplayer.app.playback.PlaybackService
import java.io.File
import java.io.FileOutputStream

data class NeoWidgetState(
    val title: String,
    val artist: String,
    val album: String,
    val isPlaying: Boolean,
    val isFavourite: Boolean,
    val repeatMode: Int,
    val shuffleEnabled: Boolean
)

class NeoPlayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_UPDATE) {
            updateAllProviders(context)
        }
    }

    companion object {
        const val ACTION_WIDGET_UPDATE = "com.neoplayer.app.widget.ACTION_WIDGET_UPDATE"
        private const val PREFS_NAME = "neo_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_ALBUM = "album"
        private const val KEY_ARTWORK_URI = "artwork_uri"
        private const val KEY_IS_PLAYING = "is_playing"
        private const val KEY_IS_FAV = "is_fav"
        private const val KEY_REPEAT = "repeat_mode"
        private const val KEY_SHUFFLE = "shuffle_enabled"

        fun saveAndBroadcastState(
            context: Context,
            title: String,
            artist: String,
            album: String = "Local Library",
            artworkUri: String?,
            isPlaying: Boolean,
            isFavourite: Boolean,
            repeatMode: Int,
            shuffleEnabled: Boolean = false
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val previousArt = prefs.getString(KEY_ARTWORK_URI, null)
            prefs.edit()
                .putString(KEY_TITLE, title)
                .putString(KEY_ARTIST, artist)
                .putString(KEY_ALBUM, album)
                .putString(KEY_ARTWORK_URI, artworkUri)
                .putBoolean(KEY_IS_PLAYING, isPlaying)
                .putBoolean(KEY_IS_FAV, isFavourite)
                .putInt(KEY_REPEAT, repeatMode)
                .putBoolean(KEY_SHUFFLE, shuffleEnabled)
                .apply()

            val dir = File(context.cacheDir, "widget_art")
            val needsArtRefresh = artworkUri != previousArt ||
                (!artworkUri.isNullOrBlank() && !File(dir, "vinyl.png").exists())
            if (needsArtRefresh) {
                cacheProcessedWidgetBitmaps(context, artworkUri)
            }

            updateAllProviders(context)
        }

        fun updateAllProviders(context: Context) {
            val manager = AppWidgetManager.getInstance(context)

            manager.getAppWidgetIds(ComponentName(context, NeoPlayerWidgetProvider::class.java))
                .forEach { updateSingleWidget(context, manager, it) }

            manager.getAppWidgetIds(ComponentName(context, NeoEditorialWidgetProvider::class.java))
                .forEach { NeoEditorialWidgetProvider.updateSingleWidget(context, manager, it) }

            manager.getAppWidgetIds(ComponentName(context, NeoCompactWidgetProvider::class.java))
                .forEach { NeoCompactWidgetProvider.updateSingleWidget(context, manager, it) }

            manager.getAppWidgetIds(ComponentName(context, NeoVinylWidgetProvider::class.java))
                .forEach { NeoVinylWidgetProvider.updateSingleWidget(context, manager, it) }

            manager.getAppWidgetIds(ComponentName(context, NeoStudioWidgetProvider::class.java))
                .forEach { NeoStudioWidgetProvider.updateSingleWidget(context, manager, it) }
        }

        fun readState(context: Context): NeoWidgetState {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return NeoWidgetState(
                title = prefs.getString(KEY_TITLE, "Neo Player") ?: "Neo Player",
                artist = prefs.getString(KEY_ARTIST, "Tap to browse music") ?: "Tap to browse music",
                album = prefs.getString(KEY_ALBUM, "Local Library") ?: "Local Library",
                isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false),
                isFavourite = prefs.getBoolean(KEY_IS_FAV, false),
                repeatMode = prefs.getInt(KEY_REPEAT, 0),
                shuffleEnabled = prefs.getBoolean(KEY_SHUFFLE, false)
            )
        }

        fun bindCachedBitmap(
            views: RemoteViews,
            viewId: Int,
            file: File,
            fallbackResId: Int?
        ) {
            if (file.exists()) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) {
                    views.setImageViewBitmap(viewId, bmp)
                    return
                }
            }
            if (fallbackResId != null) {
                views.setImageViewResource(viewId, fallbackResId)
            } else {
                views.setImageViewBitmap(viewId, null)
            }
        }

        fun widgetCacheDir(context: Context): File = File(context.cacheDir, "widget_art")

        private fun cacheProcessedWidgetBitmaps(context: Context, artworkUri: String?) {
            val dir = widgetCacheDir(context).apply { mkdirs() }
            val thumbFile = File(dir, "thumb.png")
            val thumbLargeFile = File(dir, "thumb_large.png")
            val vinylFile = File(dir, "vinyl.png")
            val bgFile = File(dir, "backdrop.png")
            val bg2x2File = File(dir, "backdrop_2x2.png")
            val bg4x2File = File(dir, "backdrop_4x2.png")

            val raw = ArtworkEffects.loadBitmapFromUri(context, artworkUri, 320)
            if (raw != null) {
                savePng(thumbFile, ArtworkEffects.roundedBitmap(raw, cornerRadiusPx = 22f, targetSize = 144), 95)
                savePng(thumbLargeFile, ArtworkEffects.roundedBitmap(raw, cornerRadiusPx = 28f, targetSize = 196), 95)
                savePng(vinylFile, ArtworkEffects.circularVinylBitmap(raw, targetSize = 180), 95)
                savePng(bgFile, ArtworkEffects.frostedBackdropBitmap(raw, width = 360, height = 100, cornerRadiusPx = 24f, blurRadius = 16), 90)
                savePng(bg2x2File, ArtworkEffects.frostedBackdropBitmap(raw, width = 260, height = 260, cornerRadiusPx = 28f, blurRadius = 18), 90)
                savePng(bg4x2File, ArtworkEffects.frostedBackdropBitmap(raw, width = 420, height = 220, cornerRadiusPx = 28f, blurRadius = 18), 90)
                raw.recycle()
            } else {
                listOf(thumbFile, thumbLargeFile, vinylFile, bgFile, bg2x2File, bg4x2File).forEach { it.delete() }
            }
        }

        private fun savePng(file: File, bitmap: Bitmap, quality: Int) {
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, quality, it) }
            bitmap.recycle()
        }

        fun openNowPlayingPendingIntent(context: Context, reqCode: Int): PendingIntent {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_now_playing", true)
            }
            return PendingIntent.getActivity(
                context,
                reqCode,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun openLibraryPendingIntent(context: Context, reqCode: Int): PendingIntent {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_library", true)
            }
            return PendingIntent.getActivity(
                context,
                reqCode,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun servicePendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, PlaybackService::class.java).apply { this.action = action }
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                PendingIntent.getService(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val state = readState(context)
            val views = RemoteViews(context.packageName, R.layout.widget_neo_player_4x1)
            views.setTextViewText(R.id.widget_title, state.title)
            views.setTextViewText(R.id.widget_artist, state.artist)

            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setImageViewResource(
                R.id.widget_btn_like,
                if (state.isFavourite) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline
            )
            views.setImageViewResource(
                R.id.widget_btn_repeat,
                when (state.repeatMode) {
                    2 -> R.drawable.ic_media_repeat_one
                    1 -> R.drawable.ic_media_repeat_all
                    else -> R.drawable.ic_media_repeat_off
                }
            )

            val dir = widgetCacheDir(context)
            bindCachedBitmap(views, R.id.widget_artwork, File(dir, "thumb.png"), R.drawable.ic_music_disc)
            bindCachedBitmap(views, R.id.widget_backdrop, File(dir, "backdrop.png"), null)

            val openAppPending = openNowPlayingPendingIntent(context, 100)
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_artwork, openAppPending)

            views.setOnClickPendingIntent(
                R.id.widget_btn_like,
                servicePendingIntent(context, PlaybackService.ACTION_WIDGET_TOGGLE_LIKE, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                servicePendingIntent(context, PlaybackService.ACTION_WIDGET_PREV, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                servicePendingIntent(context, PlaybackService.ACTION_WIDGET_PLAY_PAUSE, 103)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                servicePendingIntent(context, PlaybackService.ACTION_WIDGET_NEXT, 104)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_repeat,
                servicePendingIntent(context, PlaybackService.ACTION_WIDGET_CYCLE_REPEAT, 105)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
