/**
 * Antidop Musik Project (C) 2026
 *
 * Border profil animasi ala avatar decoration: murni Canvas (tanpa gambar eksternal).
 * Desain: ring metalik bergradien sweep di LUAR foto profil (pusat ring 1,065R,
 * ada celah bersih dari tepi foto) + ornamen yang berakar di ring lalu menjorok
 * keluar ala avatar decoration Discord. Kanvas dekorasi 1,5x diameter foto.
 * Bagian dalam lingkaran tidak pernah diisi cakram/gradien/huruf — foto
 * pengguna selalu tampil apa adanya.
 *
 * Semua gerakan adalah fungsi fase p ∈ [0,1) dengan jumlah siklus bulat
 * (rotasi 360°·k·p, denyut sin(2π·k·p), partikel fract(k·p+offset) yang memudar
 * di kedua ujung hidupnya), sehingga loop menyambung mulus tanpa patahan.
 * Partikel dibatasi sedikit dan satu Path scratch dipakai ulang. Animasi digerakkan
 * rememberInfiniteTransition (profil/pratinjau tunggal) atau satu clock bersama
 * ~30fps (galeri picker, semua pratinjau bergerak); fase dibaca di fase draw saja
 * sehingga tidak ada rekomposisi per frame. Kanvas yang lebih besar dari footprint
 * layout-nya WAJIB memakai profileBorderOverflowSize: Modifier.size yang lebih
 * besar dari parent akan di-coerce Compose ke batas parent dan ring jatuh ke
 * dalam foto (akar bug border di dalam + tampak diam di build #48).
 */
package com.antidop.music.ui.component

import android.content.Context
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.antidop.music.utils.AppLocaleManager
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Katalog border + aturan unlock (id & struktur unlock TIDAK berubah: kompatibel data lama)
// ---------------------------------------------------------------------------------------------

class ProfileBorderDef(
    val id: String,
    val name: String,
    val tagline: String,
    val accent: Color,
    val minLevel: Int = 1,
    val minStreak: Int = 0,
    val developerOnly: Boolean = false,
    /** Durasi satu loop penuh (detik). */
    val periodSec: Float = 10f,
) {
    fun isUnlocked(level: Int, streakDays: Int, isDeveloper: Boolean): Boolean = when {
        developerOnly -> isDeveloper
        isDeveloper -> true
        else -> level >= minLevel && streakDays >= minStreak
    }

    fun requirementLabel(): String = when {
        developerOnly -> AppLocaleManager.localized("Developer only", "Khusus Developer")
        minStreak > 0 -> AppLocaleManager.localized("$minStreak-day streak", "Streak $minStreak hari")
        minLevel > 1 -> "Level $minLevel"
        id == ProfileBorders.NONE_ID -> AppLocaleManager.localized("No border", "Tanpa border")
        else -> AppLocaleManager.localized("Free", "Gratis")
    }
}

object ProfileBorders {
    const val NONE_ID = "none"
    const val DEVELOPER_ID = "antidop_prime"
    private const val DEFAULT_ID = "neon_orbit"

    val all: List<ProfileBorderDef> = listOf(
        ProfileBorderDef(NONE_ID, "Tanpa Border", "Polos, tanpa dekorasi", Color(0xFF94A3B8)),
        // --- Gratis sejak awal: minimalis premium, ring tipis bersih ---
        ProfileBorderDef("neon_orbit", "Neon Orbit", "Ring neon + satelit kecil berorbit", Color(0xFF22D3EE), periodSec = 8f),
        ProfileBorderDef("sakura", "Sakura Drift", "Ring rose-gold + kelopak melayang", Color(0xFFF2A7C3), periodSec = 10f),
        ProfileBorderDef("ocean", "Gelombang Laut", "Ring biru + ombak di busur bawah", Color(0xFF38BDF8), periodSec = 8f),
        // --- Hadiah level (makin tinggi makin berlapis & mewah) ---
        ProfileBorderDef("aurora", "Aurora Borealis", "Pita aurora bergelombang di busur atas", Color(0xFF34D399), minLevel = 2, periodSec = 10f),
        ProfileBorderDef("crystal", "Kristal Es", "Kristal faset menjulang di atas ring", Color(0xFF7DD3FC), minLevel = 3, periodSec = 9f),
        ProfileBorderDef("volt", "Petir Plasma", "Ring emas + petir di kedua sisi", Color(0xFFFACC15), minLevel = 4, periodSec = 7f),
        ProfileBorderDef("flame", "Api Membara", "Lidah api bergradien di busur bawah", Color(0xFFF97316), minLevel = 5, periodSec = 6f),
        ProfileBorderDef("lava", "Lava Magma", "Ring obsidian retak berpijar", Color(0xFFEF4444), minLevel = 6, periodSec = 9f),
        ProfileBorderDef("hologram", "Hologram Prism", "Ring hologram + sapuan pindaian", Color(0xFF67E8F9), minLevel = 7, periodSec = 8f),
        ProfileBorderDef("galaxy", "Galaksi Nebula", "Lengan spiral bintang + planet berorbit", Color(0xFFA78BFA), minLevel = 8, periodSec = 12f),
        ProfileBorderDef("dragon_gold", "Naga Emas", "Naga ramping melingkari ring ganda emas", Color(0xFFF59E0B), minLevel = 9, periodSec = 10f),
        ProfileBorderDef("crown_icon", "Mahkota Ikon", "Mahkota permata + sayap emas + laurel", Color(0xFFFBBF24), minLevel = 10, periodSec = 9f),
        // --- Hadiah streak harian ---
        ProfileBorderDef("fireflies", "Kunang-Kunang", "Cahaya kunang-kunang mengelilingi ring", Color(0xFFA3E635), minStreak = 3, periodSec = 9f),
        ProfileBorderDef("wings_silver", "Sayap Perak", "Sayap berlapis bulu perak di kedua sisi", Color(0xFFE2E8F0), minStreak = 7, periodSec = 8f),
        ProfileBorderDef("comet", "Hujan Komet", "Dua komet berekor cahaya berorbit", Color(0xFF93C5FD), minStreak = 14, periodSec = 8f),
        ProfileBorderDef("phoenix", "Phoenix Bangkit", "Sayap api phoenix + ekor membara", Color(0xFFFB923C), minStreak = 30, periodSec = 8f),
        ProfileBorderDef("celestial_dragon", "Naga Langit", "Naga langit mengejar mutiara + awan garis", Color(0xFF2DD4BF), minStreak = 100, periodSec = 11f),
        // --- Eksklusif developer ---
        ProfileBorderDef(
            DEVELOPER_ID, "Antidop Prime", "Hitam, emas & merah — mahkota + sayap gelap, khusus developer",
            Color(0xFFDC2626), developerOnly = true, periodSec = 9f,
        ),
    )

    fun byId(id: String?): ProfileBorderDef? = all.firstOrNull { it.id == id }

    /**
     * Border efektif yang ditampilkan. Pilihan tersimpan yang belum/sudah tidak
     * terbuka (streak reset, logout developer) jatuh ke border gratis, bukan
     * mengunci pengguna di border yang tidak berhak ia pakai.
     */
    fun resolve(selectedId: String?, level: Int, streakDays: Int, isDeveloper: Boolean): ProfileBorderDef {
        val selected = byId(selectedId)
        if (selected != null && selected.isUnlocked(level, streakDays, isDeveloper)) return selected
        if (selectedId == null && isDeveloper) return byId(DEVELOPER_ID)!!
        return byId(DEFAULT_ID)!!
    }
}

/** Persistensi pilihan border (SharedPreferences, pola yang sama seperti RateLimiter/tools). */
object ProfileBorderStore {
    private const val PREF = "antidop_profile_border"
    private const val KEY = "selected_border_id"

    fun get(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, null)

    fun set(context: Context, borderId: String) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, borderId).apply()
    }
}

// ---------------------------------------------------------------------------------------------
// Komponen dekorasi. Kanvas diasumsikan 1,5x diameter avatar: ring utama di luar
// tepi lingkaran foto (celah bersih), sisanya ruang luapan untuk ornamen.
// ---------------------------------------------------------------------------------------------

const val PROFILE_BORDER_OVERFLOW = 1.5f

/**
 * Ukur anak sebesar [canvasSize] tetapi laporkan footprint layout hanya
 * [footprintSize], digambar terpusat meluap keluar footprint.
 *
 * Ini WAJIB untuk dekorasi yang lebih besar dari kotak avatarnya: tanpa ini,
 * Modifier.size(kanvas) di dalam parent yang lebih kecil di-coerce Compose ke
 * batas parent (kanvas menyusut, ring jatuh di DALAM foto dan ornamen hilang).
 * Dengan modifier ini kanvas benar-benar sebesar [canvasSize] (= 1,5x diameter
 * foto) sementara layout di sekitarnya hanya menyediakan [footprintSize];
 * luapannya tidak ter-clip selama ancestor tidak memasang clip dan ada padding
 * kartu yang cukup (diatur di ProfileScreen).
 */
fun Modifier.profileBorderOverflowSize(canvasSize: Dp, footprintSize: Dp): Modifier =
    this.layout { measurable, _ ->
        val canvasPx = canvasSize.roundToPx()
        val footprintPx = footprintSize.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(canvasPx, canvasPx))
        layout(footprintPx, footprintPx) {
            val offset = (footprintPx - canvasPx) / 2
            placeable.placeRelative(offset, offset)
        }
    }

/**
 * Reduced motion yang SEJATI: aksesibilitas "Remove animations" Android mematikan
 * ketiga skala animasi sekaligus. ANIMATOR_DURATION_SCALE == 0 sendirian biasanya
 * cuma setelan developer-options (kecepatan animasi view) dan TIDAK boleh
 * membekukan border; infinite transition Compose pun memang mengabaikannya.
 */
@Composable
private fun rememberTrueReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val resolver = context.contentResolver
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f &&
                Settings.Global.getFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f &&
                Settings.Global.getFloat(resolver, Settings.Global.WINDOW_ANIMATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

private fun fract(x: Float): Float = x - floor(x)

/**
 * Dekorasi border. [modifier] harus memberi kanvas sebesar
 * PROFILE_BORDER_OVERFLOW x diameter foto (lihat profileBorderOverflowSize).
 * [sharedClock] (detik berjalan, dipakai galeri picker) membuat banyak pratinjau
 * bergerak dari satu clock bersama; tanpa itu dipakai infinite transition sendiri.
 */
@Composable
fun ProfileBorderDecoration(
    borderId: String,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    sharedClock: State<Float>? = null,
) {
    val def = remember(borderId) { ProfileBorders.byId(borderId) }
    val reduceMotion = rememberTrueReduceMotion()
    // Offset fase deterministik per border (sapuan cahaya tidak seragam di galeri,
    // dan pose statis saat reduced motion tetap elegan).
    val staticPhase = remember(borderId) {
        0.16f + (abs(borderId.hashCode()) % 40) / 200f
    }
    val scratch = remember { Path() }
    val shouldAnimate = animated && !reduceMotion && def != null &&
        def.id != ProfileBorders.NONE_ID
    // Satu infinite transition per dekorasi tunggal; fase hanya dibaca di fase
    // draw Canvas di bawah, jadi tidak ada rekomposisi per frame.
    val ownPhase: State<Float>? = if (shouldAnimate && sharedClock == null && def != null) {
        val transition = rememberInfiniteTransition(label = "profileBorder")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = (def.periodSec * 1000f).toInt().coerceAtLeast(1000),
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "profileBorderPhase",
        )
    } else {
        null
    }
    if (def == null || def.id == ProfileBorders.NONE_ID) return
    Canvas(modifier) {
        val phase = when {
            sharedClock != null && shouldAnimate ->
                fract(sharedClock.value / def.periodSec + staticPhase)
            ownPhase != null -> fract(ownPhase.value + staticPhase)
            else -> staticPhase
        }
        drawProfileBorder(def.id, phase, scratch)
    }
}

/** Ikon orang netral (fallback bila tidak ada foto — bukan huruf inisial). */
@Composable
private fun NeutralPersonIcon(modifier: Modifier = Modifier) {
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.055f
        drawCircle(
            color = tint, radius = w * 0.20f, center = Offset(w / 2f, h * 0.34f),
            style = Stroke(stroke),
        )
        val shoulders = Path().apply {
            moveTo(w * 0.14f, h * 0.90f)
            cubicTo(w * 0.18f, h * 0.60f, w * 0.82f, h * 0.60f, w * 0.86f, h * 0.90f)
        }
        drawPath(shoulders, tint, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/**
 * Pratinjau border memakai FOTO PROFIL ASLI pengguna di tengah (gambar yang sama
 * dengan header). Bila tidak ada foto: latar netral + ikon orang, tanpa huruf.
 */
@Composable
fun ProfileBorderPreview(
    def: ProfileBorderDef,
    size: Dp,
    avatarUri: String?,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    dimmed: Boolean = false,
    sharedClock: State<Float>? = null,
) {
    Box(modifier.size(size).alpha(if (dimmed) 0.48f else 1f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size / PROFILE_BORDER_OVERFLOW)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUri.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                NeutralPersonIcon(Modifier.fillMaxSize(0.62f))
            }
        }
        // Hairline tepi foto (di atas foto, di bawah ring dekorasi yang meluap keluar)
        Box(
            Modifier
                .size(size / PROFILE_BORDER_OVERFLOW)
                .border(0.8.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), CircleShape)
        )
        ProfileBorderDecoration(
            def.id, Modifier.fillMaxSize(), animated = animated, sharedClock = sharedClock,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Section pemilih border (ditanam di dialog Edit Profil & Banner, tab "Border").
// Pemilihan langsung terpasang & tersimpan lewat onSelect; aturan unlock sama seperti semula.
// ---------------------------------------------------------------------------------------------

@Composable
fun ProfileBorderPickerSection(
    selectedId: String,
    level: Int,
    streakDays: Int,
    isDeveloper: Boolean,
    avatarUri: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val fg = scheme.onSurface
    val sub = scheme.onSurfaceVariant
    val cardBg = scheme.surfaceContainerHigh
    val hairline = scheme.outlineVariant.copy(alpha = 0.55f)
    val equipped = ProfileBorders.byId(selectedId)
    // Satu clock bersama (~30fps) untuk SEMUA pratinjau galeri: semua border
    // bergerak, tapi hanya satu loop frame dan fase dibaca di fase draw saja.
    val reduceMotion = rememberTrueReduceMotion()
    val sharedClock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) return@LaunchedEffect
        var startNanos = -1L
        var lastUpdateNanos = 0L
        while (true) {
            withFrameNanos { frame ->
                if (startNanos < 0L) startNanos = frame
                if (lastUpdateNanos == 0L || frame - lastUpdateNanos >= 33_000_000L) {
                    lastUpdateNanos = frame
                    sharedClock.floatValue = (frame - startNanos) / 1_000_000_000f
                }
            }
        }
    }

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = AppLocaleManager.localized("Profile Border", "Border Profil"),
                    color = fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = AppLocaleManager.localized(
                        "Level $level • $streakDays-day streak — fancier borders unlock as you grow",
                        "Level $level • Streak $streakDays hari — makin naik, makin mewah bordernya",
                    ),
                    color = sub, fontSize = 11.5.sp, lineHeight = 15.sp,
                )
            }
            if (equipped != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(equipped.accent.copy(alpha = 0.14f))
                        .border(0.8.dp, equipped.accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = equipped.name,
                        color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.heightIn(max = 378.dp),
            contentPadding = PaddingValues(bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(ProfileBorders.all, key = { it.id }) { def ->
                val unlocked = def.isUnlocked(level, streakDays, isDeveloper)
                val selected = def.id == selectedId
                Column(
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) def.accent.copy(alpha = 0.10f) else cardBg.copy(alpha = 0.55f))
                        .border(
                            width = if (selected) 1.4.dp else 0.8.dp,
                            color = if (selected) def.accent.copy(alpha = 0.85f) else hairline,
                            shape = RoundedCornerShape(16.dp),
                        )
                        .clickable {
                            if (unlocked) onSelect(def.id)
                            else Toast.makeText(
                                context,
                                AppLocaleManager.localized(
                                    "Locked — needs ${def.requirementLabel()}",
                                    "Terkunci — butuh ${def.requirementLabel()}",
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        // Semua pratinjau bergerak dari clock bersama di atas.
                        ProfileBorderPreview(
                            def = def, size = 78.dp, avatarUri = avatarUri,
                            animated = true, dimmed = !unlocked,
                            sharedClock = sharedClock,
                        )
                        if (selected) {
                            Box(
                                Modifier
                                    .size(19.dp)
                                    .clip(CircleShape)
                                    .background(def.accent)
                                    .border(1.5.dp, scheme.surface, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("✓", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        } else if (!unlocked) {
                            LockBadge(Modifier.align(Alignment.BottomEnd))
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = def.name,
                        color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = when {
                            selected -> AppLocaleManager.localized("Equipped", "Terpasang")
                            unlocked -> def.requirementLabel()
                            else -> AppLocaleManager.localized(
                                "Locked • ${def.requirementLabel()}",
                                "Terkunci • ${def.requirementLabel()}",
                            )
                        },
                        color = if (selected) def.accent else sub,
                        fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = AppLocaleManager.localized(
                "Your pick applies and saves instantly.",
                "Pilihanmu langsung terpasang dan tersimpan.",
            ),
            color = sub, fontSize = 10.5.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Lencana gembok kecil untuk border terkunci (digambar, bukan emoji). */
@Composable
private fun LockBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(19.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .border(0.8.dp, Color.White.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(10.dp)) {
            val w = size.width
            val h = size.height
            drawArc(
                color = Color.White, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(w * 0.24f, h * 0.08f), size = Size(w * 0.52f, h * 0.52f),
                style = Stroke(w * 0.13f, cap = StrokeCap.Round),
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.14f, h * 0.42f), size = Size(w * 0.72f, h * 0.50f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Mesin gambar Canvas. R = radius avatar; semua ukuran relatif terhadap R.
// Disiplin ruang: tidak ada isian di dalam 1,0R — ring berpusat di 1,065R
// (tepi dalamnya ≈1,03R, celah bersih dari foto) dan ornamen berakar di ring
// lalu menjorok keluar (maks ≈1,44R, kanvas 1,5R).
// ---------------------------------------------------------------------------------------------

private fun pulse(p: Float, cycles: Int, offset: Float = 0f): Float =
    0.5f + 0.5f * sin((2.0 * PI * (cycles * p + offset)).toFloat())

/** Acak deterministik dari indeks (stabil antar-frame, tanpa alokasi). */
private fun hash01(i: Int, salt: Int = 0): Float = fract(sin(i * 12.9898f + salt * 78.233f) * 43758.547f)

private fun pt(c: Offset, radius: Float, deg: Float): Offset {
    val rad = (deg * PI / 180.0).toFloat()
    return Offset(c.x + cos(rad) * radius, c.y + sin(rad) * radius)
}

private fun DrawScope.ringStroke(c: Offset, radius: Float, color: Color, width: Float, alpha: Float = 1f) {
    drawCircle(color, radius, c, alpha = alpha, style = Stroke(width))
}

private fun DrawScope.arcSeg(
    c: Offset, radius: Float, startDeg: Float, sweepDeg: Float,
    color: Color, width: Float, alpha: Float = 1f,
) {
    drawArc(
        color = color, startAngle = startDeg, sweepAngle = sweepDeg, useCenter = false,
        topLeft = Offset(c.x - radius, c.y - radius), size = Size(radius * 2, radius * 2),
        alpha = alpha, style = Stroke(width, cap = StrokeCap.Round),
    )
}

private fun DrawScope.dashedRing(
    c: Offset, radius: Float, color: Color, width: Float,
    dash: Float, gap: Float, phaseOffset: Float, alpha: Float = 1f,
) {
    drawCircle(
        color, radius, c, alpha = alpha,
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), phaseOffset)),
    )
}

/** Radius pusat ring utama (relatif R foto): di luar tepi foto dengan celah bersih. */
private const val RING_R = 1.065f

/**
 * Ring metalik mewah di luar foto: glow lembut berdenyut, badan ring bergradasi
 * sweep (gelap-terang-gelap mengelilingi lingkaran, seperti logam dipoles),
 * hairline dalam, dan sapuan shine terang berputar dengan kilau bintang di
 * kepalanya — gerakan harus TERLIHAT, bukan samar. [width] adalah ketebalan
 * relatif lama; badan ring digambar 1,6x-nya agar tegas di ukuran avatar.
 * [double] menambah ring luar hairline untuk tema level tinggi / eksklusif.
 */
private fun DrawScope.metallicRing(
    scratch: Path, c: Offset, r: Float, p: Float,
    deep: Color, main: Color, light: Color,
    width: Float = 0.034f, shineDir: Int = 1, shineCycles: Int = 2, double: Boolean = false,
) {
    val w = r * width * 1.6f
    // Glow lembut di luar ring (tepi dalam tetap >1,0R — foto tidak tertutup)
    ringStroke(c, r * 1.10f, main, r * 0.13f, alpha = 0.10f + 0.06f * pulse(p, 2))
    ringStroke(c, r * 1.085f, main, r * 0.08f, alpha = 0.14f)
    // Alas gelap sedikit lebih lebar: memberi kedalaman / bayangan ring
    ringStroke(c, r * RING_R, deep, w * 1.55f, alpha = 0.95f)
    // Badan ring metalik bergradasi sweep
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(deep, main, light, main, deep, main, light, main, deep),
            center = c,
        ),
        radius = r * RING_R, center = c, style = Stroke(w),
    )
    // Sorotan cahaya tetap dari atas-kiri (sumber cahaya) + hairline dalam
    arcSeg(c, r * RING_R, -168f, 96f, Color.White, w * 0.42f, alpha = 0.20f)
    ringStroke(c, r * 1.030f, light, r * 0.012f, alpha = 0.55f)
    if (double) {
        ringStroke(c, r * 1.148f, main, r * 0.020f, alpha = 0.85f)
        ringStroke(c, r * 1.148f, light, r * 0.008f, alpha = 0.50f)
    }
    // Sapuan shine berputar: tiga lapisan memudar + kilau di kepala sapuan
    val shine = -90f + shineDir * 360f * shineCycles * p
    arcSeg(c, r * RING_R, shine - 42f, 84f, light, w * 1.35f, alpha = 0.30f)
    arcSeg(c, r * RING_R, shine - 26f, 52f, lerp(light, Color.White, 0.6f), w * 1.0f, alpha = 0.58f)
    arcSeg(c, r * RING_R, shine - 13f, 26f, Color.White, w * 0.62f, alpha = 0.95f)
    arcSeg(c, r * RING_R, shine + 158f, 44f, light, w * 0.9f, alpha = 0.20f)
    val glint = pt(c, r * RING_R, shine)
    drawCircle(light, r * 0.075f, glint, alpha = 0.35f)
    sparkle(scratch, glint, r * 0.095f, Color.White, 0.92f, rotDeg = shine + 45f)
}

/** Bintang kilau 4 sudut, kecil & halus. */
private fun DrawScope.sparkle(
    scratch: Path, center: Offset, size: Float, color: Color, alpha: Float, rotDeg: Float = 0f,
) {
    if (alpha <= 0.01f || size <= 0f) return
    rotate(rotDeg, center) {
        scratch.reset()
        val w = size * 0.20f
        scratch.moveTo(center.x, center.y - size)
        scratch.quadraticTo(center.x + w, center.y - w, center.x + size, center.y)
        scratch.quadraticTo(center.x + w, center.y + w, center.x, center.y + size)
        scratch.quadraticTo(center.x - w, center.y + w, center.x - size, center.y)
        scratch.quadraticTo(center.x - w, center.y - w, center.x, center.y - size)
        scratch.close()
        drawPath(scratch, color, alpha = alpha)
    }
}

/** Permata berlian kecil menunjuk keluar pada sudut [deg] (titik kardinal dll). */
private fun DrawScope.gemDiamond(
    scratch: Path, c: Offset, r: Float, deg: Float, size: Float, color: Color, alpha: Float = 1f,
) {
    val center = pt(c, r * RING_R, deg)
    rotate(deg + 90f, center) {
        scratch.reset()
        scratch.moveTo(center.x, center.y - size)
        scratch.lineTo(center.x + size * 0.62f, center.y)
        scratch.lineTo(center.x, center.y + size * 0.78f)
        scratch.lineTo(center.x - size * 0.62f, center.y)
        scratch.close()
        drawPath(scratch, color, alpha = alpha)
        // Faset terang separuh kiri + titik specular
        scratch.reset()
        scratch.moveTo(center.x, center.y - size)
        scratch.lineTo(center.x, center.y + size * 0.78f)
        scratch.lineTo(center.x - size * 0.62f, center.y)
        scratch.close()
        drawPath(scratch, lerp(color, Color.White, 0.45f), alpha = alpha * 0.85f)
        drawCircle(Color.White, size * 0.16f, Offset(center.x - size * 0.18f, center.y - size * 0.30f), alpha = alpha * 0.9f)
    }
}

/**
 * Bulu / daun berlapis: bentuk tetes melengkung dengan tulang tengah.
 * Ujung menunjuk ke arah [deg] dari pangkal [base].
 */
private fun DrawScope.feather(
    scratch: Path, base: Offset, deg: Float, len: Float, width: Float,
    color: Color, alpha: Float, veinColor: Color? = null,
) {
    rotate(deg + 90f, base) {
        scratch.reset()
        scratch.moveTo(base.x - width / 2, base.y)
        scratch.cubicTo(
            base.x - width * 0.62f, base.y - len * 0.35f,
            base.x - width * 0.30f, base.y - len * 0.82f,
            base.x, base.y - len,
        )
        scratch.cubicTo(
            base.x + width * 0.32f, base.y - len * 0.80f,
            base.x + width * 0.58f, base.y - len * 0.32f,
            base.x + width / 2, base.y,
        )
        scratch.quadraticTo(base.x, base.y + width * 0.22f, base.x - width / 2, base.y)
        scratch.close()
        drawPath(scratch, color, alpha = alpha)
        drawLine(
            veinColor ?: lerp(color, Color.White, 0.45f),
            Offset(base.x, base.y - len * 0.06f), Offset(base.x, base.y - len * 0.86f),
            width * 0.09f, StrokeCap.Round, alpha = alpha * 0.55f,
        )
    }
}

/** Sayap berlapis bulu di satu sisi (side=-1 kiri, +1 kanan), mengepak halus. */
private fun DrawScope.wingLayered(
    scratch: Path, c: Offset, r: Float, side: Int,
    back: Color, mid: Color, front: Color,
    flapDeg: Float, scale: Float = 1f, alpha: Float = 0.97f, veinColor: Color? = null,
) {
    val origin = Offset(c.x + side * r * 0.99f, c.y + r * 0.10f)
    rotate(side * flapDeg, origin) {
        // Baris belakang: bulu panjang menyapu ke atas-luar
        for (f in 0 until 4) {
            val t = f / 3f
            val dir = if (side > 0) -66f + t * 72f else 246f - t * 72f
            val base = Offset(origin.x, origin.y - r * 0.05f + t * r * 0.10f)
            feather(
                scratch, base, dir,
                len = r * scale * (0.56f - 0.19f * t), width = r * scale * 0.145f,
                color = lerp(back, mid, t), alpha = alpha * (0.94f - 0.10f * t),
                veinColor = veinColor,
            )
        }
        // Baris depan: bulu pendek lebih terang menimpa pangkal
        for (f in 0 until 3) {
            val t = f / 2f
            val dir = if (side > 0) -58f + t * 56f else 238f - t * 56f
            val base = Offset(origin.x - side * r * 0.015f, origin.y - r * 0.03f + t * r * 0.08f)
            feather(
                scratch, base, dir,
                len = r * scale * (0.40f - 0.11f * t), width = r * scale * 0.125f,
                color = lerp(mid, front, t), alpha = alpha,
                veinColor = veinColor,
            )
        }
        // Penutup bahu
        rotate(side * -28f, origin) {
            drawOval(
                color = mid,
                topLeft = Offset(
                    origin.x - r * scale * 0.085f + side * r * 0.03f,
                    origin.y - r * scale * 0.055f,
                ),
                size = Size(r * scale * 0.17f, r * scale * 0.11f),
                alpha = alpha,
            )
        }
    }
}

/** Satu lidah api bergradien dua lapis (luar gelap, inti terang), ujung melengkung [sway]. */
private fun DrawScope.flamePath(scratch: Path, base: Offset, len: Float, width: Float, sway: Float) {
    scratch.reset()
    scratch.moveTo(base.x - width / 2, base.y)
    scratch.cubicTo(
        base.x - width * 0.70f, base.y - len * 0.38f,
        base.x - width * 0.16f + sway * 0.4f, base.y - len * 0.72f,
        base.x + sway, base.y - len,
    )
    scratch.cubicTo(
        base.x + width * 0.36f + sway * 0.5f, base.y - len * 0.66f,
        base.x + width * 0.66f, base.y - len * 0.30f,
        base.x + width / 2, base.y,
    )
    scratch.quadraticTo(base.x, base.y + width * 0.26f, base.x - width / 2, base.y)
    scratch.close()
}

private fun DrawScope.flame(
    scratch: Path, base: Offset, deg: Float, len: Float, width: Float,
    outer: Color, inner: Color, alpha: Float, sway: Float = 0f,
) {
    rotate(deg + 90f, base) {
        flamePath(scratch, base, len, width, sway)
        drawPath(scratch, outer, alpha = alpha)
        flamePath(scratch, Offset(base.x, base.y - len * 0.04f), len * 0.62f, width * 0.56f, sway * 0.7f)
        drawPath(scratch, inner, alpha = alpha * 0.95f)
    }
}

/** Serpihan kristal faset (dua bidang + punggungan terang) menunjuk keluar. */
private fun DrawScope.crystalShard(
    scratch: Path, base: Offset, deg: Float, len: Float, width: Float,
    light: Color, mid: Color, deep: Color, alpha: Float,
) {
    rotate(deg + 90f, base) {
        // Faset kiri (lebih gelap)
        scratch.reset()
        scratch.moveTo(base.x, base.y - len)
        scratch.lineTo(base.x - width / 2, base.y - len * 0.28f)
        scratch.lineTo(base.x - width * 0.30f, base.y + len * 0.14f)
        scratch.lineTo(base.x, base.y + len * 0.04f)
        scratch.close()
        drawPath(scratch, mid, alpha = alpha)
        // Faset kanan (terang)
        scratch.reset()
        scratch.moveTo(base.x, base.y - len)
        scratch.lineTo(base.x + width / 2, base.y - len * 0.28f)
        scratch.lineTo(base.x + width * 0.30f, base.y + len * 0.14f)
        scratch.lineTo(base.x, base.y + len * 0.04f)
        scratch.close()
        drawPath(scratch, light, alpha = alpha)
        // Punggungan + garis tepi halus
        drawLine(
            Color.White, Offset(base.x, base.y - len * 0.96f), Offset(base.x, base.y + len * 0.02f),
            width * 0.07f, StrokeCap.Round, alpha = alpha * 0.75f,
        )
        scratch.reset()
        scratch.moveTo(base.x, base.y - len)
        scratch.lineTo(base.x + width / 2, base.y - len * 0.28f)
        scratch.lineTo(base.x + width * 0.30f, base.y + len * 0.14f)
        scratch.lineTo(base.x - width * 0.30f, base.y + len * 0.14f)
        scratch.lineTo(base.x - width / 2, base.y - len * 0.28f)
        scratch.close()
        drawPath(scratch, deep, alpha = alpha * 0.40f, style = Stroke(width * 0.06f, join = StrokeJoin.Round))
    }
}

/** Petir ramping elegan menunjuk keluar pada sudut [deg]. */
private fun DrawScope.bolt(
    scratch: Path, center: Offset, deg: Float, size: Float, color: Color, alpha: Float,
) {
    rotate(deg + 90f, center) {
        scratch.reset()
        scratch.moveTo(center.x + size * 0.20f, center.y - size)
        scratch.lineTo(center.x - size * 0.30f, center.y + size * 0.10f)
        scratch.lineTo(center.x - size * 0.01f, center.y + size * 0.10f)
        scratch.lineTo(center.x - size * 0.20f, center.y + size)
        scratch.lineTo(center.x + size * 0.34f, center.y - size * 0.12f)
        scratch.lineTo(center.x + size * 0.05f, center.y - size * 0.12f)
        scratch.close()
        drawPath(scratch, color, alpha = alpha)
        drawPath(
            scratch, Color.White, alpha = alpha * 0.50f,
            style = Stroke(size * 0.07f, join = StrokeJoin.Round),
        )
    }
}

/** Mahkota kecil rapi di puncak ring (bergradien, pita dasar, permata). */
private fun DrawScope.crownRefined(
    scratch: Path, c: Offset, r: Float, width: Float, height: Float,
    main: Color, light: Color, deep: Color, gemColor: Color, bob: Float,
) {
    val baseY = c.y - r * 1.005f + bob
    val left = c.x - width / 2
    val right = c.x + width / 2
    val leftTip = Offset(left + width * 0.05f, baseY - height * 0.74f)
    val centerTip = Offset(c.x, baseY - height)
    val rightTip = Offset(right - width * 0.05f, baseY - height * 0.74f)
    scratch.reset()
    scratch.moveTo(left, baseY)
    scratch.lineTo(leftTip.x, leftTip.y)
    scratch.lineTo(c.x - width * 0.22f, baseY - height * 0.40f)
    scratch.lineTo(centerTip.x, centerTip.y)
    scratch.lineTo(c.x + width * 0.22f, baseY - height * 0.40f)
    scratch.lineTo(rightTip.x, rightTip.y)
    scratch.lineTo(right, baseY)
    scratch.quadraticTo(c.x, baseY + height * 0.10f, left, baseY)
    scratch.close()
    drawPath(
        scratch,
        Brush.verticalGradient(listOf(light, main, deep), startY = baseY - height, endY = baseY),
    )
    drawPath(scratch, deep, alpha = 0.45f, style = Stroke(r * 0.014f, join = StrokeJoin.Round))
    // Pita dasar
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(deep, main, light, main, deep)),
        topLeft = Offset(left + width * 0.02f, baseY - height * 0.21f),
        size = Size(width * 0.96f, height * 0.23f),
        cornerRadius = CornerRadius(height * 0.10f, height * 0.10f),
    )
    // Bola ujung + permata pita
    drawCircle(light, r * 0.032f, leftTip)
    drawCircle(light, r * 0.032f, rightTip)
    drawCircle(gemColor, r * 0.042f, Offset(centerTip.x, centerTip.y - r * 0.012f))
    drawCircle(Color.White, r * 0.014f, Offset(centerTip.x - r * 0.014f, centerTip.y - r * 0.028f), alpha = 0.9f)
    drawCircle(gemColor, r * 0.038f, Offset(c.x, baseY - height * 0.095f))
    drawCircle(light, r * 0.026f, Offset(c.x - width * 0.27f, baseY - height * 0.095f))
    drawCircle(light, r * 0.026f, Offset(c.x + width * 0.27f, baseY - height * 0.095f))
}

/** Karangan laurel daun di busur bawah. */
private fun DrawScope.laurel(
    scratch: Path, c: Offset, r: Float, deep: Color, light: Color, alpha: Float = 0.95f,
) {
    for (side in intArrayOf(-1, 1)) {
        for (i in 0 until 5) {
            val t = i / 4f
            val deg = 90f + side * (16f + i * 14f)
            val base = pt(c, r * 1.09f, deg)
            feather(
                scratch, base, deg + side * 88f,
                len = r * (0.20f + 0.06f * t), width = r * 0.082f,
                color = lerp(deep, light, t), alpha = alpha,
            )
        }
    }
}

/** Awan garis tipis (bukan gumpalan putih norak). */
private fun DrawScope.cloudStroke(center: Offset, scale: Float, color: Color, alpha: Float) {
    val w = scale * 0.16f
    drawArc(
        color, 150f, 210f, false,
        topLeft = Offset(center.x - scale * 1.05f, center.y - scale * 0.55f),
        size = Size(scale * 1.1f, scale * 1.1f), alpha = alpha,
        style = Stroke(w, cap = StrokeCap.Round),
    )
    drawArc(
        color, 190f, 200f, false,
        topLeft = Offset(center.x - scale * 0.45f, center.y - scale * 0.95f),
        size = Size(scale * 1.25f, scale * 1.25f), alpha = alpha,
        style = Stroke(w, cap = StrokeCap.Round),
    )
    drawArc(
        color, 210f, 190f, false,
        topLeft = Offset(center.x + scale * 0.25f, center.y - scale * 0.50f),
        size = Size(scale * 0.95f, scale * 0.95f), alpha = alpha,
        style = Stroke(w, cap = StrokeCap.Round),
    )
    drawLine(
        color, Offset(center.x - scale * 0.95f, center.y + scale * 0.42f),
        Offset(center.x + scale * 1.05f, center.y + scale * 0.42f),
        w, StrokeCap.Round, alpha = alpha,
    )
}

/** Bunga sakura mini: lima kelopak + pusat emas. */
private fun DrawScope.blossom(
    scratch: Path, center: Offset, size: Float, petal: Color, alpha: Float, rotDeg: Float,
) {
    for (i in 0 until 5) {
        feather(
            scratch, center, rotDeg + i * 72f,
            len = size, width = size * 0.62f,
            color = lerp(petal, Color.White, 0.25f), alpha = alpha,
            veinColor = petal,
        )
    }
    drawCircle(Color(0xFFF59E0B), size * 0.16f, center, alpha = alpha)
}

/** Bintang-bintang kecil di luar ring (jumlah dibatasi). */
private fun DrawScope.starField(
    scratch: Path, c: Offset, r: Float, p: Float, count: Int, salt: Int,
    color: Color, degFrom: Float = 0f, degSpan: Float = 360f,
) {
    for (i in 0 until count) {
        val deg = degFrom + hash01(i, salt) * degSpan
        val pos = pt(c, r * (1.13f + hash01(i, salt + 1) * 0.19f), deg)
        val twinkle = 0.25f + 0.75f * pulse(p, 3, hash01(i, salt + 2))
        sparkle(scratch, pos, r * 0.062f, color, twinkle * 0.9f, rotDeg = 45f * p + i * 17f)
    }
}

/** Bara / partikel halus melayang keluar (sedikit, memudar di kedua ujung). */
private fun DrawScope.embers(
    c: Offset, r: Float, p: Float, count: Int, salt: Int, color: Color, cycles: Int = 1,
) {
    for (i in 0 until count) {
        val life = fract(cycles * p + hash01(i, salt))
        val deg = hash01(i, salt + 1) * 360f + life * 24f
        val pos = pt(c, r * (1.13f + life * 0.19f), deg)
        drawCircle(
            color, r * 0.020f * (1f - life * 0.4f), pos,
            alpha = sin((PI * life).toFloat()) * 0.85f,
        )
    }
}

/**
 * Naga ramping melingkari ring: badan melengkung mengikuti ring (undulasi halus
 * berjalan), sirip punggung, kaki kecil, ekor berumbai, kepala kecil berleher
 * dengan tanduk + kumis. Kepala berayun pelan di busur atas (tidak berputar
 * karnaval). [dir]=1 badan memanjang berlawanan jarum jam dari kepala.
 */
private fun DrawScope.dragonSlim(
    scratch: Path, c: Offset, r: Float, p: Float,
    body: Color, belly: Color, accent: Color,
    headBaseDeg: Float, spanDeg: Float, dir: Int, pearl: Boolean,
) {
    val twoPi = (2.0 * PI).toFloat()
    val headDeg = headBaseDeg + dir * 9f * sin(twoPi * p)
    val thickness = r * 0.078f
    val segments = 30
    // Badan dari ekor ke kepala agar kepala di lapisan teratas
    for (i in segments downTo 0) {
        val t = i.toFloat() / segments
        val deg = headDeg - dir * t * spanDeg
        val wave = sin(twoPi * (2 * p - t * 1.5f)) * r * 0.018f
        val center = pt(c, r * 1.095f + wave, deg)
        val segR = thickness * (1f - t * 0.58f) * (0.90f + 0.10f * sin((PI * (1f - t)).toFloat()))
        if (i % 4 == 2 && i in 3 until segments - 3) {
            val finBase = pt(c, r * 1.095f + wave + segR * 0.55f, deg)
            flame(scratch, finBase, deg, segR * 1.7f, segR * 1.05f, accent, lerp(accent, Color.White, 0.45f), 0.88f)
        }
        drawCircle(lerp(body, accent, t * 0.22f), segR, center)
        drawCircle(belly, segR * 0.46f, pt(center, segR * 0.40f, deg + 180f), alpha = 0.80f)
        if (i == 7 || i == 19) {
            val foot = pt(center, segR * 1.45f, deg + dir * 48f)
            drawLine(body, center, foot, segR * 0.52f, StrokeCap.Round)
            for (claw in intArrayOf(-1, 1)) {
                drawLine(
                    accent, foot, pt(foot, segR * 0.62f, deg + dir * 48f + claw * 34f),
                    segR * 0.20f, StrokeCap.Round,
                )
            }
        }
    }
    // Rumbai ekor
    val tailDeg = headDeg - dir * spanDeg
    val tailCenter = pt(c, r * 1.095f, tailDeg)
    for (k in -1..1) {
        feather(
            scratch, tailCenter, tailDeg - dir * 92f + k * 30f,
            len = r * 0.20f, width = r * 0.075f, color = accent, alpha = 0.92f,
        )
    }
    // Kepala kecil: moncong searah tangen gerak
    val headCenter = pt(c, r * 1.105f, headDeg)
    val hs = r * 0.115f
    val faceDeg = headDeg + dir * 90f
    rotate(faceDeg, headCenter) {
        // Surai runcing di belakang kepala
        for (k in -1..1) {
            feather(
                scratch, Offset(headCenter.x - hs * 0.45f, headCenter.y + k * hs * 0.38f),
                180f + k * 26f, len = hs * 1.15f, width = hs * 0.46f,
                color = accent, alpha = 0.94f,
            )
        }
        // Tanduk melengkung ke belakang-atas
        drawLine(
            accent, Offset(headCenter.x - hs * 0.18f, headCenter.y - hs * 0.48f),
            Offset(headCenter.x - hs * 0.92f, headCenter.y - hs * 0.98f),
            hs * 0.14f, StrokeCap.Round,
        )
        drawLine(
            accent, Offset(headCenter.x - hs * 0.52f, headCenter.y - hs * 0.76f),
            Offset(headCenter.x - hs * 0.58f, headCenter.y - hs * 1.18f),
            hs * 0.10f, StrokeCap.Round,
        )
        // Tengkorak + moncong + rahang
        drawOval(
            body, Offset(headCenter.x - hs * 0.78f, headCenter.y - hs * 0.54f),
            Size(hs * 1.56f, hs * 1.08f),
        )
        drawOval(
            lerp(body, Color.White, 0.14f),
            Offset(headCenter.x + hs * 0.38f, headCenter.y - hs * 0.36f),
            Size(hs * 1.10f, hs * 0.64f),
        )
        drawOval(
            belly, Offset(headCenter.x + hs * 0.42f, headCenter.y + hs * 0.20f),
            Size(hs * 0.94f, hs * 0.36f),
        )
        // Taring kecil
        scratch.reset()
        scratch.moveTo(headCenter.x + hs * 1.06f, headCenter.y + hs * 0.24f)
        scratch.lineTo(headCenter.x + hs * 1.20f, headCenter.y + hs * 0.24f)
        scratch.lineTo(headCenter.x + hs * 1.12f, headCenter.y + hs * 0.52f)
        scratch.close()
        drawPath(scratch, Color.White)
        // Mata + alis + lubang hidung + kumis
        drawCircle(Color.White, hs * 0.17f, Offset(headCenter.x + hs * 0.22f, headCenter.y - hs * 0.28f))
        drawCircle(Color(0xFF111827), hs * 0.09f, Offset(headCenter.x + hs * 0.29f, headCenter.y - hs * 0.28f))
        drawLine(
            accent, Offset(headCenter.x - hs * 0.02f, headCenter.y - hs * 0.52f),
            Offset(headCenter.x + hs * 0.44f, headCenter.y - hs * 0.44f),
            hs * 0.11f, StrokeCap.Round,
        )
        drawCircle(accent, hs * 0.08f, Offset(headCenter.x + hs * 1.30f, headCenter.y - hs * 0.16f))
        scratch.reset()
        scratch.moveTo(headCenter.x + hs * 1.32f, headCenter.y + hs * 0.08f)
        scratch.quadraticTo(
            headCenter.x + hs * 0.72f, headCenter.y + hs * 0.72f,
            headCenter.x - hs * 0.18f, headCenter.y + hs * 0.88f,
        )
        drawPath(scratch, accent, style = Stroke(hs * 0.07f, cap = StrokeCap.Round))
    }
    if (pearl) {
        val pearlCenter = pt(c, r * 1.20f, headDeg + dir * 27f)
        val glow = 0.6f + 0.4f * pulse(p, 2)
        drawCircle(Color(0xFF99F6E4), r * 0.15f * glow, pearlCenter, alpha = 0.25f)
        drawCircle(Color(0xFF0F766E), r * 0.095f, pearlCenter)
        drawCircle(Color(0xFF5EEAD4), r * 0.078f, Offset(pearlCenter.x - r * 0.012f, pearlCenter.y - r * 0.012f))
        drawCircle(Color.White, r * 0.034f, Offset(pearlCenter.x - r * 0.032f, pearlCenter.y - r * 0.036f), alpha = 0.95f)
        sparkle(scratch, pearlCenter, r * 0.17f * glow, Color.White, 0.65f, rotDeg = 60f * p)
    }
}

private fun DrawScope.drawProfileBorder(id: String, p: Float, scratch: Path) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val r = size.minDimension / 2f / PROFILE_BORDER_OVERFLOW
    val twoPi = (2.0 * PI).toFloat()

    when (id) {
        // ---- Gratis: minimalis premium ----
        "neon_orbit" -> {
            metallicRing(scratch, c, r, p, Color(0xFF155E75), Color(0xFF22D3EE), Color(0xFFCFFAFE), width = 0.034f)
            val dash = r * 0.16f
            val gap = r * 0.13f
            dashedRing(c, r * 1.185f, Color(0xFFA78BFA), r * 0.022f, dash, gap, -p * (dash + gap) * 4, alpha = 0.60f)
            val satDeg = 360f * p - 90f
            arcSeg(c, r * 1.185f, satDeg - 54f, 48f, Color(0xFF22D3EE), r * 0.034f, alpha = 0.38f)
            arcSeg(c, r * 1.185f, satDeg - 30f, 25f, Color(0xFFA5F3FC), r * 0.038f, alpha = 0.65f)
            val sat = pt(c, r * 1.185f, satDeg)
            drawCircle(Color(0xFF22D3EE), r * 0.105f, sat, alpha = 0.32f)
            drawCircle(Color.White, r * 0.052f, sat)
            drawCircle(Color(0xFF0891B2), r * 0.032f, sat)
            sparkle(scratch, sat, r * 0.10f, Color.White, 0.75f, rotDeg = satDeg)
            starField(scratch, c, r, p, count = 3, salt = 5, color = Color(0xFFCFFAFE))
        }

        "sakura" -> {
            val pink = Color(0xFFF2A7C3)
            metallicRing(scratch, c, r, p, Color(0xFF8A4B5E), pink, Color(0xFFFFF0F5), width = 0.034f, shineDir = -1)
            blossom(
                scratch, pt(c, r * 1.14f, -138f), r * 0.175f, pink, 0.97f,
                rotDeg = -18f + 13f * sin(twoPi * p),
            )
            blossom(
                scratch, pt(c, r * 1.135f, 44f), r * 0.135f, pink, 0.94f,
                rotDeg = 24f - 11f * sin(twoPi * p + 1.4f),
            )
            for (i in 0 until 7) {
                val life = fract(p + hash01(i, 13))
                val deg = hash01(i, 14) * 360f + life * 72f
                val pos = pt(c, r * (1.15f + 0.10f * sin(twoPi * (2 * life + hash01(i, 15)))), deg)
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                feather(
                    scratch, pt(pos, -r * 0.05f, deg + 90f + life * 200f), deg + 90f + life * 200f,
                    len = r * (0.12f + hash01(i, 16) * 0.05f), width = r * 0.085f,
                    color = lerp(pink, Color.White, hash01(i, 17) * 0.55f), alpha = alpha * 0.92f,
                    veinColor = Color(0xFFEC4899),
                )
            }
        }

        "ocean" -> {
            metallicRing(scratch, c, r, p, Color(0xFF075985), Color(0xFF38BDF8), Color(0xFFE0F2FE), width = 0.034f)
            // Ombak beriak di busur bawah (tiga lapisan)
            val waveCols = arrayOf(Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFFBAE6FD))
            for (layer in 0 until 3) {
                scratch.reset()
                val dirSign = if (layer % 2 == 0) 1f else -1f
                for (s in 0..31) {
                    val deg = 28f + s * 4f
                    val rad = r * (1.11f + layer * 0.058f) +
                        r * 0.030f * sin((deg * PI / 180.0 * 5 + dirSign * twoPi * 2 * p + layer * 1.1f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                drawPath(
                    scratch, waveCols[layer], alpha = 0.78f + layer * 0.08f,
                    style = Stroke(r * (0.032f - layer * 0.006f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            // Buih + mutiara kecil di dasar + gelembung naik di sisi
            for (i in 0 until 6) {
                val pos = pt(c, r * 1.26f, 42f + i * 19f)
                drawCircle(Color.White, r * 0.020f, pos, alpha = 0.35f + 0.55f * pulse(p, 2, i * 0.21f))
            }
            gemDiamond(scratch, c, r, 90f, r * 0.070f, Color(0xFFBAE6FD))
            for (i in 0 until 5) {
                val life = fract(2 * p + hash01(i, 21))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.19f + 0.05f * sin(twoPi * (life * 2 + hash01(i, 22)))),
                    c.y + r * 0.68f - life * r * 1.36f,
                )
                val alpha = sin((PI * life).toFloat())
                ringStroke(pos, r * (0.030f + hash01(i, 23) * 0.026f), Color(0xFFBAE6FD), r * 0.014f, alpha = alpha * 0.9f)
                drawCircle(Color.White, r * 0.012f, Offset(pos.x - r * 0.016f, pos.y - r * 0.016f), alpha = alpha)
            }
        }

        // ---- Level 2–10: makin berlapis ----
        "aurora" -> {
            metallicRing(scratch, c, r, p, Color(0xFF134E4A), Color(0xFF34D399), Color(0xFFD1FAE5), width = 0.032f, shineDir = -1)
            val ribbonCols = arrayOf(Color(0xFF34D399), Color(0xFF2DD4BF), Color(0xFF818CF8))
            for (layer in 0 until 3) {
                scratch.reset()
                for (s in 0..39) {
                    val deg = -168f + s * 4f
                    val rad = r * (1.12f + layer * 0.065f) +
                        r * 0.034f * sin((deg * PI / 180.0 * 3 + twoPi * p + layer * 1.25f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                drawPath(
                    scratch, ribbonCols[layer], alpha = 0.48f - layer * 0.06f,
                    style = Stroke(r * (0.056f - layer * 0.010f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                if (layer == 0) {
                    drawPath(
                        scratch, Color(0xFFECFDF5), alpha = 0.50f,
                        style = Stroke(r * 0.013f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            starField(scratch, c, r, p, count = 8, salt = 31, color = Color.White, degFrom = -175f, degSpan = 170f)
            gemDiamond(scratch, c, r, 90f, r * 0.068f, Color(0xFF2DD4BF))
        }

        "crystal" -> {
            metallicRing(scratch, c, r, p, Color(0xFF155E75), Color(0xFF7DD3FC), Color.White, width = 0.034f, double = true)
            val light = Color(0xFFE0F2FE)
            val mid = Color(0xFF38BDF8)
            val deep = Color(0xFF0369A1)
            val cluster = arrayOf(
                Triple(-152f, 0.22f, 0.115f), Triple(-122f, 0.30f, 0.14f),
                Triple(-90f, 0.34f, 0.155f), Triple(-58f, 0.30f, 0.14f),
                Triple(-28f, 0.22f, 0.115f),
            )
            for ((index, shardDef) in cluster.withIndex()) {
                val (deg, len, width) = shardDef
                val breathe = 1f + 0.045f * pulse(p, 2, index * 0.17f)
                crystalShard(
                    scratch, pt(c, r * 1.04f, deg), deg,
                    r * len * breathe, r * width, light, mid, deep, 0.96f,
                )
            }
            crystalShard(scratch, pt(c, r * 1.04f, 168f), 168f, r * 0.16f, r * 0.09f, light, mid, deep, 0.92f)
            crystalShard(scratch, pt(c, r * 1.04f, 12f), 12f, r * 0.16f, r * 0.09f, light, mid, deep, 0.92f)
            gemDiamond(scratch, c, r, 90f, r * 0.075f, Color(0xFFA5F3FC))
            starField(scratch, c, r, p, count = 6, salt = 41, color = Color.White)
        }

        "volt" -> {
            metallicRing(scratch, c, r, p, Color(0xFF713F12), Color(0xFFFACC15), Color(0xFFFEF9C3), width = 0.034f, shineCycles = 2)
            // Busur listrik bergerigi halus di atas & bawah
            for (arcIndex in 0 until 2) {
                val from = if (arcIndex == 0) -162f else 18f
                for (pass in 0 until 2) {
                    scratch.reset()
                    for (s in 0..36) {
                        val deg = from + s * 4f
                        val jitter = r * 0.020f * sin((deg * PI / 180.0 * 11 + twoPi * 4 * p + arcIndex * 2.0f).toFloat())
                        val pos = pt(c, r * 1.15f + jitter, deg)
                        if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                    }
                    drawPath(
                        scratch,
                        if (pass == 0) Color(0xFFFACC15) else Color(0xFF67E8F9),
                        alpha = if (pass == 0) 0.30f else 0.55f,
                        style = Stroke(r * if (pass == 0) 0.030f else 0.015f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            for (i in 0 until 2) {
                val deg = if (i == 0) -14f else 194f
                val flicker = 0.55f + 0.45f * pulse(p, 6, i * 0.37f)
                bolt(scratch, pt(c, r * 1.19f, deg), deg, r * 0.19f, Color(0xFFFACC15), flicker)
            }
            embers(c, r, p, count = 6, salt = 51, color = Color(0xFFA5F3FC), cycles = 2)
        }

        "flame" -> {
            metallicRing(scratch, c, r, p, Color(0xFF7C2D12), Color(0xFFF97316), Color(0xFFFDE68A), width = 0.036f, shineCycles = 2)
            // Lidah api bergradien mengelilingi busur bawah, ujung melengkung ke atas-samping
            for (row in 0 until 2) {
                val count = if (row == 0) 11 else 10
                for (i in 0 until count) {
                    val deg = 18f + (i + row * 0.5f) * (144f / 10f)
                    val t = 1f - abs(deg - 90f) / 78f
                    val flicker = 0.88f + 0.12f * sin(twoPi * 3 * p + i * 2.1f + row * 1.3f)
                    val len = r * (0.17f + 0.20f * t) * flicker * (if (row == 0) 1f else 0.66f)
                    val sway = (if (deg < 90f) -1f else 1f) * r * 0.040f * t
                    flame(
                        scratch, pt(c, r * 1.03f, deg), deg, len, r * (0.105f + 0.055f * t),
                        outer = if (row == 0) Color(0xFFDC2626) else Color(0xFFF97316),
                        inner = Color(0xFFFBBF24),
                        alpha = if (row == 0) 0.96f else 0.85f, sway = sway,
                    )
                }
            }
            gemDiamond(scratch, c, r, -90f, r * 0.072f, Color(0xFFF59E0B))
            embers(c, r, p, count = 7, salt = 61, color = Color(0xFFFDBA74), cycles = 2)
        }

        "lava" -> {
            // Ring obsidian tebal-ramping dengan retakan berpijar
            ringStroke(c, r * 1.11f, Color(0xFFDC2626), r * 0.13f, alpha = 0.12f + 0.07f * pulse(p, 2))
            ringStroke(c, r * RING_R, Color(0xFF1C1917), r * 0.095f)
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(Color(0xFF1C1917), Color(0xFF44403C), Color(0xFF292524), Color(0xFF57534E), Color(0xFF1C1917)),
                    center = c,
                ),
                radius = r * RING_R, center = c, style = Stroke(r * 0.074f),
            )
            ringStroke(c, r * 1.028f, Color(0xFFA8A29E), r * 0.012f, alpha = 0.60f)
            for (i in 0 until 9) {
                val start = hash01(i, 71) * 360f
                val glow = 0.45f + 0.55f * pulse(p, 2, hash01(i, 72))
                arcSeg(c, r * RING_R, start, 13f + hash01(i, 73) * 14f, Color(0xFFEA580C), r * 0.038f, alpha = glow)
                arcSeg(c, r * RING_R, start + 2.5f, 8f, Color(0xFFFDE68A), r * 0.016f, alpha = glow)
            }
            arcSeg(c, r * RING_R, -90f + 360f * 2 * p - 26f, 52f, Color(0xFFFDBA74), r * 0.030f, alpha = 0.55f)
            sparkle(scratch, pt(c, r * RING_R, -90f + 360f * 2 * p), r * 0.09f, Color.White, 0.85f, rotDeg = 360f * p)
            // Serpihan obsidian di atas + tetesan lava di bawah
            for (deg in floatArrayOf(-118f, -90f, -62f)) {
                crystalShard(
                    scratch, pt(c, r * 1.06f, deg), deg, r * 0.20f, r * 0.11f,
                    Color(0xFF44403C), Color(0xFF292524), Color(0xFFEA580C), 0.97f,
                )
            }
            for (i in 0 until 3) {
                val deg = 64f + i * 26f
                val drip = 0.5f + 0.5f * sin(twoPi * p + i * 1.9f)
                val len = r * (0.12f + 0.09f * drip)
                flame(
                    scratch, pt(c, r * 1.05f, deg), deg, len, r * 0.082f,
                    Color(0xFFF97316), Color(0xFFFDE68A), 0.95f,
                )
                drawCircle(Color(0xFFFDE68A), r * 0.028f, pt(c, r * 1.05f + len, deg), alpha = 0.9f)
            }
            embers(c, r, p, count = 6, salt = 74, color = Color(0xFFFB923C))
        }

        "hologram" -> {
            metallicRing(scratch, c, r, p, Color(0xFF164E63), Color(0xFF22D3EE), Color.White, width = 0.030f, shineCycles = 2)
            val magenta = Color(0xFFF472B6)
            arcSeg(c, r * 1.15f, 360f * p + 24f, 72f, magenta, r * 0.020f, alpha = 0.75f)
            arcSeg(c, r * 1.15f, 360f * p + 204f, 52f, magenta, r * 0.020f, alpha = 0.60f)
            val dash = r * 0.13f
            val gap = r * 0.10f
            dashedRing(c, r * 1.21f, Color(0xFF22D3EE), r * 0.020f, dash, gap, p * (dash + gap) * 5, alpha = 0.60f)
            for (i in 0 until 6) {
                val deg = -360f * p + i * 60f + 18f
                val pos = pt(c, r * 1.21f, deg)
                val s = r * (0.042f + 0.014f * pulse(p, 5, i * 0.19f))
                rotate(deg + 45f, pos) {
                    drawRect(
                        color = if (i % 2 == 0) Color(0xFF22D3EE) else magenta,
                        topLeft = Offset(pos.x - s / 2, pos.y - s / 2),
                        size = Size(s, s), alpha = 0.85f,
                    )
                }
            }
        }

        "galaxy" -> {
            metallicRing(scratch, c, r, p, Color(0xFF312E81), Color(0xFF8B5CF6), Color(0xFFEDE9FE), width = 0.036f, double = true, shineDir = -1)
            // Dua lengan spiral bintang di luar ring
            for (arm in 0 until 2) {
                for (i in 0 until 16) {
                    val t = i / 15f
                    val deg = 360f * p + arm * 180f + t * 192f
                    val pos = pt(c, r * (1.04f + t * 0.28f), deg)
                    val twinkle = 0.35f + 0.65f * pulse(p, 3, hash01(i + arm * 40, 81))
                    drawCircle(
                        lerp(Color.White, if (arm == 0) Color(0xFF8B5CF6) else Color(0xFFEC4899), t),
                        r * (0.033f - t * 0.017f), pos, alpha = twinkle * (1f - t * 0.40f),
                    )
                }
            }
            starField(scratch, c, r, p, count = 8, salt = 84, color = Color.White)
            // Planet bercincin berorbit pelan
            val planet = pt(c, r * 1.20f, -360f * p + 38f)
            drawCircle(Color(0xFFF59E0B), r * 0.082f, planet)
            drawCircle(Color(0xFFFDE68A), r * 0.066f, Offset(planet.x - r * 0.016f, planet.y - r * 0.016f))
            rotate(-18f, planet) {
                drawOval(
                    color = Color(0xFFFCD34D),
                    topLeft = Offset(planet.x - r * 0.155f, planet.y - r * 0.045f),
                    size = Size(r * 0.31f, r * 0.09f),
                    alpha = 0.88f, style = Stroke(r * 0.020f),
                )
            }
        }

        "dragon_gold" -> {
            metallicRing(
                scratch, c, r, p, Color(0xFF92400E), Color(0xFFF59E0B), Color(0xFFFEF3C7),
                width = 0.036f, double = true,
            )
            dragonSlim(
                scratch, c, r, p,
                body = Color(0xFFD97706), belly = Color(0xFFFEF3C7), accent = Color(0xFFDC2626),
                headBaseDeg = -32f, spanDeg = 238f, dir = 1, pearl = false,
            )
            gemDiamond(scratch, c, r, 178f, r * 0.066f, Color(0xFFDC2626))
            gemDiamond(scratch, c, r, 2f, r * 0.066f, Color(0xFFDC2626))
            starField(scratch, c, r, p, count = 6, salt = 91, color = Color(0xFFFDE68A))
        }

        "crown_icon" -> {
            val gold = Color(0xFFF59E0B)
            val goldLight = Color(0xFFFDE68A)
            val goldDeep = Color(0xFF92400E)
            val flap = 4.5f * sin(twoPi * 2 * p)
            wingLayered(scratch, c, r, -1, goldDeep, gold, goldLight, flapDeg = flap, scale = 0.92f)
            wingLayered(scratch, c, r, 1, goldDeep, gold, goldLight, flapDeg = flap, scale = 0.92f)
            metallicRing(scratch, c, r, p, goldDeep, gold, goldLight, width = 0.040f, double = true)
            laurel(scratch, c, r, Color(0xFF65A30D), goldLight)
            gemDiamond(scratch, c, r, 0f, r * 0.072f, Color(0xFF3B82F6))
            gemDiamond(scratch, c, r, 90f, r * 0.072f, Color(0xFF10B981))
            gemDiamond(scratch, c, r, 180f, r * 0.072f, Color(0xFFEF4444))
            crownRefined(
                scratch, c, r, width = r * 0.64f, height = r * 0.37f,
                main = gold, light = goldLight, deep = goldDeep,
                gemColor = Color(0xFFEF4444), bob = r * 0.018f * sin(twoPi * 2 * p),
            )
            starField(scratch, c, r, p, count = 6, salt = 95, color = goldLight, degFrom = -175f, degSpan = 170f)
        }

        // ---- Streak ----
        "fireflies" -> {
            metallicRing(scratch, c, r, p, Color(0xFF2F3B1E), Color(0xFF9DBE5A), Color(0xFFECFCCB), width = 0.032f, shineDir = -1)
            // Ranting daun kecil di busur bawah
            for (side in intArrayOf(-1, 1)) {
                for (i in 0 until 3) {
                    val deg = 90f + side * (34f + i * 17f)
                    feather(
                        scratch, pt(c, r * 1.07f, deg), deg + side * 72f,
                        len = r * 0.20f, width = r * 0.080f,
                        color = lerp(Color(0xFF365314), Color(0xFF84CC16), i / 2.5f), alpha = 0.92f,
                    )
                }
            }
            for (i in 0 until 9) {
                val deg = hash01(i, 101) * 360f + 40f * sin(twoPi * p + i * 1.31f)
                val pos = pt(c, r * (1.16f + 0.10f * sin(twoPi * 2 * p + i * 2.17f)), deg)
                val glow = pulse(p, 3, hash01(i, 102))
                drawCircle(Color(0xFFBEF264), r * 0.075f * glow, pos, alpha = 0.20f * glow)
                drawCircle(Color(0xFFF7FEE7), r * 0.023f, pos, alpha = 0.35f + 0.65f * glow)
            }
        }

        "wings_silver" -> {
            val flap = 5.5f * sin(twoPi * 2 * p)
            wingLayered(
                scratch, c, r, -1, Color(0xFF94A3B8), Color(0xFFCBD5E1), Color.White,
                flapDeg = flap, scale = 1f,
            )
            wingLayered(
                scratch, c, r, 1, Color(0xFF94A3B8), Color(0xFFCBD5E1), Color.White,
                flapDeg = flap, scale = 1f,
            )
            metallicRing(scratch, c, r, p, Color(0xFF64748B), Color(0xFFCBD5E1), Color.White, width = 0.036f)
            gemDiamond(scratch, c, r, -90f, r * 0.064f, Color(0xFF93C5FD))
            // Bulu jatuh perlahan di sisi
            for (i in 0 until 3) {
                val life = fract(p + hash01(i, 111))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.24f + 0.05f * sin(twoPi * (2 * life + hash01(i, 112)))),
                    c.y - r * 0.62f + life * r * 1.24f,
                )
                feather(
                    scratch, pos, 90f + side * (16f + 22f * sin(twoPi * 2 * life)),
                    len = r * 0.165f, width = r * 0.068f,
                    color = Color.White, alpha = sin((PI * life).toFloat()) * 0.85f,
                    veinColor = Color(0xFF94A3B8),
                )
            }
        }

        "comet" -> {
            metallicRing(scratch, c, r, p, Color(0xFF1E3A8A), Color(0xFF60A5FA), Color(0xFFDBEAFE), width = 0.034f)
            starField(scratch, c, r, p, count = 9, salt = 121, color = Color(0xFFBFDBFE))
            // Dua komet berlawanan: ekor busur meruncing + kepala bercahaya
            for (k in 0 until 2) {
                val headDeg = 360f * p - 90f + k * 180f
                for (tail in 0 until 6) {
                    val t = tail / 5f
                    arcSeg(
                        c, r * 1.19f, headDeg - (tail + 1) * 13f, 11.5f,
                        lerp(Color.White, Color(0xFF2563EB), t),
                        r * (0.050f - 0.007f * tail), alpha = 0.72f - 0.11f * tail,
                    )
                }
                val head = pt(c, r * 1.19f, headDeg)
                drawCircle(Color(0xFF93C5FD), r * 0.105f, head, alpha = 0.30f)
                drawCircle(Color.White, r * 0.044f, head)
                sparkle(scratch, head, r * 0.105f, Color.White, 0.85f, rotDeg = headDeg)
            }
        }

        "phoenix" -> {
            metallicRing(scratch, c, r, p, Color(0xFF7C2D12), Color(0xFFFB923C), Color(0xFFFDE68A), width = 0.036f, shineCycles = 2)
            // Sayap api: bulu lidah api berlapis menyapu ke atas di kedua sisi
            val flap = sin(twoPi * 2 * p)
            for (side in intArrayOf(-1, 1)) {
                for (f in 0 until 5) {
                    val t = f / 4f
                    val dir = (if (side > 0) -78f + t * 62f else 258f - t * 62f) - side * 5f * flap
                    val base = Offset(c.x + side * r * 1.00f, c.y + r * (0.17f - t * 0.11f))
                    flame(
                        scratch, base, dir,
                        len = r * (0.57f - 0.18f * t) * (1f + 0.05f * sin(twoPi * 3 * p + f)),
                        width = r * 0.160f,
                        outer = lerp(Color(0xFFDC2626), Color(0xFFF97316), t),
                        inner = Color(0xFFFDE68A), alpha = 0.95f,
                        sway = side * r * 0.028f * flap,
                    )
                }
            }
            // Jambul api di puncak
            for (k in -1..1) {
                val deg = -90f + k * 19f
                flame(
                    scratch, pt(c, r * 1.03f, deg), deg,
                    len = r * (if (k == 0) 0.35f else 0.27f) * (1f + 0.06f * sin(twoPi * 3 * p + k)),
                    width = r * 0.115f,
                    outer = Color(0xFFEA580C), inner = Color(0xFFFDE68A), alpha = 0.96f,
                    sway = k * r * 0.02f,
                )
            }
            // Ekor membara di busur bawah
            for (k in -2..2) {
                val deg = 90f + k * 15f
                flame(
                    scratch, pt(c, r * 1.03f, deg), deg,
                    len = r * (0.38f - abs(k) * 0.045f), width = r * 0.125f,
                    outer = lerp(Color(0xFFF59E0B), Color(0xFFDC2626), abs(k) / 2.5f),
                    inner = Color(0xFFFDE68A), alpha = 0.94f,
                    sway = r * 0.035f * sin(twoPi * 2 * p + k * 1.2f),
                )
            }
            embers(c, r, p, count = 6, salt = 131, color = Color(0xFFFDBA74), cycles = 2)
        }

        "celestial_dragon" -> {
            metallicRing(
                scratch, c, r, p, Color(0xFF134E4A), Color(0xFF2DD4BF), Color(0xFFCCFBF1),
                width = 0.034f, double = true, shineDir = -1,
            )
            dragonSlim(
                scratch, c, r, p,
                body = Color(0xFF0F766E), belly = Color(0xFFCCFBF1), accent = Color(0xFFF59E0B),
                headBaseDeg = -148f, spanDeg = 238f, dir = -1, pearl = true,
            )
            cloudStroke(Offset(c.x - r * 0.78f, c.y + r * 1.13f), r * 0.18f, Color.White, 0.78f)
            cloudStroke(Offset(c.x + r * 0.78f, c.y + r * 1.13f), r * 0.18f, Color.White, 0.78f)
            starField(scratch, c, r, p, count = 5, salt = 141, color = Color(0xFF99F6E4), degFrom = -175f, degSpan = 170f)
        }

        // ---- Eksklusif developer: hitam–emas–merah, paling mewah ----
        ProfileBorders.DEVELOPER_ID -> {
            val gold = Color(0xFFD4AF37)
            val goldLight = Color(0xFFF6E2A0)
            val crimson = Color(0xFFDC2626)
            val flap = 4f * sin(twoPi * 2 * p)
            // Sayap gelap berurat emas
            wingLayered(
                scratch, c, r, -1, Color(0xFF111827), Color(0xFF292524), Color(0xFF44403C),
                flapDeg = flap, scale = 0.96f, veinColor = gold,
            )
            wingLayered(
                scratch, c, r, 1, Color(0xFF111827), Color(0xFF292524), Color(0xFF44403C),
                flapDeg = flap, scale = 0.96f, veinColor = gold,
            )
            // Ring emas ganda di atas obsidian + hairline merah di tepi foto
            ringStroke(c, r * 1.12f, crimson, r * 0.14f, alpha = 0.12f + 0.07f * pulse(p, 2))
            metallicRing(scratch, c, r, p, Color(0xFF451A03), gold, goldLight, width = 0.046f, double = true)
            ringStroke(c, r * 1.028f, crimson, r * 0.013f, alpha = 0.80f)
            arcSeg(c, r * 1.148f, -360f * p + 30f, 92f, crimson, r * 0.026f, alpha = 0.90f)
            arcSeg(c, r * 1.148f, -360f * p + 210f, 92f, crimson, r * 0.026f, alpha = 0.55f)
            laurel(scratch, c, r, Color(0xFF92400E), goldLight, alpha = 0.92f)
            gemDiamond(scratch, c, r, 0f, r * 0.078f, crimson)
            gemDiamond(scratch, c, r, 90f, r * 0.078f, crimson)
            gemDiamond(scratch, c, r, 180f, r * 0.078f, crimson)
            // Mahkota hitam-emas dengan permata merah
            crownRefined(
                scratch, c, r, width = r * 0.62f, height = r * 0.37f,
                main = Color(0xFF292524), light = Color(0xFF78716C), deep = Color(0xFF0C0A09),
                gemColor = crimson, bob = r * 0.016f * sin(twoPi * 2 * p),
            )
            starField(scratch, c, r, p, count = 7, salt = 151, color = goldLight)
        }
    }
}
