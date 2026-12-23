package com.antidop.music.ui.screens.settings.vx

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.antidop.music.constants.DynamicIslandAccentColorKey
import com.antidop.music.constants.DynamicIslandBgColorKey
import com.antidop.music.constants.DynamicIslandBlurRadiusKey
import com.antidop.music.constants.DynamicIslandBorderGlowKey
import com.antidop.music.constants.DynamicIslandDismissedKey
import com.antidop.music.constants.DynamicIslandEnabledKey
import com.antidop.music.constants.DynamicIslandMode
import com.antidop.music.constants.DynamicIslandModeKey
import com.antidop.music.constants.DynamicIslandOffsetXKey
import com.antidop.music.constants.DynamicIslandPresetKey
import com.antidop.music.constants.DynamicIslandScaleKey
import com.antidop.music.constants.DynamicIslandTheme
import com.antidop.music.constants.DynamicIslandThemeKey
import com.antidop.music.constants.DynamicIslandTopOffsetKey
import com.antidop.music.constants.DynamicIslandUseDynamicAccentKey
import com.antidop.music.constants.DynamicIslandUseDynamicBgKey
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.launch
import java.util.Locale

private data class IslandPreset(val name: String, val bg: Long, val accent: Long, val blur: Int, val glow: Boolean)

private val islandPresets = listOf(
    IslandPreset("Malam", 0xFF0B0E16, 0xFF7FE3FF, 24, true),
    IslandPreset("Siang", 0xFFF2F4F8, 0xFF2563EB, 12, false),
    IslandPreset("Embun", 0xFF1B2A2F, 0xFF8EE3D0, 28, true),
    IslandPreset("Kristal", 0xFF121826, 0xFFB4C6FF, 32, true),
    IslandPreset("Senja", 0xFF2A1620, 0xFFFF9E6B, 22, true),
)

@Composable
fun IslandSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (enabled, setEnabled) = rememberPreference(DynamicIslandEnabledKey, false)
    val (_, setDismissed) = rememberPreference(DynamicIslandDismissedKey, false)
    val (style, setStyle) = rememberEnumPreference(DynamicIslandThemeKey, DynamicIslandTheme.LIQUID_GLASS)
    val (mode, setMode) = rememberEnumPreference(DynamicIslandModeKey, DynamicIslandMode.KECIL)
    val (preset, setPreset) = rememberPreference(DynamicIslandPresetKey, "")
    val (bgInt, setBg) = rememberPreference(DynamicIslandBgColorKey, 0xFF17171C.toInt())
    val (accentInt, setAccent) = rememberPreference(DynamicIslandAccentColorKey, 0xFFEDEDF2.toInt())
    val (dynAccent, setDynAccent) = rememberPreference(DynamicIslandUseDynamicAccentKey, true)
    val (dynBg, setDynBg) = rememberPreference(DynamicIslandUseDynamicBgKey, true)
    val (glow, setGlow) = rememberPreference(DynamicIslandBorderGlowKey, true)
    val (blur, setBlur) = rememberPreference(DynamicIslandBlurRadiusKey, 24)
    val (topOffset, setTop) = rememberPreference(DynamicIslandTopOffsetKey, 0)
    val (offsetX, setOffsetX) = rememberPreference(DynamicIslandOffsetXKey, 0)
    val (scale, setScale) = rememberPreference(DynamicIslandScaleKey, 1f)

    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            hasOverlay = Settings.canDrawOverlays(context)
            kotlinx.coroutines.delay(1000)
        }
    }

    VxPage(title = "Dynamic Island", subtitle = "Kapsul lirik dan widget", onBack = { navController.navigateUp() }) {
        item {
            VxCard {
                Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.TopCenter) {
                    Box(
                        Modifier
                            .padding(top = (topOffset / 2).dp)
                            .offset(x = (offsetX / 2).dp)
                            .graphicsLayer {
                                scaleX = scale; scaleY = scale
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            }
                    ) {
                        IslandPreview(style, mode, Color(bgInt), Color(accentInt), glow)
                    }
                }
            }
        }
        item {
            VxCard {
                VxToggleRow(
                    "Aktifkan Dynamic Island", "Tampilkan kapsul lirik saat musik diputar",
                    enabled
                ) { v -> setEnabled(v); if (v) setDismissed(false) }
                VxToggleRow(
                    "Izin tampil di atas aplikasi",
                    if (hasOverlay) "Izin sudah diberikan" else "Belum diizinkan. Ketuk untuk membuka pengaturan.",
                    hasOverlay
                ) {
                    if (!hasOverlay) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
            }
        }
        item {
            VxLabel("Gaya")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxSegmented(
                    options = listOf("Polos" to DynamicIslandTheme.NORMAL, "Kaca" to DynamicIslandTheme.LIQUID_GLASS, "Warna" to DynamicIslandTheme.SOFT),
                    selected = style, onSelect = setStyle
                )
                Spacer(Modifier.height(12.dp))
                Text("Preset", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    islandPresets.forEach { p ->
                        val sel = preset == p.name
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .background(if (sel) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
                                .clickable {
                                    setPreset(p.name)
                                    setBg(p.bg.toInt()); setAccent(p.accent.toInt())
                                    setBlur(p.blur); setGlow(p.glow)
                                    setDynBg(false); setDynAccent(false)
                                }.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(Color(p.bg)).border(2.dp, Color(p.accent), CircleShape))
                            Spacer(Modifier.height(6.dp))
                            Text(p.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
        item {
            VxLabel("Warna dan cahaya")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxToggleRow("Aksen dari sampul", "Warna aksen mengikuti cover lagu", dynAccent, setDynAccent)
                VxToggleRow("Latar dari sampul", "Warna latar mengikuti cover lagu", dynBg, setDynBg)
                VxToggleRow("Tepi bercahaya", null, glow, setGlow)
                VxSliderRow("Blur kaca", "$blur", blur.toFloat(), 0f..48f, onChange = { setBlur(it.toInt()) })
            }
        }
        item {
            VxLabel("Kapsul, kartu, dan sampul")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxSegmented(
                    options = listOf("Kapsul" to DynamicIslandMode.KECIL, "Kartu" to DynamicIslandMode.SEDANG, "Sampul" to DynamicIslandMode.BOLA),
                    selected = mode, onSelect = setMode
                )
                Text(
                    "Kapsul: ringkas. Kartu: judul, lirik, dan kontrol. Sampul: bola dengan cover.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        item {
            VxLabel("Letak dan ukuran")
            Spacer(Modifier.height(6.dp))
            VxCard {
                // Papan seret kapsul
                Box(
                    Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                setOffsetX((offsetX + (drag.x / density * 0.5f).toInt()).coerceIn(-160, 160))
                                setTop((topOffset + (drag.y / density * 0.5f).toInt()).coerceIn(0, 120))
                            }
                        }
                ) {
                    Box(
                        Modifier.align(Alignment.TopCenter)
                            .padding(top = (6 + topOffset / 3).dp)
                            .offset(x = (offsetX / 3).dp)
                            .size(width = 86.dp, height = 22.dp)
                            .clip(CircleShape).background(Color.White.copy(alpha = 0.85f))
                    )
                    Text(
                        "Seret kapsul", color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    NudgeButton("\u2190") { setOffsetX((offsetX - 4).coerceIn(-160, 160)) }
                    NudgeButton("\u2191") { setTop((topOffset - 4).coerceIn(0, 120)) }
                    NudgeButton("\u2193") { setTop((topOffset + 4).coerceIn(0, 120)) }
                    NudgeButton("\u2192") { setOffsetX((offsetX + 4).coerceIn(-160, 160)) }
                }
                VxSliderRow("Jarak atas", "$topOffset dp", topOffset.toFloat(), 0f..120f, onChange = { setTop(it.toInt()) })
                VxSliderRow("Ukuran", String.format(Locale.US, "%.2f\u00D7", scale), scale, 0.7f..1.4f, onChange = { setScale((it * 20f).toInt() / 20f) })
            }
        }
        item {
            VxCard {
                Text("Atur ulang", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Kembalikan gaya, warna, letak, dan ukuran ke bawaan.", color = Color.White.copy(alpha = 0.55f), fontSize = 12.5.sp)
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable {
                        scope.launch {
                            context.dataStore.edit { p ->
                                listOf(
                                    DynamicIslandThemeKey, DynamicIslandModeKey, DynamicIslandPresetKey, DynamicIslandBgColorKey,
                                    DynamicIslandAccentColorKey, DynamicIslandUseDynamicAccentKey, DynamicIslandUseDynamicBgKey,
                                    DynamicIslandBorderGlowKey, DynamicIslandBlurRadiusKey, DynamicIslandTopOffsetKey,
                                    DynamicIslandOffsetXKey, DynamicIslandScaleKey
                                ).forEach { k -> p.remove(k) }
                            }
                        }
                    }.padding(horizontal = 20.dp, vertical = 10.dp)
                ) { Text("Atur ulang", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }
        item {
            VxLabel("Widget")
            Spacer(Modifier.height(6.dp))
            VxCard {
                val widgets = listOf(
                    Triple("4x2", "Pemutar kaca", "LiquidGlassWidgetReceiver"),
                    Triple("2x2", "Kotak blur", "AuralysBlurSquareWidgetReceiver"),
                    Triple("4x1", "Pil lebar", "LiquidGlassWideWidgetReceiver"),
                    Triple("2x3", "Foto", "PhotoWidget2x3Receiver"),
                    Triple("4x4", "Foto besar", "PhotoWidget4x4Receiver"),
                )
                widgets.forEach { (size, label, cls) ->
                    VxNavRow(title = "$size  \u2022  $label", desc = "Ketuk untuk menambahkan ke layar utama") {
                        val mgr = AppWidgetManager.getInstance(context)
                        val comp = ComponentName(context.packageName, "com.antidop.music.widget.$cls")
                        if (Build.VERSION.SDK_INT >= 26 && mgr.isRequestPinAppWidgetSupported) {
                            runCatching { mgr.requestPinAppWidget(comp, null, null) }
                                .onFailure { Toast.makeText(context, "Tidak bisa menambah widget otomatis", Toast.LENGTH_SHORT).show() }
                        } else {
                            Toast.makeText(context, "Tahan layar utama lalu pilih Widget > Antidop Musik", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NudgeButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))
            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = 20.sp) }
}

@Composable
private fun IslandPreview(style: DynamicIslandTheme, mode: DynamicIslandMode, bg: Color, accent: Color, glow: Boolean) {
    val w = when (mode) { DynamicIslandMode.KECIL -> 150.dp; DynamicIslandMode.SEDANG -> 250.dp; DynamicIslandMode.BOLA -> 64.dp }
    val h = when (mode) { DynamicIslandMode.KECIL -> 36.dp; DynamicIslandMode.SEDANG -> 72.dp; DynamicIslandMode.BOLA -> 64.dp }
    val shape = if (mode == DynamicIslandMode.BOLA) CircleShape else RoundedCornerShape(if (mode == DynamicIslandMode.SEDANG) 26.dp else 50.dp)
    val alpha = if (style == DynamicIslandTheme.LIQUID_GLASS) 0.72f else 1f
    Row(
        Modifier.size(width = w, height = h).clip(shape)
            .background(if (style == DynamicIslandTheme.SOFT) accent.copy(alpha = 0.30f) else bg.copy(alpha = alpha))
            .border(if (glow) 1.2.dp else 0.6.dp, if (glow) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.2f), shape)
            .padding(horizontal = if (mode == DynamicIslandMode.BOLA) 0.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (mode == DynamicIslandMode.BOLA) Arrangement.Center else Arrangement.Start
    ) {
        Box(Modifier.size(if (mode == DynamicIslandMode.BOLA) 40.dp else 22.dp).clip(CircleShape).background(accent.copy(alpha = 0.85f)))
        if (mode != DynamicIslandMode.BOLA) {
            Spacer(Modifier.width(8.dp))
            Column(verticalArrangement = Arrangement.Center) {
                Text("Jarak ini terlalu jauh", color = if (bg.luminanceOk()) Color.White else Color(0xFF111111), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (mode == DynamicIslandMode.SEDANG) Text("Sesi Potret \u2022 e\u00F1au", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

private fun Color.luminanceOk(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.6f
