/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.datastore.preferences.core.edit
import androidx.media3.common.Player
import androidx.media3.datasource.cache.SimpleCache
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.AudioStyleMode
import com.antidop.music.constants.AudioStyleModeKey
import com.antidop.music.constants.VideoLyricsCardStyle
import com.antidop.music.constants.VideoLyricsCardStyleKey
import com.antidop.music.constants.VideoLyricsEffectStyle
import com.antidop.music.constants.VideoLyricsEffectStyleKey
import com.antidop.music.constants.VideoLyricsFloatAnimation
import com.antidop.music.constants.VideoLyricsFloatAnimationKey
import com.antidop.music.constants.VideoLyricsHideInactiveKey
import com.antidop.music.constants.VideoLyricsJedagJedugKey
import com.antidop.music.constants.VideoLyricsShowUpcomingKey
import com.antidop.music.constants.VideoLyricsSnowKey
import com.antidop.music.constants.VideoLyricsWaveAmplitudePercentKey
import com.antidop.music.constants.VideoLyricsWaveSpeedPercentKey
import androidx.compose.ui.platform.testTag
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.lyrics.LyricsEntry
import kotlinx.coroutines.CancellationException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.graphics.asImageBitmap
import com.antidop.music.eq.data.EQProfileRepository
import com.antidop.music.lyricvideo.AudioAmplitudeAnalyzer
import com.antidop.music.lyricvideo.CyberOrbitStyleRenderer
import com.antidop.music.lyricvideo.LyricVideoRenderer
import com.antidop.music.lyricvideo.LyricVideoShareUtils
import com.antidop.music.lyricvideo.QrBarcodeGenerator
import com.antidop.music.models.MediaMetadata
import com.antidop.music.tools.AudioSegment
import com.antidop.music.tools.LyricTiming
import com.antidop.music.tools.MotionAssets
import com.antidop.music.tools.MotionExporter
import com.antidop.music.tools.MotionPainter
import com.antidop.music.tools.MotionParams
import com.antidop.music.tools.MotionStyle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.antidop.music.playback.audio.SilenceDetectorAudioProcessor
import com.antidop.music.playback.queues.ListQueue
import com.antidop.music.utils.ShareUtils
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class LyricVideoDuration(val seconds: Int, val label: String, val desc: String) {
    FIFTEEN(15, "15 Detik", "Instagram Story / WA Status"),
    THIRTY(30, "30 Detik", "Reels / Status Panjang"),
    SIXTY(60, "60 Detik", "TikTok / Video Pendek"),
    FULL(-1, "Lagu Penuh", "Seluruh Durasi Lagu")
}


// ---------------------------------------------------------------------------
// Identitas visual Studio Video Lirik Antidop: navy kartu pengaturan aplikasi
// (#0C0F16 / #171C26) + aksen merah-hitam, menggantikan tema cyan bawaan.
// Hanya chrome UI studio; pratinjau dan mesin render tidak disentuh.
// ---------------------------------------------------------------------------
private object AntidopStudio {
    val Accent = Color(0xFFFF2438)
    val AccentDeep = Color(0xFFB30D24)
    val AccentDark = Color(0xFF5C0714)
    val Success = Color(0xFF1E9E52)
    val Gradient = Brush.horizontalGradient(listOf(Accent, AccentDeep, AccentDark))
    val BarGradient = Brush.verticalGradient(listOf(Accent, AccentDark))
}

@Composable
private fun studioIsDark(): Boolean =
    MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
private fun studioBg(): Color =
    if (studioIsDark()) Color(0xFF0C0F16) else Color(0xFFF4F6F9)

@Composable
private fun studioCard(): Color =
    if (studioIsDark()) Color(0xFF171C26) else Color.White

@Composable
private fun studioCardAlt(): Color =
    if (studioIsDark()) Color(0xFF1F2634) else Color(0xFFE9EEF5)

@Composable
private fun studioStroke(): Color =
    if (studioIsDark()) Color.White.copy(alpha = 0.09f) else Color(0xFF0C0F16).copy(alpha = 0.10f)

@Composable
private fun studioText(): Color =
    if (studioIsDark()) Color.White else Color(0xFF141A26)

@Composable
private fun studioMuted(): Color =
    if (studioIsDark()) Color(0xFF9AA6B8) else Color(0xFF5B6B82)

@Composable
private fun studioAccentSoft(): Color =
    if (studioIsDark()) Color(0xFF3D0E18) else Color(0xFFFFE1E5)

@Composable
private fun studioOnAccentSoft(): Color =
    if (studioIsDark()) Color(0xFFFFC2C9) else Color(0xFFB30D24)

@Composable
private fun antidopSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = AntidopStudio.Accent,
    checkedBorderColor = AntidopStudio.Accent,
    uncheckedThumbColor = studioMuted(),
    uncheckedTrackColor = studioCardAlt(),
    uncheckedBorderColor = studioStroke()
)

@Composable
private fun antidopSliderColors() = SliderDefaults.colors(
    thumbColor = AntidopStudio.Accent,
    activeTrackColor = AntidopStudio.Accent,
    inactiveTrackColor = studioStroke()
)

// Kepala seksi bernomor: pill gradasi merah + judul + garis penutup.
@Composable
private fun AntidopSectionHeader(
    number: String,
    title: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(AntidopStudio.Gradient)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = studioText(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(studioStroke())
        )
    }
}

// Sub-kepala panel: batang merah vertikal + judul.
@Composable
private fun AntidopSubHeader(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(AntidopStudio.BarGradient)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = studioText()
        )
    }
}

@Composable
private fun AntidopGroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = studioMuted()
    )
}

// Tanda pilih radio/check Antidop: lingkaran gradasi merah + centang putih.
@Composable
private fun AntidopSelectMark(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .then(
                if (selected) {
                    Modifier.background(AntidopStudio.Gradient)
                } else {
                    Modifier.background(studioCardAlt())
                }
            )
            .border(
                1.dp,
                if (selected) AntidopStudio.Accent else studioStroke(),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.check),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
fun LyricVideoCreationDialog(
    mediaMetadata: MediaMetadata,
    lyrics: List<LyricsEntry>?,
    currentPlaybackPositionMs: Long = 0L,
    onDismiss: () -> Unit,
    initialStartTimeSec: Float? = null,
    initialEndTimeSec: Float? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val playerConnection = LocalPlayerConnection.current
    val downloadCache: SimpleCache? = playerConnection?.service?.downloadCache
    val playerCache: SimpleCache? = playerConnection?.service?.playerCache

    val songDurationSec = mediaMetadata.duration.takeIf { it > 0 } ?: 180
    val artistNames = remember(mediaMetadata.artists) {
        mediaMetadata.artists.joinToString { it.name }.ifBlank { "Antidop Musik" }
    }

    val currentSongEntity by (playerConnection?.currentSong ?: kotlinx.coroutines.flow.MutableStateFlow(null)).collectAsState(initial = null)
    val activeAudioStyle by (playerConnection?.service?.audioStyleMode ?: kotlinx.coroutines.flow.MutableStateFlow(AudioStyleMode.NORMAL)).collectAsState()
    val activeEqSummary = remember { EQProfileRepository.getActiveEqSummaryLabel(context) }
    val activeEqTag = remember { EQProfileRepository.buildActiveEqCacheTag(context) }
    val songLyricsOffsetMs = (currentSongEntity?.song?.lyricsOffset ?: 0).toLong()

    // Strictly exclude any translations or secondary lines from VideoLyrics, and apply song's lyricsOffset
    val videoLyricsOnly = remember(lyrics, songLyricsOffsetMs) {
        lyrics?.map { entry ->
            val primaryLine = entry.text.lineSequence().firstOrNull()?.trim() ?: entry.text
            val shiftedTime = (entry.time - songLyricsOffsetMs).coerceAtLeast(0L)
            val offsetSec = songLyricsOffsetMs / 1000.0
            val shiftedWords = entry.words?.map { w ->
                w.copy(
                    startTime = (w.startTime - offsetSec).coerceAtLeast(0.0),
                    endTime = (w.endTime - offsetSec).coerceAtLeast(0.05)
                )
            }
            entry.copy(
                time = shiftedTime,
                text = primaryLine,
                words = shiftedWords,
                translatedTextFlow = kotlinx.coroutines.flow.MutableStateFlow(null),
                romanizedTextFlow = kotlinx.coroutines.flow.MutableStateFlow(null)
            )
        }
    }

    val offsetStartSec = songLyricsOffsetMs / 1000f
    val initialStartSec = (initialStartTimeSec?.let { it - offsetStartSec }
        ?: (currentPlaybackPositionMs / 1000f).coerceAtMost(maxOf(0f, songDurationSec.toFloat() - 30f)))
        .coerceIn(0f, maxOf(0f, songDurationSec.toFloat() - 3f))
    val initialEndSec = minOf(
        songDurationSec.toFloat(),
        initialEndTimeSec?.let { it - offsetStartSec } ?: (initialStartSec + 30f)
    )

    var startTimeSec by remember { mutableFloatStateOf(initialStartSec) }
    var endTimeSec by remember { mutableFloatStateOf(initialEndSec) }

    var isGenerating by remember { mutableStateOf(false) }
    var currentStage by remember { mutableStateOf("Menyiapkan...") }
    var currentProgress by remember { mutableFloatStateOf(0f) }
    var generatedVideoFile by remember { mutableStateOf<File?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var isAudioPreviewPlaying by remember { mutableStateOf(false) }
    var cardStyle by rememberEnumPreference(VideoLyricsCardStyleKey, VideoLyricsCardStyle.CYBER_ORBIT)
    var effectStyle by rememberEnumPreference(VideoLyricsEffectStyleKey, VideoLyricsEffectStyle.KINETIC_SHAKE)
    var floatAnimation by rememberEnumPreference(VideoLyricsFloatAnimationKey, VideoLyricsFloatAnimation.AUTO_CINEMATIC)
    var hideInactiveLyrics by rememberPreference(VideoLyricsHideInactiveKey, defaultValue = false)
    var jedagJedugEnabled by rememberPreference(VideoLyricsJedagJedugKey, defaultValue = true)
    var snowEnabled by rememberPreference(VideoLyricsSnowKey, defaultValue = false)
    var waveAmplitudePercent by rememberPreference(VideoLyricsWaveAmplitudePercentKey, defaultValue = 100)
    var waveSpeedPercent by rememberPreference(VideoLyricsWaveSpeedPercentKey, defaultValue = 100)

    // --- Opsi Code Studio, kini inline di sheet yang sama saat gaya LyricsCode dipilih ---
    // Dulu state ini hidup di halaman terpisah MotionPosterScreen (codeOnly = true) yang dibuka
    // dari sheet; sekarang panelnya expand di dalam sheet dan Mulai Render menjalankan render
    // yang sama persis (MotionExporter + MotionParams style CODE) dengan opsi di bawah ini.
    // Mulai/Durasi/Rentang memakai startTimeSec/endTimeSec yang sama dengan gaya lain.
    var codeWideRatio by remember { mutableStateOf(true) }
    var codeTheme by remember { mutableStateOf(0) }
    var codeKeySound by remember { mutableStateOf(true) }
    var codeTitle by remember { mutableStateOf(mediaMetadata.title) }
    var codeArtist by remember { mutableStateOf(artistNames) }
    var codeMediaId by remember { mutableStateOf<String?>(mediaMetadata.id) }
    var codeAudioUri by remember { mutableStateOf<Uri?>(null) }
    var codeCover by remember { mutableStateOf<Bitmap?>(null) }
    var codeLyrics by remember {
        mutableStateOf(
            (lyrics ?: emptyList())
                .filter { it.text.isNotBlank() && !it.isInstrumental }
                .map { it.time to it.text }
        )
    }
    var codeTotalMs by remember { mutableLongStateOf(songDurationSec.toLong() * 1000L) }
    var codeHd by remember { mutableStateOf(true) }
    var codeStatus by remember { mutableStateOf<String?>(null) }
    var codeShowSongSearch by remember { mutableStateOf(false) }
    var codeSongQuery by remember { mutableStateOf("") }
    var codeSongSearching by remember { mutableStateOf(false) }
    var codeSongResults by remember {
        mutableStateOf<List<com.antidop.innertube.models.SongItem>>(emptyList())
    }

    // Terapkan rentang klip Code Studio ke start/end bersama, selalu di dalam durasi lagu terpilih.
    fun codeApplyRange(newStartSec: Float, newDurSec: Float) {
        val totalSecF = (codeTotalMs / 1000f).coerceAtLeast(1f)
        val dur = newDurSec.coerceIn(1f, totalSecF)
        val start = newStartSec.coerceIn(0f, (totalSecF - dur).coerceAtLeast(0f))
        startTimeSec = start
        endTimeSec = start + dur
    }

    // Ganti lagu dari file HP (sama seperti tombol "File HP" di halaman Code Studio lama).
    val codeAudioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                codeAudioUri = uri
                codeMediaId = null
                val meta = withContext(Dispatchers.IO) {
                    try {
                        val retriever = android.media.MediaMetadataRetriever()
                        retriever.setDataSource(context, uri)
                        val fileTitle = retriever.extractMetadata(
                            android.media.MediaMetadataRetriever.METADATA_KEY_TITLE
                        )
                        val fileArtist = retriever.extractMetadata(
                            android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST
                        )
                        val embedded = retriever.embeddedPicture?.let { picture ->
                            BitmapFactory.decodeByteArray(picture, 0, picture.size)
                        }
                        retriever.release()
                        Triple(fileTitle, fileArtist, embedded)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    }
                }
                meta?.first?.let { codeTitle = it }
                meta?.second?.let { codeArtist = it }
                if (meta != null) codeCover = meta.third
                val durationMs = AudioSegment.durationMs(context, uri)
                if (durationMs > 0L) {
                    val keepDurSec = (endTimeSec - startTimeSec).coerceAtLeast(3f)
                    codeTotalMs = durationMs
                    codeApplyRange(0f, keepDurSec)
                }
            }
        }
    }

    // Setelah "Ganti lagu" rentang bisa melebihi durasi lagu asal; jepit lagi saat pindah
    // ke gaya lain agar RangeSlider & render gaya lain tetap memakai rentang yang valid.
    LaunchedEffect(cardStyle) {
        if (cardStyle != VideoLyricsCardStyle.LYRICS_CODE) {
            val maxSec = songDurationSec.toFloat()
            if (endTimeSec > maxSec || startTimeSec >= maxSec) {
                val dur = (endTimeSec - startTimeSec)
                    .coerceIn(minOf(3f, maxSec), maxSec)
                startTimeSec = startTimeSec.coerceIn(0f, (maxSec - dur).coerceAtLeast(0f))
                endTimeSec = startTimeSec + dur
            }
        }
    }

    // Live 16:9 canvas preview state
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val caseBitmap = remember {
        try {
            BitmapFactory.decodeResource(context.resources, R.drawable.lyric_video_cd_case)
        } catch (_: Exception) {
            null
        }
    }
    val activeIconRes = com.antidop.music.ui.theme.AntidopThemeRuntimeState.activeIconDrawableRes
    val activeCustomIcon = com.antidop.music.ui.theme.AntidopThemeRuntimeState.customIconUri
    val activeLogoMode = com.antidop.music.ui.theme.AntidopThemeRuntimeState.logoColorMode
    val activeCustomLogoCol = com.antidop.music.ui.theme.AntidopThemeRuntimeState.customLogoColor
    val appLogoBitmap = remember(activeIconRes, activeCustomIcon, activeLogoMode, activeCustomLogoCol) {
        com.antidop.music.ui.component.loadTintedAntidopLogoBitmap(
            context = context,
            sizePx = 128,
            backgroundForContrast = Color(0xFF0A1622),
            followThemeTint = false,
        )
    }

    LaunchedEffect(mediaMetadata.thumbnailUrl) {
        coverBitmap = LyricVideoShareUtils.loadCoverBitmap(context, mediaMetadata.thumbnailUrl)
    }

    val previewRenderer = remember(caseBitmap, appLogoBitmap, artistNames) {
        val handle = if (artistNames.startsWith("@")) artistNames else "@$artistNames"
        LyricVideoRenderer(
            width = 1280,
            height = 720,
            caseBitmap = caseBitmap,
            appLogoBitmap = appLogoBitmap,
            brandText = "@AntidopMusic",
            artistHandle = handle,
        )
    }

    LaunchedEffect(coverBitmap) {
        previewRenderer.setCoverBitmap(coverBitmap)
    }

    // For Cyber Orbit HUD style, the user's chosen `startTimeSec` is the exact moment the 3D Player Card appears.
    // The 1.6s HUD Radar Intro before the card pulls audio from before `startTimeSec` and adds to the total duration.
    val userStartMs = (startTimeSec * 1000L).toLong()
    val userEndMs = (endTimeSec * 1000L).toLong().coerceAtLeast(userStartMs + 1000L)
    val preCardIntroMs = if (cardStyle == VideoLyricsCardStyle.CYBER_ORBIT) {
        minOf(CyberOrbitStyleRenderer.PRE_CARD_INTRO_DURATION_MS, userStartMs)
    } else {
        0L
    }
    val effectiveClipStartMs = (userStartMs - preCardIntroMs).coerceAtLeast(0L)
    val effectiveClipEndMs = if (cardStyle == VideoLyricsCardStyle.CYBER_ORBIT &&
        userStartMs < CyberOrbitStyleRenderer.PRE_CARD_INTRO_DURATION_MS
    ) {
        minOf(
            songDurationSec.toLong() * 1000L,
            userEndMs + (CyberOrbitStyleRenderer.PRE_CARD_INTRO_DURATION_MS - preCardIntroMs)
        )
    } else {
        userEndMs
    }
    val effectiveClipDurationMs = (effectiveClipEndMs - effectiveClipStartMs).coerceAtLeast(1000L)

    // Real-audio sub-bass amplitudes pre-analyzed for 100% bass-accurate live preview
    var previewAmplitudes by remember { mutableStateOf<FloatArray?>(null) }

    LaunchedEffect(mediaMetadata.id, effectiveClipStartMs, effectiveClipDurationMs, activeAudioStyle, activeEqTag, cardStyle) {
        // Pratinjau LyricsCode digambar MotionPainter (render Code Studio), bukan amplitudo ini.
        if (cardStyle == VideoLyricsCardStyle.LYRICS_CODE) return@LaunchedEffect
        val startMs = effectiveClipStartMs
        val durMs = effectiveClipDurationMs
        previewRenderer.clipStartTimeMs = startMs
        // Debounce slider drag slightly before analyzing audio segment
        delay(220L)
        withContext(Dispatchers.Default) {
            try {
                val clipFile = LyricVideoShareUtils.resolveAudioClip(
                    context = context,
                    mediaId = mediaMetadata.id,
                    startTimeMs = startMs,
                    durationMs = durMs,
                    downloadCache = downloadCache,
                    playerCache = playerCache,
                    audioStyleMode = activeAudioStyle,
                    onProgress = null
                )
                val analyzed = AudioAmplitudeAnalyzer.analyzeAmplitudes(
                    audioFile = clipFile,
                    fps = 30,
                    totalDurationMs = durMs
                )
                if (analyzed.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        previewAmplitudes = analyzed
                    }
                }
            } catch (_: Exception) {
                // Keep procedural fallback if offline/stream not yet cached
            }
        }
    }

    var previewClockMs by remember { mutableLongStateOf(effectiveClipStartMs) }

    LaunchedEffect(effectiveClipStartMs, effectiveClipEndMs, isAudioPreviewPlaying, isGenerating, activeAudioStyle) {
        if (!isAudioPreviewPlaying && !isGenerating) {
            val startMs = effectiveClipStartMs
            val endMs = effectiveClipEndMs.coerceAtLeast(startMs + 3000L)
            previewClockMs = startMs
            val stepMs = (33f * activeAudioStyle.speed).toLong().coerceAtLeast(10L)
            while (!isAudioPreviewPlaying && !isGenerating) {
                delay(33L)
                val next = previewClockMs + stepMs
                previewClockMs = if (next >= endMs) startMs else next
            }
        }
    }

    LaunchedEffect(isAudioPreviewPlaying, effectiveClipStartMs, effectiveClipEndMs) {
        if (isAudioPreviewPlaying) {
            val startMs = effectiveClipStartMs
            val endMs = effectiveClipEndMs
            delay(100L)
            while (isAudioPreviewPlaying) {
                val player = playerConnection?.player ?: break
                val current = player.currentPosition
                previewClockMs = current.coerceAtLeast(startMs)

                if ((player.playbackState == Player.STATE_READY && current >= endMs && current >= startMs) ||
                    player.playbackState == Player.STATE_ENDED
                ) {
                    player.pause()
                    isAudioPreviewPlaying = false
                    previewClockMs = startMs
                    break
                }

                if (!player.playWhenReady && player.playbackState != Player.STATE_BUFFERING) {
                    isAudioPreviewPlaying = false
                    break
                }
                delay(33L)
            }
        }
    }

    DisposableEffect(previewRenderer) {
        onDispose {
            if (isAudioPreviewPlaying) {
                playerConnection?.player?.pause()
            }
            previewRenderer.release()
        }
    }

    fun formatTime(sec: Float): String {
        val totalSec = sec.toInt().coerceAtLeast(0)
        return "%02d:%02d".format(totalSec / 60, totalSec % 60)
    }

    // Sampul untuk pratinjau/render LyricsCode: sampul lagu asal hanya selama lagu belum diganti.
    val codeEffectiveCover = if (codeMediaId == mediaMetadata.id && codeAudioUri == null) {
        codeCover ?: coverBitmap
    } else {
        codeCover
    }

    Dialog(
        onDismissRequest = {
            if (!isGenerating) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isGenerating,
            dismissOnClickOutside = !isGenerating,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = 820.dp)
                    .clip(RoundedCornerShape(30.dp)),
                shape = RoundedCornerShape(30.dp),
                colors = CardDefaults.cardColors(
                    containerColor = studioBg()
                ),
                border = BorderStroke(1.dp, studioStroke()),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Garis aksen merah-hitam + drag handle sheet Antidop.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(AntidopStudio.Gradient)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(studioStroke())
                        )
                    }

                    // --- HEADER STUDIO ANTIDOP ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(AntidopStudio.BarGradient)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Lyric Video Studio", "Studio Video Lirik"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = studioText(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isGenerating) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(studioCardAlt())
                                    .border(1.dp, studioStroke(), CircleShape)
                                    .clickable { onDismiss() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"),
                                    tint = studioText(),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Strip lagu: sampul + judul/artis + gaya audio & EQ aktif.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(studioCard())
                            .border(1.dp, studioStroke(), RoundedCornerShape(18.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(studioAccentSoft()),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!mediaMetadata.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = mediaMetadata.thumbnailUrl,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.movie),
                                    contentDescription = null,
                                    tint = AntidopStudio.Accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mediaMetadata.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = studioText(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = artistNames,
                                style = MaterialTheme.typography.bodySmall,
                                color = studioMuted(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (activeAudioStyle != AudioStyleMode.NORMAL) {
                                    studioAccentSoft()
                                } else {
                                    studioCardAlt()
                                }
                            ) {
                                Text(
                                    text = activeAudioStyle.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeAudioStyle != AudioStyleMode.NORMAL) {
                                        studioOnAccentSoft()
                                    } else {
                                        studioMuted()
                                    },
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (!activeEqSummary.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = studioCardAlt()
                                ) {
                                    Text(
                                        text = activeEqSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = studioMuted(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (generatedVideoFile != null) {
                        // --- STATE 3: COMPLETED ---
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(studioAccentSoft()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.check),
                                    contentDescription = null,
                                    tint = AntidopStudio.Accent,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized("Lyric Video Ready!", "Video Lirik Siap!"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized(
                                    "720p HD Resolution • ${(effectiveClipDurationMs / 1000f).roundToInt().coerceAtLeast(1)} sec",
                                    "Resolusi 720p HD • ${(effectiveClipDurationMs / 1000f).roundToInt().coerceAtLeast(1)} detik"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = studioMuted(),
                                textAlign = TextAlign.Center
                            )

                            var isSavedToGallery by remember { mutableStateOf(false) }
                            var isUploadingTempLink by remember { mutableStateOf(false) }
                            var uploadedTempUrl by remember { mutableStateOf<String?>(null) }
                            var tempUploadError by remember { mutableStateOf<String?>(null) }
                            var isTempLinkCopied by remember { mutableStateOf(false) }

                            fun copyTempUrlToClipboard(url: String) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Link Video Lirik", url))
                                isTempLinkCopied = true
                                Toast.makeText(
                                    context,
                                    "Link Temp Files berhasil disalin!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            LaunchedEffect(generatedVideoFile) {
                                val fileToUpload = generatedVideoFile ?: return@LaunchedEffect
                                if (uploadedTempUrl == null && !isUploadingTempLink) {
                                    isUploadingTempLink = true
                                    tempUploadError = null
                                    val uploadRes = LyricVideoShareUtils.uploadVideoToTempFiles(fileToUpload)
                                    isUploadingTempLink = false
                                    if (uploadRes.isSuccess) {
                                        uploadedTempUrl = uploadRes.getOrNull()
                                    } else {
                                        tempUploadError = uploadRes.exceptionOrNull()?.message ?: "Gagal mengunggah link sementara"
                                    }
                                }
                            }

                            Spacer(Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val uri = LyricVideoShareUtils.saveVideoToGallery(
                                            context = context,
                                            videoFile = generatedVideoFile!!,
                                            songTitle = mediaMetadata.title,
                                            songArtist = artistNames
                                        )
                                        if (uri != null) {
                                            isSavedToGallery = true
                                            Toast.makeText(
                                                context,
                                                "Tersimpan di Galeri (Movies/Antidop Musik)",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Gagal menyimpan video ke Galeri",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSavedToGallery) {
                                            AntidopStudio.Success
                                        } else {
                                            AntidopStudio.Accent
                                        }
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(if (isSavedToGallery) R.drawable.check else R.drawable.download),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isSavedToGallery) {
                                            com.antidop.music.utils.AppLocaleManager.localized("Saved", "Tersimpan")
                                        } else {
                                            com.antidop.music.utils.AppLocaleManager.localized("Save Gallery", "Simpan Galeri")
                                        },
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = {
                                        val currentUrl = uploadedTempUrl
                                        if (currentUrl != null) {
                                            copyTempUrlToClipboard(currentUrl)
                                        } else if (!isUploadingTempLink) {
                                            val fileToUpload = generatedVideoFile ?: return@Button
                                            isUploadingTempLink = true
                                            tempUploadError = null
                                            scope.launch {
                                                val uploadRes = LyricVideoShareUtils.uploadVideoToTempFiles(fileToUpload)
                                                isUploadingTempLink = false
                                                val newUrl = uploadRes.getOrNull()
                                                if (newUrl != null) {
                                                    uploadedTempUrl = newUrl
                                                    copyTempUrlToClipboard(newUrl)
                                                } else {
                                                    val msg = uploadRes.exceptionOrNull()?.message ?: "Gagal mengunggah ke Temp Files"
                                                    tempUploadError = msg
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Sedang mengunggah ke Temp Files, mohon tunggu...",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_temp_link_button"),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isTempLinkCopied) {
                                            AntidopStudio.Success
                                        } else {
                                            studioCardAlt()
                                        },
                                        contentColor = if (isTempLinkCopied) {
                                            Color.White
                                        } else {
                                            studioText()
                                        }
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(if (isTempLinkCopied) R.drawable.check else R.drawable.link),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isUploadingTempLink -> "Upload Link..."
                                            isTempLinkCopied -> com.antidop.music.utils.AppLocaleManager.localized("Link Copied", "Link Disalin")
                                            else -> com.antidop.music.utils.AppLocaleManager.localized("Copy Link", "Salin Link")
                                        },
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // --- TEMP FILES LINK & BARCODE / QR CODE SECTION ---
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("temp_link_barcode_card"),
                                shape = RoundedCornerShape(18.dp),
                                color = studioCard(),
                                border = BorderStroke(1.dp, studioStroke())
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.link),
                                            contentDescription = null,
                                            tint = AntidopStudio.Accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Barcode & Link Video (filebin.net)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = studioText()
                                        )
                                    }

                                    when {
                                        isUploadingTempLink -> {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.75f)
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(3.dp)),
                                                color = AntidopStudio.Accent,
                                                trackColor = studioCardAlt()
                                            )
                                            Text(
                                                text = "Mengunggah video ke filebin.net untuk membuat link & barcode...",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioMuted(),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        uploadedTempUrl != null -> {
                                            val activeUrl = uploadedTempUrl!!
                                            val qrBitmap = remember(activeUrl) {
                                                QrBarcodeGenerator.generateQrCodeBitmap(activeUrl, pixelSize = 480)
                                            }
                                            val barcode1dBitmap = remember(activeUrl) {
                                                QrBarcodeGenerator.generateCode128Bitmap(activeUrl, widthPx = 640, heightPx = 120)
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(18.dp),
                                                color = Color.White,
                                                border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.1f))
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Image(
                                                        bitmap = qrBitmap.asImageBitmap(),
                                                        contentDescription = "QR Barcode Link Video",
                                                        modifier = Modifier.size(148.dp)
                                                    )
                                                    Image(
                                                        bitmap = barcode1dBitmap.asImageBitmap(),
                                                        contentDescription = "Barcode 1D Link Video",
                                                        modifier = Modifier
                                                            .width(210.dp)
                                                            .height(42.dp),
                                                        contentScale = ContentScale.FillBounds
                                                    )
                                                }
                                            }

                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { copyTempUrlToClipboard(activeUrl) },
                                                shape = RoundedCornerShape(12.dp),
                                                color = studioCardAlt()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = activeUrl,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = AntidopStudio.Accent,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = if (isTempLinkCopied) "Tersalin" else "Salin",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = studioText()
                                                    )
                                                }
                                            }
                                        }
                                        else -> {
                                            Text(
                                                text = tempUploadError ?: "Ketuk tombol Salin Link di atas untuk mengunggah & membuat barcode.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioMuted(),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(16.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = studioStroke()
                                )
                                Text(
                                    text = "  Bagikan Langsung  ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioMuted()
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = studioStroke()
                                )
                            }

                            Spacer(Modifier.height(14.dp))

                            val platforms = listOf(
                                SharePlatformItem(ShareUtils.SharePlatform.WHATSAPP, R.drawable.whatsapp, studioText()),
                                SharePlatformItem(ShareUtils.SharePlatform.INSTAGRAM, R.drawable.instagram, studioText()),
                                SharePlatformItem(ShareUtils.SharePlatform.TIKTOK, R.drawable.tiktok, studioText()),
                                SharePlatformItem(ShareUtils.SharePlatform.X, R.drawable.x_logo, studioText()),
                                SharePlatformItem(ShareUtils.SharePlatform.TELEGRAM, R.drawable.telegram, studioText()),
                                SharePlatformItem(ShareUtils.SharePlatform.GENERIC, R.drawable.share, AntidopStudio.Accent)
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                platforms.chunked(3).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { p ->
                                            PlatformGridTile(
                                                item = p,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    LyricVideoShareUtils.shareLyricVideo(
                                                        context,
                                                        generatedVideoFile!!,
                                                        mediaMetadata.title,
                                                        artistNames,
                                                        p.platform
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        generatedVideoFile = null
                                        isGenerating = false
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, studioStroke()),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = studioMuted()
                                    )
                                ) {
                                    Text(com.antidop.music.utils.AppLocaleManager.localized("Edit Again", "Edit Ulang"))
                                }
                                Button(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AntidopStudio.Accent,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text(
                                        com.antidop.music.utils.AppLocaleManager.localized("Done", "Selesai"),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else if (isGenerating) {
                        // --- STATE 2: GENERATING PROGRESS ---
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Lightweight 16:9 rendering preview card (avoids concurrent 1280x720 canvas drawing while encoder runs)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF0B0E17))
                                    .border(
                                        width = 1.dp,
                                        color = AntidopStudio.Accent.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(20.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!mediaMetadata.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = mediaMetadata.thumbnailUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                        alpha = 0.30f
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.45f))
                                )
                                Column(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(studioAccentSoft()),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!mediaMetadata.thumbnailUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = mediaMetadata.thumbnailUrl,
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(R.drawable.movie),
                                                contentDescription = null,
                                                tint = studioOnAccentSoft(),
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = mediaMetadata.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    val effectLabel = when (effectStyle) {
                                        VideoLyricsEffectStyle.KINETIC_SHAKE -> "Kinetic Shake"
                                        VideoLyricsEffectStyle.SMOOTH_FLOAT -> "3D Smooth Float (${floatAnimation.displayName})"
                                        VideoLyricsEffectStyle.STATIC_CLASSIC -> "Klasik Statis"
                                    }
                                    val cardLabel = when (cardStyle) {
                                        VideoLyricsCardStyle.KASET -> "CD Kaset"
                                        VideoLyricsCardStyle.NORMAL -> "Kartu Album"
                                        VideoLyricsCardStyle.LYRICS_CODE -> "LyricsCode Style"
                                        VideoLyricsCardStyle.CYBER_ORBIT -> "Cyber Orbit HUD"
                                        VideoLyricsCardStyle.GOOGLE_LYRICS -> "Google Lyrics Style"
                                        VideoLyricsCardStyle.TERMINAL_V2 -> "Terminal V2"
                                        VideoLyricsCardStyle.RAIN_LYRICS -> "Bunga Lyrics"
                                        VideoLyricsCardStyle.POSTER_MOTION -> "Poster Bergerak"
                                        VideoLyricsCardStyle.KINETIC -> "Kinetic Typography"
                                    }
                                    val renderStyleSummary = when (cardStyle) {
                                        VideoLyricsCardStyle.LYRICS_CODE -> "LyricsCode • " + when {
                                            codeTheme == 0 -> "Neon Code Cyber"
                                            codeTheme == 1 -> "Neon Code Warm"
                                            codeTheme == 2 -> "Pastel Light"
                                            codeTheme == 3 -> "Dark Neon Glow"
                                            codeTheme == MotionParams.AMBER_CODE_3D -> "Code 3D Amber Gold"
                                            codeTheme == MotionParams.ANTIDOP_CYAN_3D -> "Code 3D Antidop Cyan"
                                            codeTheme == MotionParams.SAKURA_SYNTH_3D -> "Code 3D Sakura Synth"
                                            else -> "JS Live Typing"
                                        } + if (codeWideRatio) " • 16:9" else " • 9:16"
                                        VideoLyricsCardStyle.CYBER_ORBIT -> "Cyber Orbit HUD • 3D Grid & RGB Glitch"
                                        VideoLyricsCardStyle.GOOGLE_LYRICS,
                                        VideoLyricsCardStyle.TERMINAL_V2,
                                        VideoLyricsCardStyle.RAIN_LYRICS,
                                        VideoLyricsCardStyle.POSTER_MOTION,
                                        VideoLyricsCardStyle.KINETIC -> cardLabel
                                        else -> "$effectLabel • $cardLabel"
                                    }
                                    Text(
                                        text = renderStyleSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = currentStage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = studioText(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = studioAccentSoft()
                                ) {
                                    Text(
                                        text = "${(currentProgress * 100).toInt().coerceIn(0, 100)}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = studioOnAccentSoft(),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            LinearProgressIndicator(
                                progress = { currentProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = AntidopStudio.Accent,
                                trackColor = studioCardAlt()
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                text = if (cardStyle == VideoLyricsCardStyle.LYRICS_CODE) {
                                    "Merender LyricsCode ${if (codeHd) "1080p" else "720p"} " +
                                        "${if (codeWideRatio) "16:9" else "9:16"} secara lokal di " +
                                        "perangkat Anda. Jangan tutup aplikasi."
                                } else {
                                    "Merender video 720p HD secara lokal di perangkat Anda. Mohon tunggu sebentar..."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = studioMuted(),
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        // --- STATE 1: STUDIO EDITOR & OPTIONS ---
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // 01. Pratinjau inline. LyricsCode memakai pratinjau Code Studio
                            // (MotionPainter); gaya lain pratinjau 16:9 yang sama.
                            AntidopSectionHeader(
                                "01",
                                com.antidop.music.utils.AppLocaleManager.localized("Preview", "Pratinjau")
                            )
                            if (cardStyle == VideoLyricsCardStyle.LYRICS_CODE) {
                                CodeStudioInlinePreview(
                                    wideRatio = codeWideRatio,
                                    codeTheme = codeTheme,
                                    keySound = codeKeySound,
                                    title = codeTitle,
                                    artist = codeArtist,
                                    lyrics = codeLyrics,
                                    cover = codeEffectiveCover,
                                    startMs = (startTimeSec * 1000f).toLong().coerceAtLeast(0L),
                                    durMs = ((endTimeSec - startTimeSec) * 1000f).toLong()
                                        .coerceAtLeast(1000L),
                                    totalMs = codeTotalMs,
                                    previewTimeMs = previewClockMs
                                )
                            } else {
                            LyricVideoLivePreview(
                                renderer = previewRenderer,
                                cardStyle = cardStyle,
                                effectStyle = effectStyle,
                                floatAnimation = floatAnimation,
                                hideInactiveLyrics = hideInactiveLyrics,
                                jedagJedugEnabled = jedagJedugEnabled,
                                snowEnabled = snowEnabled,
                                waveAmplitudeScale = waveAmplitudePercent / 100f,
                                waveSpeedScale = waveSpeedPercent / 100f,
                                clipStartMs = effectiveClipStartMs,
                                previewTimeMs = previewClockMs,
                                previewAmplitudes = previewAmplitudes,
                                isPlaying = isAudioPreviewPlaying,
                                lyrics = videoLyricsOnly,
                                songTitle = mediaMetadata.title,
                                songArtist = artistNames,
                                onTogglePlay = {
                                    val player = playerConnection?.player
                                    if (player != null) {
                                        if (isAudioPreviewPlaying) {
                                            player.pause()
                                            isAudioPreviewPlaying = false
                                        } else {
                                            if (player.currentMediaItem?.mediaId != mediaMetadata.id) {
                                                playerConnection.playQueue(
                                                    ListQueue(
                                                        title = mediaMetadata.title,
                                                        items = listOf(mediaMetadata.toMediaItem())
                                                    )
                                                )
                                            }
                                            player.seekTo(effectiveClipStartMs)
                                            player.play()
                                            isAudioPreviewPlaying = true
                                        }
                                    }
                                }
                            )
                            }

                            // 2. Gaya Tampilan & Efek Animasi Video
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AntidopSectionHeader(
                                    "02",
                                    com.antidop.music.utils.AppLocaleManager.localized("Display Style", "Gaya Tampilan")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StyleOptionCard(
                                        title = "Kaset CD",
                                        subtitle = "Piringan Berputar",
                                        iconRes = R.drawable.album,
                                        selected = cardStyle == VideoLyricsCardStyle.KASET,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            cardStyle = VideoLyricsCardStyle.KASET
                                            scope.launch {
                                                context.dataStore.edit {
                                                    it[VideoLyricsCardStyleKey] = VideoLyricsCardStyle.KASET.name
                                                }
                                            }
                                        }
                                    )
                                    StyleOptionCard(
                                        title = "Normal",
                                        subtitle = "Sampul Persegi",
                                        iconRes = R.drawable.music_note,
                                        selected = cardStyle == VideoLyricsCardStyle.NORMAL,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            cardStyle = VideoLyricsCardStyle.NORMAL
                                            scope.launch {
                                                context.dataStore.edit {
                                                    it[VideoLyricsCardStyleKey] = VideoLyricsCardStyle.NORMAL.name
                                                }
                                            }
                                        }
                                    )
                                }

                                // Pilihan Style Baru: LyricsCode Style
                                val isLyricsCodeSelected = cardStyle == VideoLyricsCardStyle.LYRICS_CODE
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .testTag("style_lyrics_code_card")
                                        .clickable {
                                            cardStyle = VideoLyricsCardStyle.LYRICS_CODE
                                            scope.launch {
                                                context.dataStore.edit {
                                                    it[VideoLyricsCardStyleKey] = VideoLyricsCardStyle.LYRICS_CODE.name
                                                }
                                            }
                                        },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isLyricsCodeSelected) {
                                        studioAccentSoft()
                                    } else {
                                        studioCard()
                                    },
                                    border = BorderStroke(
                                        width = if (isLyricsCodeSelected) 1.6.dp else 1.dp,
                                        color = if (isLyricsCodeSelected) {
                                            AntidopStudio.Accent
                                        } else {
                                            studioStroke()
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .then(
                                                    if (isLyricsCodeSelected) {
                                                        Modifier.background(AntidopStudio.Gradient)
                                                    } else {
                                                        Modifier.background(studioCardAlt())
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_code),
                                                contentDescription = "LyricsCode Style",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "LyricsCode Style",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = studioText(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "JS Live Typing",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioMuted(),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        AntidopSelectMark(isLyricsCodeSelected)
                                    }
                                }

                                // Opsi Code Studio expand inline di sheet ini (bukan halaman/dialog
                                // terpisah). Semua state di panel ini diteruskan ke render yang sama
                                // seperti halaman Code Studio lama saat Mulai Render ditekan.
                                if (isLyricsCodeSelected) {
                                    val isCode3D = codeTheme == MotionParams.AMBER_CODE_3D ||
                                        codeTheme == MotionParams.ANTIDOP_CYAN_3D ||
                                        codeTheme == MotionParams.SAKURA_SYNTH_3D
                                    val codeDurSecF = (endTimeSec - startTimeSec).coerceAtLeast(1f)
                                    val codeMaxStartSec = ((codeTotalMs / 1000f) - codeDurSecF)
                                        .coerceAtLeast(0.1f)
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(20.dp),
                                        color = studioCard()
                                            .copy(alpha = 0.45f),
                                        border = BorderStroke(
                                            1.dp,
                                            AntidopStudio.Accent.copy(alpha = 0.35f)
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            AntidopSubHeader("Opsi Code Studio")

                                            AntidopGroupLabel("Lagu")
                                            // Ganti lagu: cari di Antidop Musik (inline) atau file HP.
                                            Row(
                                                modifier = Modifier.horizontalScroll(
                                                    rememberScrollState()
                                                ),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                CodeOptionChip(
                                                    label = if (codeAudioUri == null &&
                                                        codeMediaId == null
                                                    ) {
                                                        "Pilih lagu"
                                                    } else {
                                                        "Ganti lagu"
                                                    },
                                                    selected = codeShowSongSearch,
                                                    onClick = {
                                                        codeShowSongSearch = !codeShowSongSearch
                                                    }
                                                )
                                                CodeOptionChip(
                                                    label = "File HP",
                                                    selected = false,
                                                    onClick = { codeAudioPicker.launch("audio/*") }
                                                )
                                            }
                                            if (codeShowSongSearch) {
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(
                                                                    studioCardAlt()
                                                                )
                                                                .border(
                                                                    1.dp,
                                                                    MaterialTheme.colorScheme
                                                                        .outlineVariant
                                                                        .copy(alpha = 0.5f),
                                                                    RoundedCornerShape(12.dp)
                                                                )
                                                                .padding(
                                                                    horizontal = 12.dp,
                                                                    vertical = 10.dp
                                                                )
                                                        ) {
                                                            if (codeSongQuery.isEmpty()) {
                                                                Text(
                                                                    text = "Ketik judul / artis...",
                                                                    style = MaterialTheme.typography
                                                                        .bodyMedium,
                                                                    color = MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                                )
                                                            }
                                                            BasicTextField(
                                                                value = codeSongQuery,
                                                                onValueChange = { codeSongQuery = it },
                                                                singleLine = true,
                                                                textStyle = TextStyle(
                                                                    color = MaterialTheme.colorScheme
                                                                        .onSurface,
                                                                    fontSize = 14.sp
                                                                ),
                                                                cursorBrush = SolidColor(
                                                                    AntidopStudio.Accent
                                                                ),
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                        CodeOptionChip(
                                                            label = if (codeSongSearching) {
                                                                "..."
                                                            } else {
                                                                "Cari"
                                                            },
                                                            selected = true,
                                                            onClick = {
                                                                val query = codeSongQuery.trim()
                                                                if (query.isNotEmpty() &&
                                                                    !codeSongSearching
                                                                ) {
                                                                    codeSongSearching = true
                                                                    scope.launch {
                                                                        codeSongResults = try {
                                                                            withContext(Dispatchers.IO) {
                                                                                com.antidop.innertube.YouTube
                                                                                    .search(
                                                                                        query,
                                                                                        com.antidop.innertube
                                                                                            .YouTube.SearchFilter
                                                                                            .FILTER_SONG
                                                                                    )
                                                                                    .getOrNull()?.items
                                                                                    ?.filterIsInstance<
                                                                                        com.antidop.innertube
                                                                                            .models.SongItem
                                                                                        >()
                                                                                    .orEmpty()
                                                                            }
                                                                        } catch (ce: CancellationException) {
                                                                            throw ce
                                                                        } catch (_: Exception) {
                                                                            emptyList()
                                                                        }
                                                                        codeSongSearching = false
                                                                    }
                                                                }
                                                            }
                                                        )
                                                    }
                                                    codeSongResults.take(8).forEach { item ->
                                                        val artName = item.artists
                                                            .joinToString(", ") { it.name }
                                                            .ifBlank { "Artis" }
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(
                                                                    studioCardAlt()
                                                                        .copy(alpha = 0.8f)
                                                                )
                                                                .clickable {
                                                                    val keepDurSec =
                                                                        (endTimeSec - startTimeSec)
                                                                            .coerceAtLeast(3f)
                                                                    codeMediaId = item.id
                                                                    codeAudioUri = null
                                                                    codeTitle = item.title
                                                                    codeArtist = artName
                                                                    codeCover = null
                                                                    codeTotalMs =
                                                                        ((item.duration ?: 180)
                                                                            .toLong() * 1000L)
                                                                            .coerceAtLeast(30_000L)
                                                                    codeApplyRange(0f, keepDurSec)
                                                                    codeShowSongSearch = false
                                                                    codeStatus =
                                                                        "Memuat sampul & lirik tersinkron…"
                                                                    scope.launch {
                                                                        val thumb = item.thumbnail
                                                                        if (thumb.isNotBlank()) {
                                                                            val fetchedCover = try {
                                                                                withContext(Dispatchers.IO) {
                                                                                    java.net.URL(thumb)
                                                                                        .openStream()
                                                                                        .use { stream ->
                                                                                            BitmapFactory
                                                                                                .decodeStream(stream)
                                                                                        }
                                                                                }
                                                                            } catch (ce: CancellationException) {
                                                                                throw ce
                                                                            } catch (_: Exception) {
                                                                                null
                                                                            }
                                                                            if (fetchedCover != null) {
                                                                                codeCover = fetchedCover
                                                                            }
                                                                        }
                                                                        val fetchedLyrics = try {
                                                                            withContext(Dispatchers.IO) {
                                                                                val raw = com.antidop.music
                                                                                    .lyrics
                                                                                    .LrcLibLyricsProvider
                                                                                    .getLyrics(
                                                                                        item.id,
                                                                                        item.title,
                                                                                        artName,
                                                                                        item.duration ?: 180,
                                                                                        null
                                                                                    )
                                                                                    .getOrNull().orEmpty()
                                                                                com.antidop.music.lyrics
                                                                                    .LyricsUtils
                                                                                    .parseLyrics(raw)
                                                                                    .filter {
                                                                                        it.text.isNotBlank() &&
                                                                                            !it.isInstrumental
                                                                                    }
                                                                                    .map { it.time to it.text }
                                                                            }
                                                                        } catch (ce: CancellationException) {
                                                                            throw ce
                                                                        } catch (_: Exception) {
                                                                            emptyList()
                                                                        }
                                                                        codeLyrics = fetchedLyrics
                                                                        codeStatus =
                                                                            if (fetchedLyrics.isNotEmpty()) {
                                                                                "Lagu & ${fetchedLyrics.size} baris lirik siap!"
                                                                            } else {
                                                                                "Lagu siap (lirik tersinkron tidak ditemukan)."
                                                                            }
                                                                    }
                                                                }
                                                                .padding(
                                                                    horizontal = 10.dp,
                                                                    vertical = 8.dp
                                                                )
                                                        ) {
                                                            Text(
                                                                text = item.title,
                                                                style = MaterialTheme.typography
                                                                    .bodyMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.colorScheme
                                                                    .onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = artName,
                                                                style = MaterialTheme.typography
                                                                    .bodySmall,
                                                                color = MaterialTheme.colorScheme
                                                                    .onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            AntidopGroupLabel("Rasio, tema & suara ketik")
                                            // Rasio + tema + suara ketik (sama seperti Code Studio lama).
                                            Row(
                                                modifier = Modifier.horizontalScroll(
                                                    rememberScrollState()
                                                ),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                CodeOptionChip(
                                                    "16:9 Layar Lebar", codeWideRatio
                                                ) { codeWideRatio = true }
                                                CodeOptionChip(
                                                    "9:16 Vertikal", !codeWideRatio
                                                ) { codeWideRatio = false }
                                                CodeOptionChip(
                                                    "Neon Code", codeTheme <= 1
                                                ) { if (codeTheme > 1) codeTheme = 0 }
                                                CodeOptionChip(
                                                    "Pastel Light", codeTheme == 2
                                                ) { codeTheme = 2 }
                                                CodeOptionChip(
                                                    "Dark Neon Glow", codeTheme == 3
                                                ) { codeTheme = 3 }
                                                CodeOptionChip("Code 3D", isCode3D) {
                                                    if (!isCode3D) {
                                                        codeTheme = MotionParams.AMBER_CODE_3D
                                                    }
                                                }
                                                CodeOptionChip(
                                                    "JS Live Typing",
                                                    codeTheme == MotionParams.JS_LIVE_TYPING
                                                ) {
                                                    codeTheme = MotionParams.JS_LIVE_TYPING
                                                    codeWideRatio = false
                                                }
                                                CodeOptionChip(
                                                    if (codeKeySound) {
                                                        "Suara Ketik: ON"
                                                    } else {
                                                        "Suara Ketik: OFF"
                                                    },
                                                    codeKeySound
                                                ) { codeKeySound = !codeKeySound }
                                            }
                                            if (codeTheme <= 1) {
                                                Row(
                                                    modifier = Modifier.horizontalScroll(
                                                        rememberScrollState()
                                                    ),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CodeOptionChip(
                                                        "Varian: Cyber", codeTheme == 0
                                                    ) { codeTheme = 0 }
                                                    CodeOptionChip(
                                                        "Varian: Warm", codeTheme == 1
                                                    ) { codeTheme = 1 }
                                                }
                                            }
                                            if (isCode3D) {
                                                Row(
                                                    modifier = Modifier.horizontalScroll(
                                                        rememberScrollState()
                                                    ),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CodeOptionChip(
                                                        "Amber Gold",
                                                        codeTheme == MotionParams.AMBER_CODE_3D
                                                    ) { codeTheme = MotionParams.AMBER_CODE_3D }
                                                    CodeOptionChip(
                                                        "Antidop Cyan",
                                                        codeTheme == MotionParams.ANTIDOP_CYAN_3D
                                                    ) { codeTheme = MotionParams.ANTIDOP_CYAN_3D }
                                                    CodeOptionChip(
                                                        "Sakura Synth",
                                                        codeTheme == MotionParams.SAKURA_SYNTH_3D
                                                    ) { codeTheme = MotionParams.SAKURA_SYNTH_3D }
                                                }
                                            }

                                            CodeOptionField("Judul", codeTitle) { codeTitle = it }
                                            CodeOptionField("Artis", codeArtist) { codeArtist = it }

                                            // Pilih Rentang Lirik (Mulai → Sampai) per baris lirik.
                                            if (codeLyrics.isNotEmpty()) {
                                                val startIdx = codeLyrics.indexOfLast {
                                                    it.first <= (startTimeSec * 1000f).toLong() + 300L
                                                }.coerceAtLeast(0)
                                                val endIdx = codeLyrics.indexOfLast {
                                                    it.first <= (endTimeSec * 1000f).toLong()
                                                }.coerceAtLeast(startIdx)
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    AntidopSubHeader("Pilih Rentang Lirik (Mulai → Sampai)")
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        CodeOptionChip("◀", false) {
                                                            val prev = (startIdx - 1).coerceAtLeast(0)
                                                            codeApplyRange(
                                                                codeLyrics[prev].first / 1000f,
                                                                codeDurSecF
                                                            )
                                                        }
                                                        Text(
                                                            text = "Mulai #${startIdx + 1}: " +
                                                                codeLyrics[startIdx].second.take(28),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = studioText(),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        CodeOptionChip("▶", false) {
                                                            val next = (startIdx + 1)
                                                                .coerceAtMost(codeLyrics.lastIndex)
                                                            codeApplyRange(
                                                                codeLyrics[next].first / 1000f,
                                                                codeDurSecF
                                                            )
                                                        }
                                                    }
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        CodeOptionChip("◀", false) {
                                                            val prev = (endIdx - 1)
                                                                .coerceAtLeast(startIdx)
                                                            val targetEndSec =
                                                                (codeLyrics.getOrNull(prev + 1)?.first
                                                                    ?: (codeLyrics[prev].first + 3500L)) / 1000f
                                                            codeApplyRange(
                                                                startTimeSec,
                                                                (targetEndSec - startTimeSec)
                                                                    .coerceIn(4f, 60f)
                                                            )
                                                        }
                                                        Text(
                                                            text = "Sampai #${endIdx + 1}: " +
                                                                codeLyrics[endIdx].second.take(28),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme
                                                                .onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        CodeOptionChip("▶", false) {
                                                            val next = (endIdx + 1)
                                                                .coerceAtMost(codeLyrics.lastIndex)
                                                            val targetEndSec =
                                                                (codeLyrics.getOrNull(next + 1)?.first
                                                                    ?: (codeLyrics[next].first + 3500L)) / 1000f
                                                            codeApplyRange(
                                                                startTimeSec,
                                                                (targetEndSec - startTimeSec)
                                                                    .coerceIn(4f, 60f)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            CodeOptionSlider(
                                                label = "Mulai",
                                                value = startTimeSec,
                                                min = 0f,
                                                max = codeMaxStartSec,
                                                shown = "${startTimeSec.toInt()} dtk"
                                            ) { codeApplyRange(it, codeDurSecF) }
                                            CodeOptionSlider(
                                                label = "Durasi",
                                                value = codeDurSecF,
                                                min = 3f,
                                                max = (codeTotalMs / 1000f).coerceAtLeast(4f),
                                                shown = "${codeDurSecF.toInt()} dtk"
                                            ) { codeApplyRange(startTimeSec, it) }

                                            // Kualitas render.
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                AntidopSubHeader("Kualitas render")
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CodeOptionChip("Cepat 720p", !codeHd) {
                                                        codeHd = false
                                                    }
                                                    CodeOptionChip("HD 1080p", codeHd) {
                                                        codeHd = true
                                                    }
                                                }
                                                Text(
                                                    text = if (codeHd) {
                                                        "HD: lebih tajam, kira-kira 2–4 menit " +
                                                            "(tergantung HP). Jangan tutup aplikasi."
                                                    } else {
                                                        "Cepat: kira-kira 1–2 menit. " +
                                                            "Jangan tutup aplikasi saat merender."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = studioMuted()
                                                )
                                            }

                                            codeStatus?.let { statusText ->
                                                Text(
                                                    text = statusText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = studioMuted()
                                                )
                                            }
                                            if (codeAudioUri == null && codeMediaId == null) {
                                                Text(
                                                    text = "Tanpa lagu: video dibuat bisu.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = studioMuted()
                                                )
                                            }
                                        }
                                    }
                                }

                                // Pilihan Style Baru: Cyber Orbit HUD Style (Persis Video Referensi)
                                val isCyberOrbitSelected = cardStyle == VideoLyricsCardStyle.CYBER_ORBIT
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .testTag("style_cyber_orbit_card")
                                        .clickable {
                                            cardStyle = VideoLyricsCardStyle.CYBER_ORBIT
                                            scope.launch {
                                                context.dataStore.edit {
                                                    it[VideoLyricsCardStyleKey] = VideoLyricsCardStyle.CYBER_ORBIT.name
                                                }
                                            }
                                        },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isCyberOrbitSelected) {
                                        studioAccentSoft()
                                    } else {
                                        studioCard()
                                    },
                                    border = BorderStroke(
                                        width = if (isCyberOrbitSelected) 1.6.dp else 1.dp,
                                        color = if (isCyberOrbitSelected) {
                                            AntidopStudio.Accent
                                        } else {
                                            studioStroke()
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .then(
                                                    if (isCyberOrbitSelected) {
                                                        Modifier.background(AntidopStudio.Gradient)
                                                    } else {
                                                        Modifier.background(studioCardAlt())
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.movie),
                                                contentDescription = "Cyber Orbit HUD Style",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Cyber Orbit HUD",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = studioText(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "Orbit Player Card 3D",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioMuted(),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        AntidopSelectMark(isCyberOrbitSelected)
                                    }
                                }

                                val styleRows = listOf(
                                    Triple(VideoLyricsCardStyle.GOOGLE_LYRICS, "Google Lyrics Style" to "Kartu ungu • lirik bergulir", "G"),
                                )
                                styleRows.forEach { (styleValue, texts, badge) ->
                                    StudioLaunchRow(
                                        title = texts.first,
                                        subtitle = texts.second,
                                        badge = badge,
                                        selected = cardStyle == styleValue,
                                        onClick = {
                                            cardStyle = styleValue
                                            scope.launch {
                                                context.dataStore.edit { it[VideoLyricsCardStyleKey] = styleValue.name }
                                            }
                                        }
                                    )
                                }

                                // Poster Bergerak tetap membuka studio lengkapnya di atas dialog ini.
                                // Code Studio TIDAK lagi dibuka dari sheet: opsinya expand inline
                                // di bawah kartu LyricsCode Style di atas.
                                val openPosterEditor: () -> Unit = {
                                    val parsedLyr = (lyrics ?: emptyList())
                                        .filter { it.text.isNotBlank() && !it.isInstrumental }
                                        .map { it.time to it.text }
                                    com.antidop.music.tools.MotionPosterSession.open(
                                        com.antidop.music.tools.MotionPosterSession.EditorRequest(
                                            title = mediaMetadata.title,
                                            artist = mediaMetadata.artists.joinToString { it.name },
                                            thumbnailUrl = mediaMetadata.thumbnailUrl,
                                            lyrics = parsedLyr,
                                            mediaId = mediaMetadata.id,
                                            durationMs = (mediaMetadata.duration.toLong() * 1000L).takeIf { it > 0 } ?: 180_000L,
                                            startSec = startTimeSec,
                                            durSec = (endTimeSec - startTimeSec).coerceAtLeast(3f),
                                            codeOnly = false,
                                        )
                                    )
                                }
                                StudioLaunchRow(
                                    title = "Poster Bergerak",
                                    subtitle = "Pratinjau & ekspor lengkap",
                                    badge = "MOTION",
                                    onClick = { openPosterEditor() }
                                )

                                Spacer(Modifier.height(2.dp))

                                if (cardStyle == VideoLyricsCardStyle.RAIN_LYRICS) {
                                    var rainOn by remember { mutableStateOf(com.antidop.music.lyricvideo.RainEffect.enabled) }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable {
                                                rainOn = !rainOn
                                                com.antidop.music.lyricvideo.RainEffect.enabled = rainOn
                                            },
                                        shape = RoundedCornerShape(18.dp),
                                        color = studioCard(),
                                        border = BorderStroke(1.dp, studioStroke())
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Efek hujan",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = studioText(),
                                                modifier = Modifier.weight(1f)
                                            )
                                            Switch(
                                                checked = rainOn,
                                                onCheckedChange = {
                                                    rainOn = it
                                                    com.antidop.music.lyricvideo.RainEffect.enabled = it
                                                },
                                                colors = antidopSwitchColors()
                                            )
                                        }
                                    }
                                }

                                if (cardStyle != VideoLyricsCardStyle.LYRICS_CODE &&
                                    cardStyle != VideoLyricsCardStyle.CYBER_ORBIT &&
                                    cardStyle != VideoLyricsCardStyle.GOOGLE_LYRICS &&
                                    cardStyle != VideoLyricsCardStyle.TERMINAL_V2 &&
                                    cardStyle != VideoLyricsCardStyle.RAIN_LYRICS &&
                                    cardStyle != VideoLyricsCardStyle.POSTER_MOTION &&
                                    cardStyle != VideoLyricsCardStyle.KINETIC
                                ) {
                                    AntidopSubHeader("Efek Gerak & Animasi Lirik")

                                    val effectOptions = listOf(
                                        Triple(
                                            VideoLyricsEffectStyle.KINETIC_SHAKE,
                                            "Kinetic Shake & Blur",
                                            "Ayunan 3D + teks pop-in"
                                        ),
                                        Triple(
                                            VideoLyricsEffectStyle.SMOOTH_FLOAT,
                                            "3D Smooth Float",
                                            "8 animasi melayang 3D"
                                        ),
                                        Triple(
                                            VideoLyricsEffectStyle.STATIC_CLASSIC,
                                            "Klasik Statis",
                                            "Kamera diam, lirik bergulir"
                                        )
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        effectOptions.forEach { (styleItem, label, _) ->
                                            val isSelected = effectStyle == styleItem
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        effectStyle = styleItem
                                                        scope.launch {
                                                            context.dataStore.edit {
                                                                it[VideoLyricsEffectStyleKey] = styleItem.name
                                                            }
                                                        }
                                                    },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) {
                                                    AntidopStudio.Accent
                                                } else {
                                                    studioCard()
                                                },
                                                border = if (isSelected) null else BorderStroke(
                                                    1.dp,
                                                    studioStroke()
                                                )
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isSelected) {
                                                            Color.White
                                                        } else {
                                                            studioText()
                                                        },
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val activeEffectDesc = effectOptions.firstOrNull { it.first == effectStyle }?.third ?: ""
                                    Text(
                                        text = activeEffectDesc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = studioMuted(),
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )

                                    // Pemilih 8 Gaya Animasi 3D Float khusus saat 3D Smooth Float dipilih
                                    if (effectStyle == VideoLyricsEffectStyle.SMOOTH_FLOAT) {
                                        FloatAnimationSelectorCard(
                                            selectedAnimation = floatAnimation,
                                            onSelect = { chosen ->
                                                floatAnimation = chosen
                                                scope.launch {
                                                    context.dataStore.edit {
                                                        it[VideoLyricsFloatAnimationKey] = chosen.name
                                                    }
                                                }
                                            }
                                        )
                                    }

                                    // Pengaturan Ayunan Gelombang + Dummy Preview / Ilustrasi Gelombang (untuk Kinetic Shake & 3D Smooth Float)
                                    if (effectStyle != VideoLyricsEffectStyle.STATIC_CLASSIC) {
                                        WaveSettingsWithDummyPreviewCard(
                                            effectStyle = effectStyle,
                                            floatAnimation = floatAnimation,
                                            waveAmplitudePercent = waveAmplitudePercent,
                                            waveSpeedPercent = waveSpeedPercent,
                                            previewTimeMs = previewClockMs,
                                            onAmplitudeChange = { newAmp ->
                                                waveAmplitudePercent = newAmp.coerceIn(20, 250)
                                            },
                                            onSpeedChange = { newSpd ->
                                                waveSpeedPercent = newSpd.coerceIn(30, 250)
                                            },
                                            onReset = {
                                                waveAmplitudePercent = 100
                                                waveSpeedPercent = 100
                                            }
                                        )
                                    }
                                }

                                // Tombol Tuas 1: Getar Bass (Jedag-Jedug)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { jedagJedugEnabled = !jedagJedugEnabled },
                                    shape = RoundedCornerShape(18.dp),
                                    color = studioCard()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                            Text(
                                                text = "Getar Bass (Jedag-Jedug)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = studioText()
                                            )
                                            Text(
                                                text = if (jedagJedugEnabled) {
                                                    "Getaran bas aktif"
                                                } else {
                                                    "Tanpa getaran bas"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioMuted(),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Switch(
                                            checked = jedagJedugEnabled,
                                            onCheckedChange = { jedagJedugEnabled = it },
                                            colors = antidopSwitchColors(),
                                            modifier = Modifier.testTag("jedag_jedug_switch")
                                        )
                                    }
                                }

                                // Tombol Tuas 2: Efek Salju / Tanpa Salju
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { snowEnabled = !snowEnabled },
                                    shape = RoundedCornerShape(18.dp),
                                    color = studioCard()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                            Text(
                                                text = "Efek Salju",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = studioText()
                                            )
                                            Text(
                                                text = if (snowEnabled) {
                                                    "Partikel salju di latar"
                                                } else {
                                                    "Latar bersih"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioMuted(),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Switch(
                                            checked = snowEnabled,
                                            onCheckedChange = { snowEnabled = it },
                                            colors = antidopSwitchColors(),
                                            modifier = Modifier.testTag("snow_effect_switch")
                                        )
                                    }
                                }

                                if (cardStyle != VideoLyricsCardStyle.LYRICS_CODE &&
                                    cardStyle != VideoLyricsCardStyle.CYBER_ORBIT &&
                                    cardStyle != VideoLyricsCardStyle.GOOGLE_LYRICS &&
                                    cardStyle != VideoLyricsCardStyle.TERMINAL_V2 &&
                                    cardStyle != VideoLyricsCardStyle.RAIN_LYRICS &&
                                    cardStyle != VideoLyricsCardStyle.POSTER_MOTION &&
                                    cardStyle != VideoLyricsCardStyle.KINETIC &&
                                    (effectStyle == VideoLyricsEffectStyle.STATIC_CLASSIC ||
                                        effectStyle == VideoLyricsEffectStyle.SMOOTH_FLOAT)
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { hideInactiveLyrics = !hideInactiveLyrics },
                                        shape = RoundedCornerShape(18.dp),
                                        color = studioCard()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                                Text(
                                                    text = "Fokus 1 Baris Lirik",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = studioText()
                                                )
                                                Text(
                                                    text = if (hideInactiveLyrics) {
                                                        "Hanya baris yang dinyanyikan"
                                                    } else {
                                                        "Baris aktif + sekitarnya"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioMuted(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Switch(
                                                checked = hideInactiveLyrics,
                                                onCheckedChange = { hideInactiveLyrics = it },
                                                colors = antidopSwitchColors()
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Durasi & Rentang Waktu Klip.
                            // Untuk LyricsCode, Mulai/Durasi/Rentang Lirik ada di panel Code Studio
                            // inline di atas (state start/end yang sama), jadi seksi ini disembunyikan
                            // agar tidak dobel dan tidak terikat durasi lagu asal setelah Ganti lagu.
                            if (cardStyle != VideoLyricsCardStyle.LYRICS_CODE) {
                            val selDurationSec = (endTimeSec - startTimeSec).toInt().coerceAtLeast(1)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = studioCard()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AntidopSectionHeader("03", "Durasi & Rentang Klip", Modifier.weight(1f))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = studioAccentSoft()
                                        ) {
                                            Text(
                                                text = "${formatTime(startTimeSec)} – ${formatTime(endTimeSec)} • ${selDurationSec}d",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = studioOnAccentSoft(),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    // 4 Segmented Duration Pills
                                    val presets = listOf(
                                        15 to "15 Detik",
                                        30 to "30 Detik",
                                        60 to "60 Detik",
                                        -1 to "Penuh"
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        presets.forEach { (dur, label) ->
                                            val isSelected = if (dur == -1) {
                                                startTimeSec <= 1f && endTimeSec >= songDurationSec.toFloat() - 1f
                                            } else {
                                                selDurationSec == dur
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        if (dur == -1) {
                                                            startTimeSec = 0f
                                                            endTimeSec = songDurationSec.toFloat()
                                                        } else {
                                                            val targetEnd = startTimeSec + dur.toFloat()
                                                            if (targetEnd <= songDurationSec.toFloat()) {
                                                                endTimeSec = targetEnd
                                                            } else {
                                                                startTimeSec = maxOf(0f, songDurationSec.toFloat() - dur.toFloat())
                                                                endTimeSec = songDurationSec.toFloat()
                                                            }
                                                        }
                                                    },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) {
                                                    AntidopStudio.Accent
                                                } else {
                                                    studioCardAlt()
                                                },
                                                border = if (isSelected) null else BorderStroke(
                                                    1.dp,
                                                    studioStroke()
                                                )
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isSelected) {
                                                            Color.White
                                                        } else {
                                                            studioText()
                                                        },
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Range Slider
                                    RangeSlider(
                                        value = startTimeSec..endTimeSec,
                                        onValueChange = { range ->
                                            if (range.endInclusive - range.start >= 3f) {
                                                startTimeSec = range.start
                                                endTimeSec = range.endInclusive
                                            }
                                        },
                                        valueRange = 0f..songDurationSec.toFloat(),
                                        colors = antidopSliderColors(),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (currentPlaybackPositionMs > 3000L) {
                                        val curSec = currentPlaybackPositionMs / 1000f
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    val selDur = (endTimeSec - startTimeSec).coerceAtLeast(10f)
                                                    startTimeSec = curSec.coerceIn(0f, maxOf(0f, songDurationSec.toFloat() - 3f))
                                                    endTimeSec = minOf(songDurationSec.toFloat(), startTimeSec + selDur)
                                                },
                                            shape = RoundedCornerShape(12.dp),
                                            color = studioCardAlt()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_play),
                                                    contentDescription = null,
                                                    tint = studioText(),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "Gunakan posisi lagu saat ini (${formatTime(curSec)})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = studioText()
                                                )
                                            }
                                        }
                                    }

                                    // Compact Lyric Start/End Preview (original lyrics only, no translation)
                                    val startLyricText = remember(videoLyricsOnly, startTimeSec) {
                                        val startMs = (startTimeSec * 1000L).toLong()
                                        videoLyricsOnly?.findLast { it.time <= startMs }?.text
                                            ?: videoLyricsOnly?.firstOrNull()?.text
                                            ?: "(Lirik instrumental / belum tersedia)"
                                    }
                                    val endLyricText = remember(videoLyricsOnly, endTimeSec) {
                                        val endMs = (endTimeSec * 1000L).toLong()
                                        videoLyricsOnly?.findLast { it.time <= endMs }?.text
                                            ?: videoLyricsOnly?.lastOrNull()?.text
                                            ?: "(Lirik instrumental / belum tersedia)"
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(studioCardAlt())
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LyricEndpointRow(
                                            badgeText = "AWAL ${formatTime(startTimeSec)}",
                                            badgeColor = studioAccentSoft(),
                                            badgeTextColor = studioOnAccentSoft(),
                                            lyricText = startLyricText
                                        )
                                        HorizontalDivider(
                                            color = studioStroke()
                                        )
                                        LyricEndpointRow(
                                            badgeText = "AKHIR ${formatTime(endTimeSec)}",
                                            badgeColor = studioCardAlt(),
                                            badgeTextColor = studioText(),
                                            lyricText = endLyricText
                                        )
                                    }
                                }
                            }
                            }

                            // 4. Error message (if any)
                            if (errorMessage != null) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.close),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = errorMessage ?: "",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        // --- STICKY FOOTER ACTIONS ---
                        HorizontalDivider(
                            color = studioStroke()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(studioCard())
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, studioStroke()),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = studioMuted()
                                )
                            ) {
                                Text(
                                    com.antidop.music.utils.AppLocaleManager.localized("Cancel", "Batal"),
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            val renderDurationSec = (effectiveClipDurationMs / 1000f).roundToInt().coerceAtLeast(1)
                            Button(
                                onClick = {
                                    if (isAudioPreviewPlaying) {
                                        playerConnection?.player?.pause()
                                        isAudioPreviewPlaying = false
                                    }
                                    if (cardStyle == VideoLyricsCardStyle.LYRICS_CODE) {
                                        // Render Code Studio yang sama seperti halaman lama
                                        // (MotionExporter), dengan semua opsi dari panel inline.
                                        isGenerating = true
                                        errorMessage = null
                                        currentStage = "Menyiapkan render LyricsCode…"
                                        currentProgress = 0f
                                        codeStatus = null
                                        // Snapshot opsi agar tidak berubah selama render berjalan.
                                        val exportAudioUri = codeAudioUri
                                        val exportMediaId = codeMediaId
                                        val exportStartMs = (startTimeSec * 1000f).toLong()
                                            .coerceAtLeast(0L)
                                        val exportDurMs = ((endTimeSec - startTimeSec) * 1000f)
                                            .toLong().coerceAtLeast(1000L)
                                        val exportTotalMs = codeTotalMs
                                        val exportWideRatio = codeWideRatio
                                        val exportHd = codeHd
                                        val exportTheme = codeTheme
                                        val exportAssets = MotionAssets(codeEffectiveCover, null)
                                        val exportParams = MotionParams(
                                            title = codeTitle.ifBlank { "Judul Lagu" },
                                            artist = codeArtist.ifBlank { "Artis" },
                                            style = MotionStyle.CODE,
                                            keySound = codeKeySound &&
                                                exportTheme <= MotionParams.JS_LIVE_TYPING,
                                            codeTheme = exportTheme,
                                            lyrics = codeLyrics.toList()
                                        )
                                        scope.launch {
                                            try {
                                                context.dataStore.edit { prefs ->
                                                    prefs[VideoLyricsCardStyleKey] =
                                                        VideoLyricsCardStyle.LYRICS_CODE.name
                                                }
                                                // Lagu streaming: klip audio lewat resolver yang
                                                // sama dengan halaman Code Studio lama.
                                                val clip = if (exportAudioUri == null &&
                                                    exportMediaId != null
                                                ) {
                                                    currentStage = "Menyiapkan audio lagu… " +
                                                        "(bisa 10–60 dtk kalau lagu belum tersimpan)"
                                                    try {
                                                        LyricVideoShareUtils.resolveAudioClip(
                                                            context = context,
                                                            mediaId = exportMediaId,
                                                            startTimeMs = exportStartMs,
                                                            durationMs = exportDurMs +
                                                                LyricTiming.EXTRA_MS,
                                                            downloadCache = downloadCache,
                                                            playerCache = playerCache
                                                        )
                                                    } catch (ce: CancellationException) {
                                                        throw ce
                                                    } catch (t: Throwable) {
                                                        throw Exception(
                                                            "Audio lagu belum bisa diambil " +
                                                                "(${t.message ?: "cek koneksi"}). " +
                                                                "Putar lagunya sebentar lalu coba " +
                                                                "lagi, atau pilih file lagu."
                                                        )
                                                    }
                                                } else {
                                                    null
                                                }
                                                currentStage = "Merender LyricsCode…"
                                                val exportW = if (exportWideRatio) {
                                                    if (exportHd) 1920 else 1280
                                                } else {
                                                    if (exportHd) 1080 else 720
                                                }
                                                val exportH = if (exportWideRatio) {
                                                    if (exportHd) 1080 else 720
                                                } else {
                                                    if (exportHd) 1920 else 1280
                                                }
                                                val uri = MotionExporter.export(
                                                    context,
                                                    MotionPainter(context),
                                                    exportAssets,
                                                    exportParams,
                                                    exportAudioUri,
                                                    exportStartMs,
                                                    exportDurMs,
                                                    exportTotalMs,
                                                    w = exportW,
                                                    h = exportH,
                                                    audioClip = clip
                                                ) { progressValue ->
                                                    mainHandler.post {
                                                        currentProgress = progressValue
                                                        currentStage = "Merender LyricsCode " +
                                                            "${(progressValue * 100).toInt().coerceIn(0, 100)}%…"
                                                    }
                                                }
                                                isGenerating = false
                                                codeStatus = "Tersimpan di galeri (Movies/Antidop)"
                                                Toast.makeText(
                                                    context,
                                                    "Tersimpan di galeri (Movies/Antidop)",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        Intent(Intent.ACTION_SEND).apply {
                                                            type = "video/mp4"
                                                            putExtra(Intent.EXTRA_STREAM, uri)
                                                            addFlags(
                                                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                            )
                                                        },
                                                        "Bagikan video lirik"
                                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            } catch (ce: CancellationException) {
                                                isGenerating = false
                                                throw ce
                                            } catch (t: Throwable) {
                                                isGenerating = false
                                                errorMessage = "Gagal membuat video: " +
                                                    (t.message ?: t.javaClass.simpleName)
                                                codeStatus = errorMessage
                                            }
                                        }
                                    } else {
                                    isGenerating = true
                                    errorMessage = null

                                    val startPosMs = effectiveClipStartMs
                                    val durationMs = effectiveClipDurationMs

                                    val currentCardStyle = cardStyle
                                    val currentEffectStyle = effectStyle
                                    val currentFloatAnimation = floatAnimation
                                    val currentHideInactive = hideInactiveLyrics
                                    val currentJedagJedug = jedagJedugEnabled
                                    val currentSnow = snowEnabled
                                    val currentWaveAmpPercent = waveAmplitudePercent
                                    val currentWaveSpeedPercent = waveSpeedPercent
                                    val currentAudioStyle = activeAudioStyle
                                    scope.launch {
                                        try {
                                            context.dataStore.edit { prefs ->
                                                prefs[VideoLyricsCardStyleKey] = currentCardStyle.name
                                                prefs[VideoLyricsEffectStyleKey] = currentEffectStyle.name
                                                prefs[VideoLyricsFloatAnimationKey] = currentFloatAnimation.name
                                                prefs[VideoLyricsHideInactiveKey] = currentHideInactive
                                                prefs[VideoLyricsShowUpcomingKey] = !currentHideInactive
                                                prefs[VideoLyricsJedagJedugKey] = currentJedagJedug
                                                prefs[VideoLyricsSnowKey] = currentSnow
                                                prefs[VideoLyricsWaveAmplitudePercentKey] = currentWaveAmpPercent
                                                prefs[VideoLyricsWaveSpeedPercentKey] = currentWaveSpeedPercent
                                            }
                                            val result = try {
                                                LyricVideoShareUtils.generateLyricVideo(
                                                    context = context,
                                                    mediaMetadata = mediaMetadata,
                                                    lyrics = videoLyricsOnly,
                                                    startTimeMs = startPosMs,
                                                    durationMs = durationMs,
                                                    cardStyle = currentCardStyle,
                                                    effectStyle = currentEffectStyle,
                                                    floatAnimation = currentFloatAnimation,
                                                    jedagJedugEnabled = currentJedagJedug,
                                                    snowEnabled = currentSnow,
                                                    waveAmplitudeScale = currentWaveAmpPercent / 100f,
                                                    waveSpeedScale = currentWaveSpeedPercent / 100f,
                                                    audioStyleMode = currentAudioStyle,
                                                    downloadCache = downloadCache,
                                                    playerCache = playerCache,
                                                    onProgress = { stage, prog ->
                                                        mainHandler.post {
                                                            currentStage = stage
                                                            currentProgress = prog
                                                        }
                                                    }
                                                )
                                            } catch (ce: CancellationException) {
                                                throw ce
                                            } catch (t: Throwable) {
                                                Result.failure(t)
                                            }

                                            if (result.isSuccess) {
                                                generatedVideoFile = result.getOrNull()
                                            } else {
                                                isGenerating = false
                                                errorMessage = "Gagal membuat video: ${result.exceptionOrNull()?.message}"
                                            }
                                        } catch (ce: CancellationException) {
                                            isGenerating = false
                                            throw ce
                                        } catch (e: Throwable) {
                                            isGenerating = false
                                            errorMessage = "Gagal membuat video: ${e.message}"
                                        }
                                    }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.7f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(0.dp),
                                elevation = ButtonDefaults.buttonElevation(
                                    defaultElevation = 0.dp,
                                    pressedElevation = 0.dp
                                )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(AntidopStudio.Gradient),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            painter = painterResource(R.drawable.movie),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                                "Start Render (${renderDurationSec}s)",
                                                "Mulai Render (${renderDurationSec}d)"
                                            ),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricVideoLivePreview(
    renderer: LyricVideoRenderer,
    cardStyle: VideoLyricsCardStyle,
    effectStyle: VideoLyricsEffectStyle,
    floatAnimation: VideoLyricsFloatAnimation,
    hideInactiveLyrics: Boolean,
    jedagJedugEnabled: Boolean,
    snowEnabled: Boolean,
    waveAmplitudeScale: Float,
    waveSpeedScale: Float,
    clipStartMs: Long,
    previewTimeMs: Long,
    previewAmplitudes: FloatArray?,
    isPlaying: Boolean,
    lyrics: List<LyricsEntry>?,
    songTitle: String,
    songArtist: String,
    onTogglePlay: (() -> Unit)?
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black)
            .border(
                width = 1.dp,
                color = AntidopStudio.Accent.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            renderer.cardStyle = cardStyle
            renderer.effectStyle = effectStyle
            renderer.floatAnimation = floatAnimation
            renderer.clipStartTimeMs = clipStartMs
            renderer.hideInactiveLyrics = hideInactiveLyrics
            renderer.showUpcomingLyrics = !hideInactiveLyrics
            renderer.jedagJedugEnabled = jedagJedugEnabled
            renderer.snowEnabled = snowEnabled
            renderer.waveAmplitudeScale = waveAmplitudeScale
            renderer.waveSpeedScale = waveSpeedScale

            val scaleX = size.width / renderer.width.toFloat()
            val scaleY = size.height / renderer.height.toFloat()

            // Look up real-audio sub-bass amplitude:
            // 1) During live audio playback, combine real-time ExoPlayer PCM sub-bass with offline analyzed frame
            // 2) When paused with analyzed clip, use the exact 30fps peak-picked sub-bass amplitude
            // 3) If not yet analyzed, use a smooth zoom-only wave (< 0.42f) so it NEVER forces fake shakes
            val frameIdx = (((previewTimeMs - clipStartMs).coerceAtLeast(0L) * 30L) / 1000L).toInt()
            val analyzedAmp = previewAmplitudes?.getOrNull(frameIdx)
            val realtimeActive = isPlaying &&
                (SystemClock.elapsedRealtime() - SilenceDetectorAudioProcessor.lastRealtimeUpdateMs) < 220L
            val livePcmAmp = if (realtimeActive) SilenceDetectorAudioProcessor.realtimeBassAmplitude else null

            val amp = when {
                livePcmAmp != null && analyzedAmp != null -> maxOf(livePcmAmp, analyzedAmp)
                livePcmAmp != null -> livePcmAmp
                analyzedAmp != null -> analyzedAmp
                else -> {
                    val tSec = previewTimeMs / 1000.0
                    val smoothZoomWave = (0.5 + 0.5 * sin(tSec * 2.2)).toFloat()
                    (0.14f + 0.14f * smoothZoomWave).coerceIn(0.14f, 0.28f)
                }
            }

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val save = native.save()
                native.scale(scaleX, scaleY)
                renderer.renderFrame(
                    canvas = native,
                    currentTimeMs = previewTimeMs,
                    amplitude = amp,
                    lyrics = lyrics,
                    songTitle = songTitle,
                    songArtist = songArtist
                )
                native.restoreToCount(save)
            }
        }

        // Top-left Live Preview badge
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.65f),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) Color(0xFF22C55E) else AntidopStudio.Accent)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isPlaying) "PRATINJAU AKTIF" else "PRATINJAU 16:9 HD",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Bottom-right Play/Pause Audio Preview pill
        if (onTogglePlay != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onTogglePlay),
                shape = RoundedCornerShape(20.dp),
                color = if (isPlaying) {
                    AntidopStudio.Accent
                } else {
                    Color.Black.copy(alpha = 0.72f)
                },
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.ic_play),
                        contentDescription = null,
                        tint = if (isPlaying) Color.White else Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPlaying) "Hentikan" else "Coba Putar",
                        color = if (isPlaying) Color.White else Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleOptionCard(
    title: String,
    subtitle: String,
    iconRes: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) studioAccentSoft() else studioCard(),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) AntidopStudio.Accent else studioStroke()
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (selected) {
                                Modifier.background(AntidopStudio.Gradient)
                            } else {
                                Modifier.background(studioCardAlt())
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = if (selected) Color.White else studioMuted(),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                AntidopSelectMark(selected)
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = studioText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = studioMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Strip aksen mini di kaki kartu: gradasi merah saat terpilih.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .then(
                        if (selected) {
                            Modifier.background(AntidopStudio.Gradient)
                        } else {
                            Modifier.background(studioStroke())
                        }
                    )
            )
        }
    }
}

@Composable
private fun LyricEndpointRow(
    badgeText: String,
    badgeColor: Color,
    badgeTextColor: Color,
    lyricText: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = badgeColor,
            modifier = Modifier.width(86.dp)
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeTextColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = lyricText,
            style = MaterialTheme.typography.bodySmall,
            color = studioText(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PlatformGridTile(
    item: SharePlatformItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = studioCard(),
        border = BorderStroke(1.dp, studioStroke())
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        studioCardAlt(),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(item.iconRes),
                    contentDescription = item.platform.displayName,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(item.color)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.platform.displayName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = studioText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Selector card for the 8 distinct 3D Smooth Float animations (including Auto Cinematic Mix).
 */
@Composable
private fun FloatAnimationSelectorCard(
    selectedAnimation: VideoLyricsFloatAnimation,
    onSelect: (VideoLyricsFloatAnimation) -> Unit
) {
    val allModes = remember { VideoLyricsFloatAnimation.entries }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("float_animation_selector_card"),
        shape = RoundedCornerShape(20.dp),
        color = studioCard(),
        border = BorderStroke(1.dp, AntidopStudio.Accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Animasi 3D Float",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = studioText()
                    )
                    Text(
                        text = selectedAnimation.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = studioMuted(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = studioAccentSoft()
                ) {
                    Text(
                        text = "${allModes.size} Gaya",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = studioOnAccentSoft(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                allModes.chunked(2).forEach { rowModes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowModes.forEach { mode ->
                            val isSelected = selectedAnimation == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("float_anim_${mode.name.lowercase()}")
                                    .clickable { onSelect(mode) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    AntidopStudio.Accent
                                } else {
                                    studioCardAlt()
                                },
                                border = if (isSelected) null else BorderStroke(
                                    1.dp,
                                    studioStroke()
                                )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            Color.White
                                        } else {
                                            studioText()
                                        },
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Wave Settings card with a real-time animated Dummy Preview / Wave Illustration
 * so users can customize the 3D wave amplitude and speed and immediately visualize the motion.
 */
@Composable
private fun WaveSettingsWithDummyPreviewCard(
    effectStyle: VideoLyricsEffectStyle,
    floatAnimation: VideoLyricsFloatAnimation,
    waveAmplitudePercent: Int,
    waveSpeedPercent: Int,
    previewTimeMs: Long,
    onAmplitudeChange: (Int) -> Unit,
    onSpeedChange: (Int) -> Unit,
    onReset: () -> Unit
) {
    val primaryColor = AntidopStudio.Accent
    val dummyCamera = remember { android.graphics.Camera() }
    val dummyMatrix = remember { android.graphics.Matrix() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wave_settings_card"),
        shape = RoundedCornerShape(20.dp),
        color = studioCard(),
        border = BorderStroke(1.dp, studioStroke())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengaturan Ayunan Gelombang",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = studioText()
                    )
                }

                if (waveAmplitudePercent != 100 || waveSpeedPercent != 100) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onReset),
                        shape = RoundedCornerShape(8.dp),
                        color = studioCardAlt()
                    ) {
                        Text(
                            text = "Reset 100%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = studioText(),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // --- DUMMY PREVIEW / ILUSTRASI GELOMBANG ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF07090E))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                    .testTag("wave_dummy_preview_box")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val ampScale = (waveAmplitudePercent / 100f).coerceIn(0.2f, 2.5f)
                    val spdScale = (waveSpeedPercent / 100f).coerceIn(0.3f, 2.5f)
                    val tSec = (previewTimeMs / 1000f) * spdScale

                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas

                        // Divider between Left (Wave Curve Graph) and Right (Dummy Scene Preview)
                        val splitX = w * 0.52f
                        val dividerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.argb(45, 255, 255, 255)
                            strokeWidth = 2f
                        }
                        native.drawLine(splitX, h * 0.12f, splitX, h * 0.88f, dividerPaint)

                        // --- LEFT PANEL: LIVE WAVE CURVE ILLUSTRATION ---
                        val graphLeft = 24f
                        val graphRight = splitX - 22f
                        val graphW = (graphRight - graphLeft).coerceAtLeast(40f)
                        val graphCy = h * 0.54f
                        val maxWaveH = h * 0.34f
                        val curAmpH = (maxWaveH * (ampScale / 2.2f)).coerceIn(h * 0.05f, maxWaveH)

                        // Center baseline & upper/lower envelope guides
                        val guidePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.argb(40, 255, 180, 190)
                            strokeWidth = 1.5f
                            style = android.graphics.Paint.Style.STROKE
                        }
                        native.drawLine(graphLeft, graphCy, graphRight, graphCy, guidePaint)
                        guidePaint.color = android.graphics.Color.argb(26, 255, 255, 255)
                        native.drawLine(graphLeft, graphCy - curAmpH, graphRight, graphCy - curAmpH, guidePaint)
                        native.drawLine(graphLeft, graphCy + curAmpH, graphRight, graphCy + curAmpH, guidePaint)

                        // Animated Dual-Harmonic Wave Path matching LyricVideoRenderer formula
                        val wavePath = android.graphics.Path()
                        val steps = 48
                        var headX = graphRight
                        var headY = graphCy
                        for (i in 0..steps) {
                            val frac = i.toFloat() / steps
                            val px = graphLeft + frac * graphW
                            val phase = (tSec * 2.15f) - ((1f - frac) * 4.2f * spdScale.coerceIn(0.5f, 1.8f))
                            val harmonic = (sin(phase) * 0.68f) + (cos(phase * 0.58f) * 0.32f)
                            val py = (graphCy - harmonic * curAmpH).coerceIn(10f, h - 10f)
                            if (i == 0) {
                                wavePath.moveTo(px, py)
                            } else {
                                wavePath.lineTo(px, py)
                            }
                            if (i == steps) {
                                headX = px
                                headY = py
                            }
                        }

                        // Glow pass on wave curve
                        val waveGlowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.argb(95, 255, 36, 56)
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = 7f
                            strokeCap = android.graphics.Paint.Cap.ROUND
                            strokeJoin = android.graphics.Paint.Join.ROUND
                        }
                        native.drawPath(wavePath, waveGlowPaint)

                        // Core pass on wave curve
                        val waveCorePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.rgb(255, 77, 94)
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = 3.2f
                            strokeCap = android.graphics.Paint.Cap.ROUND
                            strokeJoin = android.graphics.Paint.Join.ROUND
                        }
                        native.drawPath(wavePath, waveCorePaint)

                        // Glowing tracking dot at the live wave head
                        val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.rgb(255, 77, 94)
                            style = android.graphics.Paint.Style.FILL
                            setShadowLayer(10f, 0f, 0f, android.graphics.Color.rgb(255, 36, 56))
                        }
                        native.drawCircle(headX, headY, 5.5f, dotPaint)

                        val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.argb(185, 255, 255, 255)
                            textSize = h * 0.115f
                            typeface = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 500)
                        }
                        native.drawText("ILUSTRASI KURVA", graphLeft, h * 0.18f, labelPaint)

                        // --- RIGHT PANEL: DUMMY SCENE SWAY PREVIEW ---
                        val dummyCx = splitX + (w - splitX) * 0.50f
                        val dummyCy = h * 0.54f
                        val panelW = (w - splitX)

                        native.drawText("DUMMY AYUNAN 3D", splitX + 18f, h * 0.18f, labelPaint)

                        val dummyWaveX = ((sin(tSec * 2.15f) * (panelW * 0.055f)) + (cos(tSec * 1.25f) * (panelW * 0.025f))) * ampScale
                        val dummyWaveY = ((cos(tSec * 1.90f) * (h * 0.075f)) + (sin(tSec * 2.60f) * (h * 0.030f))) * ampScale
                        val dummyRot = ((sin(tSec * 1.70f) * 3.2f) + (cos(tSec * 2.35f) * 1.2f)) * ampScale
                        val dummyScale = (1.0f + ((0.045f * sin(tSec * 2.05f)) * ampScale)).coerceIn(0.85f, 1.22f)

                        val saveDummy = native.save()
                        native.translate(dummyCx + dummyWaveX, dummyCy + dummyWaveY)
                        if (effectStyle == VideoLyricsEffectStyle.SMOOTH_FLOAT) {
                            val dummyPitch = when (floatAnimation) {
                                VideoLyricsFloatAnimation.PERSPECTIVE_FLIP -> sin(tSec * 2.2f) * 24f * ampScale
                                VideoLyricsFloatAnimation.PENDULUM_TILT -> cos(tSec * 3.5f) * 12f * ampScale
                                else -> cos(tSec * 1.65f) * 13f * ampScale
                            }.coerceIn(-28f, 28f)
                            val dummyYaw = when (floatAnimation) {
                                VideoLyricsFloatAnimation.PENDULUM_TILT -> sin(tSec * 1.75f) * 20f * ampScale
                                VideoLyricsFloatAnimation.DEPTH_ZOOM -> cos(tSec * 1.2f) * 11f * ampScale
                                else -> sin(tSec * 1.35f) * 18f * ampScale
                            }.coerceIn(-28f, 28f)
                            dummyCamera.save()
                            dummyCamera.setLocation(0f, 0f, -10f)
                            dummyCamera.rotateX(dummyPitch)
                            dummyCamera.rotateY(dummyYaw)
                            dummyCamera.rotateZ(dummyRot)
                            dummyCamera.getMatrix(dummyMatrix)
                            dummyCamera.restore()
                            native.concat(dummyMatrix)
                        } else {
                            native.rotate(dummyRot)
                        }
                        native.scale(dummyScale, dummyScale)

                        // Dummy Lyric Lines on the left of dummy scene
                        val dummyLyricPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.WHITE
                            textSize = h * 0.145f
                            typeface = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 800)
                            setShadowLayer(8f, 0f, 0f, android.graphics.Color.argb(140, 255, 255, 255))
                        }
                        native.drawText("Lirik", -panelW * 0.34f, -2f, dummyLyricPaint)
                        dummyLyricPaint.textSize = h * 0.115f
                        dummyLyricPaint.alpha = 185
                        native.drawText("Gelombang", -panelW * 0.34f, h * 0.14f, dummyLyricPaint)

                        // Dummy CD Jewel Case on the right of dummy scene
                        val caseSize = h * 0.42f
                        val caseCx = panelW * 0.16f
                        val caseCy = 2f
                        val dummyCaseRect = android.graphics.RectF(
                            caseCx - caseSize * 0.54f,
                            caseCy - caseSize * 0.50f,
                            caseCx + caseSize * 0.54f,
                            caseCy + caseSize * 0.50f
                        )
                        val dummyCasePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.argb(210, 255, 255, 255)
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = 2.2f
                        }
                        native.drawRoundRect(dummyCaseRect, 5f, 5f, dummyCasePaint)

                        // Mini spinning disc inside dummy case
                        val discR = caseSize * 0.40f
                        val discPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.argb(90, 255, 255, 255)
                            style = android.graphics.Paint.Style.FILL
                        }
                        native.drawCircle(caseCx, caseCy, discR, discPaint)
                        val hubPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.parseColor("#FF2438")
                            style = android.graphics.Paint.Style.FILL
                        }
                        native.drawCircle(caseCx, caseCy, discR * 0.32f, hubPaint)

                        // Mini @AntidopMusic above dummy case
                        val miniTagPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.WHITE
                            textSize = h * 0.085f
                            textAlign = android.graphics.Paint.Align.CENTER
                            typeface = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 700)
                        }
                        native.drawText("@AntidopMusic", caseCx, dummyCaseRect.top - 4f, miniTagPaint)

                        // Mini bass bars below dummy case
                        val miniBarPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.WHITE
                            strokeWidth = 2.0f
                            strokeCap = android.graphics.Paint.Cap.ROUND
                        }
                        val barY = dummyCaseRect.bottom + 7f
                        for (b in -4..4) {
                            val bx = caseCx + b * 4.5f
                            val bh = 2.5f + 4.5f * kotlin.math.abs(sin(tSec * 5f + b * 0.6f))
                            native.drawLine(bx, barY - bh / 2f, bx, barY + bh / 2f, miniBarPaint)
                        }

                        native.restoreToCount(saveDummy)
                    }
                }
            }

            // Preset Chips for Wave
            val wavePresets = listOf(
                Triple("Halus", 65, 80),
                Triple("Seimbang", 100, 100),
                Triple("Berayun", 145, 115),
                Triple("Kuat", 190, 135)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                wavePresets.forEach { (label, presetAmp, presetSpd) ->
                    val isSelected = kotlin.math.abs(waveAmplitudePercent - presetAmp) <= 5 &&
                        kotlin.math.abs(waveSpeedPercent - presetSpd) <= 5
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onAmplitudeChange(presetAmp)
                                onSpeedChange(presetSpd)
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            primaryColor
                        } else {
                            studioCardAlt()
                        },
                        border = if (isSelected) null else BorderStroke(
                            1.dp,
                            studioStroke()
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    Color.White
                                } else {
                                    studioText()
                                }
                            )
                        }
                    }
                }
            }

            // Slider 1: Amplitudo / Lebar Ayunan Gelombang
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kekuatan / Lebar Ayunan Gelombang",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = studioText()
                    )
                    Text(
                        text = "${waveAmplitudePercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                }
                Slider(
                    value = waveAmplitudePercent.toFloat(),
                    onValueChange = { onAmplitudeChange(it.roundToInt()) },
                    valueRange = 20f..250f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wave_amplitude_slider"),
                    colors = antidopSliderColors()
                )
            }

            // Slider 2: Kecepatan / Frekuensi Ayunan Gelombang
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kecepatan Ayunan Gelombang",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = studioText()
                    )
                    Text(
                        text = "${waveSpeedPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                }
                Slider(
                    value = waveSpeedPercent.toFloat(),
                    onValueChange = { onSpeedChange(it.roundToInt()) },
                    valueRange = 30f..250f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wave_speed_slider"),
                    colors = antidopSliderColors()
                )
            }
        }
    }
}


@Composable
private fun StudioLaunchRow(
    title: String,
    subtitle: String,
    badge: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) studioAccentSoft() else studioCard(),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) AntidopStudio.Accent else studioStroke()
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (selected) {
                            Modifier.background(AntidopStudio.Gradient)
                        } else {
                            Modifier.background(studioCardAlt())
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.movie),
                    contentDescription = title,
                    tint = if (selected) Color.White else studioMuted(),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = studioText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = studioMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = studioBg(),
                border = BorderStroke(0.8.dp, AntidopStudio.Accent.copy(alpha = 0.55f))
            ) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = AntidopStudio.Accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                AntidopSelectMark(true)
            }
        }
    }
}

/**
 * Pratinjau inline Code Studio di dalam sheet Video Lirik: menggambar frame yang sama
 * dengan render-nya (MotionPainter + MotionParams style CODE) pada rasio terpilih.
 */
@Composable
private fun CodeStudioInlinePreview(
    wideRatio: Boolean,
    codeTheme: Int,
    keySound: Boolean,
    title: String,
    artist: String,
    lyrics: List<Pair<Long, String>>,
    cover: Bitmap?,
    startMs: Long,
    durMs: Long,
    totalMs: Long,
    previewTimeMs: Long
) {
    val context = LocalContext.current
    val painter = remember { MotionPainter(context) }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = if (wideRatio) 500.dp else 240.dp)
                .fillMaxWidth()
                .aspectRatio(if (wideRatio) 16f / 9f else 9f / 16f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
                .border(
                    width = 1.dp,
                    color = studioStroke(),
                    shape = RoundedCornerShape(20.dp)
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val widthPx = size.width.toInt()
                val heightPx = size.height.toInt()
                if (widthPx > 0 && heightPx > 0) {
                    val params = MotionParams(
                        title = title.ifBlank { "Judul Lagu" },
                        artist = artist.ifBlank { "Artis" },
                        style = MotionStyle.CODE,
                        keySound = keySound && codeTheme <= MotionParams.JS_LIVE_TYPING,
                        codeTheme = codeTheme,
                        lyrics = lyrics
                    )
                    val elapsedMs = (previewTimeMs - startMs)
                        .coerceIn(0L, durMs.coerceAtLeast(1L))
                        .toFloat()
                    drawIntoCanvas { canvas ->
                        painter.draw(
                            canvas.nativeCanvas,
                            widthPx,
                            heightPx,
                            elapsedMs,
                            durMs,
                            startMs,
                            totalMs,
                            MotionAssets(cover, null),
                            params
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.65f),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f))
            ) {
                Text(
                    text = if (wideRatio) "PRATINJAU 16:9" else "PRATINJAU 9:16",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CodeOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    // Chip kotak membulat Antidop (bukan pill cyan bawaan): merah solid + titik putih
    // saat terpilih, kartu navy + garis tipis saat tidak.
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AntidopStudio.Accent else studioCardAlt(),
        border = BorderStroke(
            1.dp,
            if (selected) AntidopStudio.Accent else studioStroke()
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else AntidopStudio.Accent.copy(alpha = 0.55f))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else studioText(),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CodeOptionField(
    label: String,
    value: String,
    onChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AntidopGroupLabel(label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(studioCardAlt())
                .border(1.dp, studioStroke(), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(AntidopStudio.BarGradient)
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                cursorBrush = SolidColor(AntidopStudio.Accent),
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(
                    color = studioText(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

@Composable
private fun CodeOptionSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    shown: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = studioText(),
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = studioAccentSoft()
            ) {
                Text(
                    text = shown,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = studioOnAccentSoft(),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(min, max),
            onValueChange = onChange,
            valueRange = min..max,
            colors = antidopSliderColors()
        )
    }
}
