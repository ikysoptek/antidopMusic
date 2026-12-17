/**
 * Antidop Musik Project (C) 2026
 *
 * CyberOrbitStyleRenderer:
 * Precision 1:1 visual & kinetic choreography renderer matching all 7 scenes of the
 * reference video (VID-20261130-WA0057) + official Antidop Musik Poster Watermark:
 *
 * - Zero upside-down/reversed letters anywhere:
 *   - Scene 1 circular orbit text ring renders top & bottom arcs right-side-up (CW top arc + CCW bottom arc)
 *     with natural 1.0x font aspect ratio.
 *   - Scene 4B upper reflection ghost renders 100% right-side-up in soft translucent ice-blue.
 * - Ultra-crisp typography with zero overlapping outgoing wireframe clutter or smeared multi-pass ghosts.
 * - Full Antidop Musik Poster Watermark (`[AppLogo Dark-Glass Badge] Antidop Musik`) anchored at bottom-center
 *   below the mini audio spectrum equalizer bar, plus the `~ Antidop Musik` wave brand header, heart icon,
 *   5 media controls (`Shuffle`, `<<`, `||`, `>>`, `Repeat`), and bottom volume slider inside the 3D Player Card.
 */

package com.antidop.music.lyricvideo

import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.antidop.music.lyrics.LyricsEntry
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

class CyberOrbitStyleRenderer(
    private val width: Int = 1280,
    private val height: Int = 720,
    private val appLogoBitmap: Bitmap? = null
) {

    companion object {
        /**
         * Duration of Scene 0 (3D HUD Radar Intro) before the 3D Player Card drops in.
         * When the user selects a music start time T, the audio clip automatically starts at
         * (T - PRE_CARD_INTRO_DURATION_MS) and total video duration increases by this amount,
         * so the user's selected music start time T lands right when the 3D Player Card appears!
         */
        const val PRE_CARD_INTRO_DURATION_MS = 1600L
    }

    private enum class SceneGroup {
        PLAYER_CARD_ORBIT,      // Scene 1: 3D Poster Player Card + Right-Side-Up Orbit Ring + Top/Bot/Center Slams
        CYAN_TICKER_CANVAS,     // Scene 2: Cyan Tickers + Continuous Diagonal Whip-Pan + Progressive Prefix/Focus Reveal
        GRID_HOOK_TRILOGY,      // Scene 3: 3D Floor Grid + Tilted Dual Wireframe Stack -> Upper Echo -> RGB Glitch
        SPACE_VERSE_TRILOGY,    // Scene 4: 3-Tier Stack -> Right-Side-Up Upper Ghost -> 3-Step Build + Zoom-Tilt
        CRIMSON_GRID_CHORUS,    // Scene 5: Crimson 3D Floor Grid Rapid Beat Slams ('CAUSE / I KNOW -> TREAT -> BETTER)
        BLACKOUT_OUTRO_PUNCH    // Scene 6: Pitch-Black Lowercase Beat Punches (than -> he -> can) + Distance Zoom-Out
    }

    private data class BeatToken(
        val topText: String = "",
        val mainText: String,
        val startFrac: Float,
        val endFrac: Float,
        val subStyle: Int = 0
    )

    private data class ChoreographedLine(
        val clipPhraseIndex: Int,
        val totalClipPhrases: Int,
        val subVariant: Int,
        val rawText: String,
        val prevRawText: String,
        val nextRawText: String,
        val startMs: Long,
        val endMs: Long,
        val sceneWindowStartMs: Long,
        val sceneWindowEndMs: Long,
        val isLastInSceneWindow: Boolean,
        val windowTickerText: String,
        val sceneGroup: SceneGroup,
        val beats: List<BeatToken>
    )

    private data class StarParticle(
        val normX: Float,
        val normY: Float,
        val depthZ: Float,
        val radius: Float,
        val baseAlpha: Int,
        val driftSpeedX: Float,
        val driftSpeedY: Float,
        val twinklePhase: Float
    )

    // Reusable 3D Camera & Paths
    private val camera3D = Camera()
    private val matrix3D = Matrix()
    private val topOrbitArcPath = Path()
    private val bottomOrbitArcPath = Path()
    private val clipPath = Path()
    private val iconPath = Path()
    private val tempRectF = RectF()
    private val sliceRectF = RectF()
    private val coverSrcRect = Rect()

    // Typefaces
    private val fontBlack = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 800)
    private val fontBold = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 700)
    private val fontMedium = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 500)

    // Paints
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.45f
    }
    private val hudStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontMedium
        color = Color.argb(195, 170, 205, 245)
    }
    private val tickerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
        color = Color.argb(56, 155, 205, 255)
        textAlign = Paint.Align.LEFT
    }
    private val orbitTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBlack
        color = Color.argb(238, 255, 232, 238)
        letterSpacing = 0.16f
        textAlign = Paint.Align.CENTER
    }
    private val heroCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBlack
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private val heroGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBlack
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private val wireframePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBlack
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        textAlign = Paint.Align.CENTER
    }
    private val rgbChannelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBlack
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
    }
    private val leadTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
        textAlign = Paint.Align.CENTER
    }
    private val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val cardUiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
    }
    private val eqBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    // Poster Watermark Paints (exact match to PosterCanvas.kt WatermarkMode2)
    private val watermarkBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val watermarkBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (height * 0.0022f).coerceAtLeast(1.4f)
        color = Color.argb(62, 255, 255, 255)
    }
    private val watermarkLogoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val watermarkTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = height * 0.032f
        typeface = fontBold
        textAlign = Paint.Align.LEFT
        setShadowLayer(8f, 0f, 3f, Color.argb(175, 0, 0, 0))
    }

    // 3D Starfield Particles
    private val starParticles: List<StarParticle> = List(68) { i ->
        val h1 = ((i * 2654435761L) and 0xFFFFFFFFL).toFloat() / 0xFFFFFFFFL.toFloat()
        val h2 = (((i + 17) * 2246822519L) and 0xFFFFFFFFL).toFloat() / 0xFFFFFFFFL.toFloat()
        val h3 = (((i + 43) * 3266489917L) and 0xFFFFFFFFL).toFloat() / 0xFFFFFFFFL.toFloat()
        StarParticle(
            normX = h1,
            normY = h2,
            depthZ = 0.35f + (h3 * 1.05f),
            radius = (1.35f + (i % 4) * 0.85f) * (min(width, height) / 720f),
            baseAlpha = 95 + (i % 5) * 32,
            driftSpeedX = (if (i % 2 == 0) 1f else -1f) * (0.006f + (i % 7) * 0.0025f),
            driftSpeedY = -0.009f - (i % 5) * 0.003f,
            twinklePhase = i * 1.17f
        )
    }

    private var cachedLyricsHash: Int = 0
    private var cachedClipStartBucket: Long = -999999L
    private var cachedLines: List<ChoreographedLine> = emptyList()
    private var cachedIntroEndMs: Long = PRE_CARD_INTRO_DURATION_MS

    fun renderFrame(
        canvas: Canvas,
        currentTimeMs: Long,
        clipStartTimeMs: Long = 0L,
        amplitude: Float,
        bassHitImpulse: Float,
        lyrics: List<LyricsEntry>?,
        songTitle: String,
        songArtist: String,
        coverBitmap: Bitmap?,
        jedagJedugEnabled: Boolean,
        snowEnabled: Boolean,
        waveAmplitudeScale: Float = 1.0f,
        waveSpeedScale: Float = 1.0f
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = min(w, h) // 720f reference 1:1 central stage unit
        val cx = w * 0.50f
        val cy = h * 0.482f // slightly above vertical center to leave room for equalizer + Antidop Musik watermark at bottom
        val tSec = currentTimeMs / 1000f
        val wAmp = waveAmplitudeScale.coerceIn(0.4f, 2.0f)
        val wSpd = waveSpeedScale.coerceIn(0.5f, 2.0f)

        val beatEnergy = if (jedagJedugEnabled) {
            (amplitude * 0.72f + bassHitImpulse * 0.55f).coerceIn(0f, 1.25f)
        } else {
            (amplitude * 0.28f).coerceIn(0f, 0.42f)
        }

        val effectiveClipStartMs = if (clipStartTimeMs >= 0L) clipStartTimeMs else 0L
        ensureChoreographyCached(lyrics, effectiveClipStartMs)
        val lines = cachedLines

        // Scene 0: 3D HUD Radar Intro + Pre-Drop Crimson Target Lock (plays during the pre-card intro before the user's selected timestamp!)
        val introEndMs = cachedIntroEndMs
        if (lines.isEmpty() || currentTimeMs < introEndMs) {
            val timeUntilDropMs = (introEndMs - currentTimeMs).coerceAtLeast(0L)
            val introDurMs = (introEndMs - effectiveClipStartMs).coerceAtLeast(400L)
            val introElapsedMs = (currentTimeMs - effectiveClipStartMs).coerceAtLeast(0L)
            val introProg = (introElapsedMs.toFloat() / introDurMs.toFloat()).coerceIn(0f, 1f)
            val preDropCrimsonFlash = if (lines.isNotEmpty() && timeUntilDropMs < 480L) {
                smoothstep(0f, 1f, 1f - timeUntilDropMs / 480f)
            } else {
                0f
            }
            renderHudRadarIntroScene(
                canvas = canvas,
                cx = cx,
                cy = cy,
                s = s,
                tSec = tSec,
                introProg = introProg,
                beatEnergy = beatEnergy,
                preDropCrimson = preDropCrimsonFlash,
                counterText = String.format(Locale.US, "01 / %02d", max(8, lines.size.coerceAtMost(99))),
                snowEnabled = snowEnabled
            )
            renderBottomEqualizerBar(canvas, cx, h, s, tSec, amplitude, beatEnergy)
            renderBottomAntidopPosterWatermark(canvas)
            return
        }

        var activeLineIdx = 0
        for (i in lines.indices) {
            if (currentTimeMs >= lines[i].startMs) {
                activeLineIdx = i
            } else {
                break
            }
        }
        val line = lines[activeLineIdx]
        val lineDurMs = (line.endMs - line.startMs).coerceAtLeast(450L)
        val elapsedMs = (currentTimeMs - line.startMs).coerceAtLeast(0L)
        val lineProgress = (elapsedMs.toFloat() / lineDurMs.toFloat()).coerceIn(0f, 1f)

        // Long instrumental break between lyrics (> 1.8s after line end) -> return smoothly to HUD Radar
        if (currentTimeMs > line.endMs + 1800L) {
            val nextStart = lines.getOrNull(activeLineIdx + 1)?.startMs ?: Long.MAX_VALUE
            val preDrop = if (nextStart - currentTimeMs < 480L) {
                smoothstep(0f, 1f, 1f - (nextStart - currentTimeMs).coerceAtLeast(0L) / 480f)
            } else {
                0f
            }
            renderHudRadarIntroScene(
                canvas = canvas,
                cx = cx,
                cy = cy,
                s = s,
                tSec = tSec,
                introProg = 0.5f + preDrop * 0.5f,
                beatEnergy = beatEnergy,
                preDropCrimson = preDrop,
                counterText = String.format(Locale.US, "%02d / %02d", line.clipPhraseIndex + 1, max(8, line.totalClipPhrases)),
                snowEnabled = snowEnabled
            )
            renderBottomEqualizerBar(canvas, cx, h, s, tSec, amplitude, beatEnergy)
            renderBottomAntidopPosterWatermark(canvas)
            return
        }

        when (line.sceneGroup) {
            SceneGroup.PLAYER_CARD_ORBIT -> {
                renderPlayerCardOrbitScene(
                    canvas = canvas,
                    line = line,
                    lineProgress = lineProgress,
                    cx = cx,
                    cy = cy,
                    s = s,
                    tSec = tSec,
                    currentTimeMs = currentTimeMs,
                    beatEnergy = beatEnergy,
                    songTitle = songTitle,
                    songArtist = songArtist,
                    coverBitmap = coverBitmap,
                    snowEnabled = snowEnabled,
                    wAmp = wAmp,
                    wSpd = wSpd
                )
            }

            SceneGroup.CYAN_TICKER_CANVAS -> {
                renderCyanTickerCanvasScene(
                    canvas = canvas,
                    line = line,
                    lineProgress = lineProgress,
                    cx = cx,
                    cy = cy,
                    s = s,
                    tSec = tSec,
                    currentTimeMs = currentTimeMs,
                    beatEnergy = beatEnergy,
                    snowEnabled = snowEnabled,
                    wAmp = wAmp,
                    wSpd = wSpd
                )
            }

            SceneGroup.GRID_HOOK_TRILOGY -> {
                renderGridHookTrilogyScene(
                    canvas = canvas,
                    line = line,
                    lineProgress = lineProgress,
                    cx = cx,
                    cy = cy,
                    s = s,
                    tSec = tSec,
                    beatEnergy = beatEnergy,
                    snowEnabled = snowEnabled
                )
            }

            SceneGroup.SPACE_VERSE_TRILOGY -> {
                renderSpaceVerseTrilogyScene(
                    canvas = canvas,
                    line = line,
                    lineProgress = lineProgress,
                    cx = cx,
                    cy = cy,
                    s = s,
                    tSec = tSec,
                    beatEnergy = beatEnergy,
                    snowEnabled = snowEnabled,
                    wAmp = wAmp,
                    wSpd = wSpd
                )
            }

            SceneGroup.CRIMSON_GRID_CHORUS -> {
                renderCrimsonGridChorusScene(
                    canvas = canvas,
                    line = line,
                    lineProgress = lineProgress,
                    cx = cx,
                    cy = cy,
                    s = s,
                    tSec = tSec,
                    beatEnergy = beatEnergy,
                    snowEnabled = snowEnabled
                )
            }

            SceneGroup.BLACKOUT_OUTRO_PUNCH -> {
                renderBlackoutOutroPunchScene(
                    canvas = canvas,
                    line = line,
                    lineProgress = lineProgress,
                    cx = cx,
                    cy = cy,
                    s = s,
                    beatEnergy = beatEnergy
                )
            }
        }

        // Persistent Bottom-Center Mini Audio Spectrum Equalizer Pill + Official Antidop Musik Poster Watermark
        renderBottomEqualizerBar(canvas, cx, h, s, tSec, amplitude, beatEnergy)
        renderBottomAntidopPosterWatermark(canvas)
    }

    // =============================================================================================
    // SILKY-SMOOTH ALIGHT MOTION EASING & CRISP KINETIC TYPOGRAPHY HELPERS
    // =============================================================================================

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun whipEaseOut(t: Float): Float {
        val u = t.coerceIn(0f, 1f)
        return 1f - (1f - u).pow(3.6f)
    }

    private fun springPop(t: Float): Float {
        val u = t.coerceIn(0f, 1f)
        return 1f - exp(-u * 6.2f) * cos(u * 9.5f)
    }

    /**
     * C1-continuous smooth spring scale envelope for beat words:
     * Glides from [startScale] -> subtle [overshoot] peak -> 1.0f without any frame-0 pop,
     * plus a gentle breathing float during the hold phase.
     */
    private fun smoothBeatScale(
        localProg: Float,
        startScale: Float = 0.86f,
        overshoot: Float = 0.11f
    ): Float {
        val u = localProg.coerceIn(0f, 1f)
        val entryT = whipEaseOut((u / 0.24f).coerceIn(0f, 1f))
        val base = startScale + (1f - startScale) * entryT
        val bounce = overshoot * sin((u / 0.42f).coerceIn(0f, 1f) * PI.toFloat()) * exp(-u * 3.2f)
        return base + bounce
    }

    /**
     * Smooth beat pulse envelope (0 -> 1 peak at localProg ≈ 0.08 -> smooth exponential decay).
     * Avoids harsh frame-0 discontinuities while keeping punchy beat impact.
     */
    private fun smoothBeatImpulse(localProg: Float): Float {
        val u = localProg.coerceIn(0f, 1f)
        val attack = smoothstep(0f, 0.07f, u)
        return attack * exp(-u * 4.8f)
    }

    /**
     * Soft entry & exit alpha envelope for beat words so transitions never feel jarring.
     */
    private fun smoothBeatAlpha(localProg: Float): Float {
        val u = localProg.coerceIn(0f, 1f)
        val fadeIn = smoothstep(0f, 0.09f, u)
        val fadeOut = 1f - 0.12f * smoothstep(0.90f, 1.0f, u)
        return (0.28f + 0.72f * fadeIn) * fadeOut
    }

    /**
     * Draws a razor-sharp hero word with optional RGB chromatic edge split (Red left, Cyan right),
     * soft neon outer bloom, and crisp solid core.
     */
    private fun drawCrispHeroWord(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        fontSize: Float,
        coreColor: Int,
        glowColor: Int,
        alphaFactor: Float = 1f,
        rgbSplitPx: Float = 0f,
        align: Paint.Align = Paint.Align.CENTER
    ) {
        if (text.isBlank() || alphaFactor <= 0.01f) return
        val aClamp = alphaFactor.coerceIn(0f, 1f)

        // Optional RGB chromatic edge split on beat impact (like 00:02, 00:03, 00:14, 00:17)
        if (rgbSplitPx > 0.8f) {
            rgbChannelPaint.textAlign = align
            rgbChannelPaint.textSize = fontSize
            val splitAlpha = (aClamp * 225f).toInt().coerceIn(0, 240)
            rgbChannelPaint.color = Color.argb(splitAlpha, 255, 48, 22)
            canvas.drawText(text, x - rgbSplitPx, y, rgbChannelPaint)
            rgbChannelPaint.color = Color.argb(splitAlpha, 20, 210, 255)
            canvas.drawText(text, x + rgbSplitPx, y, rgbChannelPaint)
            rgbChannelPaint.textAlign = Paint.Align.CENTER
        }

        // Soft Outer Neon Bloom
        heroGlowPaint.textAlign = align
        heroGlowPaint.textSize = fontSize
        heroGlowPaint.color = Color.argb(
            (aClamp * 255f).toInt().coerceIn(0, 255),
            Color.red(glowColor),
            Color.green(glowColor),
            Color.blue(glowColor)
        )
        heroGlowPaint.setShadowLayer(36f, 0f, 0f, glowColor)
        canvas.drawText(text, x, y, heroGlowPaint)

        // Razor-Sharp Luminous Core
        heroCorePaint.textAlign = align
        heroCorePaint.textSize = fontSize
        heroCorePaint.color = Color.argb(
            (aClamp * 255f).toInt().coerceIn(0, 255),
            Color.red(coreColor),
            Color.green(coreColor),
            Color.blue(coreColor)
        )
        heroCorePaint.setShadowLayer(15f, 0f, 0f, glowColor)
        canvas.drawText(text, x, y, heroCorePaint)

        heroGlowPaint.textAlign = Paint.Align.CENTER
        heroCorePaint.textAlign = Paint.Align.CENTER
    }

    // =============================================================================================
    // SCENE 0 (PRE-CARD INTRO): 3D HUD RADAR INTRO + PRE-DROP CRIMSON TARGET LOCK
    // =============================================================================================
    private fun renderHudRadarIntroScene(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        introProg: Float,
        beatEnergy: Float,
        preDropCrimson: Float,
        counterText: String,
        snowEnabled: Boolean
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        bgPaint.color = Color.parseColor("#040811")
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val centerR = (14 + (preDropCrimson * 64f).toInt()).coerceIn(10, 88)
        val centerG = (28 * (1f - preDropCrimson * 0.65f)).toInt().coerceIn(6, 34)
        val centerB = (52 * (1f - preDropCrimson * 0.55f)).toInt().coerceIn(14, 58)
        vignettePaint.shader = RadialGradient(
            cx, cy, s * 0.66f,
            intArrayOf(
                Color.argb(240, centerR, centerG, centerB),
                Color.argb(148, 6, 12, 24),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.60f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
        vignettePaint.shader = null

        val camSave = canvas.save()
        val smoothIntro = smoothstep(0f, 1f, introProg)
        val introZoom = 0.94f + smoothIntro * 0.06f + preDropCrimson * preDropCrimson * 0.14f
        canvas.scale(introZoom, introZoom, cx, cy)

        // 3D Perspective Floor Grid receding to center horizon
        val gridTint = if (preDropCrimson > 0.25f) {
            Color.argb(76, (110 + preDropCrimson * 145).toInt(), (165 * (1f - preDropCrimson * 0.6f)).toInt(), (225 * (1f - preDropCrimson * 0.5f)).toInt())
        } else {
            Color.argb(64, 110, 165, 225)
        }
        renderPerspectiveFloorGrid(
            canvas = canvas,
            cx = cx,
            horizonY = cy + s * 0.045f,
            tSec = tSec * (1f + preDropCrimson * 0.85f),
            beatEnergy = beatEnergy + preDropCrimson * 0.45f,
            gridColor = gridTint
        )

        renderHudOuterRings(
            canvas = canvas,
            cx = cx,
            cy = cy,
            s = s,
            tSec = tSec,
            tintColor = gridTint
        )

        // Expanding sonar pulse ring
        val pulseCycle = (tSec * 1.15f) % 1f
        val pulseRadius = s * (0.076f + whipEaseOut(pulseCycle) * 0.21f)
        val pulseAlpha = ((1f - pulseCycle) * 175f).toInt().coerceIn(0, 180)
        if (pulseAlpha > 8) {
            hudStrokePaint.strokeWidth = 1.8f
            hudStrokePaint.color = if (preDropCrimson > 0.35f) {
                Color.argb(pulseAlpha, 255, 95, 130)
            } else {
                Color.argb(pulseAlpha, 150, 210, 255)
            }
            canvas.drawCircle(cx, cy, pulseRadius, hudStrokePaint)
        }

        // Center glowing target circle (flashes crimson-pink right before Card drop)
        val targetR = s * 0.078f * (1f + beatEnergy * 0.03f - preDropCrimson * 0.07f)
        val ringR = (135 + (preDropCrimson * 120f)).toInt().coerceIn(120, 255)
        val ringG = (195 * (1f - preDropCrimson * 0.68f)).toInt().coerceIn(50, 210)
        val ringB = (255 * (1f - preDropCrimson * 0.48f)).toInt().coerceIn(110, 255)

        hudStrokePaint.strokeWidth = 6.0f
        hudStrokePaint.color = Color.argb(82, ringR, ringG, ringB)
        canvas.drawCircle(cx, cy, targetR, hudStrokePaint)

        hudStrokePaint.strokeWidth = 2.2f
        hudStrokePaint.color = Color.argb(238, ringR, ringG, ringB)
        canvas.drawCircle(cx, cy, targetR, hudStrokePaint)

        if (preDropCrimson > 0.12f) {
            hudStrokePaint.strokeWidth = 1.7f
            hudStrokePaint.color = Color.argb((preDropCrimson * 235).toInt(), 255, 85, 120)
            canvas.drawCircle(cx, cy, targetR * 0.82f, hudStrokePaint)
        }

        // Crisp center `+` crosshair
        val crossArm = s * 0.018f
        hudStrokePaint.strokeWidth = 2.2f
        hudStrokePaint.color = Color.argb(245, 240, 248, 255)
        canvas.drawLine(cx - crossArm, cy, cx + crossArm, cy, hudStrokePaint)
        canvas.drawLine(cx, cy - crossArm, cx, cy + crossArm, hudStrokePaint)

        // Top-left `01 / 08` and top-right `[ ]`
        hudTextPaint.textSize = s * 0.028f
        hudTextPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(counterText, cx - s * 0.36f, cy - s * 0.32f, hudTextPaint)
        hudTextPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("[  ]", cx + s * 0.34f, cy - s * 0.325f, hudTextPaint)

        canvas.restoreToCount(camSave)
        renderStarfieldParticles(canvas, tSec, beatEnergy, snowEnabled, isCrimson = preDropCrimson > 0.35f)
    }

    // =============================================================================================
    // SCENE 1 (CARD APPEARANCE AT USER'S CHOSEN START TIME): 3D POSTER PLAYER CARD + ORBIT RING
    // =============================================================================================
    private fun renderPlayerCardOrbitScene(
        canvas: Canvas,
        line: ChoreographedLine,
        lineProgress: Float,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        currentTimeMs: Long,
        beatEnergy: Float,
        songTitle: String,
        songArtist: String,
        coverBitmap: Bitmap?,
        snowEnabled: Boolean,
        wAmp: Float,
        wSpd: Float
    ) {
        val w = width.toFloat()
        renderCrimsonAtmosphere(canvas, cx, cy, s, beatEnergy)

        renderHudOuterRings(
            canvas = canvas,
            cx = cx,
            cy = cy,
            s = s,
            tSec = tSec,
            tintColor = Color.argb(68, 255, 85, 108)
        )
        renderStarfieldParticles(canvas, tSec, beatEnergy, snowEnabled, isCrimson = true)

        val activeBeatIdx = findActiveBeatIndex(line.beats, lineProgress)
        val activeBeat = line.beats[activeBeatIdx]
        val localProg = computeBeatLocalProgress(activeBeat, lineProgress)
        val beatImpulse = smoothBeatImpulse(localProg)

        // Smooth 3D card & orbit ring entrance once at the start of the Scene 1 window,
        // then continuous floating orbit across multiple lyric phrases while words swap in-place!
        val windowElapsedMs = (currentTimeMs - line.sceneWindowStartMs).coerceAtLeast(0L)
        val windowDurationMs = (line.sceneWindowEndMs - line.sceneWindowStartMs).coerceAtLeast(1800L)
        val windowProgress = (windowElapsedMs.toFloat() / windowDurationMs.toFloat()).coerceIn(0f, 1f)
        val cardEntranceEase = whipEaseOut((windowElapsedMs.toFloat() / 560f).coerceIn(0f, 1f))
        val cardEntranceScale = 0.84f + 0.16f * cardEntranceEase
        val smoothWindowGlide = smoothstep(0f, 1f, windowProgress)

        val sceneSave = canvas.save()
        val sceneScale = 1.0f + beatImpulse * 0.055f + beatEnergy * 0.026f
        canvas.scale(sceneScale, sceneScale, cx, cy)

        // 1. RIGHT-SIDE-UP Circular Orbit Lyric Ring (`BETTER   THAN   HE   CAN`)
        val orbitRadius = s * (0.352f * (0.90f + 0.10f * cardEntranceEase) + beatImpulse * 0.009f)
        val ringSave = canvas.save()
        val ringSwingDeg = -13f + smoothWindowGlide * 26f + sin(tSec * 1.35f * wSpd) * 3.8f * wAmp
        canvas.rotate(ringSwingDeg, cx, cy)

        val cleanRingPhrase = line.rawText
            .uppercase(Locale.getDefault())
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString("   ")
            .ifEmpty { "BETTER   THAN   HE   CAN" }

        tempRectF.set(cx - orbitRadius, cy - orbitRadius, cx + orbitRadius, cy + orbitRadius)
        // Top semicircle arc (190° -> 350° clockwise: reads left-to-right right-side-up)
        topOrbitArcPath.reset()
        topOrbitArcPath.addArc(tempRectF, 190f, 160f)
        // Bottom semicircle arc (170° -> 10° counter-clockwise: ALSO reads left-to-right right-side-up!)
        bottomOrbitArcPath.reset()
        bottomOrbitArcPath.addArc(tempRectF, 170f, -160f)

        val maxArcLen = (PI.toFloat() * orbitRadius * (154f / 180f))
        orbitTextPaint.textScaleX = 1.0f
        orbitTextPaint.textSize = fitTextSize(cleanRingPhrase, s * 0.050f, maxArcLen, orbitTextPaint)
        orbitTextPaint.color = Color.argb((240 * cardEntranceEase).toInt().coerceIn(40, 245), 255, 232, 238)
        orbitTextPaint.setShadowLayer(16f, 0f, 0f, Color.argb(215, 255, 35, 65))

        canvas.drawTextOnPath(cleanRingPhrase, topOrbitArcPath, 0f, s * 0.015f, orbitTextPaint)
        canvas.drawTextOnPath(cleanRingPhrase, bottomOrbitArcPath, 0f, s * 0.034f, orbitTextPaint)
        canvas.restoreToCount(ringSave)

        // 2. 3D Smoked-Glass Antidop Musik Poster Music Player Card in the Center
        val cardSave = canvas.save()
        canvas.scale(cardEntranceScale, cardEntranceScale, cx, cy)
        val cardRollDeg = -6.2f + (smoothWindowGlide * 12.8f)
        val cardPitchDeg = (1f - cardEntranceEase) * 10f + cos(tSec * 1.5f * wSpd) * 3.0f * wAmp
        val cardYawDeg = -(1f - cardEntranceEase) * 12f + sin(tSec * 1.3f * wSpd) * 3.6f * wAmp
        apply3DCamera(canvas, cx, cy, cardPitchDeg, cardYawDeg, cardRollDeg)

        val cardW = s * 0.398f
        val cardH = s * 0.528f
        val cardLeft = cx - cardW * 0.5f
        val cardTop = cy - cardH * 0.5f
        val cardRight = cx + cardW * 0.5f
        val cardBottom = cy + cardH * 0.5f
        val cornerR = s * 0.034f
        tempRectF.set(cardLeft, cardTop, cardRight, cardBottom)

        // Dark smoked acrylic glass fill
        cardFillPaint.color = Color.argb(236, 17, 16, 22)
        cardFillPaint.setShadowLayer(28f, 0f, 10f, Color.argb(210, 0, 0, 0))
        canvas.drawRoundRect(tempRectF, cornerR, cornerR, cardFillPaint)
        cardFillPaint.clearShadowLayer()

        // Subtle glass sheen gradient
        cardFillPaint.shader = LinearGradient(
            cardLeft, cardTop, cardRight, cardBottom,
            intArrayOf(
                Color.argb(60, 255, 255, 255),
                Color.argb(18, 185, 195, 215),
                Color.argb(42, 255, 65, 95)
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(tempRectF, cornerR, cornerR, cardFillPaint)
        cardFillPaint.shader = null

        // Glowing glass bezel border
        cardStrokePaint.strokeWidth = 2.1f
        cardStrokePaint.color = Color.argb(180, 255, 224, 232)
        canvas.drawRoundRect(tempRectF, cornerR, cornerR, cardStrokePaint)

        // Album Cover Art with glowing white inner frame
        val pad = cardW * 0.064f
        val artLeft = cardLeft + pad
        val artTop = cardTop + pad
        val artRight = cardRight - pad
        val artBottom = artTop + cardH * 0.535f
        val artCornerR = cornerR * 0.65f
        tempRectF.set(artLeft, artTop, artRight, artBottom)

        val artSave = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(tempRectF, artCornerR, artCornerR, Path.Direction.CW)
        canvas.clipPath(clipPath)
        if (coverBitmap != null && !coverBitmap.isRecycled) {
            coverSrcRect.set(0, 0, coverBitmap.width, coverBitmap.height)
            canvas.drawBitmap(coverBitmap, coverSrcRect, tempRectF, bitmapPaint)
        } else {
            cardFillPaint.shader = LinearGradient(
                artLeft, artTop, artRight, artBottom,
                Color.parseColor("#245B6E"),
                Color.parseColor("#0D202C"),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(tempRectF, cardFillPaint)
            cardFillPaint.shader = null
        }
        canvas.restoreToCount(artSave)

        cardStrokePaint.strokeWidth = 1.5f
        cardStrokePaint.color = Color.argb(210, 255, 255, 255)
        canvas.drawRoundRect(tempRectF, artCornerR, artCornerR, cardStrokePaint)

        // Row 1 below art: `~ Antidop Musik` brand wave icon + Song Title + Artist + Heart icon `♡`
        val brandY = artBottom + cardH * 0.046f
        drawPosterWaveIcon(canvas, artLeft, brandY - cardH * 0.011f, cardW * 0.042f, cardH * 0.015f)
        cardUiPaint.typeface = fontMedium
        cardUiPaint.textSize = cardH * 0.026f
        cardUiPaint.color = Color.argb(210, 235, 240, 250)
        cardUiPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Antidop Musik", artLeft + cardW * 0.055f, brandY, cardUiPaint)

        val titleY = brandY + cardH * 0.046f
        cardUiPaint.typeface = fontBold
        cardUiPaint.textSize = cardH * 0.040f
        cardUiPaint.color = Color.WHITE
        canvas.drawText(
            ellipsizeText(songTitle.ifBlank { "Treat You Better" }, cardUiPaint, cardW * 0.74f),
            artLeft,
            titleY,
            cardUiPaint
        )

        val artistY = titleY + cardH * 0.038f
        cardUiPaint.typeface = fontMedium
        cardUiPaint.textSize = cardH * 0.029f
        cardUiPaint.color = Color.argb(185, 210, 215, 225)
        canvas.drawText(
            ellipsizeText(songArtist.ifBlank { "Shawn Mendes" }, cardUiPaint, cardW * 0.74f),
            artLeft,
            artistY,
            cardUiPaint
        )

        drawHeartOutlineIcon(canvas, artRight - cardW * 0.038f, titleY + cardH * 0.004f, cardW * 0.034f)

        // Row 2: Progress scrub bar + circular thumb + timestamps
        val barY = artistY + cardH * 0.044f
        val scrubFrac = (0.30f + 0.28f * smoothWindowGlide).coerceIn(0.22f, 0.82f)
        val playheadX = artLeft + (artRight - artLeft) * scrubFrac
        cardStrokePaint.strokeWidth = 2.8f
        cardStrokePaint.color = Color.argb(72, 255, 255, 255)
        canvas.drawLine(artLeft, barY, artRight, barY, cardStrokePaint)
        cardStrokePaint.color = Color.WHITE
        canvas.drawLine(artLeft, barY, playheadX, barY, cardStrokePaint)
        cardFillPaint.color = Color.WHITE
        canvas.drawCircle(playheadX, barY, 3.4f, cardFillPaint)

        val timeY = barY + cardH * 0.034f
        cardUiPaint.textSize = cardH * 0.023f
        cardUiPaint.color = Color.argb(175, 205, 210, 220)
        val curSec = ((currentTimeMs / 1000L).coerceAtLeast(0L)).toInt()
        canvas.drawText(String.format(Locale.US, "%d:%02d", max(1, curSec / 60), curSec % 60), artLeft, timeY, cardUiPaint)
        cardUiPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("-2:57", artRight, timeY, cardUiPaint)

        // Row 3: Playback Controls (`<<   ||   >>`)
        val ctrlY = timeY + cardH * 0.056f
        val pauseH = cardH * 0.044f
        val pauseBarW = pauseH * 0.28f
        val pauseGap = pauseH * 0.22f
        cardFillPaint.color = Color.WHITE
        canvas.drawRoundRect(
            cx - pauseGap - pauseBarW,
            ctrlY - pauseH * 0.5f,
            cx - pauseGap,
            ctrlY + pauseH * 0.5f,
            3f,
            3f,
            cardFillPaint
        )
        canvas.drawRoundRect(
            cx + pauseGap,
            ctrlY - pauseH * 0.5f,
            cx + pauseGap + pauseBarW,
            ctrlY + pauseH * 0.5f,
            3f,
            3f,
            cardFillPaint
        )
        val skipOffset = cardW * 0.165f
        drawDoubleTriangleIcon(canvas, cx - skipOffset, ctrlY, pauseH * 0.72f, pauseH * 0.56f, isForward = false)
        drawDoubleTriangleIcon(canvas, cx + skipOffset, ctrlY, pauseH * 0.72f, pauseH * 0.56f, isForward = true)

        // Row 4: Bottom Volume Slider Bar
        val volY = cardBottom - cardH * 0.042f
        val volBarLeft = artLeft + cardW * 0.075f
        val volBarRight = artRight - cardW * 0.075f
        val volThumbX = volBarLeft + (volBarRight - volBarLeft) * 0.58f
        cardStrokePaint.strokeWidth = 2.4f
        cardStrokePaint.color = Color.argb(68, 255, 255, 255)
        canvas.drawLine(volBarLeft, volY, volBarRight, volY, cardStrokePaint)
        cardStrokePaint.color = Color.argb(230, 255, 255, 255)
        canvas.drawLine(volBarLeft, volY, volThumbX, volY, cardStrokePaint)
        cardFillPaint.color = Color.WHITE
        canvas.drawCircle(volThumbX, volY, 2.8f, cardFillPaint)
        drawMiniSpeakerIcon(canvas, artLeft + cardW * 0.025f, volY, cardH * 0.016f, withWaves = false)
        drawMiniSpeakerIcon(canvas, artRight - cardW * 0.032f, volY, cardH * 0.016f, withWaves = true)

        canvas.restoreToCount(cardSave)

        // 3. Large, Smooth 3-Position Impact Word (Beat 0 = TOP, Beat 1 = BOTTOM, Beat 2 = CENTER)
        val word = activeBeat.mainText.uppercase(Locale.getDefault()).ifBlank { "BETTER" }
        val posSlot = activeBeat.subStyle // 0 = TOP, 1 = BOTTOM, 2 = CENTER
        val baseFontSize = when (posSlot) {
            0 -> s * 0.238f // Large TOP word ("BETTER")
            1 -> s * 0.205f // Large BOTTOM word ("THAN HE")
            else -> s * 0.288f // Massive CENTER climax word ("CAN")
        }
        val fontSize = fitTextSize(word, baseFontSize, w * 0.88f, heroCorePaint)
        val entryGlide = whipEaseOut((localProg / 0.22f).coerceIn(0f, 1f))
        val slideOffsetY = when (posSlot) {
            0 -> -(1f - entryGlide) * s * 0.032f
            1 -> (1f - entryGlide) * s * 0.032f
            else -> (1f - entryGlide) * s * 0.022f
        }
        val wordBaselineY = when (posSlot) {
            0 -> cy - s * 0.215f + slideOffsetY
            1 -> cy + s * 0.372f + slideOffsetY
            else -> cy + fontSize * 0.35f + slideOffsetY
        }
        val wordCenterY = wordBaselineY - fontSize * 0.34f

        val wordSave = canvas.save()
        val wordPopScale = smoothBeatScale(localProg, startScale = 0.85f, overshoot = 0.13f)
        val wordTilt = when (posSlot) {
            0 -> 1.8f * entryGlide
            1 -> -1.6f * entryGlide
            else -> 1.2f * entryGlide
        }
        val wordAlpha = smoothBeatAlpha(localProg)
        canvas.rotate(wordTilt, cx, wordCenterY)
        canvas.scale(wordPopScale, wordPopScale, cx, wordCenterY)

        // Smoothly expanding hollow crimson wireframe outline behind the word
        val echoEase = whipEaseOut(localProg)
        val echoScale = if (posSlot == 2) (1.06f + echoEase * 0.18f) else (1.04f + echoEase * 0.13f)
        val echoSave = canvas.save()
        canvas.scale(echoScale, echoScale, cx, wordCenterY)
        wireframePaint.textSize = fontSize
        wireframePaint.strokeWidth = if (posSlot == 2) 3.1f else 2.4f
        wireframePaint.color = Color.argb((205 * wordAlpha).toInt().coerceIn(0, 220), 255, 65, 92)
        wireframePaint.setShadowLayer(18f, 0f, 0f, Color.parseColor("#FF1035"))
        canvas.drawText(word, cx, wordBaselineY, wireframePaint)
        canvas.restoreToCount(echoSave)

        // Crisp white hero word with crimson neon outer glow & impact RGB flash
        drawCrispHeroWord(
            canvas = canvas,
            text = word,
            x = cx,
            y = wordBaselineY,
            fontSize = fontSize,
            coreColor = Color.WHITE,
            glowColor = Color.parseColor("#FF2848"),
            alphaFactor = wordAlpha,
            rgbSplitPx = if (beatImpulse > 0.15f) beatImpulse * 11f else 0f
        )

        canvas.restoreToCount(wordSave)
        canvas.restoreToCount(sceneSave)
    }

    // =============================================================================================
    // SCENE 2: CYAN TICKER MARQUEE + CONTINUOUS DIAGONAL CAMERA GLIDE + PROGRESSIVE REVEAL
    // =============================================================================================
    private fun renderCyanTickerCanvasScene(
        canvas: Canvas,
        line: ChoreographedLine,
        lineProgress: Float,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        currentTimeMs: Long,
        beatEnergy: Float,
        snowEnabled: Boolean,
        wAmp: Float,
        wSpd: Float
    ) {
        val w = width.toFloat()
        renderMidnightNavyAtmosphere(canvas, cx, cy, s, beatEnergy)

        // Off-center rotating technical radar rings
        renderHudOuterRings(
            canvas = canvas,
            cx = cx + s * 0.11f,
            cy = cy,
            s = s,
            tSec = tSec,
            tintColor = Color.argb(58, 130, 195, 252)
        )

        // Top & bottom horizontal scrolling marquee ticker ribbons stay continuous across the whole Scene 2 window!
        val tickerSource = line.windowTickerText.ifBlank { line.rawText }
        renderHorizontalTickerRibbons(
            canvas = canvas,
            phraseA = tickerSource,
            phraseB = tickerSource,
            cy = cy,
            s = s,
            tSec = tSec,
            beatEnergy = beatEnergy
        )

        renderStarfieldParticles(canvas, tSec, beatEnergy, snowEnabled, isCrimson = false)

        val words = line.rawText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

        // Continuous, zero-jump diagonal camera glide for verse lines:
        // Lead-in starts centered during 0.00..0.20, then smoothly glides diagonally to top-left
        // over 0.16..0.42 while Row 1 & Row 2 glide into the center with zero vertical overlap!
        val hasCommaLead = words.size >= 3 && (words[0].endsWith(",") || words[0].equals("baby", ignoreCase = true) || words[0].equals("yo", ignoreCase = true))
        val hasInternalLeadIn = hasCommaLead || words.size >= 5
        val internalLeadWordCount = when {
            !hasInternalLeadIn -> 0
            hasCommaLead -> 1
            words.size == 5 -> 2
            else -> 3.coerceAtMost(words.size - 2)
        }

        val camSave = canvas.save()
        val windowElapsedMs = (currentTimeMs - line.sceneWindowStartMs).coerceAtLeast(0L)
        val entryGlide = 1f - whipEaseOut((windowElapsedMs.toFloat() / 520f).coerceIn(0f, 1f))
        val floatX = entryGlide * s * 0.07f + sin(tSec * 1.6f * wSpd) * s * 0.009f * wAmp
        val floatY = entryGlide * s * 0.035f + cos(tSec * 1.35f * wSpd) * s * 0.009f * wAmp
        val tiltDeg = -3.2f + sin(tSec * 1.4f * wSpd) * 1.1f * wAmp
        canvas.translate(floatX, floatY)
        canvas.rotate(tiltDeg, cx, cy)

        if (hasInternalLeadIn) {
            val leadPhrase = words.subList(0, internalLeadWordCount).joinToString(" ")
            val isSingleHero = internalLeadWordCount == 1
            // panT: 0f when centered (0.00..0.16), smoothly interpolates 0f -> 1f over 0.16..0.42 as it glides to top-left
            val panT = smoothstep(0.16f, 0.42f, lineProgress)
            val fadeOutT = 1f - smoothstep(0.68f, 0.94f, lineProgress)

            if (fadeOutT > 0.02f) {
                val baseLeadSize = fitTextSize(
                    text = leadPhrase,
                    baseSize = if (isSingleHero) s * 0.225f else s * 0.162f,
                    maxWidth = w * 0.86f,
                    paint = heroCorePaint
                )
                val leadScale = (0.88f + 0.12f * whipEaseOut((lineProgress / 0.16f).coerceIn(0f, 1f))) *
                    (1f - panT * 0.18f)
                val leadX = cx - panT * (s * 0.30f)
                // Glides up to cy - s * 0.24f so it sits cleanly above Row 1 without ever overlapping
                val leadY = (cy + baseLeadSize * 0.32f) - panT * (s * 0.295f)

                val leadSave = canvas.save()
                canvas.scale(leadScale, leadScale, leadX, leadY - baseLeadSize * 0.32f)
                val coreCol = if (isSingleHero || panT > 0.30f) Color.parseColor("#42D8FF") else Color.WHITE
                val glowCol = if (isSingleHero) Color.parseColor("#0099FF") else Color.parseColor("#45C8FF")
                drawCrispHeroWord(
                    canvas = canvas,
                    text = leadPhrase,
                    x = leadX,
                    y = leadY,
                    fontSize = baseLeadSize,
                    coreColor = coreCol,
                    glowColor = glowCol,
                    alphaFactor = fadeOutT * (1f - panT * 0.18f)
                )
                canvas.restoreToCount(leadSave)
            }
        } else {
            val prevMemoryText = line.prevRawText.trim().split(Regex("\\s+")).takeLast(3).joinToString(" ")
            if (prevMemoryText.isNotBlank() && lineProgress < 0.62f) {
                val panT = whipEaseOut((lineProgress / 0.32f).coerceIn(0f, 1f))
                val prevFade = 1f - smoothstep(0.15f, 0.62f, lineProgress)
                leadTextPaint.textSize = fitTextSize(prevMemoryText, s * 0.115f, w * 0.62f, leadTextPaint)
                leadTextPaint.textAlign = Paint.Align.LEFT
                leadTextPaint.color = Color.argb((prevFade * 185).toInt(), 95, 195, 245)
                leadTextPaint.setShadowLayer(16f, 0f, 0f, Color.argb((prevFade * 145).toInt(), 0, 165, 255))
                canvas.drawText(
                    prevMemoryText,
                    cx - s * (0.36f + panT * 0.10f),
                    cy - s * (0.19f + panT * 0.04f),
                    leadTextPaint
                )
                leadTextPaint.textAlign = Paint.Align.CENTER
            }
        }

        val activeProg = if (hasInternalLeadIn) {
            ((lineProgress - 0.18f) / 0.82f).coerceIn(0f, 1f)
        } else {
            lineProgress
        }

        if (!hasInternalLeadIn || lineProgress > 0.18f) {
            val bodyWords = if (hasInternalLeadIn) {
                words.subList(internalLeadWordCount, words.size)
            } else {
                words
            }

            if (bodyWords.size <= 2) {
                val isCyanHero = (bodyWords.size == 1 || line.subVariant % 2 == 1)
                val text = bodyWords.joinToString(" ")
                val fontSize = fitTextSize(
                    text = text,
                    baseSize = if (bodyWords.size == 1) s * 0.245f else s * 0.195f,
                    maxWidth = w * 0.88f,
                    paint = heroCorePaint
                )
                val appearT = whipEaseOut((activeProg / 0.22f).coerceIn(0f, 1f))
                val baseY = cy + fontSize * 0.34f + (1f - appearT) * s * 0.035f
                val popScale = smoothBeatScale(activeProg, startScale = 0.86f, overshoot = 0.11f)

                val wSave = canvas.save()
                canvas.scale(popScale, popScale, cx, cy)
                val coreColor = if (isCyanHero) Color.parseColor("#38D6FF") else Color.WHITE
                val glowColor = if (isCyanHero) Color.parseColor("#0099FF") else Color.parseColor("#45C8FF")
                drawCrispHeroWord(
                    canvas = canvas,
                    text = text,
                    x = cx,
                    y = baseY,
                    fontSize = fontSize,
                    coreColor = coreColor,
                    glowColor = glowColor,
                    alphaFactor = appearT
                )
                canvas.restoreToCount(wSave)
            } else {
                // Multi-stage progressive reveal with large, bold typography
                val rowSplit = ((bodyWords.size + 1) / 2).coerceIn(2, bodyWords.size - 1)
                val row1Words = bodyWords.subList(0, rowSplit)
                val row2Words = bodyWords.subList(rowSplit, bodyWords.size)

                val row1Prefix = row1Words.subList(0, (row1Words.size - 1).coerceAtLeast(1)).joinToString(" ")
                val row1Focus = if (row1Words.size > 1) row1Words.last() else ""

                val row1Appear = whipEaseOut((activeProg / 0.18f).coerceIn(0f, 1f))
                val focusAppear = whipEaseOut(((activeProg - 0.14f) / 0.22f).coerceIn(0f, 1f))
                val row2Appear = whipEaseOut(((activeProg - 0.36f) / 0.22f).coerceIn(0f, 1f))
                val row2HeroAppear = whipEaseOut(((activeProg - 0.56f) / 0.22f).coerceIn(0f, 1f))

                val row1Y = cy + s * 0.042f - (s * 0.105f * row2Appear) + (1f - row1Appear) * s * 0.032f

                val prefixFontSize = fitTextSize(row1Prefix, s * 0.142f, w * 0.62f, leadTextPaint)
                val focusFontSize = fitTextSize(row1Focus.ifEmpty { row1Prefix }, s * 0.196f, w * 0.56f, heroCorePaint)
                leadTextPaint.textSize = prefixFontSize
                leadTextPaint.textAlign = Paint.Align.LEFT
                val prefixW = leadTextPaint.measureText("$row1Prefix ")

                heroCorePaint.textSize = focusFontSize
                heroCorePaint.textAlign = Paint.Align.LEFT
                val focusW = if (row1Focus.isNotEmpty() && focusAppear > 0.01f) {
                    heroCorePaint.measureText(row1Focus)
                } else {
                    0f
                }

                val totalRow1W = prefixW + focusW * focusAppear
                val row1StartX = (cx - totalRow1W * 0.5f).coerceAtLeast(w * 0.06f)

                // Row 1 prefix starts bright white, then dims smoothly to ice-slate (#94ACCE) when focus word glides in
                val prefixR = (255 - (107 * focusAppear)).toInt().coerceIn(148, 255)
                val prefixG = (255 - (83 * focusAppear)).toInt().coerceIn(172, 255)
                val prefixB = (255 - (49 * focusAppear)).toInt().coerceIn(206, 255)
                leadTextPaint.color = Color.argb((255 * row1Appear).toInt().coerceIn(0, 255), prefixR, prefixG, prefixB)
                leadTextPaint.setShadowLayer(16f, 0f, 0f, Color.argb((140 * row1Appear).toInt(), 65, 145, 225))
                canvas.drawText(row1Prefix, row1StartX, row1Y, leadTextPaint)

                if (row1Focus.isNotEmpty() && focusAppear > 0.01f) {
                    val focusX = row1StartX + prefixW + (1f - focusAppear) * s * 0.036f
                    val focusY = row1Y + (1f - focusAppear) * s * 0.018f
                    val isCyanFocus = (line.subVariant % 2 == 0)
                    val focusCol = if (isCyanFocus) Color.parseColor("#38D6FF") else Color.WHITE
                    val focusGlow = if (isCyanFocus) Color.parseColor("#009DFF") else Color.parseColor("#65D8FF")

                    drawCrispHeroWord(
                        canvas = canvas,
                        text = row1Focus,
                        x = focusX,
                        y = focusY,
                        fontSize = focusFontSize,
                        coreColor = focusCol,
                        glowColor = focusGlow,
                        alphaFactor = focusAppear,
                        align = Paint.Align.LEFT
                    )
                }

                // Row 2 directly underneath ("that you're missing", "then why can't you?", "in the work")
                if (row2Appear > 0.01f && row2Words.isNotEmpty()) {
                    val row2Y = cy + s * 0.162f + (1f - row2Appear) * (s * 0.042f)

                    if (row2Words.size >= 2 && row2HeroAppear > 0.02f) {
                        val r2Prefix = row2Words.subList(0, row2Words.size - 1).joinToString(" ") + " "
                        val r2Hero = row2Words.last()
                        val r2PrefSize = fitTextSize(r2Prefix, s * 0.138f, w * 0.62f, leadTextPaint)
                        val r2HeroSize = fitTextSize(r2Hero, s * 0.200f, w * 0.56f, heroCorePaint)

                        leadTextPaint.textSize = r2PrefSize
                        leadTextPaint.textAlign = Paint.Align.LEFT
                        val r2PrefW = leadTextPaint.measureText(r2Prefix)

                        heroCorePaint.textSize = r2HeroSize
                        heroCorePaint.textAlign = Paint.Align.LEFT
                        val r2HeroW = heroCorePaint.measureText(r2Hero)
                        val r2StartX = (cx - (r2PrefW + r2HeroW * row2HeroAppear) * 0.5f).coerceAtLeast(w * 0.06f)

                        leadTextPaint.color = Color.argb((255 * row2Appear).toInt(), 155, 178, 208)
                        canvas.drawText(r2Prefix, r2StartX, row2Y, leadTextPaint)

                        val isRow2Cyan = (line.subVariant % 2 == 1)
                        drawCrispHeroWord(
                            canvas = canvas,
                            text = r2Hero,
                            x = r2StartX + r2PrefW + (1f - row2HeroAppear) * s * 0.028f,
                            y = row2Y + (1f - row2HeroAppear) * s * 0.016f,
                            fontSize = r2HeroSize,
                            coreColor = if (isRow2Cyan) Color.parseColor("#38D6FF") else Color.WHITE,
                            glowColor = if (isRow2Cyan) Color.parseColor("#009DFF") else Color.parseColor("#65D8FF"),
                            alphaFactor = row2HeroAppear,
                            align = Paint.Align.LEFT
                        )
                    } else {
                        val displayRow2 = if (row2Words.size >= 2) {
                            row2Words.subList(0, row2Words.size - 1).joinToString(" ")
                        } else {
                            row2Words.joinToString(" ")
                        }
                        val r2Size = fitTextSize(
                            text = displayRow2,
                            baseSize = if (row2Words.size == 1) s * 0.205f else s * 0.162f,
                            maxWidth = w * 0.86f,
                            paint = heroCorePaint
                        )
                        drawCrispHeroWord(
                            canvas = canvas,
                            text = displayRow2,
                            x = cx,
                            y = row2Y,
                            fontSize = r2Size,
                            coreColor = Color.WHITE,
                            glowColor = Color.parseColor("#48C8FF"),
                            alphaFactor = row2Appear
                        )
                    }
                }

                leadTextPaint.textAlign = Paint.Align.CENTER
                heroGlowPaint.textAlign = Paint.Align.CENTER
                heroCorePaint.textAlign = Paint.Align.CENTER
            }
        }

        canvas.restoreToCount(camSave)
    }

    // =============================================================================================
    // SCENE 3: 3D FLOOR GRID HOOK TRILOGY (LARGER TYPOGRAPHY & SILKY SPRING TRANSITIONS)
    // =============================================================================================
    private fun renderGridHookTrilogyScene(
        canvas: Canvas,
        line: ChoreographedLine,
        lineProgress: Float,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        beatEnergy: Float,
        snowEnabled: Boolean
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        bgPaint.color = Color.parseColor("#03050A")
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val activeBeatIdx = findActiveBeatIndex(line.beats, lineProgress)
        val activeBeat = line.beats[activeBeatIdx]
        val localProg = computeBeatLocalProgress(activeBeat, lineProgress)
        val beatImpulse = smoothBeatImpulse(localProg)
        val beatAlpha = smoothBeatAlpha(localProg)
        val word = activeBeat.mainText.uppercase(Locale.getDefault()).ifBlank { "BETTER" }
        val beatSlot = activeBeat.subStyle

        renderPerspectiveFloorGrid(
            canvas = canvas,
            cx = cx,
            horizonY = cy + s * 0.045f,
            tSec = tSec,
            beatEnergy = beatEnergy + beatImpulse * 0.35f,
            gridColor = Color.argb(74, 165, 198, 235)
        )
        renderStarfieldParticles(canvas, tSec, beatEnergy, snowEnabled, isCrimson = false)

        when (beatSlot) {
            0 -> {
                // BEAT 0 ("BETTER"): Solid crisp horizontal white in center + two tilted (-5.8°) wireframe outlines
                val fontSize = fitTextSize(word, s * 0.248f, w * 0.88f, heroCorePaint)
                val entryGlide = whipEaseOut((localProg / 0.22f).coerceIn(0f, 1f))
                val baseY = cy + fontSize * 0.34f + (1f - entryGlide) * s * 0.025f
                val spreadEase = whipEaseOut((localProg / 0.48f).coerceIn(0f, 1f))
                val popScale = smoothBeatScale(localProg, startScale = 0.86f, overshoot = 0.12f)

                val save = canvas.save()
                canvas.scale(popScale, popScale, cx, cy)

                // Two tilted (-5.8°) hollow wireframe outline echoes stacked above-left & below-left
                val stackSave = canvas.save()
                canvas.rotate(-5.8f * spreadEase, cx, cy)
                wireframePaint.textSize = fontSize * 0.96f
                wireframePaint.strokeWidth = 2.2f
                wireframePaint.color = Color.argb(((75 + spreadEase * 110f) * beatAlpha).toInt(), 210, 230, 255)
                wireframePaint.clearShadowLayer()
                val spreadY = s * 0.086f * spreadEase
                canvas.drawText(word, cx - s * 0.062f * spreadEase, baseY - spreadY, wireframePaint)
                canvas.drawText(word, cx - s * 0.072f * spreadEase, baseY + spreadY * 0.94f, wireframePaint)
                canvas.restoreToCount(stackSave)

                // Razor-sharp horizontal solid white hero word in front
                drawCrispHeroWord(
                    canvas = canvas,
                    text = word,
                    x = cx,
                    y = baseY,
                    fontSize = fontSize,
                    coreColor = Color.WHITE,
                    glowColor = Color.parseColor("#C2E4FF"),
                    alphaFactor = beatAlpha
                )
                canvas.restoreToCount(save)
            }

            1 -> {
                // BEAT 1 ("THAN HE"): Shifted slightly right of center with ONE hollow wireframe outline directly above
                val fontSize = fitTextSize(word, s * 0.225f, w * 0.88f, heroCorePaint)
                val entryGlide = whipEaseOut((localProg / 0.22f).coerceIn(0f, 1f))
                val centerX = cx + s * 0.028f * entryGlide
                val baseY = cy + fontSize * 0.34f + (1f - entryGlide) * s * 0.024f
                val echoEase = whipEaseOut((localProg / 0.48f).coerceIn(0f, 1f))

                val save = canvas.save()
                val popScale = smoothBeatScale(localProg, startScale = 0.87f, overshoot = 0.11f)
                canvas.scale(popScale, popScale, centerX, cy)

                wireframePaint.textSize = fontSize * 0.96f
                wireframePaint.strokeWidth = 2.1f
                wireframePaint.color = Color.argb(((70 + echoEase * 110f) * beatAlpha).toInt(), 205, 225, 250)
                wireframePaint.clearShadowLayer()
                canvas.drawText(word, centerX - s * 0.016f * echoEase, baseY - s * 0.084f * echoEase, wireframePaint)

                drawCrispHeroWord(
                    canvas = canvas,
                    text = word,
                    x = centerX,
                    y = baseY,
                    fontSize = fontSize,
                    coreColor = Color.WHITE,
                    glowColor = Color.parseColor("#C2E4FF"),
                    alphaFactor = beatAlpha
                )
                canvas.restoreToCount(save)
            }

            else -> {
                // BEAT 2 ("CAN"): Giant RGB Chromatic Aberration + offset triple-RGB wireframe ghost above-left
                val fontSize = fitTextSize(word, s * 0.285f, w * 0.90f, heroCorePaint)
                val entryGlide = whipEaseOut((localProg / 0.22f).coerceIn(0f, 1f))
                val baseY = cy + fontSize * 0.35f + (1f - entryGlide) * s * 0.024f
                val driftEase = whipEaseOut((localProg / 0.52f).coerceIn(0f, 1f))
                val popScale = smoothBeatScale(localProg, startScale = 0.85f, overshoot = 0.12f)

                val save = canvas.save()
                canvas.scale(popScale, popScale, cx, cy)

                // 1. Offset Triple-RGB Wireframe Outline Ghost above-left
                val ghostX = cx - s * (0.036f + driftEase * 0.030f)
                val ghostY = baseY - s * (0.054f + driftEase * 0.034f)
                wireframePaint.textSize = fontSize * 0.86f
                wireframePaint.strokeWidth = 2.2f
                wireframePaint.clearShadowLayer()
                wireframePaint.color = Color.argb((180 * beatAlpha).toInt(), 255, 50, 40)
                canvas.drawText(word, ghostX - 5f, ghostY, wireframePaint)
                wireframePaint.color = Color.argb((170 * beatAlpha).toInt(), 55, 255, 115)
                canvas.drawText(word, ghostX, ghostY - 1.5f, wireframePaint)
                wireframePaint.color = Color.argb((180 * beatAlpha).toInt(), 35, 195, 255)
                canvas.drawText(word, ghostX + 5f, ghostY, wireframePaint)

                // 2. Main RGB Chromatic Word + Smooth Horizontal Glitch Slice in final 25%
                val isSliceGlitchPhase = localProg > 0.75f
                val rgbShift = (11.0f + beatImpulse * 9f + beatEnergy * 4f).coerceIn(8f, 20f)

                if (!isSliceGlitchPhase) {
                    drawRgbChromaticWord(canvas, word, cx, baseY, fontSize, rgbShift)
                } else {
                    val sliceBlend = smoothstep(0.75f, 0.88f, localProg)
                    val wordTop = baseY - fontSize * 1.05f
                    val wordBottom = baseY + fontSize * 0.25f
                    val bandH = (wordBottom - wordTop) / 3f
                    val jitter = sin(tSec * 28f) * sliceBlend
                    val sliceOffsets = floatArrayOf(
                        -s * 0.020f * jitter,
                        s * 0.026f * jitter,
                        -s * 0.015f * jitter
                    )
                    for (bIdx in 0..2) {
                        val bSave = canvas.save()
                        val bTop = wordTop + bIdx * bandH
                        val bBot = bTop + bandH
                        sliceRectF.set(0f, bTop, w, bBot)
                        canvas.clipRect(sliceRectF)
                        drawRgbChromaticWord(
                            canvas = canvas,
                            word = word,
                            cx = cx + sliceOffsets[bIdx],
                            baseY = baseY,
                            fontSize = fontSize,
                            rgbShift = rgbShift * (1f + 0.12f * sliceBlend)
                        )
                        canvas.restoreToCount(bSave)
                    }
                }

                canvas.restoreToCount(save)
                renderRgbGlitchArtifacts(canvas, cx, cy, s, tSec, beatEnergy)
            }
        }
    }

    // =============================================================================================
    // SCENE 4 (00:10.200 - 00:14.000): SPACE VERSE TRILOGY (100% RIGHT-SIDE-UP, LARGE BALANCED TEXT)
    // =============================================================================================
    private fun renderSpaceVerseTrilogyScene(
        canvas: Canvas,
        line: ChoreographedLine,
        lineProgress: Float,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        beatEnergy: Float,
        snowEnabled: Boolean,
        wAmp: Float,
        wSpd: Float
    ) {
        val w = width.toFloat()
        renderMidnightNavyAtmosphere(canvas, cx, cy, s, beatEnergy)
        renderStarfieldParticles(canvas, tSec, beatEnergy, snowEnabled, isCrimson = false)

        val subMode = line.subVariant % 3
        val words = line.rawText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

        when (subMode) {
            0 -> {
                // PATTERN 4A ("would be" -> "everything" -> "I need")
                // Balanced word distribution so tier3 NEVER receives more than 2 words!
                val tier1: String
                val tier2: String
                val tier3: String
                when {
                    words.size >= 5 -> {
                        val c1 = (words.size / 3).coerceIn(1, 2)
                        val c2 = ((words.size * 2) / 3).coerceIn(c1 + 1, words.size - 1)
                        tier1 = words.subList(0, c1).joinToString(" ")
                        tier2 = words.subList(c1, c2).joinToString(" ")
                        tier3 = words.subList(c2, words.size).joinToString(" ")
                    }
                    words.size == 4 -> {
                        tier1 = "${words[0]} ${words[1]}"
                        tier2 = words[2]
                        tier3 = words[3]
                    }
                    words.size == 3 -> {
                        tier1 = words[0]
                        tier2 = words[1]
                        tier3 = words[2]
                    }
                    words.size == 2 -> {
                        tier1 = words[0]
                        tier2 = words[1]
                        tier3 = ""
                    }
                    else -> {
                        tier1 = ""
                        tier2 = line.rawText
                        tier3 = ""
                    }
                }

                // Tier 1 (0%..100%): large bold light-blue above ("would be") with smooth entry
                val t1Appear = whipEaseOut((lineProgress / 0.16f).coerceIn(0f, 1f))
                if (tier1.isNotBlank() && t1Appear > 0.01f) {
                    val t1Size = fitTextSize(tier1, s * 0.128f, w * 0.84f, leadTextPaint)
                    val t1Y = cy - s * 0.165f - (1f - t1Appear) * s * 0.03f
                    leadTextPaint.textSize = t1Size
                    leadTextPaint.color = Color.argb((255 * t1Appear).toInt(), 184, 220, 255)
                    leadTextPaint.setShadowLayer(20f, 0f, 0f, Color.parseColor("#3898FF"))
                    canvas.drawText(tier1, cx - s * 0.035f, t1Y, leadTextPaint)
                }

                // Tier 2 (14%..100%): massive tilted glowing white hero word ("everything")
                val t2Appear = whipEaseOut(((lineProgress - 0.14f) / 0.22f).coerceIn(0f, 1f))
                if (t2Appear > 0.01f && tier2.isNotBlank()) {
                    val t2Size = fitTextSize(tier2, s * 0.238f, w * 0.88f, heroCorePaint)
                    val t2Y = cy + s * 0.035f + (1f - t2Appear) * s * 0.035f

                    val t2Save = canvas.save()
                    canvas.rotate(-2.4f, cx, t2Y - t2Size * 0.34f)
                    val sc = 0.86f + 0.14f * springPop((lineProgress - 0.14f) * 2.2f)
                    canvas.scale(sc, sc, cx, t2Y - t2Size * 0.34f)

                    drawCrispHeroWord(
                        canvas = canvas,
                        text = tier2,
                        x = cx,
                        y = t2Y,
                        fontSize = t2Size,
                        coreColor = Color.WHITE,
                        glowColor = Color.parseColor("#B8E2FF"),
                        alphaFactor = t2Appear
                    )
                    canvas.restoreToCount(t2Save)
                }

                // Tier 3 (48%..100%): large bottom-right bold ice-cyan tag ("I need")
                val t3Appear = whipEaseOut(((lineProgress - 0.48f) / 0.22f).coerceIn(0f, 1f))
                if (t3Appear > 0.01f && tier3.isNotBlank()) {
                    val t3Size = fitTextSize(tier3, s * 0.142f, w * 0.84f, leadTextPaint)
                    val t3X = cx + s * 0.065f + (1f - t3Appear) * s * 0.04f
                    val t3Y = cy + s * 0.195f
                    leadTextPaint.textSize = t3Size
                    leadTextPaint.color = Color.argb((255 * t3Appear).toInt(), 72, 208, 255)
                    leadTextPaint.setShadowLayer(24f, 0f, 0f, Color.parseColor("#0095FF"))
                    canvas.drawText(tier3, t3X, t3Y, leadTextPaint)
                }
            }

            1 -> {
                // PATTERN 4B ("and this could be so" -> "different" + RIGHT-SIDE-UP Top Echo!)
                // Balanced split so `lead` has max 2-3 words and `hero` gets 1-2 large words!
                val lead: String
                val hero: String
                when {
                    words.size >= 5 -> {
                        val splitAt = (words.size - 2).coerceIn(2, 3)
                        lead = words.subList(0, splitAt).joinToString(" ")
                        hero = words.subList(splitAt, words.size).joinToString(" ")
                    }
                    words.size == 4 -> {
                        if (words[2].length + words[3].length <= 8) {
                            lead = "${words[0]} ${words[1]}"
                            hero = "${words[2]} ${words[3]}"
                        } else {
                            lead = "${words[0]} ${words[1]} ${words[2]}"
                            hero = words[3]
                        }
                    }
                    words.size in 2..3 -> {
                        lead = words.subList(0, words.size - 1).joinToString(" ")
                        hero = words.last()
                    }
                    else -> {
                        lead = ""
                        hero = line.rawText
                    }
                }

                val leadAppear = whipEaseOut((lineProgress / 0.18f).coerceIn(0f, 1f))
                val heroAppear = whipEaseOut(((lineProgress - 0.24f) / 0.22f).coerceIn(0f, 1f))

                // 1. Large, bold light-blue/white lead-in line
                if (lead.isNotBlank() && leadAppear > 0.01f) {
                    val leadSize = fitTextSize(lead, s * 0.132f, w * 0.86f, leadTextPaint)
                    val leadY = cy - s * 0.012f - heroAppear * s * 0.024f
                    val leadSave = canvas.save()
                    canvas.rotate(-1.8f, cx, leadY)
                    val lScale = 0.90f + 0.10f * leadAppear
                    canvas.scale(lScale, lScale, cx, leadY)
                    leadTextPaint.textSize = leadSize
                    leadTextPaint.color = Color.argb((255 * leadAppear).toInt(), 207, 232, 255)
                    leadTextPaint.setShadowLayer(22f, 0f, 0f, Color.parseColor("#38BDF8"))
                    canvas.drawText(lead, cx, leadY, leadTextPaint)
                    canvas.restoreToCount(leadSave)
                }

                // 2. Massive Glowing White Hero Word at bottom + Soft Translucent Expanding Ghost behind it!
                if (heroAppear > 0.01f) {
                    val heroSize = fitTextSize(hero, s * 0.238f, w * 0.88f, heroCorePaint)
                    val heroY = cy + s * 0.172f + (1f - heroAppear) * s * 0.035f
                    val heroCenterY = heroY - heroSize * 0.34f
                    val tilt = -2.2f

                    // Expanding right-side-up translucent ghost behind the hero word (never duplicates above lead!)
                    val ghostSave = canvas.save()
                    val ghostScale = 1.08f + heroAppear * 0.14f
                    canvas.rotate(tilt, cx, heroCenterY)
                    canvas.scale(ghostScale, ghostScale, cx, heroCenterY)
                    val ghostAlpha = (95 * heroAppear).toInt().coerceIn(0, 110)
                    heroGlowPaint.textSize = heroSize
                    heroGlowPaint.color = Color.argb(ghostAlpha, 185, 222, 255)
                    heroGlowPaint.setShadowLayer(24f, 0f, 0f, Color.argb(ghostAlpha, 95, 185, 255))
                    canvas.drawText(hero, cx, heroY - s * 0.022f, heroGlowPaint)
                    canvas.restoreToCount(ghostSave)

                    // Bottom main hero word
                    val heroSave = canvas.save()
                    val popSc = 0.86f + 0.14f * springPop((lineProgress - 0.24f) * 2.2f)
                    canvas.rotate(tilt, cx, heroCenterY)
                    canvas.scale(popSc, popSc, cx, heroCenterY)

                    drawCrispHeroWord(
                        canvas = canvas,
                        text = hero,
                        x = cx,
                        y = heroY,
                        fontSize = heroSize,
                        coreColor = Color.WHITE,
                        glowColor = Color.parseColor("#C2E6FF"),
                        alphaFactor = heroAppear
                    )
                    canvas.restoreToCount(heroSave)
                }
            }

            else -> {
                // PATTERN 4C ("tell me" -> "what you" -> "WANT TO DO" + Zoom-Tilt Finale!)
                val step1: String
                val step2: String
                val step3: String
                when {
                    words.size >= 5 -> {
                        val c1 = (words.size / 3).coerceIn(1, 2)
                        val c2 = ((words.size * 2) / 3).coerceIn(c1 + 1, words.size - 1)
                        step1 = words.subList(0, c1).joinToString(" ")
                        step2 = words.subList(c1, c2).joinToString(" ")
                        step3 = words.subList(c2, words.size).joinToString(" ").uppercase(Locale.getDefault())
                    }
                    words.size in 3..4 -> {
                        step1 = words[0]
                        step2 = words[1]
                        step3 = words.subList(2, words.size).joinToString(" ").uppercase(Locale.getDefault())
                    }
                    words.size == 2 -> {
                        step1 = words[0]
                        step2 = ""
                        step3 = words[1].uppercase(Locale.getDefault())
                    }
                    else -> {
                        step1 = ""
                        step2 = ""
                        step3 = line.rawText.uppercase(Locale.getDefault())
                    }
                }

                // Dramatic Camera Zoom-In + Counter-Clockwise Tilt only on the final phrase of the Scene 4 window!
                val endZoomPhase = if (line.isLastInSceneWindow) {
                    ((lineProgress - 0.72f) / 0.28f).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val smoothZoom = smoothstep(0f, 1f, endZoomPhase)
                val camSave = canvas.save()
                val zoomScale = 1.0f + smoothZoom * 0.34f
                val zoomTilt = -smoothZoom * 10.5f
                canvas.rotate(zoomTilt, cx, cy)
                canvas.scale(zoomScale, zoomScale, cx, cy)

                // Step 1 (0%..100%): large top-left white ("tell me")
                val s1Appear = whipEaseOut((lineProgress / 0.16f).coerceIn(0f, 1f))
                if (step1.isNotBlank() && s1Appear > 0.01f) {
                    val s1Size = fitTextSize(step1, s * 0.134f, w * 0.82f, leadTextPaint)
                    val s1X = cx - s * 0.085f - (1f - s1Appear) * s * 0.04f
                    leadTextPaint.textSize = s1Size
                    leadTextPaint.color = Color.argb((255 * s1Appear).toInt(), 255, 255, 255)
                    leadTextPaint.setShadowLayer(22f, 0f, 0f, Color.parseColor("#38BDF8"))
                    canvas.drawText(step1, s1X, cy - s * 0.155f, leadTextPaint)
                }

                // Step 2 (20%..100%): large middle-right white ("what you")
                val s2Appear = whipEaseOut(((lineProgress - 0.20f) / 0.20f).coerceIn(0f, 1f))
                if (s2Appear > 0.01f && step2.isNotBlank()) {
                    val s2Size = fitTextSize(step2, s * 0.138f, w * 0.82f, leadTextPaint)
                    val s2X = cx + s * 0.065f + (1f - s2Appear) * s * 0.04f
                    leadTextPaint.textSize = s2Size
                    leadTextPaint.color = Color.argb((255 * s2Appear).toInt(), 255, 255, 255)
                    leadTextPaint.setShadowLayer(22f, 0f, 0f, Color.parseColor("#38BDF8"))
                    canvas.drawText(step2, s2X, cy - s * 0.005f, leadTextPaint)
                }

                // Step 3 (44%..100%): massive bottom bold uppercase electric ice-cyan ("WANT TO DO")
                val s3Appear = whipEaseOut(((lineProgress - 0.44f) / 0.22f).coerceIn(0f, 1f))
                if (s3Appear > 0.01f && step3.isNotBlank()) {
                    val s3Size = fitTextSize(step3, s * 0.212f, w * 0.88f, heroCorePaint)
                    val s3Y = cy + s * 0.175f + (1f - s3Appear) * s * 0.03f
                    val s3Save = canvas.save()
                    val s3Sc = 0.88f + 0.12f * springPop((lineProgress - 0.44f) * 2.2f)
                    canvas.scale(s3Sc, s3Sc, cx, s3Y - s3Size * 0.34f)
                    drawCrispHeroWord(
                        canvas = canvas,
                        text = step3,
                        x = cx,
                        y = s3Y,
                        fontSize = s3Size,
                        coreColor = Color.parseColor("#48D4FF"),
                        glowColor = Color.parseColor("#0099FF"),
                        alphaFactor = s3Appear
                    )
                    canvas.restoreToCount(s3Save)
                }

                canvas.restoreToCount(camSave)
            }
        }
    }

    // =============================================================================================
    // SCENE 5 (00:14.200 - 00:18.600): CRIMSON 3D FLOOR GRID CHORUS (00:14 - 00:18 EXACT MATCH)
    // =============================================================================================
    private fun renderCrimsonGridChorusScene(
        canvas: Canvas,
        line: ChoreographedLine,
        lineProgress: Float,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        beatEnergy: Float,
        snowEnabled: Boolean
    ) {
        val w = width.toFloat()
        val activeBeatIdx = findActiveBeatIndex(line.beats, lineProgress)
        val activeBeat = line.beats[activeBeatIdx]
        val localProg = computeBeatLocalProgress(activeBeat, lineProgress)
        val beatImpulse = smoothBeatImpulse(localProg)
        val beatAlpha = smoothBeatAlpha(localProg)

        renderCrimsonAtmosphere(canvas, cx, cy, s, beatEnergy + beatImpulse * 0.35f)

        renderPerspectiveFloorGrid(
            canvas = canvas,
            cx = cx,
            horizonY = cy + s * 0.045f,
            tSec = tSec * 1.12f,
            beatEnergy = beatEnergy + beatImpulse * 0.45f,
            gridColor = Color.argb(92, 255, 68, 90)
        )
        renderStarfieldParticles(canvas, tSec, beatEnergy, snowEnabled, isCrimson = true)

        val topLabel = activeBeat.topText.uppercase(Locale.getDefault())
        val mainWord = activeBeat.mainText.uppercase(Locale.getDefault()).ifBlank {
            line.rawText.uppercase(Locale.getDefault())
        }
        val beatIdx = activeBeat.subStyle
        val isHeldClimax = (beatIdx == line.beats.lastIndex && mainWord.length >= 5)

        val save = canvas.save()
        val tiltDir = if (beatIdx % 2 == 0) 2.2f else -2.0f
        val tilt = if (isHeldClimax) 0f else tiltDir * (0.35f + 0.65f * beatImpulse)
        val scale = smoothBeatScale(localProg, 0.16f) + beatEnergy * 0.035f
        val slideY = (1f - smoothstep(0f, 0.20f, localProg)) * s * 0.025f
        canvas.translate(0f, slideY)
        canvas.rotate(tilt, cx, cy)
        canvas.scale(scale, scale, cx, cy)

        if (topLabel.isNotBlank()) {
            // Two-tier stacked impact (`00:15`: coral-red "'CAUSE" above huge glowing white "I KNOW")
            val topSize = fitTextSize(topLabel, s * 0.128f, w * 0.82f, leadTextPaint)
            val mainSize = fitTextSize(mainWord, s * 0.262f, w * 0.88f, heroCorePaint)
            val topY = cy - s * 0.105f
            val mainY = cy + s * 0.128f

            leadTextPaint.textSize = topSize
            leadTextPaint.color = Color.argb((255 * beatAlpha).toInt(), 255, 88, 108)
            leadTextPaint.setShadowLayer(22f, 0f, 0f, Color.parseColor("#FF1030"))
            canvas.drawText(topLabel, cx, topY, leadTextPaint)

            drawCrispHeroWord(
                canvas = canvas,
                text = mainWord,
                x = cx,
                y = mainY,
                fontSize = mainSize,
                coreColor = Color.WHITE,
                glowColor = Color.parseColor("#FF2848"),
                alphaFactor = beatAlpha
            )
        } else {
            val mainSize = fitTextSize(mainWord, s * 0.292f, w * 0.90f, heroCorePaint)
            val mainY = cy + mainSize * 0.35f

            // Large semi-transparent crimson background ghost echo on held climax word (00:18 "BETTER")
            if (isHeldClimax) {
                val bgGhostSave = canvas.save()
                val ghostScale = 1.15f + whipEaseOut(localProg) * 0.18f
                val ghostShiftX = (localProg - 0.5f) * s * 0.055f
                canvas.translate(ghostShiftX, 0f)
                canvas.scale(ghostScale, ghostScale, cx, cy)

                heroGlowPaint.textSize = mainSize
                heroGlowPaint.color = Color.argb((58 * beatAlpha).toInt(), 255, 65, 88)
                heroGlowPaint.setShadowLayer(26f, 0f, 0f, Color.argb((96 * beatAlpha).toInt(), 255, 20, 48))
                canvas.drawText(mainWord, cx, mainY, heroGlowPaint)
                canvas.restoreToCount(bgGhostSave)
            }

            // Crisp RGB chromatic edge split on beat impact (exact match to 00:14 "THAN HE" & 00:17 "BETTER")
            val rgbSplit = if (beatImpulse > 0.16f) beatImpulse * 14f else 0f
            drawCrispHeroWord(
                canvas = canvas,
                text = mainWord,
                x = cx,
                y = mainY,
                fontSize = mainSize,
                coreColor = Color.WHITE,
                glowColor = Color.parseColor("#FF2848"),
                alphaFactor = beatAlpha,
                rgbSplitPx = rgbSplit
            )
        }

        canvas.restoreToCount(save)
    }

    // =============================================================================================
    // SCENE 6 (00:18.800 - 00:20.800): PITCH-BLACK OUTRO BEAT PUNCHES (00:19 - 00:20 EXACT MATCH)
    // =============================================================================================
    private fun renderBlackoutOutroPunchScene(
        canvas: Canvas,
        line: ChoreographedLine,
        lineProgress: Float,
        cx: Float,
        cy: Float,
        s: Float,
        beatEnergy: Float
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        bgPaint.color = Color.BLACK
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val activeBeatIdx = findActiveBeatIndex(line.beats, lineProgress)
        val activeBeat = line.beats[activeBeatIdx]
        val localProg = computeBeatLocalProgress(activeBeat, lineProgress)
        val beatImpulse = smoothBeatImpulse(localProg)
        val beatAlpha = smoothBeatAlpha(localProg)
        val word = activeBeat.mainText.lowercase(Locale.getDefault()).ifBlank {
            line.rawText.lowercase(Locale.getDefault())
        }
        val beatIdx = activeBeat.subStyle
        val isFinalBeat = (beatIdx == line.beats.lastIndex)

        // Smooth distance zoom-out at the very end of the final beat of the Scene 6 window
        val zoomOutPhase = if (isFinalBeat && line.isLastInSceneWindow && localProg > 0.74f) {
            smoothstep(0.74f, 1.00f, localProg)
        } else {
            0f
        }
        val zoomOutScale = (1f - zoomOutPhase * 0.35f).coerceIn(0.65f, 1f)

        val fontSize = fitTextSize(word, s * 0.292f, w * 0.88f, heroCorePaint)
        val baseY = cy + fontSize * 0.34f

        val save = canvas.save()
        val tilt = when (beatIdx % 3) {
            0 -> 2.6f
            1 -> -2.8f
            else -> 0f
        } * (1f - zoomOutPhase)
        val scale = (smoothBeatScale(localProg, 0.16f) + beatEnergy * 0.035f) * zoomOutScale
        val slideY = (1f - smoothstep(0f, 0.20f, localProg)) * s * 0.022f
        canvas.translate(0f, slideY)
        canvas.rotate(tilt, cx, cy)
        canvas.scale(scale, scale, cx, cy)

        drawCrispHeroWord(
            canvas = canvas,
            text = word,
            x = cx,
            y = baseY,
            fontSize = fontSize,
            coreColor = Color.WHITE,
            glowColor = Color.parseColor("#DCEEFF"),
            alphaFactor = beatAlpha * (1f - zoomOutPhase * 0.4f),
            rgbSplitPx = if (beatIdx > 0 && beatImpulse > 0.18f) beatImpulse * 14f else 0f
        )

        canvas.restoreToCount(save)
    }

    // =============================================================================================
    // POSTER CARD ICONS & OFFICIAL ANTIDOP POSTER WATERMARK (WatermarkMode2)
    // =============================================================================================

    /**
     * Renders the official Antidop Musik Poster Watermark (`WatermarkMode2` from `PosterCanvas.kt`):
     * Dark-glass rounded square badge (`#0E2233 -> #061018` gradient + white rim border + Antidop Musik app logo)
     * paired with bold white `"Antidop Musik"` label anchored at bottom-center.
     */
    private fun renderBottomAntidopPosterWatermark(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val label = "Antidop Musik"

        val badgeSize = h * 0.040f
        val cornerRadius = badgeSize * 0.27f
        val gap = badgeSize * 0.28f
        val padBottom = h * 0.020f

        watermarkTextPaint.textSize = h * 0.031f
        val textWidth = watermarkTextPaint.measureText(label)
        val totalWidth = badgeSize + gap + textWidth
        val startX = (w - totalWidth) * 0.5f
        val badgeBottom = h - padBottom
        val badgeTop = badgeBottom - badgeSize
        val badgeRight = startX + badgeSize

        tempRectF.set(startX, badgeTop, badgeRight, badgeBottom)
        watermarkBadgePaint.shader = LinearGradient(
            startX, badgeTop, startX, badgeBottom,
            Color.parseColor("#0E2233"),
            Color.parseColor("#061018"),
            Shader.TileMode.CLAMP
        )
        watermarkBadgePaint.setShadowLayer(8f, 0f, 3f, Color.argb(170, 0, 0, 0))
        canvas.drawRoundRect(tempRectF, cornerRadius, cornerRadius, watermarkBadgePaint)
        watermarkBadgePaint.clearShadowLayer()
        watermarkBadgePaint.shader = null
        canvas.drawRoundRect(tempRectF, cornerRadius, cornerRadius, watermarkBorderPaint)

        val logo = appLogoBitmap
        if (logo != null && !logo.isRecycled) {
            val inset = badgeSize * 0.14f
            tempRectF.set(
                startX + inset,
                badgeTop + inset,
                badgeRight - inset,
                badgeBottom - inset
            )
            canvas.drawBitmap(logo, null, tempRectF, watermarkLogoPaint)
        } else {
            // Draw the Antidop Musik wave emblem fallback inside the badge
            drawPosterWaveIcon(
                canvas = canvas,
                startX = startX + badgeSize * 0.22f,
                centerY = (badgeTop + badgeBottom) * 0.5f,
                width = badgeSize * 0.56f,
                height = badgeSize * 0.26f
            )
        }

        val fm = watermarkTextPaint.fontMetrics
        val textBaselineY = (badgeTop + badgeBottom) * 0.5f - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(label, badgeRight + gap, textBaselineY, watermarkTextPaint)
    }

    /**
     * Draws the signature Antidop Musik tilde wave icon (`~`) from `PosterCanvas.kt` (`BrandWaveIcon`).
     */
    private fun drawPosterWaveIcon(
        canvas: Canvas,
        startX: Float,
        centerY: Float,
        width: Float,
        height: Float
    ) {
        iconPath.reset()
        val amp = height * 0.55f
        iconPath.moveTo(startX, centerY)
        iconPath.cubicTo(
            startX + width * 0.25f, centerY - amp,
            startX + width * 0.35f, centerY - amp,
            startX + width * 0.50f, centerY
        )
        iconPath.cubicTo(
            startX + width * 0.65f, centerY + amp,
            startX + width * 0.75f, centerY + amp,
            startX + width, centerY
        )
        cardStrokePaint.strokeWidth = (height * 0.28f).coerceAtLeast(1.8f)
        cardStrokePaint.color = Color.argb(220, 255, 255, 255)
        canvas.drawPath(iconPath, cardStrokePaint)
    }

    /**
     * Draws the Heart outline icon (`♡`) on the right of the Song Title inside the 3D Player Card.
     */
    private fun drawHeartOutlineIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float
    ) {
        iconPath.reset()
        val topY = cy - radius * 0.35f
        val botY = cy + radius * 0.85f
        iconPath.moveTo(cx, botY)
        iconPath.cubicTo(cx - radius * 1.35f, cy + radius * 0.15f, cx - radius * 0.85f, cy - radius * 0.95f, cx, topY)
        iconPath.cubicTo(cx + radius * 0.85f, cy - radius * 0.95f, cx + radius * 1.35f, cy + radius * 0.15f, cx, botY)
        cardStrokePaint.strokeWidth = (radius * 0.22f).coerceAtLeast(1.5f)
        cardStrokePaint.color = Color.argb(225, 255, 255, 255)
        canvas.drawPath(iconPath, cardStrokePaint)
    }

    /**
     * Draws the double-triangle Prev (`<<`) and Next (`>>`) icon matching `PosterDoubleTriangleIcon` & 00:02-00:03.
     */
    private fun drawDoubleTriangleIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        totalW: Float,
        totalH: Float,
        isForward: Boolean
    ) {
        val halfW = totalW * 0.5f
        val halfH = totalH * 0.5f
        val dir = if (isForward) 1f else -1f

        for (tIdx in 0..1) {
            val offset = if (tIdx == 0) -halfW * 0.48f * dir else halfW * 0.48f * dir
            val tipX = cx + offset + dir * halfW * 0.48f
            val baseX = cx + offset - dir * halfW * 0.48f
            iconPath.reset()
            iconPath.moveTo(tipX, cy)
            iconPath.lineTo(baseX, cy - halfH)
            iconPath.lineTo(baseX, cy + halfH)
            iconPath.close()
            cardFillPaint.color = Color.WHITE
            canvas.drawPath(iconPath, cardFillPaint)
        }
    }

    /**
     * Draws the mini speaker icon at the left and right ends of the Player Card's bottom volume slider.
     */
    private fun drawMiniSpeakerIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        withWaves: Boolean
    ) {
        iconPath.reset()
        iconPath.moveTo(cx - size * 0.5f, cy - size * 0.28f)
        iconPath.lineTo(cx - size * 0.15f, cy - size * 0.28f)
        iconPath.lineTo(cx + size * 0.28f, cy - size * 0.68f)
        iconPath.lineTo(cx + size * 0.28f, cy + size * 0.68f)
        iconPath.lineTo(cx - size * 0.15f, cy + size * 0.28f)
        iconPath.lineTo(cx - size * 0.5f, cy + size * 0.28f)
        iconPath.close()
        cardFillPaint.color = Color.argb(195, 225, 230, 240)
        canvas.drawPath(iconPath, cardFillPaint)

        if (withWaves) {
            cardStrokePaint.strokeWidth = 1.3f
            cardStrokePaint.color = Color.argb(185, 225, 230, 240)
            val r1 = size * 0.58f
            tempRectF.set(cx - r1 * 0.4f, cy - r1, cx + r1 * 1.1f, cy + r1)
            canvas.drawArc(tempRectF, -45f, 90f, false, cardStrokePaint)
        }
    }

    // =============================================================================================
    // SHARED ATMOSPHERE, 3D FLOOR GRID, HUD RINGS, TICKER RIBBONS & EQUALIZER
    // =============================================================================================
    private fun drawRgbChromaticWord(
        canvas: Canvas,
        word: String,
        cx: Float,
        baseY: Float,
        fontSize: Float,
        rgbShift: Float
    ) {
        rgbChannelPaint.textSize = fontSize
        rgbChannelPaint.color = Color.argb(242, 255, 48, 18)
        canvas.drawText(word, cx - rgbShift, baseY, rgbChannelPaint)
        rgbChannelPaint.color = Color.argb(220, 235, 255, 38)
        canvas.drawText(word, cx - rgbShift * 0.45f, baseY - 1.5f, rgbChannelPaint)
        rgbChannelPaint.color = Color.argb(242, 0, 185, 255)
        canvas.drawText(word, cx + rgbShift, baseY, rgbChannelPaint)

        heroCorePaint.textSize = fontSize
        heroCorePaint.color = Color.WHITE
        heroCorePaint.setShadowLayer(20f, 0f, 0f, Color.argb(225, 255, 255, 255))
        canvas.drawText(word, cx, baseY, heroCorePaint)
    }

    private fun renderMidnightNavyAtmosphere(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        beatEnergy: Float
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        bgPaint.color = Color.parseColor("#030710")
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val b = (40 + (beatEnergy * 20f).toInt()).coerceIn(32, 68)
        vignettePaint.shader = RadialGradient(
            cx, cy, s * 0.66f,
            intArrayOf(
                Color.argb(235, 8, 20, b),
                Color.argb(150, 5, 11, 24),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
        vignettePaint.shader = null
    }

    private fun renderCrimsonAtmosphere(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        beatEnergy: Float
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        bgPaint.color = Color.parseColor("#090103")
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val r = (66 + (beatEnergy * 30f).toInt()).coerceIn(52, 106)
        vignettePaint.shader = RadialGradient(
            cx, cy, s * 0.66f,
            intArrayOf(
                Color.argb(242, r, 8, 18),
                Color.argb(160, 30, 4, 9),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
        vignettePaint.shader = null
    }

    private fun renderPerspectiveFloorGrid(
        canvas: Canvas,
        cx: Float,
        horizonY: Float,
        tSec: Float,
        beatEnergy: Float,
        gridColor: Int
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val bottomY = h * 1.02f
        val baseAlpha = Color.alpha(gridColor)
        val r = Color.red(gridColor)
        val g = Color.green(gridColor)
        val b = Color.blue(gridColor)

        val numRays = 16
        val spreadWidth = w * 2.25f
        for (i in -numRays..numRays) {
            val norm = i.toFloat() / numRays.toFloat()
            val endX = cx + norm * spreadWidth
            val edgeFade = (1f - abs(norm) * 0.65f).coerceIn(0.18f, 1f)
            val startFrac = 0.08f
            val sx = cx + (endX - cx) * startFrac
            val sy = horizonY + (bottomY - horizonY) * startFrac
            gridLinePaint.color = Color.argb(
                ((baseAlpha + beatEnergy * 24f) * edgeFade).toInt().coerceIn(14, 180),
                r, g, b
            )
            canvas.drawLine(sx, sy, endX, bottomY, gridLinePaint)
        }

        val numHoriz = 12
        val scrollOffset = (tSec * 0.64f) % 1f
        for (j in 0 until numHoriz) {
            val rawT = (j.toFloat() + scrollOffset) / numHoriz.toFloat()
            val depthFrac = rawT.pow(2.10f)
            if (depthFrac < 0.035f) continue
            val y = horizonY + (bottomY - horizonY) * depthFrac
            val halfSpan = (w * 0.12f) + (w * 0.96f * depthFrac)
            val alpha = ((baseAlpha * (0.26f + 0.74f * depthFrac)) + beatEnergy * 20f)
                .toInt()
                .coerceIn(12, 175)
            gridLinePaint.color = Color.argb(alpha, r, g, b)
            canvas.drawLine(cx - halfSpan, y, cx + halfSpan, y, gridLinePaint)
        }
    }

    private fun renderHudOuterRings(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        tintColor: Int
    ) {
        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)
        val baseA = Color.alpha(tintColor)

        val radii = floatArrayOf(s * 0.255f, s * 0.365f, s * 0.475f)
        for (idx in radii.indices) {
            val rad = radii[idx]
            hudStrokePaint.strokeWidth = 1.2f
            hudStrokePaint.color = Color.argb((baseA * 0.48f).toInt().coerceIn(14, 120), r, g, b)
            canvas.drawCircle(cx, cy, rad, hudStrokePaint)

            tempRectF.set(cx - rad, cy - rad, cx + rad, cy + rad)
            hudStrokePaint.strokeWidth = 2.3f
            hudStrokePaint.color = Color.argb((baseA * 0.88f).toInt().coerceIn(24, 185), r, g, b)
            val rotDir = if (idx % 2 == 0) 1f else -1f
            val baseAngle = (tSec * (18f + idx * 9f) * rotDir) % 360f
            canvas.drawArc(tempRectF, baseAngle, 42f, false, hudStrokePaint)
            canvas.drawArc(tempRectF, baseAngle + 180f, 26f, false, hudStrokePaint)
        }
    }

    private fun renderHorizontalTickerRibbons(
        canvas: Canvas,
        phraseA: String,
        phraseB: String,
        cy: Float,
        s: Float,
        tSec: Float,
        beatEnergy: Float
    ) {
        val w = width.toFloat()
        val cleanA = phraseA.lowercase(Locale.getDefault()).trim().ifEmpty { "give you the loving" }
        val cleanB = phraseB.lowercase(Locale.getDefault()).trim().ifEmpty { "wake up with you" }
        val unit = "$cleanA   •   $cleanB   •   "
        tickerTextPaint.textSize = s * 0.038f
        tickerTextPaint.color = Color.argb((54 + beatEnergy * 20f).toInt().coerceIn(46, 92), 155, 210, 255)
        val unitWidth = tickerTextPaint.measureText(unit).coerceAtLeast(120f)

        val topY = cy - s * 0.265f
        val botY = cy + s * 0.285f

        val topScroll = -((tSec * 70f) % unitWidth)
        var xTop = topScroll - unitWidth
        while (xTop < w + unitWidth) {
            canvas.drawText(unit, xTop, topY, tickerTextPaint)
            xTop += unitWidth
        }

        val botScroll = ((tSec * 62f) % unitWidth)
        var xBot = botScroll - unitWidth * 2f
        while (xBot < w + unitWidth) {
            canvas.drawText(unit, xBot, botY, tickerTextPaint)
            xBot += unitWidth
        }
    }

    private fun renderRgbGlitchArtifacts(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        beatEnergy: Float
    ) {
        val step = (tSec * 14f).toInt()
        for (i in 0 until 8) {
            val hash = ((i * 92821 + step * 68917) and 0x7FFFFFFF)
            val gx = cx - s * 0.44f + (hash % 1000) / 1000f * (s * 0.88f)
            val gy = cy - s * 0.36f + ((hash / 1000) % 1000) / 1000f * (s * 0.72f)
            val barW = (12f + (i % 4) * 9f) * (1f + beatEnergy * 0.35f)
            val barH = 3.0f

            particlePaint.color = Color.argb(185, 255, 45, 45)
            canvas.drawRect(gx - 4f, gy, gx - 4f + barW * 0.5f, gy + barH, particlePaint)
            particlePaint.color = Color.argb(180, 45, 255, 110)
            canvas.drawRect(gx, gy - 1.5f, gx + barW * 0.5f, gy + barH - 1.5f, particlePaint)
            particlePaint.color = Color.argb(185, 40, 195, 255)
            canvas.drawRect(gx + 4f, gy, gx + 4f + barW * 0.5f, gy + barH, particlePaint)
        }
    }

    private fun renderStarfieldParticles(
        canvas: Canvas,
        tSec: Float,
        beatEnergy: Float,
        snowEnabled: Boolean,
        isCrimson: Boolean
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val count = if (snowEnabled) starParticles.size else (starParticles.size * 3) / 4

        for (i in 0 until count) {
            val p = starParticles[i]
            val px = (((p.normX + tSec * p.driftSpeedX * p.depthZ) % 1f) + 1f) % 1f * w
            val py = (((p.normY + tSec * p.driftSpeedY * p.depthZ) % 1f) + 1f) % 1f * h
            val twinkle = 0.65f + 0.35f * sin(tSec * 3.0f + p.twinklePhase)
            val alpha = (p.baseAlpha * twinkle + beatEnergy * 34f).toInt().coerceIn(28, 245)
            val rad = p.radius * (0.85f + 0.30f * p.depthZ)

            particlePaint.color = if (isCrimson && i % 4 == 0) {
                Color.argb(alpha, 255, 190, 205)
            } else {
                Color.argb(alpha, 235, 245, 255)
            }
            canvas.drawCircle(px, py, rad, particlePaint)
        }
    }

    /**
     * Renders the bottom-center mini audio spectrum equalizer bar (`|||||||...............`)
     * positioned cleanly above the Antidop Musik Poster Watermark.
     */
    private fun renderBottomEqualizerBar(
        canvas: Canvas,
        cx: Float,
        h: Float,
        s: Float,
        tSec: Float,
        amplitude: Float,
        beatEnergy: Float
    ) {
        val numBars = 25
        val barWidth = (s * 0.0050f).coerceAtLeast(3.4f)
        val barGap = (s * 0.0052f).coerceAtLeast(3.6f)
        val totalW = numBars * barWidth + (numBars - 1) * barGap
        val startX = cx - totalW * 0.5f
        val centerY = h * 0.886f
        val maxBarH = s * 0.035f
        val minDotH = barWidth

        for (i in 0 until numBars) {
            val bx = startX + i * (barWidth + barGap)
            val barH = if (i in 1..10) {
                val bell = sin(((i - 0.5f) / 10.5f) * PI.toFloat()).coerceIn(0.16f, 1f)
                val wave = 0.50f + 0.50f * abs(sin(tSec * 10.2f + i * 0.85f))
                val energyBoost = (0.42f + amplitude * 0.65f + beatEnergy * 0.38f).coerceIn(0.36f, 1.18f)
                (minDotH + (maxBarH - minDotH) * bell * wave * energyBoost).coerceIn(minDotH, maxBarH)
            } else {
                if (i == 0 || i == 11) minDotH * 1.32f else minDotH
            }

            val halfH = barH * 0.5f
            eqBarPaint.color = Color.argb(238, 255, 255, 255)
            tempRectF.set(bx, centerY - halfH, bx + barWidth, centerY + halfH)
            canvas.drawRoundRect(tempRectF, barWidth * 0.5f, barWidth * 0.5f, eqBarPaint)
        }
    }

    // =============================================================================================
    // CLIP-RELATIVE CHOREOGRAPHY BUILDER (3D PLAYER CARD APPEARS AT EXACT USER-CHOSEN TIMESTAMP!)
    // =============================================================================================
    private fun ensureChoreographyCached(lyrics: List<LyricsEntry>?, clipStartTimeMs: Long) {
        val hash = if (lyrics.isNullOrEmpty()) {
            -1
        } else {
            lyrics.size * 31 + lyrics.first().time.hashCode() * 17 + lyrics.last().time.hashCode()
        }
        val clipBucket = clipStartTimeMs / 100L
        if (hash == cachedLyricsHash && clipBucket == cachedClipStartBucket && cachedLines.isNotEmpty()) {
            return
        }

        val valid = lyrics?.filter { it.text.isNotBlank() } ?: emptyList()
        // Note: For CYBER_ORBIT, `clipStartTimeMs` is already pre-rolled back by `PRE_CARD_INTRO_DURATION_MS`
        // (1.6s), so `cardAppearMs` is the EXACT timestamp selected by the user where Scene 1 (3D Player Card) drops in!
        val cardAppearMs = clipStartTimeMs + PRE_CARD_INTRO_DURATION_MS

        val syncedEntries: List<Pair<Long, String>> = if (valid.isEmpty()) {
            listOf(
                cardAppearMs to "Better than he can",
                (cardAppearMs + 2000L) to "I just wanna give you",
                (cardAppearMs + 3100L) to "the loving that you're missing",
                (cardAppearMs + 4200L) to "Baby, just to wake up",
                (cardAppearMs + 5300L) to "with you",
                (cardAppearMs + 6200L) to "Better than he can",
                (cardAppearMs + 8200L) to "would be everything I need",
                (cardAppearMs + 9500L) to "and this could be so different",
                (cardAppearMs + 10900L) to "tell me what you want to do",
                (cardAppearMs + 12400L) to "Better than he can",
                (cardAppearMs + 14400L) to "'Cause I know I can treat you better",
                (cardAppearMs + 16800L) to "than he can"
            )
        } else {
            splitLongEntriesIntoReadablePhrases(valid, cardAppearMs)
        }

        // Find the first lyric phrase active at `cardAppearMs` (user's selected start time)
        // that still has at least 550ms remaining so the opening lyric never flashes by in 200ms!
        var firstClipIdx = 0
        for (i in syncedEntries.indices) {
            val nextStart = syncedEntries.getOrNull(i + 1)?.first ?: (syncedEntries[i].first + 3000L)
            if (nextStart > cardAppearMs + 550L) {
                firstClipIdx = i
                break
            }
        }

        // Visual scene sequence: each SceneGroup is held for a multi-phrase time window (~3.4s – 5.0s)
        // so lyric texts replace each other in-place inside the same visual frame instead of switching frames on every lyric change!
        val sceneSequence = arrayOf(
            SceneGroup.PLAYER_CARD_ORBIT,
            SceneGroup.CYAN_TICKER_CANVAS,
            SceneGroup.GRID_HOOK_TRILOGY,
            SceneGroup.SPACE_VERSE_TRILOGY,
            SceneGroup.CRIMSON_GRID_CHORUS,
            SceneGroup.BLACKOUT_OUTRO_PUNCH
        )

        fun targetWindowDurationMs(group: SceneGroup, isOpeningWindow: Boolean): Long = when (group) {
            SceneGroup.PLAYER_CARD_ORBIT -> if (isOpeningWindow) 4400L else 4000L
            SceneGroup.CYAN_TICKER_CANVAS -> 4600L
            SceneGroup.GRID_HOOK_TRILOGY -> 3400L
            SceneGroup.SPACE_VERSE_TRILOGY -> 5000L
            SceneGroup.CRIMSON_GRID_CHORUS -> 4200L
            SceneGroup.BLACKOUT_OUTRO_PUNCH -> 2400L
        }

        // Subtle 65ms visual anticipation lead so the kinetic pop animation lands right on the vocal attack
        val visualLeadMs = 65L
        val totalClipPhrases = (syncedEntries.size - firstClipIdx).coerceAtLeast(1)

        // 1. Compute strict real-time startMs and endMs for every phrase with ZERO cumulative drift!
        data class TimedPhrase(
            val relIdx: Int,
            val rawText: String,
            val prevRawText: String,
            val nextRawText: String,
            val startMs: Long,
            val endMs: Long
        )

        val timedPhrases = mutableListOf<TimedPhrase>()
        var prevStartMs = cardAppearMs
        for (i in firstClipIdx until syncedEntries.size) {
            val (rawStartMs, rawText) = syncedEntries[i]
            val nextRawStartMs = syncedEntries.getOrNull(i + 1)?.first
            val relIdx = i - firstClipIdx

            val adjStartMs = if (relIdx == 0) {
                cardAppearMs
            } else {
                max(cardAppearMs + 80L, max(prevStartMs + 80L, rawStartMs - visualLeadMs))
            }
            prevStartMs = adjStartMs

            val adjEndMs = if (nextRawStartMs != null) {
                val nextAdjStartMs = max(adjStartMs + 120L, nextRawStartMs - visualLeadMs)
                (nextAdjStartMs - 5L).coerceAtLeast(adjStartMs + 115L)
            } else {
                adjStartMs + 2800L
            }

            timedPhrases.add(
                TimedPhrase(
                    relIdx = relIdx,
                    rawText = rawText,
                    prevRawText = syncedEntries.getOrNull(i - 1)?.second ?: "",
                    nextRawText = syncedEntries.getOrNull(i + 1)?.second ?: "",
                    startMs = adjStartMs,
                    endMs = adjEndMs
                )
            )
        }

        // 2. Group consecutive phrases into continuous time-based Scene Windows (~3.4s – 5.0s per frame)
        //    so lyric phrases replace each other in-place without switching the visual frame every phrase!
        val built = mutableListOf<ChoreographedLine>()
        var pCursor = 0
        var sceneSeqIdx = 0

        while (pCursor < timedPhrases.size) {
            val group = sceneSequence[sceneSeqIdx % sceneSequence.size]
            val isOpeningWindow = (sceneSeqIdx == 0)
            val minWinDurMs = targetWindowDurationMs(group, isOpeningWindow)
            val winStartMs = timedPhrases[pCursor].startMs

            var winEndIdx = pCursor
            while (winEndIdx < timedPhrases.lastIndex) {
                val nextPhraseStartMs = timedPhrases[winEndIdx + 1].startMs
                val elapsedIfSwitch = nextPhraseStartMs - winStartMs
                if (elapsedIfSwitch < minWinDurMs) {
                    winEndIdx++
                } else {
                    break
                }
            }

            val winEndMs = max(timedPhrases[winEndIdx].endMs, winStartMs + minWinDurMs)
            val windowTickerText = (pCursor..winEndIdx)
                .joinToString("   ") { timedPhrases[it].rawText.trim() }
                .ifBlank { timedPhrases[pCursor].rawText }

            for (k in pCursor..winEndIdx) {
                val tp = timedPhrases[k]
                val subVar = k - pCursor
                val isLastInWin = (k == winEndIdx)
                val beats = buildBeatsForSceneGroup(tp.rawText, group)

                built.add(
                    ChoreographedLine(
                        clipPhraseIndex = tp.relIdx,
                        totalClipPhrases = totalClipPhrases,
                        subVariant = subVar,
                        rawText = tp.rawText,
                        prevRawText = tp.prevRawText,
                        nextRawText = tp.nextRawText,
                        startMs = tp.startMs,
                        endMs = tp.endMs,
                        sceneWindowStartMs = winStartMs,
                        sceneWindowEndMs = winEndMs,
                        isLastInSceneWindow = isLastInWin,
                        windowTickerText = windowTickerText,
                        sceneGroup = group,
                        beats = beats
                    )
                )
            }

            pCursor = winEndIdx + 1
            sceneSeqIdx++
        }

        cachedLyricsHash = hash
        cachedClipStartBucket = clipBucket
        cachedIntroEndMs = cardAppearMs
        cachedLines = built
    }

    /**
     * Automatically subdivides long lyric lines (> 5 words or > 26 characters) into natural,
     * high-impact 3–5 word phrases so long rap/pop sentences never shrink into tiny text!
     * Strictly bounds all sub-phrases inside `[entryStartMs, nextEntryStartMs)` and distributes
     * line-synced sub-phrase start times across the active vocal span (`0.82f` of line duration)
     * so sub-phrases 2 and 3 trigger right when sung with zero lag.
     */
    private fun splitLongEntriesIntoReadablePhrases(
        valid: List<LyricsEntry>,
        cardAppearMs: Long
    ): List<Pair<Long, String>> {
        val isUnsynced = valid.size > 1 && valid.all { it.time <= 0L }
        val result = mutableListOf<Pair<Long, String>>()

        for (idx in valid.indices) {
            val entry = valid[idx]
            val cleanLine = entry.text.trim()
            val rawWords = cleanLine.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (rawWords.isEmpty()) continue

            val entryStartMs = if (isUnsynced) {
                cardAppearMs + idx * 2400L
            } else {
                entry.time
            }
            val nextEntryStartMs = if (isUnsynced) {
                cardAppearMs + (idx + 1) * 2400L
            } else {
                val rawNext = valid.getOrNull(idx + 1)?.time ?: (entryStartMs + 3200L)
                max(entryStartMs + 300L, rawNext)
            }
            val availableEntrySpanMs = (nextEntryStartMs - entryStartMs).coerceAtLeast(300L)

            // Keep short 1..5 word lines intact (or when the entire line duration is very short < 950ms)
            if ((rawWords.size <= 5 && cleanLine.length <= 28) || availableEntrySpanMs < 950L) {
                result.add(entryStartMs to cleanLine)
                continue
            }

            // 1. First split into clauses at punctuation boundaries (comma, semicolon, question mark, etc.)
            //    while keeping 1-word interjections (e.g. "Yo,", "Baby,") attached to the following words.
            val clauses = mutableListOf<IntRange>()
            var clauseStart = 0
            for (wIdx in rawWords.indices) {
                val w = rawWords[wIdx]
                val endsClause = w.endsWith(",") || w.endsWith(";") || w.endsWith(":") ||
                    w.endsWith("?") || w.endsWith("!")
                val wordsInClause = wIdx - clauseStart + 1
                val remainingAfter = rawWords.size - (wIdx + 1)
                if (endsClause && wordsInClause >= 2 && remainingAfter >= 2) {
                    clauses.add(clauseStart..wIdx)
                    clauseStart = wIdx + 1
                }
            }
            if (clauseStart < rawWords.size) {
                clauses.add(clauseStart until rawWords.size)
            }

            // 2. Subdivide any clause that still has > 5 words (or > 25 chars with >= 5 words)
            //    into balanced 3..5 word chunks!
            val phraseRanges = mutableListOf<IntRange>()
            for (clause in clauses) {
                val cStart = clause.first
                val cEndInclusive = clause.last
                val cLen = cEndInclusive - cStart + 1
                val cChars = (cStart..cEndInclusive).sumOf { rawWords[it].length } + (cLen - 1)
                if (cLen <= 4 || (cLen == 5 && cChars <= 24)) {
                    phraseRanges.add(clause)
                } else {
                    val numChunks = ((cLen + 3) / 4).coerceAtLeast(2)
                    var cur = cStart
                    for (chunkIdx in 0 until numChunks) {
                        val remainingWords = cEndInclusive - cur + 1
                        val remainingChunks = numChunks - chunkIdx
                        val take = ((remainingWords + remainingChunks - 1) / remainingChunks).coerceAtLeast(1)
                        val chunkEnd = (cur + take - 1).coerceAtMost(cEndInclusive)
                        if (cur <= chunkEnd) {
                            phraseRanges.add(cur..chunkEnd)
                        }
                        cur = chunkEnd + 1
                    }
                }
            }

            // 3. Assign accurate timestamps to each sub-phrase strictly within [entryStartMs, nextEntryStartMs)
            val entryWordTimings = entry.words
            val hasExactWordSync = !isUnsynced &&
                entryWordTimings != null &&
                entryWordTimings.size == rawWords.size

            // Singers usually articulate the words in the first ~82% of the LRC interval and pause/breathe in the last ~18%
            val activeVocalSpanMs = (availableEntrySpanMs * 0.82f).toLong().coerceIn(
                min(availableEntrySpanMs - 60L, phraseRanges.size * 260L),
                availableEntrySpanMs - 60L
            )
            val weights = phraseRanges.map { range ->
                range.sumOf { rawWords[it].length + 2 }.coerceAtLeast(4)
            }
            val totalWeight = weights.sum().coerceAtLeast(1)

            var accumulatedWeight = 0
            var lastSubStartMs = entryStartMs
            for (pIdx in phraseRanges.indices) {
                val range = phraseRanges[pIdx]
                val phraseText = range.joinToString(" ") { rawWords[it] }
                val proportionalStartMs = entryStartMs + (activeVocalSpanMs * accumulatedWeight) / totalWeight
                val rawPhraseStartMs = if (pIdx == 0) {
                    entryStartMs
                } else if (hasExactWordSync && entryWordTimings != null) {
                    val wordStartMs = (entryWordTimings[range.first].startTime * 1000.0).toLong()
                    if (wordStartMs in (entryStartMs + 100L) until (nextEntryStartMs - 100L)) {
                        wordStartMs
                    } else {
                        proportionalStartMs
                    }
                } else {
                    proportionalStartMs
                }
                val minAllowedStart = if (pIdx == 0) entryStartMs else (lastSubStartMs + 160L)
                val maxAllowedStart = (nextEntryStartMs - (phraseRanges.size - pIdx) * 140L).coerceAtLeast(minAllowedStart)
                val phraseStartMs = rawPhraseStartMs.coerceIn(minAllowedStart, maxAllowedStart)

                result.add(phraseStartMs to phraseText)
                lastSubStartMs = phraseStartMs
                accumulatedWeight += weights[pIdx]
            }
        }

        return result
    }

    /**
     * Splits a lyric line into sequential beats for [group] WITHOUT ever repeating words artificially
     * and keeping each beat to 1–2 punchy words so every beat renders at massive size!
     */
    private fun buildBeatsForSceneGroup(
        rawText: String,
        group: SceneGroup
    ): List<BeatToken> {
        val words = rawText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) {
            return listOf(BeatToken("", "ANTIDOP", 0f, 1f, 0))
        }

        return when (group) {
            SceneGroup.PLAYER_CARD_ORBIT,
            SceneGroup.GRID_HOOK_TRILOGY,
            SceneGroup.BLACKOUT_OUTRO_PUNCH -> {
                when (words.size) {
                    1 -> {
                        // Single word -> 1 clean beat at center/climax slot (subStyle = 2)
                        listOf(BeatToken("", words[0], 0f, 1f, 2))
                    }
                    2 -> {
                        // 2 words -> 2 natural beats (never repeating words[0]!)
                        listOf(
                            BeatToken("", words[0], 0.00f, 0.46f, 0),
                            BeatToken("", words[1], 0.46f, 1.00f, 2)
                        )
                    }
                    3 -> {
                        listOf(
                            BeatToken("", words[0], 0.00f, 0.34f, 0),
                            BeatToken("", words[1], 0.34f, 0.66f, 1),
                            BeatToken("", words[2], 0.66f, 1.00f, 2)
                        )
                    }
                    4 -> {
                        // Exact match to "Better than he can" -> Beat 0: "BETTER", Beat 1: "THAN HE", Beat 2: "CAN"
                        if (words[1].length + words[2].length <= words[0].length + words[1].length) {
                            listOf(
                                BeatToken("", words[0], 0.00f, 0.34f, 0),
                                BeatToken("", "${words[1]} ${words[2]}", 0.34f, 0.66f, 1),
                                BeatToken("", words[3], 0.66f, 1.00f, 2)
                            )
                        } else {
                            listOf(
                                BeatToken("", "${words[0]} ${words[1]}", 0.00f, 0.36f, 0),
                                BeatToken("", words[2], 0.36f, 0.66f, 1),
                                BeatToken("", words[3], 0.66f, 1.00f, 2)
                            )
                        }
                    }
                    else -> {
                        // 5+ words -> chunk into max 2 words per beat so no beat is ever long or small!
                        val chunks = mutableListOf<String>()
                        var i = 0
                        while (i < words.size) {
                            if (i + 1 < words.size && (words[i].length + words[i + 1].length <= 10 || words.size - i > 3)) {
                                chunks.add("${words[i]} ${words[i + 1]}")
                                i += 2
                            } else {
                                chunks.add(words[i])
                                i += 1
                            }
                        }
                        val count = chunks.size.coerceAtLeast(1)
                        chunks.mapIndexed { bIdx, text ->
                            val sFrac = bIdx.toFloat() / count.toFloat()
                            val eFrac = (bIdx + 1).toFloat() / count.toFloat()
                            val slot = if (bIdx == chunks.lastIndex) 2 else (bIdx % 2)
                            BeatToken("", text, sFrac, eFrac, slot)
                        }
                    }
                }
            }

            SceneGroup.CRIMSON_GRID_CHORUS -> {
                buildCrimsonChorusBeats(words)
            }

            SceneGroup.CYAN_TICKER_CANVAS,
            SceneGroup.SPACE_VERSE_TRILOGY -> {
                listOf(BeatToken("", rawText, 0f, 1f, 0))
            }
        }
    }

    private fun buildCrimsonChorusBeats(words: List<String>): List<BeatToken> {
        if (words.size <= 2) {
            return words.mapIndexed { idx, w ->
                val sFrac = idx.toFloat() / words.size.toFloat()
                val eFrac = (idx + 1).toFloat() / words.size.toFloat()
                BeatToken("", w, sFrac, eFrac, idx)
            }
        }
        val rawPairs = mutableListOf<Pair<String, String>>()
        var idx = 0
        while (idx < words.size) {
            val wClean = words[idx].lowercase(Locale.getDefault()).replace(Regex("[^a-z']"), "")
            if ((wClean == "'cause" || wClean == "cause" || wClean == "cuz" || wClean == "karena" || wClean == "tapi" || wClean == "and") &&
                idx + 2 < words.size
            ) {
                rawPairs.add(words[idx] to "${words[idx + 1]} ${words[idx + 2]}")
                idx += 3
            } else if ((wClean == "i" || wClean == "you" || wClean == "he" || wClean == "we" || wClean == "than" || wClean == "ku" || wClean == "kau") &&
                idx + 1 < words.size && words[idx + 1].length <= 4
            ) {
                rawPairs.add("" to "${words[idx]} ${words[idx + 1]}")
                idx += 2
            } else {
                rawPairs.add("" to words[idx])
                idx += 1
            }
        }

        val count = rawPairs.size.coerceAtLeast(1)
        return rawPairs.mapIndexed { bIdx, (top, main) ->
            val sFrac = bIdx.toFloat() / count.toFloat()
            val eFrac = (bIdx + 1).toFloat() / count.toFloat()
            BeatToken(topText = top, mainText = main, startFrac = sFrac, endFrac = eFrac, subStyle = bIdx)
        }
    }

    private fun findActiveBeatIndex(beats: List<BeatToken>, lineProgress: Float): Int {
        for (i in beats.indices) {
            if (lineProgress <= beats[i].endFrac) return i
        }
        return beats.lastIndex
    }

    private fun computeBeatLocalProgress(beat: BeatToken, lineProgress: Float): Float {
        val span = (beat.endFrac - beat.startFrac).coerceAtLeast(0.05f)
        return ((lineProgress - beat.startFrac) / span).coerceIn(0f, 1f)
    }

    private fun fitTextSize(
        text: String,
        baseSize: Float,
        maxWidth: Float,
        paint: Paint
    ): Float {
        if (text.isEmpty()) return baseSize
        paint.textSize = baseSize
        val measured = paint.measureText(text)
        if (measured <= maxWidth || measured <= 1f) return baseSize
        return (baseSize * (maxWidth / measured)).coerceAtLeast(min(width, height) * 0.080f)
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "..."
    }

    private fun apply3DCamera(
        canvas: Canvas,
        pivotX: Float,
        pivotY: Float,
        pitchXDeg: Float,
        yawYDeg: Float,
        rollZDeg: Float
    ) {
        camera3D.save()
        camera3D.setLocation(0f, 0f, -14f)
        camera3D.rotateX(pitchXDeg)
        camera3D.rotateY(yawYDeg)
        camera3D.rotateZ(rollZDeg)
        camera3D.getMatrix(matrix3D)
        camera3D.restore()
        matrix3D.preTranslate(-pivotX, -pivotY)
        matrix3D.postTranslate(pivotX, pivotY)
        canvas.concat(matrix3D)
    }
}
