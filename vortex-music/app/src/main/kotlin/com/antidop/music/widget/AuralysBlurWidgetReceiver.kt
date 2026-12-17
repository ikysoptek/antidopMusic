/**
 * Antidop Musik Project (C) 2026
 *
 * Auralys-style Blur Music + Streak Flame Home Screen Widgets:
 * - AuralysBlurWidgetReceiver (4x2 Landscape, resizable)
 * - AuralysBlurSquareWidgetReceiver (2x2 / 3x2 Kotak / Portrait, resizable)
 */

package com.antidop.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import com.antidop.music.MainActivity
import com.antidop.music.R
import com.antidop.music.playback.MusicService
import com.antidop.music.streak.StreakManager

class AuralysBlurWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (!requestServiceWidgetUpdate(context)) {
            val views = buildDefaultLandscapeViews(context)
            appWidgetIds.forEach { widgetId ->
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
        if (!requestServiceWidgetUpdate(context)) {
            appWidgetManager.updateAppWidget(appWidgetId, buildDefaultLandscapeViews(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        handleAuralysAction(context, intent)
    }

    companion object {
        const val ACTION_AURALYS_PLAY_PAUSE = "com.antidop.music.widget.AURALYS_PLAY_PAUSE"
        const val ACTION_AURALYS_LIKE = "com.antidop.music.widget.AURALYS_LIKE"
        const val ACTION_AURALYS_NEXT = "com.antidop.music.widget.AURALYS_NEXT"
        const val ACTION_AURALYS_PREVIOUS = "com.antidop.music.widget.AURALYS_PREVIOUS"
        const val ACTION_AURALYS_UPDATE = "com.antidop.music.widget.AURALYS_UPDATE"

        internal fun requestServiceWidgetUpdate(context: Context): Boolean {
            if (!MusicService.isRunning) return false
            val intent = Intent(context, MusicService::class.java).apply {
                action = ACTION_AURALYS_UPDATE
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        internal fun handleAuralysAction(context: Context, intent: Intent) {
            val mappedAction = when (intent.action) {
                ACTION_AURALYS_PLAY_PAUSE -> MusicWidgetReceiver.ACTION_PLAY_PAUSE
                ACTION_AURALYS_LIKE -> MusicWidgetReceiver.ACTION_LIKE
                ACTION_AURALYS_NEXT -> MusicWidgetReceiver.ACTION_NEXT
                ACTION_AURALYS_PREVIOUS -> MusicWidgetReceiver.ACTION_PREVIOUS
                else -> return
            }
            val serviceIntent = Intent(context, MusicService::class.java).apply {
                action = mappedAction
                putExtras(intent)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } catch (_: Exception) {
            }
        }

        fun getActionIntent(
            context: Context,
            receiverClass: Class<*>,
            action: String,
            requestCodeOffset: Int
        ): PendingIntent {
            val intent = Intent(context, receiverClass).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCodeOffset + action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun buildDefaultLandscapeViews(context: Context): RemoteViews {
            val streakDays = StreakManager.getCurrentStreakFast(context)
            val flameBmp = FlameBitmapRenderer.render(streakDays, 64)
            val defaultCoverRaw = WidgetBitmapUtils.loadDefaultMusicIconBitmap(context, 192)
            val roundedCover = WidgetBitmapUtils.clipRoundedRect(defaultCoverRaw, 192, 192, 48f)
            defaultCoverRaw.recycle()
            val cornerPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0f else 64f
            val backdrop = WidgetBitmapUtils.renderBlurredCoverBackdrop(null, 600, 280, cornerPx)

            val openIntent = PendingIntent.getActivity(
                context,
                310,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return RemoteViews(context.packageName, R.layout.widget_auralys_blur_landscape).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setInt(R.id.widget_auralys_root, "setBackgroundResource", R.drawable.bg_widget_auralys_clip)
                    setBoolean(R.id.widget_auralys_root, "setClipToOutline", true)
                } else {
                    setInt(R.id.widget_auralys_root, "setBackgroundResource", android.R.color.transparent)
                }
                setImageViewBitmap(R.id.widget_auralys_backdrop, backdrop)
                setImageViewBitmap(R.id.widget_auralys_cover, roundedCover)
                setTextViewText(R.id.widget_auralys_title, context.getString(R.string.no_song_playing))
                setTextViewText(R.id.widget_auralys_artist, context.getString(R.string.tap_to_open))
                setImageViewBitmap(R.id.widget_auralys_streak_icon, flameBmp)
                setTextViewText(R.id.widget_auralys_streak_count, streakDays.toString())
                setImageViewResource(R.id.widget_auralys_like, R.drawable.ic_widget_auralys_heart_outline)
                setImageViewResource(R.id.widget_auralys_play_pause, R.drawable.ic_widget_play_black)
                setProgressBar(R.id.widget_auralys_progress, 10000, 0, false)
                setTextViewText(R.id.widget_auralys_pos, "0:00")
                setTextViewText(R.id.widget_auralys_dur, "0:00")

                setOnClickPendingIntent(R.id.widget_auralys_cover, openIntent)
                setOnClickPendingIntent(R.id.widget_auralys_info_container, openIntent)
                setOnClickPendingIntent(
                    R.id.widget_auralys_like,
                    getActionIntent(context, AuralysBlurWidgetReceiver::class.java, ACTION_AURALYS_LIKE, 400)
                )
                setOnClickPendingIntent(
                    R.id.widget_auralys_prev,
                    getActionIntent(context, AuralysBlurWidgetReceiver::class.java, ACTION_AURALYS_PREVIOUS, 400)
                )
                setOnClickPendingIntent(
                    R.id.widget_auralys_play_pause,
                    getActionIntent(context, AuralysBlurWidgetReceiver::class.java, ACTION_AURALYS_PLAY_PAUSE, 400)
                )
                setOnClickPendingIntent(
                    R.id.widget_auralys_next,
                    getActionIntent(context, AuralysBlurWidgetReceiver::class.java, ACTION_AURALYS_NEXT, 400)
                )
            }
        }

        fun buildDefaultSquareViews(context: Context): RemoteViews {
            val streakDays = StreakManager.getCurrentStreakFast(context)
            val flameBmp = FlameBitmapRenderer.render(streakDays, 64)
            val defaultCoverRaw = WidgetBitmapUtils.loadDefaultMusicIconBitmap(context, 180)
            val roundedCover = WidgetBitmapUtils.clipRoundedRect(defaultCoverRaw, 180, 180, 44f)
            defaultCoverRaw.recycle()
            val cornerPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0f else 64f
            val backdrop = WidgetBitmapUtils.renderBlurredCoverBackdrop(null, 400, 400, cornerPx)

            val openIntent = PendingIntent.getActivity(
                context,
                311,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return RemoteViews(context.packageName, R.layout.widget_auralys_blur_square).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setInt(R.id.widget_auralys_sq_root, "setBackgroundResource", R.drawable.bg_widget_auralys_clip)
                    setBoolean(R.id.widget_auralys_sq_root, "setClipToOutline", true)
                } else {
                    setInt(R.id.widget_auralys_sq_root, "setBackgroundResource", android.R.color.transparent)
                }
                setImageViewBitmap(R.id.widget_auralys_sq_backdrop, backdrop)
                setImageViewBitmap(R.id.widget_auralys_sq_cover, roundedCover)
                setTextViewText(R.id.widget_auralys_sq_title, context.getString(R.string.no_song_playing))
                setTextViewText(R.id.widget_auralys_sq_artist, context.getString(R.string.tap_to_open))
                setImageViewBitmap(R.id.widget_auralys_sq_streak_icon, flameBmp)
                setTextViewText(R.id.widget_auralys_sq_streak_count, streakDays.toString())
                setImageViewResource(R.id.widget_auralys_sq_like, R.drawable.ic_widget_auralys_heart_outline)
                setImageViewResource(R.id.widget_auralys_sq_play_pause, R.drawable.ic_widget_play_black)
                setProgressBar(R.id.widget_auralys_sq_progress, 10000, 0, false)
                setTextViewText(R.id.widget_auralys_sq_pos, "0:00")
                setTextViewText(R.id.widget_auralys_sq_dur, "0:00")

                setOnClickPendingIntent(R.id.widget_auralys_sq_header, openIntent)
                setOnClickPendingIntent(R.id.widget_auralys_sq_cover, openIntent)
                setOnClickPendingIntent(
                    R.id.widget_auralys_sq_like,
                    getActionIntent(context, AuralysBlurSquareWidgetReceiver::class.java, ACTION_AURALYS_LIKE, 500)
                )
                setOnClickPendingIntent(
                    R.id.widget_auralys_sq_prev,
                    getActionIntent(context, AuralysBlurSquareWidgetReceiver::class.java, ACTION_AURALYS_PREVIOUS, 500)
                )
                setOnClickPendingIntent(
                    R.id.widget_auralys_sq_play_pause,
                    getActionIntent(context, AuralysBlurSquareWidgetReceiver::class.java, ACTION_AURALYS_PLAY_PAUSE, 500)
                )
                setOnClickPendingIntent(
                    R.id.widget_auralys_sq_next,
                    getActionIntent(context, AuralysBlurSquareWidgetReceiver::class.java, ACTION_AURALYS_NEXT, 500)
                )
            }
        }

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appContext)
            val landscapeIds = mgr.getAppWidgetIds(ComponentName(appContext, AuralysBlurWidgetReceiver::class.java))
            val squareIds = mgr.getAppWidgetIds(ComponentName(appContext, AuralysBlurSquareWidgetReceiver::class.java))
            if (landscapeIds.isEmpty() && squareIds.isEmpty()) return

            if (requestServiceWidgetUpdate(appContext)) return

            if (landscapeIds.isNotEmpty()) {
                val views = buildDefaultLandscapeViews(appContext)
                landscapeIds.forEach { mgr.updateAppWidget(it, views) }
            }
            if (squareIds.isNotEmpty()) {
                val views = buildDefaultSquareViews(appContext)
                squareIds.forEach { mgr.updateAppWidget(it, views) }
            }
        }
    }
}

class AuralysBlurSquareWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (!AuralysBlurWidgetReceiver.requestServiceWidgetUpdate(context)) {
            val views = AuralysBlurWidgetReceiver.buildDefaultSquareViews(context)
            appWidgetIds.forEach { widgetId ->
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
        if (!AuralysBlurWidgetReceiver.requestServiceWidgetUpdate(context)) {
            appWidgetManager.updateAppWidget(
                appWidgetId,
                AuralysBlurWidgetReceiver.buildDefaultSquareViews(context)
            )
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        AuralysBlurWidgetReceiver.handleAuralysAction(context, intent)
    }
}
