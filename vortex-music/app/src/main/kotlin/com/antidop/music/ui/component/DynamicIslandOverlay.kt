/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.DynamicIslandAccentColorKey
import com.antidop.music.constants.DynamicIslandAutoEnableOnStartKey
import com.antidop.music.constants.DynamicIslandBgColorKey
import com.antidop.music.constants.DynamicIslandBlurRadiusKey
import com.antidop.music.constants.DynamicIslandBorderGlowKey
import com.antidop.music.constants.DynamicIslandDismissedKey
import com.antidop.music.constants.DynamicIslandEnabledKey
import com.antidop.music.constants.DynamicIslandMode
import com.antidop.music.constants.DynamicIslandModeKey
import com.antidop.music.constants.DynamicIslandPermissionConfirmedKey
import com.antidop.music.constants.DynamicIslandTheme
import com.antidop.music.constants.DynamicIslandThemeKey
import com.antidop.music.constants.DynamicIslandUseDynamicAccentKey
import com.antidop.music.constants.DynamicIslandUseDynamicBgKey
import com.antidop.music.constants.LockscreenLyricsEnabledKey
import com.antidop.music.extensions.togglePlayPause
import com.antidop.music.extensions.toggleRepeatMode
import com.antidop.music.lyrics.LiveLine
import com.antidop.music.lyrics.LiveLyricsRepository
import com.antidop.music.lyrics.activeIndexAt
import com.antidop.music.lyrics.rememberLyricsClockProvider
import com.antidop.music.lyrics.karaokeFill
import com.antidop.music.lyrics.sungCharPosition
import com.antidop.music.ui.utils.frostedGlassSurface
import com.antidop.music.ui.utils.liquidGlassPill
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.makeTimeString
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object DynamicIslandOverlayState {
    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    @Volatile
    private var hasInitializedProcessSession = false

    fun setAppInForeground(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
    }

    suspend fun initializeOnAppProcessStart(context: Context) {
        if (hasInitializedProcessSession) return
        hasInitializedProcessSession = true
        withContext(Dispatchers.IO) {
            runCatching {
                context.dataStore.edit { settings ->
                    settings[DynamicIslandDismissedKey] = false
                    settings[DynamicIslandEnabledKey] = false
                }
            }
        }
    }

    fun resetOnAppExit(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                context.dataStore.edit { settings ->
                    settings[DynamicIslandEnabledKey] = false
                    settings[DynamicIslandDismissedKey] = false
                }
            }
        }
    }
}

/** Fallback netral bila cover kosong/gagal/grayscale — sengaja BUKAN biru. */
internal val IslandNeutralAccent = Color(0xFFEDEDF2)
internal val IslandNeutralBg = Color(0xFF17171C)

/**
 * Warna aksen Dynamic Island dari cover yang sedang diputar.
 *
 * Semua swatch Palette dinilai (populasi x saturasi x kecocokan lightness),
 * bukan cuma lightVibrant: dulu swatch pertama yang desaturasi langsung
 * mengembalikan biru hardcoded 0xFF38BDF8 walau swatch lain berwarna, dan
 * hasil yang lolos pun diputihkan 45% sehingga hue cover pudar.
 * Mengembalikan null bila tidak ada swatch sama sekali; cover grayscale
 * menghasilkan abu netral dari warna dominannya. Caller yang menentukan
 * fallback (netral), fungsi ini tidak pernah mengarang warna biru.
 */
internal fun Bitmap.extractVibrantIslandColor(): Color? {
    val palette = Palette.from(this)
        .maximumColorCount(24)
        .resizeBitmapArea(112 * 112)
        .generate()
    val swatches = palette.swatches
    if (swatches.isEmpty()) return null
    val totalPopulation = swatches.sumOf { it.population }.coerceAtLeast(1).toFloat()

    val colorful = swatches.filter { swatch ->
        swatch.hsl[1] >= 0.16f && swatch.hsl[2] in 0.06f..0.94f
    }
    if (colorful.isEmpty()) {
        val dominant = palette.dominantSwatch
            ?: swatches.maxByOrNull { it.population }
            ?: return null
        val gray = dominant.hsl[2].coerceIn(0.45f, 0.78f)
        return Color(gray, gray, gray)
    }

    val best = colorful.maxByOrNull { swatch ->
        val populationShare = swatch.population / totalPopulation
        val lightnessFit = (1f - abs(swatch.hsl[2] - 0.52f) * 0.85f).coerceIn(0.35f, 1f)
        // Akar populasi: warna latar dominan tetap menang, tapi aksen kecil
        // yang sangat jenuh (logo di cover hitam/putih) masih bisa terpilih.
        sqrt(populationShare) * (0.30f + swatch.hsl[1]) * lightnessFit
    } ?: return null

    // Normalisasi HSV: hue dipertahankan persis, saturasi sedikit diangkat,
    // value dijaga di rentang yang terbaca di atas permukaan gelap island.
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(best.rgb, hsv)
    hsv[1] = (hsv[1] * 1.12f).coerceIn(0.22f, 0.92f)
    hsv[2] = hsv[2].coerceIn(0.62f, 0.96f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Aksen terlalu gelap di atas island gelap: cerahkan hue-nya sendiri, jangan ganti biru. */
internal fun Color.islandReadableOnDark(): Color =
    if (luminance() < 0.12f) lerp(this, Color.White, 0.38f) else this

/** Versi aksen cover yang kontras di atas permukaan terang tema Soft. */
internal fun Color.islandSoftAccent(): Color {
    val saturation = max(red, max(green, blue)) - min(red, min(green, blue))
    if (saturation < 0.08f) return Color(0xFF3A3A42)
    return lerp(this, Color.Black, if (luminance() > 0.28f) 0.42f else 0.15f)
}

/** Permukaan tema Soft: pastel dari hue cover (dulu SkyBlue tetap), netral krem bila aksen netral. */
internal fun Color.islandSoftSurface(): Color {
    val saturation = max(red, max(green, blue)) - min(red, min(green, blue))
    if (saturation < 0.08f) return Color(0xFFF2F0EA)
    return lerp(
        com.antidop.music.ui.theme.SoftPalette.SkyBlue,
        lerp(this, Color.White, 0.66f),
        0.62f
    )
}

/** Cache warna per URL cover agar ganti lagu/overlay tidak mengekstrak ulang. */
private object IslandArtworkColorCache {
    private const val MAX_ENTRIES = 32
    private val entries = LinkedHashMap<String, Color>()

    @Synchronized
    fun get(url: String): Color? = entries[url]

    @Synchronized
    fun put(url: String, color: Color) {
        entries[url] = color
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
    }
}

/**
 * Warna aksen + background Dynamic Island mengikuti cover lagu saat ini.
 * Dipakai bersama island in-app dan system overlay agar tidak divergen.
 *
 * - Kunci efek mediaId + thumbnailUrl: tiap lagu/cover ganti, ekstraksi ulang.
 * - Warna lagu sebelumnya dipertahankan selama cover baru dimuat, lalu
 *   bertransisi halus (animateColorAsState); kegagalan/cover kosong jatuh
 *   ke fallback netral, bukan biru dan bukan warna lagu sebelumnya.
 * - CancellationException diteruskan: hasil ekstraksi lagu lama tidak bisa
 *   menimpa warna lagu baru (dulu runCatching menelan cancellation).
 * - Mode dinamis mati: preset pilihan user dipakai apa adanya.
 */
@Composable
internal fun rememberDynamicIslandColors(
    context: Context,
    mediaId: String?,
    thumbnailUrl: String?,
    accentColorInt: Int,
    useDynamicAccent: Boolean,
    bgColorInt: Int,
    useDynamicBg: Boolean,
): Pair<Color, Color> {
    var extractedArtworkColor by remember {
        mutableStateOf(thumbnailUrl?.let { IslandArtworkColorCache.get(it) })
    }
    val dynamicEnabled = useDynamicAccent || useDynamicBg

    LaunchedEffect(mediaId, thumbnailUrl, dynamicEnabled) {
        val thumb = thumbnailUrl?.takeIf { it.isNotBlank() }
        if (!dynamicEnabled || thumb == null) {
            extractedArtworkColor = null
            return@LaunchedEffect
        }
        IslandArtworkColorCache.get(thumb)?.let { cached ->
            extractedArtworkColor = cached
            return@LaunchedEffect
        }
        val extracted = try {
            withContext(Dispatchers.IO) {
                val result = context.imageLoader.execute(
                    ImageRequest.Builder(context)
                        .data(thumb)
                        .size(160, 160)
                        .allowHardware(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build()
                )
                val bitmap = result.image?.toBitmap()
                if (bitmap == null) {
                    null
                } else {
                    withContext(Dispatchers.Default) { bitmap.extractVibrantIslandColor() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        extractedArtworkColor = extracted
        if (extracted != null) {
            IslandArtworkColorCache.put(thumb, extracted)
        }
    }

    val targetAccent = if (useDynamicAccent) {
        extractedArtworkColor ?: IslandNeutralAccent
    } else {
        Color(accentColorInt)
    }
    val targetBg = if (useDynamicBg) {
        extractedArtworkColor?.let { lerp(Color(0xFF101014), it, 0.48f).copy(alpha = 1f) }
            ?: IslandNeutralBg
    } else {
        Color(bgColorInt).copy(alpha = 1f)
    }
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "islandAccentColor"
    )
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "islandBgColor"
    )
    return accent to bg
}

data class DynamicIslandColorPreset(
    val name: String,
    val colorInt: Int,
)

val DynamicIslandAccentPresets = listOf(
    DynamicIslandColorPreset("Spotify Green", 0xFF1DB954.toInt()),
    DynamicIslandColorPreset("Electric Cyan", 0xFF00E5FF.toInt()),
    DynamicIslandColorPreset("Neon Purple", 0xFFA855F7.toInt()),
    DynamicIslandColorPreset("Crimson Rose", 0xFFFF4D67.toInt()),
    DynamicIslandColorPreset("Amber Gold", 0xFFF59E0B.toInt()),
    DynamicIslandColorPreset("Ocean Blue", 0xFF3B82F6.toInt()),
    DynamicIslandColorPreset("Coral Sunset", 0xFFFF6B4A.toInt()),
    DynamicIslandColorPreset("Pure White", 0xFFFFFFFF.toInt()),
)

val DynamicIslandBgPresets = listOf(
    DynamicIslandColorPreset("Crystal Glass", 0xFF1A2234.toInt()),
    DynamicIslandColorPreset("Deep Black", 0xFF000000.toInt()),
    DynamicIslandColorPreset("Charcoal Glass", 0xFF12141C.toInt()),
    DynamicIslandColorPreset("Midnight Blue", 0xFF0B132B.toInt()),
    DynamicIslandColorPreset("Dark Emerald", 0xFF071C15.toInt()),
    DynamicIslandColorPreset("Cosmic Violet", 0xFF160C28.toInt()),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay(
    isPlayerExpanded: Boolean,
    onExpandPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current

    val (enabled, onEnabledChange) = rememberPreference(DynamicIslandEnabledKey, defaultValue = false)
    val (autoMode, _) = rememberPreference(DynamicIslandAutoEnableOnStartKey, defaultValue = false)
    val (isDismissed, onDismissedChange) = rememberPreference(
        DynamicIslandDismissedKey,
        defaultValue = false
    )
    val (mode, onModeChange) = rememberEnumPreference(
        DynamicIslandModeKey,
        defaultValue = DynamicIslandMode.KECIL
    )
    val (islandTheme, _) = rememberEnumPreference(
        DynamicIslandThemeKey,
        defaultValue = DynamicIslandTheme.LIQUID_GLASS
    )
    val (accentColorInt, _) = rememberPreference(
        DynamicIslandAccentColorKey,
        defaultValue = 0xFFEDEDF2.toInt()
    )
    val (useDynamicAccent, _) = rememberPreference(
        DynamicIslandUseDynamicAccentKey,
        defaultValue = true
    )
    val (bgColorInt, _) = rememberPreference(
        DynamicIslandBgColorKey,
        defaultValue = 0xFF17171C.toInt()
    )
    val (useDynamicBg, _) = rememberPreference(
        DynamicIslandUseDynamicBgKey,
        defaultValue = true
    )
    val (borderGlow, _) = rememberPreference(
        DynamicIslandBorderGlowKey,
        defaultValue = true
    )
    val (blurRadius, _) = rememberPreference(
        DynamicIslandBlurRadiusKey,
        defaultValue = 20
    )

    var showSettingsDialog by remember { mutableStateOf(false) }
    if (showSettingsDialog) {
        DynamicIslandSettingsDialog(onDismiss = { showSettingsDialog = false })
    }

    val mediaMetadata = playerConnection?.mediaMetadata?.collectAsState()?.value
    val isPlaying = playerConnection?.isPlaying?.collectAsState()?.value ?: false
    val playbackState = playerConnection?.playbackState?.collectAsState()?.value ?: Player.STATE_IDLE
    val currentSong = playerConnection?.currentSong?.collectAsState(initial = null)?.value
    val canSkipPrevious = playerConnection?.canSkipPrevious?.collectAsState()?.value ?: false
    val canSkipNext = playerConnection?.canSkipNext?.collectAsState()?.value ?: false
    val shuffleModeEnabled = playerConnection?.shuffleModeEnabled?.collectAsState()?.value ?: false
    val repeatMode = playerConnection?.repeatMode?.collectAsState()?.value ?: Player.REPEAT_MODE_OFF

    val metadata = mediaMetadata

    LaunchedEffect(isPlaying, metadata?.id, autoMode) {
        if (autoMode && isPlaying && metadata != null) {
            if (isDismissed) {
                onDismissedChange(false)
            }
            if (!enabled) {
                onEnabledChange(true)
            }
        }
    }

    // Pemutar penuh terbuka: island WAJIB minggir, kalau tidak ia menimpa
    // header "SEDANG DIPUTAR"/nama artis (vonis screenshot/video pengguna).
    // Di luar pemutar (beranda dll.) island tetap tampil seperti biasa;
    // menutup pemutar memunculkannya lagi tanpa mengubah preferensi.
    val shouldShowIsland = enabled && !isDismissed && !isPlayerExpanded
    if (!shouldShowIsland) return

    val (effectiveAccentColor, effectiveBgColor) = rememberDynamicIslandColors(
        context = context,
        mediaId = metadata?.id,
        thumbnailUrl = metadata?.thumbnailUrl,
        accentColorInt = accentColorInt,
        useDynamicAccent = useDynamicAccent,
        bgColorInt = bgColorInt,
        useDynamicBg = useDynamicBg
    )

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    LaunchedEffect(playerConnection, playbackState, isPlaying, metadata?.id) {
        val conn = playerConnection ?: return@LaunchedEffect
        if (playbackState == Player.STATE_READY || isPlaying) {
            while (isActive) {
                position = conn.player.currentPosition.coerceAtLeast(0L)
                duration = conn.player.duration.coerceAtLeast(0L)
                delay(250L)
            }
        } else {
            position = conn.player.currentPosition.coerceAtLeast(0L)
            duration = conn.player.duration.coerceAtLeast(0L)
        }
    }

    // Lirik Dynamic Island = objek LiveLyricsRepository yang sama dengan
    // Ambient/lockscreen (satu sumber dari provider utama, lihat MusicService).
    // Posisi TIDAK disimpan sebagai state 16 ms di sini: itu merecompose
    // seluruh kapsul (marquee, waveform, blur cover) 60x/detik dan membebani
    // main thread. Provider ini dibaca per frame hanya oleh teks lirik aktif
    // dan indeks baris hanya ditulis saat baris berganti.
    val liveLyrics by LiveLyricsRepository.state.collectAsState()
    val islandLyricLines = if (liveLyrics.mediaId == metadata?.id) liveLyrics.lines else emptyList()
    val lyricsOffsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong()
    val lyricPositionProvider = rememberLyricsClockProvider(
        samplePositionMs = { playerConnection?.player?.currentPosition ?: 0L },
        sampleIsPlaying = { playerConnection?.player?.isPlaying == true },
        offsetMs = lyricsOffsetMs,
        sampleSpeed = {
            runCatching { playerConnection?.player?.playbackParameters?.speed }.getOrNull() ?: 1f
        },
    )

    val topStatusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val isLiked = currentSong?.song?.liked == true
    val displayTitle = metadata?.title ?: "Antidop Musik"
    val displayArtist = metadata?.artists?.joinToString(", ") { it.name } ?: "Putar lagu untuk mulai"
    val displayDuration = if (metadata != null) {
        duration.takeIf { it > 0L } ?: ((metadata.duration.toLong()) * 1000L)
    } else {
        0L
    }

    val handleDismissWithoutStoppingMusic = {
        onDismissedChange(true)
        Toast.makeText(
            context,
            "Dynamic Island disembunyikan (musik tetap berputar)",
            Toast.LENGTH_SHORT
        ).show()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = (topStatusBarPadding - 2.dp).coerceAtLeast(8.dp)),
        contentAlignment = Alignment.TopCenter
    ) {
        DynamicIslandCapsuleSurface(
            mode = mode,
            islandTheme = islandTheme,
            effectiveBgColor = effectiveBgColor,
            effectiveAccentColor = effectiveAccentColor,
            borderGlow = borderGlow,
            blurRadius = blurRadius,
            isSystemOverlay = false,
            displayTitle = displayTitle,
            displayArtist = displayArtist,
            thumbnailUrl = metadata?.thumbnailUrl,
            isPlaying = isPlaying,
            isLiked = isLiked,
            shuffleModeEnabled = shuffleModeEnabled,
            repeatMode = repeatMode,
            position = if (metadata != null) position else 0L,
            duration = displayDuration,
            canSkipPrevious = canSkipPrevious && metadata != null,
            canSkipNext = canSkipNext && metadata != null,
            onModeChange = onModeChange,
            onDismissIsland = handleDismissWithoutStoppingMusic,
            onTogglePlayPause = {
                if (playerConnection != null && metadata != null) {
                    playerConnection.player.togglePlayPause()
                } else {
                    showSettingsDialog = true
                }
            },
            onSeekTo = { newPos ->
                if (playerConnection != null && metadata != null) {
                    playerConnection.player.seekTo(newPos)
                }
            },
            onPrevious = { playerConnection?.seekToPrevious() },
            onNext = { playerConnection?.seekToNext() },
            onToggleLike = { playerConnection?.toggleLike() },
            onToggleShuffle = {
                playerConnection?.let { conn ->
                    conn.player.shuffleModeEnabled = !conn.player.shuffleModeEnabled
                }
            },
            onToggleRepeat = {
                playerConnection?.player?.toggleRepeatMode()
            },
            onOpenFullPlayer = {
                if (metadata != null && !isPlayerExpanded) {
                    onExpandPlayer()
                } else {
                    onModeChange(DynamicIslandMode.KECIL)
                }
            },
            onOpenCustomizeOrApp = { showSettingsDialog = true },
            lyricLines = islandLyricLines,
            lyricPositionProvider = lyricPositionProvider
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DynamicIslandCapsuleSurface(
    mode: DynamicIslandMode,
    islandTheme: DynamicIslandTheme,
    effectiveBgColor: Color,
    effectiveAccentColor: Color,
    borderGlow: Boolean,
    blurRadius: Int,
    isSystemOverlay: Boolean,
    displayTitle: String,
    displayArtist: String,
    thumbnailUrl: String?,
    isPlaying: Boolean,
    isLiked: Boolean,
    shuffleModeEnabled: Boolean = false,
    repeatMode: Int = Player.REPEAT_MODE_OFF,
    position: Long,
    duration: Long,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onModeChange: (DynamicIslandMode) -> Unit,
    onDismissIsland: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit = {},
    onToggleRepeat: () -> Unit = {},
    onOpenFullPlayer: () -> Unit,
    onOpenCustomizeOrApp: () -> Unit,
    lyricLines: List<LiveLine> = emptyList(),
    lyricPositionProvider: (() -> Long)? = null,
    lyricPositionMs: Long = 0L,
) {
    val isLiquidGlass = islandTheme == DynamicIslandTheme.LIQUID_GLASS
    val isSoftIsland = islandTheme == DynamicIslandTheme.SOFT
    val effectiveMode = if (mode == DynamicIslandMode.BOLA) DynamicIslandMode.KECIL else mode
    val cornerRadius by animateDpAsState(
        targetValue = if (effectiveMode == DynamicIslandMode.SEDANG) 26.dp else 50.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "islandCorner"
    )
    val shape = RoundedCornerShape(cornerRadius)

    val cyanGlassAccent = remember(effectiveAccentColor) {
        effectiveAccentColor
    }
    val silverGlassEdge = Color(0xFFE8E8EC)

    var horizontalDragOffset by remember(effectiveMode) { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = horizontalDragOffset,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "islandDragOffsetX"
    )

    androidx.compose.runtime.CompositionLocalProvider(
        com.antidop.music.ui.theme.LocalIslandSoft provides isSoftIsland
    ) {
    Surface(
        shape = shape,
        color = if (isSoftIsland) {
            effectiveAccentColor.islandSoftSurface()
        } else if (isLiquidGlass) {
            // Basis netral (bukan navy) + porsi bg cover lebih besar agar hue
            // cover tidak selalu tertarik kebiruan.
            lerp(Color(0xFF0A0A0E), effectiveBgColor, 0.82f).copy(alpha = 0.86f)
        } else {
            lerp(Color(0xFF08080B), effectiveBgColor, 0.78f).copy(alpha = 0.96f)
        },
        contentColor = if (isSoftIsland) com.antidop.music.ui.theme.SoftPalette.Ink else Color.White,
        shadowElevation = if (isSystemOverlay || isSoftIsland) 0.dp else 16.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
            .padding(horizontal = if (isSystemOverlay) 4.dp else 10.dp)
            .then(
                if (isSoftIsland) {
                    Modifier.drawBehind {
                        val off = 4.dp.toPx()
                        drawRoundRect(
                            color = com.antidop.music.ui.theme.SoftPalette.Ink,
                            topLeft = Offset(off, off),
                            size = size,
                            cornerRadius = CornerRadius(cornerRadius.toPx()),
                        )
                    }
                } else if (borderGlow) {
                    Modifier.drawBehind {
                        val cr = CornerRadius(cornerRadius.toPx())
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    cyanGlassAccent.copy(alpha = 0.16f),
                                    silverGlassEdge.copy(alpha = 0.10f),
                                    cyanGlassAccent.copy(alpha = 0.16f)
                                )
                            ),
                            topLeft = Offset(-2.dp.toPx(), -1.5.dp.toPx()),
                            size = Size(size.width + 4.dp.toPx(), size.height + 3.dp.toPx()),
                            cornerRadius = cr,
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                } else Modifier
            )
            .pointerInput(effectiveMode) {
                var horizontalDragSum = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        horizontalDragSum = 0f
                    },
                    onDragCancel = {
                        horizontalDragSum = 0f
                        horizontalDragOffset = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (!change.isConsumed) {
                            change.consume()
                            horizontalDragSum += dragAmount
                            horizontalDragOffset = (horizontalDragSum * 0.35f).coerceIn(-48f, 48f)
                        }
                    },
                    onDragEnd = {
                        horizontalDragOffset = 0f
                        if (horizontalDragSum < -48f && effectiveMode == DynamicIslandMode.SEDANG) {
                            onModeChange(DynamicIslandMode.KECIL)
                        } else if (horizontalDragSum > 48f && effectiveMode == DynamicIslandMode.KECIL) {
                            onModeChange(DynamicIslandMode.SEDANG)
                        }
                    }
                )
            }
            .pointerInput(effectiveMode) {
                var verticalDragSum = 0f
                detectVerticalDragGestures(
                    onDragStart = { verticalDragSum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        verticalDragSum += dragAmount
                    },
                    onDragEnd = {
                        if (verticalDragSum < -40f) {
                            if (effectiveMode == DynamicIslandMode.SEDANG) {
                                onModeChange(DynamicIslandMode.KECIL)
                            } else {
                                onDismissIsland()
                            }
                        } else if (verticalDragSum > 40f) {
                            if (effectiveMode == DynamicIslandMode.KECIL) {
                                onModeChange(DynamicIslandMode.SEDANG)
                            }
                        }
                    }
                )
            }
            .then(
                if (isSoftIsland) {
                    Modifier.border(
                        width = 3.dp,
                        color = com.antidop.music.ui.theme.SoftPalette.Ink,
                        shape = shape
                    )
                } else if (isLiquidGlass) {
                    Modifier.border(
                        width = if (borderGlow) 1.25.dp else 1.0.dp,
                        brush = Brush.linearGradient(
                            colors = if (borderGlow) {
                                listOf(
                                    silverGlassEdge.copy(alpha = 0.82f),
                                    cyanGlassAccent.copy(alpha = 0.72f),
                                    Color.White.copy(alpha = 0.28f),
                                    silverGlassEdge.copy(alpha = 0.58f),
                                    cyanGlassAccent.copy(alpha = 0.65f)
                                )
                            } else {
                                listOf(
                                    silverGlassEdge.copy(alpha = 0.62f),
                                    cyanGlassAccent.copy(alpha = 0.34f),
                                    Color.White.copy(alpha = 0.22f),
                                    silverGlassEdge.copy(alpha = 0.44f)
                                )
                            }
                        ),
                        shape = shape
                    )
                } else if (borderGlow) {
                    Modifier.border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                silverGlassEdge.copy(alpha = 0.68f),
                                cyanGlassAccent.copy(alpha = 0.65f),
                                Color.White.copy(alpha = 0.28f)
                            )
                        ),
                        shape = shape
                    )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = silverGlassEdge.copy(alpha = 0.26f),
                        shape = shape
                    )
                }
            )
    ) {
        Box(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .height(IntrinsicSize.Max)
        ) {
            // Sleek iOS Liquid Glass backdrop with soft blurred cover tint & subtle cyan-silver specular sheen
            if (isLiquidGlass) {
                val safeBlurDp = blurRadius.coerceIn(10, 34).dp
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(shape)
                ) {
                    if (!thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(safeBlurDp)
                                .alpha(0.48f)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            cyanGlassAccent.copy(alpha = 0.28f),
                                            effectiveBgColor.copy(alpha = 0.65f),
                                            silverGlassEdge.copy(alpha = 0.16f)
                                        )
                                    )
                                )
                        )
                    }
                    // Frosted specular sheen + contrast scrim
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        Color.Black.copy(alpha = 0.36f),
                                        Color.Black.copy(alpha = 0.58f)
                                    )
                                )
                            )
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        silverGlassEdge.copy(alpha = 0.14f),
                                        cyanGlassAccent.copy(alpha = 0.10f),
                                        Color.Transparent,
                                        silverGlassEdge.copy(alpha = 0.08f)
                                    )
                                )
                            )
                    )
                }
            }

            AnimatedContent(
                targetState = effectiveMode,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)))
                        .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.94f, animationSpec = tween(150)))
                },
                label = "DynamicIslandModeContent"
            ) { targetMode ->
                when (targetMode) {
                    DynamicIslandMode.BOLA,
                    DynamicIslandMode.KECIL -> {
                        DynamicIslandSmallContent(
                            title = displayTitle,
                            artist = displayArtist,
                            thumbnailUrl = thumbnailUrl,
                            isPlaying = isPlaying,
                            position = position,
                            duration = duration,
                            accentColor = cyanGlassAccent,
                            lyricLines = lyricLines,
                            lyricPositionProvider = lyricPositionProvider,
                            lyricPositionMs = lyricPositionMs,
                            onTap = {
                                onModeChange(DynamicIslandMode.SEDANG)
                            },
                            onLongPress = {
                                onOpenFullPlayer()
                            },
                            onDismissIsland = onDismissIsland
                        )
                    }

                    DynamicIslandMode.SEDANG -> {
                        DynamicIslandMediumContent(
                            title = displayTitle,
                            artist = displayArtist,
                            thumbnailUrl = thumbnailUrl,
                            isPlaying = isPlaying,
                            isLiked = isLiked,
                            shuffleModeEnabled = shuffleModeEnabled,
                            repeatMode = repeatMode,
                            position = position,
                            duration = duration,
                            canSkipPrevious = canSkipPrevious,
                            canSkipNext = canSkipNext,
                            accentColor = cyanGlassAccent,
                            lyricLines = lyricLines,
                            lyricPositionProvider = lyricPositionProvider,
                            lyricPositionMs = lyricPositionMs,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekTo = onSeekTo,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onToggleLike = onToggleLike,
                            onToggleShuffle = onToggleShuffle,
                            onToggleRepeat = onToggleRepeat,
                            onCollapseToSmall = { onModeChange(DynamicIslandMode.KECIL) },
                            onDismissIsland = onDismissIsland,
                            onOpenFullPlayer = onOpenFullPlayer,
                            onOpenCustomize = onOpenCustomizeOrApp
                        )
                    }
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DynamicIslandBallContent(
    title: String,
    thumbnailUrl: String?,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    accentColor: Color,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val islandSoft = com.antidop.music.ui.theme.LocalIslandSoft.current
    val islandFg = if (islandSoft) com.antidop.music.ui.theme.SoftPalette.Ink else Color.White
    val islandSans = if (islandSoft) com.antidop.music.ui.theme.SoftSansFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val islandLyricFont = if (islandSoft) com.antidop.music.ui.theme.SoftLyricFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val safeDuration = duration.coerceAtLeast(1L)
    val rawProgress = if (duration > 0L) {
        (position.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "ballRingProgress"
    )
    val ringColor = remember(accentColor, islandSoft) {
        if (islandSoft) accentColor.islandSoftAccent() else accentColor.islandReadableOnDark()
    }

    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 3.2.dp.toPx()
            val inset = strokePx / 2f + 1.5.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            drawArc(
                color = islandFg.copy(alpha = 0.28f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0.005f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = (animatedProgress * 360f).coerceIn(4f, 360f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color.DarkGray)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = if (isPlaying) 0.32f else 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    DynamicIslandWaveform(
                        isPlaying = isPlaying,
                        accentColor = islandFg,
                        barCount = 3,
                        modifier = Modifier.size(width = 17.dp, height = 15.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.34f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        DynamicIslandWaveform(
                            isPlaying = true,
                            accentColor = islandFg,
                            barCount = 3,
                            modifier = Modifier.size(width = 18.dp, height = 15.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.music_note),
                            contentDescription = title,
                            tint = islandFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Indeks baris aktif island dari posisi asli player. Polling rapat saat
 * berputar (32 ms) tapi state hanya ditulis saat baris berganti, jadi
 * kapsul tidak recompose per frame dan baris tidak diam-lalu-loncat.
 */
@Composable
private fun rememberIslandActiveLyricIndex(
    lines: List<LiveLine>,
    positionProvider: () -> Long,
    isPlaying: Boolean,
): Int {
    var index by remember(lines) {
        mutableIntStateOf(lines.activeIndexAt(positionProvider()))
    }
    LaunchedEffect(lines, positionProvider, isPlaying) {
        while (isActive) {
            val idx = lines.activeIndexAt(positionProvider())
            if (idx != index) index = idx
            delay(if (isPlaying) 32L else 120L)
        }
    }
    return index
}

/**
 * Baris lirik aktif island: teks baris UTUH dari sumber bersama, highlight
 * karaoke berjalan per rentang karakter kata asli ([sungCharPosition]) —
 * token suku kata tidak pernah digabung dengan spasi. Clock per frame
 * hanya hidup di composable ini (kuantisasi 16 ms), bukan di kapsul.
 * [followActiveWord]: baris satu-baris yang kepanjangan digeser halus
 * mengikuti kata aktif (bukan marquee berputar yang menyembunyikan kata
 * yang sedang dinyanyikan), potongan yang tampil selalu terbaca bersih.
 */
@Composable
private fun IslandKaraokeText(
    line: LiveLine,
    nextStartMs: Long?,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    style: TextStyle,
    dimAlpha: Float,
    brightColor: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    softWrap: Boolean = false,
    overflow: TextOverflow = TextOverflow.Clip,
    followActiveWord: Boolean = false,
) {
    var posMs by remember(line) { mutableLongStateOf(positionProvider()) }
    LaunchedEffect(line, positionProvider, isPlaying) {
        while (isActive) {
            withFrameMillis {
                val pos = positionProvider()
                if (pos - posMs >= 16L || pos < posMs) posMs = pos
            }
            if (!isPlaying) delay(120L)
        }
    }
    val text = line.text
    val sung = line.sungCharPosition(posMs, nextStartMs)
    val annotated = remember(text, sung, brightColor, dimAlpha) {
        val whole = sung.toInt().coerceIn(0, text.length)
        val part = (sung - whole).coerceIn(0f, 1f)
        val dim = brightColor.copy(alpha = dimAlpha)
        buildAnnotatedString {
            if (whole > 0) {
                withStyle(SpanStyle(color = brightColor)) { append(text.substring(0, whole)) }
            }
            if (whole < text.length) {
                withStyle(SpanStyle(color = lerp(dim, brightColor, part))) {
                    append(text[whole].toString())
                }
                if (whole + 1 < text.length) {
                    withStyle(SpanStyle(color = dim)) { append(text.substring(whole + 1)) }
                }
            }
        }
    }
    if (!followActiveWord) {
        Text(
            text = annotated,
            style = style,
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = overflow,
            modifier = modifier,
        )
    } else {
        BoxWithConstraints(modifier) {
            val scrollState = rememberScrollState()
            var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
            val viewportPx = constraints.maxWidth
            val activeChar = sung.toInt().coerceIn(0, text.length)
            // Geser hanya saat kata aktif berganti jauh, bukan tiap frame.
            val activeWordIndex = line.words.indexOfFirst { posMs < it.endMs }
                .let { if (it < 0) line.words.lastIndex else it }
            LaunchedEffect(activeWordIndex, viewportPx, layout) {
                val result = layout ?: return@LaunchedEffect
                val charIndex = line.words.getOrNull(activeWordIndex)
                    ?.charStart?.takeIf { it >= 0 } ?: activeChar
                val x = result.getHorizontalPosition(
                    charIndex.coerceIn(0, result.layoutInput.text.length),
                    true,
                )
                val target = (x - viewportPx * 0.30f).toInt()
                    .coerceIn(0, scrollState.maxValue)
                if (abs(target - scrollState.value) > 24) {
                    scrollState.animateScrollTo(target, tween(450))
                }
            }
            Text(
                text = annotated,
                style = style,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.horizontalScroll(scrollState, enabled = false),
                onTextLayout = { if (layout?.size != it.size) layout = it },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DynamicIslandSmallContent(
    title: String,
    artist: String,
    thumbnailUrl: String?,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    accentColor: Color,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDismissIsland: () -> Unit,
    lyricLines: List<LiveLine> = emptyList(),
    lyricPositionProvider: (() -> Long)? = null,
    lyricPositionMs: Long = 0L,
) {
    val islandSoft = com.antidop.music.ui.theme.LocalIslandSoft.current
    val islandFg = if (islandSoft) com.antidop.music.ui.theme.SoftPalette.Ink else Color.White
    val islandSans = if (islandSoft) com.antidop.music.ui.theme.SoftSansFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val islandLyricFont = if (islandSoft) com.antidop.music.ui.theme.SoftLyricFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val configuration = LocalConfiguration.current
    val pillWidth = (configuration.screenWidthDp.dp * 0.96f).coerceIn(336.dp, 430.dp)

    val effectiveLyricPositionProvider = lyricPositionProvider ?: { lyricPositionMs }
    val activeLyricIdx = rememberIslandActiveLyricIndex(lyricLines, effectiveLyricPositionProvider, isPlaying)
    val activeLyricLine = if (lyricLines.isNotEmpty() && activeLyricIdx >= 0) {
        lyricLines.getOrNull(activeLyricIdx)
    } else {
        null
    }
    val activeLyricText = activeLyricLine?.text?.trim().orEmpty()
    val hasActiveLyric = activeLyricText.isNotBlank()
    val subtitleDisplay = when {
        hasActiveLyric -> activeLyricText
        artist.isNotBlank() && artist != "Putar lagu untuk mulai" -> artist
        else -> "Antidop Musik"
    }

    val safeDuration = duration.coerceAtLeast(1L)
    val rawProgress = if (duration > 0L) {
        (position.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "smallLineProgress"
    )
    val barColor = remember(accentColor, islandSoft) {
        if (islandSoft) accentColor.islandSoftAccent() else accentColor
    }

    Box(
        modifier = Modifier
            .width(pillWidth)
            .height(68.dp)
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 11.dp, end = 11.dp, top = 7.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Sisi Kiri: Thumbnail / Cover (PP) selalu tampil jelas
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color(0xFFE8E8EC).copy(alpha = 0.72f),
                                    barColor.copy(alpha = 0.65f)
                                )
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .background(Color(0xFF1B1B21))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(barColor.copy(alpha = 0.24f))
                        .border(1.dp, Color(0xFFE8E8EC).copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.music_note),
                        contentDescription = title,
                        tint = islandFg,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(11.dp))

            // Tengah: Judul lagu (selalu terlihat) + Baris lirik karaoke realtime (highlight progresif + marquee halus)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    color = islandFg,
                    style = TextStyle(
                        fontFamily = islandSans,
                        fontSize = 14.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = islandFg,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1600,
                            spacing = MarqueeSpacing(32.dp),
                            velocity = 28.dp
                        )
                )

                Spacer(modifier = Modifier.height(3.dp))

                AnimatedContent(
                    targetState = Triple(hasActiveLyric, if (hasActiveLyric) activeLyricIdx else -1, subtitleDisplay),
                    transitionSpec = {
                        (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 2 })
                            .togetherWith(fadeOut(tween(170)) + slideOutVertically(tween(200)) { -it / 2 })
                    },
                    label = "CompactIslandRunningLyric",
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.Black,
                                    0.90f to Color.Black,
                                    1f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                ) { (isLyricMode, lineIdx, lineText) ->
                    val currentTargetLine = if (isLyricMode && lineIdx >= 0) {
                        lyricLines.getOrNull(lineIdx)
                    } else {
                        null
                    }
                    val nextTargetLine = if (currentTargetLine != null) {
                        lyricLines.getOrNull(lineIdx + 1)
                    } else {
                        null
                    }
                    if (isLyricMode && currentTargetLine != null) {
                        IslandKaraokeText(
                            line = currentTargetLine,
                            nextStartMs = nextTargetLine?.startMs,
                            positionProvider = effectiveLyricPositionProvider,
                            isPlaying = isPlaying,
                            style = TextStyle(
                                fontFamily = islandLyricFont,
                                fontSize = 13.sp,
                                lineHeight = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = if (!islandSoft) {
                                    Shadow(
                                        color = barColor.copy(alpha = 0.50f),
                                        offset = Offset.Zero,
                                        blurRadius = 10f
                                    )
                                } else null,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            dimAlpha = 0.30f,
                            brightColor = if (islandSoft) islandFg else Color.White,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            followActiveWord = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = lineText,
                            style = TextStyle(
                                fontFamily = islandSans,
                                fontSize = 12.5.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = islandFg.copy(alpha = 0.76f),
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 600,
                                    spacing = MarqueeSpacing(28.dp),
                                    velocity = 34.dp
                                )
                        )
                    }
                }
            }

            // Sisi Kanan: Mini Equalizer / Visualizer + Tombol Tutup ringkas
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DynamicIslandWaveform(
                    isPlaying = isPlaying,
                    accentColor = barColor,
                    barCount = 4,
                    modifier = Modifier.size(width = 24.dp, height = 19.dp)
                )

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(islandFg.copy(alpha = 0.14f))
                        .border(0.75.dp, islandFg.copy(alpha = 0.24f), CircleShape)
                        .clickable { onDismissIsland() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = "Tutup Dynamic Island",
                        tint = islandFg.copy(alpha = 0.88f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Garis progres tipis di bagian bawah kapsul
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 3.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(50))
                .background(islandFg.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                barColor,
                                Color(0xFFE8E8EC)
                            )
                        )
                    )
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DynamicIslandMediumContent(
    title: String,
    artist: String,
    thumbnailUrl: String?,
    isPlaying: Boolean,
    isLiked: Boolean,
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    position: Long,
    duration: Long,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    accentColor: Color,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onCollapseToSmall: () -> Unit,
    onDismissIsland: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onOpenCustomize: () -> Unit,
    lyricLines: List<LiveLine> = emptyList(),
    lyricPositionProvider: (() -> Long)? = null,
    lyricPositionMs: Long = 0L,
) {
    val islandSoft = com.antidop.music.ui.theme.LocalIslandSoft.current
    val islandFg = if (islandSoft) com.antidop.music.ui.theme.SoftPalette.Ink else Color.White
    val islandSans = if (islandSoft) com.antidop.music.ui.theme.SoftSansFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val islandLyricFont = if (islandSoft) com.antidop.music.ui.theme.SoftLyricFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val configuration = LocalConfiguration.current
    val cardWidth = (configuration.screenWidthDp.dp * 0.97f).coerceIn(360.dp, 460.dp)

    val safeDuration = duration.coerceAtLeast(1L)
    val progress = (position.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val visibleAccent = remember(accentColor, islandSoft) {
        if (islandSoft) accentColor.islandSoftAccent() else accentColor
    }

    Box(
        modifier = Modifier
            .width(cardWidth)
            .height(146.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // SISI KIRI (40%): Cover album kotak membulat, judul lagu, nama artis, & kontrol utama (Prev, Play/Pause, Next)
            Column(
                modifier = Modifier
                    .weight(0.43f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenFullPlayer() }
                ) {
                    if (!thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = thumbnailUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        listOf(
                                            Color(0xFFE8E8EC).copy(alpha = 0.72f),
                                            visibleAccent.copy(alpha = 0.60f)
                                        )
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .background(Color(0xFF1B1B21))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(visibleAccent.copy(alpha = 0.24f))
                                .border(1.dp, Color(0xFFE8E8EC).copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.music_note),
                                contentDescription = title,
                                tint = islandFg,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(9.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = islandFg,
                            style = TextStyle(
                                fontFamily = islandSans,
                                fontSize = 15.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = islandFg,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1500,
                                    spacing = MarqueeSpacing(28.dp),
                                    velocity = 26.dp
                                )
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = artist.ifBlank { "Unknown Artist" },
                            color = islandFg.copy(alpha = 0.76f),
                            style = TextStyle(
                                fontFamily = islandSans,
                                fontSize = 13.sp,
                                lineHeight = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = islandFg.copy(alpha = 0.76f),
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Kontrol Utama: Prev, Play/Pause, Next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(islandFg.copy(alpha = 0.10f))
                            .clickable(enabled = canSkipPrevious) { onPrevious() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_previous),
                            contentDescription = "Sebelumnya",
                            tint = if (canSkipPrevious) islandFg else islandFg.copy(alpha = 0.35f),
                            modifier = Modifier.size(23.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = if (islandSoft) 0.85f else 0.28f),
                                        visibleAccent.copy(alpha = if (islandSoft) 0.45f else 0.26f)
                                    )
                                )
                            )
                            .border(
                                width = 1.1.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.85f),
                                        visibleAccent.copy(alpha = 0.72f)
                                    )
                                ),
                                shape = CircleShape
                            )
                            .clickable { onTogglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                            contentDescription = if (isPlaying) "Jeda" else "Putar",
                            tint = islandFg,
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(islandFg.copy(alpha = 0.10f))
                            .clickable(enabled = canSkipNext) { onNext() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_next),
                            contentDescription = "Selanjutnya",
                            tint = if (canSkipNext) islandFg else islandFg.copy(alpha = 0.35f),
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }

            // Garis pemisah vertikal tipis transparan di tengah
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .width(1.dp)
                    .fillMaxHeight(0.82f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                visibleAccent.copy(alpha = 0.36f),
                                Color(0xFFE8E8EC).copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // SISI KANAN (60%): Area lirik tersinkronisasi 2-3 baris dengan highlight baris aktif membungkus rapi
            val effectiveLyricPositionProvider = lyricPositionProvider ?: { lyricPositionMs }
            val activeIdx = rememberIslandActiveLyricIndex(lyricLines, effectiveLyricPositionProvider, isPlaying).coerceAtLeast(0)
            Box(
                modifier = Modifier
                    .weight(0.57f)
                    .fillMaxHeight()
                    .combinedClickable(
                        onClick = onCollapseToSmall,
                        onLongClick = onOpenCustomize
                    )
            ) {
                if (lyricLines.isNotEmpty()) {
                    AnimatedContent(
                        targetState = activeIdx,
                        transitionSpec = {
                            (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 5 })
                                .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 5 })
                        },
                        label = "LandscapeSplitLyrics",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = 26.dp)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.10f to Color.Black,
                                        0.90f to Color.Black,
                                        1f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                    ) { idx ->
                        val prevLine = lyricLines.getOrNull(idx - 1)?.text?.trim().orEmpty()
                        val currentLine = lyricLines.getOrNull(idx)
                        val nextLine = lyricLines.getOrNull(idx + 1)
                        val nextLineText = nextLine?.text?.trim().orEmpty()
                        val next2LineText = lyricLines.getOrNull(idx + 2)?.text?.trim().orEmpty()

                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                        ) {
                            if (prevLine.isNotBlank()) {
                                Text(
                                    text = prevLine,
                                    style = TextStyle(
                                        fontFamily = islandSans,
                                        fontSize = 12.sp,
                                        lineHeight = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = islandFg.copy(alpha = 0.36f),
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (currentLine != null) {
                                IslandKaraokeText(
                                    line = currentLine,
                                    nextStartMs = nextLine?.startMs,
                                    positionProvider = effectiveLyricPositionProvider,
                                    isPlaying = isPlaying,
                                    style = TextStyle(
                                        fontFamily = islandLyricFont,
                                        fontSize = 16.5.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        shadow = if (!islandSoft) {
                                            Shadow(
                                                color = visibleAccent.copy(alpha = 0.58f),
                                                offset = Offset.Zero,
                                                blurRadius = 12f
                                            )
                                        } else null,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    dimAlpha = 0.34f,
                                    brightColor = islandFg,
                                    maxLines = 3,
                                    softWrap = true,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (nextLineText.isNotBlank()) {
                                Text(
                                    text = nextLineText,
                                    style = TextStyle(
                                        fontFamily = islandSans,
                                        fontSize = 12.5.sp,
                                        lineHeight = 15.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = islandFg.copy(alpha = 0.46f),
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (prevLine.isBlank() && next2LineText.isNotBlank()) {
                                Text(
                                    text = next2LineText,
                                    style = TextStyle(
                                        fontFamily = islandSans,
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = islandFg.copy(alpha = 0.30f),
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = 30.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        DynamicIslandWaveform(
                            isPlaying = isPlaying,
                            accentColor = visibleAccent,
                            barCount = 5,
                            modifier = Modifier.size(width = 32.dp, height = 22.dp)
                        )
                        Spacer(modifier = Modifier.height(7.dp))
                        Text(
                            text = "Lirik tidak tersedia",
                            style = TextStyle(
                                fontFamily = islandSans,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = islandFg.copy(alpha = 0.68f),
                                textAlign = TextAlign.Center,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${makeTimeString(position)} / ${makeTimeString(duration)}",
                            style = TextStyle(
                                fontFamily = islandSans,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = visibleAccent.copy(alpha = 0.88f),
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1
                        )
                    }
                }

                // Micro tombol kanan: Tutup & Suka
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(islandFg.copy(alpha = 0.14f))
                            .clickable { onDismissIsland() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = "Tutup Dynamic Island",
                            tint = islandFg.copy(alpha = 0.88f),
                            modifier = Modifier.size(13.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                if (isLiked) Color(0xFFFF4D67).copy(alpha = 0.22f)
                                else islandFg.copy(alpha = 0.10f)
                            )
                            .clickable { onToggleLike() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isLiked) R.drawable.favorite else R.drawable.favorite_border
                            ),
                            contentDescription = "Sukai",
                            tint = if (isLiked) Color(0xFFFF4D67) else islandFg.copy(alpha = 0.76f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Garis progres tipis interaktif di tepi bawah kapsul landscape
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.5.dp)
                .height(10.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekTo((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekTo((frac * safeDuration).toLong())
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(islandFg.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(visibleAccent, Color(0xFFE8E8EC))
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun DynamicIslandWaveform(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 5,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "islandWave")
    val phase1 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar1"
    )
    val phase2 by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar2"
    )
    val phase3 by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(510, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar3"
    )
    val phase4 by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(390, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar4"
    )
    val phase5 by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(460, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar5"
    )

    val phases = listOf(phase1, phase2, phase3, phase4, phase5)

    val islandSoft = com.antidop.music.ui.theme.LocalIslandSoft.current
    val visibleWaveColor = remember(accentColor, islandSoft) {
        // Di tema Soft aksen sudah digelapkan caller; di tema gelap aksen
        // yang terlalu gelap dicerahkan hue-nya sendiri (dulu jadi sky blue).
        if (islandSoft) accentColor else accentColor.islandReadableOnDark()
    }

    Canvas(modifier = modifier) {
        val count = barCount.coerceIn(3, 5)
        val spacing = size.width * 0.11f
        val totalSpacing = spacing * (count - 1)
        val barWidth = ((size.width - totalSpacing) / count).coerceAtLeast(2.4f)

        for (i in 0 until count) {
            val fraction = if (isPlaying) phases[i % phases.size] else 0.34f
            val barHeight = (size.height * fraction).coerceAtLeast(size.height * 0.28f)
            val x = i * (barWidth + spacing)
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = visibleWaveColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable

// ---- Permukaan dialog Dynamic Island: kontras terjamin (teks tidak lagi "nyatu" dengan latar) ----
private fun islandIsNeutralTint(c: Color): Boolean =
    (c.red > 0.9f && c.green > 0.9f && c.blue > 0.9f) || (c.red < 0.3f && c.green < 0.3f && c.blue < 0.35f)

@Composable
private fun Modifier.islandDlgBase(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val soft = com.antidop.music.ui.theme.LocalSoftTheme.current
    val dark = MaterialTheme.colorScheme.surface.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.5f
    val fill = if (soft) (if (dark) Color(0xFF1F2547) else Color(0xFFFFFBF0)) else Color(0xFF0A1222)
    return this.frostedGlassSurface(shape = shape, isHighlighted = true, baseTint = fill)
}

@Composable
private fun Modifier.islandDlgSurface(
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(22.dp),
    isHighlighted: Boolean = false,
    baseTint: Color? = null,
): Modifier {
    val soft = com.antidop.music.ui.theme.LocalSoftTheme.current
    val dark = MaterialTheme.colorScheme.surface.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.5f
    val card = when {
        soft && dark -> Color(0xFF2A3363)
        soft -> Color(0xFFF7F1DF)
        else -> Color(0xFF16233B)
    }
    val mix = baseTint != null && !islandIsNeutralTint(baseTint)
    val fill = if (mix) androidx.compose.ui.graphics.lerp(card, baseTint!!.copy(alpha = 1f), if (isHighlighted) 0.34f else 0.24f) else card
    return this.frostedGlassSurface(shape = shape, isHighlighted = isHighlighted, baseTint = fill)
}

@Composable
fun DynamicIslandSettingsDialog(
    onDismiss: () -> Unit,
) {
    val dlgIsDark = MaterialTheme.colorScheme.surface.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.5f
    val dlgFg = if (com.antidop.music.ui.theme.LocalSoftTheme.current) com.antidop.music.ui.theme.SoftPalette.Ink else Color.White
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val (enabled, onEnabledChange) = rememberPreference(DynamicIslandEnabledKey, defaultValue = false)
    val (autoEnableOnStart, onAutoEnableOnStartChange) = rememberPreference(
        DynamicIslandAutoEnableOnStartKey,
        defaultValue = false
    )
    val (lockscreenLyricsEnabled, _) = rememberPreference(
        LockscreenLyricsEnabledKey,
        defaultValue = false
    )
    val (isDismissed, onDismissedChange) = rememberPreference(
        DynamicIslandDismissedKey,
        defaultValue = false
    )
    val (mode, onModeChange) = rememberEnumPreference(
        DynamicIslandModeKey,
        defaultValue = DynamicIslandMode.KECIL
    )
    val (islandTheme, onIslandThemeChange) = rememberEnumPreference(
        DynamicIslandThemeKey,
        defaultValue = DynamicIslandTheme.LIQUID_GLASS
    )
    val (accentColorInt, onAccentColorChange) = rememberPreference(
        DynamicIslandAccentColorKey,
        defaultValue = 0xFFEDEDF2.toInt()
    )
    val (useDynamicAccent, onUseDynamicAccentChange) = rememberPreference(
        DynamicIslandUseDynamicAccentKey,
        defaultValue = true
    )
    val (bgColorInt, onBgColorChange) = rememberPreference(
        DynamicIslandBgColorKey,
        defaultValue = 0xFF17171C.toInt()
    )
    val (useDynamicBg, onUseDynamicBgChange) = rememberPreference(
        DynamicIslandUseDynamicBgKey,
        defaultValue = true
    )
    val (borderGlow, onBorderGlowChange) = rememberPreference(
        DynamicIslandBorderGlowKey,
        defaultValue = true
    )
    val (blurRadius, onBlurRadiusChange) = rememberPreference(
        DynamicIslandBlurRadiusKey,
        defaultValue = 20
    )
    val (permissionConfirmed, onPermissionConfirmedChange) = rememberPreference(
        DynamicIslandPermissionConfirmedKey,
        defaultValue = false
    )

    var canDrawOverlays by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        )
    }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Settings.canDrawOverlays(context)
                } else {
                    true
                }
                hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                if (canDrawOverlays) {
                    onPermissionConfirmedChange(true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val playerConnection = LocalPlayerConnection.current
    val isMusicPlayingNow =
        (playerConnection?.isPlaying?.collectAsState()?.value == true) &&
            (playerConnection.mediaMetadata.collectAsState().value != null)

    var showPermissionPromptDialog by remember { mutableStateOf(false) }
    var pendingManualActivation by remember { mutableStateOf(false) }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        canDrawOverlays = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
        onPermissionConfirmedChange(true)
        onDismissedChange(false)
        if (pendingManualActivation || isMusicPlayingNow) {
            onEnabledChange(true)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        onPermissionConfirmedChange(true)
        onDismissedChange(false)
        if (pendingManualActivation || isMusicPlayingNow) {
            onEnabledChange(true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            runCatching {
                overlayPermissionLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        "package:${context.packageName}".toUri()
                    )
                )
            }.onFailure {
                runCatching {
                    overlayPermissionLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                }
            }
        }
    }

    val launchOverlaySettings = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                overlayPermissionLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        "package:${context.packageName}".toUri()
                    )
                )
            }.onFailure {
                runCatching {
                    overlayPermissionLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                }
            }
        }
    }

    val previewAccent = Color(accentColorInt)
    val previewBg = Color(bgColorInt)
    val dlgAccentText = if (com.antidop.music.ui.theme.LocalSoftTheme.current) androidx.compose.ui.graphics.lerp(previewAccent, com.antidop.music.ui.theme.SoftPalette.Ink, 0.55f) else previewAccent

    if (showPermissionPromptDialog) {
        Dialog(
            onDismissRequest = { showPermissionPromptDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
        com.antidop.music.ui.theme.SoftLightScope {
            val permDialogShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 400.dp)
                    .clip(permDialogShape)
                    .islandDlgBase(permDialogShape)
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(permDialogShape)
.then(if (com.antidop.music.ui.theme.LocalSoftTheme.current) Modifier.alpha(0f) else Modifier)
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(28.dp)
                            } else {
                                Modifier
                            }
                        )
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    dlgFg.copy(alpha = 0.22f),
                                    previewAccent.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.10f),
                                    dlgFg.copy(alpha = 0.08f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .liquidGlassPill(
                                    shape = CircleShape,
                                    isSelected = true,
                                    accentColor = Color(0xFF1DB954)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.notification),
                                contentDescription = null,
                                tint = Color(0xFF1DB954),
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Izin Dynamic Island",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = dlgFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Muncul di dalam & di luar aplikasi",
                                style = MaterialTheme.typography.bodySmall,
                                color = dlgFg.copy(alpha = 0.72f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Agar Dynamic Island dapat tampil dengan optimal baik di dalam maupun di luar aplikasi, periksa izin berikut:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = dlgFg.copy(alpha = 0.9f)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val permCardShape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(permCardShape)
                            .background(dlgFg.copy(alpha = 0.06f))
                            .islandDlgSurface(
                                shape = permCardShape,
                                isHighlighted = canDrawOverlays,
                                baseTint = if (canDrawOverlays) Color(0xFF1DB954).copy(alpha = 0.12f) else Color(0xFFF59E0B).copy(alpha = 0.12f)
                            )
                            .padding(12.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(if (canDrawOverlays) R.drawable.check else R.drawable.info),
                                    contentDescription = null,
                                    tint = if (canDrawOverlays) Color(0xFF1DB954) else Color(0xFFF59E0B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Tampilkan di Atas Aplikasi Lain",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = dlgFg,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Diperlukan agar kapsul Dynamic Island tetap melayang di layar saat kamu membuka Home atau aplikasi lain.",
                                style = MaterialTheme.typography.bodySmall,
                                color = dlgFg.copy(alpha = 0.72f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                showPermissionPromptDialog = false
                                onPermissionConfirmedChange(true)
                                onDismissedChange(false)
                                if (pendingManualActivation || isMusicPlayingNow) {
                                    onEnabledChange(true)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else if (!canDrawOverlays) {
                                    launchOverlaySettings()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1DB954),
                                contentColor = Color.Black
                            )
                        ) {
                            Text(
                                text = if (!canDrawOverlays) "Berikan Izin Overlay" else "Izinkan & Aktifkan",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        TextButton(
                            onClick = {
                                showPermissionPromptDialog = false
                                onPermissionConfirmedChange(true)
                                onDismissedChange(false)
                                if (pendingManualActivation || isMusicPlayingNow) {
                                    onEnabledChange(true)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "Aktifkan di Dalam Aplikasi Saja",
                                fontWeight = FontWeight.SemiBold,
                                color = dlgFg.copy(alpha = 0.9f),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.antidop.music.ui.theme.SoftLightScope {
        val mainDialogShape = RoundedCornerShape(30.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 440.dp)
                .padding(vertical = 18.dp)
                .clip(mainDialogShape)
                .islandDlgBase(mainDialogShape)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(mainDialogShape)
.then(if (com.antidop.music.ui.theme.LocalSoftTheme.current) Modifier.alpha(0f) else Modifier)
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(blurRadius.dp.coerceIn(16.dp, 36.dp))
                        } else {
                            Modifier
                        }
                    )
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                dlgFg.copy(alpha = 0.24f),
                                previewAccent.copy(alpha = 0.18f),
                                Color.White.copy(alpha = 0.12f),
                                dlgFg.copy(alpha = 0.10f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pengaturan Dynamic Island",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = dlgFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Kapsul musik interaktif • Liquid Glass Vivid",
                            style = MaterialTheme.typography.bodySmall,
                            color = dlgFg.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .liquidGlassPill(
                                shape = CircleShape,
                                isSelected = true,
                                accentColor = previewAccent
                            )
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = "Tutup",
                            tint = dlgFg,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Live Preview Stage
                val previewStageShape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(previewStageShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    dlgFg.copy(alpha = 0.18f),
                                    previewAccent.copy(alpha = 0.22f),
                                    Color.White.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .background(Color(0xFF101014), previewStageShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), previewStageShape)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val effectivePreviewMode = if (mode == DynamicIslandMode.BOLA) DynamicIslandMode.KECIL else mode
                        val previewModeLabel = when (effectivePreviewMode) {
                            DynamicIslandMode.SEDANG -> "EXPANDED • LANDSCAPE SPLIT"
                            else -> "COMPACT • KAPSUL KACA"
                        }
                        val previewThemeLabel = when (islandTheme) {
                            DynamicIslandTheme.NORMAL -> "TEMA NORMAL"
                            DynamicIslandTheme.LIQUID_GLASS -> "TEMA LIQUID GLASS"
                            DynamicIslandTheme.SOFT -> "TEMA PASTEL NOTEBOOK"
                        }
                        Text(
                            text = "PRATINJAU LANGSUNG • $previewModeLabel • $previewThemeLabel",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f),
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val previewShape = RoundedCornerShape(
                            if (effectivePreviewMode == DynamicIslandMode.SEDANG) 24.dp else 50.dp
                        )
                        val isPreviewGlass = islandTheme == DynamicIslandTheme.LIQUID_GLASS
                        val previewCyan = previewAccent
                        Surface(
                            shape = previewShape,
                            color = if (isPreviewGlass) lerp(Color(0xFF0A0A0E), previewBg, 0.82f).copy(alpha = 0.86f) else previewBg,
                            shadowElevation = 12.dp,
                            modifier = Modifier.then(
                                if (isPreviewGlass) {
                                    Modifier
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFFE8E8EC).copy(alpha = 0.16f),
                                                    previewCyan.copy(alpha = 0.16f),
                                                    Color.Transparent
                                                )
                                            ),
                                            shape = previewShape
                                        )
                                        .border(
                                            width = 1.25.dp,
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFFE8E8EC).copy(alpha = 0.82f),
                                                    previewCyan.copy(alpha = 0.72f),
                                                    Color.White.copy(alpha = 0.30f)
                                                )
                                            ),
                                            shape = previewShape
                                        )
                                } else {
                                    Modifier.border(
                                        1.1.dp,
                                        previewCyan.copy(alpha = 0.65f),
                                        previewShape
                                    )
                                }
                            )
                        ) {
                            if (effectivePreviewMode != DynamicIslandMode.SEDANG) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(60.dp)
                                        .clickable { onModeChange(DynamicIslandMode.SEDANG) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 11.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(previewCyan.copy(alpha = 0.26f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.music_note),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Passionfruit",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            KaraokeLine(
                                                text = "Passionate from miles away",
                                                fill = 0.62f,
                                                style = TextStyle(
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                                ),
                                                dimAlpha = 0.44f,
                                                brightColor = Color.White,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Clip
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        DynamicIslandWaveform(
                                            isPlaying = true,
                                            accentColor = previewCyan,
                                            barCount = 4,
                                            modifier = Modifier.size(width = 22.dp, height = 18.dp)
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(118.dp)
                                        .clickable { onModeChange(DynamicIslandMode.KECIL) }
                                        .padding(horizontal = 13.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(0.40f)
                                            .fillMaxHeight(),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(previewCyan.copy(alpha = 0.28f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.music_note),
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(23.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Passionfruit",
                                                    color = Color.White,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Drake",
                                                    color = Color.White.copy(alpha = 0.74f),
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.skip_previous),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.24f))
                                                    .border(1.dp, previewCyan.copy(alpha = 0.75f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.pause),
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            Icon(
                                                painter = painterResource(R.drawable.skip_next),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 9.dp)
                                            .width(1.dp)
                                            .fillMaxHeight(0.82f)
                                            .background(Color.White.copy(alpha = 0.22f))
                                    )

                                    Column(
                                        modifier = Modifier
                                            .weight(0.60f)
                                            .fillMaxHeight(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                                    ) {
                                        Text(
                                            text = "Hold on, hold on, fuck that",
                                            color = Color.White.copy(alpha = 0.36f),
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        KaraokeLine(
                                            text = "Passionate from miles away",
                                            fill = 0.65f,
                                            style = TextStyle(
                                                fontSize = 13.5.sp,
                                                lineHeight = 16.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                                            ),
                                            dimAlpha = 0.50f,
                                            brightColor = Color.White,
                                            maxLines = 2,
                                            softWrap = true,
                                            overflow = TextOverflow.Clip
                                        )
                                        Text(
                                            text = "Passive with the things you say",
                                            color = Color.White.copy(alpha = 0.44f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (enabled && isDismissed) {
                    val restoreShape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .clip(restoreShape)
                            .background(dlgFg.copy(alpha = 0.06f))
                            .islandDlgSurface(
                                shape = restoreShape,
                                isHighlighted = true,
                                baseTint = previewAccent.copy(alpha = 0.2f)
                            )
                            .clickable { onDismissedChange(false) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dynamic Island Disembunyikan",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = dlgFg
                                )
                                Text(
                                    text = "Ketuk untuk menampilkan kembali kapsul di atas layar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dlgFg.copy(alpha = 0.72f)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .liquidGlassPill(
                                        shape = RoundedCornerShape(50),
                                        isSelected = true,
                                        accentColor = previewAccent
                                    )
                                    .clickable { onDismissedChange(false) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Munculkan",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = dlgFg,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Toggles
                val toggleCardShape = RoundedCornerShape(18.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(toggleCardShape)
                        .background(dlgFg.copy(alpha = 0.10f))
                        .islandDlgSurface(
                            shape = toggleCardShape,
                            isHighlighted = true,
                            baseTint = if (enabled || autoEnableOnStart || lockscreenLyricsEnabled) {
                                previewAccent.copy(alpha = 0.16f)
                            } else {
                                dlgFg.copy(alpha = 0.08f)
                            }
                        )
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!enabled) {
                                        pendingManualActivation = true
                                        onDismissedChange(false)
                                        if (!canDrawOverlays || !permissionConfirmed || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission)) {
                                            showPermissionPromptDialog = true
                                        } else {
                                            onEnabledChange(true)
                                        }
                                    } else {
                                        onEnabledChange(false)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Aktifkan Manual",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = dlgFg
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (enabled) {
                                        "Aktif • Tetap tampil saat musik di-pause"
                                    } else {
                                        "Nonaktif • Nyalakan manual atau gunakan Otomatis"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dlgFg.copy(alpha = 0.72f)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = enabled,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable) {
                                        pendingManualActivation = true
                                        onDismissedChange(false)
                                        if (!canDrawOverlays || !permissionConfirmed || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission)) {
                                            showPermissionPromptDialog = true
                                        } else {
                                            onEnabledChange(true)
                                        }
                                    } else {
                                        onEnabledChange(false)
                                    }
                                }
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = dlgFg.copy(alpha = 0.14f)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val nextAuto = !autoEnableOnStart
                                    onAutoEnableOnStartChange(nextAuto)
                                    if (nextAuto) {
                                        pendingManualActivation = false
                                        onDismissedChange(false)
                                        if (!canDrawOverlays || !permissionConfirmed || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission)) {
                                            showPermissionPromptDialog = true
                                        } else {
                                            onEnabledChange(isMusicPlayingNow)
                                        }
                                    } else {
                                        onEnabledChange(false)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Otomatis Saat Memutar Musik",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = dlgFg
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (autoEnableOnStart) {
                                        "Aktif • Muncul otomatis saat musik diputar"
                                    } else {
                                        "Nonaktif • Hanya muncul jika diaktifkan manual"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dlgFg.copy(alpha = 0.72f)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = autoEnableOnStart,
                                onCheckedChange = { nextAuto ->
                                    onAutoEnableOnStartChange(nextAuto)
                                    if (nextAuto) {
                                        pendingManualActivation = false
                                        onDismissedChange(false)
                                        if (!canDrawOverlays || !permissionConfirmed || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission)) {
                                            showPermissionPromptDialog = true
                                        } else {
                                            onEnabledChange(isMusicPlayingNow)
                                        }
                                    } else {
                                        onEnabledChange(false)
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Overlay permission card
                val overlayPermShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(overlayPermShape)
                        .background(dlgFg.copy(alpha = 0.06f))
                        .islandDlgSurface(
                            shape = overlayPermShape,
                            isHighlighted = true,
                            baseTint = if (canDrawOverlays) {
                                Color(0xFF1DB954).copy(alpha = 0.12f)
                            } else {
                                Color(0xFFF59E0B).copy(alpha = 0.16f)
                            }
                        )
                        .clickable {
                            if (!canDrawOverlays) {
                                launchOverlaySettings()
                            } else {
                                showPermissionPromptDialog = true
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(
                                if (canDrawOverlays) R.drawable.check else R.drawable.info
                            ),
                            contentDescription = null,
                            tint = if (canDrawOverlays) Color(0xFF1DB954) else Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (canDrawOverlays) "Izin Overlay Luar Aplikasi" else "Izin Tampil di Atas Aplikasi",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = dlgFg,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (canDrawOverlays) "Aktif" else "Berikan Izin",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (canDrawOverlays) Color(0xFF4ADE80) else Color(0xFFFDE68A)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Mode Selection
                Text(
                    text = "Ukuran & Mode Dynamic Island",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = dlgAccentText
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val modeCardShape = RoundedCornerShape(16.dp)
                    listOf(
                        Triple(DynamicIslandMode.KECIL, "Compact", "Kapsul kaca + lirik"),
                        Triple(DynamicIslandMode.SEDANG, "Expanded", "Landscape split lirik")
                    ).forEach { (itemMode, label, sub) ->
                        val isSel = if (itemMode == DynamicIslandMode.KECIL) {
                            mode == DynamicIslandMode.KECIL || mode == DynamicIslandMode.BOLA
                        } else {
                            mode == itemMode
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(modeCardShape)
                                .background(dlgFg.copy(alpha = if (isSel) 0.12f else 0.05f))
                                .islandDlgSurface(
                                    shape = modeCardShape,
                                    isHighlighted = isSel,
                                    baseTint = if (isSel) previewAccent.copy(alpha = 0.24f) else null
                                )
                                .clickable {
                                    onDismissedChange(false)
                                    onModeChange(itemMode)
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = dlgFg
                                )
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.sp,
                                    color = dlgFg.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Theme Selection
                Text(
                    text = "Tema Dynamic Island",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = dlgAccentText
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val themeCardShape = RoundedCornerShape(16.dp)
                    listOf(
                        Triple(DynamicIslandTheme.NORMAL, "Normal", "Kapsul gelap solid"),
                        Triple(DynamicIslandTheme.LIQUID_GLASS, "Liquid Glass", "Kaca transparan 3D")
                    ).forEach { (tItem, tLabel, tSub) ->
                        val isSel = islandTheme == tItem
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(themeCardShape)
                                .background(dlgFg.copy(alpha = if (isSel) 0.12f else 0.05f))
                                .islandDlgSurface(
                                    shape = themeCardShape,
                                    isHighlighted = isSel,
                                    baseTint = if (isSel) previewAccent.copy(alpha = 0.24f) else null
                                )
                                .clickable { onIslandThemeChange(tItem) }
                                .padding(vertical = 12.dp, horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = tLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = dlgFg
                                )
                                Text(
                                    text = tSub,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.sp,
                                    color = dlgFg.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = islandTheme == DynamicIslandTheme.LIQUID_GLASS) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val blurOptions = listOf(
                            "Halus" to 12,
                            "Sedang" to 20,
                            "Kuat" to 32
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            blurOptions.forEach { (label, radiusVal) ->
                                val selected = abs(blurRadius - radiusVal) <= 4
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .liquidGlassPill(
                                            shape = RoundedCornerShape(12.dp),
                                            isSelected = selected,
                                            accentColor = previewAccent
                                        )
                                        .clickable { onBlurRadiusChange(radiusVal) }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Blur $label",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = dlgFg,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Color Customization Panel
                val colorPanelShape = RoundedCornerShape(18.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(colorPanelShape)
                        .background(dlgFg.copy(alpha = 0.10f))
                        .islandDlgSurface(
                            shape = colorPanelShape,
                            isHighlighted = true,
                            baseTint = previewAccent.copy(alpha = 0.12f)
                        )
                        .padding(14.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Warna Aksen & Latar Sampul",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = dlgAccentText
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUseDynamicAccentChange(!useDynamicAccent) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Aksen otomatis ikuti sampul lagu",
                                style = MaterialTheme.typography.bodyMedium,
                                color = dlgFg.copy(alpha = 0.9f),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = useDynamicAccent,
                                onCheckedChange = onUseDynamicAccentChange
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUseDynamicBgChange(!useDynamicBg) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Latar kaca ikuti warna sampul lagu",
                                style = MaterialTheme.typography.bodyMedium,
                                color = dlgFg.copy(alpha = 0.9f),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = useDynamicBg,
                                onCheckedChange = onUseDynamicBgChange
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DynamicIslandAccentPresets.forEach { preset ->
                                val isSelected = !useDynamicAccent && accentColorInt == preset.colorInt
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable {
                                        onUseDynamicAccentChange(false)
                                        onAccentColorChange(preset.colorInt)
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.colorInt))
                                            .border(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) dlgFg else dlgFg.copy(alpha = 0.25f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                painter = painterResource(R.drawable.check),
                                                contentDescription = null,
                                                tint = Color.Black,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = preset.name.substringBefore(" "),
                                        fontSize = 10.sp,
                                        color = dlgFg.copy(alpha = 0.72f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = dlgFg.copy(alpha = 0.12f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onBorderGlowChange(!borderGlow) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Garis Tepi Berkilau (Border Glow)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = dlgFg
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = borderGlow,
                                onCheckedChange = onBorderGlowChange
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = previewAccent,
                        contentColor = Color.Black
                    )
                ) {
                    Text(
                        text = "Selesai",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun IslandLyricsBlock(
    lines: List<LiveLine>,
    posMs: Long,
    accent: Color,
) {
    val islandSoft = com.antidop.music.ui.theme.LocalIslandSoft.current
    val islandFg = if (islandSoft) com.antidop.music.ui.theme.SoftPalette.Ink else Color.White
    val islandSans = if (islandSoft) com.antidop.music.ui.theme.SoftSansFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val islandLyricFont = if (islandSoft) com.antidop.music.ui.theme.SoftLyricFont else androidx.compose.ui.text.font.FontFamily.SansSerif
    val activeIdx = lines.activeIndexAt(posMs)
    if (activeIdx < 0) return

    val currentLine = lines.getOrNull(activeIdx) ?: return
    val nextLine = lines.getOrNull(activeIdx + 1)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(islandFg.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        KaraokeLine(
            text = currentLine.text,
            fill = currentLine.karaokeFill(posMs, nextLine?.startMs),
            style = TextStyle(
                fontFamily = islandLyricFont,
                fontSize = if (islandSoft) 15.5.sp else 13.5.sp,
                lineHeight = if (islandSoft) 18.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            dimAlpha = 0.45f,
            brightColor = islandFg,
            maxLines = 2
        )

        if (nextLine != null && nextLine.text.isNotBlank()) {
            Text(
                text = nextLine.text,
                color = accent.copy(alpha = 0.72f),
                style = TextStyle(
                    fontFamily = islandSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
