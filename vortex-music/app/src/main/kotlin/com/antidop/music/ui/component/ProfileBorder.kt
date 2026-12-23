/**
 * Antidop Musik Project (C) 2026
 *
 * Border profil animasi ala avatar decoration: murni Canvas (tanpa gambar eksternal).
 * Semua gerakan adalah fungsi fase p ∈ [0,1) dengan jumlah siklus bulat
 * (rotasi 360°·k·p, denyut sin(2π·k·p), partikel fract(k·p+offset) yang memudar
 * di kedua ujung hidupnya), sehingga loop menyambung mulus tanpa patahan.
 */
package com.antidop.music.ui.component

import android.content.Context
import android.widget.Toast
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.antidop.music.ui.theme.rememberReduceMotionEnabled
import com.antidop.music.utils.AppLocaleManager
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Katalog border + aturan unlock (level & streak existing, tanpa level palsu)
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
    val periodSec: Float = 9f,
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
        // --- Gratis sejak awal ---
        ProfileBorderDef("neon_orbit", "Neon Orbit", "Satelit neon mengelilingi profil", Color(0xFF22D3EE), periodSec = 8f),
        ProfileBorderDef("sakura", "Sakura Drift", "Kelopak sakura beterbangan", Color(0xFFF9A8D4), periodSec = 11f),
        ProfileBorderDef("ocean", "Gelombang Laut", "Ombak biru beriak + buih", Color(0xFF38BDF8), periodSec = 7f),
        // --- Hadiah level (makin tinggi makin mewah) ---
        ProfileBorderDef("aurora", "Aurora Borealis", "Tirai cahaya kutub menari", Color(0xFF34D399), minLevel = 2, periodSec = 12f),
        ProfileBorderDef("crystal", "Kristal Es", "Serpihan es berkilau dingin", Color(0xFFA5F3FC), minLevel = 3, periodSec = 10f),
        ProfileBorderDef("volt", "Petir Plasma", "Sengatan listrik menyambar", Color(0xFFFACC15), minLevel = 4, periodSec = 6f),
        ProfileBorderDef("flame", "Api Membara", "Lidah api mengelilingi profil", Color(0xFFF97316), minLevel = 5, periodSec = 5f),
        ProfileBorderDef("lava", "Lava Magma", "Batu vulkanik retak berpijar", Color(0xFFEF4444), minLevel = 6, periodSec = 9f),
        ProfileBorderDef("hologram", "Hologram Prism", "Glitch RGB + pindaian cahaya", Color(0xFF67E8F9), minLevel = 7, periodSec = 7f),
        ProfileBorderDef("galaxy", "Galaksi Nebula", "Lengan spiral + planet berorbit", Color(0xFFA78BFA), minLevel = 8, periodSec = 14f),
        ProfileBorderDef("dragon_gold", "Naga Emas", "Naga emas berputar menjaga profil", Color(0xFFF59E0B), minLevel = 9, periodSec = 12f),
        ProfileBorderDef("crown_icon", "Mahkota Ikon", "Mahkota permata + sayap + laurel", Color(0xFFFBBF24), minLevel = 10, periodSec = 10f),
        // --- Hadiah streak harian ---
        ProfileBorderDef("fireflies", "Kunang-Kunang", "Cahaya kecil berkelip di malam hari", Color(0xFFA3E635), minStreak = 3, periodSec = 9f),
        ProfileBorderDef("wings_silver", "Sayap Perak", "Sayap mengepak lembut di sisi profil", Color(0xFFE2E8F0), minStreak = 7, periodSec = 6f),
        ProfileBorderDef("comet", "Hujan Komet", "Komet melesat dengan ekor cahaya", Color(0xFF93C5FD), minStreak = 14, periodSec = 8f),
        ProfileBorderDef("phoenix", "Phoenix Bangkit", "Sayap api phoenix + ekor membara", Color(0xFFFB923C), minStreak = 30, periodSec = 7f),
        ProfileBorderDef("celestial_dragon", "Naga Langit", "Naga langit mengejar mutiara + awan", Color(0xFF2DD4BF), minStreak = 100, periodSec = 13f),
        // --- Eksklusif developer ---
        ProfileBorderDef(
            DEVELOPER_ID, "Antidop Prime", "Obsidian, merah darah & emas — khusus developer",
            Color(0xFFDC2626), developerOnly = true, periodSec = 10f,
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

/** Label istimewa akun developer (tanpa menampilkan email). */
@Composable
fun DeveloperLabel(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF450A0A), Color(0xFF991B1B), Color(0xFFDC2626), Color(0xFFB45309))
                )
            )
            .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.85f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(text = "◆", color = Color(0xFFFDE68A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "DEVELOPER",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp,
            maxLines = 1,
        )
        Text(text = "◆", color = Color(0xFFFDE68A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------------------------------
// Komponen dekorasi. Canvas diasumsikan 1,35× diameter avatar: cincin utama tepat
// di tepi lingkaran foto, sisanya ruang luapan untuk ornamen (sayap, mahkota, api).
// ---------------------------------------------------------------------------------------------

const val PROFILE_BORDER_OVERFLOW = 1.35f

@Composable
fun ProfileBorderDecoration(
    borderId: String,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
) {
    val def = remember(borderId) { ProfileBorders.byId(borderId) }
    val reduceMotion = rememberReduceMotionEnabled()
    var phase by remember(borderId) { mutableFloatStateOf(0.22f) }
    val scratch = remember { Path() }
    val shouldAnimate = animated && !reduceMotion && def != null && def.id != ProfileBorders.NONE_ID
    LaunchedEffect(borderId, shouldAnimate) {
        if (!shouldAnimate || def == null) return@LaunchedEffect
        var startNanos = -1L
        while (true) {
            withFrameNanos { frame ->
                if (startNanos < 0L) startNanos = frame
                val elapsedSec = (frame - startNanos) / 1_000_000_000f
                phase = (elapsedSec / def.periodSec) % 1f
            }
        }
    }
    if (def == null || def.id == ProfileBorders.NONE_ID) return
    Canvas(modifier) {
        // Membaca `phase` di fase draw: hanya canvas yang digambar ulang per frame,
        // tanpa rekomposisi. Satu clock per dekorasi, tanpa alokasi Path per frame.
        drawProfileBorder(def.id, phase, scratch)
    }
}

/** Pratinjau border dengan lingkaran avatar placeholder (untuk kartu & galeri). */
@Composable
fun ProfileBorderPreview(
    def: ProfileBorderDef,
    size: Dp,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    dimmed: Boolean = false,
) {
    Box(modifier.size(size).alpha(if (dimmed) 0.5f else 1f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size / PROFILE_BORDER_OVERFLOW)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(def.accent.copy(alpha = 0.85f), Color(0xFF111827))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = def.name.firstOrNull()?.uppercase() ?: "A",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = (size.value * 0.24f).sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        ProfileBorderDecoration(def.id, Modifier.fillMaxSize(), animated = animated)
    }
}

// ---------------------------------------------------------------------------------------------
// Galeri pemilih border
// ---------------------------------------------------------------------------------------------

@Composable
fun ProfileBorderPickerDialog(
    selectedId: String,
    level: Int,
    streakDays: Int,
    isDeveloper: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val cardBg = if (dark) Color(0xFF171C26) else Color.White
    val pageBg = if (dark) Color(0xFF0C0F16) else Color(0xFFF4F6F9)
    val fg = if (dark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val sub = fg.copy(alpha = 0.62f)
    val hairline = fg.copy(alpha = 0.08f)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(pageBg)
                .border(1.dp, hairline, RoundedCornerShape(24.dp))
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = AppLocaleManager.localized("Profile Border", "Border Profil"),
                        color = fg, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = AppLocaleManager.localized(
                            "Level $level • $streakDays-day streak — unlock fancier borders as you grow",
                            "Level $level • Streak $streakDays hari — makin naik, makin mewah bordernya",
                        ),
                        color = sub, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                }
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(1.dp, hairline, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(14.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 100.dp),
                modifier = Modifier.heightIn(max = 520.dp),
                contentPadding = PaddingValues(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(ProfileBorders.all, key = { it.id }) { def ->
                    val unlocked = def.isUnlocked(level, streakDays, isDeveloper)
                    val selected = def.id == selectedId
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(
                                width = if (selected) 1.6.dp else 1.dp,
                                color = if (selected) def.accent else hairline,
                                shape = RoundedCornerShape(18.dp),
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
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            ProfileBorderPreview(def, size = 74.dp, dimmed = !unlocked)
                            if (selected) {
                                Box(
                                    Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(def.accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = def.name,
                            color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = when {
                                selected -> AppLocaleManager.localized("Equipped", "Terpasang")
                                unlocked -> def.requirementLabel()
                                else -> AppLocaleManager.localized("Locked • ${def.requirementLabel()}", "Terkunci • ${def.requirementLabel()}")
                            },
                            color = if (selected) def.accent else sub,
                            fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Mesin gambar Canvas. R = radius avatar; semua ukuran relatif terhadap R.
// ---------------------------------------------------------------------------------------------

private fun fract(x: Float): Float = x - floor(x)
private fun pulse(p: Float, cycles: Int, offset: Float = 0f): Float =
    0.5f + 0.5f * sin((2.0 * PI * (cycles * p + offset)).toFloat())

/** Acak deterministik dari indeks (stabil antar-frame, tanpa alokasi). */
private fun hash01(i: Int, salt: Int = 0): Float = fract(sin(i * 12.9898f + salt * 78.233f) * 43758.547f)

private fun pt(c: Offset, radius: Float, deg: Float): Offset {
    val rad = (deg * PI / 180.0).toFloat()
    return Offset(c.x + cos(rad) * radius, c.y + sin(rad) * radius)
}

private fun DrawScope.ring(c: Offset, radius: Float, color: Color, width: Float, alpha: Float = 1f) {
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

/** Bintang 4 sudut (kilau). */
private fun DrawScope.sparkle(scratch: Path, center: Offset, size: Float, color: Color, alpha: Float, rotDeg: Float = 0f) {
    if (alpha <= 0.01f || size <= 0f) return
    rotate(rotDeg, center) {
        scratch.reset()
        val w = size * 0.22f
        scratch.moveTo(center.x, center.y - size)
        scratch.quadraticBezierTo(center.x + w, center.y - w, center.x + size, center.y)
        scratch.quadraticBezierTo(center.x + w, center.y + w, center.x, center.y + size)
        scratch.quadraticBezierTo(center.x - w, center.y + w, center.x - size, center.y)
        scratch.quadraticBezierTo(center.x - w, center.y - w, center.x, center.y - size)
        scratch.close()
        drawPath(scratch, color, alpha = alpha)
    }
}

/** Lidah api / kelopak: ujung menunjuk keluar pada sudut [deg]. */
private fun DrawScope.flameTongue(
    scratch: Path, base: Offset, deg: Float, length: Float, width: Float,
    color: Color, alpha: Float, sway: Float = 0f,
) {
    rotate(deg + 90f, base) {
        scratch.reset()
        scratch.moveTo(base.x - width / 2, base.y)
        scratch.quadraticBezierTo(base.x - width * 0.62f, base.y - length * 0.55f, base.x + sway, base.y - length)
        scratch.quadraticBezierTo(base.x + width * 0.62f, base.y - length * 0.55f, base.x + width / 2, base.y)
        scratch.quadraticBezierTo(base.x, base.y + width * 0.28f, base.x - width / 2, base.y)
        scratch.close()
        drawPath(scratch, color, alpha = alpha)
    }
}

/** Serpihan kristal / berlian memanjang menunjuk keluar. */
private fun DrawScope.shard(
    scratch: Path, base: Offset, deg: Float, length: Float, width: Float,
    color: Color, alpha: Float, fill: Boolean = true,
) {
    rotate(deg + 90f, base) {
        scratch.reset()
        scratch.moveTo(base.x, base.y - length)
        scratch.lineTo(base.x + width / 2, base.y - length * 0.25f)
        scratch.lineTo(base.x + width * 0.3f, base.y + length * 0.18f)
        scratch.lineTo(base.x - width * 0.3f, base.y + length * 0.18f)
        scratch.lineTo(base.x - width / 2, base.y - length * 0.25f)
        scratch.close()
        if (fill) drawPath(scratch, color, alpha = alpha)
        else drawPath(scratch, color, alpha = alpha, style = Stroke(width * 0.16f, join = StrokeJoin.Round))
    }
}

private fun DrawScope.bolt(scratch: Path, center: Offset, deg: Float, size: Float, color: Color, alpha: Float, width: Float) {
    rotate(deg + 90f, center) {
        scratch.reset()
        scratch.moveTo(center.x + size * 0.18f, center.y - size)
        scratch.lineTo(center.x - size * 0.34f, center.y + size * 0.08f)
        scratch.lineTo(center.x - size * 0.02f, center.y + size * 0.08f)
        scratch.lineTo(center.x - size * 0.2f, center.y + size)
        scratch.lineTo(center.x + size * 0.36f, center.y - size * 0.14f)
        scratch.lineTo(center.x + size * 0.04f, center.y - size * 0.14f)
        scratch.close()
        drawPath(scratch, color, alpha = alpha)
        drawPath(scratch, Color.White, alpha = alpha * 0.55f, style = Stroke(width * 0.4f, join = StrokeJoin.Round))
    }
}

/** Sayap berbulu di satu sisi (side = -1 kiri, +1 kanan), mengepak sebesar [flapDeg]. */
private fun DrawScope.wing(
    c: Offset, r: Float, side: Int, color: Color, alpha: Float,
    flapDeg: Float, featherLen: Float, feathers: Int = 5,
) {
    val origin = Offset(c.x + side * r * 0.88f, c.y + r * 0.08f)
    rotate(side * flapDeg, origin) {
        for (f in 0 until feathers) {
            val t = f.toFloat() / (feathers - 1).coerceAtLeast(1)
            val dirDeg = if (side > 0) -62f + t * 96f else 180f + 62f - t * 96f
            val len = featherLen * (1f - t * 0.34f)
            val mid = pt(origin, len * 0.52f, dirDeg)
            rotate(dirDeg, mid) {
                drawOval(
                    color = lerp(color, Color.White, t * 0.35f),
                    topLeft = Offset(mid.x - len / 2, mid.y - len * 0.15f),
                    size = Size(len, len * 0.3f),
                    alpha = alpha * (0.95f - t * 0.3f),
                )
            }
        }
    }
}

/** Mahkota di puncak lingkaran. [bob] = geser vertikal animasi. */
private fun DrawScope.crown(
    scratch: Path, c: Offset, r: Float, width: Float, height: Float,
    main: Color, dark: Color, bob: Float, gemA: Color, gemB: Color, gemC: Color,
) {
    val baseY = c.y - r * 0.94f + bob
    val left = c.x - width / 2
    val right = c.x + width / 2
    scratch.reset()
    scratch.moveTo(left, baseY)
    scratch.lineTo(left + width * 0.04f, baseY - height * 0.78f)
    scratch.lineTo(c.x - width * 0.24f, baseY - height * 0.34f)
    scratch.lineTo(c.x, baseY - height)
    scratch.lineTo(c.x + width * 0.24f, baseY - height * 0.34f)
    scratch.lineTo(right - width * 0.04f, baseY - height * 0.78f)
    scratch.lineTo(right, baseY)
    scratch.close()
    drawPath(scratch, Brush.verticalGradient(listOf(lerp(main, Color.White, 0.45f), main, dark)))
    drawPath(scratch, dark, alpha = 0.55f, style = Stroke(r * 0.022f, join = StrokeJoin.Round))
    // Pita dasar + permata
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(dark, main, dark)),
        topLeft = Offset(left, baseY - height * 0.2f),
        size = Size(width, height * 0.24f),
        cornerRadius = CornerRadius(height * 0.1f, height * 0.1f),
    )
    drawCircle(gemA, r * 0.055f, Offset(left + width * 0.04f, baseY - height * 0.84f))
    drawCircle(gemB, r * 0.07f, Offset(c.x, baseY - height * 1.06f))
    drawCircle(gemC, r * 0.055f, Offset(right - width * 0.04f, baseY - height * 0.84f))
    drawCircle(gemB, r * 0.045f, Offset(c.x, baseY - height * 0.08f))
    drawCircle(gemA, r * 0.035f, Offset(c.x - width * 0.28f, baseY - height * 0.08f))
    drawCircle(gemC, r * 0.035f, Offset(c.x + width * 0.28f, baseY - height * 0.08f))
}

/** Naga berputar mengelilingi lingkaran; kepala memimpin, badan mengikuti di belakang. */
private fun DrawScope.dragon(
    scratch: Path, c: Offset, r: Float, p: Float,
    body: Color, belly: Color, accent: Color, thickness: Float, spanDeg: Float, pearl: Boolean,
) {
    val headDeg = -90f + 360f * p
    val segments = 26
    // Badan: gambar dari ekor ke kepala agar kepala di lapisan teratas
    for (i in segments downTo 0) {
        val t = i.toFloat() / segments
        val deg = headDeg - t * spanDeg
        val wave = sin((2.0 * PI * (2 * p - t * 1.6f)).toFloat()) * r * 0.055f
        val center = pt(c, r * 1.02f + wave, deg)
        val segR = thickness * (1f - t * 0.72f) * (0.82f + 0.18f * sin((PI * (1f - t)).toFloat()))
        // Sirip punggung
        if (i % 3 == 0 && i in 2 until segments - 2) {
            val finBase = pt(c, r * 1.02f + wave + segR * 0.7f, deg)
            flameTongue(scratch, finBase, deg, segR * 1.5f, segR * 1.1f, accent, 0.9f)
        }
        drawCircle(lerp(body, accent, t * 0.45f), segR, center)
        drawCircle(belly, segR * 0.52f, pt(center, segR * 0.34f, deg + 180f), alpha = 0.85f)
        // Kaki kecil
        if (i == 6 || i == 17) {
            val foot = pt(center, segR * 1.25f, deg + 55f)
            drawLine(body, center, foot, segR * 0.55f, StrokeCap.Round)
            for (claw in -1..1) {
                drawLine(accent, foot, pt(foot, segR * 0.55f, deg + 55f + claw * 32f), segR * 0.2f, StrokeCap.Round)
            }
        }
    }
    // Sirip ekor
    val tailDeg = headDeg - spanDeg
    val tailCenter = pt(c, r * 1.02f, tailDeg)
    for (k in -1..1) {
        flameTongue(scratch, tailCenter, tailDeg - 90f + k * 34f, thickness * 2.4f, thickness * 1.3f, accent, 0.95f)
    }
    // Sayap di dekat kepala, mengepak 3× per loop
    val wingT = 0.16f
    val wingDeg = headDeg - wingT * spanDeg
    val wingBase = pt(c, r * 1.06f, wingDeg)
    val flap = sin((2.0 * PI * 3 * p).toFloat())
    for (f in 0 until 4) {
        val dir = wingDeg - 38f + f * 26f + flap * 13f
        val len = r * (0.52f - f * 0.07f)
        val mid = pt(wingBase, len * 0.5f, dir)
        rotate(dir, mid) {
            drawOval(
                color = lerp(accent, Color.White, 0.18f),
                topLeft = Offset(mid.x - len / 2, mid.y - len * 0.13f),
                size = Size(len, len * 0.26f),
                alpha = 0.92f - f * 0.13f,
            )
        }
    }
    // Kepala (moncong searah gerak: tangen lingkaran)
    val headCenter = pt(c, r * 1.04f, headDeg)
    val hs = thickness * 1.55f
    rotate(headDeg + 90f, headCenter) {
        // Surai runcing di belakang kepala
        for (k in -2..2) {
            flameTongue(
                scratch, Offset(headCenter.x - hs * 0.55f, headCenter.y + k * hs * 0.34f),
                180f + k * 22f, hs * 0.95f, hs * 0.5f, accent, 0.95f,
            )
        }
        // Tanduk
        drawLine(accent, Offset(headCenter.x - hs * 0.25f, headCenter.y - hs * 0.55f),
            Offset(headCenter.x - hs * 0.95f, headCenter.y - hs * 1.05f), hs * 0.17f, StrokeCap.Round)
        drawLine(accent, Offset(headCenter.x - hs * 0.1f, headCenter.y - hs * 0.68f),
            Offset(headCenter.x - hs * 0.62f, headCenter.y - hs * 1.25f), hs * 0.14f, StrokeCap.Round)
        // Tengkorak + moncong + rahang
        drawCircle(body, hs * 0.78f, headCenter)
        drawOval(body, Offset(headCenter.x + hs * 0.25f, headCenter.y - hs * 0.42f), Size(hs * 1.25f, hs * 0.72f))
        drawOval(belly, Offset(headCenter.x + hs * 0.42f, headCenter.y + hs * 0.16f), Size(hs * 1.0f, hs * 0.4f))
        // Gigi taring
        for (k in 0..2) {
            val tx = headCenter.x + hs * (0.72f + k * 0.3f)
            scratch.reset()
            scratch.moveTo(tx, headCenter.y + hs * 0.22f)
            scratch.lineTo(tx + hs * 0.11f, headCenter.y + hs * 0.22f)
            scratch.lineTo(tx + hs * 0.05f, headCenter.y + hs * 0.46f)
            scratch.close()
            drawPath(scratch, Color.White)
        }
        // Mata + lubang hidung + kumis
        drawCircle(Color.White, hs * 0.21f, Offset(headCenter.x + hs * 0.28f, headCenter.y - hs * 0.34f))
        drawCircle(Color(0xFF111827), hs * 0.11f, Offset(headCenter.x + hs * 0.34f, headCenter.y - hs * 0.34f))
        drawCircle(accent, hs * 0.09f, Offset(headCenter.x + hs * 1.32f, headCenter.y - hs * 0.2f))
        scratch.reset()
        scratch.moveTo(headCenter.x + hs * 1.3f, headCenter.y + hs * 0.05f)
        scratch.quadraticBezierTo(
            headCenter.x + hs * 0.7f, headCenter.y + hs * 0.75f,
            headCenter.x - hs * 0.15f, headCenter.y + hs * 0.95f,
        )
        drawPath(scratch, accent, style = Stroke(hs * 0.09f, cap = StrokeCap.Round))
    }
    if (pearl) {
        val pearlCenter = pt(c, r * 1.14f, headDeg + 30f)
        val glow = 0.55f + 0.45f * pulse(p, 2)
        drawCircle(Color(0xFF99F6E4), r * 0.2f * glow, pearlCenter, alpha = 0.28f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White, Color(0xFF5EEAD4), Color(0xFF0F766E)),
                center = pearlCenter, radius = r * 0.13f,
            ),
            r * 0.13f, pearlCenter,
        )
        sparkle(scratch, pearlCenter, r * 0.24f * glow, Color.White, 0.75f, rotDeg = 90f * p)
    }
}

private fun DrawScope.drawProfileBorder(id: String, p: Float, scratch: Path) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val r = size.minDimension / 2f / PROFILE_BORDER_OVERFLOW
    val twoPi = (2.0 * PI).toFloat()

    when (id) {
        "neon_orbit" -> {
            val cyan = Color(0xFF22D3EE); val violet = Color(0xFFA78BFA)
            ring(c, r * 1.03f, cyan, r * 0.045f, alpha = 0.35f + 0.2f * pulse(p, 2))
            dashedRing(c, r * 1.14f, violet, r * 0.035f, r * 0.34f, r * 0.22f, -p * (r * 0.56f) * 4, alpha = 0.8f)
            dashedRing(c, r * 0.97f, cyan, r * 0.028f, r * 0.18f, r * 0.3f, p * (r * 0.48f) * 3, alpha = 0.65f)
            for (i in 0 until 3) {
                val deg = 360f * p + i * 120f
                val col = if (i == 1) violet else cyan
                arcSeg(c, r * 1.14f, deg - 46f, 42f, col, r * 0.05f, alpha = 0.4f)
                val dot = pt(c, r * 1.14f, deg)
                drawCircle(col, r * 0.11f, dot, alpha = 0.3f)
                drawCircle(Color.White, r * 0.055f, dot)
                drawCircle(col, r * 0.04f, dot)
            }
        }

        "sakura" -> {
            val pink = Color(0xFFF9A8D4); val deep = Color(0xFFEC4899)
            ring(c, r * 1.02f, pink, r * 0.04f, alpha = 0.55f)
            arcSeg(c, r * 1.02f, 360f * p - 90f, 120f, deep, r * 0.055f, alpha = 0.8f)
            for (i in 0 until 11) {
                val life = fract(p + hash01(i, 3))
                val deg = hash01(i, 4) * 360f + life * 130f
                val radius = r * (1.04f + 0.16f * sin(twoPi * (2 * life + hash01(i, 5))))
                val pos = pt(c, radius, deg)
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                val petalSize = r * (0.13f + hash01(i, 6) * 0.09f)
                rotate(deg + 90f + life * 260f, pos) {
                    drawOval(
                        color = lerp(pink, Color.White, hash01(i, 7) * 0.6f),
                        topLeft = Offset(pos.x - petalSize / 2, pos.y - petalSize * 0.34f),
                        size = Size(petalSize, petalSize * 0.68f),
                        alpha = alpha * 0.95f,
                    )
                    drawCircle(deep, petalSize * 0.14f, pos, alpha = alpha * 0.7f)
                }
            }
        }

        "ocean" -> {
            val blues = arrayOf(Color(0xFF0369A1), Color(0xFF0EA5E9), Color(0xFF7DD3FC))
            for (layer in 0 until 3) {
                scratch.reset()
                val baseR = r * (0.99f + layer * 0.075f)
                val amp = r * (0.045f - layer * 0.008f)
                val waves = 6 + layer * 2
                val dir = if (layer % 2 == 0) 1 else -1
                for (s in 0..72) {
                    val deg = s * 5f
                    val rad = baseR + amp * sin((deg * PI / 180.0 * waves + dir * twoPi * 2 * p).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                scratch.close()
                drawPath(scratch, blues[layer], alpha = 0.55f + layer * 0.18f,
                    style = Stroke(r * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // Buih + gelembung naik di sisi
            for (i in 0 until 9) {
                val life = fract(2 * p + hash01(i, 11))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.08f + 0.07f * sin(twoPi * (life * 2 + hash01(i, 12)))),
                    c.y + r * 0.85f - life * r * 1.7f,
                )
                val alpha = sin((PI * life).toFloat())
                ring(pos, r * (0.035f + hash01(i, 13) * 0.045f), Color(0xFFBAE6FD), r * 0.018f, alpha = alpha * 0.9f)
                drawCircle(Color.White, r * 0.016f, Offset(pos.x - r * 0.02f, pos.y - r * 0.02f), alpha = alpha)
            }
        }

        "aurora" -> {
            val cols = arrayOf(Color(0xFF34D399), Color(0xFF2DD4BF), Color(0xFF818CF8), Color(0xFFC084FC))
            for (layer in 0 until 4) {
                val radius = r * (1.0f + layer * 0.055f)
                val start = -210f + layer * 14f + 26f * sin(twoPi * p + layer * 1.3f)
                arcSeg(c, radius, start, 235f, cols[layer], r * 0.075f, alpha = 0.34f - layer * 0.05f)
                arcSeg(c, radius, start + 180f, 90f, cols[layer], r * 0.05f, alpha = 0.2f)
            }
            // Sinar tirai cahaya
            for (i in 0 until 28) {
                val deg = -195f + i * (215f / 27f)
                val wave = 0.5f + 0.5f * sin(twoPi * (2 * p) + i * 0.55f)
                val inner = pt(c, r * 1.0f, deg)
                val outer = pt(c, r * (1.08f + 0.14f * wave), deg)
                drawLine(lerp(cols[0], cols[3], i / 27f), inner, outer, r * 0.028f, StrokeCap.Round, alpha = 0.16f + 0.4f * wave)
            }
            for (i in 0 until 12) {
                val pos = pt(c, r * (1.1f + hash01(i, 21) * 0.14f), hash01(i, 22) * 360f)
                sparkle(scratch, pos, r * 0.07f, Color.White, 0.25f + 0.65f * pulse(p, 3, hash01(i, 23)))
            }
        }

        "crystal" -> {
            val ice = Color(0xFFA5F3FC); val deep = Color(0xFF38BDF8)
            ring(c, r * 1.01f, ice, r * 0.05f, alpha = 0.75f)
            ring(c, r * 0.96f, deep, r * 0.025f, alpha = 0.5f)
            for (i in 0 until 14) {
                val deg = i * (360f / 14f) + 7f * sin(twoPi * p + i)
                val big = i % 2 == 0
                val len = r * (if (big) 0.3f else 0.19f) * (1f + 0.1f * pulse(p, 2, i * 0.13f))
                val base = pt(c, r * 1.0f, deg)
                shard(scratch, base, deg, len, r * (if (big) 0.17f else 0.12f),
                    lerp(deep, Color.White, if (big) 0.55f else 0.3f), 0.92f)
                shard(scratch, base, deg, len, r * (if (big) 0.17f else 0.12f), Color.White, 0.65f, fill = false)
            }
            for (i in 0 until 7) {
                val pos = pt(c, r * 1.16f, i * 51.4f + 20f)
                sparkle(scratch, pos, r * 0.1f, Color.White, pulse(p, 2, i / 7f), rotDeg = 45f * p + i * 20f)
            }
        }

        "volt" -> {
            val yellow = Color(0xFFFACC15); val cyan = Color(0xFF67E8F9)
            // Cincin listrik bergerigi (kontinu di sudut & fase → loop mulus)
            scratch.reset()
            for (s in 0..90) {
                val deg = s * 4f
                val jitter = r * 0.035f * sin((deg * PI / 180.0 * 9 + twoPi * 3 * p).toFloat()) +
                    r * 0.022f * sin((deg * PI / 180.0 * 23 - twoPi * 5 * p).toFloat())
                val pos = pt(c, r * 1.05f + jitter, deg)
                if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
            }
            scratch.close()
            drawPath(scratch, cyan, alpha = 0.35f, style = Stroke(r * 0.09f, join = StrokeJoin.Round))
            drawPath(scratch, yellow, alpha = 0.95f, style = Stroke(r * 0.04f, join = StrokeJoin.Round))
            for (i in 0 until 3) {
                val deg = 360f * p + i * 120f + 30f
                val flicker = pulse(p, 6, i * 0.37f)
                bolt(scratch, pt(c, r * 1.13f, deg), deg, r * 0.24f, yellow, 0.35f + 0.65f * flicker, r * 0.04f)
            }
            for (i in 0 until 10) {
                val life = fract(3 * p + hash01(i, 31))
                val deg = hash01(i, 32) * 360f
                val pos = pt(c, r * (1.06f + life * 0.2f), deg)
                drawCircle(cyan, r * 0.028f, pos, alpha = (1f - life) * 0.9f)
            }
        }

        "flame" -> {
            ring(c, r * 1.0f, Color(0xFF7C2D12), r * 0.07f, alpha = 0.9f)
            for (i in 0 until 18) {
                val deg = i * 20f
                val flicker = 0.72f + 0.28f * sin(twoPi * 3 * p + i * 2.39f) +
                    0.14f * sin(twoPi * 5 * p + i * 5.1f)
                val base = pt(c, r * 0.99f, deg)
                val sway = r * 0.05f * sin(twoPi * 2 * p + i * 1.7f)
                flameTongue(scratch, base, deg, r * 0.34f * flicker, r * 0.21f, Color(0xFFDC2626), 0.92f, sway)
                flameTongue(scratch, base, deg, r * 0.26f * flicker, r * 0.15f, Color(0xFFF97316), 0.95f, sway * 0.7f)
                flameTongue(scratch, base, deg, r * 0.16f * flicker, r * 0.09f, Color(0xFFFDE68A), 0.98f, sway * 0.4f)
            }
            for (i in 0 until 12) {
                val life = fract(2 * p + hash01(i, 41))
                val deg = hash01(i, 42) * 360f + life * 26f
                val pos = pt(c, r * (1.12f + life * 0.16f), deg)
                drawCircle(Color(0xFFFDBA74), r * 0.03f * (1f - life * 0.5f), pos,
                    alpha = sin((PI * life).toFloat()) * 0.95f)
            }
        }

        "lava" -> {
            ring(c, r * 1.04f, Color(0xFF1C1917), r * 0.13f)
            ring(c, r * 1.04f, Color(0xFF44403C), r * 0.13f, alpha = 0.55f)
            for (i in 0 until 11) {
                val start = i * (360f / 11f) + hash01(i, 51) * 14f
                val glow = 0.45f + 0.55f * pulse(p, 2, hash01(i, 52))
                arcSeg(c, r * 1.04f, start, 17f + hash01(i, 53) * 13f, Color(0xFFEA580C), r * 0.055f, alpha = glow)
                arcSeg(c, r * 1.04f, start + 3f, 10f, Color(0xFFFDE68A), r * 0.024f, alpha = glow)
            }
            // Tetesan lava di bawah
            for (i in 0 until 4) {
                val deg = 58f + i * 21f
                val drip = 0.5f + 0.5f * sin(twoPi * p + i * 1.9f)
                val base = pt(c, r * 1.08f, deg)
                flameTongue(scratch, base, deg, r * (0.1f + 0.16f * drip), r * 0.09f, Color(0xFFF97316), 0.95f)
                drawCircle(Color(0xFFFDE68A), r * 0.032f, pt(c, r * (1.16f + 0.16f * drip), deg), alpha = 0.9f)
            }
            for (i in 0 until 8) {
                val life = fract(p + hash01(i, 54))
                val pos = pt(c, r * (1.14f + life * 0.14f), hash01(i, 55) * 360f)
                drawCircle(Color(0xFFFB923C), r * 0.026f, pos, alpha = sin((PI * life).toFloat()) * 0.85f)
            }
        }

        "hologram" -> {
            val cyan = Color(0xFF22D3EE); val magenta = Color(0xFFF472B6)
            val glitch = if (pulse(p, 4) > 0.92f) r * 0.035f else 0f
            ring(Offset(c.x - r * 0.022f - glitch, c.y), r * 1.05f, magenta, r * 0.04f, alpha = 0.55f)
            ring(Offset(c.x + r * 0.022f + glitch, c.y), r * 1.05f, cyan, r * 0.04f, alpha = 0.75f)
            dashedRing(c, r * 1.16f, cyan, r * 0.03f, r * 0.16f, r * 0.12f, -p * (r * 0.28f) * 6, alpha = 0.8f)
            // Sapuan pindaian
            arcSeg(c, r * 1.05f, 360f * p - 90f, 54f, Color.White, r * 0.075f, alpha = 0.5f)
            arcSeg(c, r * 0.97f, -360f * p, 80f, magenta, r * 0.03f, alpha = 0.6f)
            // Bit data kotak berorbit
            for (i in 0 until 10) {
                val deg = -360f * p + i * 36f
                val pos = pt(c, r * 1.16f, deg)
                val s = r * (0.05f + 0.03f * pulse(p, 5, i * 0.19f))
                rotate(deg + 45f, pos) {
                    drawRect(
                        color = if (i % 2 == 0) cyan else magenta,
                        topLeft = Offset(pos.x - s / 2, pos.y - s / 2),
                        size = Size(s, s), alpha = 0.9f,
                    )
                }
            }
        }

        "galaxy" -> {
            val violet = Color(0xFF8B5CF6); val pink = Color(0xFFEC4899)
            ring(c, r * 1.06f, violet, r * 0.16f, alpha = 0.22f + 0.1f * pulse(p, 1))
            ring(c, r * 1.03f, Color(0xFF312E81), r * 0.05f, alpha = 0.9f)
            // Dua lengan spiral bintang berputar
            for (arm in 0 until 2) {
                for (i in 0 until 22) {
                    val t = i / 21f
                    val deg = 360f * p + arm * 180f + t * 215f
                    val radius = r * (0.98f + t * 0.24f)
                    val pos = pt(c, radius, deg)
                    val twinkle = 0.35f + 0.65f * pulse(p, 3, hash01(i + arm * 40, 61))
                    drawCircle(
                        lerp(Color.White, if (arm == 0) violet else pink, t),
                        r * (0.045f - t * 0.026f), pos, alpha = twinkle * (1f - t * 0.45f),
                    )
                }
            }
            for (i in 0 until 14) {
                val pos = pt(c, r * (1.05f + hash01(i, 62) * 0.2f), hash01(i, 63) * 360f)
                sparkle(scratch, pos, r * 0.075f, Color.White, 0.2f + 0.8f * pulse(p, 4, hash01(i, 64)))
            }
            // Planet bercincin berorbit
            val planetDeg = -360f * p + 40f
            val planet = pt(c, r * 1.17f, planetDeg)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFDE68A), Color(0xFFF59E0B)), planet, r * 0.11f), r * 0.1f, planet)
            rotate(-18f, planet) {
                drawOval(
                    color = Color(0xFFFCD34D),
                    topLeft = Offset(planet.x - r * 0.19f, planet.y - r * 0.055f),
                    size = Size(r * 0.38f, r * 0.11f),
                    alpha = 0.85f, style = Stroke(r * 0.028f),
                )
            }
        }

        "dragon_gold" -> {
            ring(c, r * 1.0f, Color(0xFF92400E), r * 0.05f, alpha = 0.8f)
            arcSeg(c, r * 1.0f, 360f * p - 90f, 140f, Color(0xFFFBBF24), r * 0.06f, alpha = 0.9f)
            dragon(
                scratch, c, r, p,
                body = Color(0xFFF59E0B), belly = Color(0xFFFEF3C7),
                accent = Color(0xFFDC2626), thickness = r * 0.13f, spanDeg = 205f, pearl = false,
            )
            for (i in 0 until 8) {
                val pos = pt(c, r * 1.22f, i * 45f + 18f)
                sparkle(scratch, pos, r * 0.09f, Color(0xFFFDE68A), pulse(p, 2, i / 8f), rotDeg = 90f * p)
            }
        }

        "crown_icon" -> {
            val gold = Color(0xFFF59E0B); val goldLight = Color(0xFFFDE68A); val goldDark = Color(0xFF92400E)
            wing(c, r, -1, Color(0xFFFDE68A), 0.95f, flapDeg = 7f * sin(twoPi * 2 * p), featherLen = r * 0.52f)
            wing(c, r, 1, Color(0xFFFDE68A), 0.95f, flapDeg = 7f * sin(twoPi * 2 * p), featherLen = r * 0.52f)
            ring(c, r * 1.03f, gold, r * 0.07f)
            ring(c, r * 0.965f, goldLight, r * 0.028f, alpha = 0.9f)
            dashedRing(c, r * 1.11f, goldLight, r * 0.03f, r * 0.12f, r * 0.2f, -p * (r * 0.32f) * 5, alpha = 0.75f)
            // Permata mengelilingi cincin
            val gems = arrayOf(Color(0xFFEF4444), Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFA855F7))
            for (i in 0 until 12) {
                val deg = i * 30f + 15f
                if (abs(deg - 270f) < 42f) continue // ruang mahkota
                val pos = pt(c, r * 1.03f, deg)
                drawCircle(gems[i % 4], r * 0.045f * (0.85f + 0.3f * pulse(p, 3, i * 0.17f)), pos)
                drawCircle(Color.White, r * 0.016f, Offset(pos.x - r * 0.014f, pos.y - r * 0.014f), alpha = 0.9f)
            }
            // Laurel di bawah
            for (side in intArrayOf(-1, 1)) {
                for (i in 0 until 5) {
                    val deg = 90f + side * (18f + i * 15f)
                    val pos = pt(c, r * 1.1f, deg)
                    rotate(deg + side * 38f, pos) {
                        drawOval(
                            color = lerp(Color(0xFF65A30D), goldLight, i / 6f),
                            topLeft = Offset(pos.x - r * 0.11f, pos.y - r * 0.04f),
                            size = Size(r * 0.22f, r * 0.08f), alpha = 0.95f,
                        )
                    }
                }
            }
            crown(
                scratch, c, r, width = r * 0.78f, height = r * 0.46f,
                main = gold, dark = goldDark, bob = r * 0.03f * sin(twoPi * 2 * p),
                gemA = Color(0xFFEF4444), gemB = Color(0xFF3B82F6), gemC = Color(0xFF10B981),
            )
            for (i in 0 until 6) {
                val life = fract(p + hash01(i, 71))
                val pos = Offset(c.x + (hash01(i, 72) - 0.5f) * r * 1.9f, c.y - r * 1.15f + life * r * 0.5f)
                sparkle(scratch, pos, r * 0.08f, goldLight, sin((PI * life).toFloat()) * 0.9f, rotDeg = life * 90f)
            }
        }

        "fireflies" -> {
            dashedRing(c, r * 1.02f, Color(0xFF365314), r * 0.04f, r * 0.22f, r * 0.16f, p * (r * 0.38f) * 3, alpha = 0.9f)
            for (i in 0 until 15) {
                val wander = hash01(i, 81) * 360f + 46f * sin(twoPi * p + i * 1.31f) + 30f * p * (if (i % 2 == 0) 1 else -1) * 2
                val radius = r * (1.05f + 0.13f * sin(twoPi * 2 * p + i * 2.17f))
                val pos = pt(c, radius, wander)
                val glow = pulse(p, 3, hash01(i, 82))
                drawCircle(Color(0xFFBEF264), r * 0.11f * glow, pos, alpha = 0.22f * glow)
                drawCircle(Color(0xFFECFCCB), r * 0.032f, pos, alpha = 0.35f + 0.65f * glow)
            }
        }

        "wings_silver" -> {
            val silver = Color(0xFFE2E8F0)
            val flap = 9f * sin(twoPi * 2 * p)
            wing(c, r, -1, silver, 0.98f, flapDeg = flap, featherLen = r * 0.62f, feathers = 6)
            wing(c, r, 1, silver, 0.98f, flapDeg = flap, featherLen = r * 0.62f, feathers = 6)
            ring(c, r * 1.02f, silver, r * 0.05f, alpha = 0.9f)
            arcSeg(c, r * 1.02f, 360f * p - 90f, 100f, Color.White, r * 0.065f, alpha = 0.95f)
            arcSeg(c, r * 1.02f, 360f * p + 90f, 100f, Color(0xFF94A3B8), r * 0.065f, alpha = 0.8f)
            // Bulu jatuh
            for (i in 0 until 5) {
                val life = fract(p + hash01(i, 91))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.12f + 0.08f * sin(twoPi * (2 * life + hash01(i, 92)))),
                    c.y - r * 0.75f + life * r * 1.55f,
                )
                rotate(side * (24f + 30f * sin(twoPi * 2 * life)), pos) {
                    drawOval(
                        color = Color.White,
                        topLeft = Offset(pos.x - r * 0.1f, pos.y - r * 0.035f),
                        size = Size(r * 0.2f, r * 0.07f),
                        alpha = sin((PI * life).toFloat()) * 0.9f,
                    )
                }
            }
        }

        "comet" -> {
            ring(c, r * 1.03f, Color(0xFF1E3A8A), r * 0.06f, alpha = 0.9f)
            for (i in 0 until 16) {
                val pos = pt(c, r * (1.06f + hash01(i, 101) * 0.18f), hash01(i, 102) * 360f)
                sparkle(scratch, pos, r * 0.06f, Color(0xFFBFDBFE), 0.2f + 0.8f * pulse(p, 3, hash01(i, 103)))
            }
            for (k in 0 until 3) {
                val headDeg = 360f * p + k * 120f
                for (tail in 0 until 14) {
                    val t = tail / 13f
                    val pos = pt(c, r * 1.12f, headDeg - t * 74f)
                    drawCircle(
                        lerp(Color.White, Color(0xFF2563EB), t),
                        r * 0.075f * (1f - t * 0.85f), pos, alpha = (1f - t) * 0.85f,
                    )
                }
                val head = pt(c, r * 1.12f, headDeg)
                drawCircle(Color(0xFF93C5FD), r * 0.16f, head, alpha = 0.35f)
                sparkle(scratch, head, r * 0.17f, Color.White, 0.95f, rotDeg = headDeg)
            }
        }

        "phoenix" -> {
            ring(c, r * 1.0f, Color(0xFF7C2D12), r * 0.06f, alpha = 0.9f)
            arcSeg(c, r * 1.0f, 360f * p, 160f, Color(0xFFF97316), r * 0.075f, alpha = 0.85f)
            // Sayap api: bulu lidah api membentang dari puncak
            val flap = sin(twoPi * 2 * p)
            for (side in intArrayOf(-1, 1)) {
                for (f in 0 until 5) {
                    val t = f / 4f
                    val deg = -90f + side * (24f + t * 78f) + side * flap * 7f
                    val base = pt(c, r * 0.94f, -90f + side * 16f)
                    val len = r * (0.58f - t * 0.2f) * (1f + 0.08f * sin(twoPi * 3 * p + f))
                    flameTongue(scratch, base, deg, len, r * 0.17f,
                        lerp(Color(0xFFDC2626), Color(0xFFF59E0B), t), 0.94f,
                        sway = side * r * 0.04f * flap)
                    flameTongue(scratch, base, deg, len * 0.62f, r * 0.1f, Color(0xFFFDE68A), 0.9f)
                }
            }
            // Kepala phoenix + jambul
            val head = Offset(c.x, c.y - r * 1.12f + r * 0.03f * flap)
            for (k in -2..2) {
                flameTongue(scratch, head, -90f + k * 26f, r * 0.3f, r * 0.1f, Color(0xFFF97316), 0.95f)
            }
            drawCircle(Color(0xFFEA580C), r * 0.13f, head)
            scratch.reset()
            scratch.moveTo(head.x - r * 0.05f, head.y + r * 0.02f)
            scratch.lineTo(head.x + r * 0.05f, head.y + r * 0.02f)
            scratch.lineTo(head.x, head.y + r * 0.17f)
            scratch.close()
            drawPath(scratch, Color(0xFFFBBF24))
            drawCircle(Color.White, r * 0.04f, Offset(head.x - r * 0.05f, head.y - r * 0.03f))
            drawCircle(Color.White, r * 0.04f, Offset(head.x + r * 0.05f, head.y - r * 0.03f))
            // Ekor membara menjuntai di bawah
            for (k in -2..2) {
                val deg = 90f + k * 17f
                val base = pt(c, r * 0.98f, deg)
                val sway = r * 0.07f * sin(twoPi * 2 * p + k * 1.2f)
                flameTongue(scratch, base, deg, r * (0.42f - abs(k) * 0.06f), r * 0.13f,
                    lerp(Color(0xFFF59E0B), Color(0xFFDC2626), abs(k) / 2.5f), 0.94f, sway)
            }
            for (i in 0 until 10) {
                val life = fract(2 * p + hash01(i, 111))
                val pos = pt(c, r * (1.14f + life * 0.12f), hash01(i, 112) * 360f + life * 20f)
                drawCircle(Color(0xFFFDBA74), r * 0.028f, pos, alpha = sin((PI * life).toFloat()) * 0.9f)
            }
        }

        "celestial_dragon" -> {
            ring(c, r * 0.99f, Color(0xFF134E4A), r * 0.05f, alpha = 0.85f)
            arcSeg(c, r * 0.99f, -360f * p, 150f, Color(0xFF2DD4BF), r * 0.06f, alpha = 0.85f)
            dragon(
                scratch, c, r, p,
                body = Color(0xFF0D9488), belly = Color(0xFFCCFBF1),
                accent = Color(0xFFF59E0B), thickness = r * 0.145f, spanDeg = 245f, pearl = true,
            )
            // Awan melayang di bawah
            for (i in 0 until 3) {
                val drift = r * 0.1f * sin(twoPi * p + i * 2.1f)
                val baseX = c.x + (i - 1) * r * 0.62f + drift
                val baseY = c.y + r * 1.14f
                val cloud = Color.White.copy(alpha = 0.82f)
                drawCircle(cloud, r * 0.13f, Offset(baseX - r * 0.13f, baseY))
                drawCircle(cloud, r * 0.17f, Offset(baseX, baseY - r * 0.06f))
                drawCircle(cloud, r * 0.12f, Offset(baseX + r * 0.14f, baseY))
            }
        }

        ProfileBorders.DEVELOPER_ID -> {
            val crimson = Color(0xFFDC2626); val gold = Color(0xFFF59E0B); val goldLight = Color(0xFFFDE68A)
            // Halo merah berdenyut + cincin obsidian
            ring(c, r * 1.13f, crimson, r * 0.1f, alpha = 0.16f + 0.14f * pulse(p, 2))
            ring(c, r * 1.04f, Color(0xFF09090B), r * 0.13f)
            ring(c, r * 1.04f, crimson, r * 0.045f, alpha = 0.95f)
            arcSeg(c, r * 1.04f, 360f * p - 90f, 130f, goldLight, r * 0.07f, alpha = 0.95f)
            arcSeg(c, r * 1.04f, 360f * p + 90f, 130f, crimson, r * 0.07f, alpha = 0.95f)
            dashedRing(c, r * 0.965f, gold, r * 0.026f, r * 0.14f, r * 0.1f, p * (r * 0.24f) * 6, alpha = 0.85f)
            // Berlian emas berputar berlawanan arah
            for (i in 0 until 8) {
                val deg = -360f * p + i * 45f
                val pos = pt(c, r * 1.17f, deg)
                shard(scratch, pos, deg, r * 0.17f, r * 0.11f,
                    if (i % 2 == 0) gold else crimson, 0.96f)
                drawCircle(Color.White, r * 0.02f, pt(c, r * 1.22f, deg), alpha = 0.9f)
            }
            // Kurung kode </> di kiri-kanan
            val bracketW = r * 0.045f
            for (side in intArrayOf(-1, 1)) {
                val bx = c.x + side * r * 1.24f
                val by = c.y
                val s = r * 0.17f
                scratch.reset()
                scratch.moveTo(bx + side * s * 0.7f, by - s)
                scratch.lineTo(bx - side * s * 0.55f, by)
                scratch.lineTo(bx + side * s * 0.7f, by + s)
                drawPath(scratch, goldLight, style = Stroke(bracketW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            crown(
                scratch, c, r, width = r * 0.62f, height = r * 0.38f,
                main = crimson, dark = Color(0xFF450A0A), bob = r * 0.025f * sin(twoPi * 2 * p),
                gemA = goldLight, gemB = Color.White, gemC = goldLight,
            )
            for (i in 0 until 8) {
                val pos = pt(c, r * 1.26f, i * 45f + 22f)
                sparkle(scratch, pos, r * 0.085f, goldLight, pulse(p, 3, i / 8f), rotDeg = -90f * p)
            }
        }
    }
}
