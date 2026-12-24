package com.antidop.music.weathermap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cyclone
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class LayerMeta(
    val layer: WmLayer,
    val icon: ImageVector,
    val color: Color,
    val onColor: Color = Color.White,
)

internal val layerMetas = listOf(
    LayerMeta(WmLayer.RADAR, Icons.Rounded.WaterDrop, Color(0xFF2375FF)),
    LayerMeta(WmLayer.CUACA, Icons.Rounded.GridView, Color(0xFFFF8A00)),
    LayerMeta(WmLayer.SATELIT, Icons.Rounded.SatelliteAlt, Color(0xFF1E9BE0)),
    LayerMeta(WmLayer.ANGIN, Icons.Rounded.Air, Color(0xFF2196F3)),
    LayerMeta(WmLayer.PERINGATAN, Icons.Rounded.WarningAmber, Color(0xFFE53935)),
    LayerMeta(WmLayer.GEMPA, Icons.Rounded.Vibration, Color(0xFFD6339E)),
    LayerMeta(WmLayer.PETIR, Icons.Rounded.Bolt, Color(0xFFFFC400), onColor = Color.Black),
    LayerMeta(WmLayer.TOPAN, Icons.Rounded.Cyclone, Color(0xFFEC407A)),
)

/** Chip layer scroll horizontal di atas peta, gaya referensi. */
@Composable
internal fun LayerChips(
    selected: WmLayer,
    onSelect: (WmLayer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    // Chip aktif selalu terlihat: saat layer jauh (Petir/Topan) dipilih,
    // baris chip ikut bergeser seperti aslinya, bukan pill-nya hilang
    // di luar layar kanan.
    LaunchedEffect(selected) {
        val idx = layerMetas.indexOfFirst { it.layer == selected }
        if (idx > 0) {
            scrollState.animateScrollTo(
                with(density) { (idx * 54).dp.toPx() }.toInt()
            )
        } else {
            scrollState.animateScrollTo(0)
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        layerMetas.forEach { meta ->
            val active = meta.layer == selected
            if (active) {
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(meta.color)
                        .clickable { onSelect(meta.layer) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = meta.icon,
                        contentDescription = null,
                        tint = meta.onColor,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = meta.layer.title,
                        color = meta.onColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10151D).copy(alpha = 0.88f))
                        .border(1.5.dp, meta.color.copy(alpha = 0.9f), CircleShape)
                        .clickable { onSelect(meta.layer) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = meta.icon,
                        contentDescription = meta.layer.title,
                        tint = meta.color,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** Tombol lingkaran hitam di atas peta (refresh, gear, zoom, target). */
@Composable
internal fun RoundMapButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.72f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(19.dp),
                color = Color(0xFFFF8A00),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = Color.White,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

/**
 * Timeline scrubber strip gelap gaya referensi.
 * Radar: tick bar-chart oranye + tombol skip oranye kiri-kanan.
 * Cuaca/Angin/Petir: titik-titik oranye. Satelit: titik-titik putih.
 * [marks] = pasangan fraksi 0..1 dan label jam relatifnya.
 */
@Composable
internal fun TimelineScrubber(
    totalCount: Int,
    selectedIndex: Int,
    marks: List<Pair<Float, String>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dotColor: Color = Color(0xFFFFB74D),
    showJumpButtons: Boolean = false,
    barTicks: Boolean = false,
    barbTicks: Boolean = false,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    fun selectFromX(x: Float) {
        if (widthPx <= 0 || totalCount <= 1) return
        val fraction = (x / widthPx).coerceIn(0f, 1f)
        // Pembulatan ke frame terdekat agar scrub terasa menempel.
        onSelect(
            (fraction * (totalCount - 1) + 0.5f).toInt().coerceIn(0, totalCount - 1)
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showJumpButtons) {
            JumpButton(icon = Icons.Rounded.FastRewind, description = "Ke awal timeline") {
                if (totalCount > 0) onSelect(0)
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .onSizeChanged { widthPx = it.width }
                .pointerInput(totalCount) {
                    detectTapGestures { offset -> selectFromX(offset.x) }
                }
                .pointerInput(totalCount) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> selectFromX(offset.x) },
                        onHorizontalDrag = { change, _ -> selectFromX(change.position.x) },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
                if (totalCount <= 0) return@Canvas
                val midY = size.height / 2f
                if (!barTicks) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.22f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 2f,
                    )
                }
                val step = maxOf(1, totalCount / 72)
                var i = 0
                while (i < totalCount) {
                    val fraction = if (totalCount == 1) 0f else i.toFloat() / (totalCount - 1)
                    val x = fraction * size.width
                    if (barTicks) {
                        // Tick bar-chart seragam (tinggi tidak dikarang
                        // dari data intensitas yang tidak kita miliki).
                        drawLine(
                            color = Color(0xFFFF8A00).copy(alpha = 0.85f),
                            start = Offset(x, midY - 7f),
                            end = Offset(x, midY + 7f),
                            strokeWidth = 3f,
                        )
                    } else {
                        drawCircle(
                            color = dotColor.copy(alpha = 0.85f),
                            radius = 2.8f,
                            center = Offset(x, midY),
                        )
                        if (barbTicks) {
                            // Barb angin kecil di atas titik timeline,
                            // seperti strip Angin aslinya.
                            val top = midY - 8.dp.toPx()
                            drawLine(
                                color = dotColor.copy(alpha = 0.9f),
                                start = Offset(x, midY - 2.dp.toPx()),
                                end = Offset(x, top),
                                strokeWidth = 1.6f,
                            )
                            drawLine(
                                color = dotColor.copy(alpha = 0.9f),
                                start = Offset(x, top),
                                end = Offset(x + 4.dp.toPx(), top + 2.5.dp.toPx()),
                                strokeWidth = 1.6f,
                            )
                        }
                    }
                    i += step
                }
                val selFraction = if (totalCount == 1) {
                    0f
                } else {
                    selectedIndex.coerceIn(0, totalCount - 1).toFloat() / (totalCount - 1)
                }
                val selX = selFraction * size.width
                drawCircle(color = Color.White, radius = 8f, center = Offset(selX, midY))
                drawCircle(color = Color(0xFFFF8A00), radius = 5.5f, center = Offset(selX, midY))
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(15.dp)) {
                marks.forEach { (fraction, label) ->
                    val isNow = label == "Sekarang"
                    Text(
                        text = label,
                        color = if (isNow) Color(0xFFFFB74D) else Color.White.copy(alpha = 0.9f),
                        fontSize = 9.5.sp,
                        fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .offset(x = (maxWidth * fraction - 26.dp).coerceIn(0.dp, (maxWidth - 52.dp).coerceAtLeast(0.dp)))
                            .width(52.dp),
                    )
                }
            }
        }
        if (showJumpButtons) {
            JumpButton(icon = Icons.Rounded.FastForward, description = "Ke akhir timeline") {
                if (totalCount > 0) onSelect(totalCount - 1)
            }
        }
    }
}

@Composable
private fun JumpButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 30.dp, height = 40.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFFFF7A00))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * Legenda bawah sesuai layer (skala referensi):
 * radar segmen mm/h 1-8-64 kanan bawah, angin gradien km/h 4-30-60-90
 * kanan bawah, cuaca kategori Cerah/Berawan/Hujan/Hujan salju/Salju
 * membentang di bawah. Layer lain tanpa legenda (peringatan memakai
 * tombol ?; satelit/petir polos seperti referensi).
 */
@Composable
internal fun LayerLegend(layer: WmLayer, modifier: Modifier = Modifier) {
    when (layer) {
        WmLayer.RADAR -> SegmentedLegend(
            unit = "mm/h",
            colors = listOf(
                Color(0xFFFFFFFF), Color(0xFFB3E5FC), Color(0xFF4FC3F7),
                Color(0xFF29B6F6), Color(0xFF2EE66B), Color(0xFFF7E733),
                Color(0xFFFF8A00), Color(0xFFFF3B30), Color(0xFFD6339E),
            ),
            // Label di bawah segmen ke-2 (1), ke-5 (8), dan terakhir (64).
            labels = mapOf(1 to "1", 4 to "8", 8 to "64"),
            modifier = modifier,
        )
        WmLayer.ANGIN -> GradientLegend(
            unit = "km/h",
            colors = listOf(
                Color(0xFF29B6C8), Color(0xFF2FBF71), Color(0xFF7ED321),
                Color(0xFFF2D13D), Color(0xFFF28C28), Color(0xFFE64B35),
                Color(0xFFD6339E), Color(0xFF7B1FA2),
            ),
            labels = listOf("4", "30", "60", "90"),
            modifier = modifier,
        )
        WmLayer.CUACA -> Row(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendGroup(
                listOf(Color(0xFFFF3B30), Color(0xFFFF8A00), Color(0xFFFFCF3F)),
                "Cerah",
            )
            LegendGroup(
                listOf(Color(0xFFFFCE3A), Color(0xFFD8B25C)),
                "Berawan",
            )
            LegendGroup(
                listOf(Color(0xFF4FC3F7), Color(0xFF1E88E5), Color(0xFF0D47A1)),
                "Hujan",
            )
            LegendGroup(listOf(Color(0xFFEC407A)), "Hujan salju")
            LegendGroup(
                listOf(Color(0xFFFFFFFF), Color(0xFFB0BEC5)),
                "Salju",
            )
        }
        else -> Unit
    }
}

@Composable
private fun LegendGroup(colors: List<Color>, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            colors.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(width = 10.dp, height = 9.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color)
                )
            }
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 9.5.sp,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun SegmentedLegend(
    unit: String,
    colors: List<Color>,
    labels: Map<Int, String>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = unit,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(7.dp))
        Column {
            Row(modifier = Modifier.width(144.dp)) {
                colors.forEach { color ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(11.dp)
                            .background(color)
                    )
                }
            }
            Row(modifier = Modifier.width(144.dp).padding(top = 2.dp)) {
                colors.indices.forEach { idx ->
                    Text(
                        text = labels[idx].orEmpty(),
                        color = Color.White,
                        fontSize = 9.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun GradientLegend(
    unit: String,
    colors: List<Color>,
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = unit,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(7.dp))
        Column {
            Box(
                modifier = Modifier
                    .width(118.dp)
                    .height(11.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Brush.horizontalGradient(colors))
            )
            Row(
                modifier = Modifier.width(118.dp).padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                labels.forEach { label ->
                    Text(text = label, color = Color.White, fontSize = 9.5.sp)
                }
            }
        }
    }
}

/** Bottom bar pill gelap 5 ikon; semua tombol berfungsi. */
@Composable
internal fun WmBottomBar(
    quakeActive: Boolean,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onPinpoint: () -> Unit,
    onGlobe: () -> Unit,
    onQuake: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF11161F).copy(alpha = 0.95f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(28.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomBarIcon(Icons.Rounded.Settings, "Pengaturan", false, onSettings)
        BottomBarIcon(Icons.Rounded.Search, "Cari lokasi", false, onSearch)
        BottomBarIcon(Icons.Rounded.WbCloudy, "Prakiraan lokasi pin", false, onPinpoint)
        BottomBarIcon(Icons.Rounded.Public, "Lihat wilayah luas", false, onGlobe)
        BottomBarIcon(Icons.Rounded.Vibration, "Gempa dunia", quakeActive, onQuake)
    }
}

@Composable
private fun BottomBarIcon(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(46.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (active) Color(0xFFEC407A) else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(24.dp),
        )
    }
}
