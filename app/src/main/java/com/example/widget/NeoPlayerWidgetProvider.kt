package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.playback.PlaybackService
import java.io.File
import java.io.FileOutputStream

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
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NeoPlayerWidgetProvider::class.java))
            ids.forEach { updateSingleWidget(context, manager, it) }
        }
    }

    companion object {
        const val ACTION_WIDGET_UPDATE = "com.example.widget.ACTION_WIDGET_UPDATE"
        private const val PREFS_NAME = "neo_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_ARTWORK_URI = "artwork_uri"
        private const val KEY_IS_PLAYING = "is_playing"
        private const val KEY_IS_FAV = "is_fav"
        private const val KEY_REPEAT = "repeat_mode"

        fun saveAndBroadcastState(
            context: Context,
            title: String,
            artist: String,
            artworkUri: String?,
            isPlaying: Boolean,
            isFavourite: Boolean,
            repeatMode: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val previousArt = prefs.getString(KEY_ARTWORK_URI, null)
            prefs.edit()
                .putString(KEY_TITLE, title)
                .putString(KEY_ARTIST, artist)
                .putString(KEY_ARTWORK_URI, artworkUri)
                .putBoolean(KEY_IS_PLAYING, isPlaying)
                .putBoolean(KEY_IS_FAV, isFavourite)
                .putInt(KEY_REPEAT, repeatMode)
                .apply()

            if (artworkUri != previousArt) {
                cacheProcessedWidgetBitmaps(context, artworkUri)
            }

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NeoPlayerWidgetProvider::class.java))
            ids.forEach { updateSingleWidget(context, manager, it) }
        }

        private fun cacheProcessedWidgetBitmaps(context: Context, artworkUri: String?) {
            val dir = File(context.cacheDir, "widget_art").apply { mkdirs() }
            val thumbFile = File(dir, "thumb.png")
            val bgFile = File(dir, "backdrop.png")
            val raw = ArtworkEffects.loadBitmapFromUri(context, artworkUri, 256)
            if (raw != null) {
                val thumb = ArtworkEffects.roundedBitmap(raw, cornerRadiusPx = 22f, targetSize = 144)
                val bg = ArtworkEffects.frostedBackdropBitmap(raw, width = 360, height = 100, cornerRadiusPx = 24f, blurRadius = 16)
                FileOutputStream(thumbFile).use { thumb.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, it) }
                FileOutputStream(bgFile).use { bg.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
                thumb.recycle()
                bg.recycle()
                raw.recycle()
            } else {
                thumbFile.delete()
                bgFile.delete()
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val title = prefs.getString(KEY_TITLE, "Neo Player") ?: "Neo Player"
            val artist = prefs.getString(KEY_ARTIST, "Tap to open library") ?: "Tap to open library"
            val isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false)
            val isFav = prefs.getBoolean(KEY_IS_FAV, false)
            val repeatMode = prefs.getInt(KEY_REPEAT, 0)

            val views = RemoteViews(context.packageName, R.layout.widget_neo_player_4x1)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)

            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setImageViewResource(
                R.id.widget_btn_like,
                if (isFav) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline
            )
            views.setImageViewResource(
                R.id.widget_btn_repeat,
                when (repeatMode) {
                    2 -> R.drawable.ic_media_repeat_one
                    1 -> R.drawable.ic_media_repeat_all
                    else -> R.drawable.ic_media_repeat_off
                }
            )

            val dir = File(context.cacheDir, "widget_art")
            val thumbFile = File(dir, "thumb.png")
            val bgFile = File(dir, "backdrop.png")
            if (thumbFile.exists()) {
                BitmapFactory.decodeFile(thumbFile.absolutePath)?.let {
                    views.setImageViewBitmap(R.id.widget_artwork, it)
                }
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_music_disc)
            }
            if (bgFile.exists()) {
                BitmapFactory.decodeFile(bgFile.absolutePath)?.let {
                    views.setImageViewBitmap(R.id.widget_backdrop, it)
                }
            } else {
                views.setImageViewBitmap(R.id.widget_backdrop, null)
            }

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_now_playing", true)
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                100,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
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

        private fun servicePendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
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
    }
}
