/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.antidop.music.MainActivity
import com.antidop.music.R
import com.antidop.music.db.MusicDatabase
import com.antidop.music.lyrics.LiveLyricsRepository
import com.antidop.music.lyrics.LyricsClockAnchor
import com.antidop.music.lyrics.syncActiveIndex
import com.antidop.music.streak.StreakManager
import com.antidop.music.ui.utils.resolveArtworkUrl
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AntidopWidgetManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase
) {
    private val imageLoader by lazy {
        ImageLoader.Builder(context)
            .crossfade(false)
            .build()
    }

    // Cache for album art & pre-rendered Liquid Glass backdrops to avoid redundant CPU work on 200ms ticks
    private var cachedArtworkUri: String? = null
    private var cachedAlbumArt: Bitmap? = null
    private var cachedGlassBackdropFull: Bitmap? = null
    private var cachedGlassBackdropWide: Bitmap? = null
    private var cachedGlassBackdropSquare: Bitmap? = null

    // Widget Antidop Pemutar + Lirik (referensi video pengguna)
    private var cachedPlayerBackdrop: Bitmap? = null
    private var cachedLyricsBackdrop: Bitmap? = null
    private var cachedPlayerCover: Bitmap? = null
    private var lastLyricsWidgetSignature: String? = null
    private val lyricsClockAnchor = LyricsClockAnchor()

    // Auralys Blur + Streak cached bitmaps
    private var cachedAuralysBackdropLandscape: Bitmap? = null
    private var cachedAuralysBackdropSquare: Bitmap? = null
    private var cachedAuralysCover: Bitmap? = null
    private var cachedStreakDays: Int = -1
    private var cachedMiniFlameBitmap: Bitmap? = null

    fun hasActiveWidgets(): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        return appWidgetManager.getAppWidgetIds(ComponentName(context, MusicWidgetReceiver::class.java)).isNotEmpty() ||
            appWidgetManager.getAppWidgetIds(ComponentName(context, LyricsWidgetReceiver::class.java)).isNotEmpty()
    }

    fun hasActiveLyricsWidget(): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        return appWidgetManager.getAppWidgetIds(
            ComponentName(context, LyricsWidgetReceiver::class.java)
        ).isNotEmpty()
    }

    suspend fun updateWidgets(
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long = 0,
        currentPosition: Long = 0,
        songId: String? = null,
        lyricsOffsetMs: Long = 0,
        playbackSpeed: Float = 1f
    ) {
        if (!hasActiveWidgets()) return
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val normalizedArtworkUri = resolveArtworkUrl(artworkUri)

        val albumArt: Bitmap?
        if (normalizedArtworkUri != null && normalizedArtworkUri == cachedArtworkUri && cachedAlbumArt != null) {
            albumArt = cachedAlbumArt
        } else {
            albumArt = normalizedArtworkUri?.let { loadAlbumArt(it, 480) }
            cachedArtworkUri = normalizedArtworkUri
            cachedAlbumArt = albumArt
            cachedPlayerBackdrop = null
            cachedLyricsBackdrop = null
            cachedPlayerCover = null
            lastLyricsWidgetSignature = null
        }

        val cornerPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0f else 84f
        val playerBackdrop = cachedPlayerBackdrop
            ?: WidgetBitmapUtils.renderBlurredCoverBackdrop(albumArt, 720, 360, cornerPx).also {
                cachedPlayerBackdrop = it
            }
        val lyricsBackdrop = cachedLyricsBackdrop
            ?: WidgetBitmapUtils.renderBlurredCoverBackdrop(albumArt, 720, 430, cornerPx).also {
                cachedLyricsBackdrop = it
            }
        val playerCover = cachedPlayerCover ?: run {
            val raw = albumArt ?: WidgetBitmapUtils.loadDefaultMusicIconBitmap(context, 360)
            val rounded = WidgetBitmapUtils.clipRoundedRect(raw, 360, 360, 54f)
            if (albumArt == null) raw.recycle()
            cachedPlayerCover = rounded
            rounded
        }

        // 1. Widget Antidop Pemutar (provider lama MusicWidgetReceiver,
        //    tampilan baru persis referensi: cover besar kiri, latar blur)
        val playerIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, MusicWidgetReceiver::class.java)
        )
        if (playerIds.isNotEmpty()) {
            val playCount = songId?.let { id ->
                runCatching { database.getLifetimePlayCount(id).firstOrNull() }.getOrNull()
            }
            val views = createAntidopPlayerRemoteViews(
                title = title,
                artist = artist,
                coverBitmap = playerCover,
                backdropBitmap = playerBackdrop,
                playCount = playCount,
                isPlaying = isPlaying,
                isLiked = isLiked,
                duration = duration,
                currentPosition = currentPosition
            )
            playerIds.forEach { widgetId ->
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }

        // 2. Widget Antidop Lirik: sumber + jam yang sama dengan
        //    Island/lockscreen (LiveLyricsRepository + LyricsClockAnchor
        //    + syncActiveIndex + lyricsOffset per lagu). RemoteViews hanya
        //    dikirim ulang bila baris aktif/berikutnya/footer berubah,
        //    jadi tick 1 detik tidak membanjiri launcher.
        val lyricsIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, LyricsWidgetReceiver::class.java)
        )
        if (lyricsIds.isNotEmpty()) {
            val state = LiveLyricsRepository.state.value
            val effectivePos = (
                lyricsClockAnchor.position(
                    sampleMs = currentPosition,
                    isPlaying = isPlaying,
                    speed = playbackSpeed,
                    nowElapsedMs = SystemClock.elapsedRealtime()
                ) + lyricsOffsetMs
                ).coerceAtLeast(0L)
            val lines = if (state.mediaId == songId) state.lines else emptyList()
            val activeIndex = if (lines.isEmpty()) -1 else lines.syncActiveIndex(effectivePos)
            val activeLine = lines.getOrNull(activeIndex)
            val nextLine = lines.getOrNull(activeIndex + 1)
            val inLongGap = activeLine != null && nextLine != null &&
                activeLine.endMs > 0L && effectivePos > activeLine.endMs + 4000L &&
                nextLine.startMs - effectivePos > 4000L
            val activeText: String
            val nextText: String
            when {
                songId == null -> {
                    activeText = context.getString(R.string.widget_lyrics_empty_title)
                    nextText = context.getString(R.string.widget_lyrics_empty_sub)
                }
                lines.isEmpty() -> {
                    activeText = if (state.loading && state.mediaId == songId) "••••"
                        else context.getString(R.string.widget_lyrics_empty_title)
                    nextText = if (state.loading && state.mediaId == songId) ""
                        else context.getString(R.string.widget_lyrics_empty_sub)
                }
                activeIndex < 0 -> {
                    activeText = "••••"
                    nextText = nextLine?.text.orEmpty()
                }
                inLongGap -> {
                    activeText = "••••"
                    nextText = nextLine?.text.orEmpty()
                }
                else -> {
                    activeText = activeLine?.text?.takeIf { it.isNotBlank() } ?: "••••"
                    nextText = nextLine?.text.orEmpty()
                }
            }
            val footer = if (songId == null) {
                context.getString(R.string.widget_lyrics_name)
            } else {
                "$title • $artist"
            }
            val signature = listOf(
                songId, activeIndex, activeText, nextText, footer, normalizedArtworkUri
            ).joinToString("|")
            if (signature != lastLyricsWidgetSignature) {
                lastLyricsWidgetSignature = signature
                val views = createAntidopLyricsRemoteViews(
                    backdropBitmap = lyricsBackdrop,
                    activeText = activeText,
                    nextText = nextText,
                    footer = footer
                )
                lyricsIds.forEach { widgetId ->
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            }
        }
    }

    private fun createAntidopPlayerRemoteViews(
        title: String,
        artist: String,
        coverBitmap: Bitmap,
        backdropBitmap: Bitmap,
        playCount: Int?,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_antidop_player)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setInt(R.id.widget_antidop_root, "setBackgroundResource", R.drawable.bg_antidop_widget_clip)
            views.setBoolean(R.id.widget_antidop_root, "setClipToOutline", true)
        } else {
            views.setInt(R.id.widget_antidop_root, "setBackgroundResource", android.R.color.transparent)
        }
        views.setImageViewBitmap(R.id.widget_antidop_backdrop, backdropBitmap)
        views.setImageViewBitmap(R.id.widget_antidop_cover, coverBitmap)
        views.setTextViewText(R.id.widget_antidop_title, title)
        views.setTextViewText(R.id.widget_antidop_artist, artist)
        // Jumlah putar asli dari statistik (playCount); tanpa data = kosong,
        // tidak pernah angka palsu seperti 100.000 di referensi.
        if (playCount != null && playCount > 0) {
            views.setViewVisibility(R.id.widget_antidop_play_count, View.VISIBLE)
            views.setTextViewText(R.id.widget_antidop_play_count, formatPlayCount(playCount))
        } else {
            views.setViewVisibility(R.id.widget_antidop_play_count, View.GONE)
        }
        views.setImageViewResource(
            R.id.widget_antidop_like,
            if (isLiked) R.drawable.ic_widget_auralys_heart_filled
            else R.drawable.ic_widget_auralys_heart_outline
        )
        views.setImageViewResource(
            R.id.widget_antidop_play_pause,
            if (isPlaying) R.drawable.ic_antidop_widget_pause
            else R.drawable.ic_antidop_widget_play
        )
        val safePos = currentPosition.coerceAtLeast(0L)
        val safeDur = duration.coerceAtLeast(0L)
        val progress = if (safeDur > 0L) {
            ((safePos.toDouble() / safeDur.toDouble()) * 10000).toInt().coerceIn(0, 10000)
        } else 0
        views.setProgressBar(R.id.widget_antidop_progress, 10000, progress, false)
        views.setTextViewText(R.id.widget_antidop_pos, WidgetBitmapUtils.formatDurationMs(safePos))
        views.setTextViewText(R.id.widget_antidop_dur, WidgetBitmapUtils.formatDurationMs(safeDur))

        val openAppIntent = getOpenAppIntent()
        views.setOnClickPendingIntent(R.id.widget_antidop_root, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_antidop_cover, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_antidop_info, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_antidop_like, getLikeIntent())
        views.setOnClickPendingIntent(R.id.widget_antidop_prev, getPreviousIntent())
        views.setOnClickPendingIntent(R.id.widget_antidop_play_pause, getPlayPauseIntent())
        views.setOnClickPendingIntent(R.id.widget_antidop_next, getNextIntent())
        return views
    }

    private fun createAntidopLyricsRemoteViews(
        backdropBitmap: Bitmap,
        activeText: String,
        nextText: String,
        footer: String
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_antidop_lyrics)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setInt(R.id.widget_antidop_lyrics_root, "setBackgroundResource", R.drawable.bg_antidop_widget_clip)
            views.setBoolean(R.id.widget_antidop_lyrics_root, "setClipToOutline", true)
        } else {
            views.setInt(R.id.widget_antidop_lyrics_root, "setBackgroundResource", android.R.color.transparent)
        }
        views.setImageViewBitmap(R.id.widget_antidop_lyrics_backdrop, backdropBitmap)
        views.setTextViewText(R.id.widget_antidop_lyrics_active, activeText)
        views.setTextViewText(R.id.widget_antidop_lyrics_next, nextText)
        views.setTextViewText(R.id.widget_antidop_lyrics_footer, footer)
        val openAppIntent = getOpenAppIntent()
        views.setOnClickPendingIntent(R.id.widget_antidop_lyrics_root, openAppIntent)
        return views
    }

    private fun formatPlayCount(count: Int): String {
        val digits = count.toString()
        val sb = StringBuilder()
        digits.forEachIndexed { index, ch ->
            if (index > 0 && (digits.length - index) % 3 == 0) sb.append('.')
            sb.append(ch)
        }
        return sb.toString()
    }

    private fun createAuralysLandscapeRemoteViews(
        title: String,
        artist: String,
        coverBitmap: Bitmap,
        backdropBitmap: Bitmap,
        flameBitmap: Bitmap,
        streakDays: Int,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_auralys_blur_landscape)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setInt(R.id.widget_auralys_root, "setBackgroundResource", R.drawable.bg_widget_auralys_clip)
            views.setBoolean(R.id.widget_auralys_root, "setClipToOutline", true)
        } else {
            views.setInt(R.id.widget_auralys_root, "setBackgroundResource", android.R.color.transparent)
        }

        views.setImageViewBitmap(R.id.widget_auralys_backdrop, backdropBitmap)
        views.setImageViewBitmap(R.id.widget_auralys_cover, coverBitmap)
        views.setTextViewText(R.id.widget_auralys_title, title)
        views.setTextViewText(R.id.widget_auralys_artist, artist)
        views.setImageViewBitmap(R.id.widget_auralys_streak_icon, flameBitmap)
        views.setTextViewText(R.id.widget_auralys_streak_count, streakDays.toString())

        val likeIcon = if (isLiked) {
            R.drawable.ic_widget_auralys_heart_filled
        } else {
            R.drawable.ic_widget_auralys_heart_outline
        }
        views.setImageViewResource(R.id.widget_auralys_like, likeIcon)

        val playPauseIcon = if (isPlaying) {
            R.drawable.ic_widget_pause_black
        } else {
            R.drawable.ic_widget_play_black
        }
        views.setImageViewResource(R.id.widget_auralys_play_pause, playPauseIcon)

        val safePos = currentPosition.coerceAtLeast(0L)
        val safeDur = duration.coerceAtLeast(0L)
        val progress = if (safeDur > 0L) {
            ((safePos.toDouble() / safeDur.toDouble()) * 10000).toInt().coerceIn(0, 10000)
        } else 0
        views.setProgressBar(R.id.widget_auralys_progress, 10000, progress, false)
        views.setTextViewText(R.id.widget_auralys_pos, WidgetBitmapUtils.formatDurationMs(safePos))
        views.setTextViewText(R.id.widget_auralys_dur, WidgetBitmapUtils.formatDurationMs(safeDur))

        val openAppIntent = getOpenAppIntent()
        views.setOnClickPendingIntent(R.id.widget_auralys_cover, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_auralys_info_container, openAppIntent)
        views.setOnClickPendingIntent(
            R.id.widget_auralys_like,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_LIKE,
                400
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_auralys_prev,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_PREVIOUS,
                400
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_auralys_play_pause,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_PLAY_PAUSE,
                400
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_auralys_next,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_NEXT,
                400
            )
        )

        return views
    }

    private fun createAuralysSquareRemoteViews(
        title: String,
        artist: String,
        coverBitmap: Bitmap,
        backdropBitmap: Bitmap,
        flameBitmap: Bitmap,
        streakDays: Int,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_auralys_blur_square)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setInt(R.id.widget_auralys_sq_root, "setBackgroundResource", R.drawable.bg_widget_auralys_clip)
            views.setBoolean(R.id.widget_auralys_sq_root, "setClipToOutline", true)
        } else {
            views.setInt(R.id.widget_auralys_sq_root, "setBackgroundResource", android.R.color.transparent)
        }

        views.setImageViewBitmap(R.id.widget_auralys_sq_backdrop, backdropBitmap)
        views.setImageViewBitmap(R.id.widget_auralys_sq_cover, coverBitmap)
        views.setTextViewText(R.id.widget_auralys_sq_title, title)
        views.setTextViewText(R.id.widget_auralys_sq_artist, artist)
        views.setImageViewBitmap(R.id.widget_auralys_sq_streak_icon, flameBitmap)
        views.setTextViewText(R.id.widget_auralys_sq_streak_count, streakDays.toString())

        val likeIcon = if (isLiked) {
            R.drawable.ic_widget_auralys_heart_filled
        } else {
            R.drawable.ic_widget_auralys_heart_outline
        }
        views.setImageViewResource(R.id.widget_auralys_sq_like, likeIcon)

        val playPauseIcon = if (isPlaying) {
            R.drawable.ic_widget_pause_black
        } else {
            R.drawable.ic_widget_play_black
        }
        views.setImageViewResource(R.id.widget_auralys_sq_play_pause, playPauseIcon)

        val safePos = currentPosition.coerceAtLeast(0L)
        val safeDur = duration.coerceAtLeast(0L)
        val progress = if (safeDur > 0L) {
            ((safePos.toDouble() / safeDur.toDouble()) * 10000).toInt().coerceIn(0, 10000)
        } else 0
        views.setProgressBar(R.id.widget_auralys_sq_progress, 10000, progress, false)
        views.setTextViewText(R.id.widget_auralys_sq_pos, WidgetBitmapUtils.formatDurationMs(safePos))
        views.setTextViewText(R.id.widget_auralys_sq_dur, WidgetBitmapUtils.formatDurationMs(safeDur))

        val openAppIntent = getOpenAppIntent()
        views.setOnClickPendingIntent(R.id.widget_auralys_sq_header, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_auralys_sq_cover, openAppIntent)
        views.setOnClickPendingIntent(
            R.id.widget_auralys_sq_like,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurSquareWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_LIKE,
                500
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_auralys_sq_prev,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurSquareWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_PREVIOUS,
                500
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_auralys_sq_play_pause,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurSquareWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_PLAY_PAUSE,
                500
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_auralys_sq_next,
            AuralysBlurWidgetReceiver.getActionIntent(
                context,
                AuralysBlurSquareWidgetReceiver::class.java,
                AuralysBlurWidgetReceiver.ACTION_AURALYS_NEXT,
                500
            )
        )

        return views
    }


    private fun createLiquidGlassRemoteViewsForSize(
        options: Bundle,
        title: String,
        artist: String,
        albumArt: Bitmap?,
        backdropFull: Bitmap,
        backdropWide: Bitmap,
        backdropSquare: Bitmap,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

        return when {
            minWidth in 1..179 && minHeight in 1..99 -> {
                createLiquidGlassSquareRemoteViews(title, albumArt, backdropSquare, isPlaying, duration, currentPosition)
            }
            minWidth >= 180 && minHeight in 1..89 -> {
                createLiquidGlassWideRemoteViews(title, artist, albumArt, backdropWide, isPlaying, isLiked, duration, currentPosition)
            }
            else -> {
                createLiquidGlassFullRemoteViews(title, artist, albumArt, backdropFull, isPlaying, isLiked, duration, currentPosition)
            }
        }
    }

    private fun createLiquidGlassFullRemoteViews(
        title: String,
        artist: String,
        albumArt: Bitmap?,
        backdropFull: Bitmap,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_liquid_glass)

        views.setImageViewBitmap(R.id.widget_glass_backdrop, backdropFull)
        views.setTextViewText(R.id.widget_glass_song_title, title)
        views.setTextViewText(R.id.widget_glass_artist_name, artist)

        val artBitmap = if (albumArt != null) {
            getRoundedCornerBitmap(albumArt, 44f)
        } else {
            getRoundedDefaultIcon(44f)
        }
        views.setImageViewBitmap(R.id.widget_glass_album_art, artBitmap)

        val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause_low else R.drawable.ic_widget_play_low
        views.setImageViewResource(R.id.widget_glass_play_pause, playPauseIcon)

        val likeIcon = if (isLiked) R.drawable.ic_widget_heart_nav else R.drawable.ic_widget_heart_outline_nav
        views.setImageViewResource(R.id.widget_glass_like_button, likeIcon)

        val progress = if (duration > 0) {
            ((currentPosition.toDouble() / duration.toDouble()) * 10000).toInt().coerceIn(0, 10000)
        } else 0
        views.setProgressBar(R.id.widget_glass_progress, 10000, progress, false)

        val openAppIntent = getOpenAppIntent()
        views.setOnClickPendingIntent(R.id.widget_glass_album_art, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_glass_open_app, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_glass_play_pause, getPlayPauseIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_previous, getPreviousIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_next, getNextIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_like_button, getLikeIntent())

        return views
    }

    private fun createLiquidGlassWideRemoteViews(
        title: String,
        artist: String,
        albumArt: Bitmap?,
        backdropWide: Bitmap,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_liquid_glass_wide)

        views.setImageViewBitmap(R.id.widget_glass_wide_backdrop, backdropWide)
        views.setTextViewText(R.id.widget_glass_wide_song_title, title)
        views.setTextViewText(R.id.widget_glass_wide_artist_name, artist)

        val progressFraction = if (duration > 0) {
            (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val discBitmap = renderCircularGlassDisc(
            sourceArt = albumArt ?: getRoundedDefaultIcon(0f),
            progressFraction = progressFraction
        )
        views.setImageViewBitmap(R.id.widget_glass_wide_album_art, discBitmap)

        val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause_low else R.drawable.ic_widget_play_low
        views.setImageViewResource(R.id.widget_glass_wide_play_pause, playPauseIcon)

        val likeIcon = if (isLiked) R.drawable.ic_widget_heart_nav else R.drawable.ic_widget_heart_outline_nav
        views.setImageViewResource(R.id.widget_glass_wide_like_button, likeIcon)

        val progress = (progressFraction * 10000).toInt().coerceIn(0, 10000)
        views.setProgressBar(R.id.widget_glass_wide_progress, 10000, progress, false)

        views.setOnClickPendingIntent(R.id.widget_glass_wide_album_art, getOpenAppIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_wide_play_pause, getPlayPauseIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_wide_previous, getPreviousIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_wide_next, getNextIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_wide_like_button, getLikeIntent())

        return views
    }

    private fun createLiquidGlassSquareRemoteViews(
        title: String,
        albumArt: Bitmap?,
        backdropSquare: Bitmap,
        isPlaying: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_liquid_glass_square)

        views.setImageViewBitmap(R.id.widget_glass_square_backdrop, backdropSquare)
        views.setTextViewText(R.id.widget_glass_square_title, title)

        val progressFraction = if (duration > 0) {
            (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val discBitmap = renderCircularGlassDisc(
            sourceArt = albumArt ?: getRoundedDefaultIcon(0f),
            progressFraction = progressFraction
        )
        views.setImageViewBitmap(R.id.widget_glass_square_album_art, discBitmap)

        val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause_low else R.drawable.ic_widget_play_low
        views.setImageViewResource(R.id.widget_glass_square_play_pause, playPauseIcon)

        views.setOnClickPendingIntent(R.id.widget_glass_square_album_art, getOpenAppIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_square_play_pause, getPlayPauseIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_square_previous, getPreviousIntent())
        views.setOnClickPendingIntent(R.id.widget_glass_square_next, getNextIntent())

        return views
    }

    /**
     * Renders an ultra-clear 3D Liquid Glass water-lens card backdrop with:
     * - ~92% transparent crystal body so the Home Screen wallpaper shines clearly through
     * - Delicate refractive album artwork tint (~10% alpha)
     * - 3D bent-glass inner rim thickness refraction
     * - Top curved lens specular reflection & bottom cyan water caustic shimmer
     * - Gleaming prismatic crystal border rim + top/bottom glint lines
     */
    private fun renderLiquidGlassBackdrop(
        albumArt: Bitmap?,
        width: Int,
        height: Int,
        cornerRadius: Float
    ): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val inset = 3f
        val rect = RectF(inset, inset, width - inset, height - inset)
        val clipPath = Path().apply {
            addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Ultra-clear crystal water glass base (~4% to 9% tint so wallpaper is completely visible)
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.argb(24, 255, 255, 255),
                    Color.argb(10, 210, 245, 255),
                    Color.argb(18, 12, 18, 30)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(rect, basePaint)

        // 2. Subtle airy refractive album art tint (only ~10% alpha so glass stays ultra-clear)
        if (albumArt != null) {
            try {
                val tinyW = 24
                val tinyH = 16
                val tiny = Bitmap.createScaledBitmap(albumArt, tinyW, tinyH, true)
                val blurred = Bitmap.createScaledBitmap(tiny, width, height, true)
                val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = 26
                }
                canvas.drawBitmap(blurred, 0f, 0f, artPaint)
                if (blurred != tiny) blurred.recycle()
                if (tiny != albumArt) tiny.recycle()
            } catch (_: Exception) {
            }
        }

        // 3. Top curved lens specular reflection
        val topDomeHeight = height * 0.38f
        val topDomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, inset, 0f, topDomeHeight,
                intArrayOf(
                    Color.argb(78, 255, 255, 255),
                    Color.argb(20, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(inset, inset, width - inset, topDomeHeight, topDomePaint)

        // 4. Bottom cyan/crystal water caustic refraction shimmer
        val causticTop = height * 0.68f
        val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, causticTop, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(36, 100, 233, 255),
                    Color.argb(30, 196, 181, 253)
                ),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(inset, causticTop, width - inset, height - inset, causticPaint)

        // 5. Inner 3D bent-glass thickness ring around the perimeter
        val innerRimRect = RectF(inset + 3.5f, inset + 3.5f, width - inset - 3.5f, height - inset - 3.5f)
        val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.argb(52, 255, 255, 255),
                    Color.argb(24, 100, 233, 255),
                    Color.argb(12, 255, 255, 255),
                    Color.argb(38, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.35f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(
            innerRimRect,
            (cornerRadius - 3.5f).coerceAtLeast(8f),
            (cornerRadius - 3.5f).coerceAtLeast(8f),
            innerRimPaint
        )

        canvas.restore()

        // 6. Gleaming Prismatic 3D Crystal Rim Border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.argb(235, 255, 255, 255),
                    Color.argb(190, 100, 233, 255),
                    Color.argb(90, 255, 255, 255),
                    Color.argb(165, 167, 139, 250),
                    Color.argb(215, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.28f, 0.52f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

        // 7. Top & bottom razor-sharp specular glint lines
        val glintWidth = width * 0.72f
        val glintStartX = (width - glintWidth) / 2f
        val topGlintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.8f
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                glintStartX, 0f, glintStartX + glintWidth, 0f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(245, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawLine(glintStartX, inset + 1.2f, glintStartX + glintWidth, inset + 1.2f, topGlintPaint)

        val bottomGlintWidth = width * 0.56f
        val bottomStartX = (width - bottomGlintWidth) / 2f
        val bottomGlintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                bottomStartX, 0f, bottomStartX + bottomGlintWidth, 0f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(165, 100, 233, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawLine(bottomStartX, height - inset - 1.2f, bottomStartX + bottomGlintWidth, height - inset - 1.2f, bottomGlintPaint)

        return output
    }

    /**
     * Renders a circular album art disc surrounded by a glowing Liquid Glass progress arc
     * (matching the circular progress ring in NewMiniPlayer / MiniPlayerDockedBall).
     */
    private fun renderCircularGlassDisc(
        sourceArt: Bitmap,
        progressFraction: Float
    ): Bitmap {
        val size = 160
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val center = size / 2f

        // 1. Draw circular album art inside the progress ring
        val artInset = 14f
        val artDiameter = (size - artInset * 2).toInt()
        val squareArt = getRoundedCornerBitmap(sourceArt, artDiameter / 2f)
        val scaledArt = Bitmap.createScaledBitmap(squareArt, artDiameter, artDiameter, true)
        val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(scaledArt, artInset, artInset, artPaint)
        if (scaledArt != squareArt) scaledArt.recycle()
        if (squareArt != sourceArt) squareArt.recycle()

        // 2. Subtle glass rim around artwork
        val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(110, 255, 255, 255)
        }
        canvas.drawCircle(center, center, artDiameter / 2f, innerRimPaint)

        // 3. Outer circular progress track
        val strokeW = 7f
        val arcInset = strokeW / 2f + 2f
        val arcRect = RectF(arcInset, arcInset, size - arcInset, size - arcInset)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = Color.argb(55, 255, 255, 255)
        }
        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

        // 4. Active glowing cyan-white progress arc
        if (progressFraction > 0.005f) {
            val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(
                    0f, 0f, size.toFloat(), size.toFloat(),
                    intArrayOf(
                        Color.WHITE,
                        Color.rgb(100, 233, 255),
                        Color.rgb(167, 139, 250)
                    ),
                    floatArrayOf(0f, 0.6f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawArc(
                arcRect,
                -90f,
                (progressFraction * 360f).coerceIn(6f, 360f),
                false,
                progressPaint
            )
        }

        return output
    }

    private fun createRemoteViewsForSize(
        options: Bundle,
        title: String,
        artist: String,
        albumArt: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long
    ): RemoteViews {
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

        // Determine widget size category
        // 2x2: approximately 110dp x 110dp (compact square)
        // 4x1: approximately 250dp x 40dp (wide single row)
        // Full: approximately 250dp x 110dp (default)
        return when {
            minWidth < 180 && minHeight < 100 -> {
                // 2x2 Compact - Only play button with album art
                createCompactSquareRemoteViews(albumArt, isPlaying)
            }
            minWidth >= 180 && minHeight < 100 -> {
                // 4x1 Wide - Single row with album art, song info, like and play buttons
                createCompactWideRemoteViews(title, artist, albumArt, isPlaying, isLiked)
            }
            else -> {
                // Full layout
                createRemoteViews(title, artist, albumArt, isPlaying, isLiked, duration, currentPosition)
            }
        }
    }

    private fun createRemoteViews(
        title: String,
        artist: String,
        albumArt: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long = 0,
        currentPosition: Long = 0
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_music_player)

        // Set song info
        views.setTextViewText(R.id.widget_song_title, title)
        views.setTextViewText(R.id.widget_artist_name, artist)

        // Set album art with rounded corners
        if (albumArt != null) {
            val roundedAlbumArt = getRoundedCornerBitmap(albumArt, 48f)
            views.setImageViewBitmap(R.id.widget_album_art, roundedAlbumArt)
        } else {
            views.setImageViewBitmap(R.id.widget_album_art, getRoundedDefaultIcon(48f))
        }

        // Set play/pause icon (dark variant, the button background is a white circle)
        val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause_dark else R.drawable.ic_widget_play_dark
        views.setImageViewResource(R.id.widget_play_pause, playPauseIcon)

        // Set like icon - using nav style (purple) for main widget
        val likeIcon = if (isLiked) R.drawable.ic_widget_heart_nav else R.drawable.ic_widget_heart_outline_nav
        views.setImageViewResource(R.id.widget_like_button, likeIcon)

        // Set Progress Level
        if (duration > 0) {
            val level = ((currentPosition.toDouble() / duration.toDouble()) * 10000).toInt()
            views.setInt(R.id.widget_progress_fill, "setImageLevel", level)
        } else {
            views.setInt(R.id.widget_progress_fill, "setImageLevel", 0)
        }

        // Set click intents
        views.setOnClickPendingIntent(R.id.widget_album_art, getOpenAppIntent())
        views.setOnClickPendingIntent(R.id.widget_play_pause, getPlayPauseIntent())
        views.setOnClickPendingIntent(R.id.widget_previous, getPreviousIntent())
        views.setOnClickPendingIntent(R.id.widget_next, getNextIntent())
        views.setOnClickPendingIntent(R.id.widget_like_button, getLikeIntent())

        return views
    }

    private suspend fun loadAlbumArt(artworkUri: String, size: Int = 200): Bitmap? {
        return withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(size, size)
                    .allowHardware(false)
                    .crossfade(300)
                    .build()
                val result = imageLoader.execute(request)
                result.image?.toBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun getRoundedCornerBitmap(bitmap: Bitmap, cornerRadius: Float): Bitmap {
        // Ensure the bitmap is square for thumbnails
        val size = minOf(bitmap.width, bitmap.height)
        val xOffset = (bitmap.width - size) / 2
        val yOffset = (bitmap.height - size) / 2
        val squareBitmap = Bitmap.createBitmap(bitmap, xOffset, yOffset, size, size)

        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            shader = BitmapShader(squareBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)

        if (squareBitmap != bitmap) {
            squareBitmap.recycle()
        }

        return output
    }

    private fun createCompactSquareRemoteViews(
        albumArt: Bitmap?,
        isPlaying: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_compact_square)

        // Set album art with rounded corners
        if (albumArt != null) {
            val roundedAlbumArt = getRoundedCornerBitmap(albumArt, 0f)
            views.setImageViewBitmap(R.id.widget_compact_album_art, roundedAlbumArt)
        } else {
            views.setImageViewBitmap(R.id.widget_compact_album_art, getRoundedDefaultIcon(0f))
        }

        // Set play/pause icon - using low style icons
        val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause_low else R.drawable.ic_widget_play_low
        views.setImageViewResource(R.id.widget_compact_play_pause, playPauseIcon)

        // Set click intents
        views.setOnClickPendingIntent(R.id.widget_compact_album_art, getOpenAppIntent())
        views.setOnClickPendingIntent(R.id.widget_compact_play_container, getCompactSquarePlayPauseIntent())
        views.setOnClickPendingIntent(R.id.widget_compact_previous, getCompactSquarePreviousIntent())
        views.setOnClickPendingIntent(R.id.widget_compact_next, getCompactSquareNextIntent())

        return views
    }

    private fun createCompactWideRemoteViews(
        title: String,
        artist: String,
        albumArt: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_compact_wide)

        // Set song info
        views.setTextViewText(R.id.widget_wide_song_title, title)
        views.setTextViewText(R.id.widget_wide_artist_name, artist)

        // Set album art with rounded corners (48f to match 12dp at ~4x density for 48dp view)
        if (albumArt != null) {
            val roundedAlbumArt = getRoundedCornerBitmap(albumArt, 48f)
            views.setImageViewBitmap(R.id.widget_wide_album_art, roundedAlbumArt)
        } else {
            // Create rounded default icon
            views.setImageViewBitmap(R.id.widget_wide_album_art, getRoundedDefaultIcon(48f))
        }

        // Set play/pause icon - using low style icons
        val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause_low else R.drawable.ic_widget_play_low
        views.setImageViewResource(R.id.widget_wide_play_pause, playPauseIcon)

        // Set like icon - using navigation style (purple)
        val likeIcon = if (isLiked) R.drawable.ic_widget_heart_nav else R.drawable.ic_widget_heart_outline_nav
        views.setImageViewResource(R.id.widget_wide_like_button, likeIcon)

        // Set click intents
        views.setOnClickPendingIntent(R.id.widget_wide_album_art, getOpenAppIntent())
        views.setOnClickPendingIntent(R.id.widget_wide_play_pause, getPlayPauseIntent())
        views.setOnClickPendingIntent(R.id.widget_wide_like_button, getLikeIntent())

        return views
    }

    private fun getRoundedDefaultIcon(cornerRadius: Float): Bitmap {
        // Get the Antidop icon and make it rounded
        val drawable = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_widget_music_logo)
            ?: context.packageManager.getApplicationIcon(context.packageName)
        val size = 300
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return getRoundedCornerBitmap(bitmap, cornerRadius)
    }

    private fun getOpenAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getPlayPauseIntent(): PendingIntent {
        val intent = Intent(context, MusicWidgetReceiver::class.java).apply {
            action = MusicWidgetReceiver.ACTION_PLAY_PAUSE
        }
        return PendingIntent.getBroadcast(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getLikeIntent(): PendingIntent {
        val intent = Intent(context, MusicWidgetReceiver::class.java).apply {
            action = MusicWidgetReceiver.ACTION_LIKE
        }
        return PendingIntent.getBroadcast(
            context,
            2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getPreviousIntent(): PendingIntent {
        val intent = Intent(context, MusicWidgetReceiver::class.java).apply {
            action = MusicWidgetReceiver.ACTION_PREVIOUS
        }
        return PendingIntent.getBroadcast(
            context,
            9,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getNextIntent(): PendingIntent {
        val intent = Intent(context, MusicWidgetReceiver::class.java).apply {
            action = MusicWidgetReceiver.ACTION_NEXT
        }
        return PendingIntent.getBroadcast(
            context,
            10,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getCompactSquarePlayPauseIntent(): PendingIntent {
        val intent = Intent(context, CompactSquareWidgetReceiver::class.java).apply {
            action = CompactSquareWidgetReceiver.ACTION_COMPACT_SQUARE_PLAY_PAUSE
        }
        return PendingIntent.getBroadcast(
            context,
            6,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getCompactWidePlayPauseIntent(): PendingIntent {
        val intent = Intent(context, CompactWideWidgetReceiver::class.java).apply {
            action = CompactWideWidgetReceiver.ACTION_COMPACT_WIDE_PLAY_PAUSE
        }
        return PendingIntent.getBroadcast(
            context,
            7,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getCompactWideLikeIntent(): PendingIntent {
        val intent = Intent(context, CompactWideWidgetReceiver::class.java).apply {
            action = CompactWideWidgetReceiver.ACTION_COMPACT_WIDE_LIKE
        }
        return PendingIntent.getBroadcast(
            context,
            8,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getCompactSquarePreviousIntent(): PendingIntent {
        val intent = Intent(context, CompactSquareWidgetReceiver::class.java).apply {
            action = CompactSquareWidgetReceiver.ACTION_COMPACT_SQUARE_PREVIOUS
        }
        return PendingIntent.getBroadcast(
            context,
            12,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getCompactSquareNextIntent(): PendingIntent {
        val intent = Intent(context, CompactSquareWidgetReceiver::class.java).apply {
            action = CompactSquareWidgetReceiver.ACTION_COMPACT_SQUARE_NEXT
        }
        return PendingIntent.getBroadcast(
            context,
            13,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
