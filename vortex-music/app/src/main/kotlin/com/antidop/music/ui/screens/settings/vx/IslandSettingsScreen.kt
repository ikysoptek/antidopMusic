package com.antidop.music.ui.screens.settings.vx

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.antidop.music.constants.DynamicIslandAccentColorKey
import com.antidop.music.constants.DynamicIslandAutoEnableOnStartKey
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class IslandPreset(val name: String, val bg: Long, val accent: Long, val blur: Int, val glow: Boolean)

private val islandPresets = listOf(
    IslandPreset("Malam", 0xFF0B0E16, 0xFF7FE3FF, 24, true),
    IslandPreset("Siang", 0xFFF2F4F8, 0xFF2563EB, 12, false),
    IslandPreset("Embun", 0xFF1B2A2F, 0xFF8EE3D0, 28, true),
    IslandPreset("Kristal", 0xFF121826, 0xFFB4C6FF, 32, true),
    IslandPreset("Senja", 0xFF2A1620, 0xFFFF9E6B, 22, true),
)

private val SwitchGreen = Color(0xFF2FD35F)

/**
 * Pengaturan Dynamic Island: bentuk compact berkelompok meniru referensi
 * (preview kapsul di atas, grup kartu kecil, baris ramping, pilihan gaya
 * mini-kapsul, sub-halaman Atur). Hanya penempatan/bentuk custom setting
 * yang berubah — kapsul/overlay dan semua preferensi yang sama tidak diubah.
 */
@Composable
fun IslandSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (enabled, setEnabled) = rememberPreference(DynamicIslandEnabledKey, false)
    val (autoEnable, setAutoEnable) = rememberPreference(DynamicIslandAutoEnableOnStartKey, false)
    val (dismissed, setDismissed) = rememberPreference(DynamicIslandDismissedKey, false)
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
    LaunchedEffect(Unit) {
        while (true) {
            hasOverlay = Settings.canDrawOverlays(context)
            delay(1000)
        }
    }

    var page by rememberSaveable { mutableStateOf("main") }
    BackHandler(enabled = page != "main") { page = "main" }

    val sizes = listOf("Kecil" to 0.8f, "Sedang" to 1.0f, "Besar" to 1.2f, "Jumbo" to 1.4f)
    val sizeValue = sizes.minByOrNull { abs(it.second - scale) }!!.second
    val sizeName = sizes.first { it.second == sizeValue }.first
    val modeName = when (mode) {
        DynamicIslandMode.KECIL -> "Kapsul"
        DynamicIslandMode.SEDANG -> "Kartu"
        DynamicIslandMode.BOLA -> "Sampul"
    }

    fun openOverlaySettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun applyPreset(p: IslandPreset) {
        setPreset(p.name)
        setBg(p.bg.toInt()); setAccent(p.accent.toInt())
        setBlur(p.blur); setGlow(p.glow)
        setDynBg(false); setDynAccent(false)
    }

    // Pilihan gaya visual (mini-kapsul) dipetakan ke preferensi yang sudah ada.
    val gayaTerpilih: String = when {
        preset.isNotEmpty() -> preset
        style == DynamicIslandTheme.NORMAL && dynBg -> "Otomatis"
        style == DynamicIslandTheme.NORMAL && Color(bgInt).luminanceOk() -> "Hitam"
        style == DynamicIslandTheme.NORMAL -> "Putih"
        style == DynamicIslandTheme.LIQUID_GLASS && blur >= 20 -> "Buram"
        style == DynamicIslandTheme.LIQUID_GLASS -> "Bening"
        style == DynamicIslandTheme.SOFT && dynBg -> "Sampul"
        else -> "Gradasi"
    }

    val preview: @Composable () -> Unit = {
        Column {
            PhoneTop {
                Box(
                    Modifier
                        .padding(top = (24 + topOffset / 4).dp)
                        .offset(x = (offsetX / 3).dp)
                        .graphicsLayer {
                            scaleX = scale; scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                ) {
                    IslandPreview(style, mode, Color(bgInt), Color(accentInt), glow)
                }
            }
            Text(
                "Ketuk kapsul untuk membuka kartu",
                color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }
    }

    val title = when (page) {
        "color" -> "Warna dan cahaya"
        "capsule" -> "Kapsul"
        "card" -> "Kartu"
        "cover" -> "Sampul"
        "place" -> "Letak dan ukuran"
        "touch" -> "Sentuhan"
        "widget" -> "Widget"
        else -> "Dynamic Island dan widget"
    }

    // key(page): tiap halaman punya posisi gulir sendiri.
    key(page) {
        VxPage(
            title = title,
            subtitle = null,
            onBack = { if (page == "main") navController.navigateUp() else page = "main" },
        ) {
            when (page) {
                "main" -> {
                    item { preview() }
                    item {
                        VxCard {
                            CompactToggleRow(
                                Icons.Rounded.MusicNote, "Dynamic Island",
                                "Lagu tampil di atas aplikasi lain", enabled,
                            ) { v -> setEnabled(v); if (v) setDismissed(false) }
                            DividerLine()
                            CompactToggleRow(
                                null, "Aktifkan manual",
                                "Tetap tampil saat musik di-pause", enabled,
                            ) { v -> setEnabled(v); if (v) setDismissed(false) }
                            DividerLine()
                            CompactToggleRow(
                                null, "Otomatis saat memutar musik",
                                "Muncul otomatis saat musik diputar", autoEnable,
                            ) { v -> setAutoEnable(v); if (v) setDismissed(false) }
                            DividerLine()
                            SettingRow(
                                Icons.Rounded.Visibility, "Izin Android",
                                if (hasOverlay) "Diberikan" else "Belum",
                            ) { openOverlaySettings() }
                            if (dismissed) {
                                DividerLine()
                                SettingRow(
                                    Icons.Rounded.VisibilityOff, "Dynamic Island disembunyikan",
                                    "Munculkan", chevron = false,
                                ) { setDismissed(false) }
                            }
                        }
                    }
                    item {
                        GroupLabel("Gaya")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            MiniGroupLabel("Polos")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MiniCapsuleChoice(
                                    "Hitam", Color(0xFF0B0B0F), Color(0xFF7FE3FF),
                                    gayaTerpilih == "Hitam", Modifier.weight(1f),
                                ) {
                                    setPreset(""); setStyle(DynamicIslandTheme.NORMAL)
                                    setBg(0xFF0B0B0F.toInt()); setAccent(0xFFEDEDF2.toInt())
                                    setDynBg(false); setDynAccent(false)
                                }
                                MiniCapsuleChoice(
                                    "Putih", Color(0xFFF2F4F8), Color(0xFF2563EB),
                                    gayaTerpilih == "Putih", Modifier.weight(1f),
                                ) {
                                    setPreset(""); setStyle(DynamicIslandTheme.NORMAL)
                                    setBg(0xFFF2F4F8.toInt()); setAccent(0xFF2563EB.toInt())
                                    setDynBg(false); setDynAccent(false)
                                }
                                MiniCapsuleChoice(
                                    "Otomatis", Color(0xFF23232B), Color(0xFFEDEDF2),
                                    gayaTerpilih == "Otomatis", Modifier.weight(1f),
                                ) {
                                    setPreset(""); setStyle(DynamicIslandTheme.NORMAL)
                                    setDynBg(true); setDynAccent(true)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            MiniGroupLabel("Kaca")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MiniCapsuleChoice(
                                    "Buram", Color(0xFF1B2A2F), Color(0xFF8EE3D0),
                                    gayaTerpilih == "Buram", Modifier.weight(1f),
                                ) {
                                    setPreset(""); setStyle(DynamicIslandTheme.LIQUID_GLASS); setBlur(32)
                                }
                                MiniCapsuleChoice(
                                    "Bening", Color(0xFF2A3440), Color(0xFFB4C6FF),
                                    gayaTerpilih == "Bening", Modifier.weight(1f),
                                ) {
                                    setPreset(""); setStyle(DynamicIslandTheme.LIQUID_GLASS); setBlur(8)
                                }
                                Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(12.dp))
                            MiniGroupLabel("Warna")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MiniCapsuleChoice(
                                    "Sampul", Color(0xFF3A2430), Color(0xFFFF9E6B),
                                    gayaTerpilih == "Sampul", Modifier.weight(1f),
                                ) {
                                    setPreset(""); setStyle(DynamicIslandTheme.SOFT)
                                    setDynBg(true); setDynAccent(true)
                                }
                                MiniCapsuleChoice(
                                    "Gradasi", Color(0xFF2A1620), Color(0xFF7FE3FF),
                                    gayaTerpilih == "Gradasi", Modifier.weight(1f),
                                    gradient = true,
                                ) {
                                    setPreset(""); setStyle(DynamicIslandTheme.SOFT)
                                    setBg(0xFF2A1620.toInt()); setAccent(0xFF7FE3FF.toInt())
                                    setDynBg(false); setDynAccent(false); setGlow(true)
                                }
                                Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(12.dp))
                            MiniGroupLabel("Siap pakai")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                islandPresets.forEach { p ->
                                    MiniCapsuleChoice(
                                        p.name, Color(p.bg), Color(p.accent),
                                        gayaTerpilih == p.name, Modifier.weight(1f),
                                    ) { applyPreset(p) }
                                }
                            }
                        }
                    }
                    item {
                        GroupLabel("Atur")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            SettingRow(Icons.Rounded.Palette, "Warna dan cahaya") { page = "color" }
                            DividerLine()
                            SettingRow(Icons.Rounded.Style, "Kapsul", modeName) { page = "capsule" }
                            DividerLine()
                            SettingRow(Icons.Rounded.ViewAgenda, "Kartu", "Kartu") { page = "card" }
                            DividerLine()
                            SettingRow(Icons.Rounded.Album, "Sampul", "Berputar") { page = "cover" }
                            DividerLine()
                            SettingRow(Icons.Rounded.OpenWith, "Letak dan ukuran", sizeName) { page = "place" }
                            DividerLine()
                            SettingRow(Icons.Rounded.TouchApp, "Sentuhan", "Buka kartu") { page = "touch" }
                        }
                    }
                    item {
                        VxCard {
                            SettingRow(Icons.Rounded.RestartAlt, "Atur ulang Dynamic Island", chevron = false) {
                                scope.launch {
                                    context.dataStore.edit { p ->
                                        listOf(
                                            DynamicIslandThemeKey, DynamicIslandModeKey, DynamicIslandPresetKey,
                                            DynamicIslandBgColorKey, DynamicIslandAccentColorKey,
                                            DynamicIslandUseDynamicAccentKey, DynamicIslandUseDynamicBgKey,
                                            DynamicIslandBorderGlowKey, DynamicIslandBlurRadiusKey,
                                            DynamicIslandTopOffsetKey, DynamicIslandOffsetXKey,
                                            DynamicIslandScaleKey, DynamicIslandAutoEnableOnStartKey,
                                        ).forEach { k -> p.remove(k) }
                                    }
                                }
                                Toast.makeText(context, "Pengaturan Dynamic Island diatur ulang", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    item {
                        GroupLabel("Widget")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            SettingRow(Icons.Rounded.Widgets, "Tambah widget") { page = "widget" }
                        }
                    }
                    item { Watermark() }
                }
                "color" -> {
                    item { preview() }
                    item {
                        GroupLabel("Warna dan cahaya")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            CompactToggleRow(null, "Aksen otomatis ikuti sampul lagu", null, dynAccent, setDynAccent)
                            DividerLine()
                            CompactToggleRow(null, "Latar kaca ikuti warna sampul lagu", null, dynBg, setDynBg)
                            DividerLine()
                            CompactToggleRow(null, "Tepi bercahaya", null, glow, setGlow)
                        }
                    }
                    item {
                        GroupLabel("Blur kaca")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            ChipRow(
                                options = listOf("Blur Halus" to 12, "Blur Sedang" to 24, "Blur Kuat" to 40),
                                selected = listOf(12, 24, 40).minByOrNull { abs(it - blur) }!!,
                                onSelect = { setBlur(it) },
                            )
                            Spacer(Modifier.height(6.dp))
                            VxSliderRow("Blur", "$blur", blur.toFloat(), 0f..48f, onChange = { setBlur(it.toInt()) })
                        }
                    }
                    item { Watermark() }
                }
                "capsule" -> {
                    item { preview() }
                    item {
                        GroupLabel("Bentuk")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            VxSegmented(
                                options = listOf(
                                    "Kapsul" to DynamicIslandMode.KECIL,
                                    "Kartu" to DynamicIslandMode.SEDANG,
                                    "Sampul" to DynamicIslandMode.BOLA,
                                ),
                                selected = mode, onSelect = setMode,
                            )
                            Text(
                                "Kapsul: ringkas. Kartu: judul, lirik, dan kontrol. Sampul: bola dengan cover.",
                                color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                    item {
                        GroupLabel("Ukuran")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            ChipRow(options = sizes, selected = sizeValue, onSelect = { setScale(it) })
                        }
                    }
                    item { Watermark() }
                }
                "card" -> {
                    item {
                        Column {
                            PhoneTop {
                                Box(Modifier.padding(top = 22.dp)) {
                                    IslandPreview(style, DynamicIslandMode.SEDANG, Color(bgInt), Color(accentInt), glow)
                                }
                            }
                            Text(
                                "Pratinjau kartu",
                                color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
                                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                            )
                        }
                    }
                    item {
                        GroupLabel("Bentuk")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            MiniGroupLabel("Susunan")
                            VxSegmented(
                                options = listOf(
                                    "Kartu" to DynamicIslandMode.SEDANG,
                                    "Baris" to DynamicIslandMode.KECIL,
                                ),
                                selected = if (mode == DynamicIslandMode.BOLA) DynamicIslandMode.SEDANG else mode,
                                onSelect = setMode,
                            )
                            Spacer(Modifier.height(10.dp))
                            VxSliderRow(
                                "Lebar", "${(250f * scale).roundToInt()} dp",
                                (250f * scale), 200f..350f,
                                onChange = { setScale((it / 250f).coerceIn(0.8f, 1.4f)) },
                            )
                            MiniGroupLabel("Sudut / ukuran")
                            ChipRow(options = sizes, selected = sizeValue, onSelect = { setScale(it) })
                        }
                    }
                    item {
                        GroupLabel("Yang tampil")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            CompactToggleRow(null, "Aksen dari sampul", "Warna aksen mengikuti cover lagu", dynAccent, setDynAccent)
                            DividerLine()
                            CompactToggleRow(null, "Latar dari sampul", "Warna latar mengikuti cover lagu", dynBg, setDynBg)
                            DividerLine()
                            CompactToggleRow(null, "Tepi bercahaya", null, glow, setGlow)
                        }
                    }
                    item {
                        GroupLabel("Ukuran")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            VxSliderRow(
                                "Sampul", "${(40f * scale).roundToInt()} dp",
                                (40f * scale), 32f..56f,
                                onChange = { setScale((it / 40f).coerceIn(0.8f, 1.4f)) },
                            )
                            VxSliderRow(
                                "Teks", "${(scale * 100).roundToInt()}%",
                                scale * 100f, 80f..140f,
                                onChange = { setScale((it / 100f).coerceIn(0.8f, 1.4f)) },
                            )
                        }
                    }
                    item { Watermark() }
                }
                "cover" -> {
                    item { preview() }
                    item {
                        GroupLabel("Sampul")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            VxSegmented(
                                options = listOf(
                                    "Kapsul" to DynamicIslandMode.KECIL,
                                    "Kartu" to DynamicIslandMode.SEDANG,
                                    "Sampul" to DynamicIslandMode.BOLA,
                                ),
                                selected = mode, onSelect = setMode,
                            )
                            Text(
                                "Mode Sampul menampilkan bola cover yang berputar mengikuti lagu.",
                                color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            CompactToggleRow(null, "Aksen otomatis ikuti sampul lagu", null, dynAccent, setDynAccent)
                            DividerLine()
                            CompactToggleRow(null, "Latar kaca ikuti warna sampul lagu", null, dynBg, setDynBg)
                        }
                    }
                    item { Watermark() }
                }
                "place" -> {
                    item {
                        Text(
                            "Seret kapsul ke tempatnya",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                    item {
                        PlacementBoard(
                            offsetX = offsetX, topOffset = topOffset, scale = scale,
                            onMove = { x, y -> setOffsetX(x); setTop(y) },
                        )
                    }
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        ) {
                            NudgeButton("\u2039") { setOffsetX((offsetX - 4).coerceIn(-160, 160)) }
                            NudgeButton("\u2227") { setTop((topOffset - 4).coerceIn(0, 120)) }
                            NudgeButton("\u2228") { setTop((topOffset + 4).coerceIn(0, 120)) }
                            NudgeButton("\u203A") { setOffsetX((offsetX + 4).coerceIn(-160, 160)) }
                        }
                    }
                    item {
                        VxCard {
                            VxSliderRow("Jarak dari atas", "$topOffset dp", topOffset.toFloat(), 0f..120f, onChange = { setTop(it.toInt()) })
                            Spacer(Modifier.height(6.dp))
                            MiniGroupLabel("Ukuran")
                            ChipRow(options = sizes, selected = sizeValue, onSelect = { setScale(it) })
                            Spacer(Modifier.height(8.dp))
                            SettingRow(Icons.Rounded.PhoneAndroid, "Taruh di kamera depan", chevron = false) {
                                setOffsetX(0); setTop(0)
                                Toast.makeText(context, "Kapsul ditaruh di dekat kamera depan", Toast.LENGTH_SHORT).show()
                            }
                            DividerLine()
                            SettingRow(Icons.Rounded.MyLocation, "Kembali ke tengah", chevron = false) { setOffsetX(0) }
                        }
                    }
                    item {
                        Text(
                            "Posisi mendatar disimpan terpisah. Kapsul berhenti tepat di bawah bilah status, supaya bisa disentuh.",
                            color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                    item { Watermark() }
                }
                "touch" -> {
                    item { preview() }
                    item {
                        GroupLabel("Sentuhan")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            SettingRow(Icons.Rounded.TouchApp, "Ketuk kapsul", "Buka kartu", chevron = false) {
                                Toast.makeText(context, "Ketuk kapsul untuk membuka kartu", Toast.LENGTH_SHORT).show()
                            }
                            DividerLine()
                            SettingRow(Icons.Rounded.OpenWith, "Seret kapsul", "Pindah posisi") { page = "place" }
                            DividerLine()
                            if (dismissed) {
                                SettingRow(Icons.Rounded.Visibility, "Dynamic Island disembunyikan", "Munculkan", chevron = false) {
                                    setDismissed(false)
                                }
                            } else {
                                SettingRow(Icons.Rounded.VisibilityOff, "Sembunyikan kapsul", chevron = false) {
                                    setDismissed(true)
                                }
                            }
                        }
                    }
                    item { Watermark() }
                }
                "widget" -> {
                    item {
                        GroupLabel("Widget")
                        Spacer(Modifier.height(6.dp))
                        VxCard {
                            val widgets = listOf(
                                Triple("4x2", "Pemutar kaca", "LiquidGlassWidgetReceiver"),
                                Triple("2x2", "Kotak blur", "AuralysBlurSquareWidgetReceiver"),
                                Triple("4x1", "Pil lebar", "LiquidGlassWideWidgetReceiver"),
                                Triple("2x3", "Foto", "PhotoWidget2x3Receiver"),
                                Triple("4x4", "Foto besar", "PhotoWidget4x4Receiver"),
                            )
                            widgets.forEachIndexed { index, (size, label, cls) ->
                                if (index > 0) DividerLine()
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
                    item { Watermark() }
                }
            }
        }
    }
}

/** Label grup kecil di atas kartu, seperti referensi. */
@Composable
private fun GroupLabel(text: String) {
    Text(
        text, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp,
        fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun MiniGroupLabel(text: String) {
    Text(
        text, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun DividerLine() {
    Box(
        Modifier.fillMaxWidth().padding(start = 38.dp).height(0.8.dp)
            .background(Color.White.copy(alpha = 0.08f))
    )
}

@Composable
private fun Watermark() {
    Text(
        "Antidop Music",
        color = Color.White.copy(alpha = 0.35f), fontSize = 13.sp,
        fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    )
}

/** Switch hijau compact seperti referensi. */
@Composable
private fun CompactSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.size(width = 48.dp, height = 28.dp).clip(CircleShape)
            .background(if (checked) SwitchGreen else Color.White.copy(alpha = 0.16f))
            .clickable { onChange(!checked) }
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun CompactToggleRow(
    icon: ImageVector?,
    title: String,
    desc: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            RowIcon(icon)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            if (desc != null) {
                Text(desc, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, lineHeight = 15.sp)
            }
        }
        CompactSwitch(checked, onChange)
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Box(
        Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(Color.White.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** Pilihan gaya berbentuk mini-kapsul dengan tanda centang, seperti referensi. */
@Composable
private fun MiniCapsuleChoice(
    label: String,
    bg: Color,
    accent: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    gradient: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Row(
                Modifier.fillMaxWidth().height(26.dp).clip(CircleShape)
                    .background(
                        if (gradient) Brush.horizontalGradient(listOf(bg, accent.copy(alpha = 0.65f)))
                        else Brush.horizontalGradient(listOf(bg, bg))
                    )
                    .border(
                        if (selected) 1.6.dp else 0.8.dp,
                        if (selected) Color.White else Color.White.copy(alpha = 0.22f),
                        CircleShape,
                    )
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(accent.copy(alpha = 0.9f)))
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(7, 12, 9).forEach { h ->
                        Box(
                            Modifier.size(width = 2.5.dp, height = h.dp).clip(CircleShape)
                                .background(if (bg.luminanceOk()) Color.White.copy(alpha = 0.85f) else Color(0xFF333333))
                        )
                    }
                }
            }
            if (selected) {
                Box(
                    Modifier.offset(x = 4.dp, y = (-5).dp).size(16.dp).clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Check, contentDescription = "Terpilih",
                        tint = Color.Black, modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            label, color = Color.White.copy(alpha = if (selected) 1f else 0.75f),
            fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** Baris chip pill untuk pilihan ukuran/blur. */
@Composable
private fun <T> ChipRow(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (label, value) ->
            val sel = value == selected
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .background(if (sel) Color.White.copy(alpha = 0.24f) else Color.Transparent)
                    .clickable { onSelect(value) }.padding(vertical = 8.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, color = Color.White.copy(alpha = if (sel) 1f else 0.68f),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
        }
    }
}

/** Bagian atas ponsel mini: baterai, kamera, lalu kapsul. */
@Composable
private fun PhoneTop(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF15212B)),
        contentAlignment = Alignment.TopCenter,
    ) {
        PhoneStatus()
        content()
    }
}

@Composable
private fun PhoneStatus() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Box(Modifier.size(width = 8.dp, height = 3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.6f)))
            }
        }
        Box(Modifier.align(Alignment.Center).size(10.dp).clip(CircleShape).background(Color.Black))
        Box(
            Modifier.align(Alignment.CenterEnd).size(width = 16.dp, height = 8.dp)
                .clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.6f))
        )
    }
}

/** Layar ponsel mini tempat kapsul diseret. */
@Composable
private fun PlacementBoard(
    offsetX: Int,
    topOffset: Int,
    scale: Float,
    onMove: (Int, Int) -> Unit,
) {
    val currentX by rememberUpdatedState(offsetX)
    val currentY by rememberUpdatedState(topOffset)
    val move by rememberUpdatedState(onMove)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(230.dp).height(380.dp).clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF15212B))
                .pointerInput(Unit) {
                    var x = 0f
                    var y = 0f
                    detectDragGestures(
                        onDragStart = { x = currentX.toFloat(); y = currentY.toFloat() },
                    ) { change, drag ->
                        change.consume()
                        x = (x + drag.x / density * 2f).coerceIn(-160f, 160f)
                        y = (y + drag.y / density).coerceIn(0f, 120f)
                        move(x.toInt(), y.toInt())
                    }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.width(1.dp).height(380.dp).background(Color.White.copy(alpha = 0.10f)))
            PhoneStatus()
            Box(
                Modifier.padding(top = (26 + topOffset).dp)
                    .offset(x = (offsetX / 2).dp)
                    .size(width = (80f * scale).dp, height = (22f * scale).dp)
                    .clip(CircleShape).background(Color.Black)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            )
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    value: String? = null,
    chevron: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(10.dp))
        Text(
            title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f), maxLines = 1,
        )
        if (value != null) Text(value, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, maxLines = 1)
        if (chevron) Text("  \u203A", color = Color.White.copy(alpha = 0.55f), fontSize = 20.sp)
    }
}

@Composable
private fun NudgeButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))
            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 20.sp) }
}

@Composable
private fun IslandPreview(style: DynamicIslandTheme, mode: DynamicIslandMode, bg: Color, accent: Color, glow: Boolean) {
    val w = when (mode) { DynamicIslandMode.KECIL -> 150.dp; DynamicIslandMode.SEDANG -> 250.dp; DynamicIslandMode.BOLA -> 64.dp }
    val h = when (mode) { DynamicIslandMode.KECIL -> 36.dp; DynamicIslandMode.SEDANG -> 72.dp; DynamicIslandMode.BOLA -> 64.dp }
    val shape = if (mode == DynamicIslandMode.BOLA) CircleShape else RoundedCornerShape(if (mode == DynamicIslandMode.SEDANG) 26.dp else 50.dp)
    val alpha = if (style == DynamicIslandTheme.LIQUID_GLASS) 0.72f else 1f
    val onBg = if (bg.luminanceOk()) Color.White else Color(0xFF111111)
    Row(
        Modifier.size(width = w, height = h).clip(shape)
            .background(if (style == DynamicIslandTheme.SOFT) accent.copy(alpha = 0.30f) else bg.copy(alpha = alpha))
            .border(if (glow) 1.2.dp else 0.6.dp, if (glow) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.2f), shape)
            .padding(horizontal = if (mode == DynamicIslandMode.BOLA) 0.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (mode == DynamicIslandMode.BOLA) Arrangement.Center else Arrangement.Start,
    ) {
        Box(Modifier.size(if (mode == DynamicIslandMode.BOLA) 40.dp else 22.dp).clip(CircleShape).background(accent.copy(alpha = 0.85f)))
        if (mode != DynamicIslandMode.BOLA) {
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text("Lagu contoh", color = onBg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (mode == DynamicIslandMode.SEDANG) {
                    Text("Penyanyi \u2022 lirik berjalan", color = onBg.copy(alpha = 0.6f), fontSize = 10.sp, maxLines = 1)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(8, 14, 10, 16).forEach { barH ->
                    Box(
                        Modifier.size(width = 2.5.dp, height = barH.dp).clip(CircleShape)
                            .background(accent.copy(alpha = 0.9f))
                    )
                }
            }
        }
    }
}

private fun Color.luminanceOk(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.6f
