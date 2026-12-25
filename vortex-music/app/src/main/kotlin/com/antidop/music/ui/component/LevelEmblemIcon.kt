/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.antidop.music.dengarbersama.ChatBubbleStyles
import com.antidop.music.dengarbersama.ChatBubbleSurface
import com.antidop.music.streak.LevelGifManager
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.utils.AppLocaleManager
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun LevelEmblemIcon(
    level: Int,
    staticResId: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
) {
    // Emblem level (Canvas animasi, tanpa sayap).
    LevelEmblemCanvas(level = level, modifier = modifier, contentDescription = contentDescription)
}

/** Warna aksen per tier level — selaras palet emblem Canvas tiap level. */
private fun levelTierAccent(level: Int): Color = when (level) {
    1 -> Color(0xFFC9CED8)
    2 -> Color(0xFFE5E9F0)
    3 -> Color(0xFF93C5FD)
    4 -> Color(0xFF6EE7B7)
    5 -> Color(0xFFD8B4FE)
    6 -> Color(0xFF67E8F9)
    7 -> Color(0xFFFDA4AF)
    8 -> Color(0xFFFCD34D)
    9 -> Color(0xFFFBBF24)
    else -> Color(0xFFBAE6FD)
}

private class CelebrationParticle(
    val xFrac: Float,
    val phase: Float,
    val speed: Float,
    val radius: Float,
    val sway: Float,
)

private class BurstPiece(
    val angle: Float,
    val dist: Float,
    val size: Float,
    val spin: Float,
    val colorIndex: Int,
)

/**
 * Perayaan naik level layar penuh.
 *
 * Presentasi saja — trigger/logika level/XP tidak disentuh. Emblem hidup
 * (GIF transisi pengguna bila sudah diunduh, selain itu emblem Canvas
 * beranimasi per tier — bukan gambar statis), cincin cahaya berputar
 * berlawanan arah, partikel naik perlahan, ledakan confetti halus sekali
 * di awal, transisi angka level lama memudar dan angka baru masuk dengan
 * skala + glow warna tier, dan hadiah border avatar/balon chat yang baru
 * terbuka di level ini ditampilkan artwork-nya utuh. Ketuk di mana saja
 * atau tombol Lanjut untuk menutup; musik tidak terganggu.
 */
@Composable
fun LevelUpCelebrationDialog(
    fromLevel: Int,
    toLevel: Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val toSpec = MusicJourneyManager.allLevels.getOrElse(toLevel - 1) { MusicJourneyManager.allLevels.last() }
    val accent = levelTierAccent(toLevel)

    val upGifFile = remember(fromLevel, toLevel) {
        LevelGifManager.getUpGifFile(context, fromLevel, toLevel)
    }
    val loopGifFile = remember(toLevel) {
        LevelGifManager.getLoopGifFile(context, toLevel, ignoreEnabled = true)
    }

    var isShowingLoop by remember(fromLevel, toLevel) { mutableStateOf(false) }
    LaunchedEffect(fromLevel, toLevel, upGifFile) {
        if (upGifFile != null) {
            delay(LevelGifManager.getGifDurationMs(upGifFile))
            isShowingLoop = true
        } else {
            isShowingLoop = true
        }
    }

    // Hadiah yang BARU terbuka karena level ini (katalog yang sama dengan
    // picker: border avatar 41 + balon chat 44, tanpa hardcode nama).
    val unlockedBorders = remember(fromLevel, toLevel) {
        ProfileBorders.all.filter {
            !it.developerOnly && it.mission == null && it.minStreak == 0 &&
                it.minLevel in (fromLevel + 1)..toLevel
        }
    }
    val unlockedBubbles = remember(fromLevel, toLevel) {
        ChatBubbleStyles.all.filter {
            !it.developerOnly && it.minStreak == 0 &&
                it.minLevel in (fromLevel + 1)..toLevel
        }
    }

    // --- Animasi masuk bertahap ---
    var entered by remember(fromLevel, toLevel) { mutableStateOf(false) }
    var flipped by remember(fromLevel, toLevel) { mutableStateOf(false) }
    LaunchedEffect(fromLevel, toLevel) {
        entered = true
        delay(650)
        flipped = true
    }
    fun stage(delayMs: Int) = tween<Float>(620, delayMillis = delayMs, easing = FastOutSlowInEasing)
    val titleIn by animateFloatAsState(if (entered) 1f else 0f, stage(0), label = "lvlTitleIn")
    val emblemIn by animateFloatAsState(if (entered) 1f else 0f, stage(140), label = "lvlEmblemIn")
    val gelarIn by animateFloatAsState(if (entered) 1f else 0f, stage(420), label = "lvlGelarIn")
    val rewardIn by animateFloatAsState(if (entered) 1f else 0f, stage(620), label = "lvlRewardIn")
    val buttonIn by animateFloatAsState(if (entered) 1f else 0f, stage(820), label = "lvlButtonIn")
    val oldNumber by animateFloatAsState(
        if (flipped) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "lvlOldNumber",
    )
    val burst by animateFloatAsState(
        if (entered) 1f else 0f, tween(1900, delayMillis = 260, easing = FastOutSlowInEasing),
        label = "lvlBurst",
    )

    // --- Loop hidup: cincin berputar, glow berdenyut, partikel naik ---
    val loop = rememberInfiniteTransition(label = "lvlCelebrationLoop")
    val ringDeg by loop.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart),
        label = "lvlRing",
    )
    val pulse by loop.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "lvlPulse",
    )
    val drift by loop.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "lvlDrift",
    )

    val particles = remember {
        val rnd = Random(20261225)
        List(46) {
            CelebrationParticle(
                xFrac = rnd.nextFloat(),
                phase = rnd.nextFloat(),
                speed = 0.55f + rnd.nextFloat() * 0.9f,
                radius = 1.4f + rnd.nextFloat() * 2.6f,
                sway = 6f + rnd.nextFloat() * 16f,
            )
        }
    }
    val burstPieces = remember {
        val rnd = Random(777)
        List(64) {
            BurstPiece(
                angle = rnd.nextFloat() * (2f * PI.toFloat()),
                dist = 0.35f + rnd.nextFloat() * 0.85f,
                size = 4f + rnd.nextFloat() * 7f,
                spin = (rnd.nextFloat() - 0.5f) * 720f,
                colorIndex = rnd.nextInt(4),
            )
        }
    }
    val burstColors = listOf(accent, Color.White, Color(0xFFFDE68A), accent.copy(alpha = 0.75f))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF05060A),
                            accent.copy(alpha = 0.14f),
                            Color(0xFF07080D),
                            Color(0xFF05060A),
                        ),
                    ),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Partikel cahaya naik + ledakan confetti halus dari tengah.
            Canvas(Modifier.fillMaxSize()) {
                val glowR = size.minDimension * (0.52f + pulse * 0.05f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.20f + pulse * 0.07f),
                            accent.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = glowR,
                    ),
                    radius = glowR,
                    center = center,
                )
                particles.forEach { p ->
                    val cycle = (p.phase + drift * p.speed) % 1f
                    val y = size.height * (1f - cycle)
                    val x = size.width * p.xFrac +
                        sin((cycle * 2f * PI + p.phase * 6f).toDouble()).toFloat() * p.sway
                    val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin((drift * 40f + p.phase * 20f).toDouble()).toFloat())
                    val edgeFade = (cycle * 6f).coerceAtMost(1f) * ((1f - cycle) * 6f).coerceAtMost(1f)
                    drawCircle(
                        color = accent.copy(alpha = 0.55f * twinkle * edgeFade),
                        radius = p.radius,
                        center = Offset(x, y),
                    )
                }
                if (burst in 0.001f..0.999f) {
                    val maxDist = size.minDimension * 0.62f
                    val alpha = if (burst < 0.55f) 1f else 1f - (burst - 0.55f) / 0.45f
                    burstPieces.forEach { piece ->
                        val travel = burst * piece.dist * maxDist
                        val gravity = burst * burst * size.height * 0.16f
                        val px = center.x + cos(piece.angle) * travel
                        val py = center.y + sin(piece.angle) * travel * 0.82f + gravity
                        rotate(piece.spin * burst, pivot = Offset(px, py)) {
                            drawRoundRect(
                                color = burstColors[piece.colorIndex].copy(alpha = alpha * 0.9f),
                                topLeft = Offset(px - piece.size / 2f, py - piece.size / 4f),
                                size = Size(piece.size, piece.size / 2f),
                                cornerRadius = CornerRadius(piece.size / 4f, piece.size / 4f),
                            )
                        }
                    }
                    // Gelombang kejut cincin sekali di awal.
                    drawCircle(
                        color = accent.copy(alpha = (1f - burst) * 0.35f),
                        radius = burst * size.minDimension * 0.48f,
                        center = center,
                        style = Stroke(width = 2.5f + (1f - burst) * 3f),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))

                // Judul elegan, tanpa emoji, tanpa kata kaku.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        alpha = titleIn
                        translationY = (1f - titleIn) * 26f
                    },
                ) {
                    Text(
                        text = AppLocaleManager.localized("LEVEL UP", "NAIK LEVEL"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        letterSpacing = 6.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    // Transisi angka: lama memudar-menyusut, baru masuk
                    // membesar dengan glow warna tier.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "$fromLevel",
                            fontSize = 44.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White.copy(alpha = 0.85f - oldNumber * 0.5f),
                            modifier = Modifier.graphicsLayer {
                                scaleX = 1f - oldNumber * 0.28f
                                scaleY = 1f - oldNumber * 0.28f
                                translationY = oldNumber * 10f
                            },
                        )
                        Text(
                            text = "›",
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Light,
                            color = accent.copy(alpha = 0.35f + oldNumber * 0.65f),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                        Box(contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(92.dp)) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accent.copy(alpha = (0.30f + pulse * 0.14f) * oldNumber),
                                            Color.Transparent,
                                        ),
                                        center = center,
                                        radius = size.minDimension / 2f,
                                    ),
                                    radius = size.minDimension / 2f,
                                    center = center,
                                )
                            }
                            Text(
                                text = "$toLevel",
                                fontSize = 58.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                modifier = Modifier.graphicsLayer {
                                    val s = 0.55f + oldNumber * 0.45f
                                    scaleX = s
                                    scaleY = s
                                    alpha = 0.25f + oldNumber * 0.75f
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Emblem hidup di dalam cincin cahaya berputar berlawanan.
                Box(
                    modifier = Modifier
                        .size(292.dp)
                        .graphicsLayer {
                            alpha = emblemIn
                            val s = 0.86f + emblemIn * 0.14f
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = center
                        val rOuter = size.minDimension / 2f - 6f
                        // Cincin luar: tiga busur berputar searah jarum jam.
                        listOf(0f to 96f, 140f to 64f, 238f to 44f).forEachIndexed { i, (start, sweep) ->
                            drawArc(
                                color = accent.copy(alpha = 0.85f - i * 0.22f),
                                startAngle = ringDeg + start,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = Offset(c.x - rOuter, c.y - rOuter),
                                size = Size(rOuter * 2f, rOuter * 2f),
                                style = Stroke(width = 3.2f, cap = StrokeCap.Round),
                            )
                        }
                        // Cincin dalam: titik-titik berputar berlawanan.
                        val rInner = rOuter - 17f
                        repeat(28) { i ->
                            val ang = (-ringDeg * 1.35f + i * (360f / 28f)) * PI.toFloat() / 180f
                            val tw = 0.35f + 0.65f *
                                (0.5f + 0.5f * sin((drift * 28f + i * 0.9f).toDouble()).toFloat())
                            drawCircle(
                                color = accent.copy(alpha = 0.55f * tw),
                                radius = if (i % 7 == 0) 3.4f else 2f,
                                center = Offset(c.x + cos(ang) * rInner, c.y + sin(ang) * rInner),
                            )
                        }
                        // Sapuan kilau melintasi emblem.
                        val shineAng = (ringDeg * 2.2f % 360f) * PI.toFloat() / 180f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                                center = Offset(
                                    c.x + cos(shineAng) * rOuter * 0.55f,
                                    c.y + sin(shineAng) * rOuter * 0.55f,
                                ),
                                radius = rOuter * 0.55f,
                            ),
                            radius = rOuter * 0.55f,
                            center = Offset(
                                c.x + cos(shineAng) * rOuter * 0.55f,
                                c.y + sin(shineAng) * rOuter * 0.55f,
                            ),
                        )
                    }
                    val currentGif = if (isShowingLoop) loopGifFile else upGifFile
                    AnimatedContent(
                        targetState = currentGif?.absolutePath,
                        transitionSpec = {
                            fadeIn(tween(350)) togetherWith fadeOut(tween(200))
                        },
                        label = "levelUpEmblem",
                    ) { gifPath ->
                        if (gifPath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(java.io.File(gifPath))
                                    .crossfade(true)
                                    .build(),
                                contentDescription = AppLocaleManager.localized(
                                    "Level $toLevel emblem",
                                    "Emblem Level $toLevel",
                                ),
                                modifier = Modifier.size(228.dp),
                                contentScale = ContentScale.Fit,
                            )
                        } else {
                            // Tanpa GIF unduhan: emblem Canvas beranimasi
                            // khas tier level ini, bukan gambar statis.
                            LevelEmblemCanvas(
                                level = toLevel,
                                modifier = Modifier.size(228.dp),
                                contentDescription = AppLocaleManager.localized(
                                    "Level $toLevel emblem",
                                    "Emblem Level $toLevel",
                                ),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        alpha = gelarIn
                        translationY = (1f - gelarIn) * 22f
                    },
                ) {
                    Text(
                        text = toSpec.title,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = toSpec.subtitle,
                        fontSize = 14.sp,
                        color = Color(0xFFCBD5E1),
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }

                // Hadiah yang baru terbuka di level ini.
                if (unlockedBorders.isNotEmpty() || unlockedBubbles.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer {
                            alpha = rewardIn
                            translationY = (1f - rewardIn) * 22f
                        },
                    ) {
                        Text(
                            text = AppLocaleManager.localized(
                                "UNLOCKED AT THIS LEVEL",
                                "TERBUKA DI LEVEL INI",
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent.copy(alpha = 0.9f),
                            letterSpacing = 3.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            unlockedBorders.forEach { def ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(140.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White.copy(alpha = 0.055f))
                                        .border(
                                            1.dp,
                                            accent.copy(alpha = 0.28f),
                                            RoundedCornerShape(20.dp),
                                        )
                                        .padding(vertical = 10.dp, horizontal = 8.dp),
                                ) {
                                    // Artwork border utuh, tidak kepotong.
                                    ProfileBorderPreview(
                                        def = def,
                                        size = 118.dp,
                                        avatarUri = null,
                                        height = 96.dp,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = def.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = AppLocaleManager.localized(
                                            "Avatar border · ${def.requirementLabel()}",
                                            "Border avatar · ${def.requirementLabel()}",
                                        ),
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            unlockedBubbles.forEach { style ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .width(140.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White.copy(alpha = 0.055f))
                                        .border(
                                            1.dp,
                                            accent.copy(alpha = 0.28f),
                                            RoundedCornerShape(20.dp),
                                        )
                                        .padding(vertical = 10.dp, horizontal = 10.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(96.dp)
                                            .padding(horizontal = 4.dp, vertical = 14.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        ChatBubbleSurface(style = style, isOwn = true) {
                                            Text(
                                                text = style.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(
                                                    horizontal = 16.dp,
                                                    vertical = 11.dp,
                                                ),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = style.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = AppLocaleManager.localized(
                                            "Chat bubble · ${style.requirementLabel()}",
                                            "Balon chat · ${style.requirementLabel()}",
                                        ),
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = buttonIn
                            translationY = (1f - buttonIn) * 18f
                        }
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.62f)),
                            ),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        )
                        .padding(horizontal = 52.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = AppLocaleManager.localized("Continue", "Lanjut"),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0B0D12),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = AppLocaleManager.localized(
                        "Tap anywhere to close",
                        "Ketuk di mana saja untuk menutup",
                    ),
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.42f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer { alpha = buttonIn },
                )
            }
        }
    }
}
