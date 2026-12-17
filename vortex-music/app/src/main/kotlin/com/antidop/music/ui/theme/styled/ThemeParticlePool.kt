/**
 * Antidop Musik Project (C) 2026
 *
 * Pure-Kotlin Struct-of-Arrays (SoA) particle simulation pool.
 * Designed for 60 fps zero-allocation rendering: arrays are allocated once on pool construction
 * and particles recycle seamlessly with deterministic seeded PRNG ([DeterministicRng]).
 */

package com.antidop.music.ui.theme.styled

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight, allocation-free deterministic Xorshift64* PRNG suitable for both frame stepping
 * and unit testing reproducibility.
 */
class DeterministicRng(initialSeed: Long = 0x5EED_BEEF_1234_5678L) {
    private var state: Long = if (initialSeed == 0L) 0x9E3779B97F4A7C15uL.toLong() else initialSeed

    fun reseed(newSeed: Long) {
        state = if (newSeed == 0L) 0x9E3779B97F4A7C15uL.toLong() else newSeed
    }

    fun nextLong(): Long {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        state = x
        return x
    }

    /** Returns a float uniformly distributed in [0.0, 1.0). */
    fun nextFloat(): Float {
        val bits = (nextLong() ushr 40).toInt() and 0xFFFFFF
        return bits / 16777216f
    }

    fun nextRange(minVal: Float, maxVal: Float): Float =
        minVal + nextFloat() * (maxVal - minVal)

    fun nextInt(bound: Int): Int {
        if (bound <= 1) return 0
        val raw = (nextLong() ushr 16) and 0x7FFFFFFFL
        return (raw % bound).toInt()
    }
}

/**
 * Fixed-capacity Struct-of-Arrays particle state container.
 * Uses normalized [x], [y] coordinates in [0..1] (with slight off-screen wrap margins)
 * so viewport orientation/size changes never reallocate or drop particle continuity.
 */
class ThemeParticlePool(
    val capacity: Int = MAX_POOL_CAPACITY,
) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val sizeDp = FloatArray(capacity)
    val tailDp = FloatArray(capacity)
    val alpha = FloatArray(capacity)
    val phase = FloatArray(capacity)
    val rotDeg = FloatArray(capacity)
    val rotSpeedDeg = FloatArray(capacity)
    val extraA = FloatArray(capacity) // cooldown timer / ripple progress / wave amp
    val extraB = FloatArray(capacity) // ripple or star scale / hero meteor flag
    val layer = IntArray(capacity)    // depth layer 0=far, 1=mid, 2=near
    val colorSlot = IntArray(capacity) // 0=primary, 1=secondary, 2=tertiary
    val variant = IntArray(capacity)  // shape selector (e.g. crystal vs round snowflake)

    var activeCount: Int = 0
        private set

    var currentEffectType: ThemeEffectType = ThemeEffectType.NONE
        private set

    var totalTimeSec: Float = 0f
        private set

    private val rng = DeterministicRng()

    fun configure(
        effectType: ThemeEffectType,
        targetCount: Int,
        seed: Long = 202607L,
    ) {
        val clampedCount = if (effectType == ThemeEffectType.NONE) 0 else targetCount.coerceIn(0, capacity)
        if (effectType == currentEffectType && clampedCount == activeCount) {
            return
        }
        val effectChanged = effectType != currentEffectType
        val prevActive = if (effectChanged) 0 else activeCount

        currentEffectType = effectType
        activeCount = clampedCount

        if (effectChanged) {
            totalTimeSec = 0f
            rng.reseed(seed xor effectType.ordinal.toLong().shl(32))
        }
        for (i in prevActive until clampedCount) {
            spawnParticle(i, effectType, initialPlacement = true)
        }
    }

    /**
     * Advances simulation by [dtSec] (clamped to <= 0.05s to prevent jumps after resume)
     * with zero heap allocations.
     */
    fun step(
        dtSec: Float,
        speedMultiplier: Float,
        onlyWhenMusicPlaying: Boolean,
        isMusicPlaying: Boolean,
        beatPulse: Float = 0f,
    ) {
        val count = activeCount
        if (count <= 0 || currentEffectType == ThemeEffectType.NONE) return

        val clampedDt = dtSec.coerceIn(0f, 0.05f)
        if (clampedDt <= 0f) return

        val playFactor = when {
            onlyWhenMusicPlaying && !isMusicPlaying -> 0.14f // calm near-stillness when paused
            beatPulse > 0.01f -> 1f + beatPulse.coerceIn(0f, 0.65f)
            else -> 1f
        }
        val dt = clampedDt * speedMultiplier.coerceIn(0.35f, 2.2f) * playFactor
        totalTimeSec += dt

        when (currentEffectType) {
            ThemeEffectType.STAR_RAIL_METEOR -> stepStarRail(count, dt)
            ThemeEffectType.RAINY_NIGHT -> stepRain(count, dt)
            ThemeEffectType.FIREFLIES -> stepFireflies(count, dt)
            ThemeEffectType.DEEP_SEA -> stepDeepSea(count, dt)
            ThemeEffectType.CYBER_NEON -> stepCyberNeon(count, dt)
            ThemeEffectType.GOLDEN_HOUR,
            ThemeEffectType.NEBULA_DRIFT,
            ThemeEffectType.AURORA_RIBBONS -> stepAmbientDrift(count, dt)
            ThemeEffectType.SAKURA_PETALS,
            ThemeEffectType.SNOWFALL,
            ThemeEffectType.MOMIJI_LEAVES,
            ThemeEffectType.CANDY_POP,
            ThemeEffectType.MATCHA_LEAVES -> stepFallingWind(count, dt)
            ThemeEffectType.NONE -> Unit
        }
    }

    private fun spawnParticle(i: Int, effectType: ThemeEffectType, initialPlacement: Boolean) {
        val l = rng.nextInt(3)
        layer[i] = l
        colorSlot[i] = rng.nextInt(3)
        phase[i] = rng.nextRange(0f, (2.0 * PI).toFloat())
        variant[i] = rng.nextInt(4)

        when (effectType) {
            ThemeEffectType.STAR_RAIL_METEOR -> {
                // First ~70% are background twinkling stars, remaining slots are diagonal meteors
                val isMeteor = (i % 5 == 0) || i >= (activeCount * 7) / 10
                variant[i] = if (isMeteor) 1 else 0
                if (!isMeteor) {
                    x[i] = rng.nextRange(0.02f, 0.98f)
                    y[i] = rng.nextRange(0.02f, 0.92f)
                    vx[i] = 0f
                    vy[i] = 0f
                    sizeDp[i] = rng.nextRange(1.0f, 2.4f)
                    alpha[i] = rng.nextRange(0.20f, 0.68f)
                    extraA[i] = rng.nextRange(0.35f, 0.9f) // twinkle speed
                    extraB[i] = 0f
                } else {
                    val isHero = (i == activeCount - 1) || rng.nextFloat() < 0.14f
                    extraB[i] = if (isHero) 1f else 0f
                    resetMeteor(i, staggered = initialPlacement)
                }
            }

            ThemeEffectType.SAKURA_PETALS -> {
                val depthScale = 0.65f + l * 0.38f
                x[i] = rng.nextRange(-0.08f, 1.08f)
                y[i] = if (initialPlacement) rng.nextRange(-0.12f, 1.05f) else rng.nextRange(-0.14f, -0.02f)
                // Slight diagonal drift left-to-right + wind sway
                vx[i] = rng.nextRange(0.025f, 0.065f) * depthScale
                vy[i] = rng.nextRange(0.055f, 0.115f) * depthScale
                sizeDp[i] = rng.nextRange(5.5f, 8.2f) * depthScale
                alpha[i] = when (l) {
                    0 -> rng.nextRange(0.28f, 0.44f)
                    1 -> rng.nextRange(0.45f, 0.68f)
                    else -> rng.nextRange(0.38f, 0.56f) // foreground softly translucent
                }
                rotDeg[i] = rng.nextRange(0f, 360f)
                rotSpeedDeg[i] = rng.nextRange(-55f, 55f)
                extraA[i] = rng.nextRange(0.03f, 0.07f) // sway amplitude
                extraB[i] = rng.nextRange(1.1f, 2.1f)  // tumble speed
            }

            ThemeEffectType.SNOWFALL -> {
                val depthScale = 0.62f + l * 0.36f
                x[i] = rng.nextRange(-0.05f, 1.05f)
                y[i] = if (initialPlacement) rng.nextRange(-0.10f, 1.05f) else rng.nextRange(-0.10f, -0.02f)
                vx[i] = rng.nextRange(-0.015f, 0.025f) * depthScale
                vy[i] = rng.nextRange(0.045f, 0.095f) * depthScale
                sizeDp[i] = rng.nextRange(2.4f, 4.8f) * depthScale
                alpha[i] = when (l) {
                    0 -> rng.nextRange(0.35f, 0.55f)
                    1 -> rng.nextRange(0.55f, 0.78f)
                    else -> rng.nextRange(0.70f, 0.90f)
                }
                rotDeg[i] = rng.nextRange(0f, 360f)
                rotSpeedDeg[i] = rng.nextRange(-25f, 25f)
                extraA[i] = rng.nextRange(0.015f, 0.04f)
                variant[i] = if (i % 5 == 0) 1 else 0 // 20% crystal snowflakes, 80% soft dots
            }

            ThemeEffectType.MOMIJI_LEAVES, ThemeEffectType.MATCHA_LEAVES -> {
                val depthScale = 0.68f + l * 0.35f
                x[i] = rng.nextRange(-0.06f, 1.06f)
                y[i] = if (initialPlacement) rng.nextRange(-0.12f, 1.05f) else rng.nextRange(-0.14f, -0.02f)
                vx[i] = rng.nextRange(-0.025f, 0.055f) * depthScale
                vy[i] = rng.nextRange(0.048f, 0.098f) * depthScale
                sizeDp[i] = rng.nextRange(6.5f, 10.5f) * depthScale
                alpha[i] = rng.nextRange(0.42f, 0.78f)
                rotDeg[i] = rng.nextRange(0f, 360f)
                rotSpeedDeg[i] = rng.nextRange(-65f, 65f)
                extraA[i] = rng.nextRange(0.03f, 0.075f)
                extraB[i] = rng.nextRange(1.0f, 1.9f)
            }

            ThemeEffectType.CANDY_POP -> {
                val depthScale = 0.70f + l * 0.30f
                x[i] = rng.nextRange(0.0f, 1.0f)
                y[i] = if (initialPlacement) rng.nextRange(-0.10f, 1.05f) else rng.nextRange(-0.12f, -0.02f)
                vx[i] = rng.nextRange(-0.02f, 0.02f)
                vy[i] = rng.nextRange(0.05f, 0.11f) * depthScale
                sizeDp[i] = rng.nextRange(4.0f, 7.2f) * depthScale
                alpha[i] = rng.nextRange(0.45f, 0.80f)
                rotDeg[i] = rng.nextRange(0f, 360f)
                rotSpeedDeg[i] = rng.nextRange(-110f, 110f)
                extraA[i] = rng.nextRange(0.015f, 0.045f)
                extraB[i] = rng.nextRange(1.4f, 2.8f)
            }

            ThemeEffectType.RAINY_NIGHT -> {
                val isRipple = (i % 6 == 0)
                variant[i] = if (isRipple) 1 else 0
                if (!isRipple) {
                    val depthScale = 0.78f + (l % 2) * 0.36f
                    x[i] = rng.nextRange(-0.10f, 1.15f)
                    y[i] = if (initialPlacement) rng.nextRange(0f, 1.0f) else rng.nextRange(-0.20f, -0.02f)
                    vx[i] = -0.14f * depthScale
                    vy[i] = rng.nextRange(0.85f, 1.25f) * depthScale
                    tailDp[i] = rng.nextRange(18f, 34f) * depthScale
                    sizeDp[i] = if (l == 0) 1.0f else 1.45f
                    alpha[i] = if (l == 0) 0.18f else 0.32f
                } else {
                    x[i] = rng.nextRange(0.06f, 0.94f)
                    y[i] = rng.nextRange(0.84f, 0.96f)
                    extraA[i] = if (initialPlacement) rng.nextFloat() else 0f // ripple progress 0..1
                    extraB[i] = rng.nextRange(0.65f, 1.25f) // ripple speed
                    sizeDp[i] = rng.nextRange(10f, 22f)
                    alpha[i] = rng.nextRange(0.16f, 0.32f)
                }
            }

            ThemeEffectType.FIREFLIES -> {
                x[i] = rng.nextRange(0.06f, 0.94f)
                y[i] = rng.nextRange(0.08f, 0.94f)
                vx[i] = rng.nextRange(-0.025f, 0.025f)
                vy[i] = rng.nextRange(-0.025f, 0.025f)
                sizeDp[i] = rng.nextRange(2.4f, 4.4f)
                alpha[i] = rng.nextRange(0.35f, 0.85f)
                extraA[i] = rng.nextRange(0.45f, 1.1f) // pulse speed Hz-ish
                extraB[i] = rng.nextRange(0.6f, 1.4f)  // sine path freq
            }

            ThemeEffectType.CYBER_NEON -> {
                // Rising sparks above the receding perspective floor grid
                x[i] = rng.nextRange(0.05f, 0.95f)
                y[i] = if (initialPlacement) rng.nextRange(0.10f, 0.98f) else rng.nextRange(0.92f, 1.04f)
                vx[i] = rng.nextRange(-0.015f, 0.015f)
                vy[i] = -rng.nextRange(0.09f, 0.22f)
                sizeDp[i] = rng.nextRange(2.2f, 4.4f)
                tailDp[i] = rng.nextRange(8f, 20f)
                alpha[i] = rng.nextRange(0.35f, 0.78f)
            }

            ThemeEffectType.DEEP_SEA -> {
                val depthScale = 0.65f + l * 0.35f
                x[i] = rng.nextRange(0.04f, 0.96f)
                y[i] = if (initialPlacement) rng.nextRange(0.04f, 1.04f) else rng.nextRange(1.02f, 1.12f)
                vx[i] = 0f
                vy[i] = -rng.nextRange(0.055f, 0.125f) * depthScale
                sizeDp[i] = rng.nextRange(2.6f, 7.2f) * depthScale
                alpha[i] = rng.nextRange(0.18f, 0.45f)
                extraA[i] = rng.nextRange(0.01f, 0.03f)
            }

            ThemeEffectType.GOLDEN_HOUR -> {
                // Mix soft bokeh orbs & fine drifting gold dust
                val isBokeh = (i % 4 == 0)
                variant[i] = if (isBokeh) 1 else 0
                x[i] = rng.nextRange(0.05f, 0.95f)
                y[i] = rng.nextRange(0.05f, 0.95f)
                vx[i] = rng.nextRange(-0.015f, 0.02f)
                vy[i] = -rng.nextRange(0.012f, 0.032f)
                sizeDp[i] = if (isBokeh) rng.nextRange(24f, 54f) else rng.nextRange(1.8f, 3.8f)
                alpha[i] = if (isBokeh) rng.nextRange(0.06f, 0.13f) else rng.nextRange(0.30f, 0.72f)
                extraA[i] = rng.nextRange(0.4f, 0.9f)
            }

            ThemeEffectType.AURORA_RIBBONS -> {
                // Calm polar stars behind sine-ribbon curtains
                x[i] = rng.nextRange(0.02f, 0.98f)
                y[i] = rng.nextRange(0.02f, 0.75f)
                sizeDp[i] = rng.nextRange(1.0f, 2.3f)
                alpha[i] = rng.nextRange(0.18f, 0.58f)
                extraA[i] = rng.nextRange(0.3f, 0.75f)
            }

            ThemeEffectType.NEBULA_DRIFT -> {
                // Multi-layer stars (without meteors!) supporting drifting parallax nebula clouds
                x[i] = rng.nextRange(0.02f, 0.98f)
                y[i] = rng.nextRange(0.02f, 0.96f)
                vx[i] = -rng.nextRange(0.002f, 0.008f) * (l + 1)
                vy[i] = 0f
                sizeDp[i] = rng.nextRange(1.0f, 2.5f)
                alpha[i] = rng.nextRange(0.22f, 0.72f)
                extraA[i] = rng.nextRange(0.35f, 0.95f)
            }

            ThemeEffectType.NONE -> Unit
        }
    }

    private fun resetMeteor(i: Int, staggered: Boolean) {
        val isHero = extraB[i] >= 0.5f
        x[i] = rng.nextRange(0.18f, 1.15f)
        y[i] = rng.nextRange(-0.18f, 0.35f)
        val spd = if (isHero) rng.nextRange(0.55f, 0.75f) else rng.nextRange(0.34f, 0.58f)
        // Diagonal down-left trajectory (~220 deg)
        vx[i] = -spd * 0.78f
        vy[i] = spd * 0.62f
        tailDp[i] = if (isHero) rng.nextRange(110f, 155f) else rng.nextRange(50f, 95f)
        sizeDp[i] = if (isHero) 2.6f else rng.nextRange(1.4f, 2.1f)
        alpha[i] = if (isHero) 0.90f else rng.nextRange(0.45f, 0.75f)
        extraA[i] = if (staggered) rng.nextRange(0f, 4.5f) else rng.nextRange(1.2f, 6.0f) // random delay seconds
    }

    private fun stepStarRail(count: Int, dt: Float) {
        for (i in 0 until count) {
            if (variant[i] == 0) {
                phase[i] += dt * extraA[i] * 2.2f
            } else {
                val delay = extraA[i]
                if (delay > 0f) {
                    extraA[i] = (delay - dt).coerceAtLeast(0f)
                } else {
                    x[i] += vx[i] * dt
                    y[i] += vy[i] * dt
                    if (x[i] < -0.25f || y[i] > 1.25f) {
                        resetMeteor(i, staggered = false)
                    }
                }
            }
        }
    }

    private fun stepFallingWind(count: Int, dt: Float) {
        for (i in 0 until count) {
            phase[i] += dt * (1.2f + (i % 3) * 0.3f)
            val sway = sin(phase[i]) * extraA[i]
            x[i] += (vx[i] + sway * 0.85f) * dt
            y[i] += vy[i] * dt
            rotDeg[i] = (rotDeg[i] + rotSpeedDeg[i] * dt) % 360f

            if (y[i] > 1.12f || x[i] > 1.18f || x[i] < -0.18f) {
                spawnParticle(i, currentEffectType, initialPlacement = false)
            }
        }
    }

    private fun stepRain(count: Int, dt: Float) {
        for (i in 0 until count) {
            if (variant[i] == 0) {
                x[i] += vx[i] * dt
                y[i] += vy[i] * dt
                if (y[i] > 1.08f || x[i] < -0.15f) {
                    x[i] = rng.nextRange(-0.05f, 1.18f)
                    y[i] = rng.nextRange(-0.18f, -0.02f)
                }
            } else {
                extraA[i] += dt * extraB[i]
                if (extraA[i] >= 1f) {
                    extraA[i] = 0f
                    x[i] = rng.nextRange(0.06f, 0.94f)
                    y[i] = rng.nextRange(0.84f, 0.96f)
                }
            }
        }
    }

    private fun stepFireflies(count: Int, dt: Float) {
        for (i in 0 until count) {
            phase[i] += dt * extraB[i]
            val sx = cos(phase[i] * 0.9f) * 0.018f
            val sy = sin(phase[i] * 1.15f) * 0.015f
            x[i] += (vx[i] + sx) * dt
            y[i] += (vy[i] + sy) * dt

            if (x[i] < 0.03f) { x[i] = 0.03f; vx[i] = kotlin.math.abs(vx[i]) }
            if (x[i] > 0.97f) { x[i] = 0.97f; vx[i] = -kotlin.math.abs(vx[i]) }
            if (y[i] < 0.05f) { y[i] = 0.05f; vy[i] = kotlin.math.abs(vy[i]) }
            if (y[i] > 0.95f) { y[i] = 0.95f; vy[i] = -kotlin.math.abs(vy[i]) }
        }
    }

    private fun stepDeepSea(count: Int, dt: Float) {
        for (i in 0 until count) {
            phase[i] += dt * 1.8f
            x[i] += sin(phase[i]) * extraA[i] * dt
            y[i] += vy[i] * dt
            if (y[i] < -0.08f) {
                x[i] = rng.nextRange(0.05f, 0.95f)
                y[i] = rng.nextRange(1.03f, 1.12f)
            }
        }
    }

    private fun stepCyberNeon(count: Int, dt: Float) {
        for (i in 0 until count) {
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            if (y[i] < -0.06f) {
                x[i] = rng.nextRange(0.05f, 0.95f)
                y[i] = rng.nextRange(0.95f, 1.06f)
            }
        }
    }

    private fun stepAmbientDrift(count: Int, dt: Float) {
        for (i in 0 until count) {
            phase[i] += dt * extraA[i] * 1.6f
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            if (x[i] < -0.08f) x[i] = 1.06f
            if (x[i] > 1.08f) x[i] = -0.06f
            if (y[i] < -0.08f) y[i] = 1.06f
            if (y[i] > 1.08f) y[i] = -0.06f
        }
    }

    companion object {
        const val MAX_POOL_CAPACITY = 128
    }
}
