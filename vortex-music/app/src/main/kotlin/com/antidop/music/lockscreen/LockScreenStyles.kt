/**
 * Antidop Musik Project (C) 2026
 *
 * Enam gaya layar kunci (carousel tahan cover): KLASIK, POSTER, RAKSASA,
 * MINIM, SINEMA, PIRINGAN. Semua gaya membaca sumber lirik + jam posisi
 * yang sama (build-114: LiveLyricsRepository/BetterLyrics utama, satu
 * LyricsSyncClock) yang disiapkan LockScreenPlayerContent; file ini hanya
 * menggambar. Pratinjau carousel me-render composable gaya yang sama dalam
 * ukuran desain tetap yang diskalakan, jadi pratinjaunya hidup (lirik,
 * progress, piringan berputar) bukan gambar mati.
 */

package com.antidop.music.lockscreen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.antidop.music.R
import com.antidop.music.lyrics.LiveLine
import com.antidop.music.lyrics.LiveWord
import com.antidop.music.lyrics.LyricsEntry
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.lyrics.sungCharPosition
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

val LockStyleNames = listOf("KLASIK", "POSTER", "RAKSASA", "MINIM", "SINEMA", "PIRINGAN")

/** Migrasi theme lama (build-117) ke gaya carousel terdekat. */
fun migrateLockThemeToStyle(theme: Int): Int = when (theme) {
    0 -> 0 // Gelap Blur -> KLASIK
    1 -> 4 // Cover Besar -> SINEMA
    2 -> 2 // Terang Lirik -> RAKSASA
    3 -> 0 // Krem Klasik -> KLASIK
    4 -> 2 // Gelap Lirik Atas -> RAKSASA
    5 -> 1 // Gradien Biru -> POSTER
    6 -> 5 // Kaca 3D Miring -> PIRINGAN
    else -> 0
}

/** Opsi "Sesuaikan" carousel; semua nyata, tersimpan di DataStore. */
data class LockStyleOptions(
    val clockFormat: Int = 0, // 0 ikuti ponsel, 1 = 12 jam, 2 = 24 jam
    val leadingZero: Int = 0, // 0 ikuti gaya, 1 dengan nol, 2 tanpa nol
    val showDate: Boolean = true,
    val dateForm: Int = 0, // 0 ikuti gaya, 1 panjang, 2 pendek, 3 hari saja, 4 angka
    val dateCase: Int = 0, // 0 ikuti gaya, 1 KAPITAL, 2 huruf kecil, 3 Awal Kapital
    val tonearm: Boolean = true,
    val bgBlur: Boolean = true,
    val bgDim: Float = 0f,
    val bgTint: Int = 0, // 0 cover, 1 merah, 2 oranye, 3 kuning, 4 hijau, 5 teal, 6 biru, 7 ungu, 8 pink
    val lyricSize: Int = 1, // 0 kecil, 1 sedang, 2 besar
    val lyricsVisible: Boolean = true,
    val showNextLyric: Boolean = true,
    val showPlayer: Boolean = true,
    val vinylSpin: Int = 0, // 0 otomatis, 1 nyala, 2 mati
    val bgMotion: Boolean = true,
)

/** Semua yang dibutuhkan satu gaya untuk menggambar + berinteraksi. */
data class LockUiState(
    val title: String,
    val artist: String,
    val coverUrl: String?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val entries: List<LyricsEntry>,
    val plainLines: List<String>,
    val currentIndex: Int,
    val positionProvider: () -> Long,
    val ambient: Color,
    val blurredBackdrop: ImageBitmap?,
    val nowMillis: Long,
    val locale: Locale,
    val system24Hour: Boolean,
    val isPreviewMode: Boolean,
    val showLyrics: Boolean,
    val options: LockStyleOptions,
    /** false di kartu carousel: gambar hidup, sentuhan milik pager/kartu. */
    val interactive: Boolean,
    /** Gaya yang sedang digambar (untuk opsi "Ikuti gaya"). */
    val style: Int = 0,
    val onPrevious: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onScrubStart: (Float) -> Unit,
    val onScrubChange: (Float) -> Unit,
    val onScrubEnd: (Float) -> Unit,
    val onSeekToLine: (Long) -> Unit,
    val onLongPressStyle: () -> Unit,
    val onUnlock: () -> Unit,
) {
    val lyricScale: Float
        get() = when (options.lyricSize) {
            0 -> 0.85f
            2 -> 1.18f
            else -> 1f
        }

    /** Indeks baris yang ditampilkan sebagai aktif (sebelum baris pertama: baris pertama). */
    val displayIndex: Int get() = if (entries.isEmpty()) -1 else currentIndex.coerceAtLeast(0)
    val activeEntry: LyricsEntry? get() = entries.getOrNull(displayIndex)
    val prevEntry: LyricsEntry? get() = if (currentIndex > 0) entries.getOrNull(currentIndex - 1) else null
    val nextEntry: LyricsEntry? get() = entries.getOrNull(displayIndex + 1)
    val nextEntryTimeMs: Long
        get() = nextEntry?.time ?: ((activeEntry?.time ?: 0L) + 3600L)
    val progress: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

@Composable
fun LockStyleContent(style: Int, ui: LockUiState, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val designDensity = minOf(constraints.maxWidth / 360f, constraints.maxHeight / 780f)
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(designDensity, 1f),
        ) {
        Box(Modifier.fillMaxSize()) {
        LockBackdrop(style, ui)
        val styledUi = ui.copy(
            style = style,
            showLyrics = ui.showLyrics && ui.options.lyricsVisible,
        )
        when (style) {
            1 -> LockStylePoster(styledUi)
            2 -> LockStyleRaksasa(styledUi)
            3 -> LockStyleMinim(styledUi)
            4 -> LockStyleSinema(styledUi)
            5 -> LockStylePiringan(styledUi)
            else -> LockStyleKlasik(styledUi)
        }
        }
        }
    }
}

// ---------------------------------------------------------------- latar

private fun lockTintBase(ui: LockUiState): Color = when (ui.options.bgTint) {
    1 -> Color(0xFF5E1414)
    2 -> Color(0xFF5E3410)
    3 -> Color(0xFF5E5210)
    4 -> Color(0xFF14522A)
    5 -> Color(0xFF0F4A4A)
    6 -> Color(0xFF12275E)
    7 -> Color(0xFF2E1748)
    8 -> Color(0xFF5E1740)
    else -> ui.ambient
}

/** Gerak latar: Ken Burns sangat pelan (1,0 ke 1,09 dalam 18 detik). */
@Composable
private fun rememberLockBgMotionScale(ui: LockUiState): Float {
    val motion = rememberInfiniteTransition(label = "lockBgMotion")
    val motionScale by motion.animateFloat(
        initialValue = 1f,
        targetValue = if (ui.options.bgMotion) 1.09f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "lockBgMotionScale",
    )
    return motionScale
}

@Composable
private fun LockBackdrop(style: Int, ui: LockUiState) {
    val base = lockTintBase(ui)
    val motionScale = rememberLockBgMotionScale(ui)
    Box(Modifier.fillMaxSize().background(Color.Black))
    val showBlurImage = ui.options.bgBlur && ui.blurredBackdrop != null &&
        style != 3 && style != 4 // MINIM hitam pekat, SINEMA band hitam
    if (showBlurImage) {
        Image(
            bitmap = ui.blurredBackdrop!!,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = motionScale
                scaleY = motionScale
            },
        )
    }
    val scrim: Brush = when (style) {
        1 -> Brush.verticalGradient(
            // POSTER: gradien merah (dari cover) ke biru.
            listOf(
                lerp(base, Color(0xFFB3232A), 0.62f).copy(alpha = 0.88f),
                lerp(base, Color(0xFF5B1F4D), 0.55f).copy(alpha = 0.90f),
                lerp(base, Color(0xFF12275E), 0.72f).copy(alpha = 0.94f),
            )
        )
        2 -> Brush.verticalGradient(
            // RAKSASA: atas merah gelap dari cover, bawah biru-hitam.
            listOf(
                lerp(base, Color.Black, 0.72f).copy(alpha = 0.94f),
                Color(0xFF08131F).copy(alpha = 0.97f),
            )
        )
        3 -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
        4 -> Brush.verticalGradient(listOf(Color.Black, Color(0xFF0A0A0B)))
        5 -> Brush.verticalGradient(
            listOf(
                lerp(base, Color(0xFF2A140E), 0.45f).copy(alpha = 0.90f),
                lerp(base, Color.Black, 0.62f).copy(alpha = 0.95f),
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                base.copy(alpha = 0.72f),
                base.copy(alpha = 0.80f),
                lerp(base, Color.Black, 0.35f).copy(alpha = 0.90f),
            )
        )
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                if (!showBlurImage && style != 3) {
                    scaleX = motionScale
                    scaleY = motionScale
                }
            }
            .background(scrim)
    )
    if (style == 1) {
        // Pola garis persegi samar di kanan POSTER (frame referensi).
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = motionScale
                scaleY = motionScale
            }
        ) {
            val rects = listOf(
                floatArrayOf(0.56f, 0.335f, 0.44f, 0.085f),
                floatArrayOf(0.69f, 0.445f, 0.31f, 0.065f),
                floatArrayOf(0.52f, 0.555f, 0.48f, 0.075f),
                floatArrayOf(0.71f, 0.665f, 0.29f, 0.065f),
                floatArrayOf(0.58f, 0.775f, 0.42f, 0.075f),
            )
            rects.forEach { r ->
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.07f),
                    topLeft = Offset(size.width * r[0], size.height * r[1]),
                    size = Size(size.width * r[2], size.height * r[3]),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(width = 1.5f),
                )
            }
        }
    }
    // Redupkan latar (slider Sesuaikan). SINEMA meredupkan cover-nya
    // sendiri di LockStyleSinema, jadi di sini dilewati agar band hitam
    // dan teks tidak ikut gelap.
    val dim = (ui.options.bgDim.coerceIn(0f, 1f) * 0.55f)
    if (dim > 0.01f && style != 3 && style != 4) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

// ---------------------------------------------------------------- jam & tanggal

private data class LockClockParts(val hour: String, val minute: String, val amPm: String?)

private fun lockClockParts(ui: LockUiState): LockClockParts {
    val cal = Calendar.getInstance(ui.locale).apply { timeInMillis = ui.nowMillis }
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val use24 = when (ui.options.clockFormat) {
        1 -> false
        2 -> true
        else -> ui.system24Hour
    }
    val hourValue = if (use24) {
        hour24
    } else {
        val h = hour24 % 12
        if (h == 0) 12 else h
    }
    // "Ikuti gaya": POSTER/MINIM/RAKSASA dengan nol, sisanya tanpa nol.
    val withZero = when (ui.options.leadingZero) {
        1 -> true
        2 -> false
        else -> ui.style in setOf(1, 2, 3)
    }
    val hourText = if (withZero) {
        hourValue.toString().padStart(2, '0')
    } else {
        hourValue.toString()
    }
    return LockClockParts(
        hour = hourText,
        minute = minute.toString().padStart(2, '0'),
        amPm = if (use24) null else if (hour24 < 12) "AM" else "PM",
    )
}

/** Pemisah jam gaya titik untuk locale Indonesia (21.18), selain itu titik dua. */
private fun lockDotSeparator(ui: LockUiState): String =
    if (ui.locale.language.lowercase(Locale.ROOT) in setOf("id", "in")) "." else ":"

private fun lockClockText(ui: LockUiState, separator: String = ":"): String {
    val p = lockClockParts(ui)
    return buildString {
        append(p.hour)
        append(separator)
        append(p.minute)
        if (p.amPm != null) {
            append(' ')
            append(p.amPm)
        }
    }
}

private fun lockDateText(ui: LockUiState): String {
    // Bentuk: 0 ikuti gaya (SINEMA pendek, lain panjang), 1 panjang,
    // 2 pendek, 3 hari saja, 4 angka.
    val form = if (ui.options.dateForm == 0) {
        if (ui.style == 4) 2 else 1
    } else {
        ui.options.dateForm
    }
    val pattern = when (form) {
        2 -> "EEE, d MMM"
        3 -> "EEEE"
        4 -> "dd/MM/yyyy"
        else -> "EEEE, d MMMM"
    }
    val raw = SimpleDateFormat(pattern, ui.locale).format(Date(ui.nowMillis))
    val titleCased = raw.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(ui.locale) else it.toString()
    }
    // Huruf: 0 ikuti gaya (SINEMA KAPITAL, lain Awal Kapital).
    val case = if (ui.options.dateCase == 0) {
        if (ui.style == 4) 1 else 3
    } else {
        ui.options.dateCase
    }
    return when (case) {
        1 -> titleCased.uppercase(ui.locale)
        2 -> titleCased.lowercase(ui.locale)
        else -> titleCased
    }
}

@Composable
private fun lockDateFontFamily(ui: LockUiState): FontFamily =
    com.antidop.music.ui.theme.LocalResolvedFonts.current.display.fontFamily

@Composable
private fun lockDisplayFont(): FontFamily =
    com.antidop.music.ui.theme.LocalResolvedFonts.current.display.fontFamily

@Composable
private fun lockLyricsFont(): FontFamily =
    com.antidop.music.ui.theme.LocalResolvedFonts.current.lyrics.fontFamily

/** Tahan (long-press) untuk membuka carousel gaya; mati di pratinjau carousel. */
@Composable
private fun Modifier.lockLongPress(ui: LockUiState): Modifier {
    // rememberUpdatedState: gesture tidak menangkap ui komposisi pertama
    // (playerConnection bisa masih null saat itu).
    val currentUi by rememberUpdatedState(ui)
    return if (!ui.interactive) {
        this
    } else {
        this.pointerInput(Unit) {
            detectTapGestures(onLongPress = { currentUi.onLongPressStyle() })
        }
    }
}

@Composable
private fun LockUnlockHint(ui: LockUiState, text: String?, color: Color = Color.White) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .then(
                if (ui.interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = ui.onUnlock,
                    )
                } else {
                    Modifier
                }
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (text != null) {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = color.copy(alpha = 0.80f),
                textAlign = TextAlign.Center,
            )
        }
        Box(
            Modifier.width(128.dp).height(4.dp).clip(CircleShape)
                .background(color.copy(alpha = 0.85f))
        )
    }
}

@Composable
private fun LockCover(
    ui: LockUiState,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    longPress: Boolean = true,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.12f))
            .then(if (longPress) Modifier.lockLongPress(ui) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (!ui.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = ui.coverUrl,
                contentDescription = ui.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.music_note),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- kontrol & progress

@Composable
private fun LockTransportButton(
    ui: LockUiState,
    iconRes: Int,
    description: String,
    size: Dp,
    iconSize: Dp,
    tint: Color,
    circleBg: Color? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape)
            .then(if (circleBg != null) Modifier.background(circleBg) else Modifier)
            .then(
                if (ui.interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, color = tint),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun LockControlsRow(
    ui: LockUiState,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    pauseCircleBg: Color? = null,
    pauseTint: Color = Color.White,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LockTransportButton(
            ui, R.drawable.skip_previous, "Sebelumnya",
            size = if (compact) 44.dp else 54.dp,
            iconSize = if (compact) 26.dp else 34.dp,
            tint = tint, onClick = ui.onPrevious,
        )
        LockTransportButton(
            ui,
            if (ui.isPlaying) R.drawable.pause else R.drawable.play,
            if (ui.isPlaying) "Jeda" else "Putar",
            size = if (compact) 50.dp else 60.dp,
            iconSize = if (compact) 30.dp else 40.dp,
            tint = pauseTint, circleBg = pauseCircleBg,
            onClick = ui.onTogglePlayPause,
        )
        LockTransportButton(
            ui, R.drawable.skip_next, "Berikutnya",
            size = if (compact) 44.dp else 54.dp,
            iconSize = if (compact) 26.dp else 34.dp,
            tint = tint, onClick = ui.onNext,
        )
    }
}

@Composable
private fun LockProgressBar(
    ui: LockUiState,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.24f),
    fillColor: Color = Color.White.copy(alpha = 0.94f),
    barHeight: Dp = 5.dp,
) {
    var localFraction by remember { mutableFloatStateOf(ui.progress) }
    var dragging by remember { mutableStateOf(false) }
    val currentUi by rememberUpdatedState(ui)
    val displayed = if (dragging) localFraction else ui.progress
    BoxWithConstraints(
        modifier = modifier.height(22.dp).then(
            if (!ui.interactive) {
                Modifier
            } else {
                Modifier
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1))
                                .coerceIn(0f, 1f)
                            currentUi.onScrubEnd(frac)
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                localFraction = (offset.x / size.width.coerceAtLeast(1))
                                    .coerceIn(0f, 1f)
                                currentUi.onScrubStart(localFraction)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                localFraction =
                                    (change.position.x / size.width.coerceAtLeast(1))
                                        .coerceIn(0f, 1f)
                                currentUi.onScrubChange(localFraction)
                            },
                            onDragEnd = {
                                dragging = false
                                currentUi.onScrubEnd(localFraction)
                            },
                            onDragCancel = {
                                dragging = false
                                currentUi.onScrubEnd(localFraction)
                            },
                        )
                    }
            }
        ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth()
                .height(if (dragging) barHeight + 2.dp else barHeight)
                .clip(CircleShape).background(trackColor)
        ) {
            Box(
                Modifier.fillMaxWidth(displayed.coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(CircleShape).background(fillColor)
            )
        }
    }
}

@Composable
private fun LockProgressWithTimes(
    ui: LockUiState,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    thin: Boolean = false,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LockProgressBar(
            ui,
            modifier = Modifier.fillMaxWidth(),
            trackColor = color.copy(alpha = 0.24f),
            fillColor = color.copy(alpha = 0.94f),
            barHeight = if (thin) 3.dp else 5.dp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                formatLockTime(ui.positionMs),
                style = TextStyle(
                    fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    color = color.copy(alpha = 0.78f), fontFeatureSettings = "tnum",
                ),
            )
            Text(
                if (ui.durationMs > 0L) {
                    "-${formatLockTime((ui.durationMs - ui.positionMs).coerceAtLeast(0L))}"
                } else {
                    "-0:00"
                },
                style = TextStyle(
                    fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    color = color.copy(alpha = 0.78f), fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

internal fun formatLockTime(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", totalSec / 60L, totalSec % 60L)
}

// ---------------------------------------------------------------- karaoke

/** Baris aktif karaoke: per kata bila word timing ada, selain itu sapuan karakter. */
@Composable
private fun LockKaraokeLine(
    ui: LockUiState,
    entry: LyricsEntry,
    fontSizeSp: Float,
    sungColor: Color,
    activeColor: Color,
    unsungColor: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
    underlineActiveWord: Boolean = false,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    sweep: Boolean = false,
    lineHeightRatio: Float = 1.22f,
) {
    val nextTimeMs = ui.nextEntryTimeMs
    val words = remember(entry, nextTimeMs) { lockWordSpans(entry, nextTimeMs) }
    // Tick hanya di baris aktif (delay-based, bukan frame clock: frame bisa
    // berhenti di layar kunci). Posisi dari jam bersama build-114.
    var posMs by remember(entry) { mutableLongStateOf(ui.positionProvider()) }
    val playingState = rememberUpdatedState(ui.isPlaying)
    val providerState = rememberUpdatedState(ui.positionProvider)
    LaunchedEffect(entry) {
        while (isActive) {
            val pos = providerState.value()
            if (pos != posMs) posMs = pos
            delay(if (playingState.value) 16L else 120L)
        }
    }
    // POSTER (bergaris bawah): kata muncul satu per satu dari buram.
    val reveal = underlineActiveWord
    val annotated = buildAnnotatedString {
        append(entry.text)
        words.forEach { w ->
            val enter = ((posMs - w.startMs + 90L) / 180f).coerceIn(0f, 1f)
            val length = w.end - w.start
            val done = length *
                ((posMs - w.startMs).toFloat() / (w.endMs - w.startMs)).coerceIn(0f, 1f)
            val leave = ((posMs - w.endMs) / 120f).coerceIn(0f, 1f)
            fun style(color: Color, from: Int, to: Int) {
                val span = when {
                    !reveal || enter >= 1f -> SpanStyle(color = color)
                    enter <= 0f -> SpanStyle(
                        color = Color.Transparent,
                        shadow = Shadow(Color.Transparent, Offset.Zero, 0f),
                    )
                    else -> SpanStyle(
                        color = color.copy(alpha = color.alpha * enter * enter),
                        shadow = Shadow(
                            color.copy(alpha = color.alpha * enter),
                            Offset.Zero,
                            (1f - enter) * 24f + 1f,
                        ),
                    )
                }
                addStyle(span, from, to)
            }
            if (sweep || reveal) {
                // Sapuan huruf demi huruf, kiri ke kanan.
                for (n in 0 until length) {
                    val part = (done - n).coerceIn(0f, 1f)
                    val color = when {
                        !reveal -> lerp(unsungColor, sungColor, part)
                        posMs >= w.endMs -> lerp(activeColor, sungColor, leave)
                        else -> lerp(unsungColor, activeColor, part)
                    }
                    style(color, w.start + n, w.start + n + 1)
                }
            } else {
                // Gaya besar/ringkas: kata menyala utuh.
                val color = when {
                    posMs >= w.endMs -> lerp(activeColor, sungColor, leave)
                    posMs >= w.startMs -> activeColor
                    else -> unsungColor
                }
                style(color, w.start, w.end)
            }
        }
    }
    var layout by remember(entry) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = annotated,
        onTextLayout = { layout = it },
        style = TextStyle(
            fontFamily = lockLyricsFont(),
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * lineHeightRatio).sp,
            fontWeight = fontWeight,
            textAlign = textAlign,
            color = unsungColor,
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.35f),
                offset = Offset(0f, 2f),
                blurRadius = 10f,
            ),
        ),
        modifier = modifier
            .drawWithContent {
                drawContent()
                val result = layout ?: return@drawWithContent
                if (!underlineActiveWord) return@drawWithContent
                val w = words.lastOrNull { posMs >= it.startMs && posMs < it.endMs }
                    ?: return@drawWithContent
                if (w.end > result.layoutInput.text.length) return@drawWithContent
                // Garis bawah menyapu mengikuti nyanyian.
                val done = (w.end - w.start) *
                    ((posMs - w.startMs).toFloat() / (w.endMs - w.startMs)).coerceIn(0f, 1f)
                val thickness = fontSizeSp.sp.toPx() * 0.07f
                for (i in w.start until w.end) {
                    val part = (done - (i - w.start)).coerceIn(0f, 1f)
                    if (part <= 0f) break
                    val box = result.getBoundingBox(i)
                    val y = result.getLineBaseline(result.getLineForOffset(i)) +
                        thickness * 2f
                    drawLine(
                        activeColor,
                        Offset(box.left, y),
                        Offset(box.left + box.width * part, y),
                        thickness,
                    )
                }
            }
            .then(
                if (ui.interactive) {
                    Modifier.clickable { ui.onSeekToLine(entry.time) }
                } else {
                    Modifier
                }
            ),
    )
}

private class LockWordSpan(val start: Int, val end: Int, val startMs: Long, val endMs: Long)

/**
 * Rentang karakter + waktu tiap kata. Lirik tanpa waktu per kata dibagi
 * proporsional panjang kata sepanjang durasi baris.
 */
private fun lockWordSpans(entry: LyricsEntry, nextTimeMs: Long): List<LockWordSpan> {
    val timed = entry.words.orEmpty().filter { it.text.isNotBlank() }
    if (timed.isNotEmpty()) {
        val ranges = LyricsUtils.wordCharRanges(entry.text, timed.map { it.text.trim() })
        val spans = timed.mapIndexedNotNull { i, w ->
            val range = ranges.getOrNull(i) ?: return@mapIndexedNotNull null
            if (range.first < 0 || range.last < range.first) return@mapIndexedNotNull null
            val start = (w.startTime * 1000.0).toLong()
            val end = (w.endTime * 1000.0).toLong().takeIf { it > start }
                ?: (start + 300L)
            LockWordSpan(range.first, (range.last + 1).coerceAtMost(entry.text.length), start, end)
        }
        if (spans.size == timed.size) return spans
    }
    val tokens = Regex("\\S+").findAll(entry.text).toList()
    val chars = tokens.sumOf { it.value.length }.coerceAtLeast(1)
    val lineEnd = when {
        entry.endTime > entry.time -> entry.endTime
        nextTimeMs > entry.time && nextTimeMs - entry.time < 12_000L -> nextTimeMs
        else -> entry.time + 4_000L
    }
    val duration = (lineEnd - entry.time) * 0.85f
    var used = 0
    return tokens.map { t ->
        val start = entry.time + (duration * used / chars).toLong()
        used += t.value.length
        val end = entry.time + (duration * used / chars).toLong()
        LockWordSpan(t.range.first, t.range.last + 1, start, end.coerceAtLeast(start + 1))
    }
}

/**
 * Perpindahan baris aktif gaya satu-baris: baris lama memudar sambil
 * baris baru naik pelan (ghost tumpang tindih seperti frame RAKSASA),
 * bukan ganti mendadak. Karaoke di dalam tetap dari jam yang sama.
 */
@Composable
private fun LockActiveLineTransition(
    entry: LyricsEntry?,
    modifier: Modifier = Modifier,
    crossfade: Boolean = false,
    content: @Composable (LyricsEntry) -> Unit,
) {
    AnimatedContent(
        targetState = entry,
        transitionSpec = {
            val ease = androidx.compose.animation.core.FastOutSlowInEasing
            if (crossfade) {
                (fadeIn(tween(300, easing = ease)) +
                    androidx.compose.animation.scaleIn(
                        tween(300, easing = ease),
                        initialScale = 1.06f,
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f),
                    ))
                    .togetherWith(fadeOut(tween(260, easing = ease)))
                    .using(androidx.compose.animation.SizeTransform(clip = false))
            } else (fadeIn(tween(420, delayMillis = 60, easing = ease)) +
                slideInVertically(tween(480, easing = ease)) { it / 4 } +
                androidx.compose.animation.scaleIn(tween(480, easing = ease), initialScale = 0.96f))
                .togetherWith(
                    fadeOut(tween(240, easing = ease)) +
                        androidx.compose.animation.slideOutVertically(tween(420, easing = ease)) { -it / 5 }
                )
                .using(androidx.compose.animation.SizeTransform(clip = false))
        },
        label = "lockActiveLine",
        modifier = modifier,
    ) { current ->
        if (current != null) {
            content(current)
        } else {
            Spacer(Modifier.height(1.dp))
        }
    }
}

/** Daftar lirik KLASIK: aktif terang, sekitar redup, ukuran seragam anti-lompat. */
@Composable
private fun LockLyricsList(ui: LockUiState, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val entries = ui.entries
    val currentLineIndex = ui.currentIndex
    var lastScrolledIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(currentLineIndex, entries) {
        if (currentLineIndex in entries.indices) {
            // Dua baris sebelumnya terlihat di atas baris aktif (frame KLASIK).
            val targetIndex = (currentLineIndex - 2).coerceAtLeast(0)
            val jumped = lastScrolledIndex >= 0 &&
                abs(currentLineIndex - lastScrolledIndex) > 2
            lastScrolledIndex = currentLineIndex
            runCatching {
                val info = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == targetIndex }
                when {
                    jumped || info == null ->
                        listState.scrollToItem(index = targetIndex, scrollOffset = 0)
                    else -> {
                        val delta = info.offset - listState.layoutInfo.beforeContentPadding
                        if (delta != 0) {
                            listState.animateScrollBy(
                                delta.toFloat(),
                                androidx.compose.animation.core.spring(
                                    dampingRatio = 1f,
                                    stiffness = 90f,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
    val sizeSp = 27f * ui.lyricScale
    LazyColumn(
        state = listState,
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.16f to Color.Black,
                        0.88f to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            },
        contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        userScrollEnabled = ui.interactive,
    ) {
        itemsIndexed(entries, key = { index, entry -> "lock-$index-${entry.time}" }) { index, entry ->
            // Terang-redup baris berubah halus, tidak melompat.
            val fade by animateFloatAsState(
                targetValue = when (index - currentLineIndex.coerceAtLeast(0)) {
                    0 -> 1f
                    -1 -> 0.36f
                    in Int.MIN_VALUE..-2 -> 0.24f
                    else -> 0.50f
                },
                animationSpec = tween(420),
                label = "lockLineFade",
            )
            when {
                index == currentLineIndex -> LockKaraokeLine(
                    ui = ui,
                    entry = entry,
                    fontSizeSp = sizeSp,
                    sungColor = Color.White,
                    activeColor = Color.White,
                    unsungColor = Color.White.copy(alpha = 0.50f),
                    modifier = Modifier.fillMaxWidth(),
                    sweep = true,
                )
                index > currentLineIndex && !ui.options.showNextLyric -> {
                    // Opsi "Lirik berikutnya" mati: ruang dipertahankan agar
                    // posisi scroll tidak melompat.
                    Spacer(Modifier.height((sizeSp * 1.22f).dp))
                }
                else -> {
                    Text(
                        text = entry.text,
                        style = TextStyle(
                            fontFamily = lockLyricsFont(),
                            fontSize = sizeSp.sp,
                            lineHeight = (sizeSp * 1.22f).sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = fade),
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.25f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 6f,
                            ),
                        ),
                        modifier = Modifier.fillMaxWidth()
                            .blur(
                                if (index < currentLineIndex - 1) 2.5.dp else 0.dp,
                                androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded,
                            )
                            .then(
                            if (ui.interactive) {
                                Modifier.clickable { ui.onSeekToLine(entry.time) }
                            } else {
                                Modifier
                            }
                        ),
                    )
                }
            }
        }
    }
}

/** RAKSASA: baris pendek sangat besar, baris panjang mengecil (video referensi). */
private fun lockGiantSize(text: String): Float {
    val tier = when {
        text.length <= 12 -> 96f
        text.length <= 28 -> 76f
        text.length <= 55 -> 64f
        else -> 54f
    }
    // Kata terpanjang tidak boleh terpotong di tengah.
    val longest = text.split(' ').maxOf { it.length }.coerceAtLeast(1)
    return minOf(tier, 520f / longest).coerceAtLeast(38f)
}

/** Teks lirik aktif statis (lirik polos / tanpa sinkron) atau null. */
private fun lockPlainActiveText(ui: LockUiState): String? =
    if (ui.showLyrics && ui.entries.isEmpty()) ui.plainLines.firstOrNull() else null

// ---------------------------------------------------------------- KLASIK

@Composable
private fun LockStyleKlasik(ui: LockUiState) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(52.dp))
        Icon(
            painter = painterResource(if (ui.isPreviewMode) R.drawable.lock_open else R.drawable.lock),
            contentDescription = "Terkunci",
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.height(8.dp))
        if (ui.options.showDate) {
            Text(
                text = lockDateText(ui),
                style = TextStyle(
                    fontFamily = lockDateFontFamily(ui),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.96f),
                ),
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = lockClockText(ui, separator = lockDotSeparator(ui)),
            style = TextStyle(
                fontFamily = lockDisplayFont(),
                fontSize = 68.sp,
                lineHeight = 74.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.5).sp,
                color = Color.White,
                shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 3f), 10f),
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.lockLongPress(ui),
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                ui.showLyrics && ui.entries.isNotEmpty() ->
                    LockLyricsList(ui, Modifier.fillMaxSize())
                ui.showLyrics && ui.plainLines.isNotEmpty() -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    userScrollEnabled = ui.interactive,
                ) {
                    itemsIndexed(ui.plainLines) { _, line ->
                        Text(
                            text = line,
                            fontFamily = lockLyricsFont(),
                            fontSize = (24f * ui.lyricScale).sp,
                            lineHeight = (31f * ui.lyricScale).sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.80f),
                        )
                    }
                }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LockCover(ui, Modifier.size(210.dp), RoundedCornerShape(26.dp))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (ui.options.showPlayer) {
            // Kartu pemutar bawah: cover kecil + judul/artis, progress, kontrol.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(
                        // Kartu abu terang tembus pandang (frame KLASIK),
                        // bukan gelap pekat.
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.20f),
                                Color.White.copy(alpha = 0.12f),
                            )
                        )
                    )
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.14f),
                            )
                        ),
                        RoundedCornerShape(24.dp),
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    LockCover(ui, Modifier.size(42.dp), RoundedCornerShape(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            ui.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee(),
                        )
                        Text(
                            ui.artist,
                            fontSize = 14.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                LockProgressWithTimes(ui, Modifier.fillMaxWidth())
                LockControlsRow(ui, Modifier.fillMaxWidth(), compact = true)
            }
            Spacer(Modifier.height(12.dp))
        }
        LockUnlockHint(
            ui,
            text = if (ui.isPreviewMode) {
                "Usap ke atas untuk tutup"
            } else {
                "Usap ke atas untuk buka kunci"
            },
        )
        Spacer(Modifier.height(38.dp))
    }
}

// ---------------------------------------------------------------- POSTER

@Composable
private fun LockStylePoster(ui: LockUiState) {
    // Struktur POSTER (frame 63): gradien merah-ke-biru, baris atas
    // "● SEDANG DIPUTAR" kiri + tanggal kanan; jam raksasa DUA BARIS di
    // KIRI (jam solid putih, menit outline) sejajar cover kotak di KANAN
    // dengan piringan hitam mengintip di belakang kanan cover dan
    // judul/artis kecil rata kanan di bawah cover; baris sebelumnya
    // kecil KAPITAL berawalan garis; baris aktif besar karaoke per kata
    // (kata aktif pink bergaris bawah); "SELANJUTNYA" + baris berikut;
    // pill bawah cover kecil + judul/waktu + waveform + pause krem.
    val pink = Color(0xFFFF8A85)
    val cream = Color(0xFFF3E9D2)
    Column(
        Modifier.fillMaxSize().padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(46.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(pink))
                Text(
                    "SEDANG DIPUTAR",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.6.sp,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
            Spacer(Modifier.weight(1f))
            if (ui.options.showDate) {
                Text(
                    lockDateText(ui),
                    fontFamily = lockDateFontFamily(ui),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            // Jam dua baris kiri.
            val parts = lockClockParts(ui)
            Column(Modifier.lockLongPress(ui)) {
                Text(
                    parts.hour,
                    style = TextStyle(
                        fontFamily = lockDisplayFont(),
                        fontSize = 124.sp,
                        lineHeight = 106.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-2).sp,
                        color = Color.White,
                    ),
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        parts.minute,
                        style = TextStyle(
                            fontFamily = lockDisplayFont(),
                            fontSize = 124.sp,
                            lineHeight = 106.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-2).sp,
                            color = Color.White,
                            drawStyle = Stroke(width = 4f),
                        ),
                    )
                    if (parts.amPm != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            parts.amPm,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = pink,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // Cover kanan + piringan mengintip + judul/artis rata kanan.
            Column(horizontalAlignment = Alignment.End) {
                Box {
                    // Piringan seukuran cover, mengintip di kanan (frame POSTER).
                    Box(
                        Modifier.size(102.dp).offset(x = 40.dp, y = 2.dp)
                            .clip(CircleShape).background(Color(0xFF0D0D0F))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        listOf(0.86f, 0.70f).forEach { fraction ->
                            Box(
                                Modifier.fillMaxSize(fraction).clip(CircleShape)
                                    .border(
                                        1.dp, Color.White.copy(alpha = 0.10f),
                                        CircleShape,
                                    )
                            )
                        }
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(Color(0xFF6E2430))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(8.dp).clip(CircleShape)
                                    .background(Color(0xFF0D0D0F))
                            )
                        }
                    }
                    LockCover(ui, Modifier.size(100.dp), RoundedCornerShape(14.dp))
                }
                Spacer(Modifier.height(34.dp))
                Text(
                    ui.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
                Text(
                    ui.artist,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
            }
        }
        Spacer(Modifier.height(30.dp))
        val prev = ui.prevEntry
        if (ui.showLyrics && prev != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.width(22.dp).height(1.5.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.65f))
                )
                Text(
                    prev.text.uppercase(ui.locale),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        // Area lirik fleksibel: SELANJUTNYA tetap di tempat walau baris panjang.
        Column(Modifier.weight(1f).fillMaxWidth()) {
        val active = ui.activeEntry
        when {
            ui.showLyrics && active != null -> LockActiveLineTransition(
                entry = active,
                modifier = Modifier.fillMaxWidth(),
            ) { entry ->
                LockKaraokeLine(
                    ui = ui,
                    entry = entry,
                    fontSizeSp = 33f * ui.lyricScale,
                    lineHeightRatio = 1.14f,
                    sungColor = Color.White,
                    activeColor = pink,
                    unsungColor = Color.White,
                    underlineActiveWord = true,
                    modifier = Modifier.fillMaxWidth(0.76f),
                )
            }
            lockPlainActiveText(ui) != null -> Text(
                lockPlainActiveText(ui)!!,
                fontFamily = lockLyricsFont(),
                fontSize = (33f * ui.lyricScale).sp,
                lineHeight = (38f * ui.lyricScale).sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
        }
        }
        val next = ui.nextEntry
        if (ui.showLyrics && ui.options.showNextLyric && next != null) {
            Text(
                "SELANJUTNYA",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.8.sp,
                color = Color.White.copy(alpha = 0.55f),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                next.text,
                fontFamily = lockLyricsFont(),
                fontSize = (17f * ui.lyricScale).sp,
                lineHeight = (22f * ui.lyricScale).sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(64.dp))
        if (ui.options.showPlayer) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LockCover(ui, Modifier.size(46.dp), RoundedCornerShape(12.dp))
                Column(Modifier.width(88.dp)) {
                    Text(
                        ui.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${formatLockTime(ui.positionMs)} \u00b7 ${ui.artist}",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LockWaveform(ui, Modifier.weight(1f).height(28.dp), pink)
                LockTransportButton(
                    ui,
                    if (ui.isPlaying) R.drawable.pause else R.drawable.play,
                    if (ui.isPlaying) "Jeda" else "Putar",
                    size = 46.dp,
                    iconSize = 20.dp,
                    tint = Color(0xFF241A12),
                    circleBg = cream,
                    onClick = ui.onTogglePlayPause,
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        LockUnlockHint(
            ui,
            text = if (ui.isPreviewMode) {
                "Usap ke atas untuk tutup"
            } else {
                "Usap ke atas untuk buka kunci"
            },
        )
        Spacer(Modifier.height(22.dp))
    }
}

/** Waveform pill POSTER: batang deterministik, terisi mengikuti progress, menari saat playing. */
@Composable
private fun LockWaveform(ui: LockUiState, modifier: Modifier = Modifier, accent: Color) {
    val transition = rememberInfiniteTransition(label = "lockWaveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "lockWaveformPhase",
    )
    val bars = 26
    var dragFraction by remember { mutableFloatStateOf(ui.progress) }
    val currentUi by rememberUpdatedState(ui)
    Row(
        modifier = modifier.then(
            if (ui.interactive) {
                Modifier
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            currentUi.onScrubEnd(
                                (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            )
                        }
                    }
                    .pointerInput(Unit) {
                        // Geser waveform untuk seek, sama seperti progress bar.
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                dragFraction =
                                    (offset.x / size.width.coerceAtLeast(1))
                                        .coerceIn(0f, 1f)
                                currentUi.onScrubStart(dragFraction)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                dragFraction =
                                    (change.position.x / size.width.coerceAtLeast(1))
                                        .coerceIn(0f, 1f)
                                currentUi.onScrubChange(dragFraction)
                            },
                            onDragEnd = {
                                currentUi.onScrubEnd(dragFraction)
                            },
                            onDragCancel = {
                                currentUi.onScrubEnd(dragFraction)
                            },
                        )
                    }
            } else {
                Modifier
            }
        ),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(bars) { i ->
            val base = 0.35f + 0.65f * abs(sin(i * 1.7f))
            val dance = if (ui.isPlaying) 0.72f + 0.28f * sin(phase + i * 0.9f) else 0.8f
            val h = (30f * base * dance).coerceIn(4f, 30f)
            val filled = (i + 1).toFloat() / bars <= ui.progress
            val isEdge = filled && (i + 2).toFloat() / bars > ui.progress
            Box(
                Modifier.width(3.dp).height(h.dp).clip(CircleShape)
                    .background(
                        when {
                            isEdge -> accent
                            filled -> Color.White.copy(alpha = 0.95f)
                            else -> Color.White.copy(alpha = 0.32f)
                        }
                    )
            )
        }
    }
}

// ---------------------------------------------------------------- RAKSASA

@Composable
private fun LockStyleRaksasa(ui: LockUiState) {
    // Struktur RAKSASA (frame 63): baris atas sangat kecil
    // "21:18 • Jumat, 25 Desember", lirik aktif RAKSASA rata kiri mulai
    // dekat atas memenuhi layar (karaoke per kata: sudah dinyanyikan
    // putih, aktif pink muda, belum abu), ruang kosong besar, bawah
    // judul/artis kecil kiri + kontrol kanan (pause lingkaran gelap),
    // progress tipis DI BAWAH baris kontrol, handle.
    val pinkSoft = Color(0xFFFFB0AB)
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
    ) {
        Spacer(Modifier.height(50.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildString {
                    append(lockClockText(ui))
                    if (ui.options.showDate) {
                        append("  \u2022  ")
                        append(lockDateText(ui))
                    }
                },
                fontFamily = lockDateFontFamily(ui),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                modifier = Modifier.lockLongPress(ui),
            )
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
        val active = ui.activeEntry
        when {
            ui.showLyrics && active != null -> LockActiveLineTransition(
                entry = active,
                modifier = Modifier.fillMaxWidth(),
                crossfade = true,
            ) { entry ->
                LockKaraokeLine(
                    ui = ui,
                    entry = entry,
                    fontSizeSp = lockGiantSize(entry.text) * ui.lyricScale,
                    lineHeightRatio = 1.06f,
                    sungColor = Color.White,
                    activeColor = pinkSoft,
                    unsungColor = Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            lockPlainActiveText(ui) != null -> Text(
                lockPlainActiveText(ui)!!,
                fontFamily = lockLyricsFont(),
                fontSize = (44f * ui.lyricScale).sp,
                lineHeight = (52f * ui.lyricScale).sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
            else -> LockCover(ui, Modifier.size(190.dp), RoundedCornerShape(24.dp))
        }
        // RAKSASA hanya baris aktif raksasa; ruang kosong besar di
        // bawahnya (frame referensi), tanpa baris berikutnya.
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).lockLongPress(ui)) {
                Text(
                    ui.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(),
                )
                Text(
                    ui.artist,
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.70f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (ui.options.showPlayer) {
                LockControlsRow(
                    ui,
                    compact = true,
                    pauseCircleBg = Color.White.copy(alpha = 0.14f),
                )
            }
        }
        if (ui.options.showPlayer) {
            Spacer(Modifier.height(32.dp))
            LockProgressBar(
                ui,
                modifier = Modifier.fillMaxWidth(),
                trackColor = Color.White.copy(alpha = 0.18f),
                fillColor = Color.White.copy(alpha = 0.92f),
                barHeight = 2.5.dp,
            )
        }
        Spacer(Modifier.height(50.dp))
        LockUnlockHint(ui, text = null)
        Spacer(Modifier.height(10.dp))
    }
}

// ---------------------------------------------------------------- MINIM

@Composable
private fun LockStyleMinim(ui: LockUiState) {
    // Struktur MINIM: hitam pekat, semua rata tengah, TANPA cover/kartu —
    // tanggal kecil, jam raksasa satu baris, satu baris lirik aktif di
    // tengah layar, bawah hanya pause kecil + progress tipis.
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Tanggal+jam di sepertiga atas layar (frame MINIM: tanggal
        // sekitar 23% tinggi), bukan menempel di atas.
        Spacer(Modifier.height(175.dp))
        if (ui.options.showDate) {
            Text(
                lockDateText(ui),
                fontFamily = lockDateFontFamily(ui),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.62f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            lockClockText(ui, separator = ":"),
            style = TextStyle(
                fontFamily = lockDisplayFont(),
                fontSize = 108.sp,
                lineHeight = 116.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-3).sp,
                color = Color.White,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.lockLongPress(ui),
        )
        Spacer(Modifier.height(46.dp))
        Box(
            Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val active = ui.activeEntry
                when {
                    ui.showLyrics && active != null -> LockActiveLineTransition(
                        entry = active,
                        modifier = Modifier.fillMaxWidth(),
                    ) { entry ->
                        LockKaraokeLine(
                            ui = ui,
                            entry = entry,
                            fontSizeSp = 15f * ui.lyricScale,
                            sungColor = Color.White,
                            activeColor = Color.White,
                            unsungColor = Color.White.copy(alpha = 0.38f),
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    lockPlainActiveText(ui) != null -> Text(
                        lockPlainActiveText(ui)!!,
                        fontFamily = lockLyricsFont(),
                        fontSize = (15f * ui.lyricScale).sp,
                        lineHeight = (20f * ui.lyricScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                    )
                    // Judul hanya sebagai pengganti bila lirik memang
                    // tidak ada; bila lirik dimatikan (template Kosong)
                    // area ini kosong.
                    ui.showLyrics -> Text(
                        ui.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    else -> Spacer(Modifier.height(1.dp))
                }
                // MINIM satu baris lirik saja (frame referensi).
            }
        }
        Spacer(Modifier.weight(1f))
        if (ui.options.showPlayer) {
            LockTransportButton(
                ui,
                if (ui.isPlaying) R.drawable.pause else R.drawable.play,
                if (ui.isPlaying) "Jeda" else "Putar",
                size = 44.dp,
                iconSize = 24.dp,
                tint = Color.White,
                onClick = ui.onTogglePlayPause,
            )
            Spacer(Modifier.height(28.dp))
            LockProgressBar(
                ui,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp),
                trackColor = Color.White.copy(alpha = 0.22f),
                fillColor = Color.White.copy(alpha = 0.92f),
                barHeight = 2.5.dp,
            )
            Spacer(Modifier.height(38.dp))
        }
        LockUnlockHint(ui, text = null)
        Spacer(Modifier.height(10.dp))
    }
}

// ---------------------------------------------------------------- SINEMA

@Composable
private fun LockStyleSinema(ui: LockUiState) {
    // Struktur SINEMA: band hitam atas (jam+tanggal kecil), cover
    // full-bleed memenuhi lebar di tengah dengan judul/artis menempel di
    // gradien bawah cover, lalu satu baris lirik + progress + kontrol di
    // band hitam bawah. Tidak ada kartu, tidak ada daftar lirik.
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(36.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            Column(
                Modifier.align(Alignment.Center).lockLongPress(ui),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    lockClockText(ui, separator = "."),
                    fontFamily = lockDisplayFont(),
                    fontSize = 42.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.Light,
                    color = Color.White,
                )
                if (ui.options.showDate) {
                    Text(
                        lockDateText(ui),
                        fontFamily = lockDateFontFamily(ui),
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        // Cover full-bleed: lebar penuh, tinggi mengisi ruang tengah.
        // Gerak latar, redupkan latar, dan nuansa warna Sesuaikan
        // diterapkan ke cover ini (latar SINEMA adalah cover-nya).
        val coverMotionScale = rememberLockBgMotionScale(ui)
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RectangleShape)
                .background(Color(0xFF151517))
                .lockLongPress(ui),
            contentAlignment = Alignment.Center,
        ) {
            if (!ui.coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ui.coverUrl,
                    contentDescription = ui.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = coverMotionScale
                        scaleY = coverMotionScale
                    },
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(72.dp),
                )
            }
            if (ui.options.bgTint != 0) {
                Box(
                    Modifier.fillMaxSize()
                        .background(lockTintBase(ui).copy(alpha = 0.30f))
                )
            }
            val coverDim = ui.options.bgDim.coerceIn(0f, 1f) * 0.55f
            if (coverDim > 0.01f) {
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = coverDim))
                )
            }
            // Gradien + judul/artis di atas cover bawah.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                        )
                    )
                    .padding(start = 22.dp, end = 22.dp, top = 90.dp, bottom = 6.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        ui.title,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        ui.artist,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    val active = ui.activeEntry
                    when {
                        ui.showLyrics && active != null -> LockActiveLineTransition(
                            entry = active,
                            modifier = Modifier.fillMaxWidth(),
                        ) { entry ->
                            LockKaraokeLine(
                                ui = ui,
                                entry = entry,
                                fontSizeSp = 17f * ui.lyricScale,
                                sungColor = Color.White,
                                activeColor = Color.White,
                                unsungColor = Color.White.copy(alpha = 0.40f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        lockPlainActiveText(ui) != null -> Text(
                            lockPlainActiveText(ui)!!,
                            fontFamily = lockLyricsFont(),
                            fontSize = (15f * ui.lyricScale).sp,
                            lineHeight = (20f * ui.lyricScale).sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                        )
                    }
                    // SINEMA satu baris lirik saja (frame referensi).
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(6.dp))
            if (ui.options.showPlayer) {
                LockProgressWithTimes(ui, Modifier.fillMaxWidth(), thin = true)
                LockControlsRow(ui, Modifier.fillMaxWidth(), compact = true)
            }
            Spacer(Modifier.height(8.dp))
            LockUnlockHint(
                ui,
                text = if (ui.isPreviewMode) {
                    "Usap ke atas untuk tutup"
                } else {
                    "Usap ke atas untuk buka kunci"
                },
            )
            Spacer(Modifier.height(55.dp))
        }
    }
}

// ---------------------------------------------------------------- PIRINGAN

@Composable
private fun LockStylePiringan(ui: LockUiState) {
    // Struktur PIRINGAN: tanggal+jam atas tengah, vinyl hitam besar
    // BERPUTAR (cover lingkaran di tengah) + lengan jarum miring dari
    // kanan atas, baris aktif bold tengah + berikut kecil, judul/artis,
    // progress, kontrol. Satu-satunya gaya dengan elemen berputar.
    Column(
        Modifier.fillMaxSize().padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(50.dp))
        if (ui.options.showDate) {
            Text(
                lockDateText(ui),
                fontFamily = lockDateFontFamily(ui),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.80f),
                textAlign = TextAlign.Center,
            )
        }
        Text(
            lockClockText(ui, separator = lockDotSeparator(ui)),
            style = TextStyle(
                fontFamily = lockDisplayFont(),
                fontSize = 47.sp,
                lineHeight = 52.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1).sp,
                color = Color.White,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.lockLongPress(ui),
        )
        // Pusat vinyl sekitar 39% tinggi layar (frame PIRINGAN).
        Spacer(Modifier.height(57.dp))
        LockVinyl(ui, Modifier.size(280.dp))
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val active = ui.activeEntry
                when {
                    ui.showLyrics && active != null -> LockActiveLineTransition(
                        entry = active,
                        modifier = Modifier.fillMaxWidth(),
                    ) { entry ->
                        LockKaraokeLine(
                            ui = ui,
                            entry = entry,
                            fontSizeSp = 20f * ui.lyricScale,
                            sungColor = Color.White,
                            activeColor = Color.White,
                            unsungColor = Color.White.copy(alpha = 0.42f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    lockPlainActiveText(ui) != null -> Text(
                        lockPlainActiveText(ui)!!,
                        fontFamily = lockLyricsFont(),
                        fontSize = (17f * ui.lyricScale).sp,
                        lineHeight = (23f * ui.lyricScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
                val next = ui.nextEntry
                if (ui.showLyrics && ui.options.showNextLyric && next != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        next.text,
                        fontFamily = lockLyricsFont(),
                        fontSize = (13f * ui.lyricScale).sp,
                        lineHeight = (16f * ui.lyricScale).sp,
                        color = Color.White.copy(alpha = 0.48f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Text(
            ui.title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            ui.artist,
            fontSize = 11.5.sp,
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (ui.options.showPlayer) {
            Spacer(Modifier.height(12.dp))
            LockProgressBar(
                ui,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 50.dp),
                trackColor = Color.White.copy(alpha = 0.20f),
                fillColor = Color.White.copy(alpha = 0.92f),
                barHeight = 2.5.dp,
            )
            Spacer(Modifier.height(22.dp))
            LockControlsRow(ui, Modifier.fillMaxWidth(), compact = true)
        }
        Spacer(Modifier.height(10.dp))
        LockUnlockHint(ui, text = null)
        Spacer(Modifier.height(10.dp))
    }
}

/** Vinyl hitam berputar + cover lingkaran tengah + lengan jarum miring kanan. */
@Composable
private fun LockVinyl(ui: LockUiState, modifier: Modifier = Modifier) {
    val spinning = when (ui.options.vinylSpin) {
        1 -> true
        2 -> false
        else -> ui.isPlaying
    }
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) {
            while (isActive) {
                rotation.animateTo(
                    rotation.value + 360f,
                    animationSpec = tween(durationMillis = 6000, easing = LinearEasing),
                )
                rotation.snapTo(rotation.value % 360f)
            }
        }
    }
    // Lengan jarum: ujung jarum menempel alur kanan saat berputar,
    // terangkat menjauh saat berhenti (frame PIRINGAN: batang panjang
    // miring sekitar 13 derajat dari poros kanan atas).
    val armAngle by animateFloatAsState(
        targetValue = if (spinning) 13f else 4f,
        animationSpec = tween(durationMillis = 700),
        label = "lockTonearmAngle",
    )
    Box(modifier.lockLongPress(ui), contentAlignment = Alignment.Center) {
        // Piringan + alur + label cover, berputar sebagai satu kesatuan.
        Box(
            Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation.value }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFF26262A),
                            Color(0xFF101012),
                            Color(0xFF1B1B1F),
                            Color(0xFF0A0A0C),
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Alur piringan rapat (lingkaran konsentris, frame PIRINGAN).
            listOf(0.96f, 0.92f, 0.88f, 0.84f, 0.80f, 0.76f, 0.72f, 0.68f, 0.64f)
                .forEach { fraction ->
                    Box(
                        Modifier.fillMaxSize(fraction).clip(CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.06f), CircleShape)
                    )
                }
            // Cover lingkaran tengah (label piringan, sekitar 56% diameter).
            Box(
                Modifier.fillMaxSize(0.60f).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(2.dp, Color(0xFF0A0A0C), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (!ui.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ui.coverUrl,
                        contentDescription = ui.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.music_note),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(34.dp),
                    )
                }
                // Lubang tengah spindle.
                Box(
                    Modifier.size(11.dp).clip(CircleShape).background(Color(0xFF0A0A0C))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                )
            }
        }
        if (ui.options.tonearm) {
            // Poros lengan di kanan atas di luar piringan, batang panjang
            // miring turun sampai alur kanan bawah piringan.
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 25.dp, y = (-65).dp)
                    .size(34.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                // Batang + ujung jarum berputar sebagai satu kesatuan
                // mengelilingi poros.
                Box(
                    Modifier.offset(y = 8.dp).width(9.dp).height(235.dp)
                        .graphicsLayer {
                            rotationZ = armAngle
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                ) {
                    Box(
                        Modifier.align(Alignment.TopCenter)
                            .width(3.dp).fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFD8D8DE), Color(0xFF8E8E96))
                                )
                            )
                    )
                    Box(
                        Modifier.align(Alignment.BottomCenter)
                            .size(7.dp).clip(CircleShape)
                            .background(Color(0xFFD8D8DE).copy(alpha = 0.9f))
                    )
                }
                Box(
                    Modifier.size(22.dp).clip(CircleShape)
                        .background(Color(0xFF1A0E10))
                        .border(2.dp, Color(0xFFB3232A), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(7.dp).clip(CircleShape)
                            .background(Color(0xFFD8D8DE))
                    )
                }
            }
        }
    }
}
