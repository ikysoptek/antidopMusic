/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lockscreen

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.C
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.R
import com.antidop.music.constants.LockScreenShowLyricsKey
import com.antidop.music.constants.LockScreenThemeKey
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.antidop.music.lyrics.LyricsEntry
import com.antidop.music.lyrics.LyricsHelper
import com.antidop.music.lyrics.LiveLine
import com.antidop.music.lyrics.LiveLyricsRepository
import com.antidop.music.lyrics.LiveWord
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.lyrics.WordTimestamp
import com.antidop.music.lyrics.sungCharPosition
import com.antidop.music.lyrics.rememberLyricsClockProvider
import com.antidop.music.lyrics.syncActiveIndex
import com.antidop.music.playback.PlayerConnection
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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
    // Theme layar kunci (video referensi pengguna):
    // 0 Gelap Blur, 1 Cover Besar, 2 Terang Lirik, 3 Krem Klasik,
    // 4 Gelap Lirik Atas, 5 Gradien Biru, 6 Kaca 3D Miring.
    val lockTheme by rememberPreference(LockScreenThemeKey, defaultValue = 0)
    val theme = lockTheme.coerceIn(0, 6)
    val lightTheme = theme == 2 || theme == 3
    val lockInk = if (lightTheme) Color(0xFF1B1712) else Color.White
    // SATU SUMBER LIRIK: lockscreen tidak fetch provider sendiri lagi
    // (dulu default-nya SIMPMUSIC, beda dari pemutar BETTER_LYRICS, dan
    // hasil NOT_FOUND-nya menimpa DB). Lirik datang dari
    // LiveLyricsRepository yang sama dengan Dynamic Island/Ambient, atau
    // entitas DB yang sama persis dengan yang dibaca pemutar utama.
    // Parameter database/lyricsHelper dipertahankan demi signature pemanggil.
    val liveLyrics by LiveLyricsRepository.state.collectAsState()

    val mediaMetadata by (playerConnection?.mediaMetadata
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState()
    val isPlaying by (playerConnection?.isPlaying
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val lyricsEntity by (playerConnection?.currentLyrics
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState(initial = null)
    val currentSong by (playerConnection?.currentSong
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState(initial = null)

    // Real-time clock & Indonesian date
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val activeLocale = remember { Locale.getDefault() }
    val dateText = remember(nowMillis / 60_000L, activeLocale) {
        val raw = SimpleDateFormat("EEEE d MMMM", activeLocale).format(Date(nowMillis))
        raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(activeLocale) else it.toString() }
    }
    val clockText = remember(nowMillis / 1000L, activeLocale) {
        val pattern = if (activeLocale.language.lowercase(Locale.ROOT) in setOf("id", "in")) "HH.mm" else "HH:mm"
        SimpleDateFormat(pattern, activeLocale).format(Date(nowMillis))
    }

    // Posisi untuk progress bar saja (250 ms). Dulu loop per frame menulis
    // state di level layar sehingga SELURUH lockscreen (backdrop blur,
    // LazyColumn lirik, kartu kaca) recompose 60x/detik; sapuan karaoke
    // kini membaca posisi asli player per frame hanya di baris aktif.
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
            delay(if (isPlaying) 250L else 350L)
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
            // Objek baris yang sama persis dengan island/Ambient; rentang
            // karakter kata dibawa lewat hasTrailingSpace hasil pemetaan
            // teks utuh (bukan tebakan spasi antar suku kata).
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
    // Indeks baris aktif DITURUNKAN dari tick posisi, bukan state yang
    // ditulis loop terpisah: loop tick berkunci Unit dan selalu membaca
    // provider/keadaan terbaru, jadi tidak bisa mati/nyangkut ke
    // provider basi saat koneksi/offset/lagu berganti (gejala video:
    // daftar lockscreen diam di satu baris walau lagu jalan + seek,
    // sementara Island bergerak). Tick 32 ms saat berputar; indeks
    // hasil turunan hanya berubah saat baris berganti.
    var lyricTickMs by remember { mutableLongStateOf(lyricPositionProvider()) }
    val isPlayingState = rememberUpdatedState(isPlaying)
    LaunchedEffect(Unit) {
        while (isActive) {
            lyricTickMs = lyricPositionProvider()
            delay(if (isPlayingState.value) 32L else 120L)
        }
    }
    val currentLineIndex = syncedEntries.syncActiveIndex(lyricTickMs)

    // Extract blurred album artwork + ambient color tone
    val defaultLockAmbient = lerp(
        Color(0xFF181A22),
        androidx.compose.material3.MaterialTheme.colorScheme.primary,
        0.28f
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

    val ambientColor by animateColorAsState(
        targetValue = targetAmbientColor,
        animationSpec = tween(durationMillis = 550),
        label = "lockscreenAmbient"
    )

    // Swipe-up-to-unlock interactive translation
    val swipeOffsetY = remember { Animatable(0f) }
    val unlockThresholdPx = with(density) { 105.dp.toPx() }
    val dismissAlpha by remember {
        derivedStateOf {
            (1f - (abs(swipeOffsetY.value) / (unlockThresholdPx * 2.2f))).coerceIn(0.25f, 1f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF141110))
            .pointerInput(Unit) {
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
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            swipeOffsetY.animateTo(0f)
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        coroutineScope.launch {
                            val next = (swipeOffsetY.value + dragAmount).coerceAtMost(24f)
                            swipeOffsetY.snapTo(next)
                        }
                    }
                )
            }
    ) {
        // 1. Dynamic blurred album art backdrop + lush ambient tint scrim
        Crossfade(
            targetState = blurredBackdrop,
            animationSpec = tween(600),
            label = "lockscreenBlurCrossfade"
        ) { bmp ->
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    when (theme) {
                        2 -> Brush.verticalGradient(
                            listOf(Color(0xFFFAFAF7), Color(0xFFF0EEE9))
                        )
                        3 -> Brush.verticalGradient(
                            listOf(Color(0xFFF6EBD8), Color(0xFFEDDCC0))
                        )
                        5 -> Brush.verticalGradient(
                            listOf(
                                lerp(ambientColor, Color(0xFF1D4ED8), 0.55f)
                                    .copy(alpha = 0.94f),
                                Color(0xFF0B1E4B).copy(alpha = 0.96f),
                            )
                        )
                        else -> Brush.verticalGradient(
                            colors = listOf(
                                ambientColor.copy(alpha = 0.72f),
                                ambientColor.copy(alpha = 0.80f),
                                lerp(ambientColor, Color.Black, 0.35f)
                                    .copy(alpha = 0.90f),
                            )
                        )
                    }
                )
        )

        // 2. Foreground interactive lock screen content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = swipeOffsetY.value
                    alpha = dismissAlpha
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Lock icon + Date + Giant Clock
            Icon(
                painter = painterResource(if (isPreviewMode) R.drawable.lock_open else R.drawable.lock),
                contentDescription = "Terkunci",
                tint = lockInk.copy(alpha = 0.92f),
                modifier = Modifier.size(17.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = dateText,
                style = TextStyle(
                    fontFamily = com.antidop.music.ui.theme.LocalResolvedFonts.current.display.fontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = lockInk.copy(alpha = 0.96f),
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.40f),
                        offset = Offset(0f, 2f),
                        blurRadius = 8f
                    )
                ),
                textAlign = TextAlign.Center
            )

            Text(
                text = clockText,
                style = TextStyle(
                    fontFamily = com.antidop.music.ui.theme.LocalResolvedFonts.current.display.fontFamily,
                    fontSize = when (theme) {
                        4 -> 46.sp
                        1 -> 58.sp
                        2, 3 -> 64.sp
                        else -> 84.sp
                    },
                    lineHeight = when (theme) {
                        4 -> 52.sp
                        1 -> 64.sp
                        2, 3 -> 70.sp
                        else -> 90.sp
                    },
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-2.5).sp,
                    color = lockInk,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = if (lightTheme) 0.12f else 0.45f),
                        offset = Offset(0f, 3f),
                        blurRadius = 10f
                    )
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("lockscreen_clock")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Center Karaoke Lyrics / Album Focus Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 540.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Cover per theme: kecil tengah (Gelap Blur/Terang/
                // Krem), besar (Cover Besar); Lirik Atas/Gradien/
                // Kaca 3D tanpa cover di area ini.
                val coverSize = when (theme) {
                    0 -> 118.dp
                    1 -> 238.dp
                    2 -> 92.dp
                    3 -> 168.dp
                    else -> 0.dp
                }
                if (coverSize > 0.dp && !mediaMetadata?.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = mediaMetadata?.thumbnailUrl,
                        contentDescription = mediaMetadata?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(coverSize)
                            .graphicsLayer {
                                if (theme == 1) {
                                    scaleX = 1.04f
                                    scaleY = 1.04f
                                }
                            }
                            .clip(RoundedCornerShape(if (theme == 1) 28.dp else 20.dp))
                            .border(
                                1.dp,
                                lockInk.copy(alpha = 0.25f),
                                RoundedCornerShape(if (theme == 1) 28.dp else 20.dp),
                            ),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(
                            if (theme == 6) {
                                // Kaca 3D Miring: panel lirik gelap
                                // liquid miring perspektif.
                                Modifier
                                    .graphicsLayer {
                                        cameraDistance = 16f * density.density
                                        rotationY = -6f
                                        rotationX = 2f
                                    }
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color(0xFF10141C).copy(alpha = 0.62f),
                                                Color(0xFF0A0D13).copy(alpha = 0.72f),
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp, Color.White.copy(alpha = 0.35f),
                                        RoundedCornerShape(26.dp),
                                    )
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                when {
                    showLyrics && syncedEntries.isNotEmpty() -> {
                        LockScreenKaraokeLyricsList(
                            entries = syncedEntries,
                            currentLineIndex = currentLineIndex,
                            positionProvider = lyricPositionProvider,
                            isPlaying = isPlaying,
                            onSeekToLine = { lineTime ->
                                // Posisi efektif lirik = posisi player + offset,
                                // jadi seek ke baris harus mengurangi offset
                                // (sama seperti permukaan lirik lain).
                                playerConnection?.seekTo(
                                    (lineTime - lyricsOffsetMs).coerceAtLeast(0L)
                                )
                            },
                            ink = lockInk,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    showLyrics && plainLines.isNotEmpty() -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(plainLines) { _, line ->
                                Text(
                                    text = line,
                                    fontSize = 24.sp,
                                    lineHeight = 31.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = lockInk.copy(alpha = 0.80f),
                                )
                            }
                        }
                    }
                    else -> {
                        // Clean album showcase when lyrics are disabled or unavailable
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!mediaMetadata?.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = mediaMetadata?.thumbnailUrl,
                                    contentDescription = mediaMetadata?.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(210.dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.24f),
                                            RoundedCornerShape(26.dp)
                                        )
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    com.antidop.music.ui.component.AntidopLogoBadge(
                                        size = 64.dp,
                                        containerColor = Color(0xFF12151C),
                                        logoTint = com.antidop.music.ui.theme.LocalExtendedThemeColors.current.logoColor,
                                    )
                                    Text(
                                        text = "Putar lagu untuk melihat lirik di layar kunci",
                                        fontSize = 14.sp,
                                        color = Color.White.copy(alpha = 0.65f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
                }
                if (theme == 4 && !mediaMetadata?.thumbnailUrl.isNullOrBlank()) {
                    // Gelap Lirik Atas: cover kecil di bawah lirik,
                    // di atas kartu kontrol.
                    Spacer(modifier = Modifier.height(10.dp))
                    AsyncImage(
                        model = mediaMetadata?.thumbnailUrl,
                        contentDescription = mediaMetadata?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                1.dp, Color.White.copy(alpha = 0.25f),
                                RoundedCornerShape(18.dp),
                            ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. Frosted Glass Player Card
            LockScreenGlassPlayerCard(
                title = mediaMetadata?.title ?: "Tidak Ada Lagu Diputar",
                artist = mediaMetadata?.artists?.joinToString(", ") { it.name }
                    ?.ifBlank { "Antidop" } ?: "Antidop",
                thumbnailUrl = mediaMetadata?.thumbnailUrl,
                isPlaying = isPlaying,
                positionMs = if (isScrubbing && durationMs > 0L) (scrubFraction * durationMs).toLong() else positionMs,
                durationMs = durationMs,
                ambientColor = ambientColor,
                onScrubStart = { fraction ->
                    isScrubbing = true
                    scrubFraction = fraction
                },
                onScrubChange = { fraction ->
                    scrubFraction = fraction
                },
                onScrubEnd = { fraction ->
                    isScrubbing = false
                    if (durationMs > 0L) {
                        val target = (fraction * durationMs).toLong().coerceIn(0L, durationMs)
                        positionMs = target
                        playerConnection?.seekTo(target)
                    }
                },
                onPrevious = { playerConnection?.seekToPrevious() },
                onTogglePlayPause = { playerConnection?.togglePlayPause() },
                onNext = { playerConnection?.seekToNext() },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Watermark kecil, tempat menyesuaikan theme: terang di
            // kiri, Gradien Biru di kanan, sisanya tengah — tidak
            // menimpa lirik/kontrol.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = when (theme) {
                    2, 3 -> Arrangement.Start
                    5 -> Arrangement.End
                    else -> Arrangement.Center
                },
            ) {
                Text(
                    text = "Antidop Musik",
                    modifier = Modifier.testTag("lockscreen_watermark"),
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontFamily = com.antidop.music.ui.theme.SoftDisplayFont,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = lockInk.copy(alpha = 0.55f),
                    ),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 5. Swipe Up to Unlock Prompt & Handle Pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onUnlockRequested
                    )
                    .padding(vertical = 4.dp)
                    .testTag("lockscreen_unlock_prompt"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isPreviewMode) "Geser ke atas atau ketuk untuk menutup" else "Geser ke atas untuk membuka",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = lockInk.copy(alpha = 0.80f),
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .width(128.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(lockInk.copy(alpha = 0.85f))
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun LockScreenKaraokeLyricsList(
    entries: List<LyricsEntry>,
    currentLineIndex: Int,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    onSeekToLine: (Long) -> Unit,
    ink: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val resolvedFonts by com.antidop.music.font.CustomFontManager.resolvedFontsFlow.collectAsState()
    val lyricsFontFamily = resolvedFonts.lyrics.fontFamily
    val listState = rememberLazyListState()

    var lastScrolledIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(currentLineIndex, entries) {
        if (currentLineIndex >= 0 && currentLineIndex < entries.size) {
            // Satu baris sebelumnya tetap terlihat di atas baris aktif.
            val targetIndex = (currentLineIndex - 1).coerceAtLeast(0)
            val jumped = lastScrolledIndex >= 0 &&
                kotlin.math.abs(currentLineIndex - lastScrolledIndex) > 2
            lastScrolledIndex = currentLineIndex
            runCatching {
                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                when {
                    // Seek jauh / baris pertama: snap bersih, jangan
                    // meluncur melewati banyak baris (teks dobel/ghosting).
                    jumped || info == null ->
                        listState.scrollToItem(index = targetIndex, scrollOffset = 0)
                    else -> {
                        val delta = info.offset - listState.layoutInfo.beforeContentPadding
                        if (delta != 0) {
                            listState.animateScrollBy(
                                delta.toFloat(),
                                tween(durationMillis = 420, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                            )
                        }
                    }
                }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        itemsIndexed(entries, key = { index, entry -> "lock-$index-${entry.time}" }) { index, entry ->
            val isActive = index == currentLineIndex
            val nextEntryTime = entries.getOrNull(index + 1)?.time ?: (entry.time + 3600L)

            if (isActive) {
                KaraokeActiveLineText(
                    entry = entry,
                    nextLineTimeMs = nextEntryTime,
                    positionProvider = positionProvider,
                    isPlaying = isPlaying,
                    fontFamily = lyricsFontFamily,
                    ink = ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeekToLine(entry.time) }
                )
            } else {
                val dist = if (currentLineIndex < 0) index else abs(index - currentLineIndex)
                val lineAlpha = when {
                    dist == 1 -> 0.44f
                    dist == 2 -> 0.30f
                    else -> 0.20f
                }
                Text(
                    text = entry.text,
                    style = TextStyle(
                        fontFamily = lyricsFontFamily,
                        // Ukuran sama dengan baris aktif: dulu 27 vs 30sp
                        // membuat tinggi item berubah tiap baris aktif
                        // berganti, daftar melompat dan teks terlihat dobel.
                        fontSize = 28.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink.copy(alpha = lineAlpha),
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.25f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 6f
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeekToLine(entry.time) }
                )
            }
        }
    }
}

/** Warnai [text] sampai fraksi [frac]; karakter batas dicampur warnanya agar sapuan tidak "melompat". */
private fun androidx.compose.ui.text.AnnotatedString.Builder.appendSweep(
    text: String,
    frac: Float,
    bright: Color,
    muted: Color,
) {
    val exact = text.length * frac.coerceIn(0f, 1f)
    val whole = exact.toInt().coerceIn(0, text.length)
    if (whole > 0) withStyle(SpanStyle(color = bright)) { append(text.substring(0, whole)) }
    if (whole < text.length) {
        val part = exact - whole
        withStyle(SpanStyle(color = androidx.compose.ui.graphics.lerp(muted, bright, part))) {
            append(text[whole].toString())
        }
        if (whole + 1 < text.length) withStyle(SpanStyle(color = muted)) { append(text.substring(whole + 1)) }
    }
}

@Composable
private fun KaraokeActiveLineText(
    entry: LyricsEntry,
    nextLineTimeMs: Long,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    fontFamily: FontFamily = FontFamily.Default,
    ink: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    // Theme terang: baris aktif hitam pekat; gelap: highlight tema.
    val activeBright = if (ink == Color.White) {
        com.antidop.music.ui.theme.LocalExtendedThemeColors.current.lyricsActiveHighlight
    } else {
        ink
    }
    val activeMuted = ink.copy(alpha = 0.40f)

    // Baris yang sama dalam bentuk LiveLine: timing token dipetakan ke
    // rentang karakter teks baris UTUH. Dulu teks dibangun ulang dengan
    // menggabung token + spasi (hasTrailingSpace), yang memisah suku kata
    // jadi "Se a kan ber la gu" walau teks baris aslinya bersih.
    val liveLine = remember(entry) {
        val words = entry.words.orEmpty().filter { it.text.isNotBlank() }
        val ranges = LyricsUtils.wordCharRanges(entry.text, words.map { it.text.trim() })
        LiveLine(
            startMs = entry.time,
            endMs = entry.endTime,
            text = entry.text,
            words = words.mapIndexed { i, w ->
                LiveWord(
                    text = w.text.trim(),
                    startMs = (w.startTime * 1000.0).toLong(),
                    endMs = (w.endTime * 1000.0).toLong(),
                    charStart = ranges.getOrNull(i)?.first ?: -1,
                    charEnd = ranges.getOrNull(i)?.last ?: -1,
                )
            },
        )
    }

    // Clock per frame hanya di baris aktif ini (kuantisasi 16 ms), membaca
    // posisi asli player + offset: highlight kata berjalan rapat mengikuti
    // nyanyian, beku saat pause/buffering, lompat bersih saat seek.
    var posMs by remember(entry) { mutableLongStateOf(positionProvider()) }
    val isPlayingUpdated = rememberUpdatedState(isPlaying)
    LaunchedEffect(entry, positionProvider) {
        // Delay-based, bukan withFrameMillis: frame clock bisa berhenti
        // di layar kunci (doze/refresh diturunkan) dan highlight membeku
        // walau lagu jalan. 32 ms cukup rapat untuk sapuan kata.
        while (isActive) {
            val pos = positionProvider()
            if (pos != posMs) posMs = pos
            delay(if (isPlayingUpdated.value) 32L else 120L)
        }
    }

    val annotated = remember(liveLine, posMs, nextLineTimeMs, activeBright) {
        val sung = liveLine.sungCharPosition(posMs, nextLineTimeMs)
        buildAnnotatedString {
            appendSweep(liveLine.text, sung / liveLine.text.length.coerceAtLeast(1), activeBright, activeMuted)
        }
    }

    Text(
        text = annotated,
        style = TextStyle(
            fontFamily = fontFamily,
            fontSize = 28.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.ExtraBold,
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.35f),
                offset = Offset(0f, 2f),
                blurRadius = 10f
            )
        ),
        modifier = modifier
    )
}

@Composable
private fun LockScreenGlassPlayerCard(
    title: String,
    artist: String,
    thumbnailUrl: String?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    ambientColor: Color,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(28.dp)
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        lerp(ambientColor, Color.Black, 0.38f).copy(alpha = 0.52f),
                        lerp(ambientColor, Color.Black, 0.56f).copy(alpha = 0.64f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        Color.White.copy(alpha = 0.14f)
                    )
                ),
                shape = cardShape
            )
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Artwork + Title & Artist
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (!thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    com.antidop.music.ui.component.AntidopLogo(
                        tint = com.antidop.music.ui.theme.LocalExtendedThemeColors.current.logoColor,
                        backgroundForContrast = Color(0xFF141820),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee()
                )
                Text(
                    text = artist,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Sleek Interactive Progress Bar + Timestamps
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            LockScreenProgressBar(
                progress = progress,
                onScrubStart = onScrubStart,
                onScrubChange = onScrubChange,
                onScrubEnd = onScrubEnd,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatLockScreenTime(positionMs),
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.78f),
                        fontFeatureSettings = "tnum",
                    )
                )
                Text(
                    text = if (durationMs > 0L) "-${formatLockScreenTime(remainingMs)}" else "-0:00",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.78f),
                        fontFeatureSettings = "tnum",
                    )
                )
            }
        }

        // Transport Controls: Previous / Play-Pause / Next
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, color = Color.White),
                        onClick = onPrevious
                    )
                    .testTag("lockscreen_prev_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_previous),
                    contentDescription = "Sebelumnya",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, color = Color.White),
                        onClick = onTogglePlayPause
                    )
                    .testTag("lockscreen_play_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, color = Color.White),
                        onClick = onNext
                    )
                    .testTag("lockscreen_next_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_next),
                    contentDescription = "Berikutnya",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Composable
private fun LockScreenProgressBar(
    progress: Float,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var localFraction by remember { mutableFloatStateOf(progress) }
    var dragging by remember { mutableStateOf(false) }

    val displayedFraction = if (dragging) localFraction else progress

    BoxWithConstraints(
        modifier = modifier
            .height(22.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onScrubEnd(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        localFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrubStart(localFraction)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        localFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrubChange(localFraction)
                    },
                    onDragEnd = {
                        dragging = false
                        onScrubEnd(localFraction)
                    },
                    onDragCancel = {
                        dragging = false
                        onScrubEnd(localFraction)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (dragging) 7.dp else 5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.24f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(displayedFraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.94f))
            )
        }
    }
}

private fun formatLockScreenTime(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

/**
 * Lightweight 2-pass separable box blur on a small downscaled bitmap (72x72) so the ambient
 * backdrop looks smooth on all Android API levels without heavy GPU/RenderScript overhead.
 */
private fun fastLockScreenBoxBlur(src: Bitmap, radius: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= 1 || h <= 1 || radius <= 0) return src
    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)

    repeat(2) {
        // Horizontal pass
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
                temp[rowOffset + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
        // Vertical pass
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
                pixels[y * w + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, w, 0, 0, w, h)
    }
}
