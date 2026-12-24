package com.antidop.music.weathermap

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.Date
import java.util.Locale

internal val WmSheetBg = Color(0xFF14181F)
internal val WmSheetCard = Color(0xFF1E242E)
internal val WmTextDim = Color(0xFF9FB0BE)
internal val WmAccentBlue = Color(0xFF2375FF)

internal fun parseHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
}

private val localeId = Locale("id", "ID")

/** Format pill waktu referensi, mis. "Kam, 24 10.15". */
internal fun fmtPillTime(timeSec: Long): String =
    SimpleDateFormat("EEE, d HH.mm", localeId).format(Date(timeSec * 1000L))

/** Format pill layer Cuaca referensi, mis. "Kam, 24 10" (jam saja). */
internal fun fmtPillHour(timeSec: Long): String =
    SimpleDateFormat("EEE, d HH", localeId).format(Date(timeSec * 1000L))

internal fun fmtDateTime(timeSec: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH.mm", localeId).format(Date(timeSec * 1000L))

internal fun fmtHour(timeSec: Long): String =
    SimpleDateFormat("HH.mm", localeId).format(Date(timeSec * 1000L))

internal fun fmtDay(timeSec: Long): String =
    SimpleDateFormat("EEE, d MMM", localeId).format(Date(timeSec * 1000L))

/** Arah mata angin 16 arah gaya label Angin asli, mis. "NW". */
internal fun compass16Name(deg: Double): String {
    val dirs = listOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
    )
    val idx = (((deg % 360.0) + 360.0 + 11.25) / 22.5).toInt() % 16
    return dirs[idx]
}

/** Stempel waktu titik lintasan topan, mis. "12/25 1:00" (waktu lokal). */
internal fun fmtTrackTime(timeSec: Long): String =
    SimpleDateFormat("M/d H:mm", localeId).format(Date(timeSec * 1000L))

internal fun compassName(deg: Double): String {
    val dirs = listOf(
        "Utara", "Timur Laut", "Timur", "Tenggara",
        "Selatan", "Barat Daya", "Barat", "Barat Laut",
    )
    val idx = (((deg % 360.0) + 360.0 + 22.5) / 45.0).toInt() % 8
    return dirs[idx]
}

internal fun typhoonCategoryLabel(category: String): String {
    val gloss = when (category.uppercase(Locale.US)) {
        "TD" -> "Depresi Tropis"
        "TS" -> "Badai Tropis"
        "STS" -> "Badai Tropis Parah"
        "TY" -> "Topan"
        "STY" -> "Topan Super"
        else -> null
    }
    return if (gloss != null) "$gloss ($category)" else category
}

/** Kerangka bottom sheet gelap radius atas + handle, seperti referensi. */
@Composable
internal fun WmSheetShell(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(WmSheetBg)
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 14.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.28f))
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.CenterEnd).size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup",
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        content()
    }
}

data class QuakeFilter(val label: String, val minMagnitude: Double, val maxAgeHours: Int)

// Data gempa sumber berisi 24 jam terakhir (terverifikasi dari VM),
// jadi pilihan rentang dibatasi 6/12/24 jam agar filter selalu nyata.
internal val quakeFilters = listOf(
    QuakeFilter("1 hari, Magnitudo 2.5+", 2.5, 24),
    QuakeFilter("12 jam, Magnitudo 3.0+", 3.0, 12),
    QuakeFilter("6 jam, Magnitudo 2.5+", 2.5, 6),
    QuakeFilter("1 hari, Magnitudo 4.5+", 4.5, 24),
    QuakeFilter("1 hari, Semua magnitudo", 0.0, 24),
)

/**
 * Warna badge magnitudo mengikuti skala data sumber (terverifikasi dari
 * VM): di bawah 2.0 ungu, 2.0-2.9 sian, 3.0-3.9 hijau, 4.0-4.9 kuning,
 * 5.0 ke atas oranye. Dipakai bila warna dari data tidak ada.
 */
internal fun quakeBadgeColor(magnitude: Double): Color = when {
    magnitude >= 5.0 -> Color(0xFFFA940F)
    magnitude >= 4.0 -> Color(0xFFE8DC00)
    magnitude >= 3.0 -> Color(0xFF38E319)
    magnitude >= 2.0 -> Color(0xFF42CFD4)
    else -> Color(0xFF707DDC)
}

@Composable
internal fun QuakeSheet(
    quakes: List<QuakePoint>,
    filter: QuakeFilter,
    onFilterChange: (QuakeFilter) -> Unit,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onSelect: (QuakePoint) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    WmSheetShell(onClose = onClose, modifier = modifier) {
        Text(
            text = "Gempa Dunia",
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp),
        )
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .clickable { menuOpen = true }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = filter.label,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Pilih filter",
                    tint = Color.White.copy(alpha = 0.8f),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                quakeFilters.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            menuOpen = false
                            onFilterChange(option)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            loading -> Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = WmAccentBlue, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Memuat data gempa…", color = WmTextDim, fontSize = 14.sp)
            }
            error != null -> WmErrorRow(message = error, onRetry = onRetry)
            quakes.isEmpty() -> Text(
                text = "Tidak ada gempa pada filter ini.",
                color = WmTextDim,
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 18.dp),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 330.dp)) {
                items(quakes) { quake ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(quake) }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val badge = parseHexColor(quake.colorHex)
                            ?: quakeBadgeColor(quake.magnitude)
                        Box(
                            modifier = Modifier
                                .size(width = 46.dp, height = 32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(badge),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f", quake.magnitude),
                                color = Color.Black,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = quake.name.uppercase(localeId),
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = fmtDateTime(quake.timeSec),
                                color = Color(0xFF7EC3E8),
                                fontSize = 12.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                        )
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(Color.White.copy(alpha = 0.07f))
                    )
                }
            }
        }
        // Legenda skala magnitudo di bawah sheet (warna = skala data sumber).
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Skala M",
                color = WmTextDim,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
            )
            listOf(
                Color(0xFF707DDC) to "<2,0",
                Color(0xFF42CFD4) to "2,0+",
                Color(0xFF38E319) to "3,0+",
                Color(0xFFE8DC00) to "4,0+",
                Color(0xFFFA940F) to "5,0+",
            ).forEach { (color, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(width = 16.dp, height = 11.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(text = label, color = Color.White, fontSize = 10.5.sp)
                }
            }
        }
    }
}

@Composable
internal fun TyphoonSheet(
    typhoons: List<TyphoonPoint>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onSelect: (TyphoonPoint) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WmSheetShell(onClose = onClose, modifier = modifier) {
        Text(
            text = "Topan Tropis",
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp),
        )
        when {
            loading -> Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = WmAccentBlue, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Memuat data topan…", color = WmTextDim, fontSize = 14.sp)
            }
            error != null -> WmErrorRow(message = error, onRetry = onRetry)
            typhoons.isEmpty() -> Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Tidak ada topan aktif",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Saat ini tidak ada siklon tropis yang terpantau.",
                    color = WmTextDim,
                    fontSize = 13.sp,
                )
            }
            else -> LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(typhoons) { storm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(WmSheetCard)
                            .clickable { onSelect(storm) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TyphoonThumb(storm = storm)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = storm.name,
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = typhoonCategoryLabel(storm.category),
                                    color = Color(0xFFFFB74D),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                            Spacer(Modifier.height(5.dp))
                            val windText = storm.windKt?.let { kt ->
                                "Angin maks ${kt.toInt()} kt (${(kt * 1.852).toInt()} km/jam)"
                            }
                            val pressureText = storm.pressureMb?.let {
                                "Tekanan ${it.toInt()} mb"
                            }
                            val moveText = storm.dirDeg?.let { dir ->
                                val speed = storm.speedKmh?.let { " ${it.toInt()} km/jam" } ?: ""
                                "Bergerak ke ${compassName(dir)}$speed"
                            }
                            Text(
                                text = listOfNotNull(windText, pressureText)
                                    .joinToString("  •  "),
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = listOfNotNull(moveText)
                                    .plus("Pembaruan ${fmtDateTime(storm.timeSec)}")
                                    .joinToString("  •  "),
                                color = WmTextDim,
                                fontSize = 11.5.sp,
                            )
                            Text(
                                text = "Ketuk untuk fokus ke lokasinya di peta",
                                color = WmTextDim.copy(alpha = 0.75f),
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Thumbnail peta mini statis di lokasi topan: 4 tile basemap z5 pada
 * kuadran yang benar mengelilingi titik (tetangga kiri/atas bila titik
 * di separuh kiri/atas tile-nya, kanan/bawah bila sebaliknya) agar
 * jendela selebar satu tile yang berpusat di titik selalu utuh terisi,
 * ditint sage/teal sama
 * seperti peta utama, dengan cincin penanda warna kategori topan.
 * Tile gagal dimuat = latar teal + cincin saja (tidak mengarang peta).
 */
@Composable
internal fun TyphoonThumb(
    storm: TyphoonPoint,
    modifier: Modifier = Modifier.size(88.dp),
) {
    val zoom = 5
    val n = (1 shl zoom).toDouble()
    val fracTileX = (storm.lon + 180.0) / 360.0 * n
    val fracTileY = Slippy.mercYFraction(storm.lat) * n
    val x0 = floor(fracTileX).toInt()
    val y0 = floor(fracTileY).toInt()
    var tiles by remember(storm.lat, storm.lon) {
        mutableStateOf<Map<Pair<Int, Int>, ImageBitmap>>(emptyMap())
    }
    LaunchedEffect(storm.lat, storm.lon) {
        val loaded = withContext(Dispatchers.IO) {
            val out = HashMap<Pair<Int, Int>, ImageBitmap>()
            // Jendela thumbnail selebar 1 tile berpusat di titik: tile
            // tetangga yang dibutuhkan bergantung posisi fraksional titik
            // di dalam tile-nya, bukan selalu kanan/bawah (dx/dy 0..1).
            val dxRange = if (fracTileX - x0 < 0.5) -1..0 else 0..1
            val dyRange = if (fracTileY - y0 < 0.5) -1..0 else 0..1
            for (dy in dyRange) {
                for (dx in dxRange) {
                    if (y0 + dy !in 0 until (1 shl zoom)) continue
                    val tx = ((x0 + dx) % (1 shl zoom) + (1 shl zoom)) % (1 shl zoom)
                    val ty = y0 + dy
                    runCatching {
                        val req = Request.Builder()
                            .url(Basemap.tileUrl(zoom, tx, ty))
                            .header("User-Agent", "antidopMusic/1.0 (Android)")
                            .build()
                        WmClient.http.newCall(req).execute().use { resp ->
                            val bytes = resp.body?.bytes()
                            val bmp = bytes?.let {
                                BitmapFactory.decodeByteArray(it, 0, it.size)
                            }
                            if (bmp != null) out[(x0 + dx) to (y0 + dy)] = bmp.asImageBitmap()
                        }
                    }
                }
            }
            out
        }
        tiles = loaded
    }
    val ringColor = parseHexColor(storm.colorHex) ?: Color(0xFFFA940F)
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Basemap.background),
    ) {
        val tilePx = size.width
        for ((key, bmp) in tiles) {
            val left = size.width / 2f - ((fracTileX - key.first) * tilePx).toFloat()
            val top = size.height / 2f - ((fracTileY - key.second) * tilePx).toFloat()
            drawImage(
                image = bmp,
                dstOffset = IntOffset(floor(left).toInt(), floor(top).toInt()),
                dstSize = IntSize(ceil(tilePx).toInt() + 1, ceil(tilePx).toInt() + 1),
                colorFilter = Basemap.tintFilter,
            )
        }
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = ringColor.copy(alpha = 0.25f), radius = size.width * 0.20f, center = center)
        drawCircle(
            color = ringColor,
            radius = size.width * 0.20f,
            center = center,
            style = Stroke(width = 3f),
        )
        drawCircle(
            color = ringColor.copy(alpha = 0.85f),
            radius = size.width * 0.11f,
            center = center,
            style = Stroke(width = 2.5f),
        )
        drawCircle(color = Color.White, radius = 4f, center = center)
    }
}

@Composable
internal fun PinpointSheet(
    data: PinpointData?,
    loading: Boolean,
    error: String?,
    lat: Double,
    lon: Double,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WmSheetShell(onClose = onClose, modifier = modifier) {
        when {
            loading && data == null -> Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = WmAccentBlue, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Memuat prakiraan lokasi…", color = WmTextDim, fontSize = 14.sp)
            }
            error != null && data == null -> WmErrorRow(message = error, onRetry = onRetry)
            data != null -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Place,
                        contentDescription = null,
                        tint = Color(0xFFE53935),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = data.city,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = String.format(Locale.US, "%.4f, %.4f", lat, lon),
                            color = WmTextDim,
                            fontSize = 11.5.sp,
                        )
                    }
                    Text(
                        text = data.tempC?.let { "${Math.round(it)}°" } ?: "—",
                        color = Color.White,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PinStat(
                        label = "Kelembapan",
                        value = data.humidityPct?.let { "$it%" } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    PinStat(
                        label = "Angin",
                        value = data.windMs?.let { "${Math.round(it * 3.6)} km/jam" } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    PinStat(
                        label = "Presipitasi",
                        value = data.precipMm?.let {
                            String.format(Locale.US, "%.1f mm", it)
                        } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PinStat(
                        label = "Peluang hujan",
                        value = data.rainChanceToday?.let { "$it%" } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    PinStat(
                        label = "Tekanan udara",
                        value = data.pressureHpa?.let { "${Math.round(it)} hPa" } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.weight(1f))
                }
                if (data.hourly.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Per jam",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(data.hourly) { hour ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(WmSheetCard)
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(fmtHour(hour.timeSec), color = WmTextDim, fontSize = 11.sp)
                                Text(
                                    text = hour.tempC?.let { "${Math.round(it)}°" } ?: "—",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = hour.precipMm?.takeIf { it > 0.0 }?.let {
                                        String.format(Locale.US, "%.1f mm", it)
                                    } ?: "kering",
                                    color = if ((hour.precipMm ?: 0.0) > 0.0) {
                                        Color(0xFF64B5F6)
                                    } else {
                                        WmTextDim.copy(alpha = 0.7f)
                                    },
                                    fontSize = 10.5.sp,
                                )
                            }
                        }
                    }
                }
                if (data.daily.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Harian",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    data.daily.forEach { day ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = fmtDay(day.timeSec),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1.2f),
                            )
                            Text(
                                text = day.rainChance?.let { "Hujan $it%" } ?: "",
                                color = Color(0xFF64B5F6),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = day.precipMm?.takeIf { it > 0.0 }?.let {
                                    String.format(Locale.US, "%.0f mm", it)
                                } ?: "",
                                color = WmTextDim,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(0.8f),
                            )
                            Text(
                                text = "${day.tempMinC?.let { Math.round(it).toString() } ?: "—"}° – " +
                                    "${day.tempMaxC?.let { Math.round(it).toString() } ?: "—"}°",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().height(1.dp)
                                .background(Color.White.copy(alpha = 0.07f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(WmSheetCard)
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Text(text = label, color = WmTextDim, fontSize = 10.5.sp, maxLines = 1)
        Text(
            text = value,
            color = Color.White,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SearchSheet(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<GeoResult>,
    searching: Boolean,
    error: String?,
    onSelect: (GeoResult) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WmSheetShell(onClose = onClose, modifier = modifier) {
        Text(
            text = "Cari Lokasi",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Cari kota atau tempat…", color = WmTextDim) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = WmTextDim)
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = WmAccentBlue,
                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                focusedContainerColor = WmSheetCard,
                unfocusedContainerColor = WmSheetCard,
                cursorColor = WmAccentBlue,
            ),
        )
        Spacer(Modifier.height(10.dp))
        when {
            searching -> Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = WmAccentBlue, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Mencari…", color = WmTextDim, fontSize = 13.5.sp)
            }
            error != null -> Text(
                text = error,
                color = Color(0xFFFF8A80),
                fontSize = 13.5.sp,
                modifier = Modifier.padding(vertical = 14.dp),
            )
            query.trim().length < 2 -> Text(
                text = "Ketik minimal 2 huruf nama kota atau tempat.",
                color = WmTextDim,
                fontSize = 13.5.sp,
                modifier = Modifier.padding(vertical = 14.dp),
            )
            results.isEmpty() -> Text(
                text = "Tidak ditemukan untuk \"$query\".",
                color = WmTextDim,
                fontSize = 13.5.sp,
                modifier = Modifier.padding(vertical = 14.dp),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 330.dp)) {
                items(results) { result ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(result) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Place,
                            contentDescription = null,
                            tint = WmAccentBlue,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = result.name,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (result.fullAddress.isNotBlank()) {
                                Text(
                                    text = result.fullAddress,
                                    color = WmTextDim,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(Color.White.copy(alpha = 0.07f))
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsSheet(
    opacity: Float,
    onOpacityChange: (Float) -> Unit,
    showLegend: Boolean,
    onShowLegendChange: (Boolean) -> Unit,
    particles: Boolean,
    onParticlesChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WmSheetShell(onClose = onClose, modifier = modifier) {
        Text(
            text = "Pengaturan Peta",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Opasitas lapisan", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Seberapa pekat radar/satelit/grid di atas peta dasar",
                    color = WmTextDim,
                    fontSize = 11.5.sp,
                )
            }
            Text(
                text = "${(opacity * 100).toInt()}%",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = opacity,
            onValueChange = onOpacityChange,
            valueRange = 0.2f..1f,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFFF8A00),
                activeTrackColor = Color(0xFFFF8A00),
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
        SettingSwitchRow(
            title = "Tampilkan legenda",
            subtitle = "Skala mm/h, km/h, dan kategori cuaca",
            checked = showLegend,
            onCheckedChange = onShowLegendChange,
        )
        SettingSwitchRow(
            title = "Partikel angin",
            subtitle = "Arus partikel mengikuti arah angin pada layer Angin",
            checked = particles,
            onCheckedChange = onParticlesChange,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Tekan lama di peta untuk memindah pin dan melihat prakiraan titik itu. " +
                "Ketuk pin untuk membuka kembali prakiraannya.",
            color = WmTextDim,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Sumber data: radar, satelit, petir, peringatan, gempa, topan, " +
                "prakiraan titik & pencarian dari Weathernews; grid cuaca dan angin " +
                "dari Open-Meteo; peta dasar ${Basemap.ATTRIBUTION}.",
            color = WmTextDim.copy(alpha = 0.8f),
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = WmTextDim, fontSize = 11.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = WmAccentBlue,
                uncheckedThumbColor = Color.White.copy(alpha = 0.8f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
    }
}

@Composable
internal fun WmErrorRow(
    message: String,
    onRetry: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF3A1F22))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            color = Color(0xFFFFCDD2),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        if (onDismiss != null) {
            Text(
                text = "✕",
                color = Color(0xFFFFCDD2),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onDismiss() }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
        Text(
            text = "Coba lagi",
            color = Color(0xFFFF8A65),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onRetry() }
                .padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

/**
 * Penjelasan legenda peringatan (tombol ?): jujur mengikuti data tile
 * vektor yang sedang terlihat — warna/level/judul/area/lembaga apa
 * adanya dari tile (di zoom detail berisi peringatan BMKG), bukan
 * skala karangan. [warnings] = fitur unik dari tile yang terlihat,
 * [loaded] = tile wilayah terlihat sudah selesai dimuat.
 */
@Composable
internal fun WarningInfoCard(
    warnings: List<WarningPolygon>,
    loaded: Boolean,
    frameTimeSec: Long?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WmSheetShell(onClose = onClose, modifier = modifier) {
        Text(
            text = "Peringatan Cuaca",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Text(
            text = "Area berwarna di peta adalah wilayah peringatan cuaca aktif " +
                "dari data tile Weathernews" +
                (frameTimeSec?.let { " per ${fmtDateTime(it)}" } ?: "") +
                ". Warna dan levelnya mengikuti data sumber apa adanya; " +
                "perbesar peta untuk melihat judul dan wilayah peringatannya.",
            color = WmTextDim,
            fontSize = 12.5.sp,
        )
        Spacer(Modifier.height(10.dp))
        val detailed = warnings.filter { it.headline.isNotBlank() || it.title.isNotBlank() }
        when {
            detailed.isNotEmpty() -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                detailed.forEach { warning ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .size(width = 18.dp, height = 13.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    parseHexColor(warning.colorHex) ?: Color(0xFFF9F551)
                                )
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = warning.headline.ifBlank { warning.title },
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            val detail = listOfNotNull(
                                warning.areaName.takeIf { it.isNotBlank() },
                                warning.level?.let { "Level $it" },
                                warning.org.takeIf { it.isNotBlank() },
                            ).joinToString("  •  ")
                            if (detail.isNotBlank()) {
                                Text(text = detail, color = WmTextDim, fontSize = 11.5.sp)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(Color.White.copy(alpha = 0.07f))
                    )
                }
            }
            warnings.isNotEmpty() -> {
                val levels = warnings.mapNotNull { it.level }.distinct().sorted()
                Text(
                    text = "Ada area peringatan terpetakan di wilayah yang terlihat" +
                        (if (levels.isNotEmpty()) {
                            " (level ${levels.joinToString(", ")} menurut data sumber)"
                        } else {
                            ""
                        }) +
                        ". Perbesar peta sampai wilayahnya untuk membaca judul peringatannya.",
                    color = Color.White,
                    fontSize = 13.sp,
                )
            }
            loaded -> Text(
                text = "Tidak ada area peringatan terpetakan di wilayah yang " +
                    "terlihat saat ini. Itu bukan jaminan tidak ada cuaca buruk — " +
                    "tetap pantau kondisi setempat.",
                color = Color.White,
                fontSize = 13.sp,
            )
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    color = WmAccentBlue,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(9.dp))
                Text("Memuat data peringatan…", color = WmTextDim, fontSize = 13.sp)
            }
        }
    }
}
