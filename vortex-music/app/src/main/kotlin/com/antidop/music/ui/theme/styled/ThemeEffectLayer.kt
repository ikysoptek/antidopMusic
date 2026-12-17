/**
 * Antidop Musik Project (C) 2026
 *
 * Centralized, zero-allocation Canvas particle effect engine & backdrop renderer
 * for Antidop Styled Themes ("Tema Bergaya").
 */

package com.antidop.music.ui.theme.styled

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.antidop.music.ui.theme.rememberReduceMotionEnabled
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Static theme background layer (solid or multi-stop gradient + readability scrim).
 * Zero animation cost; runs smoothly even when particle effects are OFF or paused.
 */
@Composable
fun ThemeBackdropLayer(
    theme: ThemeSpec,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = theme.resolvePalette(isDark)
    val gradientStops = palette.gradientColors
    val fallbackBg = palette.backgroundColor
    val scrim = palette.scrimColor

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val baseBrush = if (gradientStops.size >= 2) {
                    Brush.verticalGradient(colors = gradientStops)
                } else {
                    null
                }
                val scrimBrush = if (palette.scrimAlpha > 0.005f && gradientStops.size >= 2) {
                    Brush.verticalGradient(
                        colors = listOf(
                            scrim,
                            scrim.copy(alpha = (palette.scrimAlpha * 0.72f).coerceIn(0f, 0.85f)),
                        )
                    )
                } else {
                    null
                }
                onDrawBehind {
                    if (baseBrush != null) {
                        drawRect(brush = baseBrush)
                    } else {
                        drawRect(color = fallbackBg)
                    }
                    if (scrimBrush != null) {
                        drawRect(brush = scrimBrush)
                    }
                }
            }
    )
}

@Stable
data class EffectPowerGuardState(
    val isForeground: Boolean = true,
    val isScreenInteractive: Boolean = true,
    val isPowerSaveOrLowBattery: Boolean = false,
)

/**
 * Tracks lifecycle foreground status, screen interactive status, Android Power Save mode,
 * and low-battery threshold so the particle engine halts completely in background / battery saver.
 */
@Composable
fun rememberEffectPowerGuardState(
    pauseOnBatterySaver: Boolean,
    lowBatteryThresholdPercent: Int = 20,
): EffectPowerGuardState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    var isScreenInteractive by remember { mutableStateOf(true) }
    var isPowerSaveOrLow by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context, pauseOnBatterySaver, lowBatteryThresholdPercent) {
        val powerMgr = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryMgr = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        fun refreshSystemPower() {
            isScreenInteractive = powerMgr?.isInteractive ?: true
            if (!pauseOnBatterySaver) {
                isPowerSaveOrLow = false
                return
            }
            val saveMode = powerMgr?.isPowerSaveMode == true
            val batteryPct = batteryMgr?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
            val charging = batteryMgr?.isCharging ?: false
            val lowBat = batteryPct in 1..lowBatteryThresholdPercent && !charging
            isPowerSaveOrLow = saveMode || lowBat
        }

        refreshSystemPower()

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    isForeground = true
                    refreshSystemPower()
                }
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> {
                    isForeground = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                refreshSystemPower()
            }
        }
        val filter = IntentFilter().apply {
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching { context.registerReceiver(powerReceiver, filter) }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.unregisterReceiver(powerReceiver) }
        }
    }

    return EffectPowerGuardState(
        isForeground = isForeground,
        isScreenInteractive = isScreenInteractive,
        isPowerSaveOrLowBattery = isPowerSaveOrLow,
    )
}

/**
 * Centralized host mounted behind NavHost.
 * Composes [ThemeEffectCanvas] ONLY when ALL guards pass:
 * - [effectEnabled] == true
 * - [theme] has a non-NONE effect
 * - [currentRoute] is inside [ThemeEffectWhitelist.ALLOWED_ROUTES]
 * - neither Player/Lyrics sheet nor modal blocks it
 * - OS reduce-motion & battery/lifecycle guards permit motion
 *
 * When disabled, ZERO composables/frame loops/allocations run.
 */
@Composable
fun ThemeEffectHost(
    theme: ThemeSpec,
    isDark: Boolean,
    effectEnabled: Boolean,
    intensity: EffectIntensity,
    speed: EffectSpeed,
    onlyWhenMusicPlaying: Boolean,
    beatReactEnabled: Boolean,
    pauseOnBatterySaver: Boolean,
    currentRoute: String?,
    isPlayerExpanded: Boolean,
    hasBlockingModal: Boolean,
    isMusicPlaying: Boolean,
    beatPulseProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotionEnabled()
    val powerGuard = rememberEffectPowerGuardState(pauseOnBatterySaver = pauseOnBatterySaver)

    val routeAllowed = ThemeEffectWhitelist.isEffectAllowed(
        route = currentRoute,
        isPlayerExpanded = isPlayerExpanded,
        hasBlockingModal = hasBlockingModal,
    )

    val shouldAnimate = effectEnabled &&
        theme.supportsEffect() &&
        routeAllowed &&
        !reduceMotion &&
        powerGuard.isForeground &&
        powerGuard.isScreenInteractive &&
        !powerGuard.isPowerSaveOrLowBattery

    val fadeAlpha by animateFloatAsState(
        targetValue = if (shouldAnimate) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "themeEffectHostVisibilityAlpha",
    )

    // True zero-cost short circuit: do not compose Canvas or run frame callbacks at all!
    if (!shouldAnimate && fadeAlpha <= 0.005f) {
        return
    }

    // Persistent pool across allowed route changes (Beranda -> Playlist -> Artis stays continuous!)
    val pool = remember(theme.id) { ThemeParticlePool() }
    val isDenseContent = ThemeEffectWhitelist.isDenseListRoute(currentRoute)
    val densityScale by animateFloatAsState(
        targetValue = if (isDenseContent) 0.68f else 1.0f,
        animationSpec = tween(durationMillis = 320),
        label = "denseContentAlphaScale",
    )

    ThemeEffectCanvas(
        theme = theme,
        isDark = isDark,
        intensity = intensity,
        speed = speed,
        onlyWhenMusicPlaying = onlyWhenMusicPlaying,
        beatReactEnabled = beatReactEnabled,
        isMusicPlaying = isMusicPlaying,
        beatPulseProvider = beatPulseProvider,
        masterAlpha = (fadeAlpha * densityScale).coerceIn(0f, 1f),
        pool = pool,
        isRunning = shouldAnimate,
        modifier = modifier.fillMaxSize(),
    )
}

/**
 * Reusable procedural Canvas particle renderer for both [ThemeEffectHost] and
 * Theme Settings full-screen preview modal / visible card preview.
 */
@Composable
fun ThemeEffectCanvas(
    theme: ThemeSpec,
    isDark: Boolean,
    intensity: EffectIntensity = EffectIntensity.MEDIUM,
    speed: EffectSpeed = EffectSpeed.NORMAL,
    onlyWhenMusicPlaying: Boolean = false,
    beatReactEnabled: Boolean = false,
    isMusicPlaying: Boolean = true,
    beatPulseProvider: () -> Float = { 0f },
    masterAlpha: Float = 1f,
    pool: ThemeParticlePool = remember(theme.id) { ThemeParticlePool() },
    isRunning: Boolean = true,
    seed: Long = 202607L,
    modifier: Modifier = Modifier,
) {
    val palette = theme.resolvePalette(isDark)
    val params = theme.effectParams
    val targetCount = remember(theme.id, intensity) {
        params.targetCountFor(intensity)
    }

    LaunchedEffect(theme.id, theme.effectType, targetCount, seed) {
        pool.configure(
            effectType = theme.effectType,
            targetCount = targetCount,
            seed = seed,
        )
    }

    // Frame ticker state + adaptive 60fps->30fps frame-time guard
    var frameTick by remember { mutableIntStateOf(0) }
    var throttleScale by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(isRunning, theme.id, speed, onlyWhenMusicPlaying, isMusicPlaying, beatReactEnabled) {
        if (!isRunning || theme.effectType == ThemeEffectType.NONE) return@LaunchedEffect
        var lastNanos = 0L
        var smoothedMs = 16.6f
        var frameCounter = 0

        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dtNanos = frameNanos - lastNanos
                lastNanos = frameNanos
                val dtMs = (dtNanos / 1_000_000f).coerceIn(1f, 80f)

                // Smooth exponential moving average of frame delta
                smoothedMs = smoothedMs * 0.90f + dtMs * 0.10f
                frameCounter++

                // Adaptive auto-throttle for mid/low-end hardware when frame time rises > 21ms (~47fps)
                val heavyFrame = smoothedMs > 21.5f
                throttleScale = if (smoothedMs > 26f) 0.65f else if (heavyFrame) 0.80f else 1.0f
                if (heavyFrame && (frameCounter and 1) == 1) {
                    return@withFrameNanos // softly step every other frame (~30fps) while integrating real dt
                }

                val dtSec = dtNanos / 1_000_000_000f
                val pulse = if (beatReactEnabled && isMusicPlaying) beatPulseProvider() else 0f
                pool.step(
                    dtSec = dtSec,
                    speedMultiplier = speed.multiplier,
                    onlyWhenMusicPlaying = onlyWhenMusicPlaying,
                    isMusicPlaying = isMusicPlaying,
                    beatPulse = pulse,
                )
                frameTick++
            }
        }
    }

    val pColor0 = Color(params.primaryParticleHex)
    val pColor1 = Color(params.secondaryParticleHex)
    val pColor2 = Color(params.tertiaryParticleHex)
    val outlineColor = if ((params.outlineParticleHex ushr 24) > 0L) Color(params.outlineParticleHex) else Color.Transparent

    // Pre-allocated Path objects to prevent per-frame allocations
    val scratchPath = remember { Path() }
    val sakuraPath = remember { buildSakuraPetalPath() }
    val maplePath = remember { buildMapleLeafPath() }
    val teaLeafPath = remember { buildTeaLeafPath() }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Read frameTick cleanly inside DrawScope only (avoids recomposition per frame!)
        @Suppress("UNUSED_EXPRESSION")
        frameTick

        val effectiveCount = (pool.activeCount * throttleScale).toInt().coerceAtLeast(1)
        if (pool.activeCount <= 0 || masterAlpha <= 0.01f) return@Canvas

        when (theme.effectType) {
            ThemeEffectType.STAR_RAIL_METEOR -> drawStarRail(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2, params.glowAlpha
            )
            ThemeEffectType.SAKURA_PETALS -> drawSakuraPetals(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2, sakuraPath
            )
            ThemeEffectType.SNOWFALL -> drawSnowfall(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, outlineColor, palette.isDark
            )
            ThemeEffectType.AURORA_RIBBONS -> drawAuroraRibbons(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2, scratchPath
            )
            ThemeEffectType.MOMIJI_LEAVES -> drawLeafSet(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2, maplePath, withMidrib = false
            )
            ThemeEffectType.MATCHA_LEAVES -> drawLeafSet(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2, teaLeafPath, withMidrib = true
            )
            ThemeEffectType.RAINY_NIGHT -> drawRainyNight(
                pool, effectiveCount, masterAlpha, pColor0, pColor1
            )
            ThemeEffectType.FIREFLIES -> drawFireflies(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2, params.glowAlpha
            )
            ThemeEffectType.CYBER_NEON -> drawCyberNeon(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2
            )
            ThemeEffectType.DEEP_SEA -> drawDeepSea(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2, scratchPath
            )
            ThemeEffectType.GOLDEN_HOUR -> drawGoldenHour(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2
            )
            ThemeEffectType.NEBULA_DRIFT -> drawNebulaDrift(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2
            )
            ThemeEffectType.CANDY_POP -> drawCandyPop(
                pool, effectiveCount, masterAlpha, pColor0, pColor1, pColor2
            )
            ThemeEffectType.NONE -> Unit
        }
    }
}

private fun pickColor(slot: Int, c0: Color, c1: Color, c2: Color): Color = when (slot) {
    0 -> c0
    1 -> c1
    else -> c2
}

private fun DrawScope.drawStarRail(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    c0: Color,
    c1: Color,
    c2: Color,
    glowAlpha: Float,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        if (pool.variant[i] == 0) {
            // Twinkling monochrome star (< 1 Hz)
            val twinkle = 0.55f + 0.45f * sin(pool.phase[i])
            val a = (pool.alpha[i] * twinkle * masterAlpha).coerceIn(0f, 1f)
            val col = pickColor(pool.colorSlot[i], c0, c1, c2).copy(alpha = a)
            val r = pool.sizeDp[i].dp.toPx()
            drawCircle(color = col, radius = r, center = Offset(pool.x[i] * w, pool.y[i] * h))
        } else {
            // Meteor with diagonal linear trail + head glow when active (delay == 0)
            if (pool.extraA[i] > 0f) continue
            val hx = pool.x[i] * w
            val hy = pool.y[i] * h
            val tailPx = pool.tailDp[i].dp.toPx()
            // Direction opposite velocity (-0.78, +0.62) -> tail points (+0.78, -0.62)
            val tx = hx + 0.782f * tailPx
            val ty = hy - 0.623f * tailPx
            val a = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f)
            val strokeW = pool.sizeDp[i].dp.toPx()
            val headCol = c0.copy(alpha = a)
            val midCol = c1.copy(alpha = a * 0.45f)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(headCol, midCol, Color.Transparent),
                    start = Offset(hx, hy),
                    end = Offset(tx, ty),
                ),
                start = Offset(hx, hy),
                end = Offset(tx, ty),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
            // Soft glow halo around meteor head
            val glowR = strokeW * (if (pool.extraB[i] >= 0.5f) 5.5f else 3.8f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c0.copy(alpha = a * glowAlpha * 2.2f), Color.Transparent),
                    center = Offset(hx, hy),
                    radius = glowR,
                ),
                radius = glowR,
                center = Offset(hx, hy),
            )
            drawCircle(color = headCol, radius = strokeW * 0.85f, center = Offset(hx, hy))
        }
    }
}

private fun DrawScope.drawSakuraPetals(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    c0: Color,
    c1: Color,
    c2: Color,
    petalPath: Path,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val scale = (pool.sizeDp[i].dp.toPx()) / 10f
        val flipY = (abs(cos(pool.phase[i] * pool.extraB[i])) * 0.65f + 0.35f)
        val col = pickColor(pool.colorSlot[i], c0, c1, c2).copy(alpha = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f))
        withTransform({
            translate(left = cx, top = cy)
            rotate(degrees = pool.rotDeg[i], pivot = Offset.Zero)
            scale(scaleX = scale, scaleY = scale * flipY, pivot = Offset.Zero)
        }) {
            drawPath(path = petalPath, color = col)
        }
    }
}

private fun DrawScope.drawSnowfall(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    c0: Color,
    c1: Color,
    outlineColor: Color,
    isDark: Boolean,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val r = pool.sizeDp[i].dp.toPx()
        val a = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f)
        val fillCol = (if (pool.colorSlot[i] == 0) c0 else c1).copy(alpha = a)

        if (!isDark && outlineColor != Color.Transparent) {
            // Subtle cool-blue outer rim so white snow pops clearly on soft ice-blue light mode
            drawCircle(
                color = outlineColor.copy(alpha = (a * 0.34f).coerceIn(0f, 0.45f)),
                radius = r * 1.28f,
                center = Offset(cx, cy),
            )
        }

        if (pool.variant[i] == 1 && r >= 3.2f) {
            // Minimalist 6-branch crystalline snowflake
            val rotRad = pool.rotDeg[i] * (PI.toFloat() / 180f)
            val strokePx = (r * 0.24f).coerceAtLeast(1.1f)
            val crystalCol = if (!isDark && outlineColor != Color.Transparent) {
                outlineColor.copy(alpha = a * 0.78f)
            } else {
                fillCol
            }
            for (arm in 0 until 3) {
                val ang = rotRad + arm * (PI.toFloat() / 3f)
                val dx = cos(ang) * r * 1.25f
                val dy = sin(ang) * r * 1.25f
                drawLine(
                    color = crystalCol,
                    start = Offset(cx - dx, cy - dy),
                    end = Offset(cx + dx, cy + dy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }
        } else {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(fillCol, fillCol.copy(alpha = a * 0.35f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r * 1.4f,
                ),
                radius = r * 1.4f,
                center = Offset(cx, cy),
            )
        }
    }
}

private fun DrawScope.drawAuroraRibbons(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    green: Color,
    cyan: Color,
    violet: Color,
    ribbonPath: Path,
) {
    val w = size.width
    val h = size.height
    val t = pool.totalTimeSec

    // Draw 2 gentle wave aurora curtains in upper 48% of viewport without RenderEffect blur
    for (band in 0..1) {
        val baseY = h * (0.14f + band * 0.13f)
        val amp = h * (0.045f + band * 0.02f)
        val bandH = h * (0.20f + band * 0.05f)
        val phaseShift = t * (0.35f + band * 0.18f) + band * 1.7f

        ribbonPath.reset()
        val steps = 8
        val dx = w / steps.toFloat()
        ribbonPath.moveTo(0f, baseY + sin(phaseShift) * amp)
        for (s in 1..steps) {
            val sx = s * dx
            val sy = baseY + sin(phaseShift + s * 0.65f) * amp + cos(phaseShift * 0.7f + s * 0.4f) * amp * 0.4f
            ribbonPath.lineTo(sx, sy)
        }
        for (s in steps downTo 0) {
            val sx = s * dx
            val sy = baseY + bandH + sin(phaseShift + s * 0.65f + 0.5f) * amp
            ribbonPath.lineTo(sx, sy)
        }
        ribbonPath.close()

        val cStart = (if (band == 0) green else cyan).copy(alpha = 0.16f * masterAlpha)
        val cMid = (if (band == 0) cyan else violet).copy(alpha = 0.14f * masterAlpha)
        drawPath(
            path = ribbonPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, cStart, cMid, Color.Transparent),
                startY = baseY - amp,
                endY = baseY + bandH + amp,
            ),
        )
    }

    // Subtle stars behind aurora
    for (i in 0 until count) {
        val twinkle = 0.45f + 0.55f * sin(pool.phase[i])
        val a = (pool.alpha[i] * twinkle * masterAlpha * 0.85f).coerceIn(0f, 1f)
        drawCircle(
            color = cyan.copy(alpha = a),
            radius = pool.sizeDp[i].dp.toPx(),
            center = Offset(pool.x[i] * w, pool.y[i] * h),
        )
    }
}

private fun DrawScope.drawLeafSet(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    c0: Color,
    c1: Color,
    c2: Color,
    leafPath: Path,
    withMidrib: Boolean,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val scale = (pool.sizeDp[i].dp.toPx()) / 12f
        val tiltY = abs(cos(pool.phase[i] * pool.extraB[i])) * 0.55f + 0.45f
        val a = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f)
        val col = pickColor(pool.colorSlot[i], c0, c1, c2).copy(alpha = a)
        withTransform({
            translate(left = cx, top = cy)
            rotate(degrees = pool.rotDeg[i], pivot = Offset.Zero)
            scale(scaleX = scale, scaleY = scale * tiltY, pivot = Offset.Zero)
        }) {
            drawPath(path = leafPath, color = col)
            if (withMidrib) {
                drawLine(
                    color = Color.White.copy(alpha = a * 0.25f),
                    start = Offset(0f, -8f),
                    end = Offset(0f, 8f),
                    strokeWidth = 0.9f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.drawRainyNight(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    c0: Color,
    c1: Color,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        if (pool.variant[i] == 0) {
            val hx = pool.x[i] * w
            val hy = pool.y[i] * h
            val len = pool.tailDp[i].dp.toPx()
            val tx = hx + 0.20f * len
            val ty = hy - 0.98f * len
            val a = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f)
            val col = (if (pool.layer[i] == 0) c0 else c1).copy(alpha = a)
            drawLine(
                color = col,
                start = Offset(hx, hy),
                end = Offset(tx, ty),
                strokeWidth = pool.sizeDp[i].dp.toPx(),
                cap = StrokeCap.Round,
            )
        } else {
            val prog = pool.extraA[i].coerceIn(0f, 1f)
            val fade = (1f - prog) * pool.alpha[i] * masterAlpha
            if (fade > 0.01f) {
                val maxRx = pool.sizeDp[i].dp.toPx() * (0.35f + prog)
                val rx = maxRx
                val ry = maxRx * 0.30f
                drawOval(
                    color = c1.copy(alpha = fade),
                    topLeft = Offset(pool.x[i] * w - rx, pool.y[i] * h - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
    }
}

private fun DrawScope.drawFireflies(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    c0: Color,
    c1: Color,
    c2: Color,
    glowAlpha: Float,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val pulse = 0.30f + 0.70f * (0.5f + 0.5f * sin(pool.totalTimeSec * pool.extraA[i] * 2.2f + pool.phase[i]))
        val a = (pool.alpha[i] * pulse * masterAlpha).coerceIn(0f, 1f)
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val r = pool.sizeDp[i].dp.toPx()
        val col = pickColor(pool.colorSlot[i], c0, c1, c2)
        val glowR = r * 5.2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(col.copy(alpha = a * glowAlpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = glowR,
            ),
            radius = glowR,
            center = Offset(cx, cy),
        )
        drawCircle(color = col.copy(alpha = a), radius = r, center = Offset(cx, cy))
    }
}

private fun DrawScope.drawCyberNeon(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    cyan: Color,
    magenta: Color,
    purple: Color,
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.72f
    val floorH = h - horizonY
    val gridAlpha = (0.22f * masterAlpha).coerceIn(0f, 1f)

    // 1. Minimalist 3D perspective horizon grid at bottom ~28% matching Cyber Orbit HUD
    val vanishX = w * 0.5f
    val numVert = 10
    for (v in -numVert..numVert) {
        val norm = v / numVert.toFloat()
        val bx = vanishX + norm * w * 1.15f
        val tx = vanishX + norm * w * 0.14f
        drawLine(
            color = cyan.copy(alpha = gridAlpha * (1f - abs(norm) * 0.55f)),
            start = Offset(tx, horizonY),
            end = Offset(bx, h),
            strokeWidth = 0.9.dp.toPx(),
        )
    }

    val scroll = (pool.totalTimeSec * 0.45f) % 1f
    val numHoriz = 7
    for (row in 0 until numHoriz) {
        val rawT = (row + scroll) / numHoriz.toFloat()
        val pT = rawT * rawT // exponential perspective spacing
        val ly = horizonY + pT * floorH
        val lineCol = if (row % 2 == 0) magenta else cyan
        drawLine(
            color = lineCol.copy(alpha = gridAlpha * pT.coerceIn(0.15f, 1f)),
            start = Offset(0f, ly),
            end = Offset(w, ly),
            strokeWidth = 0.85.dp.toPx(),
        )
    }

    // Subtle scanlines (very faint so text readability stays pristine)
    val scanStep = 6.dp.toPx()
    var sy = 0f
    val scanCol = Color.White.copy(alpha = 0.022f * masterAlpha)
    while (sy < h) {
        drawLine(color = scanCol, start = Offset(0f, sy), end = Offset(w, sy), strokeWidth = 1f)
        sy += scanStep
    }

    // 2. Rising neon sparks
    for (i in 0 until count) {
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val len = pool.tailDp[i].dp.toPx()
        val a = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f)
        val col = pickColor(pool.colorSlot[i], cyan, magenta, purple)
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(col.copy(alpha = a), Color.Transparent),
                startY = cy,
                endY = cy + len,
            ),
            start = Offset(cx, cy),
            end = Offset(cx, cy + len),
            strokeWidth = pool.sizeDp[i].dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawDeepSea(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    c0: Color,
    c1: Color,
    c2: Color,
    rayPath: Path,
) {
    val w = size.width
    val h = size.height
    val t = pool.totalTimeSec

    // Soft caustic sunlight rays entering from top
    for (rIdx in 0..2) {
        val topX = w * (0.20f + rIdx * 0.30f) + sin(t * 0.4f + rIdx) * w * 0.04f
        val botX = topX + w * 0.10f
        val halfTop = w * 0.06f
        val halfBot = w * 0.18f
        rayPath.reset()
        rayPath.moveTo(topX - halfTop, 0f)
        rayPath.lineTo(topX + halfTop, 0f)
        rayPath.lineTo(botX + halfBot, h * 0.65f)
        rayPath.lineTo(botX - halfBot, h * 0.65f)
        rayPath.close()
        drawPath(
            path = rayPath,
            brush = Brush.verticalGradient(
                colors = listOf(c1.copy(alpha = 0.075f * masterAlpha), Color.Transparent),
                startY = 0f,
                endY = h * 0.65f,
            ),
        )
    }

    // Rising bubbles
    for (i in 0 until count) {
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val r = pool.sizeDp[i].dp.toPx()
        val a = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f)
        val col = pickColor(pool.colorSlot[i], c0, c1, c2)
        drawCircle(
            color = col.copy(alpha = a * 0.22f),
            radius = r,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = col.copy(alpha = a * 0.65f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 0.9.dp.toPx()),
        )
    }
}

private fun DrawScope.drawGoldenHour(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    gold: Color,
    orange: Color,
    pink: Color,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val r = pool.sizeDp[i].dp.toPx()
        val pulse = 0.65f + 0.35f * sin(pool.phase[i])
        val a = (pool.alpha[i] * pulse * masterAlpha).coerceIn(0f, 1f)
        val col = pickColor(pool.colorSlot[i], gold, orange, pink)
        if (pool.variant[i] == 1) {
            // Soft bokeh halo circle
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(col.copy(alpha = a * 0.85f), col.copy(alpha = a * 0.35f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        } else {
            // Warm floating gold dust mote
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(gold.copy(alpha = a), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r * 2.4f,
                ),
                radius = r * 2.4f,
                center = Offset(cx, cy),
            )
        }
    }
}

private fun DrawScope.drawNebulaDrift(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    violet: Color,
    rose: Color,
    blue: Color,
) {
    val w = size.width
    val h = size.height
    val t = pool.totalTimeSec

    // 3 slow parallax cosmic clouds (strictly no meteors!)
    for (c in 0..2) {
        val speed = 0.14f + c * 0.08f
        val cx = w * (0.28f + c * 0.24f) + cos(t * speed + c * 2.1f) * w * 0.10f
        val cy = h * (0.24f + c * 0.24f) + sin(t * speed * 0.8f + c) * h * 0.06f
        val radius = w * (0.58f + c * 0.12f)
        val cloudCol = when (c) {
            0 -> violet
            1 -> rose
            else -> blue
        }.copy(alpha = 0.13f * masterAlpha)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cloudCol, cloudCol.copy(alpha = cloudCol.alpha * 0.35f), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius,
            ),
            radius = radius,
            center = Offset(cx, cy),
        )
    }

    // Parallax colored starfield
    for (i in 0 until count) {
        val twinkle = 0.45f + 0.55f * sin(pool.phase[i])
        val a = (pool.alpha[i] * twinkle * masterAlpha).coerceIn(0f, 1f)
        val col = pickColor(pool.colorSlot[i], violet, rose, blue).copy(alpha = a)
        drawCircle(
            color = col,
            radius = pool.sizeDp[i].dp.toPx(),
            center = Offset(pool.x[i] * w, pool.y[i] * h),
        )
    }
}

private fun DrawScope.drawCandyPop(
    pool: ThemeParticlePool,
    count: Int,
    masterAlpha: Float,
    pink: Color,
    yellow: Color,
    blue: Color,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val cx = pool.x[i] * w
        val cy = pool.y[i] * h
        val sz = pool.sizeDp[i].dp.toPx()
        val spinScaleY = (abs(cos(pool.phase[i] * pool.extraB[i])) * 0.65f + 0.35f)
        val a = (pool.alpha[i] * masterAlpha).coerceIn(0f, 1f)
        val col = pickColor(pool.colorSlot[i], pink, yellow, blue).copy(alpha = a)
        if (pool.variant[i] == 0) {
            drawCircle(color = col, radius = sz * 0.45f, center = Offset(cx, cy))
        } else {
            withTransform({
                translate(left = cx, top = cy)
                rotate(degrees = pool.rotDeg[i], pivot = Offset.Zero)
                scale(scaleX = 1f, scaleY = spinScaleY, pivot = Offset.Zero)
            }) {
                drawRect(
                    color = col,
                    topLeft = Offset(-sz * 0.6f, -sz * 0.32f),
                    size = Size(sz * 1.2f, sz * 0.64f),
                )
            }
        }
    }
}

private fun buildSakuraPetalPath(): Path = Path().apply {
    moveTo(0f, -9f)
    cubicTo(5.5f, -7f, 7.5f, -0.5f, 3.5f, 6.5f)
    cubicTo(1.8f, 9f, 0.8f, 6.2f, 0f, 5.2f)
    cubicTo(-0.8f, 6.2f, -1.8f, 9f, -3.5f, 6.5f)
    cubicTo(-7.5f, -0.5f, -5.5f, -7f, 0f, -9f)
    close()
}

private fun buildMapleLeafPath(): Path = Path().apply {
    // Minimalist 5-lobe Japanese momiji maple silhouette centered around (0,0)
    moveTo(0f, -10f)
    lineTo(2.4f, -3.5f)
    lineTo(9.0f, -4.5f)
    lineTo(4.5f, 0.5f)
    lineTo(7.5f, 5.5f)
    lineTo(1.8f, 3.8f)
    lineTo(0.8f, 9.5f)
    lineTo(-0.8f, 9.5f)
    lineTo(-1.8f, 3.8f)
    lineTo(-7.5f, 5.5f)
    lineTo(-4.5f, 0.5f)
    lineTo(-9.0f, -4.5f)
    lineTo(-2.4f, -3.5f)
    close()
}

private fun buildTeaLeafPath(): Path = Path().apply {
    moveTo(0f, -9.5f)
    cubicTo(5.2f, -4.5f, 5.2f, 4.5f, 0f, 9.5f)
    cubicTo(-5.2f, 4.5f, -5.2f, -4.5f, 0f, -9.5f)
    close()
}
