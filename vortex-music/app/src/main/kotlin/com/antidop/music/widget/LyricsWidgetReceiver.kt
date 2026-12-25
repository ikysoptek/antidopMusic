/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import com.antidop.music.MainActivity
import com.antidop.music.R
import com.antidop.music.playback.MusicService

/**
 * Widget Antidop Lirik: baris aktif + berikutnya di atas latar cover blur.
 * Isi diperbarui AntidopWidgetManager dari MusicService memakai sumber
 * lirik + jam posisi yang sama dengan Dynamic Island/layar kunci.
 */
class LyricsWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (MusicService.isRunning) {
            requestServiceUpdate(context)
        } else {
            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_antidop_lyrics)
                views.setTextViewText(
                    R.id.widget_antidop_lyrics_active,
                    context.getString(R.string.widget_lyrics_empty_title)
                )
                views.setTextViewText(
                    R.id.widget_antidop_lyrics_next,
                    context.getString(R.string.widget_lyrics_empty_sub)
                )
                views.setTextViewText(
                    R.id.widget_antidop_lyrics_footer,
                    context.getString(R.string.widget_lyrics_name)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_antidop_lyrics_root,
                    getOpenAppIntent(context)
                )
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        if (MusicService.isRunning) {
            requestServiceUpdate(context)
        }
    }

    private fun requestServiceUpdate(context: Context) {
        val intent = Intent(context, MusicService::class.java).apply {
            action = MusicWidgetReceiver.ACTION_UPDATE_WIDGET
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) {
            // Service might be restricted in background
        }
    }

    private fun getOpenAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        return PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
