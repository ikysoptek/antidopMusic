/**
 * Antidop Musik Project (C) 2026
 *
 * Border balon chat Dengar Bersama: katalog gaya balon (mayoritas gratis,
 * sebagian level/streak, dua khusus developer paling mewah) + picker
 * "Pilih gaya balon" (pratinjau hidup di atas, grid 3 kolom di bawah).
 * Ornamen + animasi selalu di LUAR/di tepi balon; isi balon bersih supaya
 * teks tetap terbaca. Animasi dibaca di fase draw saja (drawBehind +
 * infiniteTransition) sehingga tidak memicu recomposition saat scroll.
 */

package com.antidop.music.dengarbersama

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ChatOrnament {
    SPARKLE, STAR, HEART, FLOWER, LEAF, FLAME, BOLT, SNOW, MOON, GEM,
    MUSIC, WAVE, ORBIT, CROWN, WING, BUBBLE, DIAMOND, SUN,
}

class ChatBubbleStyle(
    val id: String,
    val name: String,
    val colors: List<Color>,
    val accent: Color,
    val ornament: ChatOrnament,
    val minLevel: Int = 0,
    val minStreak: Int = 0,
    val developerOnly: Boolean = false,
) {
    val isFree: Boolean get() = minLevel == 0 && minStreak == 0 && !developerOnly

    fun isUnlocked(level: Int, streakDays: Int, isDeveloper: Boolean): Boolean = when {
        developerOnly -> isDeveloper
        minLevel > 0 -> isDeveloper || level >= minLevel
        minStreak > 0 -> isDeveloper || streakDays >= minStreak
        else -> true
    }

    fun requirementLabel(): String = when {
        developerOnly -> "Developer"
        minLevel > 0 -> "Lv $minLevel"
        minStreak > 0 -> "Streak $minStreak hari"
        else -> "Gratis"
    }
}

object ChatBubbleStyles {
    const val NONE_ID = "polos"

    private fun free(
        id: String, name: String, c1: Long, c2: Long, accent: Long, ornament: ChatOrnament,
    ) = ChatBubbleStyle(id, name, listOf(Color(c1), Color(c2)), Color(accent), ornament)

    private fun level(
        id: String, name: String, c1: Long, c2: Long, accent: Long,
        ornament: ChatOrnament, minLevel: Int,
    ) = ChatBubbleStyle(id, name, listOf(Color(c1), Color(c2)), Color(accent), ornament, minLevel = minLevel)

    private fun streak(
        id: String, name: String, c1: Long, c2: Long, accent: Long,
        ornament: ChatOrnament, minStreak: Int,
    ) = ChatBubbleStyle(id, name, listOf(Color(c1), Color(c2)), Color(accent), ornament, minStreak = minStreak)

    private fun dev(
        id: String, name: String, colors: List<Long>, accent: Long, ornament: ChatOrnament,
    ) = ChatBubbleStyle(
        id, name, colors.map { Color(it) }, Color(accent), ornament, developerOnly = true,
    )

    val all: List<ChatBubbleStyle> = listOf(
        // --- Gratis (18) ---
        free("sakura", "Sakura", 0xFF5B2333, 0xFF8E3A56, 0xFFFFB7CE, ChatOrnament.FLOWER),
        free("langit", "Langit Biru", 0xFF173A5E, 0xFF1F6F9F, 0xFF9ADCF5, ChatOrnament.BUBBLE),
        free("mint", "Mint Segar", 0xFF11463B, 0xFF1B7A63, 0xFF8FF2D2, ChatOrnament.LEAF),
        free("anggur", "Anggur", 0xFF3B2159, 0xFF6B3FA0, 0xFFD3A6FF, ChatOrnament.SPARKLE),
        free("senja", "Senja", 0xFF5E2A17, 0xFFB3541E, 0xFFFFC38A, ChatOrnament.SUN),
        free("mawar", "Mawar", 0xFF571E2C, 0xFF9C2B45, 0xFFFF9EBB, ChatOrnament.HEART),
        free("ombak", "Ombak Laut", 0xFF0F3D4C, 0xFF17708C, 0xFF8FE8F2, ChatOrnament.WAVE),
        free("hutan", "Sulur Hutan", 0xFF1E4023, 0xFF35713F, 0xFFA8E063, ChatOrnament.LEAF),
        free("permen", "Permen Karet", 0xFF5E2450, 0xFFA63D8F, 0xFFFFB3E6, ChatOrnament.HEART),
        free("kopi", "Kopi Susu", 0xFF3E2A1E, 0xFF7A5230, 0xFFE8C39A, ChatOrnament.SPARKLE),
        free("es", "Es Kristal", 0xFF274B63, 0xFF4A90B8, 0xFFD6F4FF, ChatOrnament.SNOW),
        free("melodi", "Melodi", 0xFF2A2150, 0xFF4C3D99, 0xFFBDB2FF, ChatOrnament.MUSIC),
        free("bintang_kecil", "Bintang Kecil", 0xFF232946, 0xFF3E4A7A, 0xFFFFE29A, ChatOrnament.STAR),
        free("bulan", "Bulan Sabit", 0xFF1F2A44, 0xFF35497A, 0xFFF5E6B8, ChatOrnament.MOON),
        free("persik", "Persik", 0xFF63352B, 0xFFB06A4A, 0xFFFFD3B3, ChatOrnament.FLOWER),
        free("zamrud", "Zamrud", 0xFF0E3B2E, 0xFF17785C, 0xFF7BF1C0, ChatOrnament.GEM),
        free("lavender", "Lavender", 0xFF3A2E5C, 0xFF6E5AA8, 0xFFD9CCFF, ChatOrnament.FLOWER),
        free("arang", "Arang Neon", 0xFF22252B, 0xFF333A45, 0xFF6EE7FF, ChatOrnament.DIAMOND),
        // --- Level (6): animasi gerak jelas di luar balon ---
        level("petir", "Petir", 0xFF2B2A12, 0xFF6B6216, 0xFFFFE94D, ChatOrnament.BOLT, 2),
        level("api", "Api Membara", 0xFF4A1408, 0xFF9C2B0E, 0xFFFF9A3D, ChatOrnament.FLAME, 3),
        level("galaksi", "Galaksi", 0xFF1B1140, 0xFF3D2A8F, 0xFFB79CFF, ChatOrnament.ORBIT, 4),
        level("emas", "Emas Klasik", 0xFF4A3510, 0xFF8F6B1E, 0xFFFFD97A, ChatOrnament.CROWN, 5),
        level("prisma", "Prisma", 0xFF123A4A, 0xFF5B2A86, 0xFF8FF7FF, ChatOrnament.GEM, 7),
        level("overdrive", "Overdrive", 0xFF3D0A12, 0xFF8F1226, 0xFFFF5A6E, ChatOrnament.WING, 10),
        // --- Streak (4): animasi gerak jelas di luar balon ---
        streak("obor", "Obor Streak", 0xFF471D07, 0xFFA34A12, 0xFFFFB35C, ChatOrnament.FLAME, 3),
        streak("rasi", "Rasi Bintang", 0xFF141E3D, 0xFF2C3E73, 0xFFCFE0FF, ChatOrnament.STAR, 7),
        streak("aura", "Aura Anime", 0xFF3A1440, 0xFF7A2A8F, 0xFFF0A6FF, ChatOrnament.SPARKLE, 14),
        streak("divine", "Divine", 0xFF3D3410, 0xFF8F7A2A, 0xFFFFF0B3, ChatOrnament.WING, 30),
        // --- Developer (2): paling mewah ---
        dev(
            "apocalypse", "Apocalypse",
            listOf(0xFF2A0505, 0xFF6E0E14, 0xFFB3541E), 0xFFFFB35C, ChatOrnament.WING,
        ),
        dev(
            "badai_naga", "Badai Naga",
            listOf(0xFF0A1E33, 0xFF123F6E, 0xFF1E7A8F), 0xFF8FE8FF, ChatOrnament.BOLT,
        ),
    )

    fun byId(id: String?): ChatBubbleStyle? =
        if (id.isNullOrBlank() || id == NONE_ID) null else all.firstOrNull { it.id == id }
}

// ---------------------------------------------------------------------------
// Renderer balon + ornamen luar
// ---------------------------------------------------------------------------

@Composable
internal fun ChatBubbleSurface(
    style: ChatBubbleStyle?,
    isOwn: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = 20.dp, topEnd = 20.dp,
        bottomStart = if (isOwn) 20.dp else 6.dp,
        bottomEnd = if (isOwn) 6.dp else 20.dp,
    )
    if (style == null) {
        GlassSurface(shape = shape, strong = isOwn, modifier = modifier, onClick = onClick) {
            content()
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "chatBorder")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "chatBorderPhase",
    )
    val animated = !style.isFree
    Box(modifier.padding(horizontal = 11.dp, vertical = 9.dp)) {
        Box(
            Modifier
                .clip(shape)
                .background(Brush.linearGradient(style.colors))
                .border(
                    1.2.dp,
                    Brush.linearGradient(
                        listOf(style.accent.copy(alpha = 0.95f), style.accent.copy(alpha = 0.35f)),
                    ),
                    shape,
                )
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        ) {
            content()
        }
        Canvas(Modifier.matchParentSize().graphicsLayer { clip = false }) {
            // matchParentSize menempel ke balon; ornamen digambar meluap
            // keluar tepi balon (padding luar memberi ruangnya).
            drawChatOrnaments(style, phase, animated)
        }
    }
}

/** Titik pada keliling persegi membulat (parameter 0..1 searah jarum jam). */
private fun perimeterPoint(w: Float, h: Float, t: Float): Offset {
    val per = 2f * (w + h)
    var d = ((t % 1f) + 1f) % 1f * per
    if (d < w) return Offset(d, 0f)
    d -= w
    if (d < h) return Offset(w, d)
    d -= h
    if (d < w) return Offset(w - d, h)
    d -= w
    return Offset(0f, h - d)
}

private fun DrawScope.drawChatOrnaments(style: ChatBubbleStyle, phase: Float, animated: Boolean) {
    val w = size.width
    val h = size.height
    val accent = style.accent
    val radius = 20.dp.toPx()

    if (style.developerOnly) {
        // Glow berdenyut mengelilingi balon.
        val pulse = 0.5f + 0.5f * sin(phase * 2f * PI.toFloat() * 2f)
        for (i in 3 downTo 1) {
            drawRoundRect(
                color = accent.copy(alpha = 0.05f + 0.05f * pulse),
                topLeft = Offset(-i * 3.5f, -i * 3.5f),
                size = Size(w + i * 7f, h + i * 7f),
                cornerRadius = CornerRadius(radius + i * 3.5f),
                style = Stroke(width = 3.5f),
            )
        }
        // Sayap di kedua sisi balon.
        drawWing(Offset(2f, h * 0.42f), -1f, accent, phase)
        drawWing(Offset(w - 2f, h * 0.42f), 1f, accent, phase)
        // Mahkota di tengah atas.
        drawOrnament(ChatOrnament.CROWN, Offset(w / 2f, -2f), 11.dp.toPx(), accent, 1f, phase)
    }

    if (animated) {
        // Garis energi mengalir mengelilingi perimeter.
        val dash = PathEffect.dashPathEffect(
            floatArrayOf(14f, 10f),
            phase = -phase * 240f,
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.85f),
            topLeft = Offset(-3f, -3f),
            size = Size(w + 6f, h + 6f),
            cornerRadius = CornerRadius(radius + 3f),
            style = Stroke(width = 2.2f, pathEffect = dash),
        )
        // Ornamen berjalan mengelilingi balon.
        val count = if (style.developerOnly) 10 else 7
        for (i in 0 until count) {
            val t = phase + i.toFloat() / count
            val p = perimeterPoint(w, h, t)
            val twinkle = 0.55f + 0.45f * sin((phase * 6f + i * 1.7f) * PI.toFloat())
            drawOrnament(
                style.ornament, p,
                (if (style.developerOnly) 8.5f else 7.5f).dp.toPx() * twinkle.coerceIn(0.6f, 1.15f),
                accent, twinkle.coerceIn(0.35f, 1f), phase + i * 0.13f,
            )
        }
        // Partikel melayang di luar balon.
        val particles = if (style.developerOnly) 16 else 9
        for (i in 0 until particles) {
            val seed = i * 0.618f
            val px = ((seed * 7.31f) % 1f) * w
            val rise = ((phase * (0.7f + seed % 0.5f) + seed) % 1f)
            val py = h + 6f - rise * (h + 16f)
            val side = if (i % 2 == 0) -7f else w + 7f
            val x = if (i % 3 == 0) px else side + sin((phase * 4f + i) * PI.toFloat()) * 3f
            drawCircle(
                color = accent.copy(alpha = (1f - rise) * 0.8f),
                radius = 1.6f + (i % 3),
                center = Offset(x, py),
            )
        }
    } else {
        // Gratis: ornamen sudut statis + kilau ringan bergeser.
        val corners = listOf(
            Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h),
            Offset(w / 2f, 0f), Offset(w / 2f, h),
        )
        corners.forEachIndexed { index, p ->
            val twinkle = 0.7f + 0.3f * sin((phase * 3f + index * 1.3f) * PI.toFloat())
            drawOrnament(
                style.ornament, p, 7.dp.toPx() * twinkle, accent,
                twinkle.coerceIn(0.45f, 1f), phase,
            )
        }
    }
}

private fun DrawScope.drawWing(anchor: Offset, dir: Float, color: Color, phase: Float) {
    val flap = sin(phase * 2f * PI.toFloat() * 2f) * 4f
    for (feather in 0..3) {
        val len = (30f - feather * 5f).dp.toPx() / 3f
        val y = anchor.y + feather * 7f + flap * (feather * 0.4f)
        val path = Path().apply {
            moveTo(anchor.x, y)
            quadraticBezierTo(
                anchor.x + dir * len * 0.6f, y - 10f - feather * 2f,
                anchor.x + dir * len, y + 3f,
            )
            quadraticBezierTo(
                anchor.x + dir * len * 0.55f, y + 6f,
                anchor.x, y + 7f,
            )
            close()
        }
        drawPath(path, color.copy(alpha = 0.85f - feather * 0.14f))
    }
}

private fun DrawScope.drawOrnament(
    kind: ChatOrnament,
    center: Offset,
    r: Float,
    color: Color,
    alpha: Float,
    phase: Float,
) {
    val c = color.copy(alpha = alpha)
    when (kind) {
        ChatOrnament.SPARKLE, ChatOrnament.STAR -> {
            val path = Path()
            val points = if (kind == ChatOrnament.SPARKLE) 4 else 5
            val inner = if (kind == ChatOrnament.SPARKLE) 0.28f else 0.48f
            for (i in 0 until points * 2) {
                val ang = -PI / 2 + i * PI / points + phase * 0.6f
                val rad = if (i % 2 == 0) r else r * inner
                val x = center.x + (cos(ang) * rad).toFloat()
                val y = center.y + (sin(ang) * rad).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, c)
        }
        ChatOrnament.HEART -> {
            drawCircle(c, r * 0.52f, Offset(center.x - r * 0.42f, center.y - r * 0.25f))
            drawCircle(c, r * 0.52f, Offset(center.x + r * 0.42f, center.y - r * 0.25f))
            val path = Path().apply {
                moveTo(center.x - r * 0.92f, center.y - r * 0.05f)
                lineTo(center.x + r * 0.92f, center.y - r * 0.05f)
                lineTo(center.x, center.y + r)
                close()
            }
            drawPath(path, c)
        }
        ChatOrnament.FLOWER -> {
            for (i in 0 until 5) {
                val ang = i * 2 * PI / 5 + phase * 0.8f
                drawCircle(
                    c.copy(alpha = alpha * 0.85f), r * 0.52f,
                    Offset(
                        center.x + (cos(ang) * r * 0.62).toFloat(),
                        center.y + (sin(ang) * r * 0.62).toFloat(),
                    ),
                )
            }
            drawCircle(Color.White.copy(alpha = alpha), r * 0.34f, center)
        }
        ChatOrnament.LEAF -> {
            rotate(degrees = -35f + phase * 40f, pivot = center) {
                val path = Path().apply {
                    moveTo(center.x, center.y - r)
                    quadraticBezierTo(center.x + r, center.y - r * 0.2f, center.x, center.y + r)
                    quadraticBezierTo(center.x - r, center.y - r * 0.2f, center.x, center.y - r)
                    close()
                }
                drawPath(path, c)
            }
        }
        ChatOrnament.FLAME -> {
            val flick = 1f + 0.16f * sin(phase * 10f * PI.toFloat())
            val path = Path().apply {
                moveTo(center.x, center.y - r * 1.15f * flick)
                quadraticBezierTo(center.x + r * 0.85f, center.y - r * 0.1f, center.x + r * 0.55f, center.y + r * 0.55f)
                quadraticBezierTo(center.x + r * 0.25f, center.y + r, center.x, center.y + r)
                quadraticBezierTo(center.x - r * 0.25f, center.y + r, center.x - r * 0.55f, center.y + r * 0.55f)
                quadraticBezierTo(center.x - r * 0.85f, center.y - r * 0.1f, center.x, center.y - r * 1.15f * flick)
                close()
            }
            drawPath(path, c)
            drawCircle(Color.White.copy(alpha = alpha * 0.75f), r * 0.3f, Offset(center.x, center.y + r * 0.45f))
        }
        ChatOrnament.BOLT -> {
            val path = Path().apply {
                moveTo(center.x + r * 0.25f, center.y - r * 1.15f)
                lineTo(center.x - r * 0.55f, center.y + r * 0.15f)
                lineTo(center.x - r * 0.02f, center.y + r * 0.15f)
                lineTo(center.x - r * 0.25f, center.y + r * 1.15f)
                lineTo(center.x + r * 0.55f, center.y - r * 0.15f)
                lineTo(center.x + r * 0.02f, center.y - r * 0.15f)
                close()
            }
            drawPath(path, c)
        }
        ChatOrnament.SNOW -> {
            for (i in 0 until 3) {
                val ang = i * PI / 3 + phase * 0.5f
                val dx = (cos(ang) * r).toFloat()
                val dy = (sin(ang) * r).toFloat()
                drawLine(c, Offset(center.x - dx, center.y - dy), Offset(center.x + dx, center.y + dy), strokeWidth = 2f)
            }
            drawCircle(c, r * 0.22f, center)
        }
        ChatOrnament.MOON -> {
            drawCircle(c, r * 0.85f, center)
            drawCircle(
                Color(0xFF101218).copy(alpha = alpha), r * 0.72f,
                Offset(center.x + r * 0.42f, center.y - r * 0.28f),
            )
        }
        ChatOrnament.GEM, ChatOrnament.DIAMOND -> {
            val path = Path().apply {
                moveTo(center.x, center.y - r)
                lineTo(center.x + r * 0.8f, center.y - r * 0.15f)
                lineTo(center.x, center.y + r)
                lineTo(center.x - r * 0.8f, center.y - r * 0.15f)
                close()
            }
            drawPath(path, c)
            drawLine(
                Color.White.copy(alpha = alpha * 0.8f),
                Offset(center.x - r * 0.8f, center.y - r * 0.15f),
                Offset(center.x + r * 0.8f, center.y - r * 0.15f),
                strokeWidth = 1.6f,
            )
        }
        ChatOrnament.MUSIC -> {
            drawCircle(c, r * 0.42f, Offset(center.x - r * 0.3f, center.y + r * 0.55f))
            drawLine(
                c,
                Offset(center.x + r * 0.1f, center.y + r * 0.55f),
                Offset(center.x + r * 0.1f, center.y - r * 0.9f),
                strokeWidth = 2.6f,
            )
            val flag = Path().apply {
                moveTo(center.x + r * 0.1f, center.y - r * 0.9f)
                quadraticBezierTo(center.x + r * 0.85f, center.y - r * 0.65f, center.x + r * 0.7f, center.y - r * 0.05f)
                quadraticBezierTo(center.x + r * 0.45f, center.y - r * 0.45f, center.x + r * 0.1f, center.y - r * 0.35f)
                close()
            }
            drawPath(flag, c)
        }
        ChatOrnament.WAVE -> {
            val path = Path()
            for (i in 0..16) {
                val x = center.x - r + i * (2f * r / 16f)
                val y = center.y + sin(i / 16f * 2f * PI.toFloat() + phase * 6f) * r * 0.45f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, c, style = Stroke(width = 2.6f))
        }
        ChatOrnament.ORBIT -> {
            drawCircle(c, r * 0.4f, center)
            rotate(degrees = -24f, pivot = center) {
                drawOval(
                    color = c,
                    topLeft = Offset(center.x - r * 1.25f, center.y - r * 0.45f),
                    size = Size(r * 2.5f, r * 0.9f),
                    style = Stroke(width = 1.8f),
                )
            }
            val ang = phase * 2f * PI
            drawCircle(
                Color.White.copy(alpha = alpha), r * 0.24f,
                Offset(
                    center.x + (cos(ang) * r * 1.15).toFloat(),
                    center.y + (sin(ang) * r * 0.42).toFloat(),
                ),
            )
        }
        ChatOrnament.CROWN -> {
            val path = Path().apply {
                moveTo(center.x - r, center.y + r * 0.65f)
                lineTo(center.x - r * 0.85f, center.y - r * 0.55f)
                lineTo(center.x - r * 0.3f, center.y + r * 0.05f)
                lineTo(center.x, center.y - r * 0.85f)
                lineTo(center.x + r * 0.3f, center.y + r * 0.05f)
                lineTo(center.x + r * 0.85f, center.y - r * 0.55f)
                lineTo(center.x + r, center.y + r * 0.65f)
                close()
            }
            drawPath(path, c)
        }
        ChatOrnament.WING -> drawWing(center, 1f, color, phase)
        ChatOrnament.BUBBLE -> {
            drawCircle(c.copy(alpha = alpha * 0.35f), r * 0.8f, center)
            drawCircle(c, r * 0.8f, center, style = Stroke(width = 1.8f))
            drawCircle(
                Color.White.copy(alpha = alpha * 0.85f), r * 0.22f,
                Offset(center.x - r * 0.3f, center.y - r * 0.32f),
            )
        }
        ChatOrnament.SUN -> {
            drawCircle(c, r * 0.55f, center)
            for (i in 0 until 8) {
                val ang = i * PI / 4 + phase * 0.7f
                drawLine(
                    c,
                    Offset(center.x + (cos(ang) * r * 0.72).toFloat(), center.y + (sin(ang) * r * 0.72).toFloat()),
                    Offset(center.x + (cos(ang) * r * 1.1).toFloat(), center.y + (sin(ang) * r * 1.1).toFloat()),
                    strokeWidth = 2.2f,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Picker "Pilih gaya balon": Batal | judul | Simpan, pratinjau hidup di
// atas, grid 3 kolom mini-balon + nama + syarat di bawah.
// ---------------------------------------------------------------------------

@Composable
internal fun ChatBubbleStylePicker(
    currentId: String,
    level: Int,
    streakDays: Int,
    isDeveloper: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var selectedId by remember(currentId) { mutableStateOf(currentId) }
    val selected = ChatBubbleStyles.byId(selectedId)
    val selectedUnlocked = selected?.isUnlocked(level, streakDays, isDeveloper) ?: true

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0D0F13))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Batal", color = DbMuted, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "Pilih gaya balon",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { if (selectedUnlocked) onSave(selectedId) },
                    enabled = selectedUnlocked,
                ) {
                    Text(
                        "Simpan",
                        color = if (selectedUnlocked) Color.White else DbMuted,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            // Pratinjau percakapan: balon lawan polos kiri, balon sendiri
            // kanan memakai gaya terpilih + animasinya jalan.
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        GlassSurface(shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)) {
                            Text(
                                "Halo! Lagi dengar lagu apa?",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        ChatBubbleSurface(style = selected, isOwn = true) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    "Lagi galau bareng, masuk ruangku yuk!",
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    lineHeight = 19.sp,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            selected == null -> "Polos — tanpa gaya balon"
                            selectedUnlocked ->
                                "${selected.name} · ${selected.requirementLabel()}" +
                                    if (selectedId == currentId) " · Terpasang" else ""
                            else -> "${selected.name} terkunci — syarat: ${selected.requirementLabel()}"
                        },
                        color = DbMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = ChatBubbleStyles.NONE_ID) {
                    ChatStyleGridItem(
                        name = "Polos",
                        requirement = "Gratis",
                        style = null,
                        selected = selectedId == ChatBubbleStyles.NONE_ID,
                        locked = false,
                        onClick = { selectedId = ChatBubbleStyles.NONE_ID },
                    )
                }
                items(ChatBubbleStyles.all, key = { it.id }) { style ->
                    val unlocked = style.isUnlocked(level, streakDays, isDeveloper)
                    ChatStyleGridItem(
                        name = style.name,
                        requirement = style.requirementLabel(),
                        style = style,
                        selected = selectedId == style.id,
                        locked = !unlocked,
                        onClick = { selectedId = style.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatStyleGridItem(
    name: String,
    requirement: String,
    style: ChatBubbleStyle?,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (selected) {
                    Modifier.border(1.6.dp, Color.White, RoundedCornerShape(16.dp))
                } else {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                },
            )
            .background(Color.White.copy(alpha = if (selected) 0.08f else 0.03f))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 10.dp),
    ) {
        Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) {
            ChatBubbleSurface(style = style, isOwn = true) {
                Box(
                    Modifier
                        .width(52.dp)
                        .height(22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(3) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.85f)),
                            )
                        }
                    }
                }
            }
            if (locked) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "Terkunci",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            requirement,
            color = DbMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
