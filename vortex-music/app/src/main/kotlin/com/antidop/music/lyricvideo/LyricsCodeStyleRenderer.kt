/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyricvideo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.antidop.music.lyrics.LyricsEntry
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Dedicated Canvas renderer for **LyricsCode Style** in VideoLyrics.
 *
 * Clean, silky-smooth dark IDE typography aesthetic:
 * - Pure pitch-black OLED canvas (#030305) with warm crimson/amber cursor bloom
 * - Crisp top filename header (<song>.js // Artist) strictly separated from scrolling code
 * - Automatic poetic JS code formatter with smart 2-line chain wrapping (never truncates words
 *   or clips off-screen)
 * - Signature syntax glow palette: luminous white objects, warm amber methods/strings,
 *   vibrant neon crimson keywords/verbs, electric sky-blue accents, cool silver punctuation
 * - Monotonic sub-pixel smooth character typing (never jumps backwards or stalls on long held notes)
 *   with glowing solid red block cursor (#FF2038) and subtle active-token highlight box
 * - Buttery-smooth damped camera glide + gentle breathing zoom/tilt (zero stutter/shake)
 * - Clean poster-style **Antidop Musik** watermark anchored at the very bottom center.
 */
internal class LyricsCodeStyleRenderer(
    private val width: Int,
    private val height: Int,
    private val appLogoBitmap: Bitmap? = null
) {
    private enum class TokenKind {
        OBJECT,      // Crisp luminous white (#F2F4F8)
        METHOD,      // Warm amber-gold (#F5B041)
        STRING,      // Warm amber-gold (#F5B041)
        KEYWORD_RED, // Neon crimson-red (#FF2942)
        ACCENT_BLUE, // Electric IDE sky-blue (#4DA3FF)
        PUNCTUATION, // Cool silver-slate (#7D8699)
        COMMENT      // Dim IDE comment (#4E5668)
    }

    private data class CodeToken(
        val text: String,
        val kind: TokenKind
    )

    private data class VisualCodeRow(
        val lineNumber: Int?, // null for indented continuation row of a wrapped statement
        val indentSpaces: Int,
        val tokens: List<CodeToken>,
        val fullText: String,
        val charStartInLyric: Int,
        val charEndInLyric: Int
    )

    private data class FormattedLyricStatement(
        val rows: List<VisualCodeRow>,
        val totalChars: Int,
        val rawLyricIndex: Int,
        val startMs: Long,
        val endMs: Long,
        val isDramaticSolo: Boolean = false
    )

    // Exact LyricsCode dark IDE palette
    private val colorBg = Color.parseColor("#030305")
    private val colorWhite = Color.parseColor("#F2F4F8")
    private val colorAmber = Color.parseColor("#F5B041")
    private val colorRed = Color.parseColor("#FF2942")
    private val colorCursor = Color.parseColor("#FF2038")
    private val colorBlue = Color.parseColor("#4DA3FF")
    private val colorPunct = Color.parseColor("#7D8699")
    private val colorComment = Color.parseColor("#4E5668")
    private val colorGutter = Color.parseColor("#2E3340")
    private val colorGutterActive = Color.parseColor("#7A849E")
    private val colorHeader = Color.parseColor("#5C657A")

    // Monospace typography
    private val monoNormal = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    private val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    private val baseCodeTextSize = height * 0.043f   // ~31px on 720p
    private val soloTextSize = height * 0.050f       // ~36px on 720p
    private val gutterTextSize = height * 0.024f     // ~17px
    private val headerTextSize = height * 0.023f     // ~16.5px
    private val captionTextSize = height * 0.021f    // ~15px

    private val bgPaint = Paint().apply {
        color = colorBg
        style = Paint.Style.FILL
    }

    private val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = monoBold
        textSize = baseCodeTextSize
        textAlign = Paint.Align.LEFT
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = monoBold
        textSize = baseCodeTextSize
        textAlign = Paint.Align.LEFT
    }

    private val gutterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = monoNormal
        textSize = gutterTextSize
        color = colorGutter
        textAlign = Paint.Align.RIGHT
    }

    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = monoNormal
        textSize = headerTextSize
        color = colorHeader
        textAlign = Paint.Align.LEFT
    }

    private val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = monoNormal
        textSize = captionTextSize
        color = colorComment
        textAlign = Paint.Align.CENTER
    }

    private val tokenBoxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(24, 232, 238, 248)
        style = Paint.Style.FILL
    }

    private val tokenBoxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(44, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
    }

    private val cursorCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorCursor
        style = Paint.Style.FILL
    }

    private val cursorHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val ambientGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val topFadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    // Poster-style bottom Antidop Musik watermark paints (matching PosterCanvas WatermarkMode2)
    private val watermarkBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val watermarkBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(64, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
    }
    private val watermarkLogoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val watermarkTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(240, 255, 255, 255)
        textSize = height * 0.032f
        typeface = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 700)
        textAlign = Paint.Align.LEFT
        letterSpacing = 0.015f
        setShadowLayer(8f, 0f, 3f, Color.argb(175, 0, 0, 0))
    }

    private val reusableRect = RectF()

    // Cached formatted statements for current lyrics
    private var cachedLyricsKey: Int = 0
    private var cachedSongTitle: String = ""
    private var cachedStatements: List<FormattedLyricStatement> = emptyList()
    private var cachedFlattenedRows: List<Pair<Int, VisualCodeRow>> = emptyList() // (statementIdx, row)

    // Smooth camera & scroll state (damped exponentially for buttery motion)
    private var lastFrameTimeMs: Long = Long.MIN_VALUE
    private var smoothCamX: Float = width * 0.5f
    private var smoothCamY: Float = height * 0.52f
    private var smoothCamZoom: Float = 1.06f
    private var smoothCamTilt: Float = -0.8f
    private var smoothScrollRowIndex: Float = 0f

    // Pre-seeded snow particles for optional snow mode
    private val ambientParticles = Array(38) { idx ->
        val seed = (idx * 7919 + 104729).toFloat()
        floatArrayOf(
            (abs(sin(seed * 0.013f)) * width),
            (abs(cos(seed * 0.019f)) * height),
            1.4f + (idx % 4) * 0.7f,
            16f + (idx % 5) * 8f,
            (idx % 7) * 0.9f
        )
    }

    private val dramaticRedWords = setOf(
        "if", "else", "but", "not", "no", "never", "cant", "can't", "dont", "don't",
        "wont", "won't", "wasnt", "wasn't", "isnt", "isn't", "didnt", "didn't",
        "was", "hooked", "real", "daring", "die", "dead", "pain", "hurt", "cry",
        "tears", "broken", "break", "fall", "falling", "lost", "gone", "burn", "fire",
        "blood", "heartbreak", "lie", "lies", "fake", "alone", "dark", "night",
        "fear", "fade", "fading", "wrong", "trap", "trapped", "bleed", "scar", "scars",
        "away", "bore", "leave", "leaving", "miss", "missing", "keep",
        "tapi", "namun", "tetapi", "bukan", "jangan", "tidak", "tak", "hilang",
        "luka", "sakit", "pergi", "mati", "hancur", "jatuh", "tangis", "sepi",
        "gelap", "palsu", "bohong", "salah", "retak", "pedih", "sendiri"
    )

    private val primaryWhiteWords = setOf(
        "i", "me", "my", "mine", "myself", "she", "he", "they", "we", "us", "you",
        "your", "it", "this", "that", "something", "someone", "everything", "nothing",
        "ive", "i've", "im", "i'm", "do", "and", "or", "take", "somewhere",
        "aku", "ku", "kamu", "kau", "dia", "kita", "kami", "mereka", "ini", "itu",
        "semua", "tiada", "diri", "hatiku", "jiwaku"
    )

    private val accentBlueWords = setOf(
        "her", "his", "our", "ours", "their", "one", "all", "love", "heart", "soul", "eyes",
        "look", "mind", "time", "world", "dream", "dreams", "dreaming", "star", "stars", "sky",
        "moon", "sun", "light", "magic", "story", "fairy", "angel", "heaven", "peace",
        "under", "over", "into", "from", "with", "for", "out", "through", "like", "can",
        "still", "always", "forever", "tonight", "here", "there", "more", "just", "feel",
        "voice", "hear", "singing", "thinking", "been",
        "cinta", "hati", "jiwa", "mata", "waktu", "dunia", "mimpi", "bintang",
        "langit", "bulan", "cahaya", "untuk", "dari", "dalam", "dengan", "seperti",
        "selalu", "selamanya", "malam", "rindu", "rasa", "kenangan"
    )

    private val conditionalStarters = setOf(
        "if", "when", "while", "until", "whenever", "kalau", "jika", "bila", "saat", "ketika"
    )

    private val contrastStarters = setOf(
        "but", "yet", "though", "although", "tapi", "namun", "tetapi", "meski"
    )

    /**
     * Renders one complete 1280x720 LyricsCode Style frame onto [canvas].
     */
    fun renderFrame(
        canvas: Canvas,
        currentTimeMs: Long,
        amplitude: Float,
        bassHitImpulse: Float,
        lyrics: List<LyricsEntry>?,
        songTitle: String,
        songArtist: String,
        jedagJedugEnabled: Boolean,
        snowEnabled: Boolean
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val tSec = currentTimeMs / 1000f

        // Subtle, refined audio energy (smooth pulse only — never jerky!)
        val energy = if (jedagJedugEnabled) {
            (amplitude * 0.55f + bassHitImpulse * 0.35f).coerceIn(0f, 1.0f)
        } else {
            (amplitude * 0.20f).coerceIn(0f, 0.35f)
        }

        // 1. Clean OLED pitch-black background
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Subtle dark atmospheric radial depth
        ambientGlowPaint.shader = RadialGradient(
            w * 0.5f, h * 0.48f, w * 0.65f,
            intArrayOf(
                Color.argb(20, 26, 30, 44),
                Color.argb(6, 10, 12, 18),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, ambientGlowPaint)
        ambientGlowPaint.shader = null

        if (snowEnabled) {
            renderSubtleSnow(canvas, tSec, energy)
        }

        // 2. Build / reuse formatted poetic JS statements
        ensureStatementsCached(lyrics, songTitle, songArtist)
        val statements = cachedStatements
        val flatRows = cachedFlattenedRows
        if (statements.isEmpty() || flatRows.isEmpty()) {
            renderBottomAntidopWatermark(canvas)
            return
        }

        // Locate active statement
        var activeStmtIdx = 0
        for (i in statements.indices) {
            if (currentTimeMs >= statements[i].startMs) {
                activeStmtIdx = i
            } else {
                break
            }
        }
        val activeStmt = statements[activeStmtIdx]
        val stmtDuration = (activeStmt.endMs - activeStmt.startMs).coerceAtLeast(650L)
        val elapsedInStmt = (currentTimeMs - activeStmt.startMs).coerceAtLeast(0L)

        // 3. Monotonic, silky-smooth sub-character typing progress (NEVER jumps backwards!)
        val rawEntry = lyrics?.getOrNull(activeStmt.rawLyricIndex)
        val (typedFloat, typeFraction) = computeSmoothMonotonicTyping(
            stmt = activeStmt,
            entry = rawEntry,
            currentTimeMs = currentTimeMs,
            elapsedInStmt = elapsedInStmt,
            stmtDuration = stmtDuration
        )

        // Determine which flattened visual row the active typing cursor currently sits on
        var activeFlatRowIdx = 0
        for (idx in flatRows.indices) {
            val (sIdx, row) = flatRows[idx]
            if (sIdx == activeStmtIdx) {
                activeFlatRowIdx = idx
                if (typedFloat <= row.charEndInLyric.toFloat() || idx == flatRows.lastIndex) {
                    break
                }
            }
        }
        val activeRow = flatRows[activeFlatRowIdx].second
        val isSoloFinale = activeStmt.isDramaticSolo && activeStmt.rows.size == 1

        // Compute layout geometry in virtual 1280x720 IDE space (centered cleanly between header & watermark)
        val codeBlockLeft = w * 0.165f
        val maxContentWidth = w * 0.72f
        val gutterRightX = codeBlockLeft - (w * 0.025f)
        val activeFontSize = computeFittedFontSize(
            row = activeRow,
            baseSize = if (isSoloFinale) soloTextSize else baseCodeTextSize,
            maxWidth = maxContentWidth
        )
        val lineHeight = baseCodeTextSize * 1.56f
        val activeBaselineY = if (isSoloFinale) h * 0.50f else h * 0.54f

        // Compute smooth sub-pixel cursor X on the active row (ZERO character-step snapping!)
        codePaint.textSize = activeFontSize
        val activeIndentW = codePaint.measureText("  ".repeat(activeRow.indentSpaces))
        val activeRowStartX = if (isSoloFinale) {
            val fullW = codePaint.measureText(activeRow.fullText)
            ((w - fullW) * 0.5f).coerceAtLeast(w * 0.10f)
        } else {
            codeBlockLeft + activeIndentW
        }

        val charsOnActiveRowFloat = (typedFloat - activeRow.charStartInLyric)
            .coerceIn(0f, activeRow.fullText.length.toFloat())
        val floorChars = floor(charsOnActiveRowFloat).toInt().coerceIn(0, activeRow.fullText.length)
        val ceilChars = (floorChars + 1).coerceAtMost(activeRow.fullText.length)
        val subCharFrac = (charsOnActiveRowFloat - floorChars).coerceIn(0f, 1f)

        val xFloor = codePaint.measureText(activeRow.fullText.substring(0, floorChars))
        val xCeil = codePaint.measureText(activeRow.fullText.substring(0, ceilChars))
        val smoothCursorX = activeRowStartX + lerp(xFloor, xCeil, subCharFrac)
        val smoothCursorY = activeBaselineY

        // 4. Silky-smooth damped camera tracking (gentle glide, NO violent whips, NO shake!)
        val dtSec = computeDeltaSeconds(currentTimeMs)
        val pullBackPhase = ((typeFraction - 0.85f) / 0.15f).coerceIn(0f, 1f)
        val smoothPullBack = pullBackPhase * pullBackPhase * (3f - 2f * pullBackPhase)

        // Subtle zoom-in while typing (1.09x..1.13x), easing gently to 1.02x when line completes
        val baseZoom = if (isSoloFinale) 1.08f else lerp(1.11f, 1.02f, smoothPullBack)
        val targetZoom = baseZoom + (sin(tSec * 0.85f) * 0.012f) + (energy * 0.018f)

        // Camera glides gently toward the midpoint between frame center and active cursor
        // so transitions to a new line feel like a smooth cinematic pan instead of a sudden snap!
        val desiredFocusX = lerp(
            (w * 0.48f) * 0.62f + smoothCursorX * 0.38f,
            w * 0.50f,
            smoothPullBack * 0.85f
        ).coerceIn(w * 0.36f, w * 0.64f)

        val desiredFocusY = lerp(h * 0.50f, h * 0.49f, smoothPullBack)
        val targetTilt = if (isSoloFinale) {
            sin(tSec * 0.6f) * 0.45f
        } else {
            lerp(-1.15f + sin(tSec * 0.72f) * 0.45f, -0.25f, smoothPullBack)
        }

        if (dtSec <= 0f || dtSec > 0.45f) {
            smoothCamX = desiredFocusX
            smoothCamY = desiredFocusY
            smoothCamZoom = targetZoom
            smoothCamTilt = targetTilt
            smoothScrollRowIndex = activeFlatRowIdx.toFloat()
        } else {
            val camRate = 1f - exp(-dtSec * 3.6f)
            val zoomRate = 1f - exp(-dtSec * 3.2f)
            val scrollRate = 1f - exp(-dtSec * 7.8f)
            smoothCamX = lerp(smoothCamX, desiredFocusX, camRate)
            smoothCamY = lerp(smoothCamY, desiredFocusY, camRate)
            smoothCamZoom = lerp(smoothCamZoom, targetZoom, zoomRate)
            smoothCamTilt = lerp(smoothCamTilt, targetTilt, camRate)
            smoothScrollRowIndex = lerp(smoothScrollRowIndex, activeFlatRowIdx.toFloat(), scrollRate)
        }

        // 5. Render camera-transformed code editor canvas clipped cleanly between header & watermark
        val codeClipTop = h * 0.165f
        val codeClipBottom = h * 0.885f

        val clipSave = canvas.save()
        canvas.clipRect(0f, codeClipTop, w, codeClipBottom)

        val sceneSave = canvas.save()
        canvas.translate(w * 0.5f, h * 0.51f)
        canvas.rotate(smoothCamTilt)
        canvas.scale(smoothCamZoom, smoothCamZoom)
        canvas.translate(-smoothCamX, -smoothCamY)

        // Warm crimson/amber ambient bloom softly anchored behind the active typing cursor
        val bloomRadius = h * (0.44f + energy * 0.08f)
        val bloomRedAlpha = (52 + (energy * 26f).toInt()).coerceIn(44, 88)
        val bloomAmberAlpha = (24 + (energy * 14f).toInt()).coerceIn(18, 46)
        ambientGlowPaint.shader = RadialGradient(
            smoothCursorX, smoothCursorY - activeFontSize * 0.25f, bloomRadius,
            intArrayOf(
                Color.argb(bloomRedAlpha, 255, 32, 56),
                Color.argb(bloomAmberAlpha, 245, 168, 56),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.44f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(smoothCursorX, smoothCursorY - activeFontSize * 0.25f, bloomRadius, ambientGlowPaint)
        ambientGlowPaint.shader = null

        // Render up to 5 previous rows + all rows of the active statement up to the active row
        val firstVisibleRowIdx = if (isSoloFinale) activeFlatRowIdx else max(0, activeFlatRowIdx - 5)
        for (rIdx in firstVisibleRowIdx..activeFlatRowIdx) {
            val (stmtIdx, row) = flatRows[rIdx]
            val isRowOfActiveStmt = (stmtIdx == activeStmtIdx)
            val isCursorRow = (rIdx == activeFlatRowIdx)
            val rowOffset = rIdx - smoothScrollRowIndex
            val baselineY = activeBaselineY + (rowOffset * lineHeight)

            // Smooth distance-based opacity falloff for scrolled history lines
            val distUp = (-rowOffset).coerceAtLeast(0f)
            val rowAlpha = when {
                isRowOfActiveStmt -> 1.0f
                distUp < 1.2f -> 0.58f
                distUp < 2.2f -> 0.40f
                distUp < 3.2f -> 0.25f
                distUp < 4.2f -> 0.13f
                else -> 0.05f
            }.coerceIn(0f, 1f)

            if (rowAlpha <= 0.03f) continue

            val rowFontSize = computeFittedFontSize(
                row = row,
                baseSize = if (isCursorRow && isSoloFinale) soloTextSize else baseCodeTextSize,
                maxWidth = maxContentWidth
            )
            codePaint.textSize = rowFontSize
            glowPaint.textSize = rowFontSize

            val rowStartX = if (isCursorRow && isSoloFinale) {
                activeRowStartX
            } else {
                codeBlockLeft + codePaint.measureText("  ".repeat(row.indentSpaces))
            }

            // Left gutter line number (shown on first row of each statement)
            if (!isSoloFinale && row.lineNumber != null) {
                gutterPaint.color = if (isRowOfActiveStmt) colorGutterActive else colorGutter
                gutterPaint.alpha = (if (isRowOfActiveStmt) 210 else (rowAlpha * 175).toInt()).coerceIn(18, 220)
                canvas.drawText(row.lineNumber.toString().padStart(2, '0'), gutterRightX, baselineY, gutterPaint)
            }

            val maxCharsToDraw = when {
                !isRowOfActiveStmt -> row.fullText.length
                !isCursorRow -> row.fullText.length // Earlier wrapped row of current statement is already typed
                else -> floorChars
            }

            // Subtle active token highlight box behind the currently typed token
            if (isCursorRow && maxCharsToDraw > 0) {
                drawActiveTokenHighlightBox(
                    canvas = canvas,
                    row = row,
                    revealedChars = maxCharsToDraw,
                    startX = rowStartX,
                    baselineY = baselineY,
                    fontSize = rowFontSize
                )
            }

            // Crisp syntax-highlighted code text with luminous active glow
            drawSyntaxRow(
                canvas = canvas,
                row = row,
                maxChars = maxCharsToDraw,
                startX = rowStartX,
                baselineY = baselineY,
                alpha = rowAlpha,
                isActive = isRowOfActiveStmt
            )
        }

        // Smooth glowing solid red block cursor (#FF2038)
        drawRedBlockCursor(
            canvas = canvas,
            cursorX = smoothCursorX,
            baselineY = smoothCursorY,
            fontSize = activeFontSize,
            tSec = tSec,
            isTypingFinished = typeFraction >= 0.995f,
            energy = energy
        )

        // Subtle comment underneath solo dramatic line
        if (isSoloFinale && songArtist.isNotBlank()) {
            captionPaint.color = colorComment
            captionPaint.alpha = (170 * typeFraction.coerceIn(0.2f, 1f)).toInt()
            canvas.drawText(
                "// ${songArtist.trim()}  •  ${buildFilenameSlug(songTitle)}",
                w * 0.5f,
                activeBaselineY + activeFontSize * 1.65f,
                captionPaint
            )
        }

        canvas.restoreToCount(sceneSave)

        // Smooth top fade mask inside clip region so history lines melt seamlessly into black
        // well below the filename header (ZERO overlap ever!)
        topFadePaint.shader = LinearGradient(
            0f, codeClipTop, 0f, codeClipTop + h * 0.13f,
            intArrayOf(colorBg, Color.argb(215, 3, 3, 5), Color.TRANSPARENT),
            floatArrayOf(0f, 0.38f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, codeClipTop, w, codeClipTop + h * 0.13f, topFadePaint)
        topFadePaint.shader = null

        canvas.restoreToCount(clipSave)

        // 6. Clean IDE Filename Header strictly in the top margin (NEVER overlaps code!)
        if (!isSoloFinale) {
            val fileSlug = buildFilenameSlug(songTitle)
            val headerX = w * 0.145f
            val headerY = h * 0.115f
            dotPaint.color = Color.argb(185, 255, 41, 66)
            canvas.drawCircle(headerX + 4f, headerY - headerTextSize * 0.30f, 4.2f, dotPaint)
            headerPaint.color = colorHeader
            canvas.drawText(fileSlug, headerX + 19f, headerY, headerPaint)

            if (songArtist.isNotBlank()) {
                val slugW = headerPaint.measureText(fileSlug)
                headerPaint.color = Color.argb(125, 130, 140, 162)
                canvas.drawText("  // ${songArtist.trim().take(34)}", headerX + 26f + slugW, headerY, headerPaint)
            }
        }

        // 7. Poster-style Antidop Musik watermark anchored cleanly at the bottom center
        renderBottomAntidopWatermark(canvas)
    }

    /**
     * Computes a strictly monotonic, silky-smooth float character index (`0f..stmt.totalChars`).
     * Guarantees the cursor NEVER jumps backwards and never drags awkwardly over held notes.
     */
    private fun computeSmoothMonotonicTyping(
        stmt: FormattedLyricStatement,
        entry: LyricsEntry?,
        currentTimeMs: Long,
        elapsedInStmt: Long,
        stmtDuration: Long
    ): Pair<Float, Float> {
        val totalChars = stmt.totalChars
        if (totalChars <= 0) return 0f to 1f

        val words = entry?.words
        if (!words.isNullOrEmpty() && words.size >= 2) {
            val firstStartMs = (words.first().startTime * 1000.0).toLong()
            val lastStartMs = (words.last().startTime * 1000.0).toLong()
            val rawLastEndMs = (words.last().endTime * 1000.0).toLong()

            // Cap how long the final held note stretches typing (max 900ms for the final word)
            // so sustained notes like "keeeeeeep" finish typing briskly and smoothly blink at the end!
            val cappedLastEndMs = min(rawLastEndMs, lastStartMs + 900L).coerceAtLeast(lastStartMs + 280L)
            val effectiveSpanMs = (cappedLastEndMs - firstStartMs).coerceAtLeast(450L)

            if (currentTimeMs <= firstStartMs) {
                return 0.6f to 0.02f
            }
            if (currentTimeMs >= cappedLastEndMs) {
                return totalChars.toFloat() to 1f
            }

            // Build strictly monotonic anchor points (timeMs -> fraction 0..1) from real word timestamps
            // so rhythm matches the singer's phrasing while NEVER jumping backwards!
            val wordCount = words.size
            for (i in 0 until wordCount) {
                val wStart = (words[i].startTime * 1000.0).toLong()
                val nextStart = if (i + 1 < wordCount) {
                    (words[i + 1].startTime * 1000.0).toLong().coerceAtLeast(wStart + 90L)
                } else {
                    cappedLastEndMs
                }
                val wEnd = min(
                    (words[i].endTime * 1000.0).toLong().coerceAtLeast(wStart + 110L),
                    min(nextStart, wStart + 850L)
                ).coerceAtLeast(wStart + 90L)

                val fracStart = i.toFloat() / wordCount.toFloat()
                val fracEnd = (i + 1).toFloat() / wordCount.toFloat()

                if (currentTimeMs < wStart) {
                    val f = fracStart.coerceIn(0f, 1f)
                    return (f * totalChars).coerceIn(0.6f, totalChars.toFloat()) to f
                } else if (currentTimeMs <= nextStart) {
                    val localT = ((currentTimeMs - wStart).toFloat() / (wEnd - wStart).coerceAtLeast(1L)).coerceIn(0f, 1f)
                    // Slight smooth-step inside each word for natural organic typing cadence
                    val smoothLocal = localT * 0.72f + (localT * localT * (3f - 2f * localT)) * 0.28f
                    val f = lerp(fracStart, fracEnd, smoothLocal).coerceIn(0f, 1f)
                    return (f * totalChars).coerceIn(0.6f, totalChars.toFloat()) to f
                }
            }

            val fallbackFrac = ((currentTimeMs - firstStartMs).toFloat() / effectiveSpanMs).coerceIn(0f, 1f)
            return (fallbackFrac * totalChars) to fallbackFrac
        }

        // Standard line-synced LRC: crisp natural typing speed capped so long pauses don't stall typing!
        val idealTypingMs = (totalChars * 58f).coerceIn(650f, 2600f)
        val typingWindowMs = min(stmtDuration * 0.76f, idealTypingMs).coerceAtLeast(450f)
        val rawFrac = (elapsedInStmt / typingWindowMs).coerceIn(0f, 1f)
        // Smooth ease-out curve for crisp finish
        val easedFrac = 1f - (1f - rawFrac) * (1f - rawFrac) * 0.22f - (1f - rawFrac) * 0.78f
        val typed = (easedFrac * totalChars).coerceIn(0.6f, totalChars.toFloat())
        return typed to rawFrac
    }

    private fun computeFittedFontSize(row: VisualCodeRow, baseSize: Float, maxWidth: Float): Float {
        codePaint.textSize = baseSize
        val indentW = codePaint.measureText("  ".repeat(row.indentSpaces))
        val textW = codePaint.measureText(row.fullText) + indentW
        if (textW <= maxWidth || textW <= 1f) return baseSize
        return (baseSize * (maxWidth / textW)).coerceAtLeast(height * 0.028f)
    }

    private fun drawActiveTokenHighlightBox(
        canvas: Canvas,
        row: VisualCodeRow,
        revealedChars: Int,
        startX: Float,
        baselineY: Float,
        fontSize: Float
    ) {
        var cursorChar = 0
        var activeTokenStartPx = startX
        var activeTokenWidthPx = 0f

        for (token in row.tokens) {
            val tokenLen = token.text.length
            val tokenEndChar = cursorChar + tokenLen
            if (revealedChars in (cursorChar + 1)..tokenEndChar) {
                val visibleInToken = revealedChars - cursorChar
                val visibleSub = token.text.take(visibleInToken)
                if (token.kind != TokenKind.PUNCTUATION && visibleSub.isNotBlank()) {
                    activeTokenWidthPx = codePaint.measureText(visibleSub)
                }
                break
            }
            activeTokenStartPx += codePaint.measureText(token.text)
            cursorChar = tokenEndChar
        }

        if (activeTokenWidthPx > 2f) {
            val padX = fontSize * 0.16f
            reusableRect.set(
                activeTokenStartPx - padX,
                baselineY - fontSize * 0.88f,
                activeTokenStartPx + activeTokenWidthPx + padX,
                baselineY + fontSize * 0.24f
            )
            canvas.drawRoundRect(reusableRect, 5f, 5f, tokenBoxFillPaint)
            canvas.drawRoundRect(reusableRect, 5f, 5f, tokenBoxStrokePaint)
        }
    }

    private fun drawSyntaxRow(
        canvas: Canvas,
        row: VisualCodeRow,
        maxChars: Int,
        startX: Float,
        baselineY: Float,
        alpha: Float,
        isActive: Boolean
    ) {
        if (maxChars <= 0) return
        var drawnChars = 0
        var x = startX

        for (token in row.tokens) {
            if (drawnChars >= maxChars) break
            val remaining = maxChars - drawnChars
            val slice = if (token.text.length <= remaining) {
                token.text
            } else {
                token.text.substring(0, remaining)
            }

            val baseColor = colorForToken(token.kind)
            val alphaInt = (alpha * 255f).toInt().coerceIn(0, 255)

            // Luminous syntax bloom on active statement
            if (isActive && token.kind != TokenKind.PUNCTUATION) {
                val glowRadius = when (token.kind) {
                    TokenKind.KEYWORD_RED -> 16f
                    TokenKind.OBJECT -> 11f
                    TokenKind.METHOD, TokenKind.STRING -> 13f
                    TokenKind.ACCENT_BLUE -> 13f
                    else -> 8f
                }
                val glowAlpha = when (token.kind) {
                    TokenKind.KEYWORD_RED -> 140
                    TokenKind.OBJECT -> 90
                    else -> 110
                }
                glowPaint.color = Color.argb(
                    (glowAlpha * alpha).toInt().coerceIn(0, 255),
                    Color.red(baseColor),
                    Color.green(baseColor),
                    Color.blue(baseColor)
                )
                glowPaint.setShadowLayer(glowRadius, 0f, 0f, baseColor)
                canvas.drawText(slice, x, baselineY, glowPaint)
                glowPaint.clearShadowLayer()
            }

            codePaint.color = Color.argb(
                alphaInt,
                Color.red(baseColor),
                Color.green(baseColor),
                Color.blue(baseColor)
            )
            canvas.drawText(slice, x, baselineY, codePaint)

            x += codePaint.measureText(slice)
            drawnChars += slice.length
        }
    }

    private fun drawRedBlockCursor(
        canvas: Canvas,
        cursorX: Float,
        baselineY: Float,
        fontSize: Float,
        tSec: Float,
        isTypingFinished: Boolean,
        energy: Float
    ) {
        val blink = if (isTypingFinished) {
            0.55f + 0.45f * sin(tSec * 5.8f)
        } else {
            0.92f + 0.08f * sin(tSec * 10f)
        }
        val charW = codePaint.measureText("M").coerceAtLeast(fontSize * 0.56f)
        val cursorW = charW * 0.66f
        val cursorTop = baselineY - fontSize * 0.86f
        val cursorBottom = baselineY + fontSize * 0.20f
        val cx = cursorX + 3f + cursorW * 0.5f
        val cy = (cursorTop + cursorBottom) * 0.5f

        val haloRadius = fontSize * (1.50f + energy * 0.25f)
        cursorHaloPaint.shader = RadialGradient(
            cx, cy, haloRadius,
            intArrayOf(
                Color.argb((140 * blink).toInt().coerceIn(0, 255), 255, 24, 52),
                Color.argb((54 * blink).toInt().coerceIn(0, 255), 255, 35, 60),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, haloRadius, cursorHaloPaint)
        cursorHaloPaint.shader = null

        cursorCorePaint.color = Color.argb((245 * blink).toInt().coerceIn(60, 255), 255, 32, 56)
        reusableRect.set(cursorX + 3f, cursorTop, cursorX + 3f + cursorW, cursorBottom)
        canvas.drawRoundRect(reusableRect, 3f, 3f, cursorCorePaint)

        cursorCorePaint.color = Color.argb((175 * blink).toInt().coerceIn(0, 255), 255, 135, 148)
        reusableRect.inset(cursorW * 0.24f, fontSize * 0.14f)
        canvas.drawRoundRect(reusableRect, 2f, 2f, cursorCorePaint)
    }

    /**
     * Renders the Antidop Musik bottom-center watermark matching the Poster WatermarkMode2 design:
     * dark-glass rounded badge with app logo + bold white "Antidop Musik" label anchored at the base.
     */
    private fun renderBottomAntidopWatermark(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val label = "Antidop Musik"

        val badgeSize = h * 0.044f
        val cornerRadius = badgeSize * 0.27f
        val gap = badgeSize * 0.30f
        val padBottom = h * 0.032f

        val textWidth = watermarkTextPaint.measureText(label)
        val totalWidth = badgeSize + gap + textWidth
        val startX = (w - totalWidth) * 0.5f
        val badgeBottom = h - padBottom
        val badgeTop = badgeBottom - badgeSize
        val badgeRight = startX + badgeSize

        reusableRect.set(startX, badgeTop, badgeRight, badgeBottom)
        watermarkBadgePaint.shader = LinearGradient(
            startX, badgeTop, startX, badgeBottom,
            Color.parseColor("#0E2233"),
            Color.parseColor("#061018"),
            Shader.TileMode.CLAMP
        )
        watermarkBadgePaint.setShadowLayer(8f, 0f, 3f, Color.argb(165, 0, 0, 0))
        canvas.drawRoundRect(reusableRect, cornerRadius, cornerRadius, watermarkBadgePaint)
        watermarkBadgePaint.clearShadowLayer()
        watermarkBadgePaint.shader = null
        canvas.drawRoundRect(reusableRect, cornerRadius, cornerRadius, watermarkBorderPaint)

        val logo = appLogoBitmap
        if (logo != null && !logo.isRecycled) {
            val inset = badgeSize * 0.14f
            reusableRect.set(
                startX + inset,
                badgeTop + inset,
                badgeRight - inset,
                badgeBottom - inset
            )
            canvas.drawBitmap(logo, null, reusableRect, watermarkLogoPaint)
        } else {
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = badgeSize * 0.62f
                typeface = com.antidop.music.font.CustomFontManager.resolveExporterTypeface(weight = 800)
                textAlign = Paint.Align.CENTER
            }
            val fm = fallbackPaint.fontMetrics
            val ty = (badgeTop + badgeBottom) * 0.5f - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText("A", (startX + badgeRight) * 0.5f, ty, fallbackPaint)
        }

        val fm = watermarkTextPaint.fontMetrics
        val textBaselineY = (badgeTop + badgeBottom) * 0.5f - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(label, badgeRight + gap, textBaselineY, watermarkTextPaint)
    }

    private fun renderSubtleSnow(canvas: Canvas, tSec: Float, energy: Float) {
        for (p in ambientParticles) {
            val baseX = p[0]
            val baseY = p[1]
            val radius = p[2]
            val speed = p[3]
            val phase = p[4]

            val y = (baseY + tSec * speed) % height
            val x = (baseX + sin(tSec * 0.7f + phase) * 24f + width) % width
            val alpha = (48 + (energy * 42f).toInt()).coerceIn(28, 105)
            snowPaint.color = Color.argb(alpha, 230, 236, 250)
            canvas.drawCircle(x, y, radius, snowPaint)
        }
    }

    private fun ensureStatementsCached(
        lyrics: List<LyricsEntry>?,
        songTitle: String,
        songArtist: String
    ) {
        val key = (lyrics?.size ?: 0) * 31 +
            (lyrics?.firstOrNull()?.text?.hashCode() ?: 0) * 17 +
            (lyrics?.lastOrNull()?.text?.hashCode() ?: 0) * 7 +
            songTitle.hashCode()
        if (key == cachedLyricsKey && songTitle == cachedSongTitle && cachedStatements.isNotEmpty()) {
            return
        }

        cachedLyricsKey = key
        cachedSongTitle = songTitle

        val validEntries = lyrics
            ?.mapIndexedNotNull { idx, entry ->
                val cleaned = entry.text.trim()
                if (cleaned.isNotEmpty() && !entry.isInstrumental && !entry.isIntervalIndicator) {
                    idx to entry
                } else null
            }
            .orEmpty()

        val statements = ArrayList<FormattedLyricStatement>()

        if (validEntries.isEmpty()) {
            val titleSafe = songTitle.trim().ifEmpty { "untitled" }.take(26)
            val artistSafe = songArtist.trim().ifEmpty { "Antidop Musik" }.take(24)
            statements.add(
                buildStatement(
                    lineNumber = 1,
                    baseIndent = 0,
                    tokenLines = listOf(
                        listOf(
                            CodeToken("const", TokenKind.KEYWORD_RED),
                            CodeToken(" track", TokenKind.OBJECT),
                            CodeToken(" = ", TokenKind.PUNCTUATION),
                            CodeToken("song", TokenKind.ACCENT_BLUE),
                            CodeToken(".", TokenKind.PUNCTUATION),
                            CodeToken("load", TokenKind.METHOD),
                            CodeToken("(", TokenKind.PUNCTUATION),
                            CodeToken("\"$titleSafe\"", TokenKind.STRING),
                            CodeToken(");", TokenKind.PUNCTUATION)
                        )
                    ),
                    rawLyricIndex = -1,
                    startMs = 0L,
                    endMs = 4000L
                )
            )
            statements.add(
                buildStatement(
                    lineNumber = 2,
                    baseIndent = 0,
                    tokenLines = listOf(
                        listOf(
                            CodeToken("track", TokenKind.OBJECT),
                            CodeToken(".", TokenKind.PUNCTUATION),
                            CodeToken("by", TokenKind.ACCENT_BLUE),
                            CodeToken("(", TokenKind.PUNCTUATION),
                            CodeToken("\"$artistSafe\"", TokenKind.STRING),
                            CodeToken(").", TokenKind.PUNCTUATION),
                            CodeToken("play", TokenKind.KEYWORD_RED),
                            CodeToken("();", TokenKind.PUNCTUATION)
                        )
                    ),
                    rawLyricIndex = -1,
                    startMs = 4000L,
                    endMs = 12000L
                )
            )
        } else {
            val firstEntry = validEntries.first().second
            var currentLineNum = 1
            if (firstEntry.time > 1600L) {
                val slug = buildFilenameSlug(songTitle).removeSuffix(".js")
                statements.add(
                    buildStatement(
                        lineNumber = currentLineNum++,
                        baseIndent = 0,
                        tokenLines = listOf(
                            listOf(
                                CodeToken("play", TokenKind.KEYWORD_RED),
                                CodeToken("(", TokenKind.PUNCTUATION),
                                CodeToken("\"$slug\"", TokenKind.STRING),
                                CodeToken(");", TokenKind.PUNCTUATION)
                            )
                        ),
                        rawLyricIndex = -1,
                        startMs = 0L,
                        endMs = firstEntry.time
                    )
                )
            }

            var openBraceDepth = 0
            for (idxInValid in validEntries.indices) {
                val (origIdx, entry) = validEntries[idxInValid]
                val nextStartMs = validEntries.getOrNull(idxInValid + 1)?.second?.time
                    ?: entry.effectiveEndTime(3200L)
                val endMs = max(entry.time + 600L, min(nextStartMs, entry.time + 9000L))
                val isLast = (idxInValid == validEntries.lastIndex)

                val fmt = formatLyricToJsLines(
                    rawText = entry.text,
                    lineOrder = idxInValid,
                    currentlyInsideBlock = openBraceDepth > 0,
                    isLastLine = isLast
                )

                val indent = if (fmt.isDramaticSolo) 0 else openBraceDepth
                statements.add(
                    buildStatement(
                        lineNumber = currentLineNum++,
                        baseIndent = indent,
                        tokenLines = fmt.tokenLines,
                        rawLyricIndex = origIdx,
                        startMs = entry.time,
                        endMs = endMs,
                        isDramaticSolo = fmt.isDramaticSolo
                    )
                )

                if (fmt.opensBlock && openBraceDepth < 1) {
                    openBraceDepth++
                } else if (fmt.closesBlock && openBraceDepth > 0) {
                    openBraceDepth--
                } else if (openBraceDepth > 0 && idxInValid % 3 == 2) {
                    openBraceDepth--
                }
            }
        }

        val flat = ArrayList<Pair<Int, VisualCodeRow>>(statements.size * 2)
        statements.forEachIndexed { sIdx, stmt ->
            stmt.rows.forEach { row ->
                flat.add(sIdx to row)
            }
        }

        cachedStatements = statements
        cachedFlattenedRows = flat
    }

    private data class FormatLinesResult(
        val tokenLines: List<List<CodeToken>>,
        val opensBlock: Boolean,
        val closesBlock: Boolean,
        val isDramaticSolo: Boolean
    )

    /**
     * Converts any song lyric into crisp, readable JS code — preserving EVERY word without
     * ever chopping strings with "...". Longer lines cleanly wrap onto a 2nd indented chain row!
     */
    private fun formatLyricToJsLines(
        rawText: String,
        lineOrder: Int,
        currentlyInsideBlock: Boolean,
        isLastLine: Boolean
    ): FormatLinesResult {
        val rawWords = rawText
            .replace("\n", " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        if (rawWords.isEmpty()) {
            return FormatLinesResult(
                tokenLines = listOf(listOf(CodeToken("// ...", TokenKind.COMMENT))),
                opensBlock = false,
                closesBlock = false,
                isDramaticSolo = false
            )
        }

        val cleanIds = rawWords.map { sanitizeJsId(it) }
        val lowerWords = rawWords.map { it.lowercase().replace(Regex("[^a-z0-9']"), "") }
        val firstLower = lowerWords.first()
        val count = rawWords.size

        var opensBlock = false
        var closesBlock = false
        var dramaticSolo = false

        val rows = ArrayList<List<CodeToken>>(2)

        when {
            count == 1 -> {
                val w0 = rawWords[0].trim('"', ',', '.')
                val isRed = dramaticRedWords.contains(firstLower)
                rows.add(
                    listOf(
                        CodeToken("return", TokenKind.KEYWORD_RED),
                        CodeToken(" ", TokenKind.PUNCTUATION),
                        CodeToken("\"$w0\"", if (isRed) TokenKind.KEYWORD_RED else TokenKind.STRING),
                        CodeToken(";", TokenKind.PUNCTUATION)
                    )
                )
            }

            contrastStarters.contains(firstLower) && count in 3..5 -> {
                dramaticSolo = isLastLine || (count <= 4 && lowerWords.any { dramaticRedWords.contains(it) })
                val line = ArrayList<CodeToken>()
                line.add(CodeToken(cleanIds[0], TokenKind.KEYWORD_RED))
                line.add(CodeToken("(", TokenKind.PUNCTUATION))
                line.add(CodeToken(cleanIds[1], classifyIdentifier(lowerWords[1], isFirst = true)))
                if (count == 3) {
                    line.add(CodeToken(".", TokenKind.PUNCTUATION))
                    line.add(CodeToken(cleanIds[2], classifyMethod(lowerWords[2])))
                    line.add(CodeToken("());", TokenKind.PUNCTUATION))
                } else {
                    line.add(CodeToken(".", TokenKind.PUNCTUATION))
                    val midMethod = combineCamel(cleanIds.subList(2, count - 1))
                    val midRed = lowerWords.subList(2, count - 1).any { dramaticRedWords.contains(it) }
                    line.add(CodeToken(midMethod, if (midRed) TokenKind.KEYWORD_RED else TokenKind.METHOD))
                    line.add(CodeToken("(", TokenKind.PUNCTUATION))
                    val lastWord = rawWords.last().trim('"', ',', '.')
                    val lastRed = dramaticRedWords.contains(lowerWords.last()) || dramaticSolo
                    line.add(CodeToken("\"$lastWord\"", if (lastRed) TokenKind.KEYWORD_RED else TokenKind.STRING))
                    line.add(CodeToken("));", TokenKind.PUNCTUATION))
                }
                rows.add(line)
                if (currentlyInsideBlock) closesBlock = true
            }

            conditionalStarters.contains(firstLower) && count in 4..7 -> {
                val line = ArrayList<CodeToken>()
                line.add(CodeToken(cleanIds[0], TokenKind.KEYWORD_RED))
                line.add(CodeToken(" (", TokenKind.PUNCTUATION))
                val splitIdx = (count / 2).coerceAtLeast(2)
                line.add(CodeToken(cleanIds[1], classifyIdentifier(lowerWords[1], isFirst = true)))
                if (splitIdx > 2) {
                    line.add(CodeToken(".", TokenKind.PUNCTUATION))
                    line.add(CodeToken(combineCamel(cleanIds.subList(2, splitIdx)), TokenKind.ACCENT_BLUE))
                }
                line.add(CodeToken(".", TokenKind.PUNCTUATION))
                line.add(CodeToken(cleanIds[splitIdx], classifyMethod(lowerWords[splitIdx])))
                line.add(CodeToken("(", TokenKind.PUNCTUATION))
                val restIds = cleanIds.subList((splitIdx + 1).coerceAtMost(count), count)
                if (restIds.isNotEmpty()) {
                    line.add(CodeToken(restIds.first(), TokenKind.OBJECT))
                    if (restIds.size > 1) {
                        line.add(CodeToken(".", TokenKind.PUNCTUATION))
                        line.add(CodeToken(combineCamel(restIds.drop(1)), TokenKind.METHOD))
                    }
                }
                line.add(CodeToken(")) {", TokenKind.PUNCTUATION))
                rows.add(line)
                opensBlock = true
            }

            count == 2 -> {
                val w1 = rawWords[1].trim('"', ',', '.')
                val w1Kind = if (dramaticRedWords.contains(lowerWords[1])) TokenKind.KEYWORD_RED else TokenKind.STRING
                rows.add(
                    listOf(
                        CodeToken(cleanIds[0], classifyIdentifier(lowerWords[0], isFirst = true)),
                        CodeToken("(", TokenKind.PUNCTUATION),
                        CodeToken("\"$w1\"", w1Kind),
                        CodeToken(");", TokenKind.PUNCTUATION)
                    )
                )
            }

            count in 3..4 -> {
                val line = ArrayList<CodeToken>()
                line.add(CodeToken(cleanIds[0], classifyIdentifier(lowerWords[0], isFirst = true)))
                line.add(CodeToken(".", TokenKind.PUNCTUATION))
                if (count == 3) {
                    line.add(CodeToken(cleanIds[1], classifyMethod(lowerWords[1])))
                } else if (accentBlueWords.contains(lowerWords[1]) || primaryWhiteWords.contains(lowerWords[1])) {
                    line.add(CodeToken(cleanIds[1], TokenKind.ACCENT_BLUE))
                    line.add(CodeToken(".", TokenKind.PUNCTUATION))
                    line.add(CodeToken(cleanIds[2], classifyMethod(lowerWords[2])))
                } else {
                    val camel = combineCamel(listOf(cleanIds[1], cleanIds[2]))
                    val kind = if (dramaticRedWords.contains(lowerWords[1]) || dramaticRedWords.contains(lowerWords[2])) {
                        TokenKind.KEYWORD_RED
                    } else TokenKind.METHOD
                    line.add(CodeToken(camel, kind))
                }
                line.add(CodeToken("(", TokenKind.PUNCTUATION))
                val lastWord = rawWords.last().trim('"', ',', '.')
                val lastKind = if (dramaticRedWords.contains(lowerWords.last())) TokenKind.KEYWORD_RED else TokenKind.STRING
                line.add(CodeToken("\"$lastWord\"", lastKind))
                line.add(CodeToken(");", TokenKind.PUNCTUATION))
                rows.add(line)
            }

            count in 5..6 -> {
                // Single crisp chain if short enough (<= 30 chars), else wrap cleanly at the 2nd dot!
                val headTokens = listOf(
                    CodeToken(cleanIds[0], classifyIdentifier(lowerWords[0], isFirst = true)),
                    CodeToken(".", TokenKind.PUNCTUATION),
                    CodeToken(cleanIds[1], classifyMethod(lowerWords[1])),
                    CodeToken("(", TokenKind.PUNCTUATION),
                    CodeToken(cleanIds[2], classifyIdentifier(lowerWords[2], isFirst = false)),
                    CodeToken(")", TokenKind.PUNCTUATION)
                )
                val chainMethod = combineCamel(cleanIds.subList(3, count - 1))
                val chainRed = lowerWords.subList(3, count - 1).any { dramaticRedWords.contains(it) }
                val tailWord = rawWords.last().trim('"', ',', '.')
                val tailKind = if (dramaticRedWords.contains(lowerWords.last())) TokenKind.KEYWORD_RED else TokenKind.STRING
                val closeSuffix = if (currentlyInsideBlock && lineOrder % 2 == 1) "); }" else ");"
                if (currentlyInsideBlock && lineOrder % 2 == 1) closesBlock = true

                val tailTokens = listOf(
                    CodeToken(".", TokenKind.PUNCTUATION),
                    CodeToken(
                        chainMethod,
                        if (chainRed) TokenKind.KEYWORD_RED else if (lineOrder % 2 == 0) TokenKind.ACCENT_BLUE else TokenKind.METHOD
                    ),
                    CodeToken("(", TokenKind.PUNCTUATION),
                    CodeToken("\"$tailWord\"", tailKind),
                    CodeToken(closeSuffix, TokenKind.PUNCTUATION)
                )

                val combinedLen = headTokens.sumOf { it.text.length } + tailTokens.sumOf { it.text.length }
                if (combinedLen <= 31) {
                    rows.add(headTokens + tailTokens)
                } else {
                    rows.add(headTokens)
                    rows.add(tailTokens)
                }
            }

            // 7+ words: ALWAYS format cleanly into 2 authentic chained JS rows (zero truncation!)
            else -> {
                val split = (count / 2).coerceIn(3, count - 2)
                val row1 = buildRow1Chain(cleanIds.subList(0, split), lowerWords.subList(0, split))
                val row2 = buildRow2Chain(
                    rawWords.subList(split, count),
                    cleanIds.subList(split, count),
                    lowerWords.subList(split, count),
                    lineOrder = lineOrder
                )
                rows.add(row1)
                rows.add(row2)
            }
        }

        return FormatLinesResult(
            tokenLines = rows,
            opensBlock = opensBlock,
            closesBlock = closesBlock,
            isDramaticSolo = dramaticSolo
        )
    }

    private fun buildRow1Chain(ids: List<String>, lowers: List<String>): List<CodeToken> {
        val list = ArrayList<CodeToken>()
        list.add(CodeToken(ids[0], classifyIdentifier(lowers[0], isFirst = true)))
        list.add(CodeToken(".", TokenKind.PUNCTUATION))
        if (ids.size <= 2) {
            list.add(CodeToken(ids.getOrElse(1) { "feel" }, classifyMethod(lowers.getOrElse(1) { "" })))
            list.add(CodeToken("()", TokenKind.PUNCTUATION))
        } else {
            val midEnd = (ids.size - 1).coerceAtLeast(2)
            val methodPart = combineCamel(ids.subList(1, midEnd))
            val isRed = lowers.subList(1, midEnd).any { dramaticRedWords.contains(it) }
            list.add(CodeToken(methodPart, if (isRed) TokenKind.KEYWORD_RED else TokenKind.METHOD))
            list.add(CodeToken("(", TokenKind.PUNCTUATION))
            val argPart = ids.last()
            list.add(CodeToken(argPart, classifyIdentifier(lowers.last(), isFirst = false)))
            list.add(CodeToken(")", TokenKind.PUNCTUATION))
        }
        return list
    }

    private fun buildRow2Chain(
        raws: List<String>,
        ids: List<String>,
        lowers: List<String>,
        lineOrder: Int
    ): List<CodeToken> {
        val list = ArrayList<CodeToken>()
        list.add(CodeToken(".", TokenKind.PUNCTUATION))
        if (ids.size == 1) {
            list.add(CodeToken(ids[0], classifyMethod(lowers[0])))
            list.add(CodeToken("();", TokenKind.PUNCTUATION))
        } else if (ids.size == 2) {
            list.add(CodeToken(ids[0], classifyMethod(lowers[0])))
            list.add(CodeToken("(", TokenKind.PUNCTUATION))
            val wLast = raws[1].trim('"', ',', '.')
            val kind = if (dramaticRedWords.contains(lowers[1])) TokenKind.KEYWORD_RED else TokenKind.STRING
            list.add(CodeToken("\"$wLast\"", kind))
            list.add(CodeToken(");", TokenKind.PUNCTUATION))
        } else {
            // Put leading 1-2 words as the chained method name, and remaining 1-2 words cleanly in quotes
            val quoteCount = if (raws.size >= 4) 2 else 1
            val methodSliceEnd = (ids.size - quoteCount).coerceAtLeast(1)
            val methodName = combineCamel(ids.subList(0, methodSliceEnd))
            val methodRed = lowers.subList(0, methodSliceEnd).any { dramaticRedWords.contains(it) }
            list.add(
                CodeToken(
                    methodName,
                    if (methodRed) TokenKind.KEYWORD_RED else if (lineOrder % 2 == 0) TokenKind.ACCENT_BLUE else TokenKind.METHOD
                )
            )
            list.add(CodeToken("(", TokenKind.PUNCTUATION))
            val quotedPhrase = raws.subList(methodSliceEnd, raws.size).joinToString(" ").trim('"', ',', '.')
            val phraseRed = lowers.subList(methodSliceEnd, lowers.size).any { dramaticRedWords.contains(it) }
            list.add(CodeToken("\"$quotedPhrase\"", if (phraseRed) TokenKind.KEYWORD_RED else TokenKind.STRING))
            list.add(CodeToken(");", TokenKind.PUNCTUATION))
        }
        return list
    }

    private fun buildStatement(
        lineNumber: Int,
        baseIndent: Int,
        tokenLines: List<List<CodeToken>>,
        rawLyricIndex: Int,
        startMs: Long,
        endMs: Long,
        isDramaticSolo: Boolean = false
    ): FormattedLyricStatement {
        val visualRows = ArrayList<VisualCodeRow>(tokenLines.size)
        var runningChars = 0
        tokenLines.forEachIndexed { idx, tokens ->
            val text = buildString { tokens.forEach { append(it.text) } }
            val start = runningChars
            runningChars += text.length
            visualRows.add(
                VisualCodeRow(
                    lineNumber = if (idx == 0) lineNumber else null,
                    indentSpaces = baseIndent + if (idx == 0) 0 else 1,
                    tokens = tokens,
                    fullText = text,
                    charStartInLyric = start,
                    charEndInLyric = runningChars
                )
            )
        }

        return FormattedLyricStatement(
            rows = visualRows,
            totalChars = runningChars,
            rawLyricIndex = rawLyricIndex,
            startMs = startMs,
            endMs = endMs,
            isDramaticSolo = isDramaticSolo
        )
    }

    private fun classifyIdentifier(lower: String, isFirst: Boolean): TokenKind = when {
        dramaticRedWords.contains(lower) -> TokenKind.KEYWORD_RED
        primaryWhiteWords.contains(lower) -> TokenKind.OBJECT
        accentBlueWords.contains(lower) -> TokenKind.ACCENT_BLUE
        isFirst -> TokenKind.OBJECT
        else -> TokenKind.ACCENT_BLUE
    }

    private fun classifyMethod(lower: String): TokenKind = when {
        dramaticRedWords.contains(lower) -> TokenKind.KEYWORD_RED
        accentBlueWords.contains(lower) -> TokenKind.ACCENT_BLUE
        else -> TokenKind.METHOD
    }

    private fun sanitizeJsId(word: String): String {
        val cleaned = word.replace(Regex("[^a-zA-Z0-9_]"), "")
        if (cleaned.isEmpty()) return "it"
        val lower = cleaned.lowercase()
        return if (lower.first().isDigit()) "_$lower" else lower
    }

    private fun combineCamel(parts: List<String>): String {
        if (parts.isEmpty()) return "do"
        return buildString {
            parts.forEachIndexed { idx, part ->
                if (part.isEmpty()) return@forEachIndexed
                if (idx == 0) {
                    append(part.lowercase())
                } else {
                    append(part.first().uppercaseChar())
                    if (part.length > 1) append(part.substring(1).lowercase())
                }
            }
        }
    }

    private fun buildFilenameSlug(songTitle: String): String {
        val clean = songTitle
            .lowercase()
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), "")
            .trim()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(22)
            .ifEmpty { "lyrics" }
        return "$clean.js"
    }

    private fun colorForToken(kind: TokenKind): Int = when (kind) {
        TokenKind.OBJECT -> colorWhite
        TokenKind.METHOD -> colorAmber
        TokenKind.STRING -> colorAmber
        TokenKind.KEYWORD_RED -> colorRed
        TokenKind.ACCENT_BLUE -> colorBlue
        TokenKind.PUNCTUATION -> colorPunct
        TokenKind.COMMENT -> colorComment
    }

    private fun computeDeltaSeconds(currentTimeMs: Long): Float {
        val prev = lastFrameTimeMs
        lastFrameTimeMs = currentTimeMs
        if (prev == Long.MIN_VALUE) return 0f
        return (currentTimeMs - prev) / 1000f
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)
}
