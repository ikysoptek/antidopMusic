package com.antidop.music.ui.screens.settings.vx

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val VxObsidian = Color(0xFF050507)
val VxAccent = Color(0xFF7FE3FF)

fun Modifier.vxGlassCard(radius: Int = 24): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return this
        .clip(shape)
        .background(Color(0xFF0E1015).copy(alpha = 0.88f))
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent, Color.Black.copy(alpha = 0.10f))))
        .border(0.8.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.04f))), shape)
}

/**
 * Halaman pengaturan Editorial Obsidian: latar #050507, header tetap bersolid
 * di atas daftar (judul tidak lagi tertimpa tombol kembali saat scroll), dan
 * padding bawah besar agar konten tidak tertutup miniplayer.
 */
@Composable
fun VxPage(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(VxObsidian)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VxObsidian)
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.arrow_back), "Kembali", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
                if (subtitle != null) {
                    Text(
                        subtitle, color = Color.White.copy(alpha = 0.58f), fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 210.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun VxCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = modifier.fillMaxWidth().vxGlassCard().padding(16.dp), content = content)
}

@Composable
fun VxLabel(text: String) {
    Text(
        text = text.uppercase(), color = VxAccent.copy(alpha = 0.85f), fontSize = 11.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@Composable
fun VxToggleRow(title: String, desc: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (desc != null) Text(desc, color = Color.White.copy(alpha = 0.55f), fontSize = 12.5.sp, lineHeight = 16.sp)
        }
        VxPillSwitch(checked, onChange)
    }
}

/** Switch kapsul kaca dengan thumb yang meregang saat ditekan (spring). */
@Composable
fun VxPillSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val thumbW by animateFloatAsState(if (pressed) 32f else 24f, spring(0.5f, 500f), label = "thumbW")
    val pos by animateFloatAsState(if (checked) 1f else 0f, spring(0.62f, 420f), label = "thumbPos")
    Box(
        Modifier.size(width = 54.dp, height = 30.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f + 0.0f))
            .background(VxAccent.copy(alpha = 0.55f * pos))
            .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(interactionSource = interaction, indication = null) { onChange(!checked) }
    ) {
        Box(
            Modifier.padding(3.dp)
                .offset(x = ((54f - 6f - thumbW) * pos).dp)
                .size(width = thumbW.dp, height = 24.dp)
                .clip(CircleShape).background(Color.White)
        )
    }
}

@Composable
fun VxSliderRow(
    title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>,
    steps: Int = 0, onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(valueLabel, color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange,
            valueRange = range, steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Color.White, activeTrackColor = VxAccent.copy(alpha = 0.85f),
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )
    }
}

@Composable
fun <T> VxSegmented(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).padding(3.dp)) {
        options.forEach { (label, value) ->
            val sel = value == selected
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .background(if (sel) Color.White.copy(alpha = 0.20f) else Color.Transparent)
                    .clickable { onSelect(value) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = Color.White.copy(alpha = if (sel) 1f else 0.68f), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
fun VxNavRow(title: String, desc: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (desc != null) Text(desc, color = Color.White.copy(alpha = 0.55f), fontSize = 12.5.sp)
        }
        Text("\u203A", color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp)
    }
}

/**
 * Tombol hapus "tahan": isi merah penuh dalam [holdMillis] baru mengeksekusi;
 * lepas/geser sebelum penuh = batal.
 *
 * Gesture ditulis manual dengan awaitPointerEventScope, BUKAN
 * detectTapGestures(onPress): pada implementasi lama sesi tekan dibatalkan
 * saat melewati long-press timeout, sehingga tryAwaitRelease() kembali
 * sebelum animasi tahan selesai, job animasi ikut dibatalkan, dan
 * onConfirmed tidak pernah terpanggil (ukuran cache tidak pernah berkurang,
 * tanpa umpan balik apa pun). Callback juga dibaca lewat rememberUpdatedState
 * agar tidak mengunci lambda komposisi pertama (mis. service yang saat itu
 * masih null karena pemutar belum terhubung).
 */
@Composable
fun VxHoldToDeleteButton(
    label: String,
    holdMillis: Int = 1300,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onReleasedEarly: (() -> Unit)? = null,
    onConfirmed: () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentOnConfirmed by androidx.compose.runtime.rememberUpdatedState(onConfirmed)
    val currentOnReleasedEarly by androidx.compose.runtime.rememberUpdatedState(onReleasedEarly)
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier.fillMaxWidth().height(52.dp).clip(shape)
            .background(Color(0xFF2A1013).copy(alpha = if (enabled) 0.9f else 0.45f))
            .border(0.8.dp, Color(0xFFFF5A67).copy(alpha = if (enabled) 0.55f else 0.25f), shape)
            .pointerInput(enabled, holdMillis) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPosition = down.position
                        var completed = false
                        var movedTooFar = false
                        // awaitPointerEventScope adalah @RestrictsSuspension: di dalamnya
                        // hanya suspend milik scope itu yang boleh dipanggil, jadi
                        // delay/withTimeoutOrNull/Animatable.snapTo ilegal di sini.
                        // Timer + animasi isi karena itu jalan di scope.launch (unrestricted);
                        // loop di bawah hanya menunggu jari diangkat / bergeser keluar.
                        // Keduanya di main thread, jadi urutan "timer penuh" vs "jari lepas"
                        // deterministik: yang duluan menang, onConfirmed/hint tidak dobel.
                        val holdJob = scope.launch {
                            val fillJob = launch {
                                progress.animateTo(
                                    1f,
                                    tween(holdMillis, easing = androidx.compose.animation.core.LinearEasing),
                                )
                            }
                            delay(holdMillis.toLong())
                            completed = true
                            fillJob.cancel()
                            progress.snapTo(1f)
                            currentOnConfirmed()
                            delay(350)
                            progress.animateTo(0f, tween(220))
                        }
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: continue
                                if (!change.pressed) break
                                if ((change.position - startPosition).getDistance() >
                                    viewConfiguration.touchSlop * 2f
                                ) {
                                    movedTooFar = true
                                    break
                                }
                                change.consume()
                            }
                        } finally {
                            // pointerInput dibatalkan di tengah tahan (mis. enabled
                            // berubah) tidak boleh tetap mengeksekusi onConfirmed.
                            if (!completed) holdJob.cancel()
                        }
                        if (!completed) {
                            // Lepas/geser sebelum penuh = batal. Geser keluar tidak
                            // memicu hint, sama seperti perilaku sebelumnya.
                            holdJob.cancel()
                            if (!movedTooFar) currentOnReleasedEarly?.invoke()
                            scope.launch {
                                progress.animateTo(0f, spring(0.45f, Spring.StiffnessMedium))
                            }
                        }
                        // Bila completed, holdJob dibiarkan menyelesaikan jeda +
                        // animasi kembali ke 0; loop luar menunggu down berikutnya,
                        // jadi jari yang masih menekan tidak langsung terpicu lagi.
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                scaleX = progress.value
            }.background(Color(0xFFE5383B).copy(alpha = 0.85f))
        )
        Text(
            text = when {
                !enabled -> label
                progress.value > 0.02f && progress.value < 1f -> "Tahan terus\u2026"
                else -> label
            },
            color = Color.White.copy(alpha = if (enabled) 1f else 0.55f),
            fontSize = 15.sp, fontWeight = FontWeight.Bold
        )
    }
}

/** Salin dengan animasi "split-copy": dua gelembung kaca memisah lalu menyatu kembali saat teks tersalin. */
@Composable
fun VxLiquidCopyButton(label: String, textToCopy: String, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val split = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.8.dp, Color.White.copy(alpha = 0.26f), CircleShape)
            .clickable {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Antidop Musik", textToCopy))
                scope.launch {
                    copied = true
                    split.animateTo(1f, spring(0.4f, 380f))
                    delay(520)
                    split.animateTo(0f, spring(0.55f, 300f))
                    copied = false
                }
            }.padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(10.dp).graphicsLayer { translationX = -10f * split.value * density }
                    .clip(CircleShape).background(VxAccent.copy(alpha = 0.9f))
            )
            Spacer(Modifier.width(8.dp))
            Text(if (copied) "Tersalin" else label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(10.dp).graphicsLayer { translationX = 10f * split.value * density }
                    .clip(CircleShape).background(VxAccent.copy(alpha = 0.9f))
            )
        }
    }
}
