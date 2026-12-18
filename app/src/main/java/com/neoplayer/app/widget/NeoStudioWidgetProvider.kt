package com.neoplayer.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.neoplayer.app.R
import com.neoplayer.app.playback.PlaybackService
import java.io.File

class NeoStudioWidgetProvider : AppWidgetProvider() {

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
        if (intent.action == NeoPlayerWidgetProvider.ACTION_WIDGET_UPDATE) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NeoStudioWidgetProvider::class.java))
            ids.forEach { updateSingleWidget(context, manager, it) }
        }
    }

    companion object {
        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val state = NeoPlayerWidgetProvider.readState(context)
            val views = RemoteViews(context.packageName, R.layout.widget_neo_player_4x2)

            views.setTextViewText(R.id.widget_title, state.title)
            views.setTextViewText(R.id.widget_artist, state.artist)
            views.setTextViewText(R.id.widget_album, state.album.ifBlank { "Local Library" })

            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setImageViewResource(
                R.id.widget_btn_like,
                if (state.isFavourite) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline
            )
            views.setImageViewResource(
                R.id.widget_btn_shuffle,
                if (state.shuffleEnabled) R.drawable.ic_widget_shuffle_on else R.drawable.ic_widget_shuffle_off
            )
            views.setImageViewResource(
                R.id.widget_btn_repeat,
                when (state.repeatMode) {
                    2 -> R.drawable.ic_media_repeat_one
                    1 -> R.drawable.ic_media_repeat_all
                    else -> R.drawable.ic_media_repeat_off
                }
            )

            val dir = NeoPlayerWidgetProvider.widgetCacheDir(context)
            NeoPlayerWidgetProvider.bindCachedBitmap(views, R.id.widget_artwork, File(dir, "thumb_large.png"), R.drawable.ic_music_disc)
            NeoPlayerWidgetProvider.bindCachedBitmap(views, R.id.widget_backdrop, File(dir, "backdrop_4x2.png"), null)

            val openAppPending = NeoPlayerWidgetProvider.openNowPlayingPendingIntent(context, 400)
            val openLibraryPending = NeoPlayerWidgetProvider.openLibraryPendingIntent(context, 406)
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_artwork, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_btn_library, openLibraryPending)

            views.setOnClickPendingIntent(
                R.id.widget_btn_shuffle,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_TOGGLE_SHUFFLE, 407)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_like,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_TOGGLE_LIKE, 401)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_PREV, 402)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_PLAY_PAUSE, 403)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_NEXT, 404)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_repeat,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_CYCLE_REPEAT, 405)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
