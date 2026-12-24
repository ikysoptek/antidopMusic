package com.antidop.music.weathermap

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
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

internal fun fmtDateTime(timeSec: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH.mm", localeId).format(Date(timeSec * 1000L))

internal fun fmtHour(timeSec: Long): String =
    SimpleDateFormat("HH.mm", localeId).format(Date(timeSec * 1000L))

internal fun fmtDay(timeSec: Long): String =
    SimpleDateFormat("EEE, d MMM", localeId).format(Date(timeSec * 1000L))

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

internal val quakeFilters = listOf(
    QuakeFilter("1 hari, Magnitudo 2.5+", 2.5, 24),
    QuakeFilter("1 hari, Magnitudo 4.5+", 4.5, 24),
    QuakeFilter("6 jam, Magnitudo 2.5+", 2.5, 6),
    QuakeFilter("1 hari, Semua magnitudo", 0.0, 24),
)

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
                        val badge = parseHexColor(quake.colorHex) ?: when {
                            quake.magnitude >= 4.5 -> Color(0xFFFF7043)
                            quake.magnitude >= 3.0 -> Color(0xFF38E319)
                            quake.magnitude >= 2.5 -> Color(0xFF42CFD4)
                            else -> Color(0xFF707DDC)
                        }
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
            else -> LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(typhoons) { storm ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(WmSheetCard)
                            .clickable { onSelect(storm) }
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(storm.colorHex) ?: Color(0xFFFA940F))
                            )
                            Spacer(Modifier.width(9.dp))
                            Text(
                                text = storm.name,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = typhoonCategoryLabel(storm.category),
                                color = Color(0xFFFFB74D),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        val windText = storm.windKt?.let { kt ->
                            "Angin maks ${kt.toInt()} kt (${(kt * 1.852).toInt()} km/jam)"
                        }
                        val pressureText = storm.pressureMb?.let { "Tekanan ${it.toInt()} mb" }
                        val moveText = storm.dirDeg?.let { dir ->
                            val speed = storm.speedKmh?.let { " ${it.toInt()} km/jam" } ?: ""
                            "Bergerak ke ${compassName(dir)}$speed"
                        }
                        Text(
                            text = listOfNotNull(windText, pressureText, moveText).joinToString("  •  "),
                            color = WmTextDim,
                            fontSize = 12.5.sp,
                        )
                        Text(
                            text = "Pembaruan ${fmtDateTime(storm.timeSec)} — ketuk untuk melihat di peta",
                            color = WmTextDim.copy(alpha = 0.75f),
                            fontSize = 11.5.sp,
                        )
                    }
                }
            }
        }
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
internal fun WmErrorRow(message: String, onRetry: () -> Unit) {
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
