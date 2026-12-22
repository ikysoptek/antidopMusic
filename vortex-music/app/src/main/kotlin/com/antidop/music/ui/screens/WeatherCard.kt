package com.antidop.music.ui.screens

import androidx.lifecycle.repeatOnLifecycle
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class WeatherKind { SUN, NIGHT, PARTLY, CLOUD, FOG, RAIN, STORM, SNOW }

data class WeatherInfo(
    val tempC: Float,
    val kind: WeatherKind,
    val label: String,
    val city: String,
    val windKmh: Float,
    val precipMm: Float,
)

/** Cuaca sesuai lokasi perangkat (Open-Meteo, tanpa API key). Lokasi: GPS/jaringan; cadangan: perkiraan dari IP. */
object WeatherRepository {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
    @Volatile private var cache: Pair<Long, WeatherInfo>? = null

    fun hasLocationPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun deviceLocation(context: Context): Triple<Double, Double, String?>? {
        if (!hasLocationPermission(context)) return null
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            var fresh: android.location.Location? = null
            if (android.os.Build.VERSION.SDK_INT >= 30) runCatching {
                val latch = java.util.concurrent.CountDownLatch(1)
                lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, { it.run() }) {
                    fresh = it
                    latch.countDown()
                }
                latch.await(4, java.util.concurrent.TimeUnit.SECONDS)
            }
            val loc = fresh ?: listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time } ?: return null
            @Suppress("DEPRECATION")
            val name = runCatching {
                Geocoder(context, Locale("id", "ID")).getFromLocation(loc.latitude, loc.longitude, 1)
                    ?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
            }.getOrNull()
            Triple(loc.latitude, loc.longitude, name)
        }.getOrNull()
    }

    private fun ipLocation(): Triple<Double, Double, String?>? = runCatching {
        http.newCall(Request.Builder().url("https://ipwho.is/").build()).execute().use { r ->
            val j = JSONObject(r.body?.string().orEmpty())
            if (!j.optBoolean("success", true)) return null
            Triple(j.getDouble("latitude"), j.getDouble("longitude"), j.optString("city").ifBlank { null })
        }
    }.getOrNull()

    private fun label(code: Int, day: Boolean): Pair<WeatherKind, String> = when (code) {
        0 -> if (day) WeatherKind.SUN to "Cerah" else WeatherKind.NIGHT to "Cerah"
        1, 2 -> if (day) WeatherKind.PARTLY to "Cerah berawan" else WeatherKind.NIGHT to "Berawan tipis"
        3 -> WeatherKind.CLOUD to "Berawan"
        45, 48 -> WeatherKind.FOG to "Berkabut"
        51, 53, 55, 56, 57 -> WeatherKind.RAIN to "Gerimis"
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherKind.RAIN to "Hujan"
        71, 73, 75, 77, 85, 86 -> WeatherKind.SNOW to "Salju"
        95, 96, 99 -> WeatherKind.STORM to "Badai petir"
        else -> WeatherKind.CLOUD to "Berawan"
    }

    suspend fun load(context: Context): WeatherInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cache?.let { if (now - it.first < 3 * 60_000L) return@withContext it.second }
        val loc = deviceLocation(context) ?: ipLocation() ?: return@withContext null
        runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=${loc.first}&longitude=${loc.second}" +
                "&current=temperature_2m,weather_code,is_day,wind_speed_10m,precipitation&timezone=auto"
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val c = JSONObject(r.body?.string().orEmpty()).getJSONObject("current")
                val (kind, text) = label(c.getInt("weather_code"), c.optInt("is_day", 1) == 1)
                val info = WeatherInfo(
                    tempC = c.getDouble("temperature_2m").toFloat(),
                    kind = kind,
                    label = text,
                    city = loc.third ?: "Lokasimu",
                    windKmh = c.optDouble("wind_speed_10m", 0.0).toFloat(),
                    precipMm = c.optDouble("precipitation", 0.0).toFloat(),
                )
                cache = now to info
                info
            }
        }.getOrNull()
    }
}

@Composable
fun WeatherCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var askedPermission by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reloadKey++ }
    LaunchedEffect(Unit) {
        if (!WeatherRepository.hasLocationPermission(context) && !askedPermission) {
            askedPermission = true
            runCatching { launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
        }
    }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val info by produceState<WeatherInfo?>(initialValue = null, reloadKey) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                WeatherRepository.load(context)?.let { value = it }
                kotlinx.coroutines.delay(60_000L)
            }
        }
    }
    val w = info ?: return

    val colors = when (w.kind) {
        WeatherKind.SUN -> listOf(Color(0xFF3A2A0E), Color(0xFF1A1408))
        WeatherKind.PARTLY -> listOf(Color(0xFF2B2A3A), Color(0xFF14151F))
        WeatherKind.NIGHT -> listOf(Color(0xFF111A3A), Color(0xFF080B1A))
        WeatherKind.CLOUD -> listOf(Color(0xFF262B35), Color(0xFF12151B))
        WeatherKind.FOG -> listOf(Color(0xFF2A2F36), Color(0xFF15181D))
        WeatherKind.RAIN -> listOf(Color(0xFF16263A), Color(0xFF0A1220))
        WeatherKind.STORM -> listOf(Color(0xFF241A38), Color(0xFF0C0A18))
        WeatherKind.SNOW -> listOf(Color(0xFF22303F), Color(0xFF111923))
    }
    // waktu terus berjalan (tidak di-reset) supaya gerakan tidak loncat
    val t by produceState(0f) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { value = (it - start) / 9_000_000_000f }
    }

    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(colors))
    ) {
        Canvas(Modifier.fillMaxSize()) { drawAtmosphere(w.kind, t) }
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(132.dp)) { drawWeather(w.kind, t) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(w.city, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Row(verticalAlignment = Alignment.Top) {
                    Text("${w.tempC.toInt()}", color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.ExtraBold)
                    Text("°", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                }
                Text(w.label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ───────────────────────── animasi ─────────────────────────

private fun DrawScope.cloud(cx: Float, cy: Float, s: Float, color: Color) {
    drawCircle(color, s * 0.30f, Offset(cx - s * 0.28f, cy + s * 0.05f))
    drawCircle(color, s * 0.40f, Offset(cx + s * 0.02f, cy - s * 0.10f))
    drawCircle(color, s * 0.28f, Offset(cx + s * 0.34f, cy + s * 0.08f))
    drawRoundRect(color, Offset(cx - s * 0.56f, cy + s * 0.05f), Size(s * 1.18f, s * 0.33f),
        androidx.compose.ui.geometry.CornerRadius(s * 0.16f))
}

private fun DrawScope.sun(cx: Float, cy: Float, r: Float, t: Float) {
    val pulse = 1f + 0.06f * sin(t * 2f * PI.toFloat() * 3f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0x66FFC83D), Color.Transparent), Offset(cx, cy), r * 2.3f * pulse),
        r * 2.3f * pulse, Offset(cx, cy)
    )
    rotate(t * 360f, Offset(cx, cy)) {
        for (i in 0 until 12) {
            val a = (i * 30f) * PI.toFloat() / 180f
            val len = if (i % 2 == 0) r * 0.62f else r * 0.40f
            val r1 = r * 1.28f
            drawLine(
                Color(0xFFFFC83D), Offset(cx + cos(a) * r1, cy + sin(a) * r1),
                Offset(cx + cos(a) * (r1 + len), cy + sin(a) * (r1 + len)),
                strokeWidth = r * 0.16f, cap = StrokeCap.Round
            )
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFA81F)), Offset(cx - r * .25f, cy - r * .25f), r * 1.4f), r, Offset(cx, cy))
}

private fun DrawScope.rain(t: Float, cx: Float, top: Float, bottom: Float, count: Int, color: Color) {
    for (i in 0 until count) {
        val ph = ((t * 3f + i * 0.137f) % 1f)
        val x = cx - size.width * 0.30f + (i % 7) * size.width * 0.10f + (i / 7) * size.width * 0.04f
        val y = top + (bottom - top) * ph
        drawLine(color.copy(alpha = (1f - ph) * 0.9f), Offset(x, y), Offset(x - 4f, y + size.height * 0.07f),
            strokeWidth = size.width * 0.018f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.puddle(t: Float) {
    val cx = size.width / 2f
    val y = size.height * 0.93f
    drawOval(Color(0x3358A6FF), Offset(cx - size.width * 0.34f, y - size.height * 0.03f), Size(size.width * 0.68f, size.height * 0.06f))
    for (k in 0..1) {
        val p = (t * 3f + k * 0.5f) % 1f
        val rw = size.width * (0.06f + 0.26f * p)
        drawOval(Color(0xFF8CC8FF).copy(alpha = (1f - p) * 0.8f), Offset(cx - rw, y - rw * 0.16f), Size(rw * 2, rw * 0.32f),
            style = Stroke(size.width * 0.008f))
    }
}

private fun DrawScope.drawWeather(kind: WeatherKind, t: Float) {
    val w = size.width
    val h = size.height
    val tau = (2f * PI).toFloat()
    when (kind) {
        WeatherKind.SUN -> sun(w * 0.5f, h * 0.5f, w * 0.17f, t)
        WeatherKind.NIGHT -> {
            val cx = w * 0.5f; val cy = h * 0.5f; val r = w * 0.26f
            drawCircle(Brush.radialGradient(listOf(Color(0x44BBD0FF), Color.Transparent), Offset(cx, cy), r * 2.2f), r * 2.2f, Offset(cx, cy))
            val moon = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(cx - r, cy - r), Size(r * 2, r * 2)))
            }
            val cut = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(cx - r * 0.35f, cy - r * 1.1f), Size(r * 1.9f, r * 1.9f)))
            }
            val crescent = Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moon, cut)
            drawPath(crescent, Color(0xFFEAF0FF))
            for (i in 0 until 9) {
                val sx = w * (0.1f + 0.8f * ((i * 0.37f) % 1f)); val sy = h * (0.08f + 0.5f * ((i * 0.61f) % 1f))
                val tw = 0.5f + 0.5f * sin(t * tau * 2f + i)
                drawCircle(Color.White.copy(alpha = 0.3f + 0.6f * tw), w * 0.012f * (0.6f + tw), Offset(sx, sy))
            }
        }
        WeatherKind.PARTLY -> {
            sun(w * 0.38f, h * 0.38f, w * 0.13f, t)
            val dx = sin(t * tau) * w * 0.09f
            cloud(w * 0.58f + dx, h * 0.6f, w * 0.5f, Color(0xFFE6ECF5))
        }
        WeatherKind.CLOUD -> {
            cloud(w * 0.42f + sin(t * tau) * w * 0.12f, h * 0.38f, w * 0.40f, Color(0xFF9AA6B8))
            cloud(w * 0.58f - sin(t * tau) * w * 0.12f, h * 0.58f, w * 0.52f, Color(0xFFD7DEE9))
        }
        WeatherKind.FOG -> {
            for (i in 0 until 5) {
                val off = sin(t * tau + i * 1.2f) * w * 0.06f
                drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(w * 0.1f + off + (i % 2) * w * 0.06f, h * (0.22f + i * 0.13f)),
                    Size(w * 0.7f, h * 0.07f), androidx.compose.ui.geometry.CornerRadius(h * 0.04f))
            }
        }
        WeatherKind.RAIN -> {
            rain(t, w * 0.5f, h * 0.5f, h * 0.9f, 14, Color(0xFF8CC8FF))
            cloud(w * 0.5f, h * 0.36f, w * 0.52f, Color(0xFFB9C4D6))
            puddle(t)
        }
        WeatherKind.STORM -> {
            val flash = if ((t * 3f) % 1f < 0.12f) 1f else 0f
            if (flash > 0f) drawRect(Color.White.copy(alpha = 0.10f), size = size)
            rain(t, w * 0.5f, h * 0.5f, h * 0.92f, 12, Color(0xFF9DB6FF))
            cloud(w * 0.5f, h * 0.34f, w * 0.56f, Color(0xFF7B84A0))
            val bolt = Path().apply {
                moveTo(w * 0.54f, h * 0.46f); lineTo(w * 0.44f, h * 0.68f); lineTo(w * 0.52f, h * 0.68f)
                lineTo(w * 0.46f, h * 0.92f); lineTo(w * 0.64f, h * 0.60f); lineTo(w * 0.55f, h * 0.60f); close()
            }
            drawPath(bolt, Color(0xFFFFE066).copy(alpha = if (flash > 0f) 1f else 0.55f))
        }
        WeatherKind.SNOW -> {
            cloud(w * 0.5f, h * 0.34f, w * 0.5f, Color(0xFFC9D5E6))
            for (i in 0 until 16) {
                val ph = ((t * 1.5f + i * 0.0625f) % 1f)
                val x = w * (0.18f + 0.64f * ((i * 0.43f) % 1f)) + sin(ph * tau * 2f + i) * w * 0.03f
                val y = h * 0.5f + h * 0.42f * ph
                drawCircle(Color.White.copy(alpha = 1f - ph * 0.8f), w * 0.016f + (i % 3) * 1.5f, Offset(x, y))
            }
        }
    }
}


// Lapisan atmosfer di seluruh kartu
private fun DrawScope.drawAtmosphere(kind: WeatherKind, t: Float) {
    val w = size.width
    val h = size.height
    val tau = (2f * PI).toFloat()
    when (kind) {
        WeatherKind.SUN, WeatherKind.PARTLY -> {
            drawRect(Brush.radialGradient(listOf(Color(0x55FFB84D), Color.Transparent), Offset(w * 0.2f, h * 0.15f), w * 0.8f), size = size)
            // sinar diagonal yang bergeser pelan
            for (i in 0 until 4) {
                val x = ((t * 0.6f + i * 0.27f) % 1f) * w * 1.4f - w * 0.2f
                val band = Path().apply {
                    moveTo(x, 0f); lineTo(x + w * 0.10f, 0f); lineTo(x + w * 0.10f - h * 0.55f, h); lineTo(x - h * 0.55f, h); close()
                }
                drawPath(band, Color(0x14FFE9A8))
            }
            for (i in 0 until 14) {
                val px = w * ((i * 0.173f + t * 0.05f) % 1f)
                val py = h * (0.15f + 0.7f * ((i * 0.331f + sin(t * tau + i) * 0.03f) % 1f))
                drawCircle(Color(0x33FFE9A8), 1.6f + (i % 3), Offset(px, py))
            }
        }
        WeatherKind.NIGHT -> {
            for (i in 0 until 26) {
                val sx = w * ((i * 0.381f) % 1f)
                val sy = h * ((i * 0.617f) % 0.8f)
                val tw = 0.5f + 0.5f * sin(t * tau * 2f + i * 1.7f)
                drawCircle(Color.White.copy(alpha = 0.15f + 0.55f * tw), 0.8f + (i % 3) * 0.5f, Offset(sx, sy))
            }
            val ph = (t * 1.0f) % 1f
            if (ph < 0.35f) {
                val k = ph / 0.35f
                val sx = w * (0.95f - 0.5f * k); val sy = h * (0.05f + 0.35f * k)
                drawLine(Color.White.copy(alpha = 1f - k), Offset(sx, sy), Offset(sx + w * 0.10f, sy - h * 0.07f), strokeWidth = 2.2f, cap = StrokeCap.Round)
            }
        }
        WeatherKind.CLOUD -> {
            for (i in 0 until 3) {
                val x = ((t * (0.5f + i * 0.2f) + i * 0.33f) % 1.4f) * w - w * 0.2f
                drawCircle(Color(0x14FFFFFF), h * (0.22f + i * 0.04f), Offset(x, h * (0.25f + i * 0.28f)))
                drawCircle(Color(0x10FFFFFF), h * (0.30f + i * 0.03f), Offset(x + h * 0.25f, h * (0.30f + i * 0.28f)))
            }
        }
        WeatherKind.FOG -> {
            for (i in 0 until 4) {
                val off = sin(t * tau + i * 1.4f) * w * 0.08f
                drawRoundRect(Color(0x16FFFFFF), Offset(off - w * 0.1f, h * (0.12f + i * 0.22f)), Size(w * 1.2f, h * 0.12f),
                    androidx.compose.ui.geometry.CornerRadius(h * 0.06f))
            }
        }
        WeatherKind.RAIN, WeatherKind.STORM -> {
            val storm = kind == WeatherKind.STORM
            if (storm && (t * 3f) % 1f < 0.10f) drawRect(Color.White.copy(alpha = 0.16f), size = size)
            for (i in 0 until 70) {
                val speed = 2.2f + (i % 5) * 0.35f
                val ph = (t * speed * 1.3f + i * 0.0731f) % 1f
                val x = w * ((i * 0.6180339f) % 1f) + ph * w * 0.05f
                val y = -h * 0.1f + (h * 1.2f) * ph
                val len = h * (0.07f + (i % 4) * 0.02f)
                drawLine(
                    Color(0xFFBFD8FF).copy(alpha = (0.10f + (i % 4) * 0.05f)),
                    Offset(x, y), Offset(x - len * 0.22f, y + len),
                    strokeWidth = 1.2f + (i % 3) * 0.5f, cap = StrokeCap.Round
                )
            }
            // riak di dasar kartu
            for (i in 0 until 5) {
                val ph = (t * 2.4f + i * 0.2f) % 1f
                val cx = w * ((i * 0.2371f + 0.1f) % 1f)
                val rw = w * (0.012f + 0.05f * ph)
                drawOval(Color(0xFF9CC8FF).copy(alpha = (1f - ph) * 0.35f), Offset(cx - rw, h * 0.96f - rw * 0.15f), Size(rw * 2, rw * 0.3f),
                    style = Stroke(1.4f))
            }
        }
        WeatherKind.SNOW -> {
            for (i in 0 until 42) {
                val ph = (t * (0.9f + (i % 4) * 0.25f) + i * 0.0476f) % 1f
                val x = w * ((i * 0.6180339f) % 1f) + sin(ph * tau * 2f + i) * w * 0.02f
                val y = h * ph
                drawCircle(Color.White.copy(alpha = 0.25f + 0.45f * (1f - ph)), 1.4f + (i % 3), Offset(x, y))
            }
        }
    }
}
