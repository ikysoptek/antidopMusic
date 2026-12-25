/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.story

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.ui.theme.onColorFor
import com.antidop.music.ui.utils.liquidGlassPill
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.webtoon.AppExperienceMode
import com.antidop.music.webtoon.StoryServer
import com.antidop.music.webtoon.displayTitle
import com.antidop.music.webtoon.WebtoonParser
import com.antidop.music.webtoon.WebtoonSummary
import com.antidop.music.webtoon.WebtoonType
import java.net.URLEncoder

val LocalAppExperienceMode = staticCompositionLocalOf { AppExperienceMode.MUSIC }
val LocalOpenModeMenu = staticCompositionLocalOf<() -> Unit> { {} }
val LocalExpandMusicPlayer = staticCompositionLocalOf<() -> Unit> { {} }

fun buildStoryDetailRoute(
    titleNo: Long,
    type: WebtoonType,
    url: String = "",
    server: StoryServer = StoryServer.SERVER_1,
): String {
    val encUrl = URLEncoder.encode(url, "UTF-8")
    return "story_detail/$titleNo?type=${type.apiValue}&server=${server.id}&url=$encUrl"
}

fun buildStoryViewerRoute(
    titleNo: Long,
    episodeNo: Int,
    type: WebtoonType,
    viewerUrl: String,
    posterUrl: String = "",
    server: StoryServer = StoryServer.SERVER_1,
): String {
    val encViewer = URLEncoder.encode(viewerUrl, "UTF-8")
    val encPoster = URLEncoder.encode(posterUrl, "UTF-8")
    return "story_viewer/$titleNo/$episodeNo?type=${type.apiValue}&server=${server.id}&viewerUrl=$encViewer&posterUrl=$encPoster"
}

/**
 * Pill aksesibilitas mengambang di sisi kiri layar: pintasan cepat membuka pemilih
 * Mode Musik <-> Mode Baca. Semi-transparan, ramping, dan bisa digeser naik/turun.
 */
@Composable
fun ModeSwitchFloatingPill(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val isReading = LocalAppExperienceMode.current != AppExperienceMode.MUSIC
    var offsetY by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    Box(
        modifier = modifier
            .fillMaxSize(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(0, offsetY.toInt()) }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        offsetY += dragAmount
                    }
                }
                .size(width = 26.dp, height = 56.dp)
                .clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isReading) Icons.Rounded.Headphones else Icons.Rounded.AutoStories,
                contentDescription = AppLocaleManager.localized("Switch App Mode", "Ganti Mode Aplikasi"),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Tombol garis-3 di header sudah dihapus; pindah mode kini lewat pill mengambang di sisi kiri
 * layar ([ModeSwitchFloatingPill]). Fungsi dipertahankan (tanpa tampilan) agar semua pemanggil
 * lama tetap kompatibel.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun HamburgerModeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 36,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
}

/**
 * Pop-up "Pilih Mode" bergaya liquid glassmorphism: backdrop translucent (blur di Android 12+),
 * border cahaya lembut, kartu pilihan Mode Musik / Mode Baca, dan transisi pegas.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun AppModeSwitcherDialog(
    currentMode: AppExperienceMode,
    navController: NavController,
    onSelectMode: (AppExperienceMode) -> Unit,
    onOpenFullPlayer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val glassFg = Color.White
    val shape = RoundedCornerShape(30.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Blur di belakang dialog (Android 12+) + dim lembut
        val dialogView = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            runCatching {
                val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                window?.setDimAmount(0.42f)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window?.attributes = window?.attributes?.apply { blurBehindRadius = 36 }
                }
            }
        }

        var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
        val enter by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (shown) 1f else 0f,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 380f),
            label = "modeDialogEnter",
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    alpha = enter.coerceIn(0f, 1f)
                    scaleX = 0.88f + 0.12f * enter
                    scaleY = 0.88f + 0.12f * enter
                    translationY = (1f - enter) * 40f
                }
                .clip(shape)
                .background(Color(0xFF0B1020).copy(alpha = 0.58f))
                .background(
                    Brush.linearGradient(
                        listOf(primary.copy(alpha = 0.20f), Color.Transparent, tertiary.copy(alpha = 0.14f))
                    )
                )
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f))
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.60f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.28f))
                    ),
                    shape,
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = AppLocaleManager.localized("Select Mode", "Pilih Mode"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = glassFg,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = AppLocaleManager.localized("Close", "Tutup"),
                            tint = glassFg,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                ModeChoiceCard(
                    title = AppLocaleManager.localized("Music Mode", "Mode Musik"),
                    subtitle = AppLocaleManager.localized(
                        "Songs, playlists & synced lyrics",
                        "Streaming lagu, playlist & lirik",
                    ),
                    icon = Icons.Rounded.Headphones,
                    selected = currentMode == AppExperienceMode.MUSIC,
                    accent = primary,
                    onClick = {
                        onDismiss()
                        onSelectMode(AppExperienceMode.MUSIC)
                    },
                )

                ModeChoiceCard(
                    title = AppLocaleManager.localized("Story Mode", "Mode Baca"),
                    subtitle = AppLocaleManager.localized(
                        "Read comics while music stays playing",
                        "Baca komik & cerita sambil dengar musik",
                    ),
                    icon = Icons.Rounded.AutoStories,
                    selected = currentMode == AppExperienceMode.STORY,
                    accent = tertiary,
                    onClick = {
                        onDismiss()
                        onSelectMode(AppExperienceMode.STORY)
                    },
                )

                ModeChoiceCard(
                    title = AppLocaleManager.localized("Template Mode", "Mode Template"),
                    subtitle = AppLocaleManager.localized(
                        "Make viral template videos with your own photos",
                        "Bikin video template viral dengan fotomu sendiri",
                    ),
                    icon = Icons.Rounded.Movie,
                    selected = currentMode == AppExperienceMode.TEMPLATE,
                    accent = Color(0xFFC8F542),
                    onClick = {
                        onDismiss()
                        onSelectMode(AppExperienceMode.TEMPLATE)
                    },
                )

                val animeContext = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = "Mode Anime",
                    subtitle = "Katalog anime dan link nonton resmi",
                    icon = Icons.Rounded.LiveTv,
                    selected = false,
                    accent = Color(0xFFC8A46A),
                    onClick = {
                        animeContext.startActivity(
                            android.content.Intent(animeContext, com.antidop.music.AnimeActivity::class.java)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

                val pineContext = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = "PineDrama",
                    subtitle = "Drama pendek, episode gratis",
                    icon = Icons.Rounded.TheaterComedy,
                    selected = false,
                    accent = Color(0xFFFF8A65),
                    onClick = {
                        pineContext.startActivity(
                            android.content.Intent(pineContext, com.antidop.music.PineDramaActivity::class.java)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

                val meloloContext = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = "Melolo",
                    subtitle = "Drama pendek Melolo",
                    icon = Icons.Rounded.SmartDisplay,
                    selected = false,
                    accent = Color(0xFFEC407A),
                    onClick = {
                        // MeloloActivity dibuat terpisah; dirujuk via nama kelas.
                        meloloContext.startActivity(
                            android.content.Intent()
                                .setClassName(meloloContext, "com.antidop.music.MeloloActivity")
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

                val piupiuContext = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = "PiuPiu",
                    subtitle = "Anime, donghua & movie sub Indo",
                    icon = Icons.Rounded.PlayCircle,
                    selected = false,
                    accent = Color(0xFF00E676),
                    onClick = {
                        piupiuContext.startActivity(
                            android.content.Intent()
                                .setClassName(piupiuContext, "com.antidop.music.PiuPiuActivity")
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

                val drakorContext = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = "DrakorID",
                    subtitle = "Drama Korea & China sub Indo",
                    icon = Icons.Rounded.Favorite,
                    selected = false,
                    accent = Color(0xFFFF5A5F),
                    onClick = {
                        drakorContext.startActivity(
                            android.content.Intent()
                                .setClassName(drakorContext, "com.antidop.music.DrakorActivity")
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

                val hatsuContext = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = "Hatsu",
                    subtitle = "Baca komik & manhwa",
                    icon = Icons.Rounded.MenuBook,
                    selected = false,
                    accent = Color(0xFF2E9BFF),
                    onClick = {
                        hatsuContext.startActivity(
                            android.content.Intent()
                                .setClassName(hatsuContext, "com.antidop.music.HatsuActivity")
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

                val cuacaContext = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = "Peta Cuaca",
                    subtitle = "Radar hujan, satelit, gempa & topan",
                    icon = Icons.Rounded.Public,
                    selected = false,
                    accent = Color(0xFF1E9BE0),
                    onClick = {
                        cuacaContext.startActivity(
                            android.content.Intent(cuacaContext, com.antidop.music.WeatherMapActivity::class.java)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

                val context = androidx.compose.ui.platform.LocalContext.current
                ModeChoiceCard(
                    title = AppLocaleManager.localized("HD Video Compressor", "Kompres Video HD"),
                    subtitle = AppLocaleManager.localized("Shrink videos for WhatsApp status", "Perkecil video untuk status WhatsApp"),
                    icon = Icons.Rounded.Compress,
                    selected = false,
                    accent = Color(0xFF4FC3F7),
                    onClick = {
                        context.startActivity(
                            android.content.Intent(context, com.antidop.music.CompressorActivity::class.java)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        onDismiss()
                    },
                )

            }
        }
    }
}

@Composable
private fun ModeChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val glow by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(320),
        label = "modeCardGlow",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f + 0.05f * glow))
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.30f * glow), Color.Transparent)
                )
            )
            .border(
                BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    Brush.linearGradient(
                        listOf(
                            if (selected) accent.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.32f),
                            Color.White.copy(alpha = 0.05f),
                        )
                    ),
                ),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    if (selected) Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.78f)))
                    else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.07f)))
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF0B1020) else Color.White,
                modifier = Modifier.size(23.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Compact docked music player bar specifically for Full-Screen Comic Viewer HUD
 * so readers can keep listening and controlling playback without leaving the episode.
 */
@Composable
fun DockedStoryMusicMiniBar(
    onExpandFullPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val meta by playerConnection.mediaMetadata.collectAsState()
    val currentMeta = meta ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()

    val barBg = Color(0xFF14151A).copy(alpha = 0.94f)
    val accentBg = MaterialTheme.colorScheme.primary
    val accentFg = onColorFor(accentBg, minContrast = 4.5f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = barBg,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onExpandFullPlayer)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AsyncImage(
                model = currentMeta.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentMeta.title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                val artistLine = currentMeta.artists.joinToString(", ") { it.name }
                if (artistLine.isNotBlank()) {
                    Text(
                        text = artistLine,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = { playerConnection.seekToPrevious() }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentBg)
                    .clickable { playerConnection.togglePlayPause() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = accentFg,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = { playerConnection.seekToNext() }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onExpandFullPlayer, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
fun StoryPosterCard(
    item: WebtoonSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rankBadge: Int? = item.rankInfo?.currentRank,
    showServerBadge: Boolean = false,
) {
    val context = LocalContext.current
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val fgColor = MaterialTheme.colorScheme.onBackground

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(RoundedCornerShape(14.dp))
                .background(surfaceColor),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.thumbnailUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = item.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .padding(6.dp)
                    .align(Alignment.TopStart),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (rankBadge != null && rankBadge > 0) {
                    RankMedalBadge(rank = rankBadge)
                }
                if (item.isNew) {
                    BadgePill(text = "BARU", containerColor = Color(0xFF00C853))
                } else if (item.isUp) {
                    BadgePill(text = "UP", containerColor = Color(0xFFFF3D57))
                }
                val typeTag = when {
                    item.comicTypeLabel.isNotBlank() -> item.comicTypeLabel.uppercase()
                    item.server == StoryServer.SERVER_1 && item.type == WebtoonType.CANVAS -> "INDIE"
                    else -> ""
                }
                if (typeTag.isNotBlank()) {
                    BadgePill(text = typeTag, containerColor = Color(0xFF2563EB))
                }
                if (showServerBadge) {
                    BadgePill(text = item.server.label, containerColor = Color(0xFF1F2937))
                }
            }

            if (item.latestChapterLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = item.latestChapterLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            } else if (item.likeCount > 0L || item.readCount > 0L) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val isLikes = item.likeCount > 0L
                    Icon(
                        imageVector = if (isLikes) Icons.Rounded.Favorite else Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = WebtoonParser.formatCompactCount(if (isLikes) item.likeCount else item.readCount),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.displayTitle,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = listOfNotNull(
            item.genre.takeIf { it.isNotBlank() },
            item.authorName?.takeIf { it.isNotBlank() },
        ).joinToString(" • ")
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun BadgePill(
    text: String,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    val fg = onColorFor(containerColor, minContrast = 4.5f)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        modifier = modifier,
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

/** Badge peringkat: #1 emas, #2 perak, #3 perunggu (medali), #4 dst. pill rapi. */
@Composable
fun RankMedalBadge(rank: Int, modifier: Modifier = Modifier, large: Boolean = false) {
    val (c1, c2, fg) = when (rank) {
        1 -> Triple(Color(0xFFFFE27A), Color(0xFFE0A100), Color(0xFF3B2A00))
        2 -> Triple(Color(0xFFF1F5F9), Color(0xFF94A3B8), Color(0xFF1E293B))
        3 -> Triple(Color(0xFFF2B27A), Color(0xFFB4631F), Color(0xFF3A1B00))
        else -> Triple(Color(0xFF1F2937), Color(0xFF0F172A), Color.White)
    }
    val medal = rank in 1..3
    val h = if (large) 26.dp else 20.dp
    Row(
        modifier = modifier
            .height(h)
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(c1, c2)))
            .padding(horizontal = if (large) 10.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (medal) {
            Box(
                modifier = Modifier
                    .size(if (large) 14.dp else 11.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.55f)),
            )
        }
        Text(
            text = "#$rank",
            fontSize = if (large) 13.sp else 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
        )
    }
}
