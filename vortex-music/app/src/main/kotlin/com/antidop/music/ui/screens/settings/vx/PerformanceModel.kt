package com.antidop.music.ui.screens.settings.vx

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.antidop.music.constants.PerformanceModeKey
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference

enum class PerfMode(val label: String) {
    AUTO("Otomatis"), HEMAT("Hemat"), SEIMBANG("Seimbang"), MAKSIMAL("Maksimal"), KUSTOM("Kustom")
}

/** 9 efek visual yang bisa dimatikan untuk menghemat tenaga. [cost] = bobot beban relatif (1..10). */
enum class PerfEffect(val label: String, val desc: String, val cost: Int) {
    PARTICLES("Partikel atmosfer", "Bintang, meteorit, dan sakura di latar", 7),
    GLASS_BLUR("Blur kaca", "Efek buram pada kapsul dan sheet", 9),
    TRANSITIONS("Animasi transisi", "Perpindahan layar dan sheet yang halus", 4),
    GLOW("Cahaya & bayangan", "Glow tepi dan bayangan lembut", 5),
    VISUALIZER("Visualizer", "Gelombang suara reaktif", 6),
    COVER_MOTION("Gerak sampul", "Parallax dan putaran cover", 5),
    LYRIC_FX("Efek lirik", "Glow dan karaoke kata demi kata", 4),
    BACKDROP("Latar sampul", "Backdrop blur dari cover lagu", 8),
    MICRO("Micro-interaction", "Spring elastis dan efek tekan", 3);

    val key get() = booleanPreferencesKey("perf_fx_" + name)
}

object VxPerf {
    fun presetSet(mode: PerfMode): Set<PerfEffect> = when (mode) {
        PerfMode.MAKSIMAL -> PerfEffect.entries.toSet()
        PerfMode.SEIMBANG -> PerfEffect.entries.toSet() - setOf(PerfEffect.GLASS_BLUR, PerfEffect.BACKDROP)
        PerfMode.HEMAT -> setOf(PerfEffect.TRANSITIONS, PerfEffect.MICRO)
        else -> PerfEffect.entries.toSet()
    }

    fun autoMode(context: Context): PerfMode {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return when {
            am.isLowRamDevice || Build.VERSION.SDK_INT < 28 -> PerfMode.HEMAT
            am.memoryClass < 192 -> PerfMode.SEIMBANG
            else -> PerfMode.MAKSIMAL
        }
    }
}

/** Apakah efek [fx] aktif menurut mode performa dan pilihan kustom pengguna. */
@Composable
fun rememberPerfEffect(fx: PerfEffect): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val (mode, _) = rememberEnumPreference(PerformanceModeKey, PerfMode.AUTO)
    val (custom, _) = rememberPreference(fx.key, true)
    return when (mode) {
        PerfMode.KUSTOM -> custom
        PerfMode.AUTO -> fx in VxPerf.presetSet(VxPerf.autoMode(context))
        else -> fx in VxPerf.presetSet(mode)
    }
}
