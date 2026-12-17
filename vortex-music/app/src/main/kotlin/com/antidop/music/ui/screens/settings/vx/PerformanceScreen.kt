package com.antidop.music.ui.screens.settings.vx

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.antidop.music.constants.PerformanceModeKey
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class FrameResult(val avgFps: Int, val lowFps: Int, val dropped: Int, val total: Int)

@Composable
fun PerformanceScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (mode, setMode) = rememberEnumPreference(PerformanceModeKey, PerfMode.AUTO)
    val effectiveAuto = remember { VxPerf.autoMode(context) }

    // status tiap efek: pakai kunci masing-masing hanya pada mode Kustom
    val customStates = PerfEffect.entries.map { fx -> fx to rememberPreference(fx.key, true) }
    fun isOn(fx: PerfEffect, custom: Boolean): Boolean = when (mode) {
        PerfMode.KUSTOM -> custom
        PerfMode.AUTO -> fx in VxPerf.presetSet(effectiveAuto)
        else -> fx in VxPerf.presetSet(mode)
    }
    val onCount = customStates.count { (fx, st) -> isOn(fx, st.value) }

    var testing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<FrameResult?>(null) }

    LaunchedEffect(testing) {
        if (!testing) return@LaunchedEffect
        val deltas = ArrayList<Long>(240)
        var last = 0L
        val start = System.nanoTime()
        while (true) {
            val now = withFrameNanos { it }
            if (last != 0L) deltas.add(now - last)
            last = now
            val elapsed = (System.nanoTime() - start) / 1_000_000_000f
            progress = (elapsed / 3f).coerceIn(0f, 1f)
            if (elapsed >= 3f) break
        }
        if (deltas.isNotEmpty()) {
            val avgMs = deltas.average() / 1_000_000.0
            val sorted = deltas.sortedDescending()
            val worst = sorted.take((sorted.size / 100).coerceAtLeast(1)).average() / 1_000_000.0
            val dropped = deltas.count { it > 20_000_000L }
            result = FrameResult((1000.0 / avgMs).roundToInt().coerceAtMost(144), (1000.0 / worst).roundToInt().coerceAtMost(144), dropped, deltas.size)
        }
        testing = false
    }

    VxPage(title = "Performa", subtitle = "$onCount/9 efek aktif", onBack = { navController.navigateUp() }) {
        item {
            VxCard {
                Text("$onCount/${PerfEffect.entries.size} efek", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Tinggi batang = beban relatif tiap efek. Batang redup = dimatikan.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 12.5.sp
                )
                Spacer(Modifier.height(12.dp))
                Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                    val n = PerfEffect.entries.size
                    val gap = 8.dp.toPx()
                    val bw = (size.width - gap * (n - 1)) / n
                    customStates.forEachIndexed { i, (fx, st) ->
                        val h = size.height * (0.18f + 0.82f * fx.cost / 10f)
                        val on = isOn(fx, st.value)
                        drawRoundRect(
                            color = if (on) VxAccent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.12f),
                            topLeft = Offset(i * (bw + gap), size.height - h),
                            size = Size(bw, h),
                            cornerRadius = CornerRadius(7.dp.toPx())
                        )
                    }
                }
            }
        }
        item {
            VxLabel("Mode")
            Spacer(Modifier.height(6.dp))
            VxCard {
                val rows = PerfMode.entries.chunked(3)
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val sel = m == mode
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                    .background(if (sel) VxAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f))
                                    .clickable { setMode(m) }.padding(vertical = 13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    m.label, color = Color.White.copy(alpha = if (sel) 1f else 0.7f),
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (mode == PerfMode.AUTO) {
                    Text(
                        "Otomatis memilih profil ${effectiveAuto.label} sesuai RAM dan versi Android perangkat.",
                        color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
        item {
            VxLabel("Rincian")
            Spacer(Modifier.height(6.dp))
            VxCard {
                customStates.forEach { (fx, st) ->
                    VxToggleRow(
                        title = fx.label,
                        desc = fx.desc + if (mode != PerfMode.KUSTOM) " \u2022 ikuti mode" else "",
                        checked = isOn(fx, st.value),
                        onChange = { v ->
                            // mengubah satu efek otomatis berpindah ke mode Kustom dengan basis mode saat ini
                            if (mode != PerfMode.KUSTOM) {
                                scope.launch {
                                    context.dataStore.edit { p ->
                                        customStates.forEach { (f, _) -> p[f.key] = isOn(f, true) }
                                        p[fx.key] = v
                                    }
                                }
                                setMode(PerfMode.KUSTOM)
                            } else {
                                st.value = v
                            }
                        }
                    )
                }
            }
        }
        item {
            VxLabel("Tes ponsel")
            Spacer(Modifier.height(6.dp))
            VxCard {
                Text("Ukur frame rate selama 3 detik", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Biarkan layar ini terbuka. Hasil dipakai untuk merekomendasikan mode.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 12.5.sp
                )
                Spacer(Modifier.height(12.dp))
                val animProgress by animateFloatAsState(progress, spring(), label = "testProgress")
                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(enabled = !testing) { result = null; progress = 0f; testing = true },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(Modifier.fillMaxWidth(if (testing) animProgress else 0f).height(52.dp).background(VxAccent.copy(alpha = 0.45f)))
                    Text(
                        if (testing) "Mengukur\u2026 ${(animProgress * 100).roundToInt()}%" else "Mulai tes 3 detik",
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    )
                }
                result?.let { r ->
                    val rec = when {
                        r.avgFps >= 55 && r.lowFps >= 40 -> PerfMode.MAKSIMAL
                        r.avgFps >= 45 -> PerfMode.SEIMBANG
                        else -> PerfMode.HEMAT
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("Rata-rata", "${r.avgFps} fps")
                        Stat("Terendah 1%", "${r.lowFps} fps")
                        Stat("Frame jatuh", "${r.dropped}/${r.total}")
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Rekomendasi: ${rec.label}",
                        color = VxAccent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        when (rec) {
                            PerfMode.MAKSIMAL -> "Ponselmu lancar. Semua efek Liquid Glass aman dinyalakan."
                            PerfMode.SEIMBANG -> "Cukup lancar. Matikan blur kaca dan latar sampul agar lebih stabil."
                            else -> "Frame rate rendah. Mode Hemat mematikan efek berat dan menghemat baterai."
                        },
                        color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.clip(CircleShape).background(Color.White).clickable { setMode(rec) }
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text("Terapkan ${rec.label}", color = Color(0xFF080A0F), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp)
    }
}
