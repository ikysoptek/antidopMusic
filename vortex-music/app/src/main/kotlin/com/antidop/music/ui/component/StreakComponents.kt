/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.antidop.music.R
import com.antidop.music.streak.StreakFlameVisual
import com.antidop.music.streak.StreakManager
import com.antidop.music.streak.StreakState
import com.antidop.music.streak.StreakTier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StreakFlameIcon(
    tier: StreakTier,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    animated: Boolean = true,
    animationTriggerToken: Int = 0,
    previousTier: StreakTier? = null,
) {
    StreakFlameIcon(
        flame = tier.toVisual(),
        modifier = modifier,
        size = size,
        animated = animated,
        animationTriggerToken = animationTriggerToken,
        previousGlowColor = previousTier?.glowColor,
    )
}

/**
 * 3D Glossy Sculpted Flame Icon that smoothly morphs its colors, aura, and thickness across
 * the automatic [StreakTier] evolution levels, and plays a Level-Up / Color-Change burst
 * animation whenever the user's daily streak increases.
 */
@Composable
fun StreakFlameIcon(
    flame: StreakFlameVisual,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    animated: Boolean = true,
    animationTriggerToken: Int = 0,
    previousGlowColor: Color? = null,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "streakFlame")
    // Flame scaling 1.0 -> 1.08 -> 1.0 as requested
    val flicker by infiniteTransition.animateFloat(
        initialValue = 1.00f,
        targetValue = if (animated && !flame.isUnlit) 1.08f else 1.00f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flameFlicker"
    )
    // Glow naik-turun
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.62f,
        targetValue = if (animated && !flame.isUnlit) 1.08f else 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flameGlowPulse"
    )
    // Partikel kecil naik / efek ember (0f -> 1f continuous loop)
    val emberPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (animated && !flame.isUnlit) 1f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flameEmberPhase"
    )
    // Sedikit rotasi
    val sway by infiniteTransition.animateFloat(
        initialValue = -2.2f,
        targetValue = if (animated && !flame.isUnlit) 2.2f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flameSway"
    )

    val animOuterColor by animateColorAsState(
        targetValue = flame.outerColor,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "flameOuterColor"
    )
    val animMidColor by animateColorAsState(
        targetValue = flame.midColor,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "flameMidColor"
    )
    val animCoreColor by animateColorAsState(
        targetValue = flame.coreColor,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "flameCoreColor"
    )
    val animGlowColor by animateColorAsState(
        targetValue = flame.glowColor,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "flameGlowColor"
    )
    val animThicknessScale by animateFloatAsState(
        targetValue = flame.thicknessScale.coerceIn(0.80f, 1.45f),
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "flameThicknessScale"
    )
    val animThickAuraAlpha by animateFloatAsState(
        targetValue = if (flame.isThickFlame) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "flameThickAuraAlpha"
    )

    val burstProgress = remember { Animatable(1f) }
    LaunchedEffect(animationTriggerToken, flame.id) {
        if (animationTriggerToken > 0) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 950, easing = LinearOutSlowInEasing)
            )
        }
    }

    val bp = burstProgress.value
    val isBursting = bp < 0.99f
    val surgeWave = if (isBursting) {
        sin(bp * PI).toFloat() * (1f - bp * 0.45f)
    } else {
        0f
    }
    val burstWobble = if (isBursting) {
        sin(bp * PI * 5f).toFloat() * (1f - bp) * 8.5f
    } else {
        0f
    }

    // Intensitas glow berdasarkan streak / tier
    val tierGlowIntensity = when {
        flame.isUnlit -> 0.14f
        flame.minLevel >= 365 -> 0.92f
        flame.minLevel >= 100 -> 0.82f
        flame.minLevel >= 30 -> 0.72f
        flame.minLevel >= 7 -> 0.58f
        else -> 0.45f
    }

    val auraPath = remember { Path() }
    val outerPath = remember { Path() }
    val midPath = remember { Path() }
    val corePath = remember { Path() }
    val sheenPath = remember { Path() }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.56f
        val widthFactor = animThicknessScale
        val bodyScaleX = (0.95f + (widthFactor - 1.0f) * 0.35f).coerceIn(0.88f, 1.15f)

        // Bounded soft backdrop aura behind the flame belly
        val glowRadius = (w * (0.38f * glowPulse + 0.08f * surgeWave)).coerceAtMost(w * 0.49f)
        val activeGlowAlpha = ((tierGlowIntensity * 0.72f * glowPulse) + 0.24f * surgeWave).coerceIn(0.06f, 0.85f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animGlowColor.copy(alpha = activeGlowAlpha),
                    animOuterColor.copy(alpha = (activeGlowAlpha * 0.38f).coerceAtMost(0.55f)),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = glowRadius.coerceAtLeast(1f)
            ),
            radius = glowRadius.coerceAtLeast(1f),
            center = Offset(cx, cy)
        )

        // Delicate rising ember sparks on medium/large icons (kept clean & uncluttered on 24dp–32dp badges)
        if (!flame.isUnlit && animated && size >= 36.dp) {
            val emberCount = when {
                size >= 84.dp && flame.minLevel >= 100 -> 10
                size >= 84.dp && flame.minLevel >= 30 -> 8
                size >= 84.dp -> 6
                else -> 4
            }
            for (i in 0 until emberCount) {
                val offsetSeed = i.toFloat() / emberCount.toFloat()
                val p = (emberPhase + offsetSeed) % 1f
                val emberY = h * (0.72f - p * 0.62f)
                val horizontalSpread = sin((p * 2.1f + i * 1.4f) * PI.toFloat()) * w * 0.12f * bodyScaleX
                val baseSpread = ((i % 5) - 2) * w * 0.065f * (1f - p * 0.35f)
                val emberX = (cx + baseSpread + horizontalSpread).coerceIn(w * 0.10f, w * 0.90f)
                val emberAlpha = (sin(p * PI).toFloat() * (0.50f + 0.32f * tierGlowIntensity)).coerceIn(0f, 0.90f)
                val emberRadius = (w * (0.026f - 0.014f * p)).coerceAtLeast(0.8f)
                val emberColor = when (i % 3) {
                    0 -> animCoreColor
                    1 -> animMidColor
                    else -> animOuterColor
                }

                drawCircle(
                    color = animGlowColor.copy(alpha = emberAlpha * 0.36f),
                    radius = emberRadius * 2.0f,
                    center = Offset(emberX, emberY)
                )
                drawCircle(
                    color = emberColor.copy(alpha = emberAlpha),
                    radius = emberRadius,
                    center = Offset(emberX, emberY)
                )
            }
        }

        if (isBursting && !flame.isUnlit) {
            val fadeAlpha = (1f - bp).coerceIn(0f, 1f)
            val prevRingColor = previousGlowColor ?: animOuterColor

            val outerRingRadius = w * (0.22f + 0.78f * bp)
            drawCircle(
                color = prevRingColor.copy(alpha = 0.65f * fadeAlpha),
                radius = outerRingRadius,
                center = Offset(cx, cy),
                style = Stroke(width = (w * 0.055f * fadeAlpha).coerceAtLeast(1f))
            )

            val innerBp = ((bp - 0.08f) / 0.92f).coerceIn(0f, 1f)
            if (innerBp > 0f) {
                val innerFade = (1f - innerBp).coerceIn(0f, 1f)
                val innerRingRadius = w * (0.16f + 0.66f * innerBp)
                drawCircle(
                    color = animCoreColor.copy(alpha = 0.85f * innerFade),
                    radius = innerRingRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = (w * 0.04f * innerFade).coerceAtLeast(1f))
                )
            }

            val sparkCount = 14
            for (i in 0 until sparkCount) {
                val seed = i.toFloat() / sparkCount.toFloat()
                val angle = (seed * 2f * PI + bp * 2.4f * (if (i % 2 == 0) 1f else -1f)).toFloat()
                val radialDist = w * (0.14f + 0.56f * bp * (0.65f + 0.35f * sin(i * 1.7f)))
                val riseOffset = h * (0.24f * bp * (0.4f + 0.4f * ((i % 4) / 3f)))
                val sx = (cx + cos(angle) * radialDist * 0.75f).coerceIn(w * 0.04f, w * 0.96f)
                val sy = ((cy + h * 0.08f) + sin(angle) * radialDist * 0.35f - riseOffset).coerceIn(h * 0.04f, h * 0.96f)
                val sparkRadius = w * (0.040f * (1f - bp * 0.7f)) * (if (i % 3 == 0) 1.25f else 0.85f)
                val sparkColor = when (i % 3) {
                    0 -> animCoreColor
                    1 -> animMidColor
                    else -> animOuterColor
                }
                drawCircle(
                    color = sparkColor.copy(alpha = (fadeAlpha * 0.95f).coerceIn(0f, 1f)),
                    radius = sparkRadius.coerceAtLeast(1f),
                    center = Offset(sx, sy)
                )
            }
        }

        val scaleSurgeX = 1f + surgeWave * 0.24f
        val scaleSurgeY = 1f + surgeWave * 0.12f
        val flameScaleX = bodyScaleX * (1.0f + (flicker - 1.0f) * 0.42f) * scaleSurgeX
        val flameScaleY = (1.0f + (widthFactor - 1.0f) * 0.08f) * (1.0f + (flicker - 1.0f) * 0.55f) * scaleSurgeY
        val deepOuterColor = lerp(animOuterColor, Color.Black, 0.14f)
        val upperOuterTint = lerp(animMidColor, animCoreColor, 0.22f)

        withTransform({
            scale(
                scaleX = flameScaleX,
                scaleY = flameScaleY,
                pivot = Offset(cx, h * 0.86f)
            )
            rotate(degrees = sway * 0.78f + burstWobble, pivot = Offset(cx, h * 0.84f))
        }) {
            // 1. Evolved Tier Thick Outer Aura matching the sculpted 3-tongue silhouette
            if (animThickAuraAlpha > 0.01f) {
                populateSculptedFlameOuterPath(
                    path = auraPath,
                    w = w,
                    h = h,
                    scaleX = 1.09f,
                    scaleY = 1.045f,
                    anchorX = cx,
                    anchorY = h * 0.62f,
                )
                drawPath(
                    path = auraPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            animMidColor.copy(alpha = 0.42f * animThickAuraAlpha),
                            animOuterColor.copy(alpha = 0.52f * animThickAuraAlpha),
                            animOuterColor.copy(alpha = 0.28f * animThickAuraAlpha),
                        ),
                        startY = h * 0.05f,
                        endY = h * 0.94f
                    )
                )
                drawPath(
                    path = auraPath,
                    color = animGlowColor.copy(alpha = 0.34f * animThickAuraAlpha),
                    style = Stroke(width = (w * 0.028f).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 2. Crisp Modern 3-Tongue Glossy Outer Silhouette with rounded belly
            populateSculptedFlameOuterPath(
                path = outerPath,
                w = w,
                h = h,
            )
            drawPath(
                path = outerPath,
                brush = Brush.verticalGradient(
                    0.00f to upperOuterTint,
                    0.38f to animMidColor,
                    0.78f to animOuterColor,
                    1.00f to deepOuterColor,
                    startY = h * 0.08f,
                    endY = h * 0.91f
                )
            )
            // Subtle crisp silhouette contour for punchy separation on both light and dark surfaces
            drawPath(
                path = outerPath,
                color = lerp(animOuterColor, Color.Black, 0.22f).copy(alpha = if (flame.isUnlit) 0.42f else 0.32f),
                style = Stroke(width = (w * 0.022f).coerceAtLeast(0.9f), join = StrokeJoin.Round)
            )

            // 3. Sculpted 2-Tongue Warm Mid-Flame Ribbon
            midPath.reset()
            midPath.apply {
                moveTo(w * 0.50f, h * 0.85f)
                cubicTo(w * 0.34f, h * 0.85f, w * 0.25f, h * 0.75f, w * 0.25f, h * 0.61f)
                cubicTo(w * 0.25f, h * 0.46f, w * 0.37f, h * 0.34f, w * 0.49f, h * 0.24f)
                cubicTo(w * 0.54f, h * 0.34f, w * 0.57f, h * 0.42f, w * 0.59f, h * 0.48f)
                cubicTo(w * 0.63f, h * 0.46f, w * 0.67f, h * 0.43f, w * 0.69f, h * 0.41f)
                cubicTo(w * 0.73f, h * 0.50f, w * 0.75f, h * 0.55f, w * 0.75f, h * 0.61f)
                cubicTo(w * 0.75f, h * 0.75f, w * 0.66f, h * 0.85f, w * 0.50f, h * 0.85f)
                close()
            }
            drawPath(
                path = midPath,
                brush = Brush.verticalGradient(
                    0.00f to lerp(animCoreColor, animMidColor, 0.28f),
                    0.55f to animCoreColor.copy(alpha = 0.88f),
                    1.00f to lerp(animMidColor, animOuterColor, 0.25f),
                    startY = h * 0.24f,
                    endY = h * 0.85f
                )
            )

            // 4. Radiant Hot Inner Core Heart
            corePath.reset()
            corePath.apply {
                moveTo(w * 0.50f, h * 0.82f)
                cubicTo(w * 0.40f, h * 0.82f, w * 0.35f, h * 0.74f, w * 0.35f, h * 0.64f)
                cubicTo(w * 0.35f, h * 0.55f, w * 0.42f, h * 0.47f, w * 0.50f, h * 0.41f)
                cubicTo(w * 0.57f, h * 0.47f, w * 0.63f, h * 0.55f, w * 0.63f, h * 0.64f)
                cubicTo(w * 0.63f, h * 0.74f, w * 0.59f, h * 0.82f, w * 0.50f, h * 0.82f)
                close()
            }
            drawPath(
                path = corePath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (flame.isUnlit) 0.48f else 0.94f + 0.06f * surgeWave).coerceAtMost(1f)),
                        animCoreColor.copy(alpha = 0.92f),
                        animMidColor.copy(alpha = 0.0f)
                    ),
                    center = Offset(cx, h * 0.65f),
                    radius = w * (0.24f + 0.08f * surgeWave)
                )
            )

            // 5. Sleek Glossy Crescent Specular Highlight on left belly
            sheenPath.reset()
            sheenPath.apply {
                moveTo(w * 0.245f, h * 0.50f)
                cubicTo(
                    w * 0.215f, h * 0.60f,
                    w * 0.230f, h * 0.71f,
                    w * 0.320f, h * 0.785f
                )
            }
            drawPath(
                path = sheenPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (flame.isUnlit) 0.24f else 0.58f),
                        Color.Transparent
                    ),
                    startY = h * 0.50f,
                    endY = h * 0.785f
                ),
                style = Stroke(width = (w * 0.036f).coerceAtLeast(1.1f), cap = StrokeCap.Round)
            )

            if (size >= 40.dp) {
                drawCircle(
                    color = Color.White.copy(alpha = if (flame.isUnlit) 0.22f else 0.55f),
                    radius = (w * 0.022f).coerceAtLeast(1f),
                    center = Offset(w * 0.270f, h * 0.415f)
                )
            }
        }
    }
}

private fun populateSculptedFlameOuterPath(
    path: Path,
    w: Float,
    h: Float,
    scaleX: Float = 1f,
    scaleY: Float = 1f,
    anchorX: Float = w * 0.5f,
    anchorY: Float = h * 0.5f,
) {
    fun px(nx: Float): Float = anchorX + (nx * w - anchorX) * scaleX
    fun py(ny: Float): Float = anchorY + (ny * h - anchorY) * scaleY

    path.reset()
    path.moveTo(px(0.50f), py(0.91f))
    // Bottom bowl -> left belly
    path.cubicTo(px(0.27f), py(0.91f), px(0.15f), py(0.77f), px(0.15f), py(0.59f))
    // Left belly -> plump curved left tongue tip
    path.cubicTo(px(0.15f), py(0.43f), px(0.19f), py(0.32f), px(0.26f), py(0.25f))
    // Left tip -> left U-valley notch
    path.cubicTo(px(0.29f), py(0.31f), px(0.31f), py(0.36f), px(0.34f), py(0.36f))
    // Main central flame crown sweeping up cleanly
    path.cubicTo(px(0.36f), py(0.20f), px(0.42f), py(0.12f), px(0.50f), py(0.08f))
    // Main crown -> right U-valley notch
    path.cubicTo(px(0.58f), py(0.16f), px(0.60f), py(0.28f), px(0.64f), py(0.37f))
    // Right valley -> curved right flame tongue tip
    path.cubicTo(px(0.68f), py(0.34f), px(0.71f), py(0.27f), px(0.75f), py(0.23f))
    // Right tongue -> plump right belly -> bottom bowl
    path.cubicTo(px(0.83f), py(0.35f), px(0.85f), py(0.47f), px(0.85f), py(0.59f))
    path.cubicTo(px(0.85f), py(0.77f), px(0.73f), py(0.91f), px(0.50f), py(0.91f))
    path.close()
}

/**
 * Automatic Home Screen Streak Banner Card:
 * - Displays active 3D flame for the user's current automatic streak
 * - Shows "<N> hari berturut-turut" and current evolution tier badge
 */
@Composable
fun HomeStreakCard(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        StreakManager.ensureInitialized(context)
    }

    val streakState by StreakManager.state.collectAsState()
    var showModal by rememberSaveable { mutableStateOf(false) }

    val activeFlame = streakState.activeFlame
    val animatedStreakCount by animateIntAsState(
        targetValue = streakState.currentStreak.coerceAtLeast(1),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "homeStreakCount"
    )
    val animatedGlowColor by animateColorAsState(
        targetValue = activeFlame.glowColor,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "homeStreakGlow"
    )
    val animatedOuterColor by animateColorAsState(
        targetValue = activeFlame.outerColor,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "homeStreakOuter"
    )
    val animatedCoreColor by animateColorAsState(
        targetValue = activeFlame.coreColor,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "homeStreakCore"
    )

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val cardBg = if (isDark) Color(0xFF141518) else Color(0xFFF2F3F7)
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }
    val primaryTextColor = if (isDark) Color.White else Color(0xFF0E1015)
    val secondaryTextColor = if (isDark) Color(0xFF9EA2AE) else Color(0xFF5A6070)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(cardBg, RoundedCornerShape(18.dp))
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedGlowColor.copy(alpha = if (!activeFlame.isUnlit) 0.28f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.height * 0.62f, size.height * 0.5f),
                        radius = size.height * 1.15f
                    ),
                    radius = size.height * 1.15f,
                    center = Offset(size.height * 0.62f, size.height * 0.5f)
                )
            }
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable {
                showModal = true
            }
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("home_streak_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StreakFlameIcon(
                flame = activeFlame,
                size = 48.dp,
                animationTriggerToken = streakState.animationTriggerToken,
                previousGlowColor = streakState.previousTier.glowColor,
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = primaryTextColor
                            )
                        ) {
                            append("$animatedStreakCount")
                        }
                        withStyle(
                            SpanStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryTextColor
                            )
                        ) {
                            append(
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    if (animatedStreakCount == 1) " day streak" else " days streak",
                                    " hari berturut-turut"
                                )
                            )
                        }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "${activeFlame.title} • ${activeFlame.badgeLabel}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = animatedOuterColor.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, animatedGlowColor.copy(alpha = 0.40f)),
            ) {
                Text(
                    text = activeFlame.levelRangeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) animatedCoreColor else animatedOuterColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }

    if (showModal) {
        StreakDetailModalDialog(
            state = streakState,
            onDismiss = { showModal = false }
        )
    }
}

@Composable
fun StreakDetailModalDialog(
    state: StreakState,
    avatarUri: String? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeFlame = state.activeFlame

    val animatedCount by animateIntAsState(
        targetValue = state.currentStreak,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "modalStreakCount"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = state.tierProgress,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "tierProgress"
    )
    val animatedGlow by animateColorAsState(
        targetValue = activeFlame.glowColor,
        animationSpec = tween(durationMillis = 600),
        label = "modalGlow"
    )
    val animatedOuter by animateColorAsState(
        targetValue = activeFlame.outerColor,
        animationSpec = tween(durationMillis = 600),
        label = "modalOuter"
    )
    val animatedCore by animateColorAsState(
        targetValue = activeFlame.coreColor,
        animationSpec = tween(durationMillis = 600),
        label = "modalCore"
    )

    // Live countdown to 00:00 midnight reset
    var countdownText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalDateTime.now()
            val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
            val dur = Duration.between(now, midnight)
            val hours = dur.toHours()
            val minutes = dur.toMinutesPart()
            val seconds = dur.toSecondsPart()
            countdownText = String.format("%02d:%02d:%02d", hours, minutes, seconds)
            delay(1_000L)
        }
    }

    val exportStreakLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = StreakManager.exportStreakToUri(context, uri)
                Toast.makeText(
                    context,
                    if (ok) {
                        com.antidop.music.utils.AppLocaleManager.localized(
                            "Streak data backed up to file!",
                            "Data Streak berhasil dicadangkan ke file!"
                        )
                    } else {
                        com.antidop.music.utils.AppLocaleManager.localized(
                            "Failed to back up streak",
                            "Gagal mencadangkan streak"
                        )
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importStreakLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = StreakManager.importStreakFromUri(context, uri)
                Toast.makeText(
                    context,
                    if (ok) {
                        com.antidop.music.utils.AppLocaleManager.localized(
                            "Streak data restored from file!",
                            "Data Streak berhasil dipulihkan dari file!"
                        )
                    } else {
                        com.antidop.music.utils.AppLocaleManager.localized(
                            "Invalid streak backup file",
                            "File cadangan streak tidak valid"
                        )
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val isDarkDialog = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val dialogBg = if (isDarkDialog) Color(0xFF12141B) else MaterialTheme.colorScheme.surface
    val cardInnerBg = if (isDarkDialog) Color(0xFF171A24) else MaterialTheme.colorScheme.surfaceContainerLow
    val sectionBg = if (isDarkDialog) Color(0xFF1A1D26) else MaterialTheme.colorScheme.surfaceContainer
    val rowBg = if (isDarkDialog) Color(0xFF222633) else MaterialTheme.colorScheme.surfaceContainerHigh
    val titleColor = if (isDarkDialog) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (isDarkDialog) Color(0xFFB4B9C6) else MaterialTheme.colorScheme.onSurfaceVariant
    val mutedColor = if (isDarkDialog) Color(0xFF9EA4B3) else MaterialTheme.colorScheme.onSurfaceVariant
    val accentReadable = if (isDarkDialog) animatedCore else animatedOuter

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = dialogBg,
            border = BorderStroke(1.2.dp, animatedGlow.copy(alpha = 0.48f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardInnerBg)
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        animatedGlow.copy(alpha = if (activeFlame.isUnlit) 0.10f else if (isDarkDialog) 0.34f else 0.22f),
                                        animatedOuter.copy(alpha = if (activeFlame.isUnlit) 0.04f else 0.10f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                                    radius = size.width * 0.55f
                                ),
                                radius = size.width * 0.55f,
                                center = Offset(size.width * 0.5f, size.height * 0.42f)
                            )
                        }
                        .border(1.dp, animatedGlow.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StreakFlameIcon(
                            flame = activeFlame,
                            size = 100.dp,
                            animationTriggerToken = state.animationTriggerToken,
                            previousGlowColor = state.previousTier.glowColor,
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                if (animatedCount == 1) "$animatedCount day streak" else "$animatedCount days streak",
                                "$animatedCount hari berturut-turut"
                            ),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = titleColor
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Surface(
                            shape = CircleShape,
                            color = animatedOuter.copy(alpha = if (isDarkDialog) 0.24f else 0.16f),
                            border = BorderStroke(1.dp, animatedGlow.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "${activeFlame.levelRangeText} • ${activeFlame.badgeLabel}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentReadable,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = activeFlame.description,
                            fontSize = 12.sp,
                            color = subColor,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val nextTier = state.nextTier
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (nextTier != null) {
                                        com.antidop.music.utils.AppLocaleManager.localized(
                                            "Next: ${nextTier.badgeLabel} (Level ${nextTier.minLevel})",
                                            "Menuju ${nextTier.badgeLabel} (Level ${nextTier.minLevel})"
                                        )
                                    } else {
                                        com.antidop.music.utils.AppLocaleManager.localized(
                                            "Highest Flame Color Reached (Level 201+)",
                                            "Warna Api Tertinggi Tercapai (Level 201+)"
                                        )
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = subColor
                                )
                                val remDays = if (nextTier != null) (nextTier.minLevel - state.currentStreak).coerceAtLeast(0) else 0
                                Text(
                                    text = if (nextTier != null) {
                                        com.antidop.music.utils.AppLocaleManager.localized(
                                            "$remDays days left",
                                            "$remDays hari lagi"
                                        )
                                    } else {
                                        "MAX"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentReadable
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape),
                                color = accentReadable,
                                trackColor = titleColor.copy(alpha = 0.12f),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreakStatBox(
                        label = com.antidop.music.utils.AppLocaleManager.localized("Today", "Hari Ini"),
                        value = if (state.listenedToday) {
                            com.antidop.music.utils.AppLocaleManager.localized("Done ✓", "Selesai ✓")
                        } else {
                            com.antidop.music.utils.AppLocaleManager.localized("Not yet", "Belum")
                        },
                        valueColor = if (state.listenedToday) Color(0xFF16A34A) else Color(0xFFD97706),
                        modifier = Modifier.weight(1f)
                    )
                    StreakStatBox(
                        label = com.antidop.music.utils.AppLocaleManager.localized("Best Record", "Rekor Terbaik"),
                        value = com.antidop.music.utils.AppLocaleManager.localized(
                            "${state.longestStreak} Days",
                            "${state.longestStreak} Hari"
                        ),
                        valueColor = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    StreakStatBox(
                        label = "Reset 00:00",
                        value = countdownText,
                        valueColor = accentReadable,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Read-only automatic evolution tiers
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(sectionBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "Flame Color Evolution Levels",
                            "Level Evolusi Warna Api"
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleColor
                    )
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "Flame color evolves automatically as your daily listening streak grows",
                            "Warna api berevolusi otomatis seiring bertambahnya hari mendengarkan musik"
                        ),
                        fontSize = 11.sp,
                        color = mutedColor
                    )

                    StreakTier.evolutionTiers.forEach { itemTier ->
                        val isCurrentActive = state.tier == itemTier
                        val isUnlocked = state.currentStreak >= itemTier.minLevel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCurrentActive) itemTier.outerColor.copy(alpha = 0.20f)
                                    else rowBg
                                )
                                .border(
                                    1.dp,
                                    if (isCurrentActive) itemTier.glowColor.copy(alpha = 0.65f)
                                    else titleColor.copy(alpha = 0.08f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StreakFlameIcon(
                                tier = itemTier,
                                size = 32.dp,
                                animated = isCurrentActive
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${itemTier.levelRangeText} • ${itemTier.badgeLabel}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrentActive) (if (isDarkDialog) itemTier.coreColor else itemTier.outerColor) else titleColor
                                )
                                Text(
                                    text = itemTier.title,
                                    fontSize = 11.sp,
                                    color = mutedColor
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isCurrentActive -> itemTier.outerColor
                                    isUnlocked -> Color(0xFF16A34A).copy(alpha = 0.16f)
                                    else -> titleColor.copy(alpha = 0.08f)
                                }
                            ) {
                                Text(
                                    text = when {
                                        isCurrentActive -> com.antidop.music.utils.AppLocaleManager.localized("Active ✓", "Aktif ✓")
                                        isUnlocked -> com.antidop.music.utils.AppLocaleManager.localized("Unlocked", "Terbuka")
                                        else -> "Lv.${itemTier.minLevel}"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isCurrentActive -> Color.White
                                        isUnlocked -> Color(0xFF16A34A)
                                        else -> mutedColor
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Hadiah border per milestone streak (katalog yang sama
                // dengan picker border): 3/7/14/21/30/60/100 hari.
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized(
                        "Border rewards by streak", "Hadiah border dari streak"
                    ),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor
                )
                Spacer(modifier = Modifier.height(6.dp))
                listOf(3, 7, 14, 21, 30, 60, 100).forEach { days ->
                    val defs = ProfileBorders.all.filter { it.minStreak == days }
                    if (defs.isNotEmpty()) {
                        BorderRewardRow(
                            defs = defs,
                            avatarUri = avatarUri,
                            unlocked = state.currentStreak >= days,
                            label = "Streak $days hari — Hadiah: Border " +
                                defs.joinToString(" + ") { it.name },
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val stamp = LocalDateTime.now()
                                .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
                            exportStreakLauncher.launch("Streak_${state.currentStreak}d_$stamp.streak.json")
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, animatedGlow.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.backup),
                            contentDescription = null,
                            tint = titleColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(com.antidop.music.utils.AppLocaleManager.localized("Save File", "Simpan File"), color = titleColor, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            importStreakLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, titleColor.copy(alpha = 0.28f))
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.restore),
                            contentDescription = null,
                            tint = titleColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(com.antidop.music.utils.AppLocaleManager.localized("Restore File", "Pulihkan File"), color = titleColor, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = animatedOuter,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StreakStatBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isDark) Color(0xFF1A1D26) else MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = if (isDark) Color(0xFF9EA4B3) else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1
        )
    }
}
