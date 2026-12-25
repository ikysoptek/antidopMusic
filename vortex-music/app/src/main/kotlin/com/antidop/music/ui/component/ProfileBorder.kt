/**
 * Antidop Musik Project (C) 2026
 *
 * Border profil animasi ala avatar decoration: murni Canvas (tanpa gambar eksternal).
 * BORDER v2 — komposisi ARTWORK per kelompok tema, bukan ring yang sekadar
 * dibesarkan: tema sayap (Overdrive/Divine/Apocalypse/Badai Naga/Chaos Nova)
 * adalah adegan sayap raksasa hampir selebar kartu dengan avatar hanya sekitar
 * 35% lebar artwork (kanvas 2,65x diameter foto, ujung sayap sekitar 2,3R);
 * Hellfire/Aura Anime api/aura bergerigi memenuhi area pratinjau (2,55x);
 * tema medium detail rame (2,45x); gratis ring ringkas (2,25x). R = radius
 * foto, ring metalik tetap memeluk foto di 1,065R. Seluruh dekorasi di-clip
 * keluar lingkaran foto (clipPath even-odd), jadi sayap/api/katana benar-benar
 * tampil DI BELAKANG foto profil dan tidak pernah menutupi wajah.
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import kotlin.math.sqrt

// ---------------------------------------------------------------------------------------------
// Katalog border + aturan unlock (id & struktur unlock TIDAK berubah: kompatibel data lama)
// ---------------------------------------------------------------------------------------------

enum class BorderMissionKind { SONGS_PLAYED, LISTEN_HOURS }

/** Misi khusus border dari statistik NYATA yang tercatat aplikasi. */
class BorderMission(val kind: BorderMissionKind, val target: Int) {
    fun progress(songsPlayed: Int, listenHours: Int): Int = when (kind) {
        BorderMissionKind.SONGS_PLAYED -> songsPlayed
        BorderMissionKind.LISTEN_HOURS -> listenHours
    }
    fun unitLabel(): String = when (kind) {
        BorderMissionKind.SONGS_PLAYED ->
            AppLocaleManager.localized("songs played", "lagu diputar")
        BorderMissionKind.LISTEN_HOURS ->
            AppLocaleManager.localized("hours listened", "jam dengar")
    }
}

private fun formatMissionNumber(value: Int): String =
    value.toString().reversed().chunked(3).joinToString(".").reversed()

class ProfileBorderDef(
    val id: String,
    val name: String,
    val tagline: String,
    val accent: Color,
    val minLevel: Int = 1,
    val minStreak: Int = 0,
    val developerOnly: Boolean = false,
    /** Misi khusus (statistik nyata); null = jalur level/streak/gratis/dev. */
    val mission: BorderMission? = null,
    /** Durasi satu loop penuh (detik). */
    val periodSec: Float = 10f,
) {
    /**
     * Komposisi artwork v2: rasio lebar kanvas terhadap diameter foto.
     * Makin besar, makin kecil avatar relatif terhadap adegan efeknya.
     * Sayap raksasa 2,65 (avatar sekitar 35% lebar kartu picker), api/aura
     * penuh 2,55, medium detail 2,45, gratis/tanpa border 2,25.
     */
    val artworkOverflow: Float
        get() = when (id) {
            "overdrive", "divine", "apocalypse", "badai_naga",
            "naga_emas_agung", "phoenix_abadi", "mahkota_langit", "raja_langit",
            "abad_cahaya" -> 2.65f
            "hellfire", "aura_anime" -> 2.65f
            ProfileBorders.NONE_ID, "neon_orbit", "sakura", "ocean" -> 2.25f
            else -> 2.70f
        }

    fun isUnlocked(
        level: Int,
        streakDays: Int,
        isDeveloper: Boolean,
        songsPlayed: Int = 0,
        listenHours: Int = 0,
    ): Boolean = when {
        developerOnly -> isDeveloper
        isDeveloper -> true
        mission != null -> mission!!.progress(songsPlayed, listenHours) >= mission!!.target
        else -> level >= minLevel && streakDays >= minStreak
    }

    fun requirementLabel(): String = when {
        developerOnly -> AppLocaleManager.localized("Developer only", "Khusus Developer")
        mission != null -> AppLocaleManager.localized(
            "Mission: ${formatMissionNumber(mission!!.target)} ${mission!!.unitLabel()}",
            "Misi: ${formatMissionNumber(mission!!.target)} ${mission!!.unitLabel()}",
        )
        minStreak > 0 -> AppLocaleManager.localized("$minStreak-day streak", "Streak $minStreak hari")
        minLevel > 1 -> "Level $minLevel"
        id == ProfileBorders.NONE_ID -> AppLocaleManager.localized("No border", "Tanpa border")
        else -> AppLocaleManager.localized("Free", "Gratis")
    }

    /** Progres misi nyata "742/1.000 lagu diputar"; null bila bukan misi. */
    fun missionProgressLabel(songsPlayed: Int, listenHours: Int): String? {
        val m = mission ?: return null
        val current = m.progress(songsPlayed, listenHours).coerceAtMost(m.target)
        return "${formatMissionNumber(current)}/${formatMissionNumber(m.target)} ${m.unitLabel()}"
    }

    fun missionProgressFraction(songsPlayed: Int, listenHours: Int): Float {
        val m = mission ?: return 1f
        return (m.progress(songsPlayed, listenHours).toFloat() / m.target).coerceIn(0f, 1f)
    }

    /** Badge kartu picker: syarat nyata, huruf kapital ala referensi. */
    fun badgeLabel(): String = when {
        developerOnly -> AppLocaleManager.localized("DEVELOPER ONLY", "KHUSUS DEVELOPER")
        mission != null -> AppLocaleManager.localized(
            "MISSION ${formatMissionNumber(mission!!.target)} " +
                if (mission!!.kind == BorderMissionKind.SONGS_PLAYED) "SONGS" else "HOURS",
            "MISI ${formatMissionNumber(mission!!.target)} " +
                if (mission!!.kind == BorderMissionKind.SONGS_PLAYED) "LAGU" else "JAM",
        )
        minStreak > 0 -> AppLocaleManager.localized("STREAK $minStreak DAYS", "STREAK $minStreak HARI")
        minLevel > 1 -> "LEVEL $minLevel"
        else -> AppLocaleManager.localized("FREE", "GRATIS")
    }
}

object ProfileBorders {
    const val NONE_ID = "none"
    const val DEVELOPER_ID = "apocalypse"
    private const val DEFAULT_ID = "neon_orbit"

    // Urutan daftar = urutan tab Koleksi: tanpa border + gratis dulu, lalu
    // katalog 24 sesuai urutan referensi. Aturan unlock final pengguna:
    // Overdrive = hadiah level maksimum (Lv10), Divine = hadiah streak
    // maksimum (100 hari), Apocalypse + Badai Naga = khusus developer,
    // sisanya bebas acak: gratis / level / streak / misi statistik nyata.
    // TANPA harga/Beli/VIP — harga di video referensi UI lama, jangan hidup.
    val all: List<ProfileBorderDef> = listOf(
        ProfileBorderDef(NONE_ID, "Tanpa Border", "Polos, tanpa dekorasi", Color(0xFF94A3B8)),
        // --- Gratis sejak awal: TIDAK diubah dari versi sebelumnya ---
        ProfileBorderDef("neon_orbit", "Neon Orbit", "Ring neon + satelit kecil berorbit", Color(0xFF22D3EE), periodSec = 8f),
        ProfileBorderDef("sakura", "Sakura Drift", "Ring rose-gold + kelopak melayang", Color(0xFFF2A7C3), periodSec = 10f),
        ProfileBorderDef("ocean", "Gelombang Laut", "Ring biru + ombak di busur bawah", Color(0xFF38BDF8), periodSec = 8f),
        // --- Katalog referensi (24) ---
        ProfileBorderDef("overdrive", "Overdrive", "Cyberpunk: sayap hologram, laser, glitch, aliran data", Color(0xFF22D3EE), minLevel = 10, periodSec = 7f),
        ProfileBorderDef("divine", "Divine", "Sayap malaikat raksasa, halo, sinar surgawi, rune emas", Color(0xFFF6E2A0), minStreak = 100, periodSec = 10f),
        ProfileBorderDef("apocalypse", "Apocalypse", "Api, petir, meteor, gelombang kejut sekaligus", Color(0xFFF97316), developerOnly = true, periodSec = 7f),
        ProfileBorderDef("badai_naga", "Badai Naga", "Sayap naga raksasa, tornado, badai petir, aurora", Color(0xFF2DD4BF), developerOnly = true, periodSec = 9f),
        ProfileBorderDef("frost", "Frost", "Kristal es tumbuh, salju turun perlahan", Color(0xFF7DD3FC), minLevel = 3, periodSec = 10f),
        ProfileBorderDef("rasi_bintang", "Rasi Bintang", "Peta bintang berpendar dengan garis rasi", Color(0xFFA5B4FC), minStreak = 7, periodSec = 12f),
        ProfileBorderDef("emas_klasik", "Emas Klasik", "Cincin emas berukir, kilau klasik elegan", Color(0xFFD4AF37), periodSec = 10f),
        ProfileBorderDef(
            "chaos_nova", "Chaos Nova", "Bintang warna-warni, semua efek sekaligus — paling ramai",
            Color(0xFFA855F7),
            mission = BorderMission(BorderMissionKind.SONGS_PLAYED, 5000),
            periodSec = 8f,
        ),
        ProfileBorderDef("tinta_sumi", "Tinta Sumi", "Sapuan kuas tinta dan stempel merah", Color(0xFFE2E8F0), minLevel = 6, periodSec = 11f),
        ProfileBorderDef("supernova", "Supernova", "Ledakan bintang, gelombang kejut, pecahan cahaya", Color(0xFFFBBF24), mission = BorderMission(BorderMissionKind.LISTEN_HOURS, 150), periodSec = 8f),
        ProfileBorderDef("sakura_bloom", "Sakura", "Kelopak sakura beterbangan lembut", Color(0xFFF472B6), minLevel = 4, periodSec = 10f),
        ProfileBorderDef("petir", "Petir", "Busur listrik melompat tanpa henti", Color(0xFFFACC15), minLevel = 5, periodSec = 6f),
        ProfileBorderDef("bayangan", "Bayangan", "Kabut gelap berpusar, mata ungu menyala", Color(0xFF8B5CF6), minStreak = 30, periodSec = 11f),
        ProfileBorderDef("neon_cyber", "Neon Cyber", "Cincin heksagon neon dengan glitch", Color(0xFF22D3EE), minLevel = 7, periodSec = 7f),
        ProfileBorderDef("ombak_laut", "Ombak Laut", "Gelombang biru dan gelembung naik", Color(0xFF38BDF8), periodSec = 8f),
        ProfileBorderDef("hellfire", "Hellfire", "Api neraka berlapis, bara dan bola api, ultra ramai", Color(0xFFEF4444), mission = BorderMission(BorderMissionKind.SONGS_PLAYED, 2500), periodSec = 6f),
        ProfileBorderDef("prisma", "Prisma", "Cincin pelangi berputar dengan pecahan prisma", Color(0xFFF472B6), minLevel = 9, periodSec = 9f),
        ProfileBorderDef("aura_anime", "Aura Anime", "Aura power-up bergerigi, garis kecepatan, kilat ala anime", Color(0xFFFDE68A), minStreak = 14, periodSec = 6f),
        ProfileBorderDef("katana", "Katana", "Dua katana bersilang dan sabetan kilat", Color(0xFFCBD5E1), minLevel = 8, periodSec = 8f),
        ProfileBorderDef("hologram", "Hologram", "HUD futuristik berputar dengan garis pindai", Color(0xFF67E8F9), minLevel = 9, periodSec = 8f),
        ProfileBorderDef("lubang_hitam", "Lubang Hitam", "Cakram akresi miring, partikel terhisap ke dalam", Color(0xFFFB923C), mission = BorderMission(BorderMissionKind.SONGS_PLAYED, 1000), periodSec = 10f),
        ProfileBorderDef("clockwork", "Clockwork", "Roda gigi kuningan berputar, jarum jam, uap", Color(0xFFD97706), mission = BorderMission(BorderMissionKind.LISTEN_HOURS, 50), periodSec = 12f),
        ProfileBorderDef("sulur_hutan", "Sulur Hutan", "Sulur daun melingkar dan kunang-kunang", Color(0xFF4ADE80), minStreak = 3, periodSec = 10f),
        ProfileBorderDef("pixel_retro", "Pixel Retro", "Bingkai 8-bit berpiksel, nostalgia arcade", Color(0xFF4ADE80), periodSec = 8f),
        // --- Tambahan rombak animasi: gratis sedikit mewah ---
        ProfileBorderDef("mutiara_senja", "Mutiara Senja", "Mutiara berpendar bergiliran di bawah langit senja", Color(0xFFF9A8D4), periodSec = 9f),
        ProfileBorderDef("daun_emas", "Daun Emas", "Daun emas berputar terbawa angin mengelilingi foto", Color(0xFFF59E0B), periodSec = 10f),
        ProfileBorderDef("kristal_ungu", "Kristal Ungu", "Gugusan ametis berdenyut cahaya dari dalam", Color(0xFFC084FC), periodSec = 9f),
        ProfileBorderDef("pita_bintang", "Pita Bintang", "Pita cahaya dan komet kecil mengelilingi foto", Color(0xFF93C5FD), periodSec = 8f),
        // --- Tambahan level (Lv2 yang dulu kosong, Lv6, pendamping Lv10) ---
        ProfileBorderDef("karang_merah", "Karang Merah", "Karang bergoyang, gelembung dan ikan kecil berenang", Color(0xFFFB7185), minLevel = 2, periodSec = 9f),
        ProfileBorderDef("aurora_kutub", "Aurora Kutub", "Tirai aurora bergelombang di langit kutub bersalju", Color(0xFF34D399), minLevel = 6, periodSec = 11f),
        ProfileBorderDef("raja_langit", "Raja Langit", "Sayap emas raja langit, mahkota dan permata berorbit cepat", Color(0xFFFACC15), minLevel = 10, periodSec = 7f),
        // --- Tambahan streak (21, 60, pendamping streak maksimum 100) ---
        ProfileBorderDef("api_biru", "Api Biru", "Lidah api biru menjilat mengelilingi ring", Color(0xFF38BDF8), minStreak = 21, periodSec = 6f),
        ProfileBorderDef("bulan_purnama", "Bulan Purnama", "Fase bulan mengelilingi foto di bawah bintang", Color(0xFFE2E8F0), minStreak = 60, periodSec = 12f),
        ProfileBorderDef("abad_cahaya", "Abad Cahaya", "Sayap cahaya raksasa, pilar sinar dan halo abad keemasan", Color(0xFFFFF7CC), minStreak = 100, periodSec = 10f),
        // --- Tambahan khusus developer: paling mewah dan ramai ---
        ProfileBorderDef("naga_emas_agung", "Naga Emas Agung", "Naga emas melingkari foto, sayap naga dan koin cahaya", Color(0xFFF59E0B), developerOnly = true, periodSec = 8f),
        ProfileBorderDef("phoenix_abadi", "Phoenix Abadi", "Sayap api phoenix mengepak, bara naik tanpa padam", Color(0xFFF97316), developerOnly = true, periodSec = 7f),
        ProfileBorderDef("gerbang_void", "Gerbang Void", "Portal void berputar berlawanan, retakan dimensi menyambar", Color(0xFFA78BFA), developerOnly = true, periodSec = 9f),
        ProfileBorderDef("mahkota_langit", "Mahkota Langit", "Mahkota emas melayang, sinar langit dan permata berorbit", Color(0xFFFDE68A), developerOnly = true, periodSec = 8f),
    )

    /**
     * Migrasi pilihan tersimpan dari katalog lama ke padanan tier terdekat
     * (syarat padanan tidak pernah lebih tinggi dari syarat border lama,
     * jadi pengguna tidak kehilangan border terpasangnya).
     */
    private val legacyMigration: Map<String, String> = mapOf(
        "aurora" to "emas_klasik",
        "crystal" to "frost",
        "volt" to "petir",
        "flame" to "tinta_sumi",
        "lava" to "bayangan",
        "galaxy" to "lubang_hitam",
        "dragon_gold" to "badai_naga",
        "crown_icon" to "hellfire",
        "fireflies" to "sulur_hutan",
        "wings_silver" to "clockwork",
        "comet" to "aura_anime",
        "phoenix" to "apocalypse",
        "celestial_dragon" to "divine",
        "antidop_prime" to DEVELOPER_ID,
    )

    /** Id efektif setelah migrasi katalog lama (id baru/gratis apa adanya). */
    fun migrateId(id: String?): String? = if (id == null) null else legacyMigration[id] ?: id

    fun byId(id: String?): ProfileBorderDef? = all.firstOrNull { it.id == migrateId(id) }

    /** Skor tier tab Rank: gratis < level < misi < streak < developer. */
    fun tierScore(def: ProfileBorderDef): Int = when {
        def.developerOnly -> 10_000
        def.minStreak > 0 -> 1_000 + def.minStreak
        def.mission != null -> 500 + (def.mission!!.target / 10).coerceAtMost(400)
        def.minLevel > 1 -> def.minLevel * 10
        else -> 0
    }

    /**
     * Border efektif yang ditampilkan. Pilihan tersimpan yang belum/sudah tidak
     * terbuka (streak reset, logout developer) jatuh ke border gratis, bukan
     * mengunci pengguna di border yang tidak berhak ia pakai.
     */
    fun resolve(
        selectedId: String?,
        level: Int,
        streakDays: Int,
        isDeveloper: Boolean,
        songsPlayed: Int = 0,
        listenHours: Int = 0,
    ): ProfileBorderDef {
        val selected = byId(selectedId)
        if (selected != null &&
            selected.isUnlocked(level, streakDays, isDeveloper, songsPlayed, listenHours)
        ) return selected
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
// Komponen dekorasi. Kanvas diasumsikan 2,4x diameter avatar: ring utama di luar
// tepi lingkaran foto (celah bersih), sisanya ruang luapan untuk ornamen.
// ---------------------------------------------------------------------------------------------

const val PROFILE_BORDER_OVERFLOW = 2.4f

/**
 * Ukur anak sebesar [canvasSize] tetapi laporkan footprint layout hanya
 * [footprintSize], digambar terpusat meluap keluar footprint.
 *
 * Ini WAJIB untuk dekorasi yang lebih besar dari kotak avatarnya: tanpa ini,
 * Modifier.size(kanvas) di dalam parent yang lebih kecil di-coerce Compose ke
 * batas parent (kanvas menyusut, ring jatuh di DALAM foto dan ornamen hilang).
 * Dengan modifier ini kanvas benar-benar sebesar [canvasSize] (= 2,4x diameter
 * foto) sementara layout di sekitarnya hanya menyediakan [footprintSize];
 * luapannya tidak ter-clip selama ancestor tidak memasang clip dan ada padding
 * kartu yang cukup (diatur di ProfileScreen).
 */
fun Modifier.profileBorderOverflowSize(canvasSize: Dp, footprintSize: Dp): Modifier =
    profileBorderArtworkSize(canvasSize, footprintSize, footprintSize)

/**
 * Varian persegi panjang: kanvas artwork persegi [canvasSize] digambar terpusat
 * di footprint [footprintWidth] x [footprintHeight] yang lebih pendek (kartu
 * picker: area artwork lebar tapi tidak setinggi lebarnya, seperti referensi).
 * Luapan vertikal artwork tidak ter-clip selama ancestor tidak memasang clip.
 */
fun Modifier.profileBorderArtworkSize(
    canvasSize: Dp,
    footprintWidth: Dp,
    footprintHeight: Dp,
): Modifier =
    this.layout { measurable, _ ->
        val canvasPx = canvasSize.roundToPx()
        val widthPx = footprintWidth.roundToPx()
        val heightPx = footprintHeight.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(canvasPx, canvasPx))
        layout(widthPx, heightPx) {
            placeable.placeRelative((widthPx - canvasPx) / 2, (heightPx - canvasPx) / 2)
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
    /**
     * Rasio kanvas:diameter foto yang dipakai menggambar. Default lama 2,4
     * (aman untuk pemakai lama); mode artwork picker/profil mengoper
     * ProfileBorderDef.artworkOverflow tema terpasang.
     */
    overflow: Float = PROFILE_BORDER_OVERFLOW,
) {
    val def = remember(borderId) { ProfileBorders.byId(borderId) }
    val reduceMotion = rememberTrueReduceMotion()
    // Offset fase deterministik per border (sapuan cahaya tidak seragam di galeri,
    // dan pose statis saat reduced motion tetap elegan).
    val staticPhase = remember(borderId) {
        0.16f + (abs(borderId.hashCode()) % 40) / 200f
    }
    val scratch = remember { Path() }
    val clipScratch = remember { Path() }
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
        drawProfileBorder(def.id, phase, scratch, clipScratch, overflow)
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
    /** Tinggi footprint area artwork; default persegi. Picker memakai sekitar 0,8x lebar. */
    height: Dp = size,
) {
    // Avatar kecil relatif terhadap artwork sesuai komposisi tema (sayap
    // sekitar 1/2,65 lebar kanvas, medium 1/2,45, gratis 1/2,25).
    val avatarSize = size / def.artworkOverflow
    Box(
        modifier.width(size).height(height).alpha(if (dimmed) 0.95f else 1f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(avatarSize)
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
                .size(avatarSize)
                .border(0.8.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), CircleShape)
        )
        ProfileBorderDecoration(
            def.id,
            Modifier.profileBorderArtworkSize(canvasSize = size, footprintWidth = size, footprintHeight = height),
            animated = animated, sharedClock = sharedClock,
            overflow = def.artworkOverflow,
        )
    }
}

/**
 * Baris hadiah border untuk daftar level & milestone streak: pratinjau mini
 * tiap border + teks "Hadiah: Border <nama>". Data selalu dari katalog
 * [ProfileBorders] yang sama dengan picker, tidak di-hardcode di layar.
 */
@Composable
fun BorderRewardRow(
    defs: List<ProfileBorderDef>,
    avatarUri: String?,
    unlocked: Boolean,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    if (defs.isEmpty()) return
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Banyak border gratis di Lv1: pratinjau mengecil agar baris muat.
        val previewSize = when {
            defs.size > 4 -> 36.dp
            defs.size > 2 -> 44.dp
            else -> 52.dp
        }
        defs.take(6).forEach { def ->
            ProfileBorderPreview(
                def = def,
                size = previewSize,
                height = previewSize * 0.8f,
                avatarUri = avatarUri,
                animated = unlocked,
                dimmed = !unlocked,
            )
        }
        Text(
            text = label ?: ("Hadiah: Border " + defs.joinToString(" + ") { it.name }),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (unlocked) 0.92f else 0.62f),
            modifier = Modifier.weight(1f),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Halaman penuh "Border Avatar" (dibuka dari Edit Profil & Banner tab Border
// sebagai dialog full-screen; BUKAN panel sempit di dalam dialog edit).
// Tab Koleksi/Rank/Punya, status terpasang kanan atas, latar navy berbintang,
// grid 2 kolom kartu gelap: area artwork tinggi, nama tebal, badge syarat,
// deskripsi katalog, tombol Pakai/Terpasang/kunci. Font mengikuti scope
// Profil dari komposisi pemanggil; tidak mengubah font global.
// ---------------------------------------------------------------------------------------------

@Composable
fun ProfileBorderPickerPage(
    selectedId: String,
    level: Int,
    streakDays: Int,
    isDeveloper: Boolean,
    songsPlayed: Int = 0,
    listenHours: Int = 0,
    avatarUri: String?,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Pilihan lama dimigrasikan agar status Terpasang menunjuk padanan barunya.
    val effectiveSelectedId = ProfileBorders.migrateId(selectedId)
    val equipped = ProfileBorders.byId(effectiveSelectedId)
    // Satu clock bersama (~30fps) untuk SEMUA pratinjau galeri: semua border
    // bergerak, tapi hanya satu loop frame dan fase dibaca di fase draw saja.
    // LazyGrid hanya mengomposisi kartu terlihat, jadi scroll tetap ringan.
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

    // Palet halaman referensi: navy sangat gelap berbintang halus, kartu navy,
    // aksen ungu, tombol terpasang kuning. Tetap sama di tema terang/gelap
    // karena ini halaman katalog tersendiri.
    val pageTop = Color(0xFF141A3E)
    val pageBottom = Color(0xFF05071A)
    val cardBg = Color(0xFF161C3C)
    val cardLine = Color(0xFF2A3358)
    val purple = Color(0xFF6D5DF6)
    val yellow = Color(0xFFF5C542)
    val textMain = Color.White
    val textSub = Color(0xFF9AA3C7)

    var tab by remember { mutableIntStateOf(0) }
    val tabLabels = listOf(
        AppLocaleManager.localized("Collection", "Koleksi"),
        "Rank",
        AppLocaleManager.localized("Owned", "Punya"),
    )
    val shown: List<ProfileBorderDef> = remember(tab, level, streakDays, isDeveloper, songsPlayed, listenHours) {
        when (tab) {
            1 -> ProfileBorders.all.sortedWith(
                compareBy({ ProfileBorders.tierScore(it) }, { ProfileBorders.all.indexOf(it) }),
            )
            2 -> ProfileBorders.all.filter { it.isUnlocked(level, streakDays, isDeveloper, songsPlayed, listenHours) }
            else -> ProfileBorders.all
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(pageTop, pageBottom)))
            .testTag("border_picker_page"),
    ) {
        // Bintang halus latar halaman (statis, satu Canvas, tanpa animasi).
        Canvas(Modifier.matchParentSize()) {
            for (i in 0 until 110) {
                val x = hash01(i, 301) * size.width
                val y = hash01(i, 302) * size.height
                drawCircle(
                    Color.White,
                    radius = 0.8f + hash01(i, 303) * 1.5f,
                    center = Offset(x, y),
                    alpha = 0.08f + hash01(i, 304) * 0.32f,
                )
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Bar atas: kembali + judul | status terpasang di kanan atas.
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable { onBack() }
                        .testTag("border_picker_back"),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(20.dp)) {
                        val w = size.width
                        val h = size.height
                        val stroke = w * 0.11f
                        drawLine(
                            Color.White, Offset(w * 0.86f, h * 0.50f), Offset(w * 0.16f, h * 0.50f),
                            stroke, StrokeCap.Round,
                        )
                        drawLine(
                            Color.White, Offset(w * 0.44f, h * 0.20f), Offset(w * 0.15f, h * 0.50f),
                            stroke, StrokeCap.Round,
                        )
                        drawLine(
                            Color.White, Offset(w * 0.44f, h * 0.80f), Offset(w * 0.15f, h * 0.50f),
                            stroke, StrokeCap.Round,
                        )
                    }
                }
                Text(
                    text = "Border Avatar",
                    color = textMain, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (equipped == null || equipped.id == ProfileBorders.NONE_ID) {
                        AppLocaleManager.localized("No border equipped", "Belum pakai border")
                    } else {
                        AppLocaleManager.localized(
                            "Equipped: ${equipped.name}",
                            "Terpasang: ${equipped.name}",
                        )
                    },
                    color = textSub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            // Tab pill Koleksi / Rank / Punya.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabLabels.forEachIndexed { index, label ->
                    val active = tab == index
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) purple else Color(0xFF1B2140))
                            .clickable { tab = index }
                            .padding(horizontal = 17.dp, vertical = 8.dp)
                            .testTag("border_picker_tab_$index"),
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else textSub,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                    }
                    if (index < tabLabels.lastIndex) Spacer(Modifier.size(8.dp))
                }
            }
            Text(
                text = AppLocaleManager.localized(
                    "Level $level • $streakDays-day streak — your pick applies and saves instantly.",
                    "Level $level • Streak $streakDays hari — pilihanmu langsung terpasang dan tersimpan.",
                ),
                color = textSub.copy(alpha = 0.8f), fontSize = 10.5.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(10.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(shown, key = { it.id }) { def ->
                    val unlocked = def.isUnlocked(level, streakDays, isDeveloper, songsPlayed, listenHours)
                    val selected = def.id == effectiveSelectedId
                    Column(
                        Modifier
                            .background(cardBg.copy(alpha = 0.94f), RoundedCornerShape(20.dp))
                            .border(
                                width = if (selected) 1.6.dp else 1.dp,
                                color = if (selected) def.accent.copy(alpha = 0.9f) else cardLine,
                                shape = RoundedCornerShape(20.dp),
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
                            .padding(horizontal = 6.dp, vertical = 12.dp)
                            .testTag("border_card_${def.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Area artwork selebar isi kartu: sayap/api membentang
                        // hampir selebar kartu, avatar foto asli pengguna kecil
                        // di tengah (sekitar 35% lebar kartu untuk tema sayap).
                        // Tinggi area 0,8x lebar seperti referensi; luapan
                        // vertikal artwork tidak ter-clip kartu.
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            // Tanpa cap 168dp: artwork selebar isi kartu,
                            // termasuk di layar lebar.
                            val previewSize = maxWidth
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                ProfileBorderPreview(
                                    def = def, size = previewSize,
                                    // Sayap besar 0,78x; ring medium 0,68x
                                    // agar tidak ada ruang kosong di bawah
                                    // ring sebelum nama (referensi rapat).
                                    height = previewSize * if (
                                        def.id in setOf(
                                            "overdrive", "divine",
                                            "apocalypse", "badai_naga",
                                        )
                                    ) 0.78f else 0.68f,
                                    avatarUri = avatarUri,
                                    animated = true, dimmed = !unlocked,
                                    sharedClock = sharedClock,
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = def.name,
                            color = textMain, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(5.dp))
                        // Badge syarat nyata: GRATIS / LEVEL x / STREAK x
                        // HARI / MISI x / KHUSUS DEVELOPER. Nol berbayar.
                        val badgeBg = when {
                            def.developerOnly -> yellow
                            def.minLevel > 1 || def.minStreak > 0 || def.mission != null ->
                                purple.copy(alpha = 0.32f)
                            else -> Color(0xFF2A3358)
                        }
                        val badgeFg = when {
                            def.developerOnly -> Color(0xFF3A2A00)
                            def.minLevel > 1 || def.minStreak > 0 || def.mission != null ->
                                Color(0xFFC9C2FF)
                            else -> textSub
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(badgeBg)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = def.badgeLabel(),
                                color = badgeFg, fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold, maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = def.tagline,
                            color = textSub, fontSize = 11.sp, lineHeight = 14.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.heightIn(min = 28.dp).padding(horizontal = 4.dp),
                        )
                        // Progres misi NYATA dari statistik tercatat;
                        // unlock otomatis begitu target tercapai.
                        def.missionProgressLabel(songsPlayed, listenHours)?.let { progressLabel ->
                            Spacer(Modifier.height(7.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF2A3358)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(
                                            def.missionProgressFraction(songsPlayed, listenHours)
                                        )
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(def.accent),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = progressLabel,
                                color = textSub, fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        // Tombol kartu: Pakai / Terpasang / kunci + syarat.
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    when {
                                        selected -> yellow
                                        unlocked -> purple
                                        else -> Color(0xFF1B2140)
                                    },
                                )
                                .padding(horizontal = 17.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!unlocked) {
                                    LockGlyph(Color(0xFF9AA3C7))
                                    Spacer(Modifier.size(5.dp))
                                }
                                Text(
                                    text = when {
                                        selected -> AppLocaleManager.localized("Equipped", "Terpasang")
                                        unlocked -> AppLocaleManager.localized("Use", "Pakai")
                                        else -> def.requirementLabel()
                                    },
                                    color = when {
                                        selected -> Color(0xFF3A2A00)
                                        unlocked -> Color.White
                                        else -> textSub
                                    },
                                    fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Gembok kecil sebaris teks tombol terkunci (digambar, bukan emoji). */
@Composable
private fun LockGlyph(tint: Color) {
    Canvas(Modifier.size(11.dp)) {
        val w = size.width
        val h = size.height
        drawArc(
            color = tint, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.06f), size = Size(w * 0.52f, h * 0.52f),
            style = Stroke(w * 0.14f, cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.42f), size = Size(w * 0.72f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
        )
    }
}


// ---------------------------------------------------------------------------------------------
// Mesin gambar Canvas. R = radius avatar; semua ukuran relatif terhadap R.
// Disiplin ruang: tidak ada isian di dalam 1,0R — ring berpusat di 1,065R
// (tepi dalamnya sekitar 1,03R, celah bersih dari foto) dan ornamen berakar
// di ring lalu menjorok jauh keluar: sayap sampai sekitar 2,1R, halo
// melayang di -1,88R, api menjilat sampai sekitar 2,05R, partikel/bintang
// sampai sekitar 2,25R. Kanvas 2,4R memberi margin agar tidak ada ornamen
// yang terpotong tepi kanvas. Skala radial lama (maks 1,44R di kanvas 1,5x)
// diregangkan dengan pemetaan 1 + (lama - 1) * 2,35 untuk posisi ornamen,
// sementara ring dan permata kardinal tetap memeluk tepi foto.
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
private const val RING_R = 1.045f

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
    val w = r * width * 1.85f
    // Glow adegan lebar: halo cahaya tembus pandang sampai sekitar 1,5R agar
    // ruang kanvas baru terasa hidup, bukan kosong di sekeliling ring.
    ringStroke(c, r * 1.22f, main, r * 0.26f, alpha = 0.025f + 0.015f * pulse(p, 2))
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
    // Sapuan shine berputar: tiga lapisan memudar + kilau di kepala sapuan.
    // shineCycles = 0: tanpa sapuan berputar sama sekali — tema organik
    // (frost, sakura, tinta, sulur, bayangan, clockwork, void, bulan)
    // geraknya murni dari ornamen khasnya, tidak diseragamkan shine ring.
    if (shineCycles == 0) return
    val shine = -90f + shineDir * 360f * shineCycles * p
    arcSeg(c, r * RING_R, shine - 42f, 84f, light, w * 1.35f, alpha = 0.30f)
    arcSeg(c, r * RING_R, shine - 26f, 52f, lerp(light, Color.White, 0.6f), w * 1.0f, alpha = 0.58f)
    arcSeg(c, r * RING_R, shine - 13f, 26f, Color.White, w * 0.62f, alpha = 0.95f)
    arcSeg(c, r * RING_R, shine + 158f, 44f, light, w * 0.9f, alpha = 0.20f)
    val glint = pt(c, r * RING_R, shine)
    drawCircle(light, r * 0.075f, glint, alpha = 0.35f)
    sparkle(scratch, glint, r * 0.12f, Color.White, 0.92f, rotDeg = shine + 45f)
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

/**
 * Sayap malaikat raksasa tiga baris bulu (side=-1 kiri, +1 kanan).
 * Bentang ujung-ke-ujung sekitar 4,1R (sekitar 2x diameter foto), ujung
 * bulu teratas sekitar -1,6R: adegan penuh mengelilingi foto, bukan ring
 * kecil. Mengepak halus mengelilingi bahu di tepi foto.
 */
private fun DrawScope.wingLayered(
    scratch: Path, c: Offset, r: Float, side: Int,
    back: Color, mid: Color, front: Color,
    flapDeg: Float, scale: Float = 1f, alpha: Float = 0.97f, veinColor: Color? = null,
) {
    val origin = Offset(c.x + side * r * 0.86f, c.y + r * 0.10f)
    rotate(side * flapDeg, origin) {
        // Baris belakang: lima bulu panjang menyapu dari atas ke samping-bawah
        for (f in 0 until 5) {
            val t = f / 4f
            val dir = if (side > 0) -48f + t * 78f else 228f - t * 78f
            val base = Offset(origin.x + side * r * 0.05f * t, origin.y - r * 0.10f + t * r * 0.24f)
            feather(
                scratch, base, dir,
                len = r * scale * (1.62f - 0.32f * t), width = r * scale * 0.36f,
                color = lerp(back, mid, t), alpha = alpha * (0.95f - 0.08f * t),
                veinColor = veinColor,
            )
        }
        // Baris tengah: bulu sedang lebih terang menimpa pangkal baris belakang
        for (f in 0 until 4) {
            val t = f / 3f
            val dir = if (side > 0) -42f + t * 68f else 222f - t * 68f
            val base = Offset(origin.x - side * r * 0.02f, origin.y - r * 0.05f + t * r * 0.18f)
            feather(
                scratch, base, dir,
                len = r * scale * (1.28f - 0.30f * t), width = r * scale * 0.30f,
                color = lerp(mid, front, t * 0.7f), alpha = alpha,
                veinColor = veinColor,
            )
        }
        // Baris depan: bulu pendek paling terang di dekat bahu
        for (f in 0 until 3) {
            val t = f / 2f
            val dir = if (side > 0) -36f + t * 56f else 216f - t * 56f
            val base = Offset(origin.x - side * r * 0.04f, origin.y - r * 0.02f + t * r * 0.12f)
            feather(
                scratch, base, dir,
                len = r * scale * (0.94f - 0.24f * t), width = r * scale * 0.25f,
                color = lerp(mid, front, 0.45f + 0.55f * t), alpha = alpha,
                veinColor = veinColor,
            )
        }
        // Baris keempat: bulu penutup kecil paling depan di pangkal bahu
        for (f in 0 until 3) {
            val t = f / 2f
            val dir = if (side > 0) -30f + t * 46f else 210f - t * 46f
            val base = Offset(origin.x - side * r * 0.06f, origin.y + t * r * 0.09f)
            feather(
                scratch, base, dir,
                len = r * scale * (0.64f - 0.16f * t), width = r * scale * 0.20f,
                color = lerp(front, Color.White, 0.25f + 0.3f * t), alpha = alpha,
                veinColor = veinColor,
            )
        }
        // Penutup bahu berlapis
        rotate(side * -28f, origin) {
            drawOval(
                color = mid,
                topLeft = Offset(
                    origin.x - r * scale * 0.17f + side * r * 0.05f,
                    origin.y - r * scale * 0.11f,
                ),
                size = Size(r * scale * 0.34f, r * scale * 0.22f),
                alpha = alpha,
            )
            drawOval(
                color = front,
                topLeft = Offset(
                    origin.x - r * scale * 0.11f + side * r * 0.04f,
                    origin.y - r * scale * 0.08f,
                ),
                size = Size(r * scale * 0.22f, r * scale * 0.14f),
                alpha = alpha * 0.9f,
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

/** Bintang-bintang kecil menyebar di annulus luar 1,38-2,16R (jumlah dibatasi). */
private fun DrawScope.starField(
    scratch: Path, c: Offset, r: Float, p: Float, count: Int, salt: Int,
    color: Color, degFrom: Float = 0f, degSpan: Float = 360f,
) {
    for (i in 0 until count) {
        val deg = degFrom + hash01(i, salt) * degSpan
        val pos = pt(c, r * (1.38f + hash01(i, salt + 1) * 0.78f), deg)
        val twinkle = 0.25f + 0.75f * pulse(p, 3, hash01(i, salt + 2))
        sparkle(scratch, pos, r * 0.10f, color, twinkle * 0.9f, rotDeg = 45f * p + i * 17f)
    }
}

/** Bara / partikel halus melayang keluar sampai sekitar 2,1R (sedikit, memudar di kedua ujung). */
private fun DrawScope.embers(
    c: Offset, r: Float, p: Float, count: Int, salt: Int, color: Color, cycles: Int = 1,
) {
    for (i in 0 until count) {
        val life = fract(cycles * p + hash01(i, salt))
        val deg = hash01(i, salt + 1) * 360f + life * 24f
        val pos = pt(c, r * (1.28f + life * 0.82f), deg)
        drawCircle(
            color, r * 0.030f * (1f - life * 0.4f), pos,
            alpha = sin((PI * life).toFloat()) * 0.85f,
        )
    }
}

/**
 * Petir bercabang acak dari [from] ke [to]: jitter deterministik dari [seed]
 * (seed diganti per kuantum fase sehingga busur melompat-lompat), digambar
 * dua lapis (glow lebar + inti terang). [branch] menambah cabang kecil.
 */
private fun DrawScope.jaggedBolt(
    scratch: Path, from: Offset, to: Offset, seed: Int, jitter: Float,
    color: Color, width: Float, alpha: Float, branch: Boolean = true,
) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    var mid = from
    for (pass in 0 until 2) {
        scratch.reset()
        val segs = 6
        for (i in 0..segs) {
            val t = i.toFloat() / segs
            val j = if (i == 0 || i == segs) 0f else {
                (hash01(seed * 31 + i, 7) - 0.5f) * 2f * jitter * sin((PI * t).toFloat())
            }
            val pos = Offset(from.x + dx * t + nx * j, from.y + dy * t + ny * j)
            if (i == 3) mid = pos
            if (i == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
        }
        drawPath(
            scratch, color,
            alpha = if (pass == 0) alpha * 0.32f else alpha,
            style = Stroke(
                if (pass == 0) width * 2.8f else width,
                cap = StrokeCap.Round, join = StrokeJoin.Round,
            ),
        )
    }
    if (branch) {
        val dirSign = if (hash01(seed, 11) > 0.5f) 1f else -1f
        val branchEnd = Offset(
            mid.x + (dx * 0.30f + nx * dirSign * len * 0.22f),
            mid.y + (dy * 0.30f + ny * dirSign * len * 0.22f),
        )
        jaggedBolt(scratch, mid, branchEnd, seed + 57, jitter * 0.6f, color, width * 0.6f, alpha * 0.8f, branch = false)
    }
}

/** Gelombang kejut: ring mengembang dari 1,14R ke 2,16R lalu memudar, berulang mulus. */
private fun DrawScope.shockwave(c: Offset, r: Float, p: Float, cycles: Int, color: Color, width: Float = 0.030f) {
    for (k in 0 until cycles) {
        val life = fract(p * cycles + k.toFloat() / cycles)
        ringStroke(
            c, r * (1.14f + 1.02f * life), color, r * width * 1.6f * (1f - life * 0.5f),
            alpha = (1f - life) * 0.55f,
        )
    }
}

/** Meteor jatuh diagonal melintasi adegan atas-samping (kepala bercahaya + ekor meruncing). */
private fun DrawScope.meteors(scratch: Path, c: Offset, r: Float, p: Float, count: Int, color: Color) {
    for (i in 0 until count) {
        val life = fract(2f * p + hash01(i, 401))
        val startX = c.x + (hash01(i, 402) - 0.5f) * r * 3.3f
        val head = Offset(startX - life * r * 0.85f, c.y - r * 1.95f + life * r * 1.35f)
        val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
        if (alpha <= 0.02f) continue
        for (tail in 0 until 4) {
            val t0 = tail / 4f
            val t1 = (tail + 1) / 4f
            drawLine(
                lerp(Color.White, color, t0),
                Offset(head.x + r * 0.52f * t0, head.y - r * 0.62f * t0),
                Offset(head.x + r * 0.52f * t1, head.y - r * 0.62f * t1),
                r * (0.045f - 0.009f * tail), StrokeCap.Round, alpha = alpha * (0.9f - 0.2f * tail),
            )
        }
        drawCircle(color, r * 0.13f, head, alpha = alpha * 0.35f)
        drawCircle(Color.White, r * 0.055f, head, alpha = alpha)
        sparkle(scratch, head, r * 0.13f, Color.White, alpha * 0.8f, rotDeg = 45f)
    }
}

/**
 * Halo emas besar melayang jauh di atas ring (pusat -1,88R, lebar 1,3R):
 * elips glow berlapis + inti terang + kilau ujung, berayun halus.
 */
private fun DrawScope.haloGold(c: Offset, r: Float, p: Float, main: Color, light: Color) {
    val bob = sin((2.0 * PI * 2 * p).toFloat()) * r * 0.045f
    val center = Offset(c.x, c.y - r * 1.58f + bob)
    val w = r * 1.42f
    val h = r * 0.34f
    drawOval(
        main, topLeft = Offset(center.x - w / 2, center.y - h / 2), size = Size(w, h),
        alpha = 0.16f + 0.07f * pulse(p, 2), style = Stroke(r * 0.20f),
    )
    drawOval(
        main, topLeft = Offset(center.x - w / 2, center.y - h / 2), size = Size(w, h),
        alpha = 0.32f + 0.12f * pulse(p, 2), style = Stroke(r * 0.11f),
    )
    drawOval(
        brush = Brush.horizontalGradient(listOf(main, light, Color.White, light, main)),
        topLeft = Offset(center.x - w / 2, center.y - h / 2), size = Size(w, h),
        style = Stroke(r * 0.042f),
    )
    drawOval(
        Color.White, topLeft = Offset(center.x - w / 2, center.y - h / 2), size = Size(w, h),
        alpha = 0.55f, style = Stroke(r * 0.018f),
    )
    val glint = 0.35f + 0.65f * pulse(p, 3)
    drawCircle(light, r * 0.07f, Offset(center.x - w / 2, center.y), alpha = glint * 0.5f)
    drawCircle(light, r * 0.07f, Offset(center.x + w / 2, center.y), alpha = glint * 0.5f)
}

/** Rune mengelilingi ring di 1,62R, berputar pelan dan menyala bergiliran. */
private fun DrawScope.runeRing(scratch: Path, c: Offset, r: Float, p: Float, color: Color, count: Int = 12) {
    for (i in 0 until count) {
        val deg = i * (360f / count) + 360f * p * 0.5f
        val pos = pt(c, r * 1.48f, deg)
        val glow = 0.35f + 0.65f * pulse(p, 2, i.toFloat() / count)
        rotate(deg + 90f, pos) {
            val s = r * 0.055f
            scratch.reset()
            scratch.moveTo(pos.x, pos.y - s)
            scratch.lineTo(pos.x + s * 0.7f, pos.y)
            scratch.lineTo(pos.x, pos.y + s)
            scratch.lineTo(pos.x - s * 0.7f, pos.y)
            scratch.close()
            drawPath(scratch, color, alpha = glow * 0.55f)
            drawLine(
                Color.White, Offset(pos.x, pos.y - s * 0.55f), Offset(pos.x, pos.y + s * 0.55f),
                r * 0.016f, StrokeCap.Round, alpha = glow * 0.8f,
            )
        }
    }
}

/**
 * Sayap naga raksasa: membran berlekuk (scallop) membentang sampai sekitar
 * 2,16R ke samping dan -1,18R ke atas, tulang jari + cakar di ujung.
 */
private fun DrawScope.dragonWing(
    scratch: Path, c: Offset, r: Float, side: Int,
    membrane: Color, membraneLight: Color, bone: Color, flapDeg: Float, alpha: Float = 0.97f,
) {
    val origin = Offset(c.x + side * r * 0.88f, c.y + r * 0.02f)
    rotate(side * flapDeg, origin) {
        val shoulder = Offset(origin.x, origin.y - r * 0.46f)
        val tip = Offset(origin.x + side * r * 1.42f, origin.y - r * 1.10f)
        val f1 = Offset(origin.x + side * r * 1.37f, origin.y - r * 0.28f)
        val f2 = Offset(origin.x + side * r * 1.11f, origin.y + r * 0.60f)
        val f3 = Offset(origin.x + side * r * 0.45f, origin.y + r * 0.82f)
        scratch.reset()
        scratch.moveTo(shoulder.x, shoulder.y)
        scratch.quadraticTo(origin.x + side * r * 0.84f, origin.y - r * 1.24f, tip.x, tip.y)
        scratch.quadraticTo(origin.x + side * r * 1.05f, origin.y - r * 0.72f, f1.x, f1.y)
        scratch.quadraticTo(origin.x + side * r * 0.92f, origin.y + r * 0.07f, f2.x, f2.y)
        scratch.quadraticTo(origin.x + side * r * 0.53f, origin.y + r * 0.46f, f3.x, f3.y)
        scratch.quadraticTo(origin.x + side * r * 0.05f, origin.y + r * 0.52f, origin.x, origin.y + r * 0.26f)
        scratch.quadraticTo(origin.x - side * r * 0.09f, origin.y - r * 0.13f, shoulder.x, shoulder.y)
        scratch.close()
        drawPath(
            scratch,
            Brush.linearGradient(
                listOf(membraneLight, membrane),
                start = shoulder, end = f2,
            ),
            alpha = alpha,
        )
        drawPath(scratch, bone, alpha = alpha * 0.55f, style = Stroke(r * 0.022f, join = StrokeJoin.Round))
        // Membran dalam berlapis: lekuk scallop kedua yang lebih terang,
        // memberi kedalaman di antara tulang-tulang jari sayap.
        scratch.reset()
        scratch.moveTo(shoulder.x, shoulder.y)
        scratch.quadraticTo(
            origin.x + side * r * 0.62f, origin.y - r * 0.92f,
            origin.x + side * r * 1.06f, origin.y - r * 0.94f,
        )
        scratch.quadraticTo(
            origin.x + side * r * 0.80f, origin.y - r * 0.44f,
            origin.x + side * r * 1.02f, origin.y - r * 0.10f,
        )
        scratch.quadraticTo(
            origin.x + side * r * 0.68f, origin.y + r * 0.16f,
            origin.x + side * r * 0.78f, origin.y + r * 0.48f,
        )
        scratch.quadraticTo(
            origin.x + side * r * 0.34f, origin.y + r * 0.42f,
            origin.x + side * r * 0.10f, origin.y + r * 0.18f,
        )
        scratch.quadraticTo(
            origin.x - side * r * 0.04f, origin.y - r * 0.16f,
            shoulder.x, shoulder.y,
        )
        scratch.close()
        drawPath(scratch, membraneLight, alpha = alpha * 0.38f)
        for (f in arrayOf(tip, f1, f2, f3)) {
            drawLine(bone, shoulder, f, r * 0.024f, StrokeCap.Round, alpha = alpha)
            drawLine(
                lerp(bone, Color.White, 0.5f), shoulder,
                Offset(shoulder.x + (f.x - shoulder.x) * 0.55f, shoulder.y + (f.y - shoulder.y) * 0.55f),
                r * 0.016f, StrokeCap.Round, alpha = alpha * 0.8f,
            )
        }
        drawCircle(bone, r * 0.065f, shoulder, alpha = alpha)
        // Cakar melengkung besar di ujung sayap
        scratch.reset()
        scratch.moveTo(tip.x, tip.y)
        scratch.quadraticTo(
            tip.x + side * r * 0.10f, tip.y - r * 0.12f,
            tip.x + side * r * 0.03f, tip.y - r * 0.23f,
        )
        scratch.quadraticTo(tip.x - side * r * 0.04f, tip.y - r * 0.10f, tip.x - side * r * 0.07f, tip.y + r * 0.02f)
        scratch.close()
        drawPath(scratch, lerp(bone, Color.White, 0.35f), alpha = alpha)
    }
}

/**
 * Sayap cyberpunk raksasa: lima bilah hologram bersudut berlapis membentang
 * sampai sekitar 1,9R, garis sirkuit + simpul data + ujung laser.
 */
private fun DrawScope.cyberWing(
    scratch: Path, c: Offset, r: Float, side: Int,
    main: Color, alt: Color, p: Float, flapDeg: Float, alpha: Float = 0.95f,
) {
    val origin = Offset(c.x + side * r * 0.90f, c.y + r * 0.08f)
    rotate(side * flapDeg, origin) {
        // Baris belakang: bilah hologram lebih panjang & tembus pandang,
        // bergeser sudut dari baris depan agar sayap terasa berlapis.
        for (blade in 0 until 4) {
            val t = blade / 3f
            val len = r * (1.70f - 0.34f * t)
            val dirDeg = if (side > 0) -52f + t * 84f else 232f - t * 84f
            val base = Offset(origin.x + side * r * 0.04f, origin.y - r * 0.10f + t * r * 0.26f)
            val tip = pt(base, len, dirDeg)
            val wHalf = r * 0.10f
            val b1 = pt(base, wHalf, dirDeg + 90f)
            val b2 = pt(base, wHalf, dirDeg - 90f)
            val mid = pt(base, len * 0.60f, dirDeg)
            val m1 = pt(mid, wHalf * 0.5f, dirDeg + 90f)
            scratch.reset()
            scratch.moveTo(b1.x, b1.y)
            scratch.lineTo(m1.x, m1.y)
            scratch.lineTo(tip.x, tip.y)
            scratch.lineTo(b2.x, b2.y)
            scratch.close()
            drawPath(scratch, lerp(alt, main, t), alpha = alpha * 0.55f)
            drawPath(scratch, Color.White, alpha = alpha * 0.20f, style = Stroke(r * 0.012f, join = StrokeJoin.Round))
        }
        for (blade in 0 until 7) {
            val t = blade / 6f
            val len = r * (1.58f - 0.28f * t)
            val dirDeg = if (side > 0) -60f + t * 92f else 240f - t * 92f
            val base = Offset(origin.x, origin.y - r * 0.16f + t * r * 0.30f)
            val tip = pt(base, len, dirDeg)
            val wHalf = r * (0.17f - 0.04f * t)
            val perp = dirDeg + 90f
            val b1 = pt(base, wHalf, perp)
            val b2 = pt(base, wHalf, perp + 180f)
            val mid = pt(base, len * 0.62f, dirDeg)
            val m1 = pt(mid, wHalf * 0.55f, perp)
            scratch.reset()
            scratch.moveTo(b1.x, b1.y)
            scratch.lineTo(m1.x, m1.y)
            scratch.lineTo(tip.x, tip.y)
            scratch.lineTo(b2.x, b2.y)
            scratch.close()
            val col = lerp(main, alt, t)
            // Underlay glow ungu lebar + bilah + tepi laser kuning.
            drawPath(scratch, col, alpha = alpha * 0.16f, style = Stroke(r * 0.09f, join = StrokeJoin.Round))
            drawPath(scratch, col, alpha = alpha * (0.82f - 0.10f * t))
            drawPath(scratch, Color(0xFFFDE047), alpha = alpha * 0.50f, style = Stroke(r * 0.014f, join = StrokeJoin.Round))
            // Garis sirkuit + simpul data meluncur di sepanjang bilah
            drawLine(Color.White, base, pt(base, len * 0.8f, dirDeg), r * 0.018f, StrokeCap.Round, alpha = alpha * 0.65f)
            val nodeLife = fract(p * 2f + blade * 0.27f)
            val node = pt(base, len * (0.15f + 0.75f * nodeLife), dirDeg)
            drawCircle(Color.White, r * 0.040f, node, alpha = alpha * sin((PI * nodeLife).toFloat()).coerceIn(0f, 1f))
            sparkle(scratch, tip, r * 0.09f, col, alpha * (0.4f + 0.6f * pulse(p, 3, t)), rotDeg = dirDeg)
        }
        drawCircle(main, r * 0.085f, origin, alpha = alpha)
        drawCircle(Color.White, r * 0.040f, origin, alpha = alpha)
    }
}

/** Roda gigi kuningan: gigi kotak mengelilingi cakram + lubang poros + jari-jari. */
private fun DrawScope.gear(
    center: Offset, radius: Float, teeth: Int, rotDeg: Float,
    color: Color, dark: Color, alpha: Float = 0.97f,
) {
    rotate(rotDeg, center) {
        for (i in 0 until teeth) {
            rotate(i * 360f / teeth, center) {
                drawRect(
                    color,
                    topLeft = Offset(center.x - radius * 0.17f, center.y - radius * 1.22f),
                    size = Size(radius * 0.34f, radius * 0.38f),
                    alpha = alpha,
                )
            }
        }
        drawCircle(color, radius, center, alpha = alpha)
        drawCircle(dark, radius * 0.72f, center, alpha = alpha)
        for (i in 0 until 4) {
            rotate(i * 90f + 22f, center) {
                drawRect(
                    color,
                    topLeft = Offset(center.x - radius * 0.13f, center.y - radius * 0.72f),
                    size = Size(radius * 0.26f, radius * 0.58f),
                    alpha = alpha,
                )
            }
        }
        drawCircle(color, radius * 0.30f, center, alpha = alpha)
        drawCircle(dark, radius * 0.15f, center, alpha = alpha)
        drawCircle(Color.White, radius * 0.07f, Offset(center.x - radius * 0.10f, center.y - radius * 0.10f), alpha = alpha * 0.7f)
    }
}

/** Ring heksagon (path tertutup) berputar — untuk Neon Cyber / Overdrive. */
private fun DrawScope.hexRing(
    scratch: Path, c: Offset, radius: Float, rotDeg: Float,
    color: Color, width: Float, alpha: Float,
) {
    scratch.reset()
    for (i in 0 until 6) {
        val pos = pt(c, radius, rotDeg + i * 60f)
        if (i == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
    }
    scratch.close()
    drawPath(scratch, color, alpha = alpha, style = Stroke(width, join = StrokeJoin.Round))
}

/** Tanda centang HUD mengelilingi ring (tick pendek), berputar mengikuti fase. */
private fun DrawScope.tickRing(
    c: Offset, r: Float, radiusMul: Float, p: Float, count: Int,
    color: Color, len: Float, width: Float, dir: Int = 1, alpha: Float = 0.8f,
) {
    for (i in 0 until count) {
        val deg = dir * 360f * p + i * (360f / count)
        val long = i % 3 == 0
        drawLine(
            color,
            pt(c, r * radiusMul, deg),
            pt(c, r * radiusMul + len * (if (long) 1.7f else 1f), deg),
            width, StrokeCap.Round,
            alpha = alpha * (if (long) 1f else 0.55f),
        )
    }
}

/**
 * Lidah api mengelilingi busur [fromDeg]..[toDeg], dua baris berlapis.
 * [maxLen] adalah skala lama: panjang nyata 2,55x-nya sehingga api
 * menjilat dari ring sampai sekitar 2,05R pada tema api penuh.
 */
private fun DrawScope.flameArc(
    scratch: Path, c: Offset, r: Float, p: Float,
    fromDeg: Float, toDeg: Float, count: Int,
    outer: Color, mid: Color, inner: Color, maxLen: Float = 0.36f,
) {
    val twoPi = (2.0 * PI).toFloat()
    for (row in 0 until 2) {
        for (i in 0 until count) {
            val t = if (count <= 1) 0.5f else i.toFloat() / (count - 1)
            val deg = fromDeg + (toDeg - fromDeg) * t + row * ((toDeg - fromDeg) / count) * 0.5f
            val bell = sin((PI * t).toFloat()).coerceIn(0.15f, 1f)
            val flicker = 0.86f + 0.14f * sin(twoPi * 3 * p + i * 2.3f + row * 1.7f)
            val len = r * maxLen * 2.55f * (0.45f + 0.55f * bell) * flicker * (if (row == 0) 1f else 0.62f)
            flame(
                scratch, pt(c, r * 1.03f, deg), deg, len, r * (0.20f + 0.07f * bell),
                outer = if (row == 0) outer else mid,
                inner = inner,
                alpha = if (row == 0) 0.96f else 0.88f,
                sway = r * 0.06f * sin(twoPi * 2 * p + i * 1.4f),
            )
        }
    }
}


/**
 * Mahkota emas melayang di puncak ring (Raja Langit / Mahkota Langit):
 * badan mahkota lima puncak dengan permata, naik-turun perlahan dan
 * miring halus mengikuti fase — gerak melayang, bukan berputar.
 */
private fun DrawScope.crownTop(
    scratch: Path, c: Offset, r: Float, p: Float,
    gold: Color, goldLight: Color, big: Boolean = false,
) {
    val twoPi = (2.0 * PI).toFloat()
    val w = r * if (big) 1.30f else 1.02f
    val h = r * if (big) 0.72f else 0.56f
    val bob = r * 0.07f * sin(twoPi * 2f * p)
    val baseY = c.y - r * (if (big) 1.34f else 1.30f) + bob
    val cx = c.x
    rotate(3f * sin(twoPi * p), Offset(cx, baseY)) {
        scratch.reset()
        scratch.moveTo(cx - w / 2f, baseY)
        scratch.lineTo(cx - w / 2f, baseY - h * 0.72f)
        scratch.lineTo(cx - w * 0.26f, baseY - h * 0.34f)
        scratch.lineTo(cx, baseY - h)
        scratch.lineTo(cx + w * 0.26f, baseY - h * 0.34f)
        scratch.lineTo(cx + w / 2f, baseY - h * 0.72f)
        scratch.lineTo(cx + w / 2f, baseY)
        scratch.close()
        drawPath(scratch, gold, alpha = 0.98f)
        drawPath(
            scratch, goldLight, alpha = 0.55f,
            style = Stroke(r * 0.022f, join = StrokeJoin.Round),
        )
        drawRect(
            goldLight,
            topLeft = Offset(cx - w / 2f, baseY - h * 0.20f),
            size = Size(w, h * 0.20f), alpha = 0.95f,
        )
        val gemCols = arrayOf(Color(0xFFDC2626), Color(0xFF2563EB), Color(0xFF059669))
        for (i in 0 until 3) {
            val gx = cx + (i - 1) * w * 0.30f
            drawCircle(gemCols[i], r * 0.062f, Offset(gx, baseY - h * 0.10f))
            drawCircle(Color.White, r * 0.022f, Offset(gx - r * 0.02f, baseY - h * 0.13f), alpha = 0.9f)
        }
        for (i in 0 until 3) {
            val tx = cx + (i - 1) * w * 0.50f
            val ty = baseY - if (i == 1) h else h * 0.72f
            drawCircle(goldLight, r * 0.070f, Offset(tx, ty - r * 0.05f))
            sparkle(scratch, Offset(tx, ty - r * 0.05f), r * 0.11f, Color.White, 0.45f + 0.50f * pulse(p, 3, i / 3f), rotDeg = 90f * p + i * 40f)
        }
    }
}

/**
 * Lapisan gerak khas (signature motion) border lama: satu bahasa gerak
 * unik per tema di atas ornamen aslinya, supaya animasi tidak terasa
 * sama semua (dulu yang paling terbaca cuma shine ring berputar +
 * denyut yang seragam). Tiap tema beda kinematika: menyambar, jatuh,
 * tumbuh, menyapu, berenang, berdenyut keluar, tersedot masuk, dst.
 */
private fun DrawScope.signatureMotion(
    scratch: Path, c: Offset, r: Float, p: Float, id: String,
) {
    val twoPi = (2.0 * PI).toFloat()
    when (id) {
        "neon_orbit" -> {
            // Komet kedua mengejar satelit dengan ekor memudar
            val deg = 360f * p - 90f - 130f
            arcSeg(c, r * 1.72f, deg - 52f, 48f, Color(0xFFA78BFA), r * 0.030f, alpha = 0.55f)
            sparkle(scratch, pt(c, r * 1.72f, deg), r * 0.14f, Color.White, 0.9f, rotDeg = deg)
        }
        "sakura" -> {
            // Hembusan kelopak berputar masuk spiral lalu keluar lagi
            for (i in 0 until 5) {
                val life = fract(p + i / 5f)
                val deg = life * 300f + i * 72f
                val pos = pt(c, r * (2.0f - 0.55f * sin((PI * life).toFloat())), deg)
                feather(
                    scratch, pos, deg + 120f + 220f * life,
                    len = r * 0.26f, width = r * 0.14f,
                    color = Color(0xFFF9A8D4), alpha = sin((PI * life).toFloat()) * 0.85f,
                    veinColor = Color(0xFFEC4899),
                )
            }
        }
        "ocean" -> {
            // Pasang naik: cincin ombak mengembang dari dasar lalu surut
            val life = fract(2f * p)
            arcSeg(c, r * (1.30f + 0.65f * life), 25f, 130f, Color(0xFF7DD3FC), r * 0.040f, alpha = (1f - life) * 0.70f)
            arcSeg(c, r * (1.30f + 0.65f * fract(2f * p + 0.5f)), 25f, 130f, Color(0xFFBAE6FD), r * 0.030f, alpha = (1f - fract(2f * p + 0.5f)) * 0.55f)
        }
        "overdrive" -> {
            // Afterimage: tiga busur hantu tertinggal di belakang putaran
            for (k in 1..3) {
                arcSeg(
                    c, r * 1.50f, 360f * 2f * p - k * 26f, 70f,
                    if (k % 2 == 0) Color(0xFF38BDF8) else Color(0xFF8B5CF6),
                    r * (0.055f - k * 0.011f), alpha = 0.55f - k * 0.13f,
                )
            }
            val q = floor(p * 24f).toInt()
            if (hash01(q, 611) > 0.55f) {
                val deg = hash01(q, 612) * 360f
                drawLine(
                    Color(0xFFFDE047), pt(c, r * 1.28f, deg), pt(c, r * 1.95f, deg),
                    r * 0.028f, StrokeCap.Round, alpha = 0.9f,
                )
            }
        }
        "divine" -> {
            // Cincin cahaya turun dari halo menyapu sayap lalu memudar
            val life = fract(p)
            ringStroke(
                Offset(c.x, c.y - r * 1.55f + life * r * 2.6f),
                r * (0.55f + life * 1.15f), Color(0xFFF6E2A0), r * 0.030f,
                alpha = sin((PI * life).toFloat()) * 0.45f,
            )
        }
        "apocalypse" -> {
            // Retakan api menjalar keluar dari ring, berganti tiap kuantum
            val q = floor(p * 6f).toInt()
            for (k in 0 until 4) {
                val deg = hash01(q * 4 + k, 621) * 360f
                jaggedBolt(
                    scratch, pt(c, r * 1.24f, deg), pt(c, r * 2.08f, deg + 24f),
                    seed = q * 13 + k, jitter = r * 0.13f,
                    color = Color(0xFFF97316), width = r * 0.022f, alpha = 0.85f,
                )
            }
        }
        "badai_naga" -> {
            // Badan naga kecil berenang mengelilingi ring di antara sayap
            val headDeg = -360f * p + 90f
            for (i in 0 until 10) {
                val deg = headDeg + i * 12f
                val pos = pt(c, r * (1.58f + 0.09f * sin(twoPi * 2f * p - i * 0.6f)), deg)
                drawCircle(
                    if (i % 2 == 0) Color(0xFF2DD4BF) else Color(0xFFA78BFA),
                    r * (0.085f - i * 0.005f), pos, alpha = 0.92f,
                )
            }
            val head = pt(c, r * 1.58f, headDeg)
            drawCircle(Color(0xFF99F6E4), r * 0.13f, head)
            drawCircle(Color.White, r * 0.035f, Offset(head.x, head.y - r * 0.04f))
        }
        "frost" -> {
            // Front pembekuan menyapu melingkar: kristal membesar saat
            // sapuan es melewatinya, lalu menyusut lagi
            val sweep = 360f * p - 90f
            for (i in 0 until 12) {
                val deg = i * 30f
                var diff = (deg - sweep) % 360f
                if (diff < 0f) diff += 360f
                val grow = (1f - diff / 130f).coerceIn(0f, 1f)
                if (grow > 0.03f) {
                    crystalShard(
                        scratch, pt(c, r * 1.30f, deg), deg,
                        r * (0.18f + 0.42f * grow), r * 0.13f,
                        Color.White, Color(0xFFBAE6FD), Color(0xFF0284C7), 0.35f + 0.60f * grow,
                    )
                }
            }
        }
        "rasi_bintang" -> {
            // Bintang jatuh melintasi peta rasi berkala
            val life = fract(2f * p)
            val from = Offset(c.x - r * 1.95f + life * r * 3.1f, c.y - r * 1.75f + life * r * 1.15f)
            drawLine(
                Color.White, Offset(from.x - r * 0.55f, from.y - r * 0.20f), from,
                r * 0.030f, StrokeCap.Round, alpha = sin((PI * life).toFloat()) * 0.9f,
            )
            sparkle(scratch, from, r * 0.15f, Color.White, sin((PI * life).toFloat()), rotDeg = 30f)
        }
        "emas_klasik" -> {
            // Kilau koin emas menyala bergiliran mengelilingi ring ukiran
            for (i in 0 until 12) {
                val deg = i * 30f + 15f
                val glow = pulse(p, 1, -i / 12f)
                val pos = pt(c, r * 1.72f, deg)
                drawCircle(Color(0xFFD4AF37), r * (0.055f + 0.030f * glow), pos, alpha = 0.45f + 0.50f * glow)
                sparkle(scratch, pos, r * 0.10f, Color(0xFFF6E2A0), glow, rotDeg = 60f * p + i * 30f)
            }
        }
        "chaos_nova" -> {
            // Pecahan kacau: orbit radius acak berubah tiap kuantum fase
            val q = floor(p * 10f).toInt()
            val cols = arrayOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFF4ADE80))
            for (i in 0 until 10) {
                val deg = hash01(q * 10 + i, 631) * 360f + 360f * p * (if (i % 2 == 0) 1f else -1.4f)
                val pos = pt(c, r * (1.45f + hash01(q * 10 + i, 632) * 0.60f), deg)
                crystalShard(
                    scratch, pos, deg, r * 0.24f, r * 0.11f,
                    Color.White, cols[i % cols.size], cols[(i + 2) % cols.size], 0.92f,
                )
            }
        }
        "tinta_sumi" -> {
            // Kepala kuas menyapu melingkar meninggalkan jejak tinta memudar
            val headDeg = 360f * p - 90f
            for (k in 0 until 7) {
                arcSeg(
                    c, r * 1.58f, headDeg - (k + 1) * 17f, 15f,
                    if (k % 3 == 2) Color(0xFFDC2626) else Color(0xFFE2E8F0),
                    r * (0.085f - k * 0.010f), alpha = 0.85f - k * 0.11f,
                )
            }
            val head = pt(c, r * 1.58f, headDeg)
            drawCircle(Color(0xFF0F172A), r * 0.10f, head, alpha = 0.95f)
            drawCircle(Color.White, r * 0.045f, Offset(head.x - r * 0.03f, head.y - r * 0.03f), alpha = 0.9f)
            for (i in 0 until 5) {
                val life = fract(p + hash01(i, 641))
                val pos = pt(c, r * (1.70f + life * 0.40f), headDeg - 30f - i * 26f)
                drawCircle(Color(0xFFE2E8F0), r * 0.030f, pos, alpha = (1f - life) * 0.8f)
            }
        }
        "supernova" -> {
            // Ledakan berdenyut: sinar memanjang-pendek + gelombang kejut ganda
            for (i in 0 until 12) {
                val deg = i * 30f + 18f * sin(twoPi * p)
                val len = r * (1.55f + 0.55f * pulse(p, 2, i / 12f))
                drawLine(
                    if (i % 2 == 0) Color(0xFFFBBF24) else Color(0xFFF472B6),
                    pt(c, r * 1.32f, deg), pt(c, len, deg),
                    r * 0.040f, StrokeCap.Round, alpha = 0.75f,
                )
            }
            shockwave(c, r, p, cycles = 2, color = Color(0xFFFDE68A), width = 0.024f)
        }
        "sakura_bloom" -> {
            // Pusaran kelopak: cincin kelopak berputar mengelilingi ring
            for (i in 0 until 10) {
                val deg = 360f * p + i * 36f
                val pos = pt(c, r * (1.62f + 0.14f * sin(twoPi * 2f * p + i)), deg)
                feather(
                    scratch, pos, deg + 90f,
                    len = r * 0.30f, width = r * 0.16f,
                    color = lerp(Color(0xFFF472B6), Color.White, (i % 3) * 0.25f),
                    alpha = 0.90f, veinColor = Color(0xFFDB2777),
                )
            }
        }
        "petir" -> {
            // Sambaran utama dari langit ke puncak ring, berkedip tajam
            val strike = fract(3f * p)
            if (strike < 0.30f) {
                val alpha = (1f - strike / 0.30f).coerceIn(0f, 1f)
                jaggedBolt(
                    scratch, Offset(c.x + r * 0.35f, c.y - r * 2.15f), pt(c, r * 1.18f, -78f),
                    seed = floor(p * 3f).toInt() * 17 + 3, jitter = r * 0.20f,
                    color = Color(0xFFFDE047), width = r * 0.040f, alpha = alpha,
                )
                drawCircle(Color(0xFFFEF9C3), r * 0.22f, pt(c, r * 1.18f, -78f), alpha = alpha * 0.55f)
            }
        }
        "bayangan" -> {
            // Gumpalan asap gelap bergeser tangensial berlawanan arah ring
            for (i in 0 until 7) {
                val deg = -360f * p + i * 51f
                val pos = pt(c, r * (1.52f + 0.18f * sin(twoPi * p + i * 1.3f)), deg)
                drawCircle(Color(0xFF1E1B4B), r * (0.20f + 0.05f * sin(twoPi * 2f * p + i)), pos, alpha = 0.42f)
                drawCircle(Color(0xFF6D28D9), r * 0.10f, pos, alpha = 0.30f)
            }
        }
        "neon_cyber" -> {
            // Pulsa data berlari menyusuri sudut-sudut heksagon
            for (k in 0 until 3) {
                val deg = 360f * 2f * p + k * 120f
                val pos = pt(c, r * 1.58f, deg)
                drawCircle(Color(0xFF22D3EE), r * 0.11f, pos, alpha = 0.40f)
                drawCircle(Color.White, r * 0.050f, pos)
                arcSeg(c, r * 1.58f, deg - 42f, 38f, Color(0xFFF472B6), r * 0.028f, alpha = 0.65f)
            }
        }
        "ombak_laut" -> {
            // Puncak buih berjalan mengelilingi gelombang
            for (i in 0 until 9) {
                val deg = 360f * p + i * 40f
                val pos = pt(c, r * (1.66f + 0.13f * sin((deg * PI / 180.0 * 5 + twoPi * 2f * p).toFloat())), deg)
                drawCircle(Color.White, r * (0.045f + 0.030f * pulse(p, 3, i / 9f)), pos, alpha = 0.85f)
            }
        }
        "hellfire" -> {
            // Lidah api raksasa berkedip tak beraturan di empat penjuru
            for (i in 0 until 4) {
                val deg = i * 90f + 45f
                val flick = 0.75f + 0.45f * hash01(floor(p * 14f).toInt() * 4 + i, 651)
                flame(
                    scratch, pt(c, r * 1.16f, deg), deg,
                    len = r * 0.85f * flick, width = r * 0.34f,
                    outer = Color(0xFFDC2626), inner = Color(0xFFFDE68A), alpha = 0.92f,
                    sway = r * 0.10f * sin(twoPi * 5f * p + i * 1.7f),
                )
            }
        }
        "prisma" -> {
            // Pecahan prisma berputar membiaskan sinar warna berganti
            val cols = arrayOf(Color(0xFFEF4444), Color(0xFFF59E0B), Color(0xFF4ADE80), Color(0xFF38BDF8), Color(0xFFA855F7))
            for (i in 0 until 5) {
                val deg = 360f * p + i * 72f
                val pos = pt(c, r * 1.66f, deg)
                crystalShard(
                    scratch, pos, deg + 90f * sin(twoPi * 2f * p + i),
                    r * 0.34f, r * 0.16f, Color.White, cols[i], cols[(i + 2) % cols.size], 0.95f,
                )
                drawLine(cols[i], pt(c, r * 1.30f, deg), pos, r * 0.024f, StrokeCap.Round, alpha = 0.55f)
            }
        }
        "aura_anime" -> {
            // Gelombang energi bergerigi mengembang keluar berulang
            for (k in 0 until 2) {
                val life = fract(2f * p + k * 0.5f)
                val rad = r * (1.30f + life * 0.85f)
                scratch.reset()
                for (s in 0..35) {
                    val deg = s * 10f
                    val jag = if (s % 2 == 0) 1.10f else 0.94f
                    val pos = pt(c, rad * jag, deg + 40f * life)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                scratch.close()
                drawPath(
                    scratch, Color(0xFFFDE68A), alpha = (1f - life) * 0.65f,
                    style = Stroke(r * 0.045f, join = StrokeJoin.Round),
                )
            }
        }
        "katana" -> {
            // Tebasan kilat melengkung menyapu separuh ring berkala
            val life = fract(2f * p)
            if (life < 0.45f) {
                val sweep = -170f + (life / 0.45f) * 200f
                arcSeg(c, r * 1.62f, sweep - 46f, 44f, Color(0xFFE2E8F0), r * 0.055f, alpha = (1f - life / 0.45f) * 0.9f)
                arcSeg(c, r * 1.62f, sweep - 20f, 18f, Color.White, r * 0.035f, alpha = (1f - life / 0.45f))
                sparkle(scratch, pt(c, r * 1.62f, sweep), r * 0.16f, Color.White, 1f - life / 0.45f, rotDeg = sweep)
            }
        }
        "hologram" -> {
            // Garis pindai vertikal menyapu naik-turun + glitch sesaat
            val scanY = c.y - r * 1.85f + (0.5f + 0.5f * sin(twoPi * p)) * r * 3.70f
            drawLine(
                Color(0xFF67E8F9), Offset(c.x - r * 1.85f, scanY), Offset(c.x + r * 1.85f, scanY),
                r * 0.030f, StrokeCap.Round, alpha = 0.55f,
            )
            drawLine(
                Color.White, Offset(c.x - r * 1.55f, scanY), Offset(c.x + r * 1.55f, scanY),
                r * 0.014f, StrokeCap.Round, alpha = 0.75f,
            )
            val q = floor(p * 12f).toInt()
            if (hash01(q, 661) > 0.62f) {
                val deg = hash01(q, 662) * 360f
                arcSeg(c, r * 1.52f, deg, 34f, Color(0xFFF472B6), r * 0.035f, alpha = 0.85f)
                arcSeg(c, r * 1.60f, deg + 6f, 34f, Color(0xFF22D3EE), r * 0.035f, alpha = 0.85f)
            }
        }
        "lubang_hitam" -> {
            // Aliran partikel spiral tersedot masuk ke cakram akresi
            for (i in 0 until 12) {
                val life = fract(p + hash01(i, 671))
                val deg = hash01(i, 672) * 360f + life * 260f
                val pos = pt(c, r * (2.10f - life * 0.82f), deg)
                drawCircle(
                    if (i % 3 == 0) Color.White else Color(0xFFFB923C),
                    r * (0.060f - life * 0.032f), pos,
                    alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f) * 0.95f,
                )
            }
        }
        "clockwork" -> {
            // Bandul jam berayun di dasar + detak jarum detik melompat
            val swing = 26f * sin(twoPi * 2f * p)
            val pivot = pt(c, r * 1.30f, 90f)
            val bob = pt(pivot, r * 0.72f, 90f + swing)
            drawLine(Color(0xFFD97706), pivot, bob, r * 0.035f, StrokeCap.Round, alpha = 0.95f)
            drawCircle(Color(0xFFF59E0B), r * 0.14f, bob)
            drawCircle(Color(0xFFFDE68A), r * 0.085f, bob)
            val tickDeg = -90f + floor(p * 12f) * 30f
            drawLine(
                Color(0xFFFDE68A), pt(c, r * 1.42f, tickDeg), pt(c, r * 1.72f, tickDeg),
                r * 0.040f, StrokeCap.Round, alpha = 0.95f,
            )
        }
        "sulur_hutan" -> {
            // Ujung sulur tumbuh mengelilingi ring, daun mekar di belakangnya
            val headDeg = 360f * p - 90f
            for (k in 0 until 8) {
                val deg = headDeg - k * 16f
                val pos = pt(c, r * 1.58f, deg)
                drawCircle(Color(0xFF22C55E), r * (0.045f + k * 0.006f), pos, alpha = 0.95f - k * 0.09f)
                if (k % 2 == 1) {
                    feather(
                        scratch, pos, deg + 55f,
                        len = r * (0.20f + k * 0.022f), width = r * 0.13f,
                        color = Color(0xFF4ADE80), alpha = 0.92f - k * 0.08f,
                        veinColor = Color(0xFF14532D),
                    )
                }
            }
            sparkle(scratch, pt(c, r * 1.58f, headDeg), r * 0.12f, Color(0xFFBBF7D0), 0.9f, rotDeg = headDeg)
        }
        "pixel_retro" -> {
            // Sprite hati piksel melompat + blok bonus berkedip pola arcade
            val hop = kotlin.math.abs(sin(twoPi * 2f * p))
            val pos = Offset(c.x, c.y - r * (1.72f + 0.22f * hop))
            val s = r * 0.13f
            val rows = arrayOf("XX.XX", "XXXXX", ".XXX.", "..X..")
            for (row in rows.indices) {
                for (colI in 0 until 5) {
                    if (rows[row][colI] == 'X') {
                        drawRect(
                            Color(0xFFEF4444),
                            topLeft = Offset(pos.x + (colI - 2.5f) * s, pos.y + (row - 2f) * s),
                            size = Size(s * 0.92f, s * 0.92f),
                        )
                    }
                }
            }
            val q = floor(p * 8f).toInt()
            for (i in 0 until 6) {
                if (hash01(q * 6 + i, 681) > 0.45f) {
                    val deg = i * 60f + 30f
                    val bp = pt(c, r * 2.02f, deg)
                    drawRect(
                        Color(0xFFFACC15),
                        topLeft = Offset(bp.x - r * 0.07f, bp.y - r * 0.07f),
                        size = Size(r * 0.14f, r * 0.14f), alpha = 0.95f,
                    )
                }
            }
        }
        else -> Unit
    }
}

private fun DrawScope.drawProfileBorder(
    id: String, p: Float, scratch: Path, clipScratch: Path, overflow: Float,
) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val r = size.minDimension / 2f / overflow
    val twoPi = (2.0 * PI).toFloat()

    // Clip keluar lingkaran foto: seluruh adegan (sayap, api, katana, cakram
    // akresi, flare) tampil DI BELAKANG foto profil; hanya ring/ornamen di
    // luar tepi foto yang terlihat. Wajah pengguna tidak pernah tertutup.
    clipScratch.reset()
    clipScratch.addRect(Rect(0f, 0f, size.width, size.height))
    clipScratch.addOval(Rect(center = c, radius = r * 0.995f))
    clipScratch.fillType = PathFillType.EvenOdd
    clipPath(clipScratch) {
    when (id) {
        // ---- Gratis: minimalis premium ----
        "neon_orbit" -> {
            metallicRing(scratch, c, r, p, Color(0xFF155E75), Color(0xFF22D3EE), Color(0xFFCFFAFE), width = 0.034f)
            val dash = r * 0.26f
            val gap = r * 0.21f
            dashedRing(c, r * 1.435f, Color(0xFFA78BFA), r * 0.022f, dash, gap, -p * (dash + gap) * 4, alpha = 0.60f)
            val satDeg = 360f * p - 90f
            arcSeg(c, r * 1.435f, satDeg - 54f, 48f, Color(0xFF22D3EE), r * 0.034f, alpha = 0.38f)
            arcSeg(c, r * 1.435f, satDeg - 30f, 25f, Color(0xFFA5F3FC), r * 0.038f, alpha = 0.65f)
            val sat = pt(c, r * 1.435f, satDeg)
            drawCircle(Color(0xFF22D3EE), r * 0.16f, sat, alpha = 0.32f)
            drawCircle(Color.White, r * 0.080f, sat)
            drawCircle(Color(0xFF0891B2), r * 0.050f, sat)
            sparkle(scratch, sat, r * 0.16f, Color.White, 0.75f, rotDeg = satDeg)
            starField(scratch, c, r, p, count = 3, salt = 5, color = Color(0xFFCFFAFE))
        }

        "sakura" -> {
            val pink = Color(0xFFF2A7C3)
            metallicRing(scratch, c, r, p, Color(0xFF8A4B5E), pink, Color(0xFFFFF0F5), width = 0.034f, shineCycles = 0)
            blossom(
                scratch, pt(c, r * 1.329f, -138f), r * 0.31f, pink, 0.97f,
                rotDeg = -18f + 13f * sin(twoPi * p),
            )
            blossom(
                scratch, pt(c, r * 1.317f, 44f), r * 0.24f, pink, 0.94f,
                rotDeg = 24f - 11f * sin(twoPi * p + 1.4f),
            )
            for (i in 0 until 7) {
                val life = fract(p + hash01(i, 13))
                val deg = hash01(i, 14) * 360f + life * 72f
                val pos = pt(c, r * (1.353f + 0.27f * sin(twoPi * (2 * life + hash01(i, 15)))), deg)
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                feather(
                    scratch, pt(pos, -r * 0.05f, deg + 90f + life * 200f), deg + 90f + life * 200f,
                    len = r * (0.23f + hash01(i, 16) * 0.09f), width = r * 0.15f,
                    color = lerp(pink, Color.White, hash01(i, 17) * 0.55f), alpha = alpha * 0.92f,
                    veinColor = Color(0xFFEC4899),
                )
            }
        }

        "ocean" -> {
            metallicRing(scratch, c, r, p, Color(0xFF075985), Color(0xFF38BDF8), Color(0xFFE0F2FE), width = 0.034f, shineCycles = 1)
            // Ombak beriak di busur bawah (tiga lapisan)
            val waveCols = arrayOf(Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFFBAE6FD))
            for (layer in 0 until 3) {
                scratch.reset()
                val dirSign = if (layer % 2 == 0) 1f else -1f
                for (s in 0..31) {
                    val deg = 28f + s * 4f
                    val rad = r * (1.259f + layer * 0.16f) +
                        r * 0.075f * sin((deg * PI / 180.0 * 5 + dirSign * twoPi * 2 * p + layer * 1.235f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                drawPath(
                    scratch, waveCols[layer], alpha = 0.78f + layer * 0.08f,
                    style = Stroke(r * (0.048f - layer * 0.008f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            // Buih + mutiara kecil di dasar + gelembung naik di sisi
            for (i in 0 until 6) {
                val pos = pt(c, r * 1.611f, 42f + i * 19f)
                drawCircle(Color.White, r * 0.034f, pos, alpha = 0.35f + 0.55f * pulse(p, 2, i * 0.21f))
            }
            gemDiamond(scratch, c, r, 90f, r * 0.10f, Color(0xFFBAE6FD))
            for (i in 0 until 5) {
                val life = fract(2 * p + hash01(i, 21))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.447f + 0.11f * sin(twoPi * (life * 2 + hash01(i, 22)))),
                    c.y + r * 1.32f - life * r * 2.64f,
                )
                val alpha = sin((PI * life).toFloat())
                ringStroke(pos, r * (0.052f + hash01(i, 23) * 0.042f), Color(0xFFBAE6FD), r * 0.020f, alpha = alpha * 0.9f)
                drawCircle(Color.White, r * 0.012f, Offset(pos.x - r * 0.016f, pos.y - r * 0.016f), alpha = alpha)
            }
        }

        // ---- Katalog referensi: 24 border (level / streak / developer) ----
        "overdrive" -> {
            val cyan = Color(0xFF38BDF8)
            val violet = Color(0xFF8B5CF6)
            val laser = Color(0xFFFDE047)
            val flap = 3.5f * sin(twoPi * 2 * p)
            cyberWing(scratch, c, r, -1, violet, cyan, p, flapDeg = flap)
            cyberWing(scratch, c, r, 1, violet, cyan, p, flapDeg = flap)
            metallicRing(scratch, c, r, p, Color(0xFF312E81), violet, Color.White, width = 0.034f, shineCycles = 3)
            hexRing(scratch, c, r * 1.494f, 360f * p * 0.5f + 30f, laser, r * 0.030f, 0.90f)
            hexRing(scratch, c, r * 1.494f, 360f * p * 0.5f + 33f, cyan, r * 0.012f, 0.55f)
            // Lingkaran laser kuning luar seperti referensi
            ringStroke(c, r * 1.88f, laser, r * 0.016f, alpha = 0.45f)
            // Garis laser horizontal kuning per sisi
            for (sideSign in intArrayOf(-1, 1)) {
                for (ly in floatArrayOf(-0.20f, 0.15f, 0.50f)) {
                    drawLine(
                        laser,
                        Offset(c.x + sideSign * r * 1.55f, c.y + r * ly),
                        Offset(c.x + sideSign * r * 2.35f, c.y + r * ly),
                        r * 0.016f, StrokeCap.Round, alpha = 0.70f,
                    )
                }
            }
            // Aliran data: tick berputar + simpul meluncur di ring luar
            tickRing(c, r, 1.658f, p, count = 24, color = cyan, len = r * 0.085f, width = r * 0.018f, alpha = 0.7f)
            for (i in 0 until 3) {
                val deg = 360f * p * 2f + i * 120f
                val pos = pt(c, r * 1.494f, deg)
                drawCircle(violet, r * 0.11f, pos, alpha = 0.35f)
                drawCircle(Color.White, r * 0.050f, pos)
            }
            // Glitch: irisan busur bergeser acak per kuantum fase
            val q = floor(p * 16f).toInt()
            if (hash01(q, 501) > 0.45f) {
                val gDeg = hash01(q, 502) * 360f
                arcSeg(c, r * 1.305f, gDeg, 26f, violet, r * 0.030f, alpha = 0.8f)
                arcSeg(c, r * 1.399f, gDeg + 4f, 18f, cyan, r * 0.022f, alpha = 0.8f)
            }
            starField(scratch, c, r, p, count = 9, salt = 503, color = Color(0xFFA5F3FC))
        }

        "divine" -> {
            val gold = Color(0xFFD4AF37)
            val goldLight = Color(0xFFF6E2A0)
            val flap = 4f * sin(twoPi * 2 * p)
            // Sayap malaikat raksasa berlapis bulu putih-emas
            wingLayered(scratch, c, r, -1, Color(0xFFB98A3E), Color(0xFFE8C877), Color(0xFFFFF3C4), flapDeg = flap, scale = 1.08f, veinColor = Color(0xFF92400E))
            wingLayered(scratch, c, r, 1, Color(0xFFB98A3E), Color(0xFFE8C877), Color(0xFFFFF3C4), flapDeg = flap, scale = 1.08f, veinColor = Color(0xFF92400E))
            // Sinar surgawi dari atas
            for (i in -2..2) {
                val sway = 3f * sin(twoPi * p + i)
                val top = Offset(c.x + i * r * 0.55f, c.y - r * 1.95f)
                val bottom = pt(c, r * 1.235f, -90f + i * 17f + sway)
                drawLine(
                    goldLight, top, bottom, r * 0.075f, StrokeCap.Round,
                    alpha = 0.16f + 0.10f * pulse(p, 2, i * 0.13f),
                )
            }
            metallicRing(scratch, c, r, p, Color(0xFF92400E), gold, goldLight, width = 0.040f, double = true, shineCycles = 1)
            runeRing(scratch, c, r, p, goldLight)
            haloGold(c, r, p, gold, goldLight)
            gemDiamond(scratch, c, r, 90f, r * 0.105f, goldLight)
            // Bulu putih jatuh perlahan
            for (i in 0 until 2) {
                val life = fract(p + hash01(i, 511))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.517f + 0.11f * sin(twoPi * (2 * life + hash01(i, 512)))),
                    c.y - r * 1.38f + life * r * 2.76f,
                )
                feather(
                    scratch, pos, 90f + side * (14f + 20f * sin(twoPi * 2 * life)),
                    len = r * 0.32f, width = r * 0.12f,
                    color = Color.White, alpha = sin((PI * life).toFloat()) * 0.45f,
                    veinColor = gold,
                )
            }
            starField(scratch, c, r, p, count = 6, salt = 513, color = goldLight, degFrom = -175f, degSpan = 170f)
        }

        "apocalypse" -> {
            // Sayap api gelap raksasa berlapis bulu (gelap -> merah -> oranye),
            // mengepak halus di belakang ring; api/meteor/petir di depannya.
            val apoFlap = 4f * sin(twoPi * 2 * p)
            wingLayered(scratch, c, r, -1, Color(0xFF7C2D12), Color(0xFFC2410C), Color(0xFFF59E0B), flapDeg = apoFlap, scale = 1.14f, veinColor = Color(0xFFFDE68A))
            wingLayered(scratch, c, r, 1, Color(0xFF7C2D12), Color(0xFFC2410C), Color(0xFFF59E0B), flapDeg = apoFlap, scale = 1.14f, veinColor = Color(0xFFFDE68A))
            ringStroke(c, r * 1.30f, Color(0xFF7C3AED), r * 0.30f, alpha = 0.18f)
            metallicRing(scratch, c, r, p, Color(0xFF431407), Color(0xFFEA580C), Color(0xFFFDE68A), width = 0.038f, double = true, shineCycles = 2)
            // Shard kristal cyan di bawah seperti referensi
            for (shardDeg in floatArrayOf(65f, 90f, 115f)) {
                crystalShard(
                    scratch, pt(c, r * 1.25f, shardDeg), shardDeg,
                    r * 0.42f, r * 0.15f,
                    Color(0xFFCCFBF1), Color(0xFF2DD4BF), Color(0xFF0F766E), 0.95f,
                )
            }
            flameArc(
                scratch, c, r, p, fromDeg = 8f, toDeg = 172f, count = 13,
                outer = Color(0xFF991B1B), mid = Color(0xFFEA580C), inner = Color(0xFFFDE68A), maxLen = 0.30f,
            )
            flameArc(
                scratch, c, r, p, fromDeg = -168f, toDeg = -12f, count = 7,
                outer = Color(0xFF7C2D12), mid = Color(0xFFF97316), inner = Color(0xFFFDE68A), maxLen = 0.17f,
            )
            shockwave(c, r, p, cycles = 2, color = Color(0xFFFB923C))
            meteors(scratch, c, r, p, count = 2, color = Color(0xFFF97316))
            // Petir melompat antar titik ring, berganti per kuantum fase
            val q = floor(p * 10f).toInt()
            for (k in 0 until 2) {
                val aDeg = hash01(q * 3 + k, 521) * 360f
                val bDeg = aDeg + 55f + hash01(q * 3 + k, 522) * 70f
                jaggedBolt(
                    scratch, pt(c, r * 1.50f, aDeg), pt(c, r * 1.50f, bDeg),
                    seed = q * 7 + k, jitter = r * 0.22f,
                    color = if (k == 0) Color(0xFFA78BFA) else Color(0xFFFDE68A),
                    width = r * 0.020f, alpha = 0.9f,
                )
            }
            embers(c, r, p, count = 9, salt = 523, color = Color(0xFFFDBA74), cycles = 2)
        }

        "badai_naga" -> {
            val teal = Color(0xFF22D3EE)
            val flap = 4.5f * sin(twoPi * 2 * p)
            // Kiri cyan-biru, kanan ungu-violet, tembus cahaya berusuk
            // terang seperti referensi (bukan hijau solid dua sisi).
            dragonWing(scratch, c, r, -1, Color(0xFF0369A1), Color(0xFF22D3EE), Color(0xFFA5F3FC), flapDeg = flap, alpha = 0.88f)
            dragonWing(scratch, c, r, 1, Color(0xFF6D28D9), Color(0xFFA78BFA), Color(0xFFE9D5FF), flapDeg = flap, alpha = 0.88f)
            // Aurora bergelombang di busur atas
            val ribbonCols = arrayOf(Color(0xFF34D399), Color(0xFF2DD4BF), Color(0xFF818CF8))
            for (layer in 0 until 3) {
                scratch.reset()
                for (s in 0..39) {
                    val deg = -168f + s * 4f
                    val rad = r * (1.30f + layer * 0.14f) +
                        r * 0.085f * sin((deg * PI / 180.0 * 3 + twoPi * p + layer * 1.587f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                drawPath(
                    scratch, ribbonCols[layer], alpha = 0.30f - layer * 0.04f,
                    style = Stroke(r * (0.080f - layer * 0.013f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            metallicRing(scratch, c, r, p, Color(0xFF164E63), teal, Color(0xFFE9D5FF), width = 0.036f, double = true, shineDir = -1, shineCycles = 1)
            // Tornado berputar di dasar: elips menyempit ke bawah
            for (i in 0 until 4) {
                val t = i / 3f
                val w = r * (1.08f - 0.64f * t)
                val cy = c.y + r * (1.18f + 0.18f * i)
                val sway = sin(twoPi * 2 * p + i * 0.9f) * r * 0.06f * t
                drawArc(
                    color = lerp(Color(0xFF99F6E4), Color(0xFF0F766E), t),
                    startAngle = 360f * p * 2f + i * 70f, sweepAngle = 250f, useCenter = false,
                    topLeft = Offset(c.x - w / 2 + sway, cy - r * 0.10f),
                    size = Size(w, r * 0.20f), alpha = 0.40f - 0.07f * t,
                    style = Stroke(r * 0.045f, cap = StrokeCap.Round),
                )
            }
            val q = floor(p * 12f).toInt()
            val aDeg = -160f + hash01(q, 531) * 140f
            jaggedBolt(
                scratch, pt(c, r * 1.705f, aDeg), pt(c, r * 1.188f, aDeg + 26f),
                seed = q * 5, jitter = r * 0.14f,
                color = Color(0xFFA5F3FC), width = r * 0.018f, alpha = 0.95f,
            )
            starField(scratch, c, r, p, count = 6, salt = 532, color = Color.White, degFrom = -175f, degSpan = 170f)
        }

        "frost" -> {
            metallicRing(scratch, c, r, p, Color(0xFF155E75), Color(0xFF7DD3FC), Color.White, width = 0.034f, double = true, shineCycles = 0)
            val light = Color(0xFFE0F2FE)
            val mid = Color(0xFF7DD3FC)
            val deep = Color(0xFF0284C7)
            // Kristal tumbuh mengelilingi ring: mahkota atas besar, sisi & bawah kecil
            val cluster = arrayOf(
                Triple(-158f, 0.34f, 0.16f), Triple(-126f, 0.46f, 0.19f),
                Triple(-90f, 0.55f, 0.20f), Triple(-54f, 0.46f, 0.19f),
                Triple(-22f, 0.34f, 0.16f), Triple(178f, 0.28f, 0.14f),
                Triple(2f, 0.28f, 0.14f), Triple(52f, 0.25f, 0.13f),
                Triple(90f, 0.30f, 0.14f), Triple(128f, 0.25f, 0.13f),
            )
            for ((index, shardDef) in cluster.withIndex()) {
                val (deg, len, width) = shardDef
                val grow = 1f + 0.06f * pulse(p, 2, index * 0.15f)
                crystalShard(
                    scratch, pt(c, r * 1.071f, deg), deg,
                    r * len * grow, r * width, light, mid, deep, 0.97f,
                )
            }
            // Baris kristal luar lebih kecil di celah antar kristal utama
            for (deg in floatArrayOf(-142f, -108f, -72f, -38f, 160f, 24f, 70f, 110f)) {
                crystalShard(
                    scratch, pt(c, r * 1.30f, deg), deg,
                    r * 0.34f, r * 0.13f, light, mid, deep, 0.70f,
                )
            }
            // Salju turun menyebar di seluruh adegan
            for (i in 0 until 14) {
                val life = fract(p + hash01(i, 541))
                val side = if (hash01(i, 542) > 0.5f) 1f else -1f
                val x = c.x + side * r * (1.188f + hash01(i, 543) * 0.88f) +
                    sin(twoPi * (2 * life + hash01(i, 544))) * r * 0.04f
                val y = c.y - r * 2.28f + life * r * 4.56f
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                drawCircle(Color.White, r * (0.024f + hash01(i, 545) * 0.028f), Offset(x, y), alpha = alpha * 0.9f)
            }
            gemDiamond(scratch, c, r, 90f, r * 0.10f, Color(0xFFA5F3FC))
            starField(scratch, c, r, p, count = 5, salt = 546, color = Color.White)
        }

        "rasi_bintang" -> {
            metallicRing(scratch, c, r, p, Color(0xFF312E81), Color(0xFF818CF8), Color(0xFFE0E7FF), width = 0.032f, shineCycles = 0)
            // Peta rasi: bintang tetap di annulus + garis penghubung berpendar
            val starDegs = floatArrayOf(-165f, -128f, -96f, -58f, -24f, 14f, 48f, 84f, 118f, 152f, 186f, 222f)
            val starRad = floatArrayOf(1.564f, 1.799f, 1.470f, 1.846f, 1.540f, 1.776f, 1.494f, 1.823f, 1.517f, 1.799f, 1.470f, 1.752f)
            val rot = 18f * sin(twoPi * p)
            var prev: Offset? = null
            for (i in starDegs.indices) {
                val pos = pt(c, r * starRad[i], starDegs[i] + rot)
                prev?.let { from ->
                    drawLine(
                        Color(0xFFA5B4FC), from, pos, r * 0.012f, StrokeCap.Round,
                        alpha = 0.35f + 0.30f * pulse(p, 2, i * 0.11f),
                    )
                }
                prev = pos
            }
            for (i in starDegs.indices) {
                val pos = pt(c, r * starRad[i], starDegs[i] + rot)
                val twinkle = 0.35f + 0.65f * pulse(p, 3, hash01(i, 551))
                drawCircle(Color(0xFFC7D2FE), r * 0.09f, pos, alpha = twinkle * 0.35f)
                sparkle(scratch, pos, r * (0.085f + 0.055f * twinkle), Color.White, twinkle, rotDeg = 30f * p + i * 23f)
                drawCircle(Color.White, r * 0.018f, pos, alpha = twinkle)
            }
            // Orbit luar putus-putus mengelilingi peta rasi
            val orbitDash = r * 0.11f
            val orbitGap = r * 0.09f
            dashedRing(c, r * 1.987f, Color(0xFF818CF8), r * 0.014f, orbitDash, orbitGap, -p * (orbitDash + orbitGap) * 3, alpha = 0.35f)
            // Bintang latar kecil + bulan sabit di kanan atas
            starField(scratch, c, r, p, count = 9, salt = 552, color = Color(0xFFC7D2FE))
            val moon = pt(c, r * 1.705f, -42f + rot * 0.4f)
            drawArc(
                color = Color(0xFFFDE68A), startAngle = 55f, sweepAngle = 250f, useCenter = false,
                topLeft = Offset(moon.x - r * 0.13f, moon.y - r * 0.13f),
                size = Size(r * 0.26f, r * 0.26f), alpha = 0.95f,
                style = Stroke(r * 0.075f, cap = StrokeCap.Round),
            )
        }

        "emas_klasik" -> {
            val gold = Color(0xFFD4AF37)
            val goldLight = Color(0xFFF6E2A0)
            metallicRing(scratch, c, r, p, Color(0xFF713F12), gold, goldLight, width = 0.044f, double = true, shineCycles = 1)
            // Ukiran: tick radial halus + pola belah ketupat kecil mengelilingi ring
            tickRing(c, r, 1.411f, p, count = 36, color = gold, len = r * 0.075f, width = r * 0.014f, alpha = 0.55f)
            // Ring luar tipis + tick berlawanan arah: bingkai klasik berlapis
            ringStroke(c, r * 1.799f, gold, r * 0.013f, alpha = 0.42f)
            tickRing(c, r, 1.893f, p, count = 24, color = goldLight, len = r * 0.055f, width = r * 0.010f, dir = -1, alpha = 0.45f)
            for (i in 0 until 12) {
                val deg = i * 30f + 360f * p * 0.25f
                val pos = pt(c, r * 1.552f, deg)
                rotate(deg + 90f, pos) {
                    val s = r * 0.062f
                    scratch.reset()
                    scratch.moveTo(pos.x, pos.y - s)
                    scratch.lineTo(pos.x + s * 0.65f, pos.y)
                    scratch.lineTo(pos.x, pos.y + s)
                    scratch.lineTo(pos.x - s * 0.65f, pos.y)
                    scratch.close()
                    drawPath(scratch, goldLight, alpha = 0.55f + 0.40f * pulse(p, 2, i / 12f))
                }
            }
            // Permata kardinal + medali bawah
            gemDiamond(scratch, c, r, -90f, r * 0.115f, Color(0xFFDC2626))
            gemDiamond(scratch, c, r, 0f, r * 0.092f, Color(0xFF2563EB))
            gemDiamond(scratch, c, r, 180f, r * 0.092f, Color(0xFF059669))
            val medal = pt(c, r * 1.376f, 90f)
            drawCircle(gold, r * 0.145f, medal)
            drawCircle(goldLight, r * 0.110f, medal)
            sparkle(scratch, medal, r * 0.09f, Color(0xFF92400E), 0.9f, rotDeg = 45f * p)
            starField(scratch, c, r, p, count = 5, salt = 561, color = goldLight)
        }

        "chaos_nova" -> {
            // Ledakan bintang pelangi rapat seperti referensi:
            // 14 spike segitiga bergantian panjang, tanpa sayap/halo.
            val rainbow = arrayOf(
                Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFACC15),
                Color(0xFF4ADE80), Color(0xFF22D3EE), Color(0xFF818CF8),
                Color(0xFFF472B6),
            )
            for (i in 0 until 14) {
                val deg = i * (360f / 14f) + 14f * sin(twoPi * p)
                val tipRad = r * (if (i % 2 == 0) 1.62f else 1.42f) *
                    (0.94f + 0.10f * pulse(p, 2, i / 14f))
                val base = pt(c, r * 1.10f, deg)
                val tip = pt(c, tipRad, deg)
                val wHalf = r * 0.13f
                val b1 = pt(base, wHalf, deg + 90f)
                val b2 = pt(base, wHalf, deg - 90f)
                scratch.reset()
                scratch.moveTo(b1.x, b1.y)
                scratch.lineTo(tip.x, tip.y)
                scratch.lineTo(b2.x, b2.y)
                scratch.close()
                drawPath(scratch, rainbow[i % rainbow.size], alpha = 0.95f)
                drawCircle(Color.White, r * 0.035f, tip, alpha = 0.85f)
            }
            // Ring pelangi berputar
            rotate(360f * p, c) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFACC15),
                            Color(0xFF4ADE80), Color(0xFF22D3EE), Color(0xFF818CF8),
                            Color(0xFFF472B6), Color(0xFFEF4444),
                        ),
                        center = c,
                    ),
                    radius = r * RING_R, center = c, style = Stroke(r * 0.070f),
                )
            }
            ringStroke(c, r * 1.066f, Color.White, r * 0.012f, alpha = 0.65f)
            ringStroke(c, r * 1.348f, Color(0xFFF6E2A0), r * 0.016f, alpha = 0.85f)
            shockwave(c, r, p, cycles = 2, color = Color(0xFFC4B5FD))
            val q = floor(p * 12f).toInt()
            for (k in 0 until 2) {
                val aDeg = hash01(q * 3 + k, 571) * 360f
                jaggedBolt(
                    scratch, pt(c, r * 1.55f, aDeg), pt(c, r * 1.25f, aDeg + 38f),
                    seed = q * 9 + k, jitter = r * 0.16f,
                    color = Color(0xFFFDE68A), width = r * 0.018f, alpha = 0.95f,
                )
            }
            embers(c, r, p, count = 8, salt = 572, color = Color(0xFFFDBA74), cycles = 2)
            starField(scratch, c, r, p, count = 8, salt = 573, color = Color.White)
            gemDiamond(scratch, c, r, 90f, r * 0.11f, Color(0xFFA855F7))
        }

        "tinta_sumi" -> {
            // Sapuan kuas tinta: busur tebal-tipis berlapis mengelilingi ring,
            // ujung menyapu mengikuti fase, percikan tinta di luar.
            // Referensi: sapuan putih/abu terang dominan di latar navy;
            // tinta hitam hanya satu layer aksen.
            val ink = Color(0xFFE5E7EB)
            val inkSoft = Color(0xFF9CA3AF)
            val inkDark = Color(0xFF111827)
            ringStroke(c, r * 1.235f, inkSoft, r * 0.10f, alpha = 0.16f)
            for (layer in 0 until 3) {
                val start = -70f + layer * 118f + 26f * sin(twoPi * p + layer * 2.1f)
                val sweep = 148f - layer * 22f
                val segs = 22
                for (s in 0 until segs) {
                    val t = s.toFloat() / (segs - 1)
                    val deg = start + sweep * t
                    val taper = sin((PI * (0.12f + 0.76f * t)).toFloat()).coerceIn(0.12f, 1f)
                    val rad = r * (1.14f + layer * 0.10f) + r * 0.04f * sin((deg * PI / 180.0 * 2 + twoPi * p).toFloat())
                    arcSeg(
                        c, rad, deg, sweep / segs + 1.5f,
                        if (layer == 1) inkDark else if (layer == 2) inkSoft else ink,
                        r * 0.105f * taper * (1f - layer * 0.16f),
                        alpha = if (layer == 1) 0.55f else 0.90f - layer * 0.10f,
                    )
                }
            }
            // Sapuan kuas luar besar tembus pandang mengelilingi adegan
            arcSeg(c, r * 1.52f, -165f + 18f * sin(twoPi * p), 205f, inkSoft, r * 0.055f, alpha = 0.22f)
            arcSeg(c, r * 1.52f, 32f - 18f * sin(twoPi * p), 120f, ink, r * 0.040f, alpha = 0.20f)
            // Sapuan terang tipis kontras + kilau berjalan
            arcSeg(c, r * 1.153f, -90f + 360f * p - 30f, 60f, Color.White, r * 0.020f, alpha = 0.75f)
            ringStroke(c, r * 1.071f, Color(0xFFE5E7EB), r * 0.011f, alpha = 0.8f)
            // Percikan tinta
            for (i in 0 until 12) {
                val deg = hash01(i, 581) * 360f + 14f * sin(twoPi * p + i)
                val pos = pt(c, r * (1.35f + hash01(i, 582) * 0.30f), deg)
                drawCircle(
                    ink, r * (0.022f + hash01(i, 583) * 0.042f), pos,
                    alpha = 0.45f + 0.45f * pulse(p, 2, hash01(i, 584)),
                )
            }
            // Stempel merah (hanko) di kanan bawah dengan goresan putih
            val stamp = pt(c, r * 1.42f, 48f)
            val ss = r * 0.24f
            rotate(8f + 3f * sin(twoPi * p), stamp) {
                drawRoundRect(
                    Color(0xFFDC2626),
                    topLeft = Offset(stamp.x - ss / 2, stamp.y - ss / 2),
                    size = Size(ss, ss), cornerRadius = CornerRadius(ss * 0.16f, ss * 0.16f),
                    alpha = 0.96f,
                )
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(stamp.x - ss * 0.36f, stamp.y - ss * 0.36f),
                    size = Size(ss * 0.72f, ss * 0.72f), cornerRadius = CornerRadius(ss * 0.08f, ss * 0.08f),
                    alpha = 0.85f, style = Stroke(ss * 0.07f),
                )
                drawLine(Color.White, Offset(stamp.x - ss * 0.24f, stamp.y - ss * 0.18f), Offset(stamp.x + ss * 0.24f, stamp.y - ss * 0.18f), ss * 0.09f, StrokeCap.Round)
                drawLine(Color.White, Offset(stamp.x, stamp.y - ss * 0.30f), Offset(stamp.x, stamp.y + ss * 0.26f), ss * 0.09f, StrokeCap.Round)
                drawLine(Color.White, Offset(stamp.x - ss * 0.22f, stamp.y + ss * 0.14f), Offset(stamp.x + ss * 0.22f, stamp.y + ss * 0.14f), ss * 0.09f, StrokeCap.Round)
            }
        }

        "supernova" -> {
            val gold = Color(0xFFFBBF24)
            // Sinar ledakan bergerigi mengelilingi ring
            for (i in 0 until 16) {
                val deg = i * 22.5f + 10f * sin(twoPi * p)
                val long = i % 2 == 0
                val len = r * (if (long) 0.52f else 0.34f) * (0.85f + 0.30f * pulse(p, 2, i / 16f))
                val base = pt(c, r * 1.141f, deg)
                val tip = pt(c, r * 1.141f + len, deg)
                val wHalf = r * 0.080f
                val b1 = pt(base, wHalf, deg + 90f)
                val b2 = pt(base, wHalf, deg - 90f)
                scratch.reset()
                scratch.moveTo(b1.x, b1.y)
                scratch.lineTo(tip.x, tip.y)
                scratch.lineTo(b2.x, b2.y)
                scratch.close()
                drawPath(
                    scratch,
                    arrayOf(Color(0xFF7C3AED), Color(0xFFEC4899), Color(0xFFF97316))[i % 3],
                    alpha = 0.92f,
                )
            }
            metallicRing(scratch, c, r, p, Color(0xFF7C2D12), Color(0xFFF472B6), Color(0xFFFFFBEB), width = 0.040f, double = true, shineCycles = 2)
            ringStroke(c, r * 1.32f, Color(0xFF7C3AED), r * 0.020f, alpha = 0.50f)
            ringStroke(c, r * 1.48f, Color(0xFFEC4899), r * 0.016f, alpha = 0.50f)
            shockwave(c, r, p, cycles = 2, color = Color(0xFFFDE68A))
            // Lens flare horizontal + vertikal
            val flareA = 0.35f + 0.40f * pulse(p, 2)
            drawLine(Color.White, Offset(c.x - r * 1.70f, c.y), Offset(c.x + r * 1.70f, c.y), r * 0.016f, StrokeCap.Round, alpha = flareA * 0.45f)
            drawLine(Color(0xFFF472B6), Offset(c.x - r * 1.55f, c.y), Offset(c.x + r * 1.55f, c.y), r * 0.045f, StrokeCap.Round, alpha = flareA * 0.25f)
            drawLine(Color.White, Offset(c.x, c.y - r * 1.940f), Offset(c.x, c.y + r * 1.940f), r * 0.012f, StrokeCap.Round, alpha = flareA * 0.45f)
            // Pecahan terlempar keluar
            for (i in 0 until 10) {
                val life = fract(p + hash01(i, 591))
                val deg = hash01(i, 592) * 360f
                val pos = pt(c, r * (1.25f + life * 0.40f), deg)
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                crystalShard(
                    scratch, pos, deg, r * 0.18f, r * 0.09f,
                    Color(0xFFFFFBEB), gold, Color(0xFF92400E), alpha * 0.95f,
                )
            }
            starField(scratch, c, r, p, count = 7, salt = 593, color = Color.White)
        }

        "sakura_bloom" -> {
            val pink = Color(0xFFF472B6)
            val pinkLight = Color(0xFFFBCFE8)
            // Glow merah muda berlapis + ring rose-gold tebal (beda dari Sakura gratis)
            ringStroke(c, r * 1.305f, pink, r * 0.16f, alpha = 0.14f + 0.07f * pulse(p, 2))
            metallicRing(scratch, c, r, p, Color(0xFF9D174D), pink, pinkLight, width = 0.040f, double = true, shineCycles = 0)
            // Tiga bunga sakura besar di ring
            blossom(scratch, pt(c, r * 1.30f, -140f), r * 0.26f, pink, 0.98f, rotDeg = -16f + 12f * sin(twoPi * p))
            blossom(scratch, pt(c, r * 1.30f, -38f), r * 0.23f, pink, 0.96f, rotDeg = 20f - 10f * sin(twoPi * p + 1.2f))
            blossom(scratch, pt(c, r * 1.30f, 96f), r * 0.22f, pink, 0.96f, rotDeg = 8f + 11f * sin(twoPi * p + 2.4f))
            // Badai kelopak beterbangan mengelilingi
            for (i in 0 until 12) {
                val life = fract(p + hash01(i, 601))
                val deg = hash01(i, 602) * 360f + life * 110f
                val pos = pt(c, r * (1.400f + 0.36f * sin(twoPi * (2 * life + hash01(i, 603)))), deg)
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                feather(
                    scratch, pt(pos, -r * 0.055f, deg + 90f + life * 260f), deg + 90f + life * 260f,
                    len = r * (0.25f + hash01(i, 604) * 0.11f), width = r * 0.16f,
                    color = lerp(pink, Color.White, hash01(i, 605) * 0.6f), alpha = alpha * 0.94f,
                    veinColor = Color(0xFFDB2777),
                )
            }
            gemDiamond(scratch, c, r, 180f, r * 0.095f, pinkLight)
            gemDiamond(scratch, c, r, 0f, r * 0.095f, pinkLight)
            starField(scratch, c, r, p, count = 5, salt = 606, color = pinkLight)
        }

        "petir" -> {
            metallicRing(scratch, c, r, p, Color(0xFF713F12), Color(0xFFFACC15), Color(0xFFFEF9C3), width = 0.036f, shineCycles = 3)
            // Busur listrik melompat: pasangan titik berganti cepat per kuantum
            val q = floor(p * 18f).toInt()
            for (k in 0 until 3) {
                val aDeg = hash01(q * 5 + k, 611) * 360f
                val bDeg = aDeg + 48f + hash01(q * 5 + k, 612) * 64f
                val flicker = 0.55f + 0.45f * hash01(q * 5 + k, 613)
                jaggedBolt(
                    scratch, pt(c, r * 1.399f, aDeg), pt(c, r * 1.399f, bDeg),
                    seed = q * 13 + k, jitter = r * 0.17f,
                    color = if (k == 1) Color(0xFF67E8F9) else Color(0xFFFDE047),
                    width = r * 0.021f, alpha = flicker,
                )
            }
            // Sambaran dari luar ke ring + ikon petir di sisi
            val sDeg = hash01(q, 614) * 360f
            jaggedBolt(
                scratch, pt(c, r * 1.987f, sDeg), pt(c, r * 1.235f, sDeg + 14f),
                seed = q * 17, jitter = r * 0.15f,
                color = Color.White, width = r * 0.017f, alpha = 0.9f,
            )
            for (i in 0 until 2) {
                val deg = if (i == 0) -16f else 196f
                val flicker = 0.6f + 0.4f * pulse(p, 6, i * 0.37f)
                bolt(scratch, pt(c, r * 1.517f, deg), deg, r * 0.38f, Color(0xFFFACC15), flicker)
            }
            embers(c, r, p, count = 7, salt = 615, color = Color(0xFFA5F3FC), cycles = 2)
        }

        "bayangan" -> {
            val violet = Color(0xFF8B5CF6)
            // Kabut gelap berpusar: busur tebal tembus pandang berputar berlawanan
            for (layer in 0 until 4) {
                val dirSign = if (layer % 2 == 0) 1f else -1f
                for (s in 0 until 3) {
                    val start = dirSign * 360f * p * (0.5f + layer * 0.25f) + s * 120f + layer * 40f
                    arcSeg(
                        c, r * (1.306f + layer * 0.24f), start, 86f,
                        if (layer == 1) violet else Color(0xFF1E1B4B),
                        r * (0.18f - layer * 0.032f),
                        alpha = 0.34f - layer * 0.06f,
                    )
                }
            }
            metallicRing(scratch, c, r, p, Color(0xFF1E1B4B), Color(0xFF6D28D9), Color(0xFFC4B5FD), width = 0.036f, shineCycles = 0)
            // Pusaran asap kecil di sisi bawah
            for (side in intArrayOf(-1, 1)) {
                val center = Offset(c.x + side * r * 1.423f, c.y + r * 0.98f)
                for (i in 0 until 3) {
                    drawArc(
                        color = violet, startAngle = -360f * p * 2f + i * 60f, sweepAngle = 200f,
                        useCenter = false,
                        topLeft = Offset(center.x - r * (0.29f - i * 0.075f), center.y - r * (0.29f - i * 0.075f)),
                        size = Size(r * (0.58f - i * 0.15f), r * (0.58f - i * 0.15f)),
                        alpha = 0.30f + 0.12f * i,
                        style = Stroke(r * 0.028f, cap = StrokeCap.Round),
                    )
                }
            }
            // Sepasang mata ungu menyala di kabut atas (berkedip pelan)
            val blink = if (fract(p * 2f) > 0.94f) 0.15f else 1f
            val eyeY = c.y - r * 1.611f
            for (side in intArrayOf(-1, 1)) {
                val eye = Offset(c.x + side * r * 0.37f, eyeY)
                drawCircle(violet, r * 0.20f, eye, alpha = 0.35f * blink * (0.7f + 0.3f * pulse(p, 2)))
                drawOval(
                    Color(0xFFC4B5FD),
                    topLeft = Offset(eye.x - r * 0.135f, eye.y - r * 0.080f * blink),
                    size = Size(r * 0.27f, r * 0.16f * blink),
                    alpha = 0.95f,
                )
                drawOval(
                    Color(0xFF2E1065),
                    topLeft = Offset(eye.x - r * 0.032f, eye.y - r * 0.072f * blink),
                    size = Size(r * 0.064f, r * 0.144f * blink),
                )
            }
            embers(c, r, p, count = 7, salt = 621, color = Color(0xFFA78BFA))
        }

        "neon_cyber" -> {
            val cyan = Color(0xFF22D3EE)
            val magenta = Color(0xFFF472B6)
            metallicRing(scratch, c, r, p, Color(0xFF164E63), cyan, Color.White, width = 0.032f, shineCycles = 2)
            // Heksagon neon berputar + bayangan glitch magenta/cyan bergeser
            val rot = 360f * p * 0.5f
            val q = floor(p * 14f).toInt()
            val glitch = if (hash01(q, 631) > 0.6f) (hash01(q, 632) - 0.5f) * r * 0.13f else 0f
            hexRing(scratch, Offset(c.x + glitch, c.y), r * 1.564f, rot, magenta, r * 0.026f, 0.55f)
            hexRing(scratch, Offset(c.x - glitch, c.y), r * 1.564f, rot, cyan, r * 0.026f, 0.55f)
            hexRing(scratch, c, r * 1.564f, rot, Color.White, r * 0.013f, 0.9f)
            hexRing(scratch, c, r * 1.787f, -rot + 30f, cyan, r * 0.014f, 0.5f)
            hexRing(scratch, c, r * 1.987f, rot * 0.6f + 15f, magenta, r * 0.011f, 0.30f)
            // Simpul sudut heksagon menyala bergiliran
            for (i in 0 until 6) {
                val pos = pt(c, r * 1.564f, rot + i * 60f)
                val glow = 0.4f + 0.6f * pulse(p, 3, i / 6f)
                drawCircle(if (i % 2 == 0) cyan else magenta, r * 0.095f, pos, alpha = glow * 0.4f)
                drawCircle(Color.White, r * 0.042f, pos, alpha = glow)
            }
            // Irisan glitch acak di ring
            if (hash01(q, 633) > 0.5f) {
                val gDeg = hash01(q, 634) * 360f
                arcSeg(c, r * 1.329f, gDeg, 30f, magenta, r * 0.034f, alpha = 0.85f)
                arcSeg(c, r * 1.446f, gDeg + 5f, 20f, cyan, r * 0.024f, alpha = 0.85f)
            }
            tickRing(c, r, 1.846f, p, count = 18, color = magenta, len = r * 0.085f, width = r * 0.016f, dir = -1, alpha = 0.6f)
        }

        "ombak_laut" -> {
            // Gelombang mengelilingi SELURUH ring (beda dari Gelombang Laut gratis
            // yang hanya busur bawah): tiga ring sinus berputar berlawanan.
            val waveCols = arrayOf(Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFFBAE6FD))
            for (layer in 0 until 3) {
                scratch.reset()
                val dirSign = if (layer % 2 == 0) 1f else -1f
                for (s in 0..72) {
                    val deg = s * 5f
                    val rad = r * (1.235f + layer * 0.24f) +
                        r * 0.095f * sin((deg * PI / 180.0 * 6 + dirSign * twoPi * 2 * p + layer * 1.235f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                scratch.close()
                drawPath(
                    scratch, waveCols[layer], alpha = 0.72f + layer * 0.10f,
                    style = Stroke(r * (0.060f - layer * 0.010f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            metallicRing(scratch, c, r, p, Color(0xFF075985), Color(0xFF38BDF8), Color(0xFFE0F2FE), width = 0.034f, shineCycles = 1)
            // Buih di puncak gelombang + gelembung naik di kedua sisi
            for (i in 0 until 10) {
                val deg = i * 36f + 30f * sin(twoPi * p + i)
                val pos = pt(c, r * 1.85f, deg)
                drawCircle(Color.White, r * 0.038f, pos, alpha = 0.35f + 0.55f * pulse(p, 2, i * 0.19f))
            }
            for (i in 0 until 8) {
                val life = fract(2f * p + hash01(i, 641))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.517f + 0.13f * sin(twoPi * (life * 2 + hash01(i, 642)))),
                    c.y + r * 1.48f - life * r * 2.96f,
                )
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                ringStroke(pos, r * (0.058f + hash01(i, 643) * 0.052f), Color(0xFFBAE6FD), r * 0.022f, alpha = alpha * 0.95f)
                drawCircle(Color.White, r * 0.013f, Offset(pos.x - r * 0.017f, pos.y - r * 0.017f), alpha = alpha)
            }
            gemDiamond(scratch, c, r, -90f, r * 0.10f, Color(0xFFBAE6FD))
        }

        "hellfire" -> {
            // Api neraka berlapis mengelilingi seluruh ring, ultra ramai.
            ringStroke(c, r * 1.282f, Color(0xFFDC2626), r * 0.17f, alpha = 0.16f + 0.08f * pulse(p, 3))
            flameArc(
                scratch, c, r, p, fromDeg = -180f, toDeg = 160f, count = 18,
                outer = Color(0xFF7F1D1D), mid = Color(0xFFDC2626), inner = Color(0xFFFBBF24), maxLen = 0.44f,
            )
            metallicRing(scratch, c, r, p, Color(0xFF450A0A), Color(0xFFEF4444), Color(0xFFFDE68A), width = 0.038f, double = true, shineCycles = 3)
            // Bola api berorbit dengan ekor lidah api
            for (k in 0 until 3) {
                val deg = 360f * p * 1.5f + k * 120f
                val pos = pt(c, r * 1.705f, deg)
                flame(
                    scratch, pos, deg + 128f, r * 0.50f, r * 0.20f,
                    Color(0xFFF97316), Color(0xFFFDE68A), 0.92f,
                )
                drawCircle(Color(0xFFEF4444), r * 0.145f, pos, alpha = 0.45f)
                drawCircle(Color(0xFFF97316), r * 0.098f, pos)
                drawCircle(Color(0xFFFDE68A), r * 0.058f, Offset(pos.x - r * 0.024f, pos.y - r * 0.024f))
            }
            // Tanduk iblis kecil di puncak
            for (side in intArrayOf(-1, 1)) {
                val base = pt(c, r * 1.188f, -90f + side * 34f)
                crystalShard(
                    scratch, base, -90f + side * 52f, r * 0.60f, r * 0.18f,
                    Color(0xFF57534E), Color(0xFF292524), Color(0xFFDC2626), 0.97f,
                )
            }
            embers(c, r, p, count = 14, salt = 651, color = Color(0xFFFB923C), cycles = 2)
        }

        "prisma" -> {
            // Cincin pelangi berputar + pecahan prisma segitiga berorbit
            rotate(360f * p, c) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFACC15),
                            Color(0xFF4ADE80), Color(0xFF22D3EE), Color(0xFF818CF8),
                            Color(0xFFF472B6), Color(0xFFEF4444),
                        ),
                        center = c,
                    ),
                    radius = r * RING_R, center = c, style = Stroke(r * 0.062f),
                )
            }
            ringStroke(c, r * 1.066f, Color.White, r * 0.011f, alpha = 0.7f)
            ringStroke(c, r * 1.305f, Color.White, r * 0.14f, alpha = 0.08f + 0.05f * pulse(p, 2))
            arcSeg(c, r * RING_R, -90f + 360f * 2 * p - 20f, 40f, Color.White, r * 0.034f, alpha = 0.8f)
            val prismCols = arrayOf(
                Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF4ADE80),
                Color(0xFF22D3EE), Color(0xFF818CF8), Color(0xFFF472B6),
            )
            for (i in 0 until 6) {
                val deg = -360f * p + i * 60f + 15f
                val pos = pt(c, r * 1.72f, deg)
                val s = r * (0.19f + 0.032f * pulse(p, 3, i / 6f))
                rotate(deg + 90f + 40f * sin(twoPi * p + i), pos) {
                    scratch.reset()
                    scratch.moveTo(pos.x, pos.y - s)
                    scratch.lineTo(pos.x + s * 0.85f, pos.y + s * 0.65f)
                    scratch.lineTo(pos.x - s * 0.85f, pos.y + s * 0.65f)
                    scratch.close()
                    drawPath(scratch, prismCols[i], alpha = 0.88f)
                    scratch.reset()
                    scratch.moveTo(pos.x, pos.y - s)
                    scratch.lineTo(pos.x, pos.y + s * 0.65f)
                    scratch.lineTo(pos.x - s * 0.85f, pos.y + s * 0.65f)
                    scratch.close()
                    drawPath(scratch, Color.White, alpha = 0.45f)
                }
                sparkle(scratch, pos, r * 0.13f, prismCols[i], 0.5f + 0.5f * pulse(p, 3, i / 6f), rotDeg = deg)
            }
            val prismDash = r * 0.10f
            val prismGap = r * 0.08f
            dashedRing(c, r * 1.940f, Color.White, r * 0.012f, prismDash, prismGap, p * (prismDash + prismGap) * 3, alpha = 0.30f)
            starField(scratch, c, r, p, count = 6, salt = 661, color = Color.White)
        }

        "aura_anime" -> {
            // Aura PUTIH bergerigi seperti referensi (bukan kuning).
            val aura = Color(0xFFF8FAFC)
            val auraDeep = Color(0xFFBAE6FD)
            // Aura power-up bergerigi: poligon bintang berdenyut dua lapis
            for (layer in 0 until 2) {
                scratch.reset()
                val spikes = 22
                for (i in 0 until spikes * 2) {
                    val deg = i * (180f / spikes) + (if (layer == 0) 6f * sin(twoPi * 2 * p) else -6f * sin(twoPi * 2 * p))
                    val outer = i % 2 == 0
                    val rad = r * if (outer) {
                        (1.70f - layer * 0.14f) * (0.94f + 0.10f * pulse(p, 3, (i / 2) / spikes.toFloat()))
                    } else {
                        1.24f - layer * 0.06f
                    }
                    val pos = pt(c, rad, deg)
                    if (i == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                scratch.close()
                // Lubang tengah even-odd: aura hanya annulus bergerigi di luar
                // foto, wajah pengguna tidak tertutup isian kuning tembus pandang.
                scratch.addOval(Rect(center = c, radius = r * 1.094f))
                scratch.fillType = PathFillType.EvenOdd
                drawPath(
                    scratch,
                    if (layer == 0) auraDeep else aura,
                    alpha = if (layer == 0) 0.55f else 0.80f,
                )
                scratch.fillType = PathFillType.NonZero
            }
            metallicRing(scratch, c, r, p, Color(0xFF64748B), Color(0xFFE2E8F0), Color.White, width = 0.036f, shineCycles = 3)
            // Garis kecepatan radial meluncur keluar
            for (i in 0 until 12) {
                val life = fract(3f * p + hash01(i, 671))
                val deg = hash01(i, 672) * 360f
                val r0 = r * (1.329f + life * 0.55f)
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                drawLine(
                    Color.White, pt(c, r0, deg), pt(c, r0 + r * 0.36f, deg),
                    r * 0.016f, StrokeCap.Round, alpha = alpha * 0.85f,
                )
            }
            // Kilat listrik kecil ala anime
            val q = floor(p * 14f).toInt()
            for (k in 0 until 2) {
                val aDeg = hash01(q * 3 + k, 673) * 360f
                jaggedBolt(
                    scratch, pt(c, r * 1.60f, aDeg), pt(c, r * 1.28f, aDeg + 30f),
                    seed = q * 11 + k, jitter = r * 0.13f,
                    color = Color.White, width = r * 0.016f, alpha = 0.95f, branch = false,
                )
            }
            embers(c, r, p, count = 8, salt = 674, color = aura, cycles = 2)
        }

        "katana" -> {
            // Dua katana bersilang DI BELAKANG ring, ujung & gagang menjorok keluar
            for (side in intArrayOf(-1, 1)) {
                val tilt = side * 44f + side * 2.5f * sin(twoPi * p)
                rotate(tilt, c) {
                    val bladeTop = Offset(c.x + side * r * 0.10f, c.y - r * 1.72f)
                    val bladeBase = Offset(c.x + side * r * 0.10f, c.y + r * 0.72f)
                    // Bilah melengkung ramping
                    scratch.reset()
                    scratch.moveTo(bladeTop.x, bladeTop.y)
                    scratch.quadraticTo(
                        bladeBase.x + side * r * 0.10f, (bladeTop.y + bladeBase.y) / 2,
                        bladeBase.x + side * r * 0.055f, bladeBase.y,
                    )
                    scratch.lineTo(bladeBase.x - side * r * 0.070f, bladeBase.y)
                    scratch.quadraticTo(
                        bladeBase.x + side * r * 0.015f, (bladeTop.y + bladeBase.y) / 2,
                        bladeTop.x - side * r * 0.085f, bladeTop.y + r * 0.28f,
                    )
                    scratch.close()
                    drawPath(
                        scratch,
                        Brush.horizontalGradient(
                            listOf(Color(0xFF94A3B8), Color(0xFFF1F5F9), Color(0xFFCBD5E1)),
                            startX = bladeBase.x - r * 0.06f, endX = bladeBase.x + r * 0.12f,
                        ),
                    )
                    drawPath(scratch, Color(0xFF475569), alpha = 0.6f, style = Stroke(r * 0.010f, join = StrokeJoin.Round))
                    // Garis hamon + kilau berjalan di bilah
                    val shineY = bladeTop.y + (bladeBase.y - bladeTop.y) * fract(2f * p + if (side > 0) 0.5f else 0f)
                    drawLine(
                        Color.White,
                        Offset(bladeBase.x - side * r * 0.02f, shineY),
                        Offset(bladeBase.x + side * r * 0.06f, shineY - r * 0.10f),
                        r * 0.020f, StrokeCap.Round, alpha = 0.9f,
                    )
                    // Tsuba (pelindung) emas + gagang lilitan gelap + pommel
                    drawOval(
                        Color(0xFFD4AF37),
                        topLeft = Offset(bladeBase.x - r * 0.175f, bladeBase.y - r * 0.052f),
                        size = Size(r * 0.35f, r * 0.104f),
                    )
                    val gripTop = bladeBase.y + r * 0.03f
                    val gripBottom = c.y + r * 1.48f
                    drawRoundRect(
                        Color(0xFF1F2937),
                        topLeft = Offset(bladeBase.x - r * 0.064f, gripTop),
                        size = Size(r * 0.128f, gripBottom - gripTop),
                        cornerRadius = CornerRadius(r * 0.03f, r * 0.03f),
                    )
                    for (w in 0 until 5) {
                        val wy = gripTop + (gripBottom - gripTop) * (w + 0.5f) / 5f
                        drawLine(
                            Color(0xFFDC2626),
                            Offset(bladeBase.x - r * 0.064f, wy - r * 0.042f),
                            Offset(bladeBase.x + r * 0.064f, wy + r * 0.042f),
                            r * 0.016f, StrokeCap.Round,
                        )
                    }
                    drawCircle(Color(0xFFD4AF37), r * 0.072f, Offset(bladeBase.x, gripBottom + r * 0.03f))
                }
            }
            metallicRing(scratch, c, r, p, Color(0xFF334155), Color(0xFFCBD5E1), Color.White, width = 0.036f, double = true, shineCycles = 1)
            // Sabetan kilat melengkung menyapu ring
            val slash = -140f + 280f * fract(2f * p)
            val slashAlpha = sin((PI * fract(2f * p)).toFloat()).coerceIn(0f, 1f)
            arcSeg(c, r * 1.517f, slash - 34f, 68f, Color.White, r * 0.020f, alpha = slashAlpha * 0.9f)
            arcSeg(c, r * 1.517f, slash - 20f, 40f, Color(0xFFBAE6FD), r * 0.042f, alpha = slashAlpha * 0.4f)
            sparkle(scratch, pt(c, r * 1.517f, slash + 34f), r * 0.15f, Color.White, slashAlpha, rotDeg = slash)
            arcSeg(c, r * 1.752f, slash - 46f, 92f, Color(0xFFBAE6FD), r * 0.016f, alpha = slashAlpha * 0.45f)
            // Kelopak sakura beterbangan tipis
            for (i in 0 until 5) {
                val life = fract(p + hash01(i, 681))
                val deg = hash01(i, 682) * 360f + life * 80f
                val pos = pt(c, r * 1.611f, deg)
                feather(
                    scratch, pos, deg + 90f + life * 200f,
                    len = r * 0.21f, width = r * 0.13f,
                    color = Color(0xFFFBCFE8), alpha = sin((PI * life).toFloat()) * 0.9f,
                    veinColor = Color(0xFFEC4899),
                )
            }
        }

        "hologram" -> {
            val cyan = Color(0xFF67E8F9)
            metallicRing(scratch, c, r, p, Color(0xFF164E63), Color(0xFF22D3EE), Color.White, width = 0.030f, shineCycles = 2)
            // HUD: busur segmen berputar berlawanan arah di dua radius
            for (i in 0 until 4) {
                arcSeg(c, r * 1.446f, 360f * p + i * 90f, 58f, cyan, r * 0.026f, alpha = 0.85f)
                arcSeg(c, r * 1.446f, 360f * p + i * 90f + 62f, 16f, Color(0xFFF472B6), r * 0.026f, alpha = 0.7f)
            }
            for (i in 0 until 3) {
                arcSeg(c, r * 1.705f, -360f * p * 0.75f + i * 120f, 74f, cyan, r * 0.016f, alpha = 0.6f)
            }
            tickRing(c, r, 1.576f, p, count = 36, color = cyan, len = r * 0.085f, width = r * 0.015f, dir = -1, alpha = 0.65f)
            // Garis pindai menyapu + kurung sudut HUD
            val scanDeg = 360f * fract(2f * p) - 90f
            drawLine(
                cyan, pt(c, r * 1.118f, scanDeg), pt(c, r * 1.846f, scanDeg),
                r * 0.018f, StrokeCap.Round, alpha = 0.9f,
            )
            arcSeg(c, r * 1.846f, scanDeg - 26f, 26f, cyan, r * 0.030f, alpha = 0.35f)
            for (i in 0 until 4) {
                val deg = 45f + i * 90f + 14f * sin(twoPi * p)
                val corner = pt(c, r * 1.98f, deg)
                val arm = r * 0.28f
                val inward = deg + 180f
                drawLine(cyan, corner, pt(corner, arm, inward + 38f), r * 0.020f, StrokeCap.Round, alpha = 0.9f)
                drawLine(cyan, corner, pt(corner, arm, inward - 38f), r * 0.020f, StrokeCap.Round, alpha = 0.9f)
            }
            // Simpul data berdenyut di busur HUD
            for (i in 0 until 4) {
                val pos = pt(c, r * 1.446f, 360f * p + i * 90f + 58f)
                drawCircle(Color.White, r * 0.048f, pos, alpha = 0.6f + 0.4f * pulse(p, 4, i / 4f))
            }
        }

        "lubang_hitam" -> {
            // Ring foton terang + bayangan gelap di tepi foto
            ringStroke(c, r * 1.235f, Color(0xFFFB923C), r * 0.15f, alpha = 0.14f + 0.07f * pulse(p, 2))
            ringStroke(c, r * RING_R, Color(0xFF0C0A09), r * 0.085f)
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(Color(0xFF7C2D12), Color(0xFFF97316), Color(0xFFFDE68A), Color(0xFFF97316), Color(0xFF7C2D12)),
                    center = c,
                ),
                radius = r * RING_R, center = c, style = Stroke(r * 0.052f),
            )
            arcSeg(c, r * RING_R, -90f + 360f * 2 * p - 24f, 48f, Color.White, r * 0.026f, alpha = 0.9f)
            ringStroke(c, r * 1.059f, Color(0xFFFDE68A), r * 0.013f, alpha = 0.9f)
            // Cakram akresi miring: elips bergradien, garis aliran berputar
            rotate(-16f, c) {
                drawOval(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFF7C2D12), Color(0xFFF97316), Color(0xFFFDE68A), Color(0xFFF97316), Color(0xFF7C2D12)),
                    ),
                    topLeft = Offset(c.x - r * 2.034f, c.y - r * 0.43f),
                    size = Size(r * 4.068f, r * 0.86f),
                    alpha = 0.30f, style = Stroke(r * 0.13f),
                )
                drawOval(
                    Color(0xFFFDBA74),
                    topLeft = Offset(c.x - r * 1.940f, c.y - r * 0.39f),
                    size = Size(r * 3.880f, r * 0.78f),
                    alpha = 0.75f, style = Stroke(r * 0.030f),
                )
                for (i in 0 until 8) {
                    val t = fract(p * 2f + i / 8f)
                    val ang = t * 360f
                    val pos = Offset(
                        c.x + cos((ang * PI / 180.0).toFloat()) * r * 1.940f,
                        c.y + sin((ang * PI / 180.0).toFloat()) * r * 0.39f,
                    )
                    val front = sin((ang * PI / 180.0).toFloat()) > 0f
                    drawCircle(
                        Color.White, r * 0.042f, pos,
                        alpha = if (front) 0.95f else 0.35f,
                    )
                }
            }
            // Partikel terhisap spiral ke dalam
            for (i in 0 until 12) {
                val life = fract(p + hash01(i, 691))
                val deg = hash01(i, 692) * 360f + life * 160f
                val pos = pt(c, r * (1.987f - life * 0.80f), deg)
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                drawCircle(
                    lerp(Color(0xFFFDE68A), Color(0xFFF97316), life),
                    r * (0.048f - life * 0.022f), pos, alpha = alpha * 0.95f,
                )
            }
            starField(scratch, c, r, p, count = 6, salt = 693, color = Color(0xFFFDE68A))
        }

        "clockwork" -> {
            val brass = Color(0xFFD97706)
            val brassLight = Color(0xFFFBBF24)
            val dark = Color(0xFF451A03)
            metallicRing(scratch, c, r, p, dark, brass, brassLight, width = 0.038f, double = true, shineCycles = 0)
            // Tanda jam mengelilingi ring
            for (i in 0 until 12) {
                val deg = i * 30f - 90f
                val long = i % 3 == 0
                drawLine(
                    brassLight,
                    pt(c, r * 1.376f, deg),
                    pt(c, r * (if (long) 1.26f else 1.21f), deg),
                    r * (if (long) 0.024f else 0.014f), StrokeCap.Round,
                    alpha = if (long) 0.95f else 0.6f,
                )
            }
            // Roda gigi besar di kanan atas, kecil kiri bawah & kanan bawah
            gear(pt(c, r * 1.564f, -52f), r * 0.33f, teeth = 9, rotDeg = 360f * p, color = brass, dark = dark)
            gear(pt(c, r * 1.517f, 128f), r * 0.25f, teeth = 8, rotDeg = -360f * p * 1.4f, color = brassLight, dark = dark)
            gear(pt(c, r * 1.470f, 38f), r * 0.20f, teeth = 7, rotDeg = 360f * p * 1.8f, color = brass, dark = dark)
            // Jarum jam mungil di puncak ring berputar
            val clockC = pt(c, r * 1.635f, -90f)
            drawCircle(dark, r * 0.21f, clockC)
            ringStroke(clockC, r * 0.21f, brassLight, r * 0.034f)
            drawLine(brassLight, clockC, pt(clockC, r * 0.135f, -90f + 360f * p), r * 0.026f, StrokeCap.Round)
            drawLine(Color.White, clockC, pt(clockC, r * 0.17f, -90f + 360f * p * 4f), r * 0.018f, StrokeCap.Round)
            drawCircle(brassLight, r * 0.020f, clockC)
            // Uap naik dari gigi
            for (i in 0 until 6) {
                val life = fract(2f * p + hash01(i, 701))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.376f + 0.11f * sin(twoPi * (life + hash01(i, 702)))),
                    c.y + r * 0.98f - life * r * 2.36f,
                )
                val alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f)
                drawCircle(Color.White, r * (0.06f + life * 0.09f), pos, alpha = alpha * 0.20f)
            }
            gemDiamond(scratch, c, r, 90f, r * 0.098f, brassLight)
        }

        "sulur_hutan" -> {
            val leaf = Color(0xFF22C55E)
            val leafLight = Color(0xFF86EFAC)
            metallicRing(scratch, c, r, p, Color(0xFF14532D), leaf, leafLight, width = 0.034f, shineCycles = 0)
            // Sulur melingkar spiral dua lapis mengelilingi ring
            for (layer in 0 until 2) {
                scratch.reset()
                val dirSign = if (layer == 0) 1f else -1f
                for (s in 0..72) {
                    val deg = s * 5f
                    val rad = r * (1.329f + layer * 0.22f) +
                        r * 0.11f * sin((deg * PI / 180.0 * 3 + dirSign * twoPi * p + layer * 2.0f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                scratch.close()
                drawPath(
                    scratch,
                    if (layer == 0) Color(0xFF166534) else leaf,
                    alpha = 0.9f,
                    style = Stroke(r * (0.052f - layer * 0.012f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            // Daun-daun di sepanjang sulur, bergoyang
            for (i in 0 until 10) {
                val deg = i * 36f + 10f * sin(twoPi * p + i * 1.3f)
                val base = pt(c, r * 1.399f, deg)
                feather(
                    scratch, base, deg + 58f + 8f * sin(twoPi * 2 * p + i),
                    len = r * (0.42f + 0.11f * hash01(i, 711)), width = r * 0.16f,
                    color = lerp(Color(0xFF15803D), leafLight, hash01(i, 712)),
                    alpha = 0.95f, veinColor = Color(0xFF14532D),
                )
            }
            // Bunga kecil + kunang-kunang
            blossom(scratch, pt(c, r * 1.517f, -128f), r * 0.21f, Color(0xFFF9A8D4), 0.95f, rotDeg = 14f * sin(twoPi * p))
            blossom(scratch, pt(c, r * 1.517f, 64f), r * 0.19f, Color(0xFFFDE68A), 0.95f, rotDeg = -12f * sin(twoPi * p + 1f))
            for (i in 0 until 9) {
                val deg = hash01(i, 713) * 360f + 36f * sin(twoPi * p + i * 1.31f)
                val pos = pt(c, r * (1.564f + 0.38f * sin(twoPi * 2 * p + i * 2.17f)), deg)
                val glow = pulse(p, 3, hash01(i, 714))
                drawCircle(Color(0xFFBEF264), r * 0.13f * glow, pos, alpha = 0.22f * glow)
                drawCircle(Color(0xFFF7FEE7), r * 0.038f, pos, alpha = 0.35f + 0.65f * glow)
            }
        }

        "pixel_retro" -> {
            // Bingkai 8-bit: piksel kotak menyusun lingkaran bertangga,
            // warna berputar, sebagian berkedip seperti sprite arcade.
            val cols = arrayOf(
                Color(0xFF4ADE80), Color(0xFF22D3EE), Color(0xFFFACC15),
                Color(0xFFF472B6), Color(0xFF818CF8), Color(0xFFFB923C),
            )
            val steps = 28
            val px = r * 0.22f
            for (i in 0 until steps) {
                val deg = i * (360f / steps)
                val pos = pt(c, r * 1.80f, deg)
                val blink = hash01(i, 721) > 0.82f && fract(p * 4f + hash01(i, 722)) > 0.5f
                val col = cols[(i + floor(p * 6f).toInt()) % cols.size]
                // Piksel disnap ke grid kasar agar terasa 8-bit
                val snap = r * 0.11f
                val sx = floor(pos.x / snap) * snap
                val sy = floor(pos.y / snap) * snap
                drawRect(
                    if (blink) Color.White else col,
                    topLeft = Offset(sx - px / 2, sy - px / 2),
                    size = Size(px, px),
                    alpha = if (blink) 0.95f else 0.92f,
                )
                drawRect(
                    Color.White,
                    topLeft = Offset(sx - px / 2, sy - px / 2),
                    size = Size(px * 0.42f, px * 0.42f),
                    alpha = 0.35f,
                )
            }
            // Ring dalam piksel kecil + piksel lepas di sudut-sudut
            for (i in 0 until steps) {
                val deg = i * (360f / steps) + 360f / steps / 2f
                val pos = pt(c, r * 1.42f, deg)
                val s = r * 0.10f
                drawRect(
                    cols[(i + 3 + floor(p * 6f).toInt()) % cols.size],
                    topLeft = Offset(pos.x - s / 2, pos.y - s / 2),
                    size = Size(s, s), alpha = 0.85f,
                )
            }
            for (i in 0 until 8) {
                val life = fract(2f * p + hash01(i, 723))
                val deg = hash01(i, 724) * 360f
                val pos = pt(c, r * (1.80f + life * 0.28f), deg)
                val s = r * 0.11f
                drawRect(
                    cols[i % cols.size],
                    topLeft = Offset(pos.x - s / 2, pos.y - s / 2),
                    size = Size(s, s),
                    alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f) * 0.95f,
                )
            }
            // Hati piksel mungil di puncak
            val heart = pt(c, r * 1.86f, -90f + 6f * sin(twoPi * 2 * p))
            val hs = r * 0.098f
            val heartRows = arrayOf("XX.XX", "XXXXX", "XXXXX", ".XXX.", "..X..")
            for (row in heartRows.indices) {
                for (colI in 0 until 5) {
                    if (heartRows[row][colI] == 'X') {
                        drawRect(
                            Color(0xFFEF4444),
                            topLeft = Offset(heart.x + (colI - 2.5f) * hs, heart.y + (row - 2.5f) * hs),
                            size = Size(hs * 0.92f, hs * 0.92f),
                        )
                    }
                }
            }
        }

        // ---- Tambahan gratis sedikit mewah ----
        "mutiara_senja" -> {
            // Langit senja: busur gradasi jingga-merah muda di atas, mutiara
            // mengelilingi ring berpendar BERGILIRAN searah jarum jam.
            val sunset = arrayOf(Color(0xFFFB923C), Color(0xFFF472B6), Color(0xFFA78BFA))
            for (layer in 0 until 3) {
                arcSeg(
                    c, r * (1.55f + layer * 0.22f), -172f + 6f * sin(twoPi * p + layer),
                    164f, sunset[layer], r * 0.085f, alpha = 0.42f - layer * 0.09f,
                )
            }
            metallicRing(scratch, c, r, p, Color(0xFF9D174D), Color(0xFFF9A8D4), Color.White, width = 0.034f, shineCycles = 1)
            for (i in 0 until 16) {
                val deg = i * 22.5f
                val glow = pulse(p, 1, -i / 16f)
                val pos = pt(c, r * 1.34f, deg)
                drawCircle(Color(0xFFFBCFE8), r * (0.055f + 0.045f * glow), pos, alpha = 0.35f + 0.55f * glow)
                drawCircle(Color.White, r * 0.030f, Offset(pos.x - r * 0.018f, pos.y - r * 0.018f), alpha = 0.85f)
            }
            gemDiamond(scratch, c, r, 90f, r * 0.11f, Color(0xFFFDE68A))
            embers(c, r, p, count = 6, salt = 801, color = Color(0xFFFBCFE8), cycles = 1)
        }

        "daun_emas" -> {
            // Daun emas berputar terbawa angin: posisi mengelilingi foto,
            // tiap daun berputar pada porosnya sendiri, radius naik-turun.
            metallicRing(scratch, c, r, p, Color(0xFF713F12), Color(0xFFF59E0B), Color(0xFFFDE68A), width = 0.034f, shineCycles = 0)
            arcSeg(c, r * 1.52f, 360f * p, 210f, Color(0xFFD97706), r * 0.022f, alpha = 0.45f)
            arcSeg(c, r * 1.78f, -360f * p + 140f, 150f, Color(0xFFFBBF24), r * 0.016f, alpha = 0.35f)
            for (i in 0 until 9) {
                val life = fract(p + i / 9f)
                val deg = life * 360f + hash01(i, 811) * 30f
                val rad = r * (1.42f + 0.42f * sin(twoPi * (2f * life + hash01(i, 812))))
                val pos = pt(c, rad, deg)
                feather(
                    scratch, pos, deg + 90f + 160f * life,
                    len = r * (0.30f + hash01(i, 813) * 0.14f), width = r * 0.15f,
                    color = lerp(Color(0xFFD97706), Color(0xFFFDE68A), hash01(i, 814)),
                    alpha = 0.55f + 0.40f * sin((PI * life).toFloat()),
                    veinColor = Color(0xFF92400E),
                )
            }
            sparkle(scratch, pt(c, r * 1.62f, -60f + 40f * sin(twoPi * p)), r * 0.13f, Color(0xFFFDE68A), 0.9f, rotDeg = 90f * p)
        }

        "kristal_ungu" -> {
            // Ametis: gugusan kristal ungu di bawah & atas berdenyut cahaya
            // dari dalam bergantian, serpihan kecil melayang naik perlahan.
            metallicRing(scratch, c, r, p, Color(0xFF581C87), Color(0xFFC084FC), Color(0xFFF3E8FF), width = 0.034f, shineCycles = 0)
            val cluster = arrayOf(
                Triple(58f, 0.52f, 0.20f), Triple(90f, 0.68f, 0.24f), Triple(122f, 0.52f, 0.20f),
                Triple(-58f, 0.40f, 0.17f), Triple(-90f, 0.52f, 0.20f), Triple(-122f, 0.40f, 0.17f),
                Triple(178f, 0.34f, 0.15f), Triple(2f, 0.34f, 0.15f),
            )
            for ((index, shardDef) in cluster.withIndex()) {
                val (deg, len, width) = shardDef
                val breathe = 1f + 0.10f * pulse(p, 2, index * 0.19f)
                crystalShard(
                    scratch, pt(c, r * 1.06f, deg), deg, r * len * breathe, r * width,
                    Color(0xFFF3E8FF), Color(0xFFC084FC), Color(0xFF7E22CE), 0.97f,
                )
                val tip = pt(c, r * (1.06f + len * breathe), deg)
                sparkle(scratch, tip, r * 0.10f, Color.White, 0.35f + 0.60f * pulse(p, 3, index * 0.23f), rotDeg = 45f * p + index * 30f)
            }
            for (i in 0 until 7) {
                val life = fract(p + hash01(i, 821))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.45f + hash01(i, 822) * 0.45f),
                    c.y + r * 1.55f - life * r * 3.10f,
                )
                crystalShard(
                    scratch, pos, -90f + 40f * sin(twoPi * (life + hash01(i, 823))),
                    r * 0.20f, r * 0.09f,
                    Color(0xFFF3E8FF), Color(0xFFC084FC), Color(0xFF7E22CE),
                    sin((PI * life).toFloat()).coerceIn(0f, 1f) * 0.85f,
                )
            }
        }

        "pita_bintang" -> {
            // Pita cahaya bergelombang mengelilingi foto + komet kecil
            // mengejar ekornya sendiri, bintang berkelip di sepanjang pita.
            metallicRing(scratch, c, r, p, Color(0xFF1E3A8A), Color(0xFF93C5FD), Color.White, width = 0.032f, shineCycles = 1)
            for (layer in 0 until 2) {
                scratch.reset()
                for (s in 0..47) {
                    val deg = s * 7.5f
                    val rad = r * (1.58f + layer * 0.20f) +
                        r * 0.13f * sin((deg * PI / 180.0 * 3 + twoPi * (if (layer == 0) 2f else -1f) * p + layer * 2.1f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                drawPath(
                    scratch, if (layer == 0) Color(0xFF60A5FA) else Color(0xFFF9A8D4),
                    alpha = 0.55f - layer * 0.15f,
                    style = Stroke(r * (0.055f - layer * 0.015f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            val cometDeg = 360f * 2f * p - 90f
            arcSeg(c, r * 1.86f, cometDeg - 68f, 62f, Color(0xFFBFDBFE), r * 0.045f, alpha = 0.55f)
            arcSeg(c, r * 1.86f, cometDeg - 34f, 30f, Color.White, r * 0.035f, alpha = 0.85f)
            val comet = pt(c, r * 1.86f, cometDeg)
            drawCircle(Color(0xFF93C5FD), r * 0.13f, comet, alpha = 0.40f)
            sparkle(scratch, comet, r * 0.17f, Color.White, 0.95f, rotDeg = cometDeg)
            starField(scratch, c, r, p, count = 7, salt = 831, color = Color(0xFFBFDBFE))
        }

        // ---- Tambahan level ----
        "karang_merah" -> {
            // Karang bercabang bergoyang arus di dasar, gelembung naik,
            // ikan kecil berenang melengkung mengelilingi sisi foto.
            metallicRing(scratch, c, r, p, Color(0xFF881337), Color(0xFFFB7185), Color(0xFFFFE4E6), width = 0.034f, shineCycles = 0)
            for (i in 0 until 7) {
                val deg = 38f + i * 17f
                val sway = 5f * sin(twoPi * 2f * p + i * 0.8f)
                val base = pt(c, r * 1.10f, deg)
                val tip = pt(c, r * (1.55f + 0.16f * sin((PI * i / 6f).toFloat())), deg + sway)
                drawLine(Color(0xFFF43F5E), base, tip, r * 0.075f, StrokeCap.Round, alpha = 0.95f)
                val mid = Offset((base.x + tip.x) / 2f, (base.y + tip.y) / 2f)
                drawLine(Color(0xFFFB7185), mid, pt(mid, r * 0.30f, deg - 38f + sway), r * 0.050f, StrokeCap.Round, alpha = 0.90f)
                drawLine(Color(0xFFFDA4AF), mid, pt(mid, r * 0.26f, deg + 40f + sway), r * 0.045f, StrokeCap.Round, alpha = 0.90f)
                drawCircle(Color(0xFFFFE4E6), r * 0.045f, tip, alpha = 0.95f)
            }
            for (i in 0 until 6) {
                val life = fract(2f * p + hash01(i, 841))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.38f + hash01(i, 842) * 0.35f) + sin(twoPi * (2f * life + i)) * r * 0.05f,
                    c.y + r * 1.45f - life * r * 2.90f,
                )
                ringStroke(pos, r * (0.045f + hash01(i, 843) * 0.04f), Color(0xFFBAE6FD), r * 0.018f, alpha = sin((PI * life).toFloat()) * 0.9f)
            }
            for (i in 0 until 3) {
                val life = fract(p + i / 3f)
                val deg = -160f + life * 320f
                val pos = pt(c, r * 1.78f, deg)
                val flip = if (deg > 90f || deg < -90f) -1f else 1f
                scratch.reset()
                scratch.moveTo(pos.x + flip * r * 0.16f, pos.y)
                scratch.quadraticTo(pos.x, pos.y - r * 0.10f, pos.x - flip * r * 0.10f, pos.y)
                scratch.quadraticTo(pos.x, pos.y + r * 0.10f, pos.x + flip * r * 0.16f, pos.y)
                scratch.close()
                drawPath(scratch, Color(0xFFFBBF24), alpha = 0.92f)
                scratch.reset()
                scratch.moveTo(pos.x - flip * r * 0.10f, pos.y)
                scratch.lineTo(pos.x - flip * r * 0.22f, pos.y - r * 0.09f)
                scratch.lineTo(pos.x - flip * r * 0.22f, pos.y + r * 0.09f)
                scratch.close()
                drawPath(scratch, Color(0xFFF59E0B), alpha = 0.92f)
                drawCircle(Color(0xFF1E293B), r * 0.020f, Offset(pos.x + flip * r * 0.08f, pos.y - r * 0.02f))
            }
        }

        "aurora_kutub" -> {
            // Tirai aurora tiga warna bergelombang di busur atas dengan
            // lipatan cahaya berjalan, salju turun, bintang kutub berkelip.
            val auroraCols = arrayOf(Color(0xFF34D399), Color(0xFF2DD4BF), Color(0xFF818CF8))
            for (layer in 0 until 3) {
                scratch.reset()
                for (s in 0..40) {
                    val deg = -175f + s * 4.25f
                    val rad = r * (1.42f + layer * 0.24f) +
                        r * 0.16f * sin((deg * PI / 180.0 * 4 + twoPi * 2f * p + layer * 1.9f).toFloat())
                    val pos = pt(c, rad, deg)
                    if (s == 0) scratch.moveTo(pos.x, pos.y) else scratch.lineTo(pos.x, pos.y)
                }
                drawPath(
                    scratch, auroraCols[layer], alpha = 0.50f - layer * 0.10f,
                    style = Stroke(r * (0.16f - layer * 0.03f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            metallicRing(scratch, c, r, p, Color(0xFF064E3B), Color(0xFF6EE7B7), Color.White, width = 0.034f, shineCycles = 0)
            for (i in 0 until 12) {
                val life = fract(p + hash01(i, 851))
                val side = if (hash01(i, 852) > 0.5f) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.25f + hash01(i, 853) * 0.85f) + sin(twoPi * (2f * life + i)) * r * 0.05f,
                    c.y - r * 2.15f + life * r * 4.30f,
                )
                drawCircle(Color.White, r * (0.022f + hash01(i, 854) * 0.026f), pos, alpha = sin((PI * life).toFloat()) * 0.9f)
            }
            crystalShard(scratch, pt(c, r * 1.08f, 90f), 90f, r * 0.42f, r * 0.16f, Color.White, Color(0xFFA7F3D0), Color(0xFF059669), 0.95f)
            starField(scratch, c, r, p, count = 6, salt = 855, color = Color(0xFFD1FAE5), degFrom = -175f, degSpan = 170f)
        }

        "raja_langit" -> {
            // Pendamping level maksimum: sayap emas raja mengepak tegas,
            // mahkota di puncak, permata berorbit CEPAT, ring heksagon.
            val gold = Color(0xFFF59E0B)
            val goldLight = Color(0xFFFDE68A)
            val flap = 5f * sin(twoPi * 2f * p)
            wingLayered(scratch, c, r, -1, Color(0xFF92400E), gold, goldLight, flapDeg = flap, scale = 1.10f, veinColor = Color(0xFF78350F))
            wingLayered(scratch, c, r, 1, Color(0xFF92400E), gold, goldLight, flapDeg = flap, scale = 1.10f, veinColor = Color(0xFF78350F))
            metallicRing(scratch, c, r, p, Color(0xFF713F12), gold, goldLight, width = 0.040f, double = true, shineCycles = 2)
            hexRing(scratch, c, r * 1.58f, -360f * p + 30f, goldLight, r * 0.024f, 0.75f)
            crownTop(scratch, c, r, p, gold, goldLight)
            for (i in 0 until 5) {
                val deg = 360f * 2f * p + i * 72f
                gemDiamond(scratch, c, r, deg, r * 0.085f, if (i % 2 == 0) Color(0xFFDC2626) else Color(0xFF2563EB))
            }
            haloGold(c, r, p, gold, goldLight)
            starField(scratch, c, r, p, count = 7, salt = 861, color = goldLight)
        }

        // ---- Tambahan streak ----
        "api_biru" -> {
            // Lidah api BIRU menjilat seluruh ring dengan flicker cepat
            // tak beraturan, inti putih-biru, bara biru naik berputar.
            metallicRing(scratch, c, r, p, Color(0xFF0C4A6E), Color(0xFF38BDF8), Color.White, width = 0.036f, shineCycles = 0)
            flameArc(
                scratch, c, r, p, fromDeg = -180f, toDeg = 180f, count = 18,
                outer = Color(0xFF0369A1), mid = Color(0xFF38BDF8), inner = Color(0xFFE0F2FE), maxLen = 0.30f,
            )
            ringStroke(c, r * 1.22f, Color(0xFF38BDF8), r * 0.10f, alpha = 0.16f + 0.10f * pulse(p, 3))
            embers(c, r, p, count = 10, salt = 871, color = Color(0xFF7DD3FC), cycles = 2)
            bolt(scratch, pt(c, r * 1.72f, -90f), -90f, r * 0.30f, Color(0xFFBAE6FD), 0.55f + 0.45f * pulse(p, 4))
        }

        "bulan_purnama" -> {
            // Fase bulan mengelilingi foto: delapan bulan kecil berubah
            // fase bergiliran, bulan sabit besar berayun di kanan atas.
            metallicRing(scratch, c, r, p, Color(0xFF334155), Color(0xFFCBD5E1), Color.White, width = 0.034f, shineCycles = 0)
            dashedRing(c, r * 1.62f, Color(0xFF94A3B8), r * 0.014f, r * 0.10f, r * 0.08f, p * r * 0.72f, alpha = 0.45f)
            for (i in 0 until 8) {
                val deg = i * 45f + 14f * sin(twoPi * p)
                val pos = pt(c, r * 1.62f, deg)
                val phaseShift = fract(p + i / 8f)
                drawCircle(Color(0xFF1E293B), r * 0.115f, pos, alpha = 0.95f)
                drawCircle(Color(0xFFF1F5F9), r * 0.115f, Offset(pos.x + (phaseShift - 0.5f) * r * 0.16f, pos.y), alpha = 0.95f)
                ringStroke(pos, r * 0.115f, Color(0xFFE2E8F0), r * 0.014f, alpha = 0.80f)
            }
            val moon = pt(c, r * 1.78f, -46f + 7f * sin(twoPi * p))
            drawArc(
                color = Color(0xFFFDE68A), startAngle = 48f, sweepAngle = 264f, useCenter = false,
                topLeft = Offset(moon.x - r * 0.20f, moon.y - r * 0.20f),
                size = Size(r * 0.40f, r * 0.40f), alpha = 0.98f,
                style = Stroke(r * 0.115f, cap = StrokeCap.Round),
            )
            sparkle(scratch, pt(c, r * 1.85f, -118f), r * 0.15f, Color.White, 0.55f + 0.45f * pulse(p, 3), rotDeg = 60f * p)
            starField(scratch, c, r, p, count = 8, salt = 881, color = Color(0xFFE2E8F0))
        }

        "abad_cahaya" -> {
            // Pendamping streak maksimum: sayap cahaya PUTIH raksasa
            // mengepak sangat perlahan, pilar sinar turun, gelombang
            // cahaya mengembang, bulu cahaya jatuh — lebih agung dari Divine.
            val flap = 3f * sin(twoPi * p)
            wingLayered(scratch, c, r, -1, Color(0xFFD6C48A), Color(0xFFF5E7BC), Color.White, flapDeg = flap, scale = 1.16f, veinColor = Color(0xFFB45309))
            wingLayered(scratch, c, r, 1, Color(0xFFD6C48A), Color(0xFFF5E7BC), Color.White, flapDeg = flap, scale = 1.16f, veinColor = Color(0xFFB45309))
            for (i in -2..2) {
                val top = Offset(c.x + i * r * 0.62f, c.y - r * 2.05f)
                val bottom = pt(c, r * 1.28f, -90f + i * 19f)
                drawLine(
                    Color(0xFFFFF7CC), top, bottom, r * 0.10f, StrokeCap.Round,
                    alpha = 0.13f + 0.11f * pulse(p, 1, i * 0.17f),
                )
            }
            metallicRing(scratch, c, r, p, Color(0xFF92400E), Color(0xFFF6E2A0), Color.White, width = 0.042f, double = true, shineCycles = 1)
            shockwave(c, r, p, cycles = 1, color = Color(0xFFFDE68A), width = 0.022f)
            haloGold(c, r, p, Color(0xFFF59E0B), Color(0xFFFFF7CC))
            runeRing(scratch, c, r, p, Color(0xFFFFF7CC), count = 16)
            for (i in 0 until 4) {
                val life = fract(p + hash01(i, 891))
                val side = if (i % 2 == 0) 1f else -1f
                val pos = Offset(
                    c.x + side * r * (1.55f + 0.14f * sin(twoPi * (2f * life + i))),
                    c.y - r * 1.45f + life * r * 2.90f,
                )
                feather(
                    scratch, pos, 90f + side * (16f + 22f * sin(twoPi * 2f * life)),
                    len = r * 0.36f, width = r * 0.13f,
                    color = Color.White, alpha = sin((PI * life).toFloat()) * 0.60f,
                    veinColor = Color(0xFFF59E0B),
                )
            }
            gemDiamond(scratch, c, r, 90f, r * 0.12f, Color(0xFFFFF7CC))
        }

        // ---- Tambahan khusus developer ----
        "naga_emas_agung" -> {
            // Naga emas MELINGKARI foto: badan bersegmen berenang mengelilingi
            // ring dengan kepala bermanik di depan, sayap naga emas mengepak,
            // koin cahaya berpendar bergiliran.
            val gold = Color(0xFFF59E0B)
            val goldLight = Color(0xFFFDE68A)
            val flap = 4.5f * sin(twoPi * 2f * p)
            dragonWing(scratch, c, r, -1, Color(0xFF92400E), gold, goldLight, flapDeg = flap, alpha = 0.92f)
            dragonWing(scratch, c, r, 1, Color(0xFF92400E), gold, goldLight, flapDeg = flap, alpha = 0.92f)
            metallicRing(scratch, c, r, p, Color(0xFF713F12), gold, goldLight, width = 0.040f, double = true, shineCycles = 1)
            val headDeg = 360f * p - 90f
            for (i in 0 until 16) {
                val deg = headDeg - i * 11f
                val rad = r * (1.62f + 0.10f * sin(twoPi * (2f * p) - i * 0.55f))
                val pos = pt(c, rad, deg)
                val segR = r * (0.105f - i * 0.0045f)
                drawCircle(if (i % 2 == 0) gold else Color(0xFFD97706), segR, pos, alpha = 0.96f)
                drawCircle(goldLight, segR * 0.45f, Offset(pos.x - segR * 0.3f, pos.y - segR * 0.3f), alpha = 0.85f)
                if (i % 3 == 0) {
                    val fin = pt(c, rad + r * 0.17f, deg)
                    drawLine(goldLight, pos, fin, r * 0.030f, StrokeCap.Round, alpha = 0.85f)
                }
            }
            val head = pt(c, r * 1.62f, headDeg)
            drawCircle(gold, r * 0.17f, head)
            drawCircle(goldLight, r * 0.12f, Offset(head.x - r * 0.03f, head.y - r * 0.03f))
            val snout = pt(c, r * 1.62f, headDeg + 13f)
            drawCircle(gold, r * 0.10f, snout)
            drawCircle(Color(0xFFDC2626), r * 0.035f, Offset(head.x, head.y - r * 0.05f))
            for (hornSide in intArrayOf(-1, 1)) {
                val hornBase = Offset(head.x + hornSide * r * 0.09f, head.y - r * 0.12f)
                drawLine(goldLight, hornBase, Offset(hornBase.x + hornSide * r * 0.10f, hornBase.y - r * 0.22f), r * 0.035f, StrokeCap.Round)
            }
            for (i in 0 until 8) {
                val deg = i * 45f + 22f
                val pos = pt(c, r * 1.95f, deg)
                val glow = pulse(p, 2, -i / 8f)
                drawCircle(gold, r * (0.070f + 0.025f * glow), pos, alpha = 0.55f + 0.40f * glow)
                sparkle(scratch, pos, r * 0.09f, goldLight, glow, rotDeg = 90f * p + i * 40f)
            }
            embers(c, r, p, count = 8, salt = 901, color = goldLight, cycles = 2)
        }

        "phoenix_abadi" -> {
            // Phoenix: sayap api berbulu mengepak lebih cepat, ekor api
            // menjilat di dasar, kepala phoenix bangkit di puncak dengan
            // gelombang panas mengembang berkala.
            val flap = 6f * sin(twoPi * 3f * p)
            wingLayered(scratch, c, r, -1, Color(0xFF7C2D12), Color(0xFFEA580C), Color(0xFFFDE68A), flapDeg = flap, scale = 1.13f, veinColor = Color(0xFFFFEDD5))
            wingLayered(scratch, c, r, 1, Color(0xFF7C2D12), Color(0xFFEA580C), Color(0xFFFDE68A), flapDeg = flap, scale = 1.13f, veinColor = Color(0xFFFFEDD5))
            metallicRing(scratch, c, r, p, Color(0xFF431407), Color(0xFFF97316), Color(0xFFFFEDD5), width = 0.040f, double = true, shineCycles = 2)
            flameArc(
                scratch, c, r, p, fromDeg = 18f, toDeg = 162f, count = 11,
                outer = Color(0xFF991B1B), mid = Color(0xFFF97316), inner = Color(0xFFFDE68A), maxLen = 0.34f,
            )
            val rise = 0.5f + 0.5f * sin(twoPi * p)
            val headY = c.y - r * (1.52f + 0.22f * rise)
            flame(
                scratch, Offset(c.x, headY + r * 0.30f), -90f,
                len = r * (0.52f + 0.16f * rise), width = r * 0.30f,
                outer = Color(0xFFF97316), inner = Color(0xFFFDE68A), alpha = 0.97f,
                sway = r * 0.05f * sin(twoPi * 3f * p),
            )
            for (sideSign in intArrayOf(-1, 1)) {
                arcSeg(
                    Offset(c.x + sideSign * r * 0.34f, headY + r * 0.10f), r * 0.34f,
                    if (sideSign < 0) 150f else -30f, 95f,
                    Color(0xFFFDBA74), r * 0.055f, alpha = 0.85f,
                )
            }
            drawCircle(Color.White, r * 0.045f, Offset(c.x, headY - r * 0.10f), alpha = 0.95f)
            shockwave(c, r, p, cycles = 2, color = Color(0xFFFB923C), width = 0.026f)
            embers(c, r, p, count = 12, salt = 911, color = Color(0xFFFDBA74), cycles = 2)
        }

        "gerbang_void" -> {
            // Portal void: tiga ring putus-putus berputar BERLAWANAN arah
            // beda kecepatan, partikel tersedot spiral ke dalam, retakan
            // dimensi menyambar keluar berganti tiap kuantum fase.
            ringStroke(c, r * 1.30f, Color(0xFF7C3AED), r * 0.34f, alpha = 0.16f + 0.08f * pulse(p, 2))
            metallicRing(scratch, c, r, p, Color(0xFF2E1065), Color(0xFF8B5CF6), Color(0xFFEDE9FE), width = 0.038f, double = true, shineCycles = 0)
            dashedRing(c, r * 1.42f, Color(0xFFA78BFA), r * 0.045f, r * 0.30f, r * 0.16f, -p * r * 1.84f, alpha = 0.90f)
            dashedRing(c, r * 1.68f, Color(0xFF22D3EE), r * 0.032f, r * 0.22f, r * 0.20f, p * r * 1.68f, alpha = 0.75f)
            dashedRing(c, r * 1.96f, Color(0xFFF472B6), r * 0.024f, r * 0.16f, r * 0.24f, -p * r * 1.20f, alpha = 0.60f)
            for (i in 0 until 14) {
                val life = fract(p + hash01(i, 921))
                val deg = hash01(i, 922) * 360f + life * 210f
                val pos = pt(c, r * (2.05f - life * 0.78f), deg)
                drawCircle(
                    if (i % 3 == 0) Color(0xFFF472B6) else Color(0xFFC4B5FD),
                    r * (0.055f - life * 0.030f), pos,
                    alpha = sin((PI * life).toFloat()).coerceIn(0f, 1f) * 0.95f,
                )
            }
            val q = floor(p * 8f).toInt()
            for (k in 0 until 3) {
                val deg = hash01(q * 3 + k, 923) * 360f
                jaggedBolt(
                    scratch, pt(c, r * 1.28f, deg), pt(c, r * 2.12f, deg + 18f),
                    seed = q * 11 + k, jitter = r * 0.16f,
                    color = if (k == 0) Color(0xFF22D3EE) else Color(0xFFC4B5FD),
                    width = r * 0.020f, alpha = 0.90f,
                )
            }
            gemDiamond(scratch, c, r, -90f, r * 0.12f, Color(0xFFA78BFA))
            gemDiamond(scratch, c, r, 90f, r * 0.12f, Color(0xFF22D3EE))
        }

        "mahkota_langit" -> {
            // Mahkota emas besar MELAYANG naik-turun di atas foto, sinar
            // langit berputar perlahan di belakang, permata berorbit,
            // sayap putih kecil di sisi, halo emas di puncak.
            val gold = Color(0xFFF59E0B)
            val goldLight = Color(0xFFFDE68A)
            for (i in 0 until 12) {
                val deg = i * 30f + 24f * sin(twoPi * p)
                val len = r * (1.72f + 0.30f * pulse(p, 2, i / 12f))
                drawLine(
                    goldLight, pt(c, r * 1.30f, deg), pt(c, len, deg),
                    r * 0.045f, StrokeCap.Round, alpha = 0.20f + 0.16f * pulse(p, 2, i / 12f),
                )
            }
            wingLayered(scratch, c, r, -1, Color(0xFFD6C48A), Color(0xFFF5E7BC), Color.White, flapDeg = 3.5f * sin(twoPi * 2f * p), scale = 0.92f, veinColor = Color(0xFFB45309))
            wingLayered(scratch, c, r, 1, Color(0xFFD6C48A), Color(0xFFF5E7BC), Color.White, flapDeg = 3.5f * sin(twoPi * 2f * p), scale = 0.92f, veinColor = Color(0xFFB45309))
            metallicRing(scratch, c, r, p, Color(0xFF713F12), gold, goldLight, width = 0.040f, double = true, shineCycles = 1)
            crownTop(scratch, c, r, p, gold, goldLight, big = true)
            for (i in 0 until 6) {
                val deg = -360f * p + i * 60f
                val pos = pt(c, r * 1.66f, deg)
                val cols = arrayOf(Color(0xFFDC2626), Color(0xFF2563EB), Color(0xFF059669), Color(0xFF9333EA), Color(0xFFF59E0B), Color(0xFFDB2777))
                drawCircle(cols[i], r * 0.075f, pos, alpha = 0.95f)
                drawCircle(Color.White, r * 0.028f, Offset(pos.x - r * 0.025f, pos.y - r * 0.025f), alpha = 0.90f)
                sparkle(scratch, pos, r * 0.11f, cols[i], 0.35f + 0.55f * pulse(p, 3, i / 6f), rotDeg = 90f * p + i * 35f)
            }
            haloGold(c, r, p, gold, goldLight)
            starField(scratch, c, r, p, count = 7, salt = 931, color = goldLight)
        }
    }
    signatureMotion(scratch, c, r, p, id)
    }
}
