/**
 * Antidop Musik Project (C) 2026
 *
 * Layar kunci carousel gaya: tahan cover (atau jam di gaya tanpa cover)
 * langsung membuka carousel 6 gaya (KLASIK/POSTER/RAKSASA/MINIM/SINEMA/
 * PIRINGAN, lihat LockScreenStyles.kt) dengan pratinjau hidup, tombol +
 * "Buat gaya", "Sesuaikan", dan reset — sesuai frame video referensi.
 * Entri theme di Pengaturan sudah dicabut; pref lockScreenTheme lama
 * dimigrasi sekali ke gaya terdekat.
 */

package com.antidop.music.lockscreen

import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.R
import com.antidop.music.constants.LockBgBlurKey
import com.antidop.music.constants.LockBgDimKey
import com.antidop.music.constants.LockBgMotionKey
import com.antidop.music.constants.LockBgTintKey
import com.antidop.music.constants.LockClockFormatKey
import com.antidop.music.constants.LockClockLeadingZeroKey
import com.antidop.music.constants.LockCustomStylesKey
import com.antidop.music.constants.LockDateCaseKey
import com.antidop.music.constants.LockDateFormKey
import com.antidop.music.constants.LockLyricSizeKey
import com.antidop.music.constants.LockLyricsVisibleKey
import com.antidop.music.constants.LockScreenShowLyricsKey
import com.antidop.music.constants.LockScreenStyleKey
import com.antidop.music.constants.LockScreenThemeKey
import com.antidop.music.constants.LockShowDateKey
import com.antidop.music.constants.LockShowNextLyricKey
import com.antidop.music.constants.LockShowPlayerKey
import com.antidop.music.constants.LockTonearmKey
import com.antidop.music.constants.LockVinylSpinKey
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.antidop.music.lyrics.LiveLyricsRepository
import com.antidop.music.lyrics.LyricsEntry
import com.antidop.music.lyrics.LyricsHelper
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.lyrics.WordTimestamp
import com.antidop.music.lyrics.rememberLyricsClockProvider
import com.antidop.music.lyrics.syncActiveIndex
import com.antidop.music.playback.PlayerConnection
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

@Composable
fun LockScreenPlayerContent(
    playerConnection: PlayerConnection?,
    database: MusicDatabase,
    lyricsHelper: LyricsHelper,
    isPreviewMode: Boolean,
    onUnlockRequested: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val showLyrics by rememberPreference(LockScreenShowLyricsKey, defaultValue = true)
    // Gaya carousel; -1 = belum migrasi dari theme lama build-117.
    var lockStylePref by rememberPreference(LockScreenStyleKey, defaultValue = -1)
    val oldTheme by rememberPreference(LockScreenThemeKey, defaultValue = 0)
    val lockStyle = if (lockStylePref in 0..5) {
        lockStylePref
    } else {
        migrateLockThemeToStyle(oldTheme)
    }
    LaunchedEffect(lockStylePref, oldTheme) {
        if (lockStylePref !in 0..5) {
            lockStylePref = migrateLockThemeToStyle(oldTheme)
        }
    }

    // Opsi Sesuaikan (semua tersimpan).
    var optClockFormat by rememberPreference(LockClockFormatKey, defaultValue = 0)
    var optLeadingZero by rememberPreference(LockClockLeadingZeroKey, defaultValue = 0)
    var optShowDate by rememberPreference(LockShowDateKey, defaultValue = true)
    var optDateForm by rememberPreference(LockDateFormKey, defaultValue = 0)
    var optDateCase by rememberPreference(LockDateCaseKey, defaultValue = 0)
    var optTonearm by rememberPreference(LockTonearmKey, defaultValue = true)
    var optBgBlur by rememberPreference(LockBgBlurKey, defaultValue = true)
    var optBgDim by rememberPreference(LockBgDimKey, defaultValue = 0f)
    var optBgTint by rememberPreference(LockBgTintKey, defaultValue = 0)
    var optLyricSize by rememberPreference(LockLyricSizeKey, defaultValue = 1)
    var optShowNext by rememberPreference(LockShowNextLyricKey, defaultValue = true)
    var optLyricsVisible by rememberPreference(LockLyricsVisibleKey, defaultValue = true)
    var optShowPlayer by rememberPreference(LockShowPlayerKey, defaultValue = true)
    var optVinylSpin by rememberPreference(LockVinylSpinKey, defaultValue = 0)
    var optBgMotion by rememberPreference(LockBgMotionKey, defaultValue = true)
    var customStylesRaw by rememberPreference(LockCustomStylesKey, defaultValue = "")
    // Ukuran & penempatan custom Sesuaikan. Disimpan di
    // SharedPreferences khusus layout (persisten antar sesi), dibaca
    // sekali saat komposisi pertama.
    val layoutPrefs = remember {
        context.getSharedPreferences("lock_custom_layout", Context.MODE_PRIVATE)
    }
    var optClockSize by remember {
        mutableIntStateOf(layoutPrefs.getInt("clockSize", 1).coerceIn(0, 2))
    }
    var optCoverSize by remember {
        mutableIntStateOf(layoutPrefs.getInt("coverSize", 1).coerceIn(0, 2))
    }
    var optOffsetX by remember {
        mutableIntStateOf(layoutPrefs.getInt("contentOffsetX", 0).coerceIn(-24, 24))
    }
    var optOffsetY by remember {
        mutableIntStateOf(layoutPrefs.getInt("contentOffsetY", 0).coerceIn(-36, 36))
    }

    val options = LockStyleOptions(
        clockFormat = optClockFormat,
        leadingZero = optLeadingZero,
        showDate = optShowDate,
        dateForm = optDateForm,
        dateCase = optDateCase,
        tonearm = optTonearm,
        bgBlur = optBgBlur,
        bgDim = optBgDim,
        bgTint = optBgTint,
        lyricSize = optLyricSize,
        lyricsVisible = optLyricsVisible,
        showNextLyric = optShowNext,
        showPlayer = optShowPlayer,
        vinylSpin = optVinylSpin,
        bgMotion = optBgMotion,
        clockSize = optClockSize,
        coverSize = optCoverSize,
        contentOffsetX = optOffsetX,
        contentOffsetY = optOffsetY,
    )
    fun applyOptions(next: LockStyleOptions) {
        if (next.clockFormat != optClockFormat) optClockFormat = next.clockFormat
        if (next.leadingZero != optLeadingZero) optLeadingZero = next.leadingZero
        if (next.showDate != optShowDate) optShowDate = next.showDate
        if (next.dateForm != optDateForm) optDateForm = next.dateForm
        if (next.dateCase != optDateCase) optDateCase = next.dateCase
        if (next.tonearm != optTonearm) optTonearm = next.tonearm
        if (next.bgBlur != optBgBlur) optBgBlur = next.bgBlur
        if (next.bgDim != optBgDim) optBgDim = next.bgDim
        if (next.bgTint != optBgTint) optBgTint = next.bgTint
        if (next.lyricSize != optLyricSize) optLyricSize = next.lyricSize
        if (next.lyricsVisible != optLyricsVisible) optLyricsVisible = next.lyricsVisible
        if (next.showNextLyric != optShowNext) optShowNext = next.showNextLyric
        if (next.showPlayer != optShowPlayer) optShowPlayer = next.showPlayer
        if (next.vinylSpin != optVinylSpin) optVinylSpin = next.vinylSpin
        if (next.bgMotion != optBgMotion) optBgMotion = next.bgMotion
        if (next.clockSize != optClockSize) {
            optClockSize = next.clockSize.coerceIn(0, 2)
            layoutPrefs.edit().putInt("clockSize", optClockSize).apply()
        }
        if (next.coverSize != optCoverSize) {
            optCoverSize = next.coverSize.coerceIn(0, 2)
            layoutPrefs.edit().putInt("coverSize", optCoverSize).apply()
        }
        if (next.contentOffsetX != optOffsetX) {
            optOffsetX = next.contentOffsetX.coerceIn(-24, 24)
            layoutPrefs.edit().putInt("contentOffsetX", optOffsetX).apply()
        }
        if (next.contentOffsetY != optOffsetY) {
            optOffsetY = next.contentOffsetY.coerceIn(-36, 36)
            layoutPrefs.edit().putInt("contentOffsetY", optOffsetY).apply()
        }
    }

    // SATU SUMBER LIRIK (build-114): LiveLyricsRepository yang sama dengan
    // Dynamic Island/Ambient (BetterLyrics utama), atau entitas DB yang
    // sama dengan pemutar utama. Parameter database/lyricsHelper
    // dipertahankan demi signature pemanggil.
    val liveLyrics by LiveLyricsRepository.state.collectAsState()
    val mediaMetadata by (playerConnection?.mediaMetadata
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState()
    val isPlaying by (playerConnection?.isPlaying
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val lyricsEntity by (playerConnection?.currentLyrics
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState(initial = null)
    val currentSong by (playerConnection?.currentSong
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState(initial = null)

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val activeLocale = remember { Locale.getDefault() }

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playerConnection, mediaMetadata?.id, isPlaying) {
        while (isActive) {
            val player = runCatching { playerConnection?.player }.getOrNull()
            if (player != null) {
                if (!isScrubbing) {
                    positionMs = player.currentPosition.coerceAtLeast(0L)
                }
                val rawDuration = player.duration
                durationMs = if (rawDuration != C.TIME_UNSET && rawDuration > 0L) {
                    rawDuration
                } else {
                    (mediaMetadata?.duration?.toLong() ?: 0L) * 1000L
                }
            }
            delay(if (isPlaying) 100L else 350L)
        }
    }

    val lyricsOffsetMs = currentSong?.song?.lyricsOffset?.toLong() ?: 0L
    val rawLyricsText = remember(lyricsEntity?.lyrics) { lyricsEntity?.lyrics?.trim() }
    val isSyncedLyrics = remember(rawLyricsText) {
        !rawLyricsText.isNullOrBlank() &&
            rawLyricsText != LYRICS_NOT_FOUND &&
            rawLyricsText.startsWith("[")
    }
    val liveLines = if (liveLyrics.mediaId == mediaMetadata?.id) liveLyrics.lines else emptyList()
    val syncedEntries = remember(liveLines, rawLyricsText, isSyncedLyrics) {
        if (liveLines.isNotEmpty()) {
            liveLines.map { line ->
                LyricsEntry(
                    time = line.startMs,
                    text = line.text,
                    words = line.words.takeIf { it.isNotEmpty() }?.map { w ->
                        WordTimestamp(
                            text = w.text,
                            startTime = w.startMs / 1000.0,
                            endTime = w.endMs / 1000.0,
                            hasTrailingSpace = w.charEnd in 0 until line.text.lastIndex &&
                                line.text[w.charEnd + 1].isWhitespace(),
                        )
                    },
                    endTime = line.endMs,
                )
            }
        } else if (isSyncedLyrics && rawLyricsText != null) {
            LyricsUtils.parseLyrics(rawLyricsText)
                .filter { it.text.isNotBlank() && !it.isBackground }
        } else {
            emptyList()
        }
    }
    val plainLines = remember(rawLyricsText, isSyncedLyrics) {
        if (!isSyncedLyrics && !rawLyricsText.isNullOrBlank() && rawLyricsText != LYRICS_NOT_FOUND) {
            rawLyricsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
    }

    // Satu jam bersama dengan Island/cover/Klasik/Kaca/Ambient.
    val lyricPositionProvider = rememberLyricsClockProvider(
        samplePositionMs = { playerConnection?.player?.currentPosition ?: 0L },
        sampleIsPlaying = { playerConnection?.player?.isPlaying == true },
        offsetMs = lyricsOffsetMs,
        sampleSpeed = {
            runCatching { playerConnection?.player?.playbackParameters?.speed }.getOrNull() ?: 1f
        },
    )
    var lyricTickMs by remember { mutableLongStateOf(lyricPositionProvider()) }
    val isPlayingState = rememberUpdatedState(isPlaying)
    LaunchedEffect(Unit) {
        while (isActive) {
            lyricTickMs = lyricPositionProvider()
            delay(if (isPlayingState.value) 32L else 120L)
        }
    }
    val currentLineIndex = syncedEntries.syncActiveIndex(lyricTickMs)

    // Backdrop blur + warna ambient dari cover.
    val defaultLockAmbient = lerp(
        Color(0xFF181A22),
        androidx.compose.material3.MaterialTheme.colorScheme.primary,
        0.28f,
    )
    var blurredBackdrop by remember { mutableStateOf<ImageBitmap?>(null) }
    var targetAmbientColor by remember { mutableStateOf(defaultLockAmbient) }
    LaunchedEffect(mediaMetadata?.thumbnailUrl, defaultLockAmbient) {
        val url = mediaMetadata?.thumbnailUrl
        if (url.isNullOrBlank()) {
            blurredBackdrop = null
            targetAmbientColor = defaultLockAmbient
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(160, 160)
                    .allowHardware(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
                val result = context.imageLoader.execute(request)
                val rawBmp = result.image?.toBitmap()
                if (rawBmp != null) {
                    val palette = Palette.from(rawBmp).maximumColorCount(16).generate()
                    val pickedRgb = palette.darkMutedSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                        ?: palette.darkVibrantSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                    if (pickedRgb != null) {
                        targetAmbientColor = lerp(Color(pickedRgb), Color(0xFF1A1210), 0.28f)
                    }
                    val scaled = Bitmap.createScaledBitmap(rawBmp, 72, 72, true)
                    blurredBackdrop = fastLockScreenBoxBlur(scaled, radius = 9).asImageBitmap()
                }
            }
        }
    }
    val ambientColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetAmbientColor,
        animationSpec = tween(durationMillis = 550),
        label = "lockscreenAmbient",
    )

    var pickerOpen by remember { mutableStateOf(false) }

    val swipeOffsetY = remember { Animatable(0f) }
    val unlockThresholdPx = with(density) { 105.dp.toPx() }
    val dismissAlpha by remember {
        derivedStateOf {
            (1f - (abs(swipeOffsetY.value) / (unlockThresholdPx * 2.2f))).coerceIn(0.25f, 1f)
        }
    }

    val ui = LockUiState(
        title = mediaMetadata?.title ?: "Tidak Ada Lagu Diputar",
        artist = mediaMetadata?.artists?.joinToString(", ") { it.name }
            ?.ifBlank { "Antidop" } ?: "Antidop",
        coverUrl = mediaMetadata?.thumbnailUrl,
        isPlaying = isPlaying,
        positionMs = if (isScrubbing && durationMs > 0L) {
            (scrubFraction * durationMs).toLong()
        } else {
            positionMs
        },
        durationMs = durationMs,
        entries = syncedEntries,
        plainLines = plainLines,
        currentIndex = currentLineIndex,
        positionProvider = lyricPositionProvider,
        ambient = ambientColor,
        blurredBackdrop = blurredBackdrop,
        nowMillis = nowMillis,
        locale = activeLocale,
        system24Hour = remember(context) { DateFormat.is24HourFormat(context) },
        isPreviewMode = isPreviewMode,
        showLyrics = showLyrics,
        options = options,
        interactive = !pickerOpen,
        style = lockStyle,
        onPrevious = { playerConnection?.seekToPrevious() },
        onTogglePlayPause = { playerConnection?.togglePlayPause() },
        onNext = { playerConnection?.seekToNext() },
        onScrubStart = { fraction ->
            isScrubbing = true
            scrubFraction = fraction
        },
        onScrubChange = { fraction -> scrubFraction = fraction },
        onScrubEnd = { fraction ->
            isScrubbing = false
            if (durationMs > 0L) {
                val target = (fraction * durationMs).toLong().coerceIn(0L, durationMs)
                positionMs = target
                playerConnection?.seekTo(target)
            }
        },
        onSeekToLine = { lineTime ->
            playerConnection?.seekTo((lineTime - lyricsOffsetMs).coerceAtLeast(0L))
        },
        onLongPressStyle = { pickerOpen = true },
        onUnlock = onUnlockRequested,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(pickerOpen) {
                if (pickerOpen) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        coroutineScope.launch {
                            if (swipeOffsetY.value <= -unlockThresholdPx) {
                                onUnlockRequested()
                                swipeOffsetY.snapTo(0f)
                            } else {
                                swipeOffsetY.animateTo(
                                    0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch { swipeOffsetY.animateTo(0f) }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        coroutineScope.launch {
                            val next = (swipeOffsetY.value + dragAmount).coerceAtMost(24f)
                            swipeOffsetY.snapTo(next)
                        }
                    },
                )
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                translationY = swipeOffsetY.value
                alpha = dismissAlpha
            }
        ) {
            // Transisi antar gaya halus saat gaya diterapkan dari carousel.
            AnimatedContent(
                targetState = lockStyle,
                transitionSpec = {
                    (fadeIn(tween(380)) + scaleIn(tween(380), initialScale = 0.96f))
                        .togetherWith(fadeOut(tween(280)))
                },
                label = "lockStyleTransition",
            ) { style ->
                LockStyleContent(style, ui, Modifier.fillMaxSize())
            }
        }

        if (pickerOpen) {
            LockStylePickerOverlay(
                ui = ui.copy(interactive = false),
                currentStyle = lockStyle,
                options = options,
                customStylesRaw = customStylesRaw,
                onOptionsChange = { applyOptions(it) },
                onCustomStylesChange = { customStylesRaw = it },
                onApplyStyle = { style -> lockStylePref = style },
                onClose = { pickerOpen = false },
            )
        }
    }
}

/** Blur kotak 2-pass ringan pada bitmap kecil (72x72) untuk backdrop. */
private fun fastLockScreenBoxBlur(src: Bitmap, radius: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= 1 || h <= 1 || radius <= 0) return src
    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    repeat(2) {
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                val startX = (x - radius).coerceAtLeast(0)
                val endX = (x + radius).coerceAtMost(w - 1)
                for (kx in startX..endX) {
                    val p = pixels[rowOffset + kx]
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                    count++
                }
                temp[rowOffset + x] =
                    (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                val startY = (y - radius).coerceAtLeast(0)
                val endY = (y + radius).coerceAtMost(h - 1)
                for (ky in startY..endY) {
                    val p = temp[ky * w + x]
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                    count++
                }
                pixels[y * w + x] =
                    (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
    }
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

// ================================================================ carousel

private enum class LockPickerScreen { Carousel, Create, Customize, DateForm, BgType }

/** Kode gaya untuk "Gaya saya" + "Tempel dari teks" (nyata, bisa dibagikan). */
private data class LockCustomStyle(
    val name: String,
    val style: Int,
    val options: LockStyleOptions,
)

private fun encodeLockCustomStyle(entry: LockCustomStyle): String {
    val o = entry.options
    val fields = listOf(
        o.clockFormat, o.leadingZero, if (o.showDate) 1 else 0, o.dateForm,
        o.dateCase, if (o.tonearm) 1 else 0, if (o.bgBlur) 1 else 0,
        (o.bgDim * 100).toInt(), o.bgTint, o.lyricSize,
        if (o.showNextLyric) 1 else 0, if (o.showPlayer) 1 else 0,
        o.vinylSpin, if (o.bgMotion) 1 else 0,
        if (o.lyricsVisible) 1 else 0,
        o.clockSize, o.coverSize, o.contentOffsetX, o.contentOffsetY,
    ).joinToString(",")
    val safeName = entry.name.replace("|", " ").replace(";", " ").trim()
        .ifBlank { "Gaya saya" }
    return "ANTIDOP1|$safeName|${entry.style}|$fields"
}

private fun decodeLockCustomStyle(code: String): LockCustomStyle? {
    val parts = code.trim().split("|")
    if (parts.size != 4 || parts[0] != "ANTIDOP1") return null
    val style = parts[2].toIntOrNull()?.takeIf { it in 0..5 } ?: return null
    val nums = parts[3].split(",").map { it.trim().toIntOrNull() ?: return null }
    if (nums.size != 14 && nums.size != 15 && nums.size != 19) return null
    return LockCustomStyle(
        name = parts[1].ifBlank { "Gaya saya" },
        style = style,
        options = LockStyleOptions(
            clockFormat = nums[0].coerceIn(0, 2),
            leadingZero = nums[1].coerceIn(0, 2),
            showDate = nums[2] != 0,
            dateForm = nums[3].coerceIn(0, 4),
            dateCase = nums[4].coerceIn(0, 3),
            tonearm = nums[5] != 0,
            bgBlur = nums[6] != 0,
            bgDim = (nums[7].coerceIn(0, 100)) / 100f,
            bgTint = nums[8].coerceIn(0, 8),
            lyricSize = nums[9].coerceIn(0, 2),
            showNextLyric = nums[10] != 0,
            showPlayer = nums[11] != 0,
            vinylSpin = nums[12].coerceIn(0, 2),
            bgMotion = nums[13] != 0,
            // Kode lama 14 field: lirik terlihat.
            lyricsVisible = nums.getOrNull(14)?.let { it != 0 } ?: true,
            // Kode lama tanpa field layout: ukuran sedang, tanpa geser.
            clockSize = (nums.getOrNull(15) ?: 1).coerceIn(0, 2),
            coverSize = (nums.getOrNull(16) ?: 1).coerceIn(0, 2),
            contentOffsetX = (nums.getOrNull(17) ?: 0).coerceIn(-24, 24),
            contentOffsetY = (nums.getOrNull(18) ?: 0).coerceIn(-36, 36),
        ),
    )
}

private fun parseLockCustomStyles(raw: String): List<LockCustomStyle> =
    raw.split(";").mapNotNull { decodeLockCustomStyle(it) }.take(20)

@Composable
private fun LockStylePickerOverlay(
    ui: LockUiState,
    currentStyle: Int,
    options: LockStyleOptions,
    customStylesRaw: String,
    onOptionsChange: (LockStyleOptions) -> Unit,
    onCustomStylesChange: (String) -> Unit,
    onApplyStyle: (Int) -> Unit,
    onClose: () -> Unit,
) {
    var screen by remember { mutableStateOf(LockPickerScreen.Carousel) }
    val pagerState = rememberPagerState(
        initialPage = currentStyle.coerceIn(0, 5),
        pageCount = { LockStyleNames.size },
    )
    val scope = rememberCoroutineScope()
    // Snapshot untuk Batal di Sesuaikan.
    var customizeSnapshot by remember { mutableStateOf(options) }

    // Kembali: subhalaman ke Sesuaikan, Sesuaikan batal ke carousel,
    // Buat gaya ke carousel, carousel tutup (gaya terpilih hanya
    // diterapkan dengan mengetuk kartu).
    BackHandler {
        when (screen) {
            LockPickerScreen.Carousel -> onClose()
            LockPickerScreen.Create -> screen = LockPickerScreen.Carousel
            LockPickerScreen.Customize -> {
                onOptionsChange(customizeSnapshot)
                screen = LockPickerScreen.Carousel
            }
            LockPickerScreen.DateForm,
            LockPickerScreen.BgType,
            -> screen = LockPickerScreen.Customize
        }
    }

    fun applyAndClose() {
        onApplyStyle(pagerState.currentPage)
        onClose()
    }

    // Latar tint cover cokelat-merah gelap (frame carousel video 63).
    val carouselBg = Brush.verticalGradient(
        listOf(
            lerp(ui.ambient, Color(0xFF4A0E16), 0.78f),
            lerp(ui.ambient, Color(0xFF38090F), 0.86f),
            Color(0xFF2A060B),
        )
    )
    // Buka carousel: layar mengecil halus menjadi kartu.
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(
            1f,
            androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 260f),
        )
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val p = appear.value
                alpha = p.coerceIn(0f, 1f)
                scaleX = 1.14f - 0.14f * p
                scaleY = 1.14f - 0.14f * p
            }
            .background(carouselBg)
            .statusBarsPadding().navigationBarsPadding()
            .testTag("lockscreen_style_picker"),
    ) {
        when (screen) {
            LockPickerScreen.Carousel -> Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    LockStyleNames[pagerState.currentPage],
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.5.sp,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(16.dp))
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 42.dp),
                    pageSpacing = 16.dp,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { page ->
                    val selected = page == pagerState.currentPage
                    Box(
                        Modifier.fillMaxSize()
                            .graphicsLayer {
                                // Mengikuti jari secara kontinu.
                                val away = abs(
                                    pagerState.currentPage - page +
                                        pagerState.currentPageOffsetFraction
                                ).coerceIn(0f, 1f)
                                scaleX = 1f - 0.06f * away
                                scaleY = 1f - 0.06f * away
                                alpha = 1f - 0.28f * away
                            }
                            .clip(RoundedCornerShape(28.dp))
                            .border(
                                1.dp, Color.White.copy(alpha = 0.14f),
                                RoundedCornerShape(28.dp),
                            )
                            .clickable {
                                if (selected) {
                                    applyAndClose()
                                } else {
                                    scope.launch { pagerState.animateScrollToPage(page) }
                                }
                            }
                            .testTag("lockscreen_style_card_$page"),
                    ) {
                        // Pratinjau HIDUP: gaya asli dirender ukuran desain
                        // 360x780 lalu diskalakan ke kartu.
                        LockStyleScaledPreview(
                            style = page,
                            ui = ui.copy(options = options),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LockStyleNames.indices.forEach { index ->
                        Box(
                            Modifier.padding(horizontal = 3.dp)
                                .size(if (index == pagerState.currentPage) 7.dp else 5.dp)
                                .clip(CircleShape)
                                .background(
                                    Color.White.copy(
                                        alpha = if (index == pagerState.currentPage) {
                                            0.95f
                                        } else {
                                            0.38f
                                        }
                                    )
                                )
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LockCircleIconButton(R.drawable.add, "Buat gaya") {
                        screen = LockPickerScreen.Create
                    }
                    Box(
                        Modifier.width(148.dp).height(40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable {
                                customizeSnapshot = options
                                screen = LockPickerScreen.Customize
                            }
                            .testTag("lockscreen_customize_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Sesuaikan",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                    LockCircleIconButton(R.drawable.refresh, "Atur ulang opsi") {
                        onOptionsChange(LockStyleOptions())
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            LockPickerScreen.Create -> LockCreateStyleScreen(
                ui = ui,
                options = options,
                currentPage = pagerState.currentPage,
                customStyles = parseLockCustomStyles(customStylesRaw),
                onBack = { screen = LockPickerScreen.Carousel },
                onPickTemplate = { style, nextOptions ->
                    onOptionsChange(nextOptions)
                    onApplyStyle(style)
                    scope.launch { pagerState.animateScrollToPage(style) }
                    screen = LockPickerScreen.Carousel
                },
                onSaveCustom = { entry ->
                    val existing = parseLockCustomStyles(customStylesRaw)
                    if (existing.size < 20) {
                        onCustomStylesChange(
                            (existing + entry).joinToString(";") {
                                encodeLockCustomStyle(it)
                            }
                        )
                    }
                },
                onDeleteCustom = { entry ->
                    val remaining = parseLockCustomStyles(customStylesRaw)
                        .filterNot { it == entry }
                    onCustomStylesChange(
                        remaining.joinToString(";") { encodeLockCustomStyle(it) }
                    )
                },
            )

            LockPickerScreen.Customize,
            LockPickerScreen.DateForm,
            LockPickerScreen.BgType,
            -> Column(Modifier.fillMaxSize()) {
                // Sheet Sesuaikan di atas latar carousel, nama gaya
                // tetap terlihat di atas sheet (frame referensi).
                Spacer(Modifier.height(18.dp))
                Text(
                    LockStyleNames[pagerState.currentPage],
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.5.sp,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                topStart = 28.dp,
                                topEnd = 28.dp,
                            )
                        )
                        .background(Color(0xFF1B1C1F))
                ) {
                    LockCustomizeScreen(
                        ui = ui,
                        style = pagerState.currentPage,
                        options = options,
                        subPage = when (screen) {
                            LockPickerScreen.DateForm -> 1
                            LockPickerScreen.BgType -> 2
                            else -> 0
                        },
                        onOptionsChange = onOptionsChange,
                        onOpenDateForm = { screen = LockPickerScreen.DateForm },
                        onOpenBgType = { screen = LockPickerScreen.BgType },
                        onBackToCustomize = {
                            screen = LockPickerScreen.Customize
                        },
                        onCancel = {
                            onOptionsChange(customizeSnapshot)
                            screen = LockPickerScreen.Carousel
                        },
                        onDone = { screen = LockPickerScreen.Carousel },
                    )
                }
            }
        }
    }
}

/** Render gaya pada ukuran desain tetap 360x780, diskalakan memenuhi wadah. */
@Composable
private fun LockStyleScaledPreview(
    style: Int,
    ui: LockUiState,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        // Cover-fit: penuhi kartu di layar setinggi apa pun, tengah horizontal.
        val scale = maxOf(maxWidth.value / 360f, maxHeight.value / 780f)
        val densityPx = LocalDensity.current.density
        val offsetXPx = (maxWidth.value - 360f * scale) / 2f * densityPx
        val offsetYPx = (maxHeight.value - 780f * scale) / 2f * densityPx
        Box(
            Modifier.requiredSize(360.dp, 780.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetXPx
                    translationY = offsetYPx
                    transformOrigin = TransformOrigin(0f, 0f)
                }
        ) {
            LockStyleContent(style, ui, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun LockPillButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun LockCircleIconButton(iconRes: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

// ================================================================ Buat gaya

@Composable
private fun LockCreateStyleScreen(
    ui: LockUiState,
    options: LockStyleOptions,
    currentPage: Int,
    customStyles: List<LockCustomStyle>,
    onBack: () -> Unit,
    onPickTemplate: (Int, LockStyleOptions) -> Unit,
    onSaveCustom: (LockCustomStyle) -> Unit,
    onDeleteCustom: (LockCustomStyle) -> Unit,
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var pasteError by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    // Template Buat gaya (frame referensi): label -> gaya + preset opsi
    // nyata. Pratinjau grid me-render preset yang sama persis dengan
    // yang diterapkan saat template dipilih.
    val templates = listOf(
        Triple(
            "Kosong", 3,
            options.copy(
                showPlayer = false,
                showDate = false,
                lyricsVisible = false,
                showNextLyric = false,
            ),
        ),
        Triple(
            "Tengah", 0,
            options.copy(showPlayer = true, lyricsVisible = true),
        ),
        Triple(
            "Poster", 1,
            options.copy(showPlayer = true, lyricsVisible = true),
        ),
        Triple(
            "Minimal", 3,
            options.copy(
                showPlayer = true,
                showDate = true,
                lyricsVisible = true,
            ),
        ),
        Triple(
            "Sampul besar", 4,
            options.copy(showPlayer = true, lyricsVisible = true),
        ),
        Triple(
            "Piringan", 5,
            options.copy(
                showPlayer = true,
                lyricsVisible = true,
                tonearm = true,
                // Latar ungu seperti kartu Piringan di frame Buat gaya.
                bgTint = 7,
            ),
        ),
        Triple(
            "Teks besar", 2,
            options.copy(showPlayer = true, lyricsVisible = true),
        ),
    )

    Column(
        Modifier.fillMaxSize().background(Color(0xFF1B1C1F)),
    ) {
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                "Buat gaya",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
            Box(Modifier.align(Alignment.CenterEnd)) {
                LockPillButton("Selesai", onBack)
            }
        }
        Spacer(Modifier.height(14.dp))
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    "Mulai dari",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
            item {
                // Grid 2 kolom kartu pratinjau hidup (frame 63).
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    templates.chunked(2).forEach { rowTemplates ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            rowTemplates.forEach { (label, style, preset) ->
                                Column(
                                    Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth()
                                            .aspectRatio(0.46f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .border(
                                                1.dp, Color.White.copy(alpha = 0.12f),
                                                RoundedCornerShape(18.dp),
                                            )
                                            .clickable {
                                                onPickTemplate(style, preset)
                                            },
                                    ) {
                                        LockStyleScaledPreview(
                                            style = style,
                                            ui = ui.copy(options = preset),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    Text(
                                        label,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White.copy(alpha = 0.88f),
                                    )
                                }
                            }
                            if (rowTemplates.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Gaya saya (${customStyles.size} dari 20)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    if (customStyles.isEmpty()) {
                        Text(
                            "Belum ada gaya buatanmu. Pilih satu bentuk di atas.",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    }
                    customStyles.forEach { entry ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.07f))
                                .clickable {
                                    onPickTemplate(entry.style, entry.options)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.name,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    LockStyleNames[entry.style],
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.55f),
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = "Hapus gaya",
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(18.dp)
                                    .clickable { onDeleteCustom(entry) },
                            )
                        }
                    }
                    if (customStyles.size < 20) {
                        Box(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.07f))
                                .clickable {
                                    onSaveCustom(
                                        LockCustomStyle(
                                            name = "Gaya ${customStyles.size + 1} " +
                                                LockStyleNames[currentPage]
                                                    .lowercase()
                                                    .replaceFirstChar { it.uppercase() },
                                            style = currentPage,
                                            options = options,
                                        )
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(
                                "Simpan gaya saat ini ke Gaya saya",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Impor",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .clickable {
                                pasteText = ""
                                pasteError = false
                                showPasteDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Tempel dari teks",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            ">",
                            fontSize = 15.sp,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    }
                    Text(
                        "Kode gaya bisa disalin dari dialog Tempel dari teks " +
                            "lalu dibagikan sebagai teks biasa.",
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.50f),
                    )
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Tempel dari teks") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = {
                            pasteText = it
                            pasteError = false
                        },
                        label = { Text("Kode gaya (ANTIDOP1|...)") },
                        minLines = 2,
                        maxLines = 4,
                    )
                    if (pasteError) {
                        Text(
                            "Kode tidak dikenal. Periksa lagi teksnya.",
                            fontSize = 12.sp,
                            color = Color(0xFFFF8A80),
                        )
                    }
                    TextButton(onClick = {
                        clipboard.setText(
                            AnnotatedString(
                                encodeLockCustomStyle(
                                    LockCustomStyle(
                                        name = LockStyleNames[currentPage]
                                            .lowercase()
                                            .replaceFirstChar { it.uppercase() },
                                        style = currentPage,
                                        options = options,
                                    )
                                )
                            )
                        )
                    }) {
                        Text("Salin kode gaya saat ini")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val decoded = decodeLockCustomStyle(pasteText)
                    if (decoded == null) {
                        pasteError = true
                    } else {
                        showPasteDialog = false
                        onPickTemplate(decoded.style, decoded.options)
                    }
                }) {
                    Text("Pakai kode")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Batal")
                }
            },
        )
    }
}

// ================================================================ Sesuaikan

@Composable
private fun LockCustomizeScreen(
    ui: LockUiState,
    style: Int,
    options: LockStyleOptions,
    subPage: Int, // 0 utama, 1 bentuk tanggal, 2 jenis latar
    onOptionsChange: (LockStyleOptions) -> Unit,
    onOpenDateForm: () -> Unit,
    onOpenBgType: () -> Unit,
    onBackToCustomize: () -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
) {
    // Latar sheet disediakan pembungkus carousel.
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(10.dp))
        if (subPage != 0) {
            // Subhalaman pilihan (frame "Bentuk tanggal"): kembali + judul.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockPillButton("< Sesuaikan", onBackToCustomize)
                Spacer(Modifier.width(14.dp))
                Text(
                    if (subPage == 1) "Bentuk tanggal" else "Latar",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(18.dp))
            val choices = if (subPage == 1) {
                listOf("Ikuti gaya", "Panjang", "Pendek", "Hari saja", "Angka")
            } else {
                listOf("Sampul buram", "Warna polos")
            }
            val selectedIndex = if (subPage == 1) {
                options.dateForm
            } else {
                if (options.bgBlur) 0 else 1
            }
            Column(
                Modifier.padding(horizontal = 18.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.06f)),
            ) {
                choices.forEachIndexed { index, label ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                if (subPage == 1) {
                                    onOptionsChange(options.copy(dateForm = index))
                                } else {
                                    onOptionsChange(options.copy(bgBlur = index == 0))
                                }
                                onBackToCustomize()
                            }
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label,
                            fontSize = 14.sp,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        if (index == selectedIndex) {
                            Icon(
                                painter = painterResource(R.drawable.check),
                                contentDescription = "Dipilih",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (index != choices.lastIndex) {
                        Box(
                            Modifier.fillMaxWidth().height(1.dp)
                                .background(Color.White.copy(alpha = 0.07f))
                        )
                    }
                }
            }
            return@Column
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LockPillButton("Batal", onCancel)
            Spacer(Modifier.weight(1f))
            Text(
                LockStyleNames[style].lowercase()
                    .replaceFirstChar { it.uppercase() },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(Modifier.weight(1f))
            LockPillButton("Selesai", onDone)
        }
        Spacer(Modifier.height(14.dp))
        // Pratinjau kecil hidup di tengah atas (frame Sesuaikan).
        Box(
            Modifier.align(Alignment.CenterHorizontally)
                .width(74.dp).aspectRatio(0.46f)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
        ) {
            LockStyleScaledPreview(
                style = style,
                ui = ui.copy(options = options),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(16.dp))

        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // ---- Jam
            LockOptionSection(
                title = "Jam",
                trailing = {
                    Text(
                        "Atur ulang",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.clickable {
                            onOptionsChange(LockStyleOptions())
                        },
                    )
                },
            ) {
                LockSegmentedRow(
                    label = "Format jam",
                    choices = listOf("Ikuti ponsel", "12 jam", "24 jam"),
                    selected = options.clockFormat,
                ) { onOptionsChange(options.copy(clockFormat = it)) }
                LockSegmentedRow(
                    label = "Nol di depan jam",
                    choices = listOf("Ikuti gaya", "Dengan nol", "Tanpa nol"),
                    selected = options.leadingZero,
                ) { onOptionsChange(options.copy(leadingZero = it)) }
            }
            // ---- Ukuran & penempatan custom (chip + slider, semua
            // nyata: pratinjau kecil di atas langsung berubah, dan
            // diterapkan di semua gaya layar kunci).
            LockOptionSection(title = "Ukuran & penempatan") {
                LockSegmentedRow(
                    label = "Ukuran jam",
                    choices = listOf("Kecil", "Sedang", "Besar"),
                    selected = options.clockSize,
                ) { onOptionsChange(options.copy(clockSize = it)) }
                LockSegmentedRow(
                    label = if (style == 5) "Ukuran piringan" else "Ukuran sampul",
                    choices = listOf("Kecil", "Sedang", "Besar"),
                    selected = options.coverSize,
                ) { onOptionsChange(options.copy(coverSize = it)) }
                LockOffsetSliderRow(
                    label = "Geser kiri-kanan",
                    valueDp = options.contentOffsetX,
                    range = -24..24,
                ) { onOptionsChange(options.copy(contentOffsetX = it)) }
                LockOffsetSliderRow(
                    label = "Geser atas-bawah",
                    valueDp = options.contentOffsetY,
                    range = -36..36,
                ) { onOptionsChange(options.copy(contentOffsetY = it)) }
                Text(
                    "Geser penempatan mengubah posisi seluruh konten gaya; latar tetap diam.",
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.50f),
                )
            }
            // ---- Tanggal
            LockOptionSection(title = "Tanggal") {
                LockToggleRow("Tanggal", options.showDate) {
                    onOptionsChange(options.copy(showDate = it))
                }
                LockValueRow(
                    label = "Bentuk tanggal",
                    value = listOf(
                        "Ikuti gaya", "Panjang", "Pendek", "Hari saja", "Angka",
                    )[options.dateForm.coerceIn(0, 4)],
                    onClick = onOpenDateForm,
                )
                LockSegmentedRow(
                    label = "Huruf tanggal",
                    choices = listOf("Ikuti gaya", "KAPITAL", "huruf kecil", "Awal Kapital"),
                    selected = options.dateCase,
                ) { onOptionsChange(options.copy(dateCase = it)) }
            }
            // ---- Sampul (hanya PIRINGAN yang punya lengan jarum)
            if (style == 5) {
                LockOptionSection(title = "Sampul") {
                    LockToggleRow("Lengan jarum", options.tonearm) {
                        onOptionsChange(options.copy(tonearm = it))
                    }
                }
            }
            // ---- Latar (MINIM hitam pekat: opsi latar tidak berefek,
            // jadi tidak ditampilkan; SINEMA latarnya cover tajam,
            // pilihan buram/polos tidak berlaku di sana)
            if (style != 3) {
            LockOptionSection(title = "Latar") {
                if (style != 4) {
                    LockValueRow(
                        label = "Latar",
                        value = if (options.bgBlur) {
                            "Sampul buram"
                        } else {
                            "Warna polos"
                        },
                        onClick = onOpenBgType,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "Redupkan latar",
                            fontSize = 13.5.sp,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${(options.bgDim * 100).toInt()} %",
                            fontSize = 12.5.sp,
                            color = Color.White.copy(alpha = 0.60f),
                        )
                    }
                    var dimDraft by remember(options.bgDim) {
                        mutableFloatStateOf(options.bgDim)
                    }
                    Slider(
                        value = dimDraft,
                        onValueChange = { dimDraft = it },
                        onValueChangeFinished = {
                            onOptionsChange(options.copy(bgDim = dimDraft))
                        },
                        valueRange = 0f..1f,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Nuansa warna latar",
                        fontSize = 13.5.sp,
                        color = Color.White,
                    )
                    val tintDots = listOf(
                        Color.Transparent, Color(0xFFE53935), Color(0xFFFB8C00),
                        Color(0xFFFDD835), Color(0xFF43A047), Color(0xFF00ACC1),
                        Color(0xFF1E88E5), Color(0xFF8E24AA), Color(0xFFEC407A),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        tintDots.forEachIndexed { index, dot ->
                            Box(
                                Modifier.size(26.dp).clip(CircleShape)
                                    .background(
                                        if (index == 0) {
                                            Color.White.copy(alpha = 0.10f)
                                        } else {
                                            dot
                                        }
                                    )
                                    .border(
                                        width = if (options.bgTint == index) 2.dp else 1.dp,
                                        color = if (options.bgTint == index) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.30f)
                                        },
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        onOptionsChange(options.copy(bgTint = index))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (index == 0) {
                                    // Titik pertama = warna cover (otomatis),
                                    // ditandai garis miring seperti frame.
                                    Box(
                                        Modifier.size(12.dp).clip(CircleShape)
                                            .background(ui.ambient)
                                    )
                                    Box(
                                        Modifier.width(1.5.dp).height(24.dp)
                                            .graphicsLayer { rotationZ = 45f }
                                            .background(
                                                Color.White.copy(alpha = 0.75f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
            // ---- Lirik
            LockOptionSection(title = "Lirik") {
                LockToggleRow("Lirik", options.lyricsVisible) {
                    onOptionsChange(options.copy(lyricsVisible = it))
                }
                LockSegmentedRow(
                    label = "Ukuran lirik",
                    choices = listOf("Kecil", "Sedang", "Besar"),
                    selected = options.lyricSize,
                ) { onOptionsChange(options.copy(lyricSize = it)) }
                // Baris berikutnya hanya tampil di KLASIK/POSTER/PIRINGAN.
                if (style == 0 || style == 1 || style == 5) {
                    LockToggleRow("Lirik berikutnya", options.showNextLyric) {
                        onOptionsChange(options.copy(showNextLyric = it))
                    }
                }
                LockToggleRow("Pemutar", options.showPlayer) {
                    onOptionsChange(options.copy(showPlayer = it))
                }
            }
            // ---- Gerak
            if (style != 3) {
                LockOptionSection(title = "Gerak") {
                    if (style == 5) {
                        LockSegmentedRow(
                            label = "Putar piringan",
                            choices = listOf("Otomatis", "Nyala", "Mati"),
                            selected = options.vinylSpin,
                        ) { onOptionsChange(options.copy(vinylSpin = it)) }
                        Text(
                            "Menambah pemakaian baterai",
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.50f),
                        )
                    }
                    LockSegmentedRow(
                        label = "Gerak latar dan hiasan",
                        choices = listOf("Ikuti gaya", "Diam"),
                        selected = if (options.bgMotion) 0 else 1,
                    ) { onOptionsChange(options.copy(bgMotion = it == 0)) }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun LockOptionSection(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.60f),
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun LockSegmentedRow(
    label: String,
    choices: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 13.5.sp, color = Color.White)
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            choices.forEachIndexed { index, choice ->
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (index == selected) {
                                Color.White.copy(alpha = 0.28f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable { onSelect(index) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        choice,
                        fontSize = 11.5.sp,
                        fontWeight = if (index == selected) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Medium
                        },
                        color = Color.White.copy(
                            alpha = if (index == selected) 1f else 0.72f
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun LockToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 13.5.sp,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Color(0xFF34C759),
                checkedThumbColor = Color.White,
                uncheckedTrackColor = Color.White.copy(alpha = 0.22f),
                uncheckedThumbColor = Color.White,
                uncheckedBorderColor = Color.Transparent,
                checkedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun LockValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 13.5.sp,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            fontSize = 12.5.sp,
            color = Color.White.copy(alpha = 0.60f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            ">",
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.45f),
        )
    }
}

/** Slider geser penempatan (dp desain) dengan nilai + tombol tengah. */
@Composable
private fun LockOffsetSliderRow(
    label: String,
    valueDp: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = 13.5.sp,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (valueDp == 0) "Tengah" else "$valueDp dp",
                fontSize = 12.5.sp,
                color = Color.White.copy(alpha = 0.60f),
                modifier = Modifier.clickable { onChange(0) },
            )
        }
        var draft by remember(valueDp) { mutableFloatStateOf(valueDp.toFloat()) }
        Slider(
            value = draft,
            onValueChange = {
                draft = it
                // Live: pratinjau Sesuaikan langsung bergeser.
                onChange(it.toInt().coerceIn(range.first, range.last))
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / 4 - 1,
        )
    }
}
