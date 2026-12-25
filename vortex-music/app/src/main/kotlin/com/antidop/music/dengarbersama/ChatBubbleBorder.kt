/**
 * Antidop Musik Project (C) 2026
 *
 * Border balon chat Dengar Bersama: katalog gaya balon + picker
 * "Pilih gaya balon" (pratinjau hidup di atas, grid 3 kolom di bawah).
 *
 * Setiap gaya punya BAHASA GERAK sendiri (ChatMotion): kelopak jatuh,
 * petir menyambar, api menjilat tepi atas, naga melintas di atas balon,
 * gerbang void berputar, dst. Bukan satu ornamen yang digeser-geser.
 * Ornamen hidup di luar/di tepi balon dan diskalakan dari tinggi balon,
 * jadi balon teks pendek tidak ditelan ornamen dan teks tetap terbaca.
 *
 * Performa: satu clock bersama untuk semua balon (SharedChatClock),
 * fase hanya dibaca di fase draw (di dalam lambda Canvas), jadi tidak
 * ada recomposition per frame untuk daftar chat maupun grid picker.
 */

package com.antidop.music.dengarbersama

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Bahasa gerak khas tiap gaya; satu gaya = satu motion, tidak dibagi. */
enum class ChatMotion {
    PETALS, BUBBLES, LEAVES, SPARKLES, SUN, HEARTS, WAVES, VINES, POP,
    STEAM, ICE, NOTES, SHOOTING_STAR, MOON, BLOSSOM, GEM, SWAY, DIAMOND,
    RAIN, BUTTERFLY,
    LIGHTNING, FLAMES, GALAXY, GOLD, PRISM, COMET, OVERDRIVE, SUPERNOVA,
    SKY_KING,
    TORCH, CONSTELLATION, AURA, DIVINE, ECLIPSE, CENTURY_FLAME,
    ETERNAL_CROWN,
    APOCALYPSE, DRAGON_STORM, GOLD_DRAGON, VOID, RED_STORM,
    CELESTIAL_BLADE, FATE_WHEEL, IMPERIAL_KOI,
}

class ChatBubbleStyle(
    val id: String,
    val name: String,
    val colors: List<Color>,
    val accent: Color,
    val motion: ChatMotion,
    val minLevel: Int = 0,
    val minStreak: Int = 0,
    val developerOnly: Boolean = false,
) {
    val isFree: Boolean get() = minLevel == 0 && minStreak == 0 && !developerOnly

    /** Tier puncak (developer / level max / streak max): glow + ruang ornamen lebih lega. */
    val isPeak: Boolean get() = developerOnly || minLevel >= 10 || minStreak >= 100

    fun isUnlocked(level: Int, streakDays: Int, isDeveloper: Boolean): Boolean = when {
        developerOnly -> isDeveloper
        minLevel > 0 -> isDeveloper || level >= minLevel
        minStreak > 0 -> isDeveloper || streakDays >= minStreak
        else -> true
    }

    fun requirementLabel(): String = when {
        developerOnly -> "Developer"
        minLevel >= 10 -> "Lv $minLevel · Max"
        minLevel > 0 -> "Lv $minLevel"
        minStreak >= 100 -> "$minStreak hari · Max"
        minStreak > 0 -> "Streak $minStreak hari"
        else -> "Gratis"
    }
}

object ChatBubbleStyles {
    const val NONE_ID = "polos"

    private fun free(
        id: String, name: String, c1: Long, c2: Long, accent: Long, motion: ChatMotion,
    ) = ChatBubbleStyle(id, name, listOf(Color(c1), Color(c2)), Color(accent), motion)

    private fun level(
        id: String, name: String, c1: Long, c2: Long, accent: Long,
        motion: ChatMotion, minLevel: Int,
    ) = ChatBubbleStyle(
        id, name, listOf(Color(c1), Color(c2)), Color(accent), motion, minLevel = minLevel,
    )

    private fun streak(
        id: String, name: String, c1: Long, c2: Long, accent: Long,
        motion: ChatMotion, minStreak: Int,
    ) = ChatBubbleStyle(
        id, name, listOf(Color(c1), Color(c2)), Color(accent), motion, minStreak = minStreak,
    )

    private fun dev(
        id: String, name: String, colors: List<Long>, accent: Long, motion: ChatMotion,
    ) = ChatBubbleStyle(
        id, name, colors.map { Color(it) }, Color(accent), motion, developerOnly = true,
    )

    // ID gaya lama tidak pernah berubah: pilihan tersimpan pengguna aman.
    val all: List<ChatBubbleStyle> = listOf(
        // --- Gratis (20) ---
        free("sakura", "Sakura", 0xFF5B2333, 0xFF8E3A56, 0xFFFFB7CE, ChatMotion.PETALS),
        free("langit", "Langit Biru", 0xFF173A5E, 0xFF1F6F9F, 0xFF9ADCF5, ChatMotion.BUBBLES),
        free("mint", "Mint Segar", 0xFF11463B, 0xFF1B7A63, 0xFF8FF2D2, ChatMotion.LEAVES),
        free("anggur", "Anggur", 0xFF3B2159, 0xFF6B3FA0, 0xFFD3A6FF, ChatMotion.SPARKLES),
        free("senja", "Senja", 0xFF5E2A17, 0xFFB3541E, 0xFFFFC38A, ChatMotion.SUN),
        free("mawar", "Mawar", 0xFF571E2C, 0xFF9C2B45, 0xFFFF9EBB, ChatMotion.HEARTS),
        free("ombak", "Ombak Laut", 0xFF0F3D4C, 0xFF17708C, 0xFF8FE8F2, ChatMotion.WAVES),
        free("hutan", "Sulur Hutan", 0xFF1E4023, 0xFF35713F, 0xFFA8E063, ChatMotion.VINES),
        free("permen", "Permen Karet", 0xFF5E2450, 0xFFA63D8F, 0xFFFFB3E6, ChatMotion.POP),
        free("kopi", "Kopi Susu", 0xFF3E2A1E, 0xFF7A5230, 0xFFE8C39A, ChatMotion.STEAM),
        free("es", "Es Kristal", 0xFF274B63, 0xFF4A90B8, 0xFFD6F4FF, ChatMotion.ICE),
        free("melodi", "Melodi", 0xFF2A2150, 0xFF4C3D99, 0xFFBDB2FF, ChatMotion.NOTES),
        free("bintang_kecil", "Bintang Kecil", 0xFF232946, 0xFF3E4A7A, 0xFFFFE29A, ChatMotion.SHOOTING_STAR),
        free("bulan", "Bulan Sabit", 0xFF1F2A44, 0xFF35497A, 0xFFF5E6B8, ChatMotion.MOON),
        free("persik", "Persik", 0xFF63352B, 0xFFB06A4A, 0xFFFFD3B3, ChatMotion.BLOSSOM),
        free("zamrud", "Zamrud", 0xFF0E3B2E, 0xFF17785C, 0xFF7BF1C0, ChatMotion.GEM),
        free("lavender", "Lavender", 0xFF3A2E5C, 0xFF6E5AA8, 0xFFD9CCFF, ChatMotion.SWAY),
        free("arang", "Arang Neon", 0xFF22252B, 0xFF333A45, 0xFF6EE7FF, ChatMotion.DIAMOND),
        free("hujan", "Hujan Rintik", 0xFF1C2E44, 0xFF2E5A7A, 0xFFA8D8FF, ChatMotion.RAIN),
        free("kupu", "Kupu Senja", 0xFF3D2340, 0xFF7A3D6E, 0xFFFFB3E0, ChatMotion.BUTTERFLY),
        // --- Level (9), dua di antaranya Level Max Lv10 ---
        level("petir", "Petir", 0xFF2B2A12, 0xFF6B6216, 0xFFFFE94D, ChatMotion.LIGHTNING, 2),
        level("api", "Api Membara", 0xFF4A1408, 0xFF9C2B0E, 0xFFFF9A3D, ChatMotion.FLAMES, 3),
        level("galaksi", "Galaksi", 0xFF1B1140, 0xFF3D2A8F, 0xFFB79CFF, ChatMotion.GALAXY, 4),
        level("emas", "Emas Klasik", 0xFF4A3510, 0xFF8F6B1E, 0xFFFFD97A, ChatMotion.GOLD, 5),
        level("prisma", "Prisma", 0xFF123A4A, 0xFF5B2A86, 0xFF8FF7FF, ChatMotion.PRISM, 7),
        level("komet", "Komet Melintas", 0xFF0F2E3D, 0xFF1E6E7A, 0xFF9AF2FF, ChatMotion.COMET, 9),
        level("overdrive", "Overdrive", 0xFF3D0A12, 0xFF8F1226, 0xFFFF5A6E, ChatMotion.OVERDRIVE, 10),
        level("supernova", "Supernova", 0xFF2E0F3D, 0xFF6E1E5A, 0xFFFFD1F2, ChatMotion.SUPERNOVA, 10),
        level("raja_langit", "Raja Langit", 0xFF33240A, 0xFF7A5A14, 0xFFFFE29A, ChatMotion.SKY_KING, 10),
        // --- Streak (7), dua di antaranya Streak Max 100 hari ---
        streak("obor", "Obor Streak", 0xFF471D07, 0xFFA34A12, 0xFFFFB35C, ChatMotion.TORCH, 3),
        streak("rasi", "Rasi Bintang", 0xFF141E3D, 0xFF2C3E73, 0xFFCFE0FF, ChatMotion.CONSTELLATION, 7),
        streak("aura", "Aura Anime", 0xFF3A1440, 0xFF7A2A8F, 0xFFF0A6FF, ChatMotion.AURA, 14),
        streak("divine", "Divine", 0xFF3D3410, 0xFF8F7A2A, 0xFFFFF0B3, ChatMotion.DIVINE, 30),
        streak("gerhana", "Gerhana", 0xFF101018, 0xFF2A2A3D, 0xFFFFC38A, ChatMotion.ECLIPSE, 60),
        streak("abad_api", "Abad Api", 0xFF330A05, 0xFF8F1E0E, 0xFFFFB35C, ChatMotion.CENTURY_FLAME, 100),
        streak("mahkota_abadi", "Mahkota Abadi", 0xFF2E2408, 0xFF7A6214, 0xFFFFE9A8, ChatMotion.ETERNAL_CROWN, 100),
        // --- Developer (8): paling mewah dan ramai ---
        dev(
            "apocalypse", "Apocalypse",
            listOf(0xFF2A0505, 0xFF6E0E14, 0xFFB3541E), 0xFFFFB35C, ChatMotion.APOCALYPSE,
        ),
        dev(
            "badai_naga", "Badai Naga",
            listOf(0xFF0A1E33, 0xFF123F6E, 0xFF1E7A8F), 0xFF8FE8FF, ChatMotion.DRAGON_STORM,
        ),
        dev(
            "naga_emas", "Naga Emas",
            listOf(0xFF241A05, 0xFF5E470E, 0xFF9C7A1E), 0xFFFFD97A, ChatMotion.GOLD_DRAGON,
        ),
        dev(
            "gerbang_void", "Gerbang Void",
            listOf(0xFF0A0518, 0xFF2A1152, 0xFF4C1E8F), 0xFFC49AFF, ChatMotion.VOID,
        ),
        dev(
            "badai_merah", "Badai Petir Merah",
            listOf(0xFF1A0508, 0xFF4A0A12, 0xFF8F1226), 0xFFFF6B6B, ChatMotion.RED_STORM,
        ),
        dev(
            "pedang_langit", "Pedang Langit",
            listOf(0xFF0A1230, 0xFF1D2E7A, 0xFF0E6E7E), 0xFFA8E8FF, ChatMotion.CELESTIAL_BLADE,
        ),
        dev(
            "roda_takdir", "Roda Takdir",
            listOf(0xFF0A2018, 0xFF14503C, 0xFF6E5410), 0xFFE8C877, ChatMotion.FATE_WHEEL,
        ),
        dev(
            "koi_kaisar", "Koi Kaisar",
            listOf(0xFF06222B, 0xFF0B4A56, 0xFF8F2A1E), 0xFFFF9A6B, ChatMotion.IMPERIAL_KOI,
        ),
    )

    fun byId(id: String?): ChatBubbleStyle? =
        if (id.isNullOrBlank() || id == NONE_ID) null else all.firstOrNull { it.id == id }
}

// ---------------------------------------------------------------------------
// Clock animasi bersama: satu loop untuk seluruh balon di layar. Fase
// 0..1 per 12 detik, dibaca hanya di fase draw.
// ---------------------------------------------------------------------------

private object SharedChatClock {
    val phase = mutableFloatStateOf(0f)
    private var users = 0
    private var job: Job? = null

    fun acquire() {
        if (users++ > 0) return
        job = CoroutineScope(Dispatchers.Main.immediate).launch {
            val start = System.nanoTime()
            while (isActive) {
                val elapsedSec = (System.nanoTime() - start) / 1_000_000_000f
                phase.floatValue = (elapsedSec % 12f) / 12f
                delay(16L)
            }
        }
    }

    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) {
            job?.cancel()
            job = null
        }
    }
}

@Composable
private fun rememberSharedChatPhase(): State<Float> {
    DisposableEffect(Unit) {
        SharedChatClock.acquire()
        onDispose { SharedChatClock.release() }
    }
    return SharedChatClock.phase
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
    roomCard: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = 20.dp, topEnd = 20.dp,
        bottomStart = if (isOwn) 20.dp else 6.dp,
        bottomEnd = if (isOwn) 6.dp else 20.dp,
    )
    if (roomCard) {
        // Kartu ruang di obrolan umum: kaca bersih rapi, TANPA fill dan
        // ornamen balon penuh. Gaya balon pengirim hanya jadi aksen garis
        // tepi tipis, supaya kartu tidak norak dan teks tetap dominan.
        val edge = style?.accent?.copy(alpha = 0.38f) ?: DbStroke
        Box(
            modifier
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.045f)),
                    ),
                )
                .border(1.dp, edge, shape)
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        ) {
            content()
        }
        return
    }
    if (style == null) {
        GlassSurface(shape = shape, strong = isOwn, modifier = modifier, onClick = onClick) {
            content()
        }
        return
    }
    val phaseState = rememberSharedChatPhase()
    // Ruang luar balon untuk ornamen; tier puncak sedikit lebih lega
    // (sayap/naga) tapi tetap proporsional, tidak menggeser layout chat.
    val padH = if (style.isPeak) 15.dp else 12.dp
    val padV = if (style.isPeak) 13.dp else 11.dp
    Box(modifier.padding(horizontal = padH, vertical = padV)) {
        Box(
            Modifier
                .clip(shape)
                .background(Brush.linearGradient(style.colors))
                .border(
                    if (style.isPeak) 1.6.dp else 1.2.dp,
                    Brush.linearGradient(
                        listOf(style.accent.copy(alpha = 0.95f), style.accent.copy(alpha = 0.35f)),
                    ),
                    shape,
                )
                .drawBehind {
                    // Highlight kaca tipis di tepi atas, di dalam balon.
                    drawLine(
                        Color.White.copy(alpha = 0.22f),
                        Offset(20.dp.toPx(), 1.2f),
                        Offset(size.width - 20.dp.toPx(), 1.2f),
                        strokeWidth = 1.6f,
                        cap = StrokeCap.Round,
                    )
                }
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        ) {
            content()
        }
        Canvas(Modifier.matchParentSize().graphicsLayer { clip = false }) {
            // Dibaca di sini = fase draw saja; ornamen meluap keluar tepi
            // balon ke ruang padding di sekelilingnya.
            drawChatMotion(style, phaseState.value)
        }
    }
}

// ---------------------------------------------------------------------------
// Util gerak
// ---------------------------------------------------------------------------

private fun fract(x: Float): Float = x - floor(x)

private fun hash01(i: Int, seed: Int = 0): Float =
    fract(sin(i * 127.1f + seed * 311.7f) * 43758.5453f)

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Titik pada keliling persegi membulat (parameter 0..1 searah jarum jam). */
private fun perimeterPoint(w: Float, h: Float, t: Float): Offset {
    val per = 2f * (w + h)
    var d = fract(t) * per
    if (d < w) return Offset(d, 0f)
    d -= w
    if (d < h) return Offset(w, d)
    d -= h
    if (d < w) return Offset(w - d, h)
    d -= w
    return Offset(0f, h - d)
}

/**
 * Gambar motion khas gaya. `u` = unit ornamen dari tinggi balon
 * (balon pendek = ornamen kecil, tidak menelan teks). `mini` mengurangi
 * jumlah partikel untuk mini-balon grid picker.
 */
private fun DrawScope.drawChatMotion(style: ChatBubbleStyle, phase: Float) {
    val w = size.width
    val h = size.height
    val a = style.accent
    val soft = lerp(a, Color.White, 0.45f)
    val u = min(h * 0.20f, 12.dp.toPx()).coerceAtLeast(4.dp.toPx())
    val mini = w < 110.dp.toPx()
    val n = if (mini) 4 else 7

    if (style.isPeak) {
        // Glow berdenyut mengelilingi balon, khusus tier puncak.
        val pulse = 0.5f + 0.5f * sin(phase * 4f * PI.toFloat())
        for (i in 3 downTo 1) {
            drawRoundRect(
                color = a.copy(alpha = 0.045f + 0.05f * pulse),
                topLeft = Offset(-i * 3.5f, -i * 3.5f),
                size = Size(w + i * 7f, h + i * 7f),
                cornerRadius = CornerRadius(20.dp.toPx() + i * 3.5f),
                style = Stroke(width = 3.5f),
            )
        }
    }

    when (style.motion) {
        ChatMotion.PETALS -> {
            // Kelopak jatuh menyapu di sisi luar balon, berputar pelan.
            for (i in 0 until n + 2) {
                val fall = fract(phase * 2f + hash01(i, 1))
                val sideX = if (i % 2 == 0) -u * 0.55f else w + u * 0.55f
                val x = sideX + sin((phase * 3f + i * 1.9f) * PI.toFloat()) * u * 0.45f
                val y = -u + fall * (h + 2f * u)
                drawPetal(
                    Offset(x, y), u * (0.55f + hash01(i, 2) * 0.4f),
                    phase * 360f + i * 47f, a, (1f - fall * 0.35f) * 0.95f,
                )
            }
            drawPetal(Offset(w * 0.16f, -u * 0.35f), u * 0.7f, phase * 360f, soft, 0.9f)
            drawPetal(Offset(w * 0.84f, -u * 0.35f), u * 0.7f, -phase * 360f, soft, 0.9f)
        }
        ChatMotion.BUBBLES -> {
            // Gelembung naik di kedua sisi, bergoyang, memudar di atas.
            for (i in 0 until n + 3) {
                val rise = fract(phase * 2f + hash01(i, 3))
                val sideX = if (i % 2 == 0) -u * 0.6f else w + u * 0.6f
                val x = sideX + sin((phase * 5f + i * 2.1f) * PI.toFloat()) * u * 0.3f
                val y = h + u * 0.6f - rise * (h + 2.2f * u)
                drawBubbleRing(
                    Offset(x, y), u * (0.32f + hash01(i, 4) * 0.42f),
                    a, (1f - rise) * 0.9f + 0.1f,
                )
            }
        }
        ChatMotion.LEAVES -> {
            // Daun berputar mengelilingi balon dalam lintasan elips.
            for (i in 0 until n) {
                val ang = (phase + i.toFloat() / n) * 2f * PI.toFloat()
                val x = w / 2f + cos(ang) * (w / 2f + u * 0.55f)
                val y = h / 2f + sin(ang) * (h / 2f + u * 0.75f)
                drawLeaf(
                    Offset(x, y), u * 0.62f, phase * 360f + i * 60f,
                    a, 0.55f + 0.45f * abs(sin(ang)),
                )
            }
        }
        ChatMotion.SPARKLES -> {
            // Kilau bintang empat meletup bergantian di sekeliling tepi.
            for (i in 0 until n + 3) {
                val p = perimeterPoint(w, h, hash01(i, 5))
                val pop = 0.5f + 0.5f * sin((phase * 6f + i * 1.37f) * PI.toFloat())
                val out = Offset(
                    (p.x - w / 2f).coerceIn(-1f, 1f) * u * 0.5f,
                    (p.y - h / 2f).coerceIn(-1f, 1f) * u * 0.5f,
                )
                drawStar4(p + out, u * (0.35f + pop * 0.55f), a, 0.35f + pop * 0.65f, phase * 180f + i * 30f)
            }
        }
        ChatMotion.SUN -> {
            // Matahari di sudut kanan atas, sinarnya berputar + glow denyut.
            val c = Offset(w - u * 0.2f, -u * 0.45f)
            val pulse = 0.85f + 0.15f * sin(phase * 4f * PI.toFloat())
            drawCircle(a.copy(alpha = 0.18f), u * 1.5f * pulse, c)
            for (i in 0 until 8) {
                val ang = i * PI.toFloat() / 4f + phase * 2f * PI.toFloat() * 0.5f
                drawLine(
                    a.copy(alpha = 0.9f),
                    c + Offset(cos(ang) * u * 0.85f, sin(ang) * u * 0.85f),
                    c + Offset(cos(ang) * u * 1.3f * pulse, sin(ang) * u * 1.3f * pulse),
                    strokeWidth = 2.4f, cap = StrokeCap.Round,
                )
            }
            drawCircle(a, u * 0.68f, c)
            drawCircle(soft, u * 0.42f, c)
            drawStar4(Offset(u * 0.3f, -u * 0.4f), u * 0.5f, soft, 0.8f, phase * 180f)
        }
        ChatMotion.HEARTS -> {
            // Hati melayang naik di sisi luar sambil berdenyut.
            for (i in 0 until n) {
                val rise = fract(phase * 2f + hash01(i, 6))
                val sideX = if (i % 2 == 0) -u * 0.65f else w + u * 0.65f
                val x = sideX + sin((phase * 4f + i * 1.7f) * PI.toFloat()) * u * 0.35f
                val y = h + u * 0.5f - rise * (h + 2f * u)
                val beat = 1f + 0.18f * sin((phase * 8f + i) * PI.toFloat())
                drawHeart(Offset(x, y), u * 0.55f * beat, a, (1f - rise * 0.6f))
            }
        }
        ChatMotion.WAVES -> {
            // Dua gelombang berjalan menyusuri tepi atas dan bawah.
            for (row in 0..1) {
                val baseY = if (row == 0) -u * 0.55f else h + u * 0.55f
                val path = Path()
                val steps = 28
                for (i in 0..steps) {
                    val x = i.toFloat() / steps * w
                    val y = baseY + sin(
                        i.toFloat() / steps * 4f * PI.toFloat() +
                            (if (row == 0) -phase else phase) * 6f * PI.toFloat(),
                    ) * u * 0.34f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path, (if (row == 0) soft else a).copy(alpha = 0.9f),
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round),
                )
            }
            drawBubbleRing(Offset(w * 0.12f, -u * 0.9f), u * 0.4f, soft, 0.8f)
            drawBubbleRing(Offset(w * 0.88f, h + u * 0.9f), u * 0.4f, soft, 0.8f)
        }
        ChatMotion.VINES -> {
            // Sulur melingkar tumbuh di sudut atas, daun bergoyang di tepi.
            drawTendril(Offset(u * 0.4f, -u * 0.2f), u, 1f, a, phase)
            drawTendril(Offset(w - u * 0.4f, -u * 0.2f), u, -1f, a, phase + 0.4f)
            for (i in 0 until n) {
                val x = (i + 0.5f) / n * w
                val sway = sin((phase * 4f + i * 1.3f) * PI.toFloat()) * 14f
                drawLeaf(Offset(x, -u * 0.45f), u * 0.5f, sway - 20f, if (i % 2 == 0) a else soft, 0.95f)
            }
        }
        ChatMotion.POP -> {
            // Lingkaran permen meletup: cincin membesar lalu memudar.
            for (i in 0 until n + 2) {
                val p = perimeterPoint(w, h, hash01(i, 7))
                val out = Offset(
                    (p.x - w / 2f).coerceIn(-1f, 1f) * u * 0.55f,
                    (p.y - h / 2f).coerceIn(-1f, 1f) * u * 0.55f,
                )
                val pop = fract(phase * 2f + hash01(i, 8))
                drawCircle(
                    a.copy(alpha = (1f - pop) * 0.85f), u * (0.25f + pop * 0.85f),
                    p + out, style = Stroke(width = 2.2f),
                )
                drawCircle(soft.copy(alpha = 0.9f), u * 0.2f, p + out)
            }
        }
        ChatMotion.STEAM -> {
            // Uap kopi melengkung naik dari tepi atas balon.
            for (i in 0 until 3) {
                val x = w * (0.3f + i * 0.2f)
                val sway = sin((phase * 4f + i * 2f) * PI.toFloat()) * u * 0.4f
                val path = Path().apply {
                    moveTo(x, -u * 0.25f)
                    cubicTo(
                        x - u * 0.55f + sway, -u * 0.9f,
                        x + u * 0.55f - sway, -u * 1.35f,
                        x + sway, -u * 2.0f,
                    )
                }
                drawPath(
                    path, soft.copy(alpha = 0.55f),
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round),
                )
            }
            drawStar4(Offset(w * 0.14f, -u * 0.5f), u * 0.42f, a, 0.8f, phase * 180f)
            drawStar4(Offset(w * 0.86f, -u * 0.5f), u * 0.42f, a, 0.8f, -phase * 180f)
        }
        ChatMotion.ICE -> {
            // Kristal es tumbuh-menyusut di sudut, salju jatuh di sisi.
            val grow = 0.8f + 0.25f * sin(phase * 4f * PI.toFloat())
            drawCrystal(Offset(u * 0.3f, -u * 0.1f), u * 0.95f * grow, a, 0.95f)
            drawCrystal(Offset(w - u * 0.3f, -u * 0.1f), u * 0.95f * (1.7f - grow), soft, 0.95f)
            drawCrystal(Offset(w / 2f, h + u * 0.55f), u * 0.7f * grow, a, 0.8f)
            for (i in 0 until n) {
                val fall = fract(phase * 1f + hash01(i, 9))
                val sideX = if (i % 2 == 0) -u * 0.6f else w + u * 0.6f
                drawSnow(
                    Offset(sideX, -u + fall * (h + 2f * u)), u * 0.42f,
                    soft, (1f - fall * 0.4f), phase * 180f + i * 40f,
                )
            }
        }
        ChatMotion.NOTES -> {
            // Not musik melayang naik bergoyang di kedua sisi.
            for (i in 0 until n) {
                val rise = fract(phase * 2f + hash01(i, 10))
                val sideX = if (i % 2 == 0) -u * 0.65f else w + u * 0.65f
                val x = sideX + sin((phase * 4f + i * 2.3f) * PI.toFloat()) * u * 0.35f
                val y = h + u * 0.4f - rise * (h + 2f * u)
                drawNote(
                    Offset(x, y), u * 0.62f, if (i % 2 == 0) a else soft,
                    1f - rise * 0.55f, sin((phase * 4f + i) * PI.toFloat()) * 16f,
                )
            }
        }
        ChatMotion.SHOOTING_STAR -> {
            // Bintang berkelip + bintang jatuh melesat di atas balon.
            twinkleField(a, soft, phase, u, n + 3, seed = 11)
            val t = fract(phase * 2f)
            if (t < 0.45f) {
                val p = t / 0.45f
                val head = Offset(lerpF(-u, w + u, p), -u * 1.5f + p * u * 0.9f)
                for (i in 1..5) {
                    drawLine(
                        soft.copy(alpha = 0.65f - i * 0.11f),
                        head - Offset(u * 0.55f * i, -u * 0.16f * i),
                        head - Offset(u * 0.55f * (i - 1), -u * 0.16f * (i - 1)),
                        strokeWidth = 3.2f - i * 0.45f, cap = StrokeCap.Round,
                    )
                }
                drawStar4(head, u * 0.62f, Color.White, 1f, phase * 180f)
            }
        }
        ChatMotion.MOON -> {
            // Bulan sabit mengambang di kanan atas, bintang mengorbitnya.
            val bob = sin(phase * 4f * PI.toFloat()) * u * 0.22f
            val c = Offset(w - u * 0.25f, -u * 0.75f + bob)
            drawCircle(a.copy(alpha = 0.16f), u * 1.45f, c)
            drawCircle(a, u * 0.85f, c)
            drawCircle(Color(0xFF101218), u * 0.72f, c + Offset(u * 0.42f, -u * 0.3f))
            for (i in 0 until 3) {
                val ang = (phase + i / 3f) * 2f * PI.toFloat()
                drawStar4(
                    c + Offset(cos(ang) * u * 1.35f, sin(ang) * u * 0.8f),
                    u * 0.34f, soft, 0.9f, phase * 180f,
                )
            }
            drawStar4(Offset(u * 0.35f, -u * 0.5f), u * 0.45f, soft, 0.75f, phase * 180f)
        }
        ChatMotion.BLOSSOM -> {
            // Bunga mekar-menguncup di sudut-sudut balon.
            val bloom = 0.65f + 0.35f * sin(phase * 4f * PI.toFloat())
            drawFlower(Offset(u * 0.25f, -u * 0.35f), u * 0.85f, bloom, a, phase * 72f)
            drawFlower(Offset(w - u * 0.25f, -u * 0.35f), u * 0.85f, 1.3f - bloom, soft, -phase * 72f)
            drawFlower(Offset(w / 2f, h + u * 0.45f), u * 0.65f, bloom, a, phase * 72f)
        }
        ChatMotion.GEM -> {
            // Permata di sudut berputar, kilau menyapu fasetnya.
            val glint = 0.5f + 0.5f * sin(phase * 6f * PI.toFloat())
            drawGem(Offset(u * 0.3f, -u * 0.4f), u * 0.8f, a, 0.95f, sin(phase * 4f * PI.toFloat()) * 18f)
            drawGem(Offset(w - u * 0.3f, -u * 0.4f), u * 0.8f, soft, 0.95f, -sin(phase * 4f * PI.toFloat()) * 18f)
            drawGem(Offset(w / 2f, h + u * 0.5f), u * 0.62f, a, 0.9f, phase * 360f)
            drawStar4(Offset(w * 0.5f, -u * 0.7f), u * (0.3f + glint * 0.5f), Color.White, glint, phase * 180f)
        }
        ChatMotion.SWAY -> {
            // Tangkai lavender bergoyang dari sudut bawah.
            drawSprig(Offset(u * 0.5f, h + u * 0.3f), -1f, u, a, soft, phase)
            drawSprig(Offset(w - u * 0.5f, h + u * 0.3f), 1f, u, a, soft, phase + 0.35f)
            drawPetal(Offset(w * 0.5f, -u * 0.55f), u * 0.55f, sin(phase * 4f * PI.toFloat()) * 30f, soft, 0.85f)
        }
        ChatMotion.DIAMOND -> {
            // Berlian neon berjalan mengelilingi perimeter sambil berputar.
            for (i in 0 until 4) {
                val p = perimeterPoint(w, h, phase * (if (mini) 2f else 1f) + i / 4f)
                drawGem(p, u * 0.62f, if (i % 2 == 0) a else soft, 0.95f, phase * 360f + i * 90f)
            }
            val glint = perimeterPoint(w, h, phase * (if (mini) 2f else 1f) + 0.125f)
            drawCircle(Color.White.copy(alpha = 0.85f), u * 0.22f, glint)
        }
        ChatMotion.RAIN -> {
            // Rintik hujan miring jatuh di sisi + percik di bawah.
            rainFall(a, soft, phase, u, n + 4, seed = 12)
        }
        ChatMotion.BUTTERFLY -> {
            // Kupu-kupu mengepak menyusuri tepi atas balon.
            for (i in 0 until 2) {
                val rawT = fract(phase * 2f + i * 0.5f)
                val t = 1f - abs(1f - 2f * rawT)
                val x = lerpF(u, w - u, if (i == 0) t else 1f - t)
                val y = -u * 0.85f + sin((phase * 6f + i * 2f) * PI.toFloat()) * u * 0.35f
                drawButterfly(Offset(x, y), u * 0.8f, if (i == 0) a else soft, phase * 10f + i * 0.5f)
            }
            drawFlower(Offset(u * 0.3f, h + u * 0.4f), u * 0.55f, 0.9f, soft, phase * 72f)
            drawFlower(Offset(w - u * 0.3f, h + u * 0.4f), u * 0.55f, 0.9f, a, -phase * 72f)
        }
        ChatMotion.LIGHTNING -> {
            // Petir menyambar dari atas ke tepi balon, bergantian posisi.
            lightningStrikes(a, soft, phase, u, count = if (mini) 2 else 3, seed = 13)
            drawStar4(Offset(u * 0.4f, h + u * 0.45f), u * 0.45f, a, 0.8f, phase * 180f)
            drawStar4(Offset(w - u * 0.4f, h + u * 0.45f), u * 0.45f, a, 0.8f, -phase * 180f)
        }
        ChatMotion.FLAMES -> {
            // Lidah api menjilat sepanjang tepi atas, bara naik.
            flamesTop(a, soft, phase, u, n + 2, seed = 14)
            embersRise(a, phase, u, n, seed = 15)
        }
        ChatMotion.GALAXY -> {
            // Cincin orbit elips mengelilingi balon, planet mengorbit.
            val tilt = -14f
            rotate(tilt, Offset(w / 2f, h / 2f)) {
                drawOval(
                    a.copy(alpha = 0.55f),
                    topLeft = Offset(-u * 0.7f, -u * 1.15f),
                    size = Size(w + u * 1.4f, h + u * 2.3f),
                    style = Stroke(
                        width = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), -phase * 160f),
                    ),
                )
            }
            val ang = phase * 2f * PI.toFloat()
            val planet = Offset(
                w / 2f + cos(ang) * (w / 2f + u * 0.7f),
                h / 2f + sin(ang) * (h / 2f + u * 1.15f),
            )
            drawCircle(a.copy(alpha = 0.25f), u * 0.85f, planet)
            drawCircle(soft, u * 0.48f, planet)
            drawCircle(Color.White, u * 0.2f, planet + Offset(-u * 0.15f, -u * 0.15f))
            twinkleField(a, soft, phase, u, n, seed = 16)
        }
        ChatMotion.GOLD -> {
            // Sapuan kilau emas mengelilingi tepi + mahkota mengambang.
            val bob = sin(phase * 4f * PI.toFloat()) * u * 0.18f
            drawCrown(Offset(w / 2f, -u * 0.85f + bob), u * 0.95f, a, 1f)
            for (i in 0 until 14) {
                val p = perimeterPoint(w, h, phase * (if (mini) 2f else 1f) - i * 0.012f)
                drawCircle(
                    (if (i == 0) Color.White else a).copy(alpha = 0.95f - i * 0.065f),
                    u * (0.34f - i * 0.018f).coerceAtLeast(0.06f), p,
                )
            }
            drawCoin(Offset(u * 0.45f, -u * 0.5f), u * 0.55f, a, phase * 3f)
            drawCoin(Offset(w - u * 0.45f, -u * 0.5f), u * 0.55f, a, phase * 3f + 0.5f)
        }
        ChatMotion.PRISM -> {
            // Prisma segitiga berputar di atas, sinar pelangi memancar.
            val c = Offset(w / 2f, -u * 1.05f)
            val rainbow = listOf(
                Color(0xFFFF6B6B), Color(0xFFFFC38A), Color(0xFFFFE94D),
                Color(0xFF8FF2D2), Color(0xFF6EE7FF), Color(0xFFD3A6FF),
            )
            for (i in rainbow.indices) {
                val ang = (i.toFloat() / rainbow.size + phase) * 2f * PI.toFloat()
                drawLine(
                    rainbow[i].copy(alpha = 0.75f),
                    c + Offset(cos(ang) * u * 0.95f, sin(ang) * u * 0.95f),
                    c + Offset(cos(ang) * u * 1.65f, sin(ang) * u * 1.65f),
                    strokeWidth = 2.6f, cap = StrokeCap.Round,
                )
            }
            drawTriangle(c, u * 0.95f, phase * 360f, a, 0.95f)
            drawTriangle(Offset(u * 0.5f, h + u * 0.5f), u * 0.55f, -phase * 360f, soft, 0.9f)
            drawTriangle(Offset(w - u * 0.5f, h + u * 0.5f), u * 0.55f, phase * 360f, soft, 0.9f)
        }
        ChatMotion.COMET -> {
            // Komet melintasi atas balon dengan ekor panjang bergradasi.
            twinkleField(a, soft, phase, u, n, seed = 17)
            val t = fract(phase * 2f)
            val head = Offset(lerpF(-u * 2f, w + u * 2f, t), -u * 1.7f + sin(t * PI.toFloat()) * -u * 0.5f)
            for (i in 1..7) {
                drawLine(
                    a.copy(alpha = 0.8f - i * 0.1f),
                    head - Offset(u * 0.85f * i, -u * 0.1f * i),
                    head - Offset(u * 0.85f * (i - 1), -u * 0.1f * (i - 1)),
                    strokeWidth = (4.6f - i * 0.55f).coerceAtLeast(0.8f),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(a.copy(alpha = 0.3f), u * 0.95f, head)
            drawCircle(Color.White, u * 0.45f, head)
        }
        ChatMotion.OVERDRIVE -> {
            // Garis kecepatan melesat horizontal + sayap mengepak di sisi.
            for (i in 0 until n + 2) {
                val t = fract(phase * 2.2f + hash01(i, 18))
                val y = hash01(i, 19) * (h + u) - u * 0.5f
                val x = lerpF(-u * 2.4f, w + u * 2.4f, t)
                val len = u * (1.2f + hash01(i, 20) * 1.4f)
                drawLine(
                    a.copy(alpha = (1f - abs(t - 0.5f) * 1.6f).coerceIn(0f, 0.85f)),
                    Offset(x - len, y), Offset(x, y),
                    strokeWidth = 2.4f, cap = StrokeCap.Round,
                )
            }
            wingsBoth(a, phase, u, flapSpeed = 6f)
        }
        ChatMotion.SUPERNOVA -> {
            // Ledakan bintang: cincin mengembang + sinar berputar.
            val c = Offset(w - u * 0.3f, -u * 0.8f)
            for (i in 0 until 3) {
                val ring = fract(phase * 3f + i / 3f)
                drawCircle(
                    a.copy(alpha = (1f - ring) * 0.7f), u * (0.5f + ring * 1.9f),
                    c, style = Stroke(width = 2.4f),
                )
            }
            for (i in 0 until 8) {
                val ang = i * PI.toFloat() / 4f + phase * 2f * PI.toFloat()
                val len = u * (1.15f + 0.35f * sin((phase * 6f + i) * PI.toFloat()))
                drawLine(
                    soft.copy(alpha = 0.9f),
                    c + Offset(cos(ang) * u * 0.55f, sin(ang) * u * 0.55f),
                    c + Offset(cos(ang) * len, sin(ang) * len),
                    strokeWidth = 2.6f, cap = StrokeCap.Round,
                )
            }
            drawStar4(c, u * 0.85f, Color.White, 1f, phase * 180f)
            twinkleField(a, soft, phase, u, n, seed = 21)
        }
        ChatMotion.SKY_KING -> {
            // Sayap besar mengepak, mahkota + sinar cahaya dari atas.
            wingsBoth(a, phase, u * 1.15f, flapSpeed = 3f)
            val bob = sin(phase * 4f * PI.toFloat()) * u * 0.16f
            drawCrown(Offset(w / 2f, -u * 0.95f + bob), u * 1.05f, a, 1f)
            for (i in -2..2) {
                val sway = sin((phase * 3f + i) * PI.toFloat()) * u * 0.2f
                drawLine(
                    soft.copy(alpha = 0.4f),
                    Offset(w / 2f + i * u * 1.1f + sway, -u * 0.35f),
                    Offset(w / 2f + i * u * 1.35f + sway, u * 0.55f),
                    strokeWidth = 3f, cap = StrokeCap.Round,
                )
            }
            sparkleFall(a, soft, phase, u, n, seed = 22)
        }
        ChatMotion.TORCH -> {
            // Obor menyala di kedua sisi, bara beterbangan naik.
            drawTorch(Offset(-u * 0.85f, h * 0.42f), u, a, soft, phase)
            drawTorch(Offset(w + u * 0.85f, h * 0.42f), u, a, soft, phase + 0.37f)
            embersRise(a, phase, u, n + 2, seed = 23)
        }
        ChatMotion.CONSTELLATION -> {
            // Rasi: bintang-bintang dihubungkan garis yang menyala berjalan.
            val pts = (0 until 8).map { i ->
                val p = perimeterPoint(w, h, i / 8f + 0.03f)
                val out = Offset(
                    (p.x - w / 2f).coerceIn(-1f, 1f) * u * 0.7f,
                    (p.y - h / 2f).coerceIn(-1f, 1f) * u * 0.7f,
                )
                p + out
            }
            for (i in pts.indices) {
                val next = pts[(i + 1) % pts.size]
                val glow = 0.5f + 0.5f * sin((phase * 4f - i * 0.8f) * PI.toFloat())
                drawLine(
                    a.copy(alpha = 0.25f + glow * 0.55f), pts[i], next,
                    strokeWidth = 1.8f, cap = StrokeCap.Round,
                )
                val tw = 0.6f + 0.4f * sin((phase * 6f + i * 1.9f) * PI.toFloat())
                drawStar4(pts[i], u * 0.5f * tw, soft, tw, phase * 180f + i * 45f)
            }
        }
        ChatMotion.AURA -> {
            // Aura berdenyut: cincin membulat mengembang keluar lalu pudar,
            // kilau berputar spiral mengelilingi balon.
            for (i in 0 until 3) {
                val ring = fract(phase * 2f + i / 3f)
                val grow = ring * u * 1.5f
                drawRoundRect(
                    color = a.copy(alpha = (1f - ring) * 0.55f),
                    topLeft = Offset(-grow, -grow),
                    size = Size(w + grow * 2f, h + grow * 2f),
                    cornerRadius = CornerRadius(20.dp.toPx() + grow),
                    style = Stroke(width = 2.6f),
                )
            }
            for (i in 0 until n + 2) {
                val ang = (phase + i.toFloat() / (n + 2)) * 2f * PI.toFloat()
                val x = w / 2f + cos(ang) * (w / 2f + u * 0.8f)
                val y = h / 2f + sin(ang) * (h / 2f + u * 0.95f)
                drawStar4(Offset(x, y), u * 0.48f, soft, 0.9f, phase * 180f + i * 40f)
            }
        }
        ChatMotion.DIVINE -> {
            // Halo berputar di atas, sayap putih-emas, sinar turun lembut.
            val haloC = Offset(w / 2f, -u * 1.25f + sin(phase * 4f * PI.toFloat()) * u * 0.14f)
            drawOval(
                a.copy(alpha = 0.95f),
                topLeft = haloC - Offset(u * 1.25f, u * 0.42f),
                size = Size(u * 2.5f, u * 0.84f),
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 7f), -phase * 190f),
                ),
            )
            wingsBoth(soft, phase, u, flapSpeed = 2.4f)
            for (i in -2..2) {
                drawLine(
                    a.copy(alpha = 0.32f),
                    Offset(w / 2f + i * u * 1.2f, -u * 0.55f),
                    Offset(w / 2f + i * u * 1.45f, u * 0.7f),
                    strokeWidth = 3.4f, cap = StrokeCap.Round,
                )
            }
            sparkleFall(a, soft, phase, u, n, seed = 24)
        }
        ChatMotion.ECLIPSE -> {
            // Gerhana: bulan melintasi matahari di sudut, korona menyala.
            val c = Offset(w - u * 0.35f, -u * 0.85f)
            val slide = sin(phase * 2f * PI.toFloat())
            val covered = 1f - abs(slide)
            for (i in 0 until 10) {
                val ang = i * PI.toFloat() / 5f + phase * PI.toFloat()
                val len = u * (1.05f + covered * 0.55f)
                drawLine(
                    a.copy(alpha = 0.35f + covered * 0.6f),
                    c + Offset(cos(ang) * u * 0.8f, sin(ang) * u * 0.8f),
                    c + Offset(cos(ang) * len, sin(ang) * len),
                    strokeWidth = 2.4f, cap = StrokeCap.Round,
                )
            }
            drawCircle(a, u * 0.78f, c)
            drawCircle(
                Color(0xFF101018), u * 0.72f,
                c + Offset(slide * u * 1.15f, -abs(slide) * u * 0.18f),
            )
            twinkleField(soft, a, phase, u, n, seed = 25)
        }
        ChatMotion.CENTURY_FLAME -> {
            // Api seratus hari: lidah api mengelilingi seluruh perimeter.
            flamesTop(a, soft, phase, u, n + 3, seed = 26)
            for (i in 0 until n + 3) {
                val x = (i + 0.5f) / (n + 3) * w
                val flick = 0.75f + 0.35f * sin((phase * 9f + i * 2.2f) * PI.toFloat())
                drawFlame(Offset(x, h + u * 0.15f), u * 0.62f, u * 1.05f * flick, a, 0.95f, 0f, flip = true)
            }
            drawTorch(Offset(-u * 0.8f, h * 0.5f), u * 0.9f, a, soft, phase)
            drawTorch(Offset(w + u * 0.8f, h * 0.5f), u * 0.9f, a, soft, phase + 0.5f)
            embersRise(a, phase, u, n + 4, seed = 27)
        }
        ChatMotion.ETERNAL_CROWN -> {
            // Mahkota abadi: mahkota besar + permata mengorbit + sapuan emas.
            val bob = sin(phase * 4f * PI.toFloat()) * u * 0.16f
            drawCrown(Offset(w / 2f, -u * 1.0f + bob), u * 1.2f, a, 1f)
            for (i in 0 until 6) {
                val ang = (phase + i / 6f) * 2f * PI.toFloat()
                val p = Offset(
                    w / 2f + cos(ang) * (w / 2f + u * 0.65f),
                    h / 2f + sin(ang) * (h / 2f + u * 0.85f),
                )
                drawGem(p, u * 0.52f, if (i % 2 == 0) a else soft, 0.95f, phase * 360f + i * 60f)
            }
            for (i in 0 until 10) {
                val p = perimeterPoint(w, h, -phase * (if (mini) 2f else 1f) + i * 0.012f)
                drawCircle(a.copy(alpha = 0.9f - i * 0.085f), u * (0.3f - i * 0.02f).coerceAtLeast(0.06f), p)
            }
        }
        ChatMotion.APOCALYPSE -> {
            // Sayap raksasa mengepak, api di atas, bara + petir merah.
            wingsBoth(a, phase, u * 1.3f, flapSpeed = 3.2f)
            flamesTop(a, soft, phase, u, n + 2, seed = 28)
            embersRise(a, phase, u, n + 6, seed = 29)
            lightningStrikes(Color(0xFFFF5A6E), soft, phase, u, count = 2, seed = 30)
            val bob = sin(phase * 4f * PI.toFloat()) * u * 0.14f
            drawCrown(Offset(w / 2f, -u * 1.15f + bob), u * 0.95f, soft, 0.95f)
        }
        ChatMotion.DRAGON_STORM -> {
            // Naga badai melintas di atas balon, petir + pusaran angin.
            lightningStrikes(a, soft, phase, u, count = 2, seed = 31)
            rainFall(a, soft, phase, u, n, seed = 32)
            dragonTraverse(a, soft, phase, u, dir = 1f, speed = 2f)
        }
        ChatMotion.GOLD_DRAGON -> {
            // Naga emas melintas berlawanan arah, koin & kilau berjatuhan.
            sparkleFall(a, soft, phase, u, n + 4, seed = 33)
            drawCoin(Offset(u * 0.5f, h + u * 0.55f), u * 0.55f, a, phase * 3f)
            drawCoin(Offset(w - u * 0.5f, h + u * 0.55f), u * 0.55f, a, phase * 3f + 0.5f)
            dragonTraverse(a, soft, phase, u, dir = -1f, speed = 2f)
        }
        ChatMotion.VOID -> {
            // Gerbang void: portal berputar di atas, partikel tersedot masuk.
            val c = Offset(w / 2f, -u * 1.15f)
            for (ring in 0..2) {
                val r = u * (1.35f - ring * 0.36f)
                drawArc(
                    color = (if (ring % 2 == 0) a else soft).copy(alpha = 0.9f - ring * 0.18f),
                    startAngle = phase * 360f * (if (ring % 2 == 0) 2f else -1f) + ring * 70f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = c - Offset(r, r * 0.82f),
                    size = Size(r * 2f, r * 1.64f),
                    style = Stroke(width = 3f - ring * 0.6f, cap = StrokeCap.Round),
                )
            }
            drawCircle(Color(0xFF0A0518), u * 0.42f, c)
            drawCircle(a.copy(alpha = 0.5f), u * 0.42f, c, style = Stroke(width = 2f))
            for (i in 0 until n + 5) {
                val suck = fract(phase * 2f + hash01(i, 34))
                val ang = hash01(i, 35) * 2f * PI.toFloat() + suck * 4.5f
                val dist = (1f - suck) * (w * 0.42f + u)
                val p = c + Offset(cos(ang) * dist, sin(ang) * dist * 0.55f)
                drawCircle(
                    soft.copy(alpha = 0.25f + suck * 0.75f),
                    u * (0.1f + suck * 0.16f), p,
                )
            }
            wingsBoth(a, phase, u * 0.9f, flapSpeed = 2f)
        }
        ChatMotion.RED_STORM -> {
            // Badai petir merah: awan bergulung di atas, sambaran beruntun.
            for (i in 0 until 5) {
                val drift = sin((phase * 3f + i * 1.4f) * PI.toFloat()) * u * 0.4f
                val cx = (i + 0.5f) / 5f * w + drift
                val cy = -u * (0.95f + (i % 2) * 0.35f)
                drawCircle(Color(0xFF3A0E16).copy(alpha = 0.92f), u * 0.85f, Offset(cx, cy))
                drawCircle(a.copy(alpha = 0.28f), u * 0.85f, Offset(cx, cy - u * 0.18f))
            }
            lightningStrikes(a, Color.White, phase, u, count = if (mini) 2 else 4, seed = 36)
            rainFall(a, soft, phase, u, n + 3, seed = 37)
        }
        ChatMotion.CELESTIAL_BLADE -> {
            // Pedang langit: melayang di atas tengah, berkala MENGHUJAM
            // turun ke tepi atas balon lalu terpental naik; saat menghantam,
            // gelombang kejut elips melebar menyusuri tepi atas, serpihan
            // cahaya beterbangan menyamping, pilar cahaya menyala sesaat.
            // Bahasa geraknya vertikal menghujam — bukan melintas/berputar.
            val cx = w / 2f
            val cycle = fract(phase * 3f)
            val plunge = when {
                cycle < 0.55f -> 0f
                cycle < 0.68f -> {
                    val t = (cycle - 0.55f) / 0.13f
                    t * t
                }
                cycle < 0.76f -> 1f
                cycle < 0.92f -> {
                    val t = (cycle - 0.76f) / 0.16f
                    (1f - t) * (1f - t)
                }
                else -> 0f
            }
            val bob = sin(phase * 6f * PI.toFloat()) * u * 0.1f * (1f - plunge)
            val tipY = lerpF(-u * 0.32f + bob, u * 0.1f, plunge)
            // Pilar cahaya sesaat sesudah hantaman.
            if (cycle in 0.66f..0.9f) {
                val flash = 1f - (cycle - 0.66f) / 0.24f
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(a.copy(alpha = 0f), a.copy(alpha = 0.32f * flash)),
                        startY = -u * 2.1f, endY = u * 0.15f,
                    ),
                    topLeft = Offset(cx - u * 0.55f, -u * 2.1f),
                    size = Size(u * 1.1f, u * 2.25f),
                )
            }
            // Gelombang kejut + serpihan menyamping sesudah hantaman.
            if (cycle >= 0.68f) {
                val s = (cycle - 0.68f) / 0.32f
                for (ring in 0..1) {
                    val rs = (s - ring * 0.22f).coerceIn(0f, 1f)
                    if (rs <= 0f || rs >= 1f) continue
                    val ringW = lerpF(u * 2.2f, min(w * 0.98f, u * 15f), rs)
                    drawOval(
                        a.copy(alpha = (1f - rs) * 0.85f),
                        topLeft = Offset(cx - ringW / 2f, -u * (0.28f + rs * 0.55f)),
                        size = Size(ringW, u * (0.56f + rs * 1.1f)),
                        style = Stroke(width = 2.8f - ring * 0.8f),
                    )
                }
                for (i in 0 until 8) {
                    val dir = if (i % 2 == 0) -1f else 1f
                    val speed = 1.8f + hash01(i, 38) * 2.6f
                    val sx = cx + dir * (u * 0.5f + s * u * speed)
                    val sy = -s * u * (0.5f + hash01(i, 39) * 0.9f) + s * s * u * 0.85f
                    drawLine(
                        soft.copy(alpha = (1f - s) * 0.95f),
                        Offset(sx, sy), Offset(sx - dir * u * 0.55f, sy + u * 0.14f),
                        strokeWidth = 2.6f, cap = StrokeCap.Round,
                    )
                }
            }
            drawCelestialBlade(Offset(cx, tipY), u, a, soft, plunge)
            // Dua permata kecil mengorbit bilah pedang.
            for (i in 0 until 2) {
                val ang = (phase * 2f + i * 0.5f) * 2f * PI.toFloat()
                drawGem(
                    Offset(cx + cos(ang) * u * 0.95f, tipY - u * 0.62f + sin(ang) * u * 0.42f),
                    u * 0.3f, if (i == 0) a else soft, 0.95f, phase * 360f + i * 180f,
                )
            }
            drawStar4(Offset(u * 0.35f, -u * 0.5f), u * 0.46f, soft, 0.85f, phase * 180f)
            drawStar4(Offset(w - u * 0.35f, -u * 0.5f), u * 0.46f, soft, 0.85f, -phase * 180f)
        }
        ChatMotion.FATE_WHEEL -> {
            // Roda takdir: dua roda gigi astrolabe di sudut atas berputar
            // BERLAWANAN arah saling mengunci, dihubungkan rantai cahaya
            // yang berjalan di tepi atas; pendulum permata berayun di
            // bawah balon. Bahasa geraknya mekanik jam — bukan orbit bebas.
            val gearY = -u * 0.52f
            val leftC = Offset(u * 0.18f, gearY)
            val rightC = Offset(w - u * 0.18f, gearY)
            // Rantai penghubung: garis putus-putus yang mengalir.
            drawLine(
                a.copy(alpha = 0.75f), leftC, rightC,
                strokeWidth = 2.6f, cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(u * 0.42f, u * 0.3f), -phase * u * 14f,
                ),
            )
            drawGear(leftC, u * 0.95f, a, soft, phase * 720f, handDeg = phase * 1080f)
            drawGear(rightC, u * 0.95f, a, soft, -phase * 720f + 20f, handDeg = null)
            // Pendulum di bawah tengah balon.
            val pivot = Offset(w / 2f, h + u * 0.06f)
            val swing = sin(phase * 6f * PI.toFloat())
            val angRad = swing * 0.66f
            val rodLen = u * 0.85f
            val bobPos = pivot + Offset(sin(angRad) * rodLen, cos(angRad) * rodLen)
            // Tanda tick jalur ayunan.
            for (i in -2..2) {
                val tickAng = i * 0.33f
                val tickP = pivot + Offset(sin(tickAng) * rodLen, cos(tickAng) * rodLen)
                drawCircle(a.copy(alpha = 0.4f), u * 0.09f, tickP)
            }
            drawLine(soft.copy(alpha = 0.9f), pivot, bobPos, strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawCircle(a.copy(alpha = 0.25f), u * 0.58f, bobPos)
            drawGem(bobPos, u * 0.38f, a, 0.98f, swing * 26f)
            // Kilau meletup di ujung ayunan.
            val extreme = ((abs(swing) - 0.82f) / 0.18f).coerceIn(0f, 1f)
            if (extreme > 0f) {
                drawStar4(bobPos, u * (0.3f + extreme * 0.45f), Color.White, extreme, phase * 180f)
            }
            drawStar4(Offset(u * 0.3f, h + u * 0.5f), u * 0.42f, soft, 0.8f, phase * 180f)
            drawStar4(Offset(w - u * 0.3f, h + u * 0.5f), u * 0.42f, soft, 0.8f, -phase * 180f)
        }
        ChatMotion.IMPERIAL_KOI -> {
            // Koi kaisar: sepasang koi (merah & putih-emas) berkejaran
            // mengelilingi perimeter balon, badan meliuk dan ekor
            // mengibas mengikuti arah renang; riak air mengembang di
            // sudut-sudut, gelembung kecil naik di sisi. Bahasa geraknya
            // renang melingkar organik — bukan benda kaku di perimeter.
            val corners = listOf(
                Offset(-u * 0.45f, -u * 0.45f), Offset(w + u * 0.45f, -u * 0.45f),
                Offset(w + u * 0.45f, h + u * 0.45f), Offset(-u * 0.45f, h + u * 0.45f),
            )
            for ((ci, corner) in corners.withIndex()) {
                val ring = fract(phase * 2f + ci * 0.25f)
                drawCircle(
                    a.copy(alpha = (1f - ring) * 0.5f), u * (0.3f + ring * 0.85f),
                    corner, style = Stroke(width = 2f),
                )
            }
            for (i in 0 until 4) {
                val rise = fract(phase * 2f + hash01(i, 40))
                val sideX = if (i % 2 == 0) -u * 0.62f else w + u * 0.62f
                drawBubbleRing(
                    Offset(sideX, h + u * 0.4f - rise * (h + 1.8f * u)),
                    u * (0.26f + hash01(i, 41) * 0.24f), soft, (1f - rise) * 0.75f + 0.1f,
                )
            }
            val speed = if (mini) 2f else 1f
            for (k in 0 until 2) {
                val t = fract(phase * speed + k * 0.5f)
                val p = perimeterPoint(w, h, t)
                // Arah renang dari tali busur titik sebelum-sesudah:
                // belokan di sudut balon jadi mulus, tidak menyentak.
                val behind = perimeterPoint(w, h, t - 0.03f)
                val ahead = perimeterPoint(w, h, t + 0.03f)
                var tx = ahead.x - behind.x
                var ty = ahead.y - behind.y
                val tLen = sqrt(tx * tx + ty * ty).toFloat().coerceAtLeast(0.001f)
                tx /= tLen
                ty /= tLen
                // Normal keluar menjauhi pusat balon: koi berenang di
                // luar tepi, badannya tidak menutupi teks.
                var nx = -ty
                var ny = tx
                if (nx * (p.x - w / 2f) + ny * (p.y - h / 2f) < 0f) {
                    nx = -nx
                    ny = -ny
                }
                val pos = p + Offset(nx * u * 0.66f, ny * u * 0.66f)
                val angleDeg = atan2(ty, tx).toFloat() * 180f / PI.toFloat()
                if (k == 0) {
                    drawKoi(
                        pos, u, Color(0xFFFF6B4A), Color(0xFFFFB35C), Color.White,
                        angleDeg, phase * 14f,
                    )
                } else {
                    drawKoi(
                        pos, u, Color(0xFFF5EFE0), Color(0xFFFFD97A), Color(0xFFFF6B4A),
                        angleDeg, phase * 14f + 0.5f,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Gerakan gabungan yang dipakai beberapa gaya puncak
// ---------------------------------------------------------------------------

private fun DrawScope.twinkleField(
    a: Color, soft: Color, phase: Float, u: Float, count: Int, seed: Int,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val p = perimeterPoint(w, h, hash01(i, seed))
        val out = Offset(
            (p.x - w / 2f).coerceIn(-1f, 1f) * u * 0.6f,
            (p.y - h / 2f).coerceIn(-1f, 1f) * u * 0.6f,
        )
        val tw = 0.45f + 0.55f * abs(sin((phase * 5f + i * 1.61f) * PI.toFloat()))
        drawStar4(p + out, u * 0.55f * tw, if (i % 2 == 0) a else soft, tw, phase * 180f + i * 40f)
    }
}

private fun DrawScope.embersRise(a: Color, phase: Float, u: Float, count: Int, seed: Int) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val rise = fract(phase * (1f + (i % 2)) + hash01(i, seed + 1))
        val x = hash01(i, seed + 2) * w + sin((phase * 6f + i * 2.4f) * PI.toFloat()) * u * 0.35f
        val y = h + u * 0.4f - rise * (h + 2.4f * u)
        // Bara hanya di jalur tepi atas/bawah supaya tidak menutupi teks:
        // yang melintasi badan balon dibuat sangat tipis.
        val overBody = y in 0f..h && x in u..(w - u)
        drawCircle(
            a.copy(alpha = (1f - rise) * if (overBody) 0.22f else 0.9f),
            u * (0.1f + hash01(i, seed + 3) * 0.12f), Offset(x, y),
        )
    }
}

private fun DrawScope.sparkleFall(
    a: Color, soft: Color, phase: Float, u: Float, count: Int, seed: Int,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val fall = fract(phase * 1f + hash01(i, seed))
        val sideX = if (i % 2 == 0) -u * 0.6f else w + u * 0.6f
        val x = if (i % 3 == 0) hash01(i, seed + 1) * w else sideX
        val y = -u * 1.2f + fall * (h + 2.2f * u)
        val overBody = y in 0f..h && x in u..(w - u)
        drawStar4(
            Offset(x, y), u * 0.42f, if (i % 2 == 0) a else soft,
            (1f - fall * 0.4f) * if (overBody) 0.25f else 0.95f,
            phase * 180f + i * 50f,
        )
    }
}

private fun DrawScope.rainFall(
    a: Color, soft: Color, phase: Float, u: Float, count: Int, seed: Int,
) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val fall = fract(phase * 4f + hash01(i, seed))
        val sideX = if (i % 2 == 0) -u * (0.35f + hash01(i, seed + 1) * 0.7f)
        else w + u * (0.35f + hash01(i, seed + 1) * 0.7f)
        val x = if (i % 4 == 0) hash01(i, seed + 2) * w else sideX
        val y = -u * 1.4f + fall * (h + 2.6f * u)
        val overBody = y in 0f..h && x in u..(w - u)
        drawLine(
            (if (i % 2 == 0) a else soft).copy(alpha = if (overBody) 0.18f else 0.8f),
            Offset(x, y), Offset(x - u * 0.22f, y + u * 0.72f),
            strokeWidth = 2f, cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.flamesTop(
    a: Color, soft: Color, phase: Float, u: Float, count: Int, seed: Int,
) {
    val w = size.width
    for (i in 0 until count) {
        val x = (i + 0.5f) / count * w
        val flick = 0.72f + 0.4f * sin((phase * 9f + i * 1.93f) * PI.toFloat()) +
            0.16f * sin((phase * 15f + i * 3.1f) * PI.toFloat())
        val lean = sin((phase * 5f + i * 1.3f) * PI.toFloat()) * u * 0.22f
        drawFlame(Offset(x, u * 0.12f), u * 0.66f, u * 1.25f * flick, a, 0.95f, lean)
        drawFlame(
            Offset(x, u * 0.12f), u * 0.36f, u * 0.72f * flick,
            soft, 0.9f, lean * 0.6f,
        )
    }
}

private fun DrawScope.lightningStrikes(
    a: Color, soft: Color, phase: Float, u: Float, count: Int, seed: Int,
) {
    val w = size.width
    for (i in 0 until count) {
        val cycle = fract(phase * 3f + hash01(i, seed))
        if (cycle > 0.22f) continue
        val flash = 1f - cycle / 0.22f
        val x = (0.14f + hash01(i, seed + 1) * 0.72f) * w
        drawBoltJagged(Offset(x, -u * 2.3f), u * 2.35f, a, flash, seed + i * 7)
        drawCircle(soft.copy(alpha = flash * 0.35f), u * 1.15f, Offset(x, -u * 0.2f))
    }
}

private fun DrawScope.wingsBoth(a: Color, phase: Float, u: Float, flapSpeed: Float) {
    val w = size.width
    val h = size.height
    val flap = sin(phase * flapSpeed * 2f * PI.toFloat())
    drawWingSide(Offset(u * 0.25f, h * 0.4f), -1f, u, a, 0.92f, flap)
    drawWingSide(Offset(w - u * 0.25f, h * 0.4f), 1f, u, a, 0.92f, flap)
}

/** Naga melintas di atas balon: badan bergelombang, sayap mengepak. */
private fun DrawScope.dragonTraverse(
    a: Color, soft: Color, phase: Float, u: Float, dir: Float, speed: Float,
) {
    val w = size.width
    val seg = u * 0.62f
    val segments = 15
    val bodyLen = seg * segments
    val t = fract(phase * speed)
    val headX = if (dir > 0) lerpF(-bodyLen * 0.4f, w + bodyLen, t)
    else lerpF(w + bodyLen * 0.4f, -bodyLen, t)
    val baseY = -u * 1.05f - sin(t * PI.toFloat()) * u * 0.75f
    val wavePhase = phase * 26f * PI.toFloat()
    // Badan: lingkaran menyusut dari kepala ke ekor (sisik terbaca).
    for (i in segments downTo 0) {
        val x = headX - dir * i * seg
        val y = baseY + sin(wavePhase - i * 0.72f) * u * 0.34f + i * u * 0.035f
        val r = u * (0.52f - i * 0.026f).coerceAtLeast(0.1f)
        drawCircle(if (i % 3 == 0) soft else a, r, Offset(x, y))
        if (i % 2 == 0 && i > 0) {
            // Sirip punggung kecil.
            val fin = Path().apply {
                moveTo(x - r * 0.7f, y - r * 0.6f)
                lineTo(x, y - r * 1.9f)
                lineTo(x + r * 0.7f, y - r * 0.6f)
                close()
            }
            drawPath(fin, soft.copy(alpha = 0.85f))
        }
    }
    // Sayap di dekat kepala, mengepak.
    val wingBase = Offset(
        headX - dir * seg * 3.2f,
        baseY + sin(wavePhase - 3.2f * 0.72f) * u * 0.34f - u * 0.3f,
    )
    val flap = sin(phase * 14f * PI.toFloat())
    val wing = Path().apply {
        moveTo(wingBase.x, wingBase.y)
        quadraticBezierTo(
            wingBase.x - dir * u * 1.5f, wingBase.y - u * (1.7f + flap * 0.7f),
            wingBase.x - dir * u * 2.7f, wingBase.y - u * (0.7f + flap * 0.9f),
        )
        quadraticBezierTo(
            wingBase.x - dir * u * 1.4f, wingBase.y - u * 0.25f,
            wingBase.x - dir * u * 0.4f, wingBase.y + u * 0.35f,
        )
        close()
    }
    drawPath(wing, a.copy(alpha = 0.88f))
    drawPath(wing, soft.copy(alpha = 0.35f), style = Stroke(width = 1.6f))
    // Kepala: moncong, tanduk, mata menyala.
    val headY = baseY + sin(wavePhase) * u * 0.34f
    val head = Offset(headX, headY)
    val snout = Path().apply {
        moveTo(head.x - dir * u * 0.35f, head.y - u * 0.5f)
        lineTo(head.x + dir * u * 1.05f, head.y - u * 0.08f)
        lineTo(head.x + dir * u * 0.8f, head.y + u * 0.38f)
        lineTo(head.x - dir * u * 0.35f, head.y + u * 0.5f)
        close()
    }
    drawPath(snout, a)
    drawLine(
        soft, head + Offset(-dir * u * 0.2f, -u * 0.45f),
        head + Offset(-dir * u * 0.95f, -u * 1.15f),
        strokeWidth = 2.8f, cap = StrokeCap.Round,
    )
    drawLine(
        soft, head + Offset(dir * u * 0.15f, -u * 0.5f),
        head + Offset(-dir * u * 0.45f, -u * 1.3f),
        strokeWidth = 2.4f, cap = StrokeCap.Round,
    )
    drawCircle(Color.White, u * 0.17f, head + Offset(dir * u * 0.32f, -u * 0.18f))
    // Semburan napas kecil di depan moncong.
    val breath = 0.5f + 0.5f * sin(phase * 12f * PI.toFloat())
    drawCircle(
        soft.copy(alpha = 0.35f + breath * 0.4f), u * (0.22f + breath * 0.2f),
        head + Offset(dir * u * 1.45f, u * 0.12f),
    )
}

// ---------------------------------------------------------------------------
// Bentuk ornamen dasar
// ---------------------------------------------------------------------------

private fun DrawScope.drawStar4(
    center: Offset, r: Float, color: Color, alpha: Float, rotDeg: Float,
) {
    if (r <= 0f || alpha <= 0.01f) return
    rotate(rotDeg, center) {
        val path = Path()
        for (i in 0 until 8) {
            val ang = -PI / 2 + i * PI / 4
            val rad = if (i % 2 == 0) r else r * 0.3f
            val x = center.x + (cos(ang) * rad).toFloat()
            val y = center.y + (sin(ang) * rad).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
    }
}

private fun DrawScope.drawPetal(
    center: Offset, r: Float, rotDeg: Float, color: Color, alpha: Float,
) {
    rotate(rotDeg, center) {
        val path = Path().apply {
            moveTo(center.x, center.y - r)
            quadraticBezierTo(center.x + r * 0.85f, center.y - r * 0.25f, center.x, center.y + r)
            quadraticBezierTo(center.x - r * 0.85f, center.y - r * 0.25f, center.x, center.y - r)
            close()
        }
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
        drawLine(
            Color.White.copy(alpha = alpha * 0.55f),
            Offset(center.x, center.y - r * 0.7f), Offset(center.x, center.y + r * 0.7f),
            strokeWidth = 1.4f,
        )
    }
}

private fun DrawScope.drawLeaf(
    center: Offset, r: Float, rotDeg: Float, color: Color, alpha: Float,
) {
    rotate(rotDeg, center) {
        val path = Path().apply {
            moveTo(center.x, center.y - r)
            quadraticBezierTo(center.x + r * 0.95f, center.y - r * 0.1f, center.x, center.y + r)
            quadraticBezierTo(center.x - r * 0.95f, center.y - r * 0.1f, center.x, center.y - r)
            close()
        }
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
        drawLine(
            Color.White.copy(alpha = alpha * 0.6f),
            Offset(center.x, center.y - r * 0.85f), Offset(center.x, center.y + r * 1.15f),
            strokeWidth = 1.5f, cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawHeart(center: Offset, r: Float, color: Color, alpha: Float) {
    val c = color.copy(alpha = alpha.coerceIn(0f, 1f))
    drawCircle(c, r * 0.52f, Offset(center.x - r * 0.42f, center.y - r * 0.28f))
    drawCircle(c, r * 0.52f, Offset(center.x + r * 0.42f, center.y - r * 0.28f))
    val path = Path().apply {
        moveTo(center.x - r * 0.92f, center.y - r * 0.08f)
        lineTo(center.x + r * 0.92f, center.y - r * 0.08f)
        lineTo(center.x, center.y + r)
        close()
    }
    drawPath(path, c)
    drawCircle(
        Color.White.copy(alpha = alpha * 0.7f), r * 0.18f,
        Offset(center.x - r * 0.42f, center.y - r * 0.42f),
    )
}

private fun DrawScope.drawBubbleRing(center: Offset, r: Float, color: Color, alpha: Float) {
    drawCircle(color.copy(alpha = alpha * 0.28f), r, center)
    drawCircle(color.copy(alpha = alpha.coerceIn(0f, 1f)), r, center, style = Stroke(width = 1.8f))
    drawCircle(
        Color.White.copy(alpha = alpha * 0.9f), r * 0.24f,
        Offset(center.x - r * 0.32f, center.y - r * 0.36f),
    )
}

private fun DrawScope.drawFlame(
    base: Offset, width: Float, height: Float, color: Color, alpha: Float,
    lean: Float, flip: Boolean = false,
) {
    val dirY = if (flip) 1f else -1f
    val tip = Offset(base.x + lean, base.y + dirY * height)
    val path = Path().apply {
        moveTo(base.x - width * 0.5f, base.y)
        quadraticBezierTo(
            base.x - width * 0.62f, base.y + dirY * height * 0.45f,
            tip.x, tip.y,
        )
        quadraticBezierTo(
            base.x + width * 0.62f, base.y + dirY * height * 0.45f,
            base.x + width * 0.5f, base.y,
        )
        quadraticBezierTo(base.x, base.y - dirY * height * 0.16f, base.x - width * 0.5f, base.y)
        close()
    }
    drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
}

private fun DrawScope.drawTorch(
    center: Offset, u: Float, a: Color, soft: Color, phase: Float,
) {
    // Gagang obor + api besar berdenyut di atasnya.
    drawLine(
        soft.copy(alpha = 0.9f),
        center + Offset(0f, u * 0.55f), center + Offset(0f, u * 1.55f),
        strokeWidth = u * 0.34f, cap = StrokeCap.Round,
    )
    val flick = 0.85f + 0.3f * sin((phase * 10f) * PI.toFloat()) +
        0.12f * sin((phase * 17f) * PI.toFloat())
    val lean = sin(phase * 6f * PI.toFloat()) * u * 0.2f
    drawCircle(a.copy(alpha = 0.22f), u * 1.25f * flick, center - Offset(0f, u * 0.55f))
    drawFlame(center + Offset(0f, u * 0.6f), u * 1.05f, u * 1.85f * flick, a, 0.96f, lean)
    drawFlame(center + Offset(0f, u * 0.6f), u * 0.58f, u * 1.1f * flick, soft, 0.95f, lean * 0.6f)
    drawCircle(Color.White.copy(alpha = 0.9f), u * 0.2f, center + Offset(lean * 0.4f, -u * 0.15f))
}

private fun DrawScope.drawBoltJagged(
    top: Offset, len: Float, color: Color, alpha: Float, seed: Int,
) {
    val pts = mutableListOf(top)
    var x = top.x
    val steps = 5
    for (i in 1..steps) {
        x += (hash01(i, seed) - 0.5f) * len * 0.34f
        pts.add(Offset(x, top.y + len * i / steps))
    }
    for (pass in 0..1) {
        val width = if (pass == 0) 7f else 2.8f
        val col = if (pass == 0) color.copy(alpha = alpha * 0.3f)
        else Color.White.copy(alpha = alpha)
        for (i in 0 until pts.size - 1) {
            drawLine(col, pts[i], pts[i + 1], strokeWidth = width, cap = StrokeCap.Round)
        }
    }
    // Cabang kecil di tengah sambaran.
    val mid = pts[2]
    drawLine(
        color.copy(alpha = alpha * 0.85f), mid,
        mid + Offset(len * 0.22f, len * 0.24f),
        strokeWidth = 2f, cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawCrystal(center: Offset, r: Float, color: Color, alpha: Float) {
    val c = color.copy(alpha = alpha.coerceIn(0f, 1f))
    val shards = listOf(-0.62f to 0.72f, 0f to 1.15f, 0.62f to 0.8f)
    for ((dx, hgt) in shards) {
        val baseX = center.x + dx * r
        val path = Path().apply {
            moveTo(baseX - r * 0.3f, center.y + r * 0.55f)
            lineTo(baseX, center.y - r * hgt)
            lineTo(baseX + r * 0.3f, center.y + r * 0.55f)
            close()
        }
        drawPath(path, c)
        drawLine(
            Color.White.copy(alpha = alpha * 0.75f),
            Offset(baseX, center.y - r * hgt), Offset(baseX, center.y + r * 0.5f),
            strokeWidth = 1.4f,
        )
    }
}

private fun DrawScope.drawSnow(
    center: Offset, r: Float, color: Color, alpha: Float, rotDeg: Float,
) {
    rotate(rotDeg, center) {
        for (i in 0 until 3) {
            val ang = i * PI.toFloat() / 3f
            val d = Offset(cos(ang) * r, sin(ang) * r)
            drawLine(
                color.copy(alpha = alpha.coerceIn(0f, 1f)),
                center - d, center + d, strokeWidth = 1.8f, cap = StrokeCap.Round,
            )
        }
        drawCircle(color.copy(alpha = alpha.coerceIn(0f, 1f)), r * 0.22f, center)
    }
}

private fun DrawScope.drawNote(
    center: Offset, r: Float, color: Color, alpha: Float, rotDeg: Float,
) {
    val c = color.copy(alpha = alpha.coerceIn(0f, 1f))
    rotate(rotDeg, center) {
        drawOval(
            c, topLeft = Offset(center.x - r * 0.72f, center.y + r * 0.28f),
            size = Size(r * 0.95f, r * 0.68f),
        )
        drawLine(
            c, Offset(center.x + r * 0.2f, center.y + r * 0.55f),
            Offset(center.x + r * 0.2f, center.y - r * 1.05f),
            strokeWidth = 2.6f, cap = StrokeCap.Round,
        )
        val flag = Path().apply {
            moveTo(center.x + r * 0.2f, center.y - r * 1.05f)
            quadraticBezierTo(
                center.x + r * 0.95f, center.y - r * 0.8f,
                center.x + r * 0.8f, center.y - r * 0.1f,
            )
            quadraticBezierTo(
                center.x + r * 0.5f, center.y - r * 0.55f,
                center.x + r * 0.2f, center.y - r * 0.45f,
            )
            close()
        }
        drawPath(flag, c)
    }
}

private fun DrawScope.drawFlower(
    center: Offset, r: Float, bloom: Float, color: Color, rotDeg: Float,
) {
    for (i in 0 until 5) {
        val ang = i * 2f * PI.toFloat() / 5f + rotDeg * PI.toFloat() / 180f
        val dist = r * 0.58f * bloom
        drawPetal(
            center + Offset(cos(ang) * dist, sin(ang) * dist),
            r * 0.52f * (0.7f + bloom * 0.3f),
            rotDeg + i * 72f + 90f, color, 0.92f,
        )
    }
    drawCircle(Color.White.copy(alpha = 0.95f), r * 0.3f, center)
    drawCircle(color, r * 0.16f, center)
}

private fun DrawScope.drawGem(
    center: Offset, r: Float, color: Color, alpha: Float, rotDeg: Float,
) {
    rotate(rotDeg, center) {
        val path = Path().apply {
            moveTo(center.x, center.y - r)
            lineTo(center.x + r * 0.82f, center.y - r * 0.18f)
            lineTo(center.x, center.y + r)
            lineTo(center.x - r * 0.82f, center.y - r * 0.18f)
            close()
        }
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
        drawLine(
            Color.White.copy(alpha = alpha * 0.85f),
            Offset(center.x - r * 0.82f, center.y - r * 0.18f),
            Offset(center.x + r * 0.82f, center.y - r * 0.18f),
            strokeWidth = 1.6f,
        )
        drawLine(
            Color.White.copy(alpha = alpha * 0.5f),
            Offset(center.x, center.y - r), Offset(center.x, center.y + r),
            strokeWidth = 1.2f,
        )
    }
}

private fun DrawScope.drawCrown(center: Offset, r: Float, color: Color, alpha: Float) {
    val c = color.copy(alpha = alpha.coerceIn(0f, 1f))
    val path = Path().apply {
        moveTo(center.x - r, center.y + r * 0.62f)
        lineTo(center.x - r * 0.88f, center.y - r * 0.58f)
        lineTo(center.x - r * 0.32f, center.y + r * 0.02f)
        lineTo(center.x, center.y - r * 0.92f)
        lineTo(center.x + r * 0.32f, center.y + r * 0.02f)
        lineTo(center.x + r * 0.88f, center.y - r * 0.58f)
        lineTo(center.x + r, center.y + r * 0.62f)
        close()
    }
    drawPath(path, c)
    drawRoundRect(
        Color.White.copy(alpha = alpha * 0.55f),
        topLeft = Offset(center.x - r, center.y + r * 0.62f),
        size = Size(r * 2f, r * 0.24f),
        cornerRadius = CornerRadius(r * 0.12f),
    )
    drawCircle(Color.White.copy(alpha = alpha), r * 0.17f, Offset(center.x, center.y + r * 0.28f))
    drawCircle(c, r * 0.15f, Offset(center.x - r * 0.88f, center.y - r * 0.72f))
    drawCircle(c, r * 0.17f, Offset(center.x, center.y - r * 1.05f))
    drawCircle(c, r * 0.15f, Offset(center.x + r * 0.88f, center.y - r * 0.72f))
}

private fun DrawScope.drawCoin(center: Offset, r: Float, color: Color, spinPhase: Float) {
    val squish = abs(cos(spinPhase * PI.toFloat())).coerceAtLeast(0.16f)
    drawOval(
        color.copy(alpha = 0.95f),
        topLeft = Offset(center.x - r * squish, center.y - r),
        size = Size(r * 2f * squish, r * 2f),
    )
    drawOval(
        Color.White.copy(alpha = 0.65f),
        topLeft = Offset(center.x - r * 0.62f * squish, center.y - r * 0.62f),
        size = Size(r * 1.24f * squish, r * 1.24f),
        style = Stroke(width = 1.6f),
    )
}

private fun DrawScope.drawTriangle(
    center: Offset, r: Float, rotDeg: Float, color: Color, alpha: Float,
) {
    rotate(rotDeg, center) {
        val path = Path().apply {
            moveTo(center.x, center.y - r)
            lineTo(center.x + r * 0.9f, center.y + r * 0.72f)
            lineTo(center.x - r * 0.9f, center.y + r * 0.72f)
            close()
        }
        drawPath(path, color.copy(alpha = alpha * 0.4f))
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)), style = Stroke(width = 2.4f))
        drawCircle(Color.White.copy(alpha = alpha), r * 0.16f, center)
    }
}

private fun DrawScope.drawTendril(
    anchor: Offset, u: Float, dir: Float, color: Color, phase: Float,
) {
    // Spiral sulur yang menggulung-membuka mengikuti fase.
    val path = Path()
    val steps = 26
    val grow = 0.72f + 0.28f * sin(phase * 4f * PI.toFloat())
    for (i in 0..steps) {
        val t = i.toFloat() / steps
        val ang = t * 3.4f * PI.toFloat() * grow
        val rad = u * (0.15f + t * 0.95f)
        val x = anchor.x + dir * cos(ang) * rad
        val y = anchor.y - sin(ang) * rad * 0.72f - t * u * 0.35f
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
        path, color.copy(alpha = 0.9f),
        style = Stroke(width = 2.4f, cap = StrokeCap.Round),
    )
    drawLeaf(anchor + Offset(dir * u * 0.9f, -u * 0.75f), u * 0.5f, dir * 38f, color, 0.95f)
}

private fun DrawScope.drawSprig(
    base: Offset, dir: Float, u: Float, a: Color, soft: Color, phase: Float,
) {
    val sway = sin(phase * 4f * PI.toFloat()) * u * 0.35f
    val top = base + Offset(dir * u * 0.55f + sway, -u * 2.1f)
    val stem = Path().apply {
        moveTo(base.x, base.y)
        quadraticBezierTo(base.x + dir * u * 0.15f, base.y - u * 1.1f, top.x, top.y)
    }
    drawPath(stem, soft.copy(alpha = 0.75f), style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    for (i in 0 until 5) {
        val t = 0.35f + i * 0.16f
        val p = Offset(
            lerpF(base.x, top.x, t) + (if (i % 2 == 0) -1f else 1f) * u * 0.24f,
            lerpF(base.y, top.y, t),
        )
        drawCircle((if (i % 2 == 0) a else soft).copy(alpha = 0.95f), u * (0.3f - i * 0.025f), p)
    }
    drawCircle(a, u * 0.34f, top)
}

private fun DrawScope.drawButterfly(center: Offset, u: Float, color: Color, flapPhase: Float) {
    val flap = abs(sin(flapPhase * PI.toFloat()))
    val wingW = u * (0.35f + flap * 0.75f)
    for (dir in listOf(-1f, 1f)) {
        rotate(dir * -24f, center) {
            drawOval(
                color.copy(alpha = 0.92f),
                topLeft = Offset(
                    if (dir < 0) center.x - wingW else center.x,
                    center.y - u * 0.72f,
                ),
                size = Size(wingW, u * 0.95f),
            )
            drawOval(
                color.copy(alpha = 0.7f),
                topLeft = Offset(
                    if (dir < 0) center.x - wingW * 0.8f else center.x,
                    center.y + u * 0.05f,
                ),
                size = Size(wingW * 0.8f, u * 0.7f),
            )
        }
    }
    drawLine(
        Color.White.copy(alpha = 0.95f),
        center + Offset(0f, -u * 0.55f), center + Offset(0f, u * 0.65f),
        strokeWidth = 2.6f, cap = StrokeCap.Round,
    )
    drawLine(
        color, center + Offset(0f, -u * 0.55f),
        center + Offset(-u * 0.42f, -u * 1.05f),
        strokeWidth = 1.6f, cap = StrokeCap.Round,
    )
    drawLine(
        color, center + Offset(0f, -u * 0.55f),
        center + Offset(u * 0.42f, -u * 1.05f),
        strokeWidth = 1.6f, cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawWingSide(
    anchor: Offset, dir: Float, u: Float, color: Color, alpha: Float, flap: Float,
) {
    // Sayap berbulu: tiga lapis bulu mengepak mengikuti flap -1..1.
    for (feather in 0..3) {
        val len = u * (3.1f - feather * 0.42f)
        val lift = flap * u * (0.55f - feather * 0.09f)
        val y = anchor.y + feather * u * 0.42f
        val path = Path().apply {
            moveTo(anchor.x, y)
            quadraticBezierTo(
                anchor.x + dir * len * 0.55f, y - u * (0.95f - feather * 0.14f) - lift,
                anchor.x + dir * len, y - u * 0.15f - lift * 1.25f,
            )
            quadraticBezierTo(
                anchor.x + dir * len * 0.5f, y + u * 0.34f - lift * 0.5f,
                anchor.x, y + u * 0.46f,
            )
            close()
        }
        drawPath(path, color.copy(alpha = (alpha - feather * 0.15f).coerceIn(0.2f, 1f)))
    }
}

/** Pedang vertikal: ujung di [tip], bilah naik ke gagang + permata pommel. */
private fun DrawScope.drawCelestialBlade(
    tip: Offset, u: Float, a: Color, soft: Color, glow: Float,
) {
    val gold = Color(0xFFFFD97A)
    if (glow > 0.02f) {
        drawCircle(a.copy(alpha = 0.3f * glow), u * 0.85f, tip)
    }
    // Bilah: runcing di ujung, melebar ke pangkal.
    val guardY = tip.y - u * 1.05f
    val blade = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - u * 0.3f, tip.y - u * 0.72f)
        lineTo(tip.x - u * 0.16f, guardY)
        lineTo(tip.x + u * 0.16f, guardY)
        lineTo(tip.x + u * 0.3f, tip.y - u * 0.72f)
        close()
    }
    drawPath(blade, soft.copy(alpha = 0.96f))
    drawPath(blade, a.copy(alpha = 0.9f), style = Stroke(width = 1.8f))
    // Tulang tengah bilah menyala makin terang saat menghujam.
    drawLine(
        a.copy(alpha = 0.55f + glow * 0.45f),
        Offset(tip.x, tip.y - u * 0.08f), Offset(tip.x, guardY + u * 0.04f),
        strokeWidth = 2.2f + glow * 1.6f, cap = StrokeCap.Round,
    )
    // Pelindung tangan emas melengkung + ujung permata.
    val guard = Path().apply {
        moveTo(tip.x - u * 0.82f, guardY - u * 0.16f)
        quadraticBezierTo(tip.x, guardY + u * 0.22f, tip.x + u * 0.82f, guardY - u * 0.16f)
        quadraticBezierTo(tip.x, guardY - u * 0.05f, tip.x - u * 0.82f, guardY - u * 0.16f)
        close()
    }
    drawPath(guard, gold.copy(alpha = 0.97f))
    drawCircle(a, u * 0.14f, Offset(tip.x - u * 0.82f, guardY - u * 0.16f))
    drawCircle(a, u * 0.14f, Offset(tip.x + u * 0.82f, guardY - u * 0.16f))
    // Gagang + pommel permata.
    drawLine(
        gold.copy(alpha = 0.95f),
        Offset(tip.x, guardY - u * 0.08f), Offset(tip.x, guardY - u * 0.42f),
        strokeWidth = u * 0.3f, cap = StrokeCap.Round,
    )
    drawGem(Offset(tip.x, guardY - u * 0.62f), u * 0.3f, a, 0.98f, 0f)
}

/**
 * Roda gigi astrolabe: gigi mengelilingi rim, jari-jari berputar searah
 * gigi; [handDeg] non-null = jarum jam menyapu di wajah roda.
 */
private fun DrawScope.drawGear(
    center: Offset, r: Float, a: Color, soft: Color, rotDeg: Float, handDeg: Float?,
) {
    val teeth = 9
    for (i in 0 until teeth) {
        val ang = (rotDeg + i * 360f / teeth) * PI.toFloat() / 180f
        drawLine(
            a.copy(alpha = 0.95f),
            center + Offset(cos(ang) * r * 0.68f, sin(ang) * r * 0.68f),
            center + Offset(cos(ang) * r, sin(ang) * r),
            strokeWidth = r * 0.34f, cap = StrokeCap.Round,
        )
    }
    drawCircle(Color(0xFF0A2018).copy(alpha = 0.92f), r * 0.78f, center)
    drawCircle(a.copy(alpha = 0.95f), r * 0.78f, center, style = Stroke(width = 2.6f))
    drawCircle(soft.copy(alpha = 0.55f), r * 0.52f, center, style = Stroke(width = 1.6f))
    for (i in 0 until 3) {
        val ang = (rotDeg + i * 120f) * PI.toFloat() / 180f
        drawLine(
            soft.copy(alpha = 0.8f), center,
            center + Offset(cos(ang) * r * 0.72f, sin(ang) * r * 0.72f),
            strokeWidth = 2.2f, cap = StrokeCap.Round,
        )
    }
    if (handDeg != null) {
        val minute = (handDeg - 90f) * PI.toFloat() / 180f
        val hour = (handDeg / 12f - 90f) * PI.toFloat() / 180f
        drawLine(
            Color.White.copy(alpha = 0.95f), center,
            center + Offset(cos(minute) * r * 0.66f, sin(minute) * r * 0.66f),
            strokeWidth = 2.4f, cap = StrokeCap.Round,
        )
        drawLine(
            soft.copy(alpha = 0.95f), center,
            center + Offset(cos(hour) * r * 0.42f, sin(hour) * r * 0.42f),
            strokeWidth = 3f, cap = StrokeCap.Round,
        )
    }
    drawGem(center, r * 0.3f, a, 0.98f, rotDeg)
}

/**
 * Koi menghadap +x sebelum dirotasi [angleDeg] ke arah renang; ekor dan
 * badan meliuk mengikuti [wiggle] (dalam satuan fase PI).
 */
private fun DrawScope.drawKoi(
    center: Offset, u: Float, body: Color, fin: Color, spot: Color,
    angleDeg: Float, wiggle: Float,
) {
    rotate(angleDeg, center) {
        val tailSway = sin(wiggle * PI.toFloat()) * u * 0.24f
        // Sirip ekor kipas di belakang, mengibas melawan liukan badan.
        val tail = Path().apply {
            moveTo(center.x - u * 0.72f, center.y + tailSway * 0.35f)
            quadraticBezierTo(
                center.x - u * 1.25f, center.y - u * 0.62f + tailSway,
                center.x - u * 1.5f, center.y - u * 0.5f + tailSway,
            )
            quadraticBezierTo(
                center.x - u * 1.18f, center.y + tailSway,
                center.x - u * 1.5f, center.y + u * 0.5f + tailSway,
            )
            quadraticBezierTo(
                center.x - u * 1.25f, center.y + u * 0.62f + tailSway,
                center.x - u * 0.72f, center.y + tailSway * 0.35f,
            )
            close()
        }
        drawPath(tail, fin.copy(alpha = 0.82f))
        // Sirip samping.
        for (side in listOf(-1f, 1f)) {
            val finC = Offset(center.x + u * 0.08f, center.y + side * u * 0.46f)
            rotate(side * 32f, finC) {
                drawOval(
                    fin.copy(alpha = 0.78f),
                    topLeft = finC - Offset(u * 0.36f, u * 0.17f),
                    size = Size(u * 0.72f, u * 0.34f),
                )
            }
        }
        // Badan tetes air meliuk: kepala di +x, ekor menyempit ke -x.
        val bodyPath = Path().apply {
            moveTo(center.x + u * 0.98f, center.y)
            quadraticBezierTo(
                center.x + u * 0.25f, center.y - u * 0.54f,
                center.x - u * 0.78f, center.y + tailSway * 0.35f,
            )
            quadraticBezierTo(
                center.x + u * 0.25f, center.y + u * 0.54f,
                center.x + u * 0.98f, center.y,
            )
            close()
        }
        drawPath(bodyPath, body.copy(alpha = 0.97f))
        // Corak bercak khas koi + garis punggung.
        drawCircle(spot.copy(alpha = 0.9f), u * 0.24f, Offset(center.x + u * 0.34f, center.y - u * 0.14f))
        drawCircle(spot.copy(alpha = 0.85f), u * 0.17f, Offset(center.x - u * 0.28f, center.y + u * 0.16f))
        val spine = Path().apply {
            moveTo(center.x + u * 0.85f, center.y)
            quadraticBezierTo(
                center.x, center.y - tailSway * 0.4f,
                center.x - u * 0.72f, center.y + tailSway * 0.35f,
            )
        }
        drawPath(
            spine, fin.copy(alpha = 0.55f),
            style = Stroke(width = u * 0.16f, cap = StrokeCap.Round),
        )
        // Mata + kumis koi.
        drawCircle(Color.White, u * 0.15f, Offset(center.x + u * 0.64f, center.y - u * 0.2f))
        drawCircle(Color(0xFF14202A), u * 0.08f, Offset(center.x + u * 0.68f, center.y - u * 0.2f))
        for (side in listOf(-1f, 1f)) {
            val whisker = Path().apply {
                moveTo(center.x + u * 0.92f, center.y + side * u * 0.14f)
                quadraticBezierTo(
                    center.x + u * 1.22f, center.y + side * u * 0.3f,
                    center.x + u * 1.3f, center.y + side * u * 0.52f,
                )
            }
            drawPath(
                whisker, fin.copy(alpha = 0.9f),
                style = Stroke(width = 1.8f, cap = StrokeCap.Round),
            )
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

            // Pratinjau percakapan. Padding dalam lega (terutama atas dan
            // kanan) supaya animasi khas gaya — naga melintas, petir
            // menyambar, sayap mengepak — terbaca penuh dan tidak
            // terpotong clip kartu pratinjau.
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp)) {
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
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth().padding(end = 10.dp)) {
                        Spacer(Modifier.weight(1f))
                        ChatBubbleSurface(style = selected, isOwn = true) {
                            Text(
                                "Lagi galau bareng, masuk ruangku yuk!",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // Balon teks pendek: bukti ornamen proporsional,
                    // tidak menelan balon kecil.
                    Row(Modifier.fillMaxWidth().padding(end = 10.dp)) {
                        Spacer(Modifier.weight(1f))
                        ChatBubbleSurface(style = selected, isOwn = true) {
                            Text(
                                "Siap!",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // Satu label, tinggi tetap, satu baris: berganti pilihan
                    // tidak pernah menumpuk dua teks (tanpa crossfade teks).
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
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
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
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
    // Tinggi item TETAP + teks satu baris ellipsis + ruang pratinjau
    // tetap: nama/syarat tidak pernah tumpang tindih antar baris grid,
    // dan ornamen mini-balon punya ruang sendiri tidak menimpa teks.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .height(128.dp)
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
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(66.dp),
            contentAlignment = Alignment.Center,
        ) {
            ChatBubbleSurface(style = style, isOwn = true) {
                Box(
                    Modifier
                        .width(46.dp)
                        .height(20.dp),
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
        Spacer(Modifier.height(4.dp))
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            Text(
                name,
                color = Color.White,
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Box(Modifier.height(15.dp), contentAlignment = Alignment.Center) {
            Text(
                requirement,
                color = DbMuted,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
