/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.antidop.music.MainActivity
import com.antidop.music.R
import com.antidop.music.streak.StreakManager

class StreakWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val views = buildStreakRemoteViews(context)
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        appWidgetManager.updateAppWidget(appWidgetId, buildStreakRemoteViews(context))
    }

    private fun buildStreakRemoteViews(context: Context): RemoteViews {
        val days = StreakManager.getCurrentStreakFast(context)
        val statusText = when {
            days <= 0 -> "Putar musik hari ini"
            days <= 10 -> "Percikan • Jaga ritme!"
            days <= 30 -> "Membara • Makin solid!"
            days <= 70 -> "Berkobar • Tanpa henti!"
            days <= 100 -> "Api Ungu • Legenda!"
            days <= 200 -> "Plasma Biru • On Fire!"
            else -> "Kosmik • Abadi Menyala"
        }

        val openIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            2026,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val flameBmp = FlameBitmapRenderer.render(days, 256)

        return RemoteViews(context.packageName, R.layout.widget_streak).apply {
            setImageViewBitmap(R.id.widget_streak_icon, flameBmp)
            setTextViewText(R.id.widget_streak_days, if (days >= 999) "999+ Hari" else "$days Hari")
            setTextViewText(R.id.widget_streak_status, statusText)
            setOnClickPendingIntent(R.id.widget_streak_root, pendingIntent)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, StreakWidgetReceiver::class.java))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, StreakWidgetReceiver::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
