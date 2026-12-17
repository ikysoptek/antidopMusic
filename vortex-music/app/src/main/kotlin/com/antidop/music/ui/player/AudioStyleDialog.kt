package com.antidop.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.AudioStyleMode
import com.antidop.music.eq.data.FilterType
import com.antidop.music.eq.data.ParametricEQBand
import com.antidop.music.eq.data.SavedEQProfile
import com.antidop.music.playback.PlayerConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Status penyetelan manual "Suara" (kecepatan, nada, oktaf, bentuk suara) yang dibagi antar layar. */
data class TuningState(
    val speed: Float = 1f,
    val baseSpeed: Float = 1f,
    val semitone: Int = 0,
    val octave: Int = 0, // -1 = lebih rendah, 0 = asli, 1 = lebih tinggi
    val shapeIndex: Int = 0,
    val touched: Boolean = false,
) {
    val isCustom: Boolean
        get() = abs(speed - baseSpeed) > 0.001f || semitone != 0 || octave != 0 || shapeIndex != 0
}

object SoundTuning {
    val state = MutableStateFlow(TuningState())

    /** Terapkan Kecepatan/Nada/Oktaf ke engine pemutaran (ExoPlayer PlaybackParameters). */
    fun apply(pc: PlayerConnection, mode: AudioStyleMode, s: TuningState = state.value) {
        val pitch = mode.pitch * 2.0.pow(s.semitone / 12.0).toFloat() * 2.0.pow(s.octave.toDouble()).toFloat()
        pc.player.playbackParameters = androidx.media3.common.PlaybackParameters(
            s.speed.coerceIn(0.5f, 2.5f),
            pitch.coerceIn(0.25f, 4f)
        )
    }

    fun update(pc: PlayerConnection, mode: AudioStyleMode, transform: (TuningState) -> TuningState) {
        val next = transform(state.value).copy(touched = true)
        state.value = next
        apply(pc, mode, next)
    }

    fun resetForMode(mode: AudioStyleMode) {
        state.value = state.value.copy(
            speed = mode.speed, baseSpeed = mode.speed, semitone = 0, octave = 0, touched = true
        )
    }
}

private val speedStops = listOf(0.5f, 0.63f, 0.8f, 1.0f, 1.25f, 1.6f, 2.0f, 2.5f)
private const val SPEED_SUBTICKS = 4 // jumlah interval antar label
private val speedLabels = listOf("0,5×", "0,63×", "0,8×", "1,0×", "1,25×", "1,6×", "2,0×", "2,5×")

private fun speedFromIndex(i: Int): Float {
    val seg = (i / SPEED_SUBTICKS).coerceIn(0, speedStops.size - 2)
    val frac = (i - seg * SPEED_SUBTICKS) / SPEED_SUBTICKS.toFloat()
    val v = exp(ln(speedStops[seg]) + (ln(speedStops[seg + 1]) - ln(speedStops[seg])) * frac)
    return (v * 100f).roundToInt() / 100f
}

private fun indexFromSpeed(speed: Float): Int {
    var best = 0
    var bestDiff = Float.MAX_VALUE
    for (i in 0..(speedStops.size - 1) * SPEED_SUBTICKS) {
        val d = abs(speedFromIndex(i) - speed)
        if (d < bestDiff) { bestDiff = d; best = i }
    }
    return best
}

private val shapePresets: List<Pair<String, List<Double>>> = listOf(
    "Datar" to List(10) { 0.0 },
    "Bass kuat" to listOf(6.0, 5.0, 4.0, 2.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    "Vokal jelas" to listOf(-2.0, -1.0, 0.0, 1.0, 3.0, 4.0, 3.0, 1.0, 0.0, -1.0),
    "Treble terang" to listOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 4.0, 5.0, 6.0),
    "Akustik" to listOf(3.0, 3.0, 2.0, 1.0, 1.0, 1.0, 2.0, 3.0, 3.0, 2.0),
    "Elektronik" to listOf(5.0, 4.0, 1.0, 0.0, -2.0, 2.0, 1.0, 3.0, 4.0, 5.0),
    "Rock" to listOf(4.0, 3.0, 2.0, 0.0, -1.0, -1.0, 1.0, 3.0, 4.0, 4.0),
)
private val eqFrequencies = listOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

private fun applyShape(pc: PlayerConnection, index: Int) {
    val eq = pc.service.equalizerService
    if (index <= 0) {
        eq.disable()
        return
    }
    val (name, gains) = shapePresets[index]
    val bands = eqFrequencies.mapIndexed { i, f -> ParametricEQBand(f, gains[i], 1.41, FilterType.PK) }
    val preamp = -(gains.maxOrNull() ?: 0.0).coerceAtLeast(0.0) * 0.5
    eq.applyProfile(
        SavedEQProfile(
            id = "antidop_shape_$index",
            name = name,
            deviceModel = "Bentuk suara",
            bands = bands,
            preamp = preamp,
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioStyleDialog(
    onDismiss: () -> Unit,
    onSaveToDevice: (() -> Unit)? = null,
    onOpenEqualizer: (() -> Unit)? = null,
) {
    val pc = LocalPlayerConnection.current ?: return
    val mode by pc.audioStyleMode.collectAsState()
    val room by pc.roomAmount.collectAsState()
    val tuning by SoundTuning.state.collectAsState()
    var showShape by remember { mutableStateOf(false) }
    var styleMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val t = SoundTuning.state.value
        if (!t.touched) {
            val cur = pc.player.playbackParameters
            SoundTuning.state.value = t.copy(speed = cur.speed, baseSpeed = mode.speed)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.30f))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .antidopGlass(RoundedCornerShape(34.dp), tint = Color(0xFF1B2224), tintAlpha = 0.86f)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {})
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.34f))
                )
                Spacer(Modifier.height(10.dp))

                if (!showShape) {
                    Text("Suara", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Spacer(Modifier.height(14.dp))

                    // Gaya suara
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Gaya suara", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                        Box {
                            Row(
                                modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
                                    .clickable { styleMenu = true }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (mode == AudioStyleMode.NORMAL) "Asli" else mode.label,
                                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("\u2195", fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                            DropdownMenu(expanded = styleMenu, onDismissRequest = { styleMenu = false }) {
                                AudioStyleMode.entries.forEach { m ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (m == AudioStyleMode.NORMAL) "Asli" else m.label,
                                                fontWeight = if (m == mode) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            styleMenu = false
                                            pc.setAudioStyleMode(m)
                                            SoundTuning.resetForMode(m)
                                            SoundTuning.apply(pc, m)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Kecepatan
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text("Kecepatan", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                        Text(
                            String.format(java.util.Locale.US, "%.2f", tuning.speed).trimEnd('0').trimEnd('.').replace('.', ',').let { if (it.contains(',')) it else "$it,0" } + "×",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                    val speedTicks = (speedStops.size - 1) * SPEED_SUBTICKS + 1
                    RulerPicker(
                        tickCount = speedTicks,
                        selected = indexFromSpeed(tuning.speed),
                        majorEvery = SPEED_SUBTICKS,
                        labels = speedLabels,
                        onSelect = { i -> SoundTuning.update(pc, mode) { it.copy(speed = speedFromIndex(i)) } }
                    )

                    // Nada
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text("Nada", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                        Text(
                            if (tuning.semitone == 0) "Asli" else (if (tuning.semitone > 0) "+${tuning.semitone}" else "${tuning.semitone}"),
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                    RulerPicker(
                        tickCount = 13,
                        selected = tuning.semitone + 6,
                        majorEvery = 3,
                        labels = listOf("-6", "-3", "0", "+3", "+6"),
                        onSelect = { i -> SoundTuning.update(pc, mode) { it.copy(semitone = i - 6) } },
                        widthFraction = 0.62f
                    )

                    // Oktaf
                    Spacer(Modifier.height(10.dp))
                    Text("Oktaf", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).padding(3.dp)
                    ) {
                        listOf("Lebih rendah" to -1, "Asli" to 0, "Lebih tinggi" to 1).forEach { (label, value) ->
                            val sel = tuning.octave == value
                            Box(
                                modifier = Modifier.weight(1f).clip(CircleShape)
                                    .background(if (sel) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable { SoundTuning.update(pc, mode) { it.copy(octave = value) } }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = if (sel) 1f else 0.78f))
                            }
                        }
                    }

                    // Ruang
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text("Ruang", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                        Text(
                            when {
                                room < 0.02f -> "Tanpa ruang"
                                room < 0.34f -> "Ruang kecil"
                                room < 0.67f -> "Ruang sedang"
                                else -> "Aula gema"
                            },
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                    Slider(
                        value = room,
                        onValueChange = { pc.setRoomAmount(it) },
                        valueRange = 0f..1f,
                        thumb = {
                            Box(Modifier.size(width = 58.dp, height = 28.dp).clip(CircleShape).background(Color.White))
                        },
                        track = { sliderState ->
                            SliderDefaults.Track(
                                sliderState = sliderState,
                                colors = SliderDefaults.colors(
                                    activeTrackColor = Color.White.copy(alpha = 0.55f),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                thumbTrackGapSize = 0.dp
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Bentuk suara
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .clickable { showShape = true }.padding(vertical = 14.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bentuk suara", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                        if (tuning.shapeIndex != 0) {
                            Text(shapePresets[tuning.shapeIndex].first, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text("\u203A", fontSize = 22.sp, color = Color.White.copy(alpha = 0.8f))
                        Spacer(Modifier.width(14.dp))
                        Icon(painterResource(R.drawable.graphic_eq), null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    if (onSaveToDevice != null) {
                        Text(
                            "Simpan ke perangkat",
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.clickable { onSaveToDevice() }.padding(6.dp)
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
                                .clickable { showShape = false },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painterResource(R.drawable.arrow_back), null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("Bentuk suara", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Pilih karakter tone. Diterapkan lewat equalizer 10 pita.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.62f))
                    Spacer(Modifier.height(12.dp))
                    shapePresets.forEachIndexed { i, (name, gains) ->
                        val sel = tuning.shapeIndex == i
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (sel) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    SoundTuning.state.value = SoundTuning.state.value.copy(shapeIndex = i, touched = true)
                                    applyShape(pc, i)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                            Canvas(Modifier.size(width = 70.dp, height = 24.dp)) {
                                val n = gains.size
                                val stepX = size.width / (n - 1)
                                for (k in 0 until n - 1) {
                                    val y1 = size.height / 2f - (gains[k].toFloat() / 8f) * (size.height / 2f)
                                    val y2 = size.height / 2f - (gains[k + 1].toFloat() / 8f) * (size.height / 2f)
                                    drawLine(
                                        Color.White.copy(alpha = 0.85f), Offset(k * stepX, y1), Offset((k + 1) * stepX, y2),
                                        strokeWidth = 3f, cap = StrokeCap.Round
                                    )
                                }
                            }
                            if (sel) {
                                Spacer(Modifier.width(10.dp))
                                Icon(painterResource(R.drawable.check), null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    if (onOpenEqualizer != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Buka equalizer lengkap \u203A",
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White,
                            modifier = Modifier.clickable { onOpenEqualizer() }.padding(8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/** Slider model penggaris: tick halus + tick mayor berlabel, thumb putih tebal, geser/tap mulus. */
@Composable
private fun RulerPicker(
    tickCount: Int,
    selected: Int,
    majorEvery: Int,
    labels: List<String>,
    onSelect: (Int) -> Unit,
    widthFraction: Float = 1f,
) {
    val selectedClamped = selected.coerceIn(0, tickCount - 1)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxWidth(widthFraction)) {
            val totalWidth = maxWidth
            val pad: Dp = 14.dp
            Column {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .pointerInput(tickCount) {
                            detectTapGestures { o ->
                                val frac = ((o.x - pad.toPx()) / (size.width - 2 * pad.toPx())).coerceIn(0f, 1f)
                                onSelect((frac * (tickCount - 1)).roundToInt())
                            }
                        }
                        .pointerInput(tickCount) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val frac = ((change.position.x - pad.toPx()) / (size.width - 2 * pad.toPx())).coerceIn(0f, 1f)
                                onSelect((frac * (tickCount - 1)).roundToInt())
                            }
                        }
                ) {
                    val padPx = pad.toPx()
                    val step = (size.width - 2 * padPx) / (tickCount - 1)
                    for (i in 0 until tickCount) {
                        val x = padPx + step * i
                        val major = i % majorEvery == 0
                        val h = if (major) 28.dp.toPx() else 16.dp.toPx()
                        val isSel = i == selectedClamped
                        if (isSel) {
                            drawLine(
                                Color.White, Offset(x, size.height / 2f - 22.dp.toPx()), Offset(x, size.height / 2f + 22.dp.toPx()),
                                strokeWidth = 4.5.dp.toPx(), cap = StrokeCap.Round
                            )
                        } else {
                            drawLine(
                                Color.White.copy(alpha = if (major) 0.80f else 0.45f),
                                Offset(x, size.height / 2f - h / 2f), Offset(x, size.height / 2f + h / 2f),
                                strokeWidth = (if (major) 2.dp else 1.6.dp).toPx(), cap = StrokeCap.Round
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(22.dp)) {
                    labels.forEachIndexed { li, text ->
                        val tickIndex = li * majorEvery
                        val frac = tickIndex / (tickCount - 1).toFloat()
                        val x = pad + (totalWidth - pad * 2) * frac
                        Text(
                            text = text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = Color.White.copy(alpha = if (tickIndex == selectedClamped) 1f else 0.5f),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.width(56.dp).offset(x = x - 28.dp)
                        )
                    }
                }
            }
        }
    }
}
