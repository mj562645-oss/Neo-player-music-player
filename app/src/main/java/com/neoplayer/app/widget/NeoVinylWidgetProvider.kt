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

class NeoVinylWidgetProvider : AppWidgetProvider() {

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
            val ids = manager.getAppWidgetIds(ComponentName(context, NeoVinylWidgetProvider::class.java))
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
            val views = RemoteViews(context.packageName, R.layout.widget_neo_player_2x2)

            views.setTextViewText(R.id.widget_title, state.title)
            views.setTextViewText(R.id.widget_artist, state.artist)
            views.setTextViewText(R.id.widget_status_badge, if (state.isPlaying) "PLAYING" else "PAUSED")

            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setImageViewResource(
                R.id.widget_btn_like,
                if (state.isFavourite) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline
            )

            val dir = NeoPlayerWidgetProvider.widgetCacheDir(context)
            NeoPlayerWidgetProvider.bindCachedBitmap(views, R.id.widget_vinyl_art, File(dir, "vinyl.png"), R.drawable.ic_music_disc)
            NeoPlayerWidgetProvider.bindCachedBitmap(views, R.id.widget_backdrop, File(dir, "backdrop_2x2.png"), null)

            val openAppPending = NeoPlayerWidgetProvider.openNowPlayingPendingIntent(context, 300)
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_vinyl_art, openAppPending)

            views.setOnClickPendingIntent(
                R.id.widget_btn_like,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_TOGGLE_LIKE, 301)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_PREV, 302)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_PLAY_PAUSE, 303)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                NeoPlayerWidgetProvider.servicePendingIntent(context, PlaybackService.ACTION_WIDGET_NEXT, 304)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
