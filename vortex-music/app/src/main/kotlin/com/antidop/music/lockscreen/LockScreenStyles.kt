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
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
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
import kotlin.math.cos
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
    val clockSize: Int = 1, // 0 kecil, 1 sedang, 2 besar
    val coverSize: Int = 1, // 0 kecil, 1 sedang, 2 besar (cover/vinyl)
    val contentOffsetX: Int = 0, // geser penempatan konten, dp desain (-24..24)
    val contentOffsetY: Int = 0, // geser penempatan konten, dp desain (-36..36)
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

    val clockScale: Float
        get() = when (options.clockSize) {
            0 -> 0.85f
            2 -> 1.14f
            else -> 1f
        }

    val coverScale: Float
        get() = when (options.coverSize) {
            0 -> 0.85f
            2 -> 1.12f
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
        // Penempatan custom Sesuaikan: seluruh konten gaya digeser,
        // latar tetap diam. Berlaku sama di pratinjau carousel karena
        // composable yang sama yang digambar.
        Box(
            Modifier.fillMaxSize().offset(
                x = styledUi.options.contentOffsetX.coerceIn(-24, 24).dp,
                y = styledUi.options.contentOffsetY.coerceIn(-36, 36).dp,
            )
        ) {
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

/**
 * Font lirik + watermark per gaya layar kunci. Tiap gaya punya karakter
 * sendiri (permintaan user), memakai font yang sudah ada di app:
 * KLASIK bersih (Plus Jakarta Sans), POSTER tegas-condensed (Anton),
 * RAKSASA geometris sangat tebal (Outfit), MINIM tipis-elegan (Manrope),
 * SINEMA sinematik (Serif), PIRINGAN retro tulisan tangan (Patrick Hand).
 */
private val lockPosterFont: FontFamily = FontFamily(Font(R.font.anton))

private fun lockStyleLyricFont(style: Int): FontFamily = when (style) {
    1 -> lockPosterFont
    2 -> com.antidop.music.ui.theme.Outfit
    3 -> com.antidop.music.ui.theme.Manrope
    4 -> FontFamily.Serif
    5 -> com.antidop.music.ui.theme.SoftLyricFont
    else -> com.antidop.music.ui.theme.SoftSansFont
}

@Composable
private fun lockLyricsFont(ui: LockUiState): FontFamily = lockStyleLyricFont(ui.style)

/** Watermark kecil "Antidop Music", font + bobot mengikuti gaya aktif. */
@Composable
private fun LockWatermark(
    ui: LockUiState,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    fontSizeSp: Float = 10f,
    textAlign: TextAlign = TextAlign.Center,
) {
    Text(
        text = "Antidop Music",
        modifier = modifier,
        style = TextStyle(
            fontFamily = lockStyleLyricFont(ui.style),
            fontSize = fontSizeSp.sp,
            fontWeight = when (ui.style) {
                3 -> FontWeight.Light // MINIM tipis-elegan
                4 -> FontWeight.Medium // SINEMA serif
                5 -> FontWeight.Normal // PIRINGAN tulisan tangan
                else -> FontWeight.Bold
            },
            fontStyle = if (ui.style == 4) FontStyle.Italic else FontStyle.Normal,
            letterSpacing = when (ui.style) {
                1 -> 1.6.sp // POSTER kapital renggang
                3 -> 2.2.sp // MINIM renggang elegan
                5 -> 0.4.sp
                else -> 0.8.sp
            },
            color = color.copy(alpha = 0.52f),
            textAlign = textAlign,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Ukuran font lirik yang muat di ruang ter-reserve: font mengecil sampai
 * hasil wrap kata (simulasi greedy) tidak melebihi [maxLines] baris,
 * tinggi totalnya tidak melebihi [maxHeightDp], dan kata terpanjang
 * tidak terpotong. Ini akar fix lirik panjang yang dulu nyelup/ke-clip
 * menimpa elemen di bawahnya (terutama POSTER).
 */
private fun lockFittedLyricSize(
    text: String,
    baseSp: Float,
    widthDp: Float,
    maxLines: Int,
    lineHeightRatio: Float,
    maxHeightDp: Float,
    charWidthFactor: Float = 0.52f,
    minSp: Float = 12f,
): Float {
    if (text.isBlank()) return baseSp
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return baseSp
    var size = baseSp
    while (size > minSp) {
        val charWidth = size * charWidthFactor
        val charsPerLine = (widthDp / charWidth).toInt().coerceAtLeast(1)
        var lines = 1
        var used = 0
        var longestFits = true
        for (word in words) {
            if (word.length > charsPerLine) longestFits = false
            val needed = if (used == 0) word.length else used + 1 + word.length
            if (needed <= charsPerLine) {
                used = needed
            } else {
                lines++
                used = word.length
            }
        }
        if (longestFits && lines <= maxLines &&
            lines * size * lineHeightRatio <= maxHeightDp
        ) {
            return size
        }
        size -= 1f
    }
    return minSp
}

/**
 * Sudut putaran vinyl bersama untuk semua gaya/pratinjau. Murni fungsi
 * posisi playback (jam yang sama dengan lirik), BUKAN Animatable per
 * composable: dulu PIRINGAN memutar dengan Animatable sendiri yang
 * restart/beda fase tiap ganti gaya atau kartu carousel, dan piringan
 * kecil POSTER malah diam sama sekali, jadi keduanya tidak sinkron.
 * Sekarang POSTER, PIRINGAN, dan pratinjau carousel membaca sudut yang
 * sama pada saat yang sama; pause membekukannya, seek langsung ke sudut
 * yang benar. Satu putaran = 6 detik posisi lagu. Opsi "nyala" (1)
 * tetap berputar saat pause memakai jam dinding sebagai tambahan
 * bersama, jadi semua elemen tetap sefase.
 */
@Composable
private fun rememberLockVinylAngle(ui: LockUiState): Float {
    val spinning = when (ui.options.vinylSpin) {
        1 -> true
        2 -> false
        else -> ui.isPlaying
    }
    val providerState = rememberUpdatedState(ui.positionProvider)
    val modeState = rememberUpdatedState(ui.options.vinylSpin)
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spinning) {
        while (isActive) {
            val positionMs = providerState.value().coerceAtLeast(0L)
            val effectiveMs = if (modeState.value == 1) {
                positionMs + System.currentTimeMillis()
            } else {
                positionMs
            }
            angle = ((effectiveMs % 6000L).toFloat() / 6000f) * 360f
            delay(if (spinning) 32L else 250L)
        }
    }
    return angle
}

private fun lockVinylSpinning(ui: LockUiState): Boolean = when (ui.options.vinylSpin) {
    1 -> true
    2 -> false
    else -> ui.isPlaying
}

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
        // Tanpa garis/pill putih buatan app: dulu bertumpuk dobel
        // dengan gesture bar sistem di bawahnya (keluhan user).
        // Teks hint + area ketuk untuk buka kunci tetap ada.
        if (text != null) {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = color.copy(alpha = 0.80f),
                textAlign = TextAlign.Center,
            )
        }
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
    maxLines: Int = Int.MAX_VALUE,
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
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = lockLyricsFont(ui),
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * lineHeightRatio).sp,
            fontWeight = fontWeight,
            letterSpacing = when (ui.style) {
                1 -> 0.4.sp // Anton POSTER
                3 -> 0.3.sp // Manrope MINIM
                else -> 0.sp
            },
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
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f),
                    ))
                    .togetherWith(fadeOut(tween(260, easing = ease)))
                    // clip = true + clipToBounds di bawah: baris baru yang
                    // lebih tinggi dari baris lama tidak lagi digambar
                    // meluber menimpa elemen di bawah area lirik (ghost/
                    // overlap POSTER) selama ukuran beranimasi.
                    .using(androidx.compose.animation.SizeTransform(clip = true))
            } else (fadeIn(tween(420, delayMillis = 60, easing = ease)) +
                slideInVertically(tween(480, easing = ease)) { it / 4 } +
                androidx.compose.animation.scaleIn(tween(480, easing = ease), initialScale = 0.96f))
                .togetherWith(
                    fadeOut(tween(240, easing = ease)) +
                        androidx.compose.animation.slideOutVertically(tween(420, easing = ease)) { -it / 5 }
                )
                .using(androidx.compose.animation.SizeTransform(clip = true))
        },
        label = "lockActiveLine",
        modifier = modifier.clipToBounds(),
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
                            fontFamily = lockLyricsFont(ui),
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
                fontSize = (68f * ui.clockScale).sp,
                lineHeight = (74f * ui.clockScale).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.5).sp,
                color = Color.White,
                shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 3f), 10f),
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.lockLongPress(ui),
        )
        // Watermark KLASIK: di bawah jam, sebelum daftar lirik.
        LockWatermark(ui, fontSizeSp = 10f)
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
                            fontFamily = lockLyricsFont(ui),
                            fontSize = (24f * ui.lyricScale).sp,
                            lineHeight = (31f * ui.lyricScale).sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.80f),
                        )
                    }
                }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LockCover(ui, Modifier.size((210f * ui.coverScale).dp), RoundedCornerShape(26.dp))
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
        Spacer(Modifier.height(30.dp))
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
    Box(Modifier.fillMaxSize()) {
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
                        fontSize = (124f * ui.clockScale).sp,
                        lineHeight = (106f * ui.clockScale).sp,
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
                            fontSize = (124f * ui.clockScale).sp,
                            lineHeight = (106f * ui.clockScale).sp,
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
                    // Piringan seukuran cover, mengintip di kanan (frame
                    // POSTER). Berputar dengan sudut bersama berbasis
                    // posisi playback — sama persis dengan vinyl
                    // PIRINGAN dan pratinjau carousel (dulu diam, jadi
                    // terasa tidak sinkron dengan pemutaran).
                    val posterVinylAngle = rememberLockVinylAngle(ui)
                    Box(
                        Modifier.size((102f * ui.coverScale).dp).offset(x = (40f * ui.coverScale).dp, y = 2.dp)
                            .graphicsLayer { rotationZ = posterVinylAngle }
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
                        // Penanda putaran: alur konsentris + label polos
                        // itu simetris, jadi tanpa titik ini putarannya
                        // tidak terlihat sama sekali.
                        Box(
                            Modifier.align(Alignment.TopCenter)
                                .padding(top = 7.dp)
                                .size(6.dp).clip(CircleShape)
                                .background(cream.copy(alpha = 0.9f))
                        )
                        Box(
                            Modifier.align(Alignment.Center)
                                .offset(y = (-13).dp)
                                .size(4.dp).clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.75f))
                        )
                    }
                    LockCover(ui, Modifier.size((100f * ui.coverScale).dp), RoundedCornerShape(14.dp))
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
        Spacer(Modifier.height(18.dp))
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
                    fontFamily = lockLyricsFont(ui),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        // Area lirik ter-reserve tetap (3 baris) di dalam ruang fleksibel:
        // font mengecil mengikuti panjang baris (Anton sempit, faktor
        // lebar karakter 0,46) dan transisinya ter-clip, jadi lirik
        // panjang tidak lagi nyelup menimpa "SELANJUTNYA" dan posisi
        // elemen di bawahnya tidak bergeser antar baris.
        Column(Modifier.weight(1f).fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth().height(126.dp).clipToBounds(),
                contentAlignment = Alignment.TopStart,
            ) {
                val active = ui.activeEntry
                when {
                    ui.showLyrics && active != null -> LockActiveLineTransition(
                        entry = active,
                        modifier = Modifier.fillMaxWidth(),
                    ) { entry ->
                        LockKaraokeLine(
                            ui = ui,
                            entry = entry,
                            fontSizeSp = lockFittedLyricSize(
                                text = entry.text,
                                baseSp = 34f * ui.lyricScale,
                                widthDp = 316f * 0.94f,
                                maxLines = 3,
                                lineHeightRatio = 1.14f,
                                maxHeightDp = 124f,
                                charWidthFactor = 0.46f,
                                minSp = 17f,
                            ),
                            lineHeightRatio = 1.14f,
                            maxLines = 3,
                            sungColor = Color.White,
                            activeColor = pink,
                            unsungColor = Color.White,
                            underlineActiveWord = true,
                            modifier = Modifier.fillMaxWidth(0.94f),
                        )
                    }
                    lockPlainActiveText(ui) != null -> {
                        val plain = lockPlainActiveText(ui)!!
                        val plainSize = lockFittedLyricSize(
                            text = plain,
                            baseSp = 34f * ui.lyricScale,
                            widthDp = 316f * 0.94f,
                            maxLines = 3,
                            lineHeightRatio = 1.14f,
                            maxHeightDp = 124f,
                            charWidthFactor = 0.46f,
                            minSp = 17f,
                        )
                        Text(
                            plain,
                            fontFamily = lockLyricsFont(ui),
                            fontSize = plainSize.sp,
                            lineHeight = (plainSize * 1.14f).sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(0.94f),
                        )
                    }
                }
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
                fontFamily = lockLyricsFont(ui),
                fontSize = (17f * ui.lyricScale).sp,
                lineHeight = (22f * ui.lyricScale).sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(20.dp))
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
        Spacer(Modifier.height(22.dp))
    }
    // Watermark POSTER: vertikal di tepi kanan, sejajar area lirik,
    // seperti kredit poster — bukan di bawah pill pemutar.
    Box(Modifier.fillMaxSize()) {
        LockWatermark(
            ui,
            modifier = Modifier.align(Alignment.CenterEnd)
                .offset(x = 40.dp, y = 40.dp)
                .graphicsLayer { rotationZ = 90f },
            fontSizeSp = 10f,
        )
    }
    }
}

/** Waveform pill POSTER: batang deterministik, terisi mengikuti progress, menari saat playing. */
@Composable
private fun LockWaveform(ui: LockUiState, modifier: Modifier = Modifier, accent: Color) {
    // Fase tarian dari posisi playback, bukan infinite transition per
    // composable: pratinjau carousel dan layar utama sefase, pause
    // membekukannya, seek tidak me-restart polanya. Di-tick halus dari
    // jam posisi yang sama dengan lirik/vinyl.
    var phase by remember { mutableFloatStateOf(0f) }
    val waveformProvider = rememberUpdatedState(ui.positionProvider)
    LaunchedEffect(ui.isPlaying) {
        while (isActive) {
            val posMs = waveformProvider.value().coerceAtLeast(0L)
            phase = ((posMs % 1400L).toFloat() / 1400f) *
                (Math.PI * 2).toFloat()
            delay(if (ui.isPlaying) 32L else 250L)
        }
    }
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
    // Struktur RAKSASA: jam BESAR rata tengah di atas (dulu cuma teks
    // 11,5sp — user minta dibesarkan), tanggal kecil di bawahnya, lirik
    // aktif RAKSASA rata TENGAH (dulu rata kiri — user minta
    // ditengahkan) di area ter-reserve fleksibel, bawah judul/artis
    // kecil kiri + kontrol kanan (pause lingkaran gelap), progress
    // tipis DI BAWAH baris kontrol, handle.
    val pinkSoft = Color(0xFFFFB0AB)
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(44.dp))
        Text(
            lockClockText(ui, separator = lockDotSeparator(ui)),
            style = TextStyle(
                fontFamily = lockDisplayFont(),
                fontSize = (58f * ui.clockScale).sp,
                lineHeight = (62f * ui.clockScale).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.5).sp,
                color = Color.White,
                shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 3f), 10f),
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.lockLongPress(ui),
        )
        if (ui.options.showDate) {
            Text(
                lockDateText(ui),
                fontFamily = lockDateFontFamily(ui),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(8.dp))
        // Watermark RAKSASA: di bawah tanggal, di atas lirik raksasa.
        LockWatermark(ui, fontSizeSp = 10f)
        Spacer(Modifier.height(10.dp))
        // Area lirik ter-reserve: mengisi ruang antara jam dan kontrol,
        // lirik di tengahnya; font raksasa mengecil untuk baris panjang
        // agar tidak meluber ke jam/kontrol.
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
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
                        fontSizeSp = lockFittedLyricSize(
                            text = entry.text,
                            baseSp = lockGiantSize(entry.text) * ui.lyricScale,
                            widthDp = 324f,
                            maxLines = 6,
                            lineHeightRatio = 1.06f,
                            maxHeightDp = 430f,
                            charWidthFactor = 0.54f,
                            minSp = 30f,
                        ),
                        lineHeightRatio = 1.06f,
                        maxLines = 6,
                        sungColor = Color.White,
                        activeColor = pinkSoft,
                        unsungColor = Color.White.copy(alpha = 0.42f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                lockPlainActiveText(ui) != null -> {
                    val plain = lockPlainActiveText(ui)!!
                    val plainSize = lockFittedLyricSize(
                        text = plain,
                        baseSp = 48f * ui.lyricScale,
                        widthDp = 324f,
                        maxLines = 6,
                        lineHeightRatio = 1.1f,
                        maxHeightDp = 430f,
                        charWidthFactor = 0.54f,
                        minSp = 26f,
                    )
                    Text(
                        plain,
                        fontFamily = lockLyricsFont(ui),
                        fontSize = plainSize.sp,
                        lineHeight = (plainSize * 1.1f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> LockCover(ui, Modifier.size((190f * ui.coverScale).dp), RoundedCornerShape(24.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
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
            Spacer(Modifier.height(24.dp))
            LockProgressBar(
                ui,
                modifier = Modifier.fillMaxWidth(),
                trackColor = Color.White.copy(alpha = 0.18f),
                fillColor = Color.White.copy(alpha = 0.92f),
                barHeight = 2.5.dp,
            )
        }
        Spacer(Modifier.height(10.dp))
        LockUnlockHint(ui, text = null)
        Spacer(Modifier.height(10.dp))
    }
}

// ---------------------------------------------------------------- MINIM

@Composable
private fun LockStyleMinim(ui: LockUiState) {
    // Struktur MINIM: hitam pekat, semua rata tengah — tanggal kecil,
    // jam raksasa satu baris, satu baris lirik aktif di tengah layar,
    // dan sekarang pill pemutar di bawah (cover kecil + judul/artis +
    // prev/play/next + progress tipis di dalam pill). Dulu di bawah
    // hanya ada ikon pause telanjang + progress, user bertanya kenapa
    // gaya ini tidak punya pill seperti gaya lain.
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Tanggal+jam di sepertiga atas layar (frame MINIM: tanggal
        // sekitar 23% tinggi), bukan menempel di atas. Sedikit lebih
        // ringkas dari dulu agar pill pemutar muat tanpa menggeser jam.
        Spacer(Modifier.height(128.dp))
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
        // Watermark MINIM: di bawah tanggal, di atas jam raksasa.
        LockWatermark(ui, fontSizeSp = 10f)
        Spacer(Modifier.height(4.dp))
        Text(
            lockClockText(ui, separator = ":"),
            style = TextStyle(
                fontFamily = lockDisplayFont(),
                fontSize = (104f * ui.clockScale).sp,
                lineHeight = (112f * ui.clockScale).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-3).sp,
                color = Color.White,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.lockLongPress(ui),
        )
        Spacer(Modifier.height(34.dp))
        // Area lirik ter-reserve (maks 3 baris kecil): baris panjang
        // mengecil font-nya, tidak mendorong pill ke bawah layar.
        Box(
            Modifier.fillMaxWidth().height(68.dp).clipToBounds(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val active = ui.activeEntry
            when {
                ui.showLyrics && active != null -> LockActiveLineTransition(
                    entry = active,
                    modifier = Modifier.fillMaxWidth(),
                ) { entry ->
                    LockKaraokeLine(
                        ui = ui,
                        entry = entry,
                        fontSizeSp = lockFittedLyricSize(
                            text = entry.text,
                            baseSp = 16f * ui.lyricScale,
                            widthDp = 308f,
                            maxLines = 3,
                            lineHeightRatio = 1.3f,
                            maxHeightDp = 66f,
                            charWidthFactor = 0.50f,
                            minSp = 11f,
                        ),
                        lineHeightRatio = 1.3f,
                        maxLines = 3,
                        sungColor = Color.White,
                        activeColor = Color.White,
                        unsungColor = Color.White.copy(alpha = 0.38f),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                lockPlainActiveText(ui) != null -> {
                    val plain = lockPlainActiveText(ui)!!
                    val plainSize = lockFittedLyricSize(
                        text = plain,
                        baseSp = 16f * ui.lyricScale,
                        widthDp = 308f,
                        maxLines = 3,
                        lineHeightRatio = 1.3f,
                        maxHeightDp = 66f,
                        charWidthFactor = 0.50f,
                        minSp = 11f,
                    )
                    Text(
                        plain,
                        fontFamily = lockLyricsFont(ui),
                        fontSize = plainSize.sp,
                        lineHeight = (plainSize * 1.3f).sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
        }
        Spacer(Modifier.weight(1f))
        if (ui.options.showPlayer) {
            // Pill pemutar MINIM: kaca gelap tipis di atas hitam pekat,
            // kontrol yang sama persis dengan gaya lain (prev/play/next
            // + progress bisa di-scrub), tetap mati sentuhannya di
            // pratinjau carousel karena semua tombol menghormati
            // ui.interactive.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(
                        1.dp,
                        Color.White.copy(alpha = 0.16f),
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LockCover(ui, Modifier.size((42f * ui.coverScale).dp), RoundedCornerShape(12.dp))
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            ui.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee(),
                        )
                        Text(
                            "${formatLockTime(ui.positionMs)} \u00b7 ${ui.artist}",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.66f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LockTransportButton(
                        ui, R.drawable.skip_previous, "Sebelumnya",
                        size = 38.dp, iconSize = 22.dp,
                        tint = Color.White.copy(alpha = 0.88f),
                        onClick = ui.onPrevious,
                    )
                    LockTransportButton(
                        ui,
                        if (ui.isPlaying) R.drawable.pause else R.drawable.play,
                        if (ui.isPlaying) "Jeda" else "Putar",
                        size = 46.dp, iconSize = 24.dp,
                        tint = Color.Black,
                        circleBg = Color.White,
                        onClick = ui.onTogglePlayPause,
                    )
                    LockTransportButton(
                        ui, R.drawable.skip_next, "Berikutnya",
                        size = 38.dp, iconSize = 22.dp,
                        tint = Color.White.copy(alpha = 0.88f),
                        onClick = ui.onNext,
                    )
                }
                LockProgressBar(
                    ui,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    trackColor = Color.White.copy(alpha = 0.20f),
                    fillColor = Color.White.copy(alpha = 0.92f),
                    barHeight = 2.5.dp,
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        LockUnlockHint(ui, text = null)
        Spacer(Modifier.height(14.dp))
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
            // Watermark serif miring di pojok band hitam atas, seperti
            // kredit film; tidak menabrak jam di tengah.
            LockWatermark(
                ui,
                modifier = Modifier.align(Alignment.TopEnd),
                fontSizeSp = 11f,
                textAlign = TextAlign.End,
            )
            Column(
                Modifier.align(Alignment.Center).lockLongPress(ui),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    lockClockText(ui, separator = "."),
                    fontFamily = lockDisplayFont(),
                    fontSize = (42f * ui.clockScale).sp,
                    lineHeight = (46f * ui.clockScale).sp,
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
                // Ukuran cover custom: bingkai cover menyempit/melebar
                // nyata (kecil = margin lebar, besar = full-bleed).
                .padding(
                    horizontal = when (ui.options.coverSize) {
                        0 -> 36.dp
                        2 -> 0.dp
                        else -> 16.dp
                    }
                )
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
                    Spacer(Modifier.height(12.dp))
                    // Area lirik ter-reserve 2 baris di gradien bawah
                    // cover: baris panjang mengecil, tidak mendorong
                    // judul/artis naik menutupi cover atau ke-clip
                    // band hitam bawah.
                    Box(
                        Modifier.fillMaxWidth().height(52.dp).clipToBounds(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        val active = ui.activeEntry
                        when {
                            ui.showLyrics && active != null -> LockActiveLineTransition(
                                entry = active,
                                modifier = Modifier.fillMaxWidth(),
                            ) { entry ->
                                LockKaraokeLine(
                                    ui = ui,
                                    entry = entry,
                                    fontSizeSp = lockFittedLyricSize(
                                        text = entry.text,
                                        baseSp = 18f * ui.lyricScale,
                                        widthDp = 316f,
                                        maxLines = 2,
                                        lineHeightRatio = 1.25f,
                                        maxHeightDp = 50f,
                                        charWidthFactor = 0.50f,
                                        minSp = 12f,
                                    ),
                                    lineHeightRatio = 1.25f,
                                    maxLines = 2,
                                    sungColor = Color.White,
                                    activeColor = Color.White,
                                    unsungColor = Color.White.copy(alpha = 0.40f),
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            lockPlainActiveText(ui) != null -> {
                                val plain = lockPlainActiveText(ui)!!
                                val plainSize = lockFittedLyricSize(
                                    text = plain,
                                    baseSp = 16f * ui.lyricScale,
                                    widthDp = 316f,
                                    maxLines = 2,
                                    lineHeightRatio = 1.25f,
                                    maxHeightDp = 50f,
                                    charWidthFactor = 0.50f,
                                    minSp = 12f,
                                )
                                Text(
                                    plain,
                                    fontFamily = lockLyricsFont(ui),
                                    fontSize = plainSize.sp,
                                    lineHeight = (plainSize * 1.25f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.92f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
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
            Spacer(Modifier.height(42.dp))
        }
    }
}

// ---------------------------------------------------------------- PIRINGAN

@Composable
private fun LockStylePiringan(ui: LockUiState) {
    // Struktur PIRINGAN: tanggal+jam atas tengah, vinyl hitam besar
    // BERPUTAR (cover lingkaran di tengah, sudut bersama berbasis
    // posisi — sinkron dengan piringan kecil POSTER dan pratinjau
    // carousel) + lengan jarum miring dari kanan atas, baris aktif
    // bold tengah + berikut kecil, judul/artis, progress, kontrol.
    Column(
        Modifier.fillMaxSize().padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(46.dp))
        // Watermark PIRINGAN: di samping tanggal (kiri), sejajar baris
        // tanggal — bukan di bawah kontrol. Kolom kanan penyeimbang
        // selebar watermark agar tanggal tetap di tengah.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LockWatermark(
                ui,
                modifier = Modifier.width(96.dp),
                fontSizeSp = 12f,
                textAlign = TextAlign.Start,
            )
            if (ui.options.showDate) {
                Text(
                    lockDateText(ui),
                    fontFamily = lockDateFontFamily(ui),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.80f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.width(96.dp))
        }
        Text(
            lockClockText(ui, separator = lockDotSeparator(ui)),
            style = TextStyle(
                fontFamily = lockDisplayFont(),
                fontSize = (47f * ui.clockScale).sp,
                lineHeight = (52f * ui.clockScale).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1).sp,
                color = Color.White,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.lockLongPress(ui),
        )
        // Vinyl sedikit lebih ringkas dari frame awal agar area lirik
        // punya ruang ter-reserve yang cukup untuk baris panjang.
        Spacer(Modifier.height(34.dp))
        LockVinyl(ui, Modifier.size((262f * ui.coverScale).dp))
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Baris aktif ter-reserve maks 3 baris, font mengecil
                // untuk baris panjang (Patrick Hand agak lebar).
                Box(
                    Modifier.fillMaxWidth().height(80.dp).clipToBounds(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val active = ui.activeEntry
                    when {
                        ui.showLyrics && active != null -> LockActiveLineTransition(
                            entry = active,
                            modifier = Modifier.fillMaxWidth(),
                        ) { entry ->
                            LockKaraokeLine(
                                ui = ui,
                                entry = entry,
                                fontSizeSp = lockFittedLyricSize(
                                    text = entry.text,
                                    baseSp = 21f * ui.lyricScale,
                                    widthDp = 316f,
                                    maxLines = 3,
                                    lineHeightRatio = 1.22f,
                                    maxHeightDp = 78f,
                                    charWidthFactor = 0.50f,
                                    minSp = 13f,
                                ),
                                lineHeightRatio = 1.22f,
                                maxLines = 3,
                                sungColor = Color.White,
                                activeColor = Color.White,
                                unsungColor = Color.White.copy(alpha = 0.42f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        lockPlainActiveText(ui) != null -> {
                            val plain = lockPlainActiveText(ui)!!
                            val plainSize = lockFittedLyricSize(
                                text = plain,
                                baseSp = 18f * ui.lyricScale,
                                widthDp = 316f,
                                maxLines = 3,
                                lineHeightRatio = 1.22f,
                                maxHeightDp = 78f,
                                charWidthFactor = 0.50f,
                                minSp = 13f,
                            )
                            Text(
                                plain,
                                fontFamily = lockLyricsFont(ui),
                                fontSize = plainSize.sp,
                                lineHeight = (plainSize * 1.22f).sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                val next = ui.nextEntry
                if (ui.showLyrics && ui.options.showNextLyric && next != null) {
                    Spacer(Modifier.height(6.dp))
                    val nextSize = lockFittedLyricSize(
                        text = next.text,
                        baseSp = 13.5f * ui.lyricScale,
                        widthDp = 316f,
                        maxLines = 2,
                        lineHeightRatio = 1.22f,
                        maxHeightDp = 36f,
                        charWidthFactor = 0.50f,
                        minSp = 10f,
                    )
                    Text(
                        next.text,
                        fontFamily = lockLyricsFont(ui),
                        fontSize = nextSize.sp,
                        lineHeight = (nextSize * 1.22f).sp,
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
            Spacer(Modifier.height(16.dp))
            LockControlsRow(ui, Modifier.fillMaxWidth(), compact = true)
        }
        Spacer(Modifier.height(6.dp))
        LockUnlockHint(ui, text = null)
        Spacer(Modifier.height(14.dp))
    }
}

/** Vinyl hitam berputar + cover lingkaran tengah + lengan jarum miring kanan. */
@Composable
private fun LockVinyl(ui: LockUiState, modifier: Modifier = Modifier) {
    val spinning = lockVinylSpinning(ui)
    // Sudut bersama berbasis posisi playback (lihat
    // rememberLockVinylAngle): tidak restart saat ganti gaya, sefase
    // dengan piringan kecil POSTER dan pratinjau carousel, membeku
    // saat pause, dan langsung benar setelah seek.
    val rotation = rememberLockVinylAngle(ui)
    // Lengan jarum (tonearm) beneran: basis pivot di kanan atas di
    // luar piringan, lengan diagonal panjang mencapai alur vinyl,
    // jarum menyentuh permukaan. Radius jarum bergerak masuk
    // mengikuti progres lagu (alur luar -> dalam); saat pause jarum
    // terangkat menjauh dari permukaan, saat play turun menempel.
    // Semua geometri fraksi diameter vinyl, jadi pratinjau carousel
    // dan layar penuh identik bentuknya.
    val needleLift by animateFloatAsState(
        targetValue = if (spinning) 0f else 1f,
        animationSpec = tween(durationMillis = 700),
        label = "lockTonearmLift",
    )
    val needleRadius by animateFloatAsState(
        targetValue = 0.435f - 0.09f * ui.progress,
        animationSpec = tween(durationMillis = 900),
        label = "lockTonearmRadius",
    )
    Box(modifier.lockLongPress(ui), contentAlignment = Alignment.Center) {
        // Piringan + alur + label cover, berputar sebagai satu kesatuan.
        Box(
            Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation }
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
            Canvas(Modifier.fillMaxSize()) {
                val d = size.width
                val center = Offset(d * 0.5f, d * 0.5f)
                // Basis pivot: kanan atas, di luar tepi piringan.
                val pivot = Offset(d * 1.10f, d * -0.17f)
                // Jarum di alur kanan atas piringan; sudut tetap,
                // radius mengecil mengikuti progres.
                val theta = Math.toRadians(-16.0)
                val liftOut = needleLift * d * 0.055f
                val r = d * needleRadius + liftOut
                val needle = Offset(
                    center.x + (r * cos(theta)).toFloat(),
                    center.y + (r * sin(theta)).toFloat() - needleLift * d * 0.035f,
                )
                val armDir = needle - pivot
                val armLen = armDir.getDistance().coerceAtLeast(1f)
                val armUnit = Offset(armDir.x / armLen, armDir.y / armLen)
                // Penyangga/counterweight: stub pendek berlawanan arah
                // lengan dari pivot.
                val counterEnd = pivot - armUnit * (d * 0.10f)
                // Bayangan lengan di permukaan piringan (makin jauh saat
                // jarum terangkat).
                drawLine(
                    color = Color.Black.copy(alpha = 0.35f - needleLift * 0.15f),
                    start = pivot + Offset(0f, d * (0.012f + needleLift * 0.02f)),
                    end = needle + Offset(0f, d * (0.012f + needleLift * 0.02f)),
                    strokeWidth = d * 0.030f,
                    cap = StrokeCap.Round,
                )
                // Batang lengan utama pivot -> jarum.
                drawLine(
                    color = Color(0xFFC9C9D1),
                    start = counterEnd,
                    end = needle,
                    strokeWidth = d * 0.026f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFF7E7E88),
                    start = counterEnd,
                    end = needle,
                    strokeWidth = d * 0.010f,
                    cap = StrokeCap.Round,
                )
                // Pemberat counterweight di ujung stub.
                drawCircle(
                    color = Color(0xFF232328),
                    radius = d * 0.030f,
                    center = counterEnd,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = d * 0.030f,
                    center = counterEnd,
                    style = Stroke(width = d * 0.006f),
                )
                // Headshell/cartridge di ujung jarum, segaris lengan,
                // dengan titik jarum menyentuh alur.
                val headStart = needle - armUnit * (d * 0.055f)
                drawLine(
                    color = Color(0xFFB3232A),
                    start = headStart,
                    end = needle + armUnit * (d * 0.012f),
                    strokeWidth = d * 0.034f,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.95f),
                    radius = d * 0.009f,
                    center = needle,
                )
                // Basis pivot berlapis: pelat, cincin merah, poros.
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = d * 0.068f,
                    center = pivot + Offset(0f, d * 0.008f),
                )
                drawCircle(
                    color = Color(0xFF1A0E10),
                    radius = d * 0.064f,
                    center = pivot,
                )
                drawCircle(
                    color = Color(0xFFB3232A),
                    radius = d * 0.064f,
                    center = pivot,
                    style = Stroke(width = d * 0.010f),
                )
                drawCircle(
                    color = Color(0xFF2A2A30),
                    radius = d * 0.038f,
                    center = pivot,
                )
                drawCircle(
                    color = Color(0xFFD8D8DE),
                    radius = d * 0.015f,
                    center = pivot,
                )
            }
        }
    }
}
