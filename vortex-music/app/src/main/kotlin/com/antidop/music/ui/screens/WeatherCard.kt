package com.antidop.music.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

enum class WeatherKind { SUN, NIGHT, PARTLY, PARTLY_NIGHT, CLOUD, FOG, RAIN, STORM, SNOW }

data class WeatherInfo(
    val tempC: Float,
    val kind: WeatherKind,
    val label: String,
    val city: String,
    val windKmh: Float,
    val precipMm: Float,
    // is_day dari API: sumber kebenaran siang/malam adegan, bukan tebakan jam perangkat.
    val isDay: Boolean = true,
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
        // Kode 1-2 = cerah sebagian / berawan sebagian. Malam hari BUKAN NIGHT
        // (itu khusus langit cerah kode 0): awan tipisnya wajib tetap terlihat,
        // bintang hanya mengintip di celahnya.
        1, 2 -> if (day) WeatherKind.PARTLY to "Cerah berawan" else WeatherKind.PARTLY_NIGHT to "Berawan tipis"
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
                val isDay = c.optInt("is_day", 1) == 1
                val (kind, text) = label(c.getInt("weather_code"), isDay)
                val info = WeatherInfo(
                    tempC = c.getDouble("temperature_2m").toFloat(),
                    kind = kind,
                    label = text,
                    city = loc.third ?: "Lokasimu",
                    windKmh = c.optDouble("wind_speed_10m", 0.0).toFloat(),
                    precipMm = c.optDouble("precipitation", 0.0).toFloat(),
                    isDay = isDay,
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

    // Gerimis dibedakan dari hujan deras lewat label data yang sudah ada (teks tidak berubah).
    val drizzle = w.label == "Gerimis"
    val hour = remember(w.kind, w.isDay) { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val sky = remember(w.kind, hour, w.isDay) { skyColors(w.kind, hour, w.isDay) }
    val skyTop = animateColorAsState(sky.first, tween(900), label = "skyTop")
    val skyMid = animateColorAsState(sky.second, tween(900), label = "skyMid")
    val skyBottom = animateColorAsState(sky.third, tween(900), label = "skyBottom")

    // Reduced motion: pose statis elegan, tanpa loop frame.
    val reducedMotion = remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
            ) == 0f
        }.getOrDefault(false)
    }
    // Animasi hanya berjalan saat kartu benar-benar terlihat di layar.
    val screenHeightPx = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var cardVisible by remember { mutableStateOf(true) }
    var timeSec by remember { mutableFloatStateOf(2.7f) }
    LaunchedEffect(cardVisible, reducedMotion) {
        if (!cardVisible || reducedMotion) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                timeSec += dt
            }
        }
    }

    // Crossfade antar kondisi: adegan lama memudar, adegan baru masuk.
    var shownKind by remember { mutableStateOf(w.kind) }
    var prevKind by remember { mutableStateOf<WeatherKind?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(w.kind) {
        if (w.kind != shownKind) {
            prevKind = shownKind
            shownKind = w.kind
            fade.snapTo(0f)
            fade.animateTo(1f, tween(900))
            prevKind = null
        }
    }

    val assets = remember { WeatherSceneAssets() }
    val layerPaint = remember { Paint() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(26.dp))
            .onGloballyPositioned { coords ->
                val y = coords.positionInWindow().y
                val visibleNow = y + coords.size.height > 0f && y < screenHeightPx
                if (visibleNow != cardVisible) cardVisible = visibleNow
            }
    ) {
        // Satu Canvas untuk seluruh kartu: langit, atmosfer, dan ikon cuaca menyatu.
        Canvas(Modifier.fillMaxSize()) {
            val t = timeSec
            drawRect(
                Brush.linearGradient(
                    listOf(skyTop.value, skyMid.value, skyBottom.value),
                    start = Offset(0f, 0f), end = Offset(size.width * 0.7f, size.height)
                ),
                size = size
            )
            // Adegan utama (awan/matahari/bulan) di sebelah KIRI seperti
            // awal; teks lokasi/suhu/kondisi di TENGAH; awan drift
            // tambahan di KANAN (digambar drawWeatherScene) biar tidak sepi.
            val focalX = minOf(66.dp.toPx(), size.width * 0.19f)
            val prev = prevKind
            val f = fade.value
            if (prev != null && f < 1f) {
                drawSceneWithAlpha(1f - f, layerPaint) {
                    drawWeatherScene(prev, t, assets, focalX, w.windKmh, drizzle, hour, w.isDay)
                }
                drawSceneWithAlpha(f, layerPaint) {
                    drawWeatherScene(shownKind, t, assets, focalX, w.windKmh, drizzle, hour, w.isDay)
                }
            } else {
                drawWeatherScene(shownKind, t, assets, focalX, w.windKmh, drizzle, hour, w.isDay)
            }
            // Peredup halus di belakang teks tengah + vignette + kilau.
            drawRect(
                Brush.radialGradient(
                    listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.52f, size.height * 0.5f),
                    radius = size.width * 0.34f
                ),
                size = size
            )
            drawRect(
                Brush.radialGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)),
                    center = Offset(size.width * 0.72f, size.height * 0.42f),
                    radius = size.width * 0.78f
                ),
                size = size
            )
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.07f), Color.Transparent),
                    startY = 0f, endY = size.height * 0.45f
                ),
                size = size
            )
            drawRoundRect(
                Color.White.copy(alpha = 0.10f),
                topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
                cornerRadius = CornerRadius(26.dp.toPx()),
                style = Stroke(1.dp.toPx())
            )
        }
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Teks di TENGAH kartu, di antara adegan kiri dan awan drift
            // kanan; rata tengah, tidak tertutup awan utama.
            Column(
                Modifier.fillMaxWidth(0.42f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    w.city, color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.Top) {
                    Text("${w.tempC.toInt()}", color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Bold)
                    Text("°", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                }
                Text(
                    w.label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun DrawScope.drawSceneWithAlpha(alpha: Float, paint: Paint, block: DrawScope.() -> Unit) {
    if (alpha >= 0.999f) {
        block()
        return
    }
    if (alpha <= 0.001f) return
    paint.alpha = alpha
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
        block()
        canvas.restore()
    }
}

// ───────────────────────── palet & langit ─────────────────────────

private fun skyColors(kind: WeatherKind, hour: Int, isDay: Boolean): Triple<Color, Color, Color> {
    // Malam mengikuti is_day API (lokasi cuaca), jam hanya untuk nuansa senja/fajar.
    val night = !isDay || kind == WeatherKind.NIGHT || kind == WeatherKind.PARTLY_NIGHT
    val dusk = isDay && (hour in 17..18 || hour in 5..6)
    return when (kind) {
        WeatherKind.SUN -> when {
            dusk -> Triple(Color(0xFF3D3A72), Color(0xFF7A4660), Color(0xFF2A1E40))
            night -> Triple(Color(0xFF16224D), Color(0xFF0C1430), Color(0xFF05081A))
            else -> Triple(Color(0xFF2E7CD6), Color(0xFF1B4E8A), Color(0xFF0D2B52))
        }
        WeatherKind.PARTLY -> when {
            dusk -> Triple(Color(0xFF3A3E6E), Color(0xFF6E4A63), Color(0xFF241E3D))
            night -> Triple(Color(0xFF1A2750), Color(0xFF101A38), Color(0xFF070C20))
            else -> Triple(Color(0xFF35679E), Color(0xFF1E3F63), Color(0xFF101F36))
        }
        WeatherKind.NIGHT -> Triple(Color(0xFF16224D), Color(0xFF0C1430), Color(0xFF05081A))
        // Sedikit lebih terang dari malam cerah supaya siluet awan tipis terbaca.
        WeatherKind.PARTLY_NIGHT -> Triple(Color(0xFF1D2B57), Color(0xFF111C3D), Color(0xFF070D22))
        WeatherKind.CLOUD ->
            if (night) Triple(Color(0xFF232E42), Color(0xFF151D2C), Color(0xFF0A0F18))
            else Triple(Color(0xFF3D4E63), Color(0xFF263442), Color(0xFF141C26))
        WeatherKind.FOG ->
            if (night) Triple(Color(0xFF2A313B), Color(0xFF1B2029), Color(0xFF10141B))
            else Triple(Color(0xFF4A5766), Color(0xFF313B47), Color(0xFF1B222C))
        WeatherKind.RAIN ->
            if (night) Triple(Color(0xFF1B3350), Color(0xFF101F36), Color(0xFF070F1C))
            else Triple(Color(0xFF274B6E), Color(0xFF162E47), Color(0xFF0A1828))
        WeatherKind.STORM -> Triple(Color(0xFF2C2450), Color(0xFF1B1738), Color(0xFF0B091E))
        WeatherKind.SNOW ->
            if (night) Triple(Color(0xFF2A4060), Color(0xFF1A2A44), Color(0xFF0E1A2C))
            else Triple(Color(0xFF3E5A78), Color(0xFF263D57), Color(0xFF152636))
    }
}

private class CloudPalette(
    val top: Color, val mid: Color, val bottom: Color, val rim: Color
)

private fun cloudPalette(kind: WeatherKind, flash: Float = 0f, night: Boolean = false): CloudPalette {
    // Malam: awan diterangi bulan, bukan putih siang; tetap jauh lebih terang
    // dari langitnya supaya lapisan awan terbaca nyata di semua kondisi berawan.
    val base = when (kind) {
        WeatherKind.SUN, WeatherKind.PARTLY ->
            CloudPalette(Color(0xFFFFFFFF), Color(0xFFE9F1FA), Color(0xFFB7C9DE), Color(0xFFFFE9B8))
        WeatherKind.NIGHT, WeatherKind.PARTLY_NIGHT ->
            CloudPalette(Color(0xFFCEDAF2), Color(0xFF9AACCB), Color(0xFF61749C), Color(0xFFF2F6FF))
        WeatherKind.CLOUD ->
            if (night) CloudPalette(Color(0xFFB7C3D8), Color(0xFF8698B2), Color(0xFF506178), Color(0xFFE9EFFA))
            else CloudPalette(Color(0xFFF2F5F9), Color(0xFFC3CEDC), Color(0xFF8C9DB2), Color(0xFFFFFFFF))
        WeatherKind.FOG ->
            if (night) CloudPalette(Color(0xFFBFC9D6), Color(0xFF8F9BAC), Color(0xFF606C7C), Color(0xFFEDF2F8))
            else CloudPalette(Color(0xFFDCE2EA), Color(0xFFAEB9C6), Color(0xFF7E8B9B), Color(0xFFF4F7FB))
        WeatherKind.RAIN ->
            if (night) CloudPalette(Color(0xFFA9BED6), Color(0xFF748CA8), Color(0xFF465B74), Color(0xFFDCECFF))
            else CloudPalette(Color(0xFFD9E4F0), Color(0xFFA9BCD2), Color(0xFF6E8299), Color(0xFFDFF0FF))
        WeatherKind.STORM ->
            CloudPalette(Color(0xFF8B93AD), Color(0xFF5D6580), Color(0xFF343C55), Color(0xFFC9BFFF))
        WeatherKind.SNOW ->
            if (night) CloudPalette(Color(0xFFCCDBEE), Color(0xFF9DB2CC), Color(0xFF687F9E), Color(0xFFFFFFFF))
            else CloudPalette(Color(0xFFFFFFFF), Color(0xFFDCE8F4), Color(0xFFA7BCD2), Color(0xFFFFFFFF))
    }
    if (flash <= 0.01f) return base
    val k = (flash * 0.55f).coerceIn(0f, 0.6f)
    return CloudPalette(
        lerp(base.top, Color.White, k), lerp(base.mid, Color(0xFFE6DEFF), k),
        lerp(base.bottom, Color(0xFF9A93C4), k), base.rim
    )
}

// ───────────────────────── aset pra-hitung (seed stabil) ─────────────────────────

private class RainDrop(
    val x: Float, val phase: Float, val speed: Float, val len: Float,
    val widthDp: Float, val alpha: Float, val swayPhase: Float, val hero: Boolean
)

private class Splash(val x: Float, val phase: Float, val speed: Float, val scale: Float, val hero: Boolean)

private class StarDot(
    val x: Float, val y: Float, val rDp: Float, val phase: Float,
    val twSpeed: Float, val tint: Color
)

private class SnowFlake(
    val x: Float, val phase: Float, val speed: Float, val rDp: Float,
    val alpha: Float, val swayAmpDp: Float, val swayFreq: Float
)

private class FogBand(
    val y: Float, val hDp: Float, val speedDp: Float, val alpha: Float,
    val phase: Float, val widthFrac: Float, val front: Boolean
)

private class Mote(val x: Float, val y: Float, val rDp: Float, val phase: Float, val driftDp: Float)

/**
 * Semua Path dan partikel dibuat sekali (remember) dengan seed tetap:
 * per frame tidak ada alokasi Path/Paint berat, hanya garis/lingkaran/oval.
 */
private class WeatherSceneAssets {
    // Awan organik: bezier halus, ruang unit x -1..1, y sekitar -0.72..0.50.
    val cloudPaths: List<Path> = listOf(cloudPathA(), cloudPathB(), cloudPathC())
    // Sorotan gumpalan di dalam awan (cx, cy, radius) ruang unit.
    val puffs: List<Triple<Float, Float, Float>> = listOf(
        Triple(-0.48f, -0.24f, 0.36f), Triple(0.02f, -0.44f, 0.44f),
        Triple(0.54f, -0.20f, 0.32f), Triple(-0.08f, -0.02f, 0.52f)
    )
    val boltPaths: List<Path> = listOf(boltPath(0), boltPath(1), boltPath(2))
    val moonPath: Path = run {
        val disc = Path().apply { addOval(Rect(-1f, -1f, 1f, 1f)) }
        val cut = Path().apply { addOval(Rect(-0.08f, -1.18f, 1.72f, 0.62f)) }
        Path.combine(PathOperation.Difference, disc, cut)
    }
    val craters: List<Triple<Float, Float, Float>> = listOf(
        Triple(-0.55f, -0.42f, 0.13f), Triple(-0.68f, 0.08f, 0.10f),
        Triple(-0.42f, 0.44f, 0.15f), Triple(-0.78f, -0.62f, 0.08f)
    )
    // Gundukan salju di dasar kartu, ruang unit x 0..1, y 0..1 (1 = dasar).
    val snowGround: Path = Path().apply {
        moveTo(0f, 1f)
        cubicTo(0.10f, 0.55f, 0.22f, 0.72f, 0.36f, 0.60f)
        cubicTo(0.52f, 0.46f, 0.66f, 0.66f, 0.82f, 0.58f)
        cubicTo(0.92f, 0.52f, 0.98f, 0.66f, 1f, 0.72f)
        lineTo(1f, 1f)
        close()
    }

    // Hujan: 44 tetes "hero" lahir di bawah awan + 46 ambient se-kartu (total <= 90).
    val rain: List<RainDrop>
    val splashes: List<Splash>
    val stars: List<StarDot>
    val snow: List<SnowFlake>
    val fogBands: List<FogBand>
    val motes: List<Mote>

    init {
        val rnd = Random(20261223)
        val drops = ArrayList<RainDrop>(90)
        repeat(44) {
            val depth = rnd.nextFloat()
            drops += RainDrop(
                x = (rnd.nextFloat() * 2f - 1f) * 0.92f,
                phase = rnd.nextFloat(),
                speed = 0.85f + depth * 0.75f + rnd.nextFloat() * 0.25f,
                len = 0.55f + depth * 0.75f,
                widthDp = 1.1f + depth * 1.5f,
                alpha = 0.35f + depth * 0.55f,
                swayPhase = rnd.nextFloat() * 6.28f,
                hero = true
            )
        }
        repeat(46) {
            val depth = rnd.nextFloat()
            drops += RainDrop(
                x = rnd.nextFloat(),
                phase = rnd.nextFloat(),
                speed = 0.8f + depth * 0.8f + rnd.nextFloat() * 0.25f,
                len = 0.5f + depth * 0.8f,
                widthDp = 0.9f + depth * 1.1f,
                alpha = 0.10f + depth * 0.20f,
                swayPhase = rnd.nextFloat() * 6.28f,
                hero = false
            )
        }
        // Acak urutan supaya subset gerimis tetap menyebar merata.
        rain = drops.shuffled(Random(777))

        splashes = List(14) { i ->
            val hero = i < 9
            Splash(
                x = if (hero) (rnd.nextFloat() * 2f - 1f) * 0.95f else rnd.nextFloat(),
                phase = rnd.nextFloat(),
                speed = 0.9f + rnd.nextFloat() * 0.9f,
                scale = 0.6f + rnd.nextFloat() * 0.9f,
                hero = hero
            )
        }
        stars = List(38) {
            val warm = rnd.nextFloat()
            StarDot(
                x = rnd.nextFloat(), y = rnd.nextFloat() * 0.82f,
                rDp = 0.7f + rnd.nextFloat() * 1.5f,
                phase = rnd.nextFloat() * 6.28f,
                twSpeed = 0.8f + rnd.nextFloat() * 2.2f,
                tint = when {
                    warm < 0.18f -> Color(0xFFFFE3B3)
                    warm < 0.45f -> Color(0xFFBFD4FF)
                    else -> Color.White
                }
            )
        }
        snow = List(54) {
            val depth = rnd.nextFloat()
            SnowFlake(
                x = rnd.nextFloat(), phase = rnd.nextFloat(),
                speed = 0.055f + depth * 0.075f,
                rDp = 1.0f + depth * 2.4f,
                alpha = 0.35f + depth * 0.6f,
                swayAmpDp = 5f + rnd.nextFloat() * 11f,
                swayFreq = 1.2f + rnd.nextFloat() * 1.6f
            )
        }
        fogBands = List(6) { i ->
            FogBand(
                y = 0.16f + i * 0.145f + rnd.nextFloat() * 0.04f,
                hDp = 17f + rnd.nextFloat() * 20f,
                speedDp = (if (i % 2 == 0) 1f else -1f) * (5f + rnd.nextFloat() * 9f),
                alpha = 0.10f + rnd.nextFloat() * 0.13f,
                phase = rnd.nextFloat(),
                widthFrac = 0.95f + rnd.nextFloat() * 0.65f,
                front = i >= 2
            )
        }
        motes = List(16) {
            Mote(
                x = rnd.nextFloat(), y = 0.12f + rnd.nextFloat() * 0.76f,
                rDp = 0.9f + rnd.nextFloat() * 1.5f,
                phase = rnd.nextFloat() * 6.28f,
                driftDp = 3f + rnd.nextFloat() * 6f
            )
        }
    }
}

private fun cloudPathA(): Path = Path().apply {
    moveTo(-0.92f, 0.28f)
    cubicTo(-1.04f, 0.04f, -0.94f, -0.20f, -0.68f, -0.25f)
    cubicTo(-0.62f, -0.50f, -0.38f, -0.62f, -0.16f, -0.53f)
    cubicTo(-0.02f, -0.74f, 0.34f, -0.72f, 0.46f, -0.49f)
    cubicTo(0.72f, -0.54f, 0.94f, -0.35f, 0.92f, -0.10f)
    cubicTo(1.05f, 0.07f, 0.98f, 0.31f, 0.78f, 0.37f)
    cubicTo(0.58f, 0.47f, 0.38f, 0.39f, 0.22f, 0.45f)
    cubicTo(0.02f, 0.51f, -0.18f, 0.41f, -0.36f, 0.46f)
    cubicTo(-0.58f, 0.51f, -0.81f, 0.43f, -0.92f, 0.28f)
    close()
}

private fun cloudPathB(): Path = Path().apply {
    moveTo(-0.95f, 0.24f)
    cubicTo(-1.02f, -0.02f, -0.84f, -0.26f, -0.56f, -0.28f)
    cubicTo(-0.44f, -0.55f, -0.10f, -0.66f, 0.10f, -0.50f)
    cubicTo(0.34f, -0.62f, 0.62f, -0.48f, 0.70f, -0.26f)
    cubicTo(0.94f, -0.22f, 1.04f, 0.02f, 0.94f, 0.22f)
    cubicTo(0.82f, 0.40f, 0.58f, 0.38f, 0.40f, 0.44f)
    cubicTo(0.18f, 0.50f, -0.04f, 0.40f, -0.24f, 0.45f)
    cubicTo(-0.52f, 0.50f, -0.84f, 0.42f, -0.95f, 0.24f)
    close()
}

private fun cloudPathC(): Path = Path().apply {
    moveTo(-0.88f, 0.30f)
    cubicTo(-0.98f, 0.08f, -0.88f, -0.14f, -0.64f, -0.18f)
    cubicTo(-0.58f, -0.44f, -0.30f, -0.58f, -0.06f, -0.46f)
    cubicTo(0.10f, -0.68f, 0.46f, -0.64f, 0.54f, -0.40f)
    cubicTo(0.80f, -0.40f, 0.98f, -0.18f, 0.90f, 0.06f)
    cubicTo(1.00f, 0.24f, 0.88f, 0.40f, 0.66f, 0.40f)
    cubicTo(0.46f, 0.48f, 0.28f, 0.38f, 0.10f, 0.44f)
    cubicTo(-0.12f, 0.50f, -0.32f, 0.40f, -0.50f, 0.44f)
    cubicTo(-0.68f, 0.48f, -0.84f, 0.42f, -0.88f, 0.30f)
    close()
}

/** Petir bercabang, ruang unit y 0..1; digambar sebagai stroke ber-glow. */
private fun boltPath(variant: Int): Path = Path().apply {
    when (variant) {
        0 -> {
            moveTo(0.10f, 0f); lineTo(-0.08f, 0.30f); lineTo(0.04f, 0.33f)
            lineTo(-0.14f, 0.63f); lineTo(-0.02f, 0.61f); lineTo(-0.20f, 1f)
            moveTo(-0.08f, 0.30f); lineTo(-0.34f, 0.47f); lineTo(-0.29f, 0.63f)
            moveTo(-0.14f, 0.63f); lineTo(0.10f, 0.79f)
        }
        1 -> {
            moveTo(-0.06f, 0f); lineTo(0.12f, 0.26f); lineTo(0.00f, 0.30f)
            lineTo(0.18f, 0.58f); lineTo(0.05f, 0.58f); lineTo(0.22f, 1f)
            moveTo(0.12f, 0.26f); lineTo(0.38f, 0.40f); lineTo(0.34f, 0.55f)
            moveTo(0.18f, 0.58f); lineTo(-0.06f, 0.74f)
        }
        else -> {
            moveTo(0.02f, 0f); lineTo(-0.16f, 0.34f); lineTo(-0.03f, 0.36f)
            lineTo(-0.22f, 0.70f); lineTo(-0.09f, 0.67f); lineTo(-0.26f, 1f)
            moveTo(-0.16f, 0.34f); lineTo(0.12f, 0.50f)
            moveTo(-0.22f, 0.70f); lineTo(-0.44f, 0.84f)
        }
    }
}

// ───────────────────────── helper kecil ─────────────────────────

private fun frac(x: Float): Float = x - floor(x)
private fun clamp01(x: Float): Float = x.coerceIn(0f, 1f)
private fun wrap(x: Float, total: Float): Float {
    val m = x % total
    return if (m < 0f) m + total else m
}

/** Hash deterministik 0..1 untuk jadwal kilat yang terasa acak tapi stabil. */
private fun hash01(n: Int): Float {
    var h = n * 0x9E3779B1.toInt()
    h = h xor (h ushr 13)
    h *= 0x85EBCA6B.toInt()
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777216f
}

// ───────────────────────── elemen adegan ─────────────────────────

/**
 * Awan berlapis organik: bayangan lembut bertumpuk, tepi terang (rim) di sisi
 * cahaya, badan bergradien vertikal, sorotan gumpalan + teduh bawah ter-clip
 * mengikuti siluet. [scaleX]/[scaleY] dalam px untuk ruang unit awan.
 */
private fun DrawScope.drawCloud(
    cx: Float, cy: Float, scaleX: Float, scaleY: Float,
    path: Path, assets: WeatherSceneAssets, palette: CloudPalette,
    alpha: Float = 1f, rimDir: Float = 1f
) {
    if (alpha <= 0.01f) return
    // PENTING: scale() DrawTransform pivot default-nya TENGAH canvas, bukan
    // origin. Tanpa pivot = Offset.Zero, translate+scale sebesar puluhan dp
    // melempar awan jauh keluar kartu (bug awan hilang total, tinggal hujan).
    // Bayangan halus di bawah awan (dua lapis offset, tanpa blur mahal).
    withTransform({ translate(cx, cy + scaleY * 0.30f); scale(scaleX * 1.05f, scaleY * 0.96f, pivot = Offset.Zero) }) {
        drawPath(path, Color.Black.copy(alpha = 0.07f * alpha))
    }
    withTransform({ translate(cx, cy + scaleY * 0.17f); scale(scaleX * 1.02f, scaleY, pivot = Offset.Zero) }) {
        drawPath(path, Color.Black.copy(alpha = 0.13f * alpha))
    }
    // Tepi terang kena cahaya: siluet digeser ke arah cahaya di belakang badan.
    withTransform({
        translate(cx - scaleX * 0.035f * rimDir, cy - scaleY * 0.075f); scale(scaleX, scaleY, pivot = Offset.Zero)
    }) {
        drawPath(path, palette.rim.copy(alpha = 0.55f * alpha))
    }
    withTransform({ translate(cx, cy); scale(scaleX, scaleY, pivot = Offset.Zero); clipPath(path) }) {
        drawPath(
            path,
            Brush.verticalGradient(
                listOf(palette.top, palette.mid, palette.bottom),
                startY = -0.72f, endY = 0.52f
            ),
            alpha = alpha
        )
        // Teduh lembut di perut awan.
        drawOval(
            Brush.radialGradient(
                listOf(palette.bottom.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(0f, 0.46f), radius = 0.85f
            ),
            topLeft = Offset(-0.85f, -0.39f), size = Size(1.7f, 1.7f), alpha = alpha
        )
        // Sorotan gumpalan atas.
        for (puff in assets.puffs) {
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(puff.first, puff.second), radius = puff.third
                ),
                radius = puff.third, center = Offset(puff.first, puff.second), alpha = alpha
            )
        }
        // Pantulan cahaya tipis di tepi bawah.
        drawOval(
            Brush.radialGradient(
                listOf(palette.rim.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(0f, 0.50f), radius = 0.70f
            ),
            topLeft = Offset(-0.70f, -0.20f), size = Size(1.4f, 1.4f), alpha = alpha
        )
    }
}

/** Awan atmosfer jauh: melayang kecil hanya di zona adegan kanan (centerX),
 * tidak melintas menutup teks di kiri. */
private fun DrawScope.drawAmbientClouds(
    t: Float, assets: WeatherSceneAssets, palette: CloudPalette,
    alpha: Float, speedDp: Float, centerX: Float
) {
    val h = size.height
    for (i in 0..1) {
        val scaleX = (40f + i * 12f).dp.toPx()
        val drift = sin(t * 0.045f * speedDp * (1f - i * 0.35f) + i * 2.4f) * (10f + i * 4f).dp.toPx()
        val x = centerX + (if (i == 0) -10f else 12f).dp.toPx() + drift
        val y = h * (0.16f + i * 0.30f) + sin(t * 0.22f + i * 2.1f) * 3.dp.toPx()
        drawCloud(x, y, scaleX, scaleX * 0.52f, assets.cloudPaths[(i + 1) % 3], assets, palette, alpha = alpha)
    }
}

private fun DrawScope.drawSun(cx: Float, cy: Float, r: Float, t: Float, dusk: Boolean) {
    val tau = (2f * PI).toFloat()
    val pulse = 1f + 0.05f * sin(t * tau * 0.45f)
    val core = if (dusk) Color(0xFFFFB37A) else Color(0xFFFFE27A)
    val edge = if (dusk) Color(0xFFFF7A45) else Color(0xFFFFA81F)
    // Halo besar berdenyut halus.
    drawCircle(
        Brush.radialGradient(
            listOf(edge.copy(alpha = 0.42f), edge.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(cx, cy), radius = r * 2.9f * pulse
        ),
        radius = r * 2.9f * pulse, center = Offset(cx, cy)
    )
    // Sinar tipis berputar sangat pelan, panjang & alpha bergelombang.
    rotate(t * 2.4f, Offset(cx, cy)) {
        for (i in 0 until 12) {
            val a = i * tau / 12f
            val wave = 0.5f + 0.5f * sin(t * tau * 0.35f + i * 1.3f)
            val len = r * (0.42f + 0.38f * wave) * (if (i % 2 == 0) 1f else 0.68f)
            val r1 = r * 1.30f
            drawLine(
                core.copy(alpha = 0.20f + 0.30f * wave),
                Offset(cx + cos(a) * r1, cy + sin(a) * r1),
                Offset(cx + cos(a) * (r1 + len), cy + sin(a) * (r1 + len)),
                strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round
            )
        }
    }
    // Cincin halo tipis.
    drawCircle(
        core.copy(alpha = 0.16f + 0.07f * sin(t * tau * 0.45f + 1f)),
        radius = r * 1.52f * pulse, center = Offset(cx, cy),
        style = Stroke(1.4.dp.toPx())
    )
    // Inti dengan sorotan bergeser ke kiri-atas.
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White, core, edge),
            center = Offset(cx - r * 0.32f, cy - r * 0.32f), radius = r * 1.45f
        ),
        radius = r, center = Offset(cx, cy)
    )
}

private fun DrawScope.drawMoon(cx: Float, cy: Float, r: Float, t: Float, assets: WeatherSceneAssets) {
    val tau = (2f * PI).toFloat()
    val breathe = 1f + 0.04f * sin(t * tau * 0.22f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFBBD0FF).copy(alpha = 0.34f), Color.Transparent),
            center = Offset(cx, cy), radius = r * 2.5f * breathe
        ),
        radius = r * 2.5f * breathe, center = Offset(cx, cy)
    )
    withTransform({ translate(cx, cy); scale(r, r, pivot = Offset.Zero); clipPath(assets.moonPath) }) {
        drawPath(
            assets.moonPath,
            Brush.linearGradient(
                listOf(Color.White, Color(0xFFDCE7FF), Color(0xFF9FB4DE)),
                start = Offset(-1f, -1f), end = Offset(0.4f, 1f)
            )
        )
        for (crater in assets.craters) {
            drawCircle(
                Color(0xFF8FA5CC).copy(alpha = 0.20f),
                radius = crater.third, center = Offset(crater.first, crater.second)
            )
            drawCircle(
                Color.White.copy(alpha = 0.18f),
                radius = crater.third * 0.72f,
                center = Offset(crater.first - crater.third * 0.22f, crater.second - crater.third * 0.22f)
            )
        }
        // Teduh di sisi dalam sabit.
        drawOval(
            Brush.radialGradient(
                listOf(Color(0xFF5E74A8).copy(alpha = 0.35f), Color.Transparent),
                center = Offset(0.25f, 0.15f), radius = 0.95f
            ),
            topLeft = Offset(-0.70f, -0.80f), size = Size(1.9f, 1.9f)
        )
    }
    // Satu bintang pendamping berkilau di dekat bulan.
    val tw = 0.5f + 0.5f * sin(t * tau * 0.7f + 2f)
    val sx = cx + r * 1.45f
    val sy = cy - r * 0.85f
    val arm = (4f + 3f * tw).dp.toPx()
    val sparkle = Color.White.copy(alpha = 0.35f + 0.55f * tw)
    drawLine(sparkle, Offset(sx - arm, sy), Offset(sx + arm, sy), 1.3.dp.toPx(), StrokeCap.Round)
    drawLine(sparkle, Offset(sx, sy - arm), Offset(sx, sy + arm), 1.3.dp.toPx(), StrokeCap.Round)
    drawCircle(sparkle, 1.6.dp.toPx(), Offset(sx, sy))
}

private fun DrawScope.drawStars(t: Float, assets: WeatherSceneAssets, maxAlpha: Float = 1f) {
    val w = size.width
    val h = size.height
    for (star in assets.stars) {
        val tw = 0.5f + 0.5f * sin(t * star.twSpeed + star.phase)
        val glow = tw * tw
        val alpha = (0.14f + 0.80f * glow) * maxAlpha
        val cx = star.x * w
        val cy = star.y * h
        val r = star.rDp.dp.toPx() * (0.75f + 0.45f * glow)
        if (star.rDp > 1.55f && glow > 0.45f) {
            val arm = r * (2.6f + 1.6f * glow)
            val c = star.tint.copy(alpha = alpha * 0.45f)
            drawLine(c, Offset(cx - arm, cy), Offset(cx + arm, cy), 1.dp.toPx(), StrokeCap.Round)
            drawLine(c, Offset(cx, cy - arm), Offset(cx, cy + arm), 1.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(star.tint.copy(alpha = alpha), r, Offset(cx, cy))
    }
    // Bintang jatuh sesekali (jadwal hash, tidak metronom).
    val cycle = 11f
    val k = floor(t / cycle).toInt()
    val local = t - k * cycle
    if (hash01(k + 77) < 0.72f && local < 0.85f) {
        val p = local / 0.85f
        val startX = w * (0.58f + 0.34f * hash01(k + 31))
        val startY = h * (0.06f + 0.14f * hash01(k + 53))
        val head = Offset(startX - w * 0.30f * p, startY + h * 0.34f * p)
        val fade = sin(p * PI.toFloat())
        for (seg in 0..2) {
            val back = (seg + 1) * 15.dp.toPx()
            drawLine(
                Color.White.copy(alpha = fade * (0.75f - seg * 0.24f)),
                Offset(head.x + back * 0.82f, head.y - back * 0.57f),
                Offset(head.x + back * 0.82f - 13.dp.toPx(), head.y - back * 0.57f + 9.dp.toPx()),
                strokeWidth = (2.2f - seg * 0.6f).dp.toPx(), cap = StrokeCap.Round
            )
        }
        drawCircle(Color.White.copy(alpha = fade), 1.8.dp.toPx(), head)
    }
}

/**
 * Hujan berangin: sudut miring konsisten + embusan halus, tiap tetes beda
 * panjang/kecepatan/opacity/ketebalan/fase. Hero lahir menyebar di bawah awan,
 * ambient memenuhi kartu lebih redup. Gerimis = subset jauh lebih sedikit,
 * lebih halus, lebih lambat, streak lebih pendek.
 */
private fun DrawScope.drawRain(
    t: Float, assets: WeatherSceneAssets, focalX: Float, cloudBottomY: Float,
    cloudHalfWidth: Float, windKmh: Float, drizzle: Boolean, storm: Boolean
) {
    val w = size.width
    val h = size.height
    val groundY = h - 7.dp.toPx()
    val gust = sin(t * 0.65f) * 0.035f + sin(t * 1.7f + 1.3f) * 0.015f
    val slope = 0.10f + (windKmh.coerceIn(0f, 42f) / 42f) * 0.20f + (if (storm) 0.07f else 0f) + gust
    val speedMul = when {
        drizzle -> 0.52f
        storm -> 1.30f
        else -> 1f
    }
    val count = when {
        drizzle -> 40
        storm -> assets.rain.size
        else -> 78
    }
    val baseLen = (if (drizzle) 13.5f else 19f).dp.toPx()
    for (i in 0 until count) {
        val drop = assets.rain[i]
        val ph = frac(t * drop.speed * speedMul + drop.phase)
        val spawnY = if (drop.hero) cloudBottomY + (drop.phase * 7f).dp.toPx() else -12.dp.toPx()
        val fallH = (groundY - spawnY).coerceAtLeast(10f)
        val y = spawnY + ph * fallH
        val spawnX = if (drop.hero) {
            focalX + drop.x * cloudHalfWidth * 1.08f
        } else {
            drop.x * w - slope * h * 0.55f
        }
        val x = spawnX + slope * (y - spawnY) +
            sin(t * 2.1f + drop.swayPhase) * 1.4.dp.toPx() * ph
        if (x < -16.dp.toPx() || x > w + 16.dp.toPx()) continue
        val envelope = sin(clamp01(ph * 1.12f) * PI.toFloat())
        val alpha = drop.alpha * envelope * (if (drizzle) 0.88f else 1f)
        if (alpha <= 0.012f) continue
        val len = baseLen * drop.len
        val tail = Offset(x - slope * len, y - len)
        val mid = Offset(x - slope * len * 0.45f, y - len * 0.45f)
        val head = Offset(x, y)
        val color = if (drop.hero) Color(0xFFCFE8FF) else Color(0xFF9FC4E8)
        val widthPx = drop.widthDp.dp.toPx() * (if (drizzle) 0.88f else 1f)
        // Ekor memudar + kepala lebih terang: kesan streak bergradien tanpa Brush per tetes.
        drawLine(color.copy(alpha = alpha * 0.32f), tail, mid, widthPx * 0.7f, StrokeCap.Round)
        drawLine(color.copy(alpha = alpha), mid, head, widthPx, StrokeCap.Round)
    }
    // Cipratan/riak kecil di dasar kartu.
    val splashCount = when {
        drizzle -> 8
        storm -> assets.splashes.size
        else -> 11
    }
    for (i in 0 until splashCount) {
        val splash = assets.splashes[i]
        val ph = frac(t * splash.speed * (if (drizzle) 0.7f else 1.15f) + splash.phase)
        val cx = if (splash.hero) {
            focalX + splash.x * cloudHalfWidth * 1.15f + slope * (groundY - cloudBottomY) * 0.8f
        } else {
            splash.x * w
        }
        val cy = groundY + (splash.phase * 5f).dp.toPx()
        val rx = (2.5f + 11f * ph) * splash.scale * (if (drizzle) 0.7f else 1f)
        val rxPx = rx.dp.toPx()
        val alpha = (1f - ph) * (if (splash.hero) 0.55f else 0.30f)
        drawOval(
            Color(0xFFB9DCFF).copy(alpha = alpha),
            topLeft = Offset(cx - rxPx, cy - rxPx * 0.26f),
            size = Size(rxPx * 2f, rxPx * 0.52f),
            style = Stroke(1.2.dp.toPx())
        )
        if (ph < 0.38f) {
            val rise = sin(ph / 0.38f * PI.toFloat())
            val dotAlpha = (1f - ph / 0.38f) * 0.65f
            drawCircle(
                Color(0xFFD6EEFF).copy(alpha = dotAlpha), 1.1.dp.toPx(),
                Offset(cx - rxPx * 0.45f, cy - rise * 4.5.dp.toPx())
            )
            drawCircle(
                Color(0xFFD6EEFF).copy(alpha = dotAlpha), 0.9.dp.toPx(),
                Offset(cx + rxPx * 0.5f, cy - rise * 3.4.dp.toPx())
            )
        }
    }
    // Kilau basah lembut di dasar (bukan elips genangan kaku).
    drawOval(
        Brush.radialGradient(
            listOf(Color(0xFF7FB4E8).copy(alpha = if (drizzle) 0.10f else 0.17f), Color.Transparent),
            center = Offset(focalX + slope * h * 0.3f, groundY), radius = cloudHalfWidth * 1.5f
        ),
        topLeft = Offset(focalX + slope * h * 0.3f - cloudHalfWidth * 1.5f, groundY - cloudHalfWidth * 0.42f),
        size = Size(cloudHalfWidth * 3f, cloudHalfWidth * 0.84f)
    )
}

/**
 * Intensitas kilat 0..1 + indeks sambaran aktif. Jeda antar sambaran bervariasi
 * (hash per segmen, sebagian segmen kosong), kadang kilat ganda — tidak metronom.
 */
private fun lightningAt(t: Float): Pair<Int, Float> {
    val period = 4.3f
    val seg = floor(t / period).toInt()
    var bestIndex = -1
    var best = 0f
    for (k in seg - 1..seg) {
        if (k < 0 || hash01(k * 3 + 11) < 0.22f) continue
        val start = k * period + hash01(k * 5 + 3) * 2.7f
        val dt = t - start
        if (dt < 0f || dt > 0.9f) continue
        var intensity = exp(-dt * 13f)
        // Kilat ganda: denyut kedua lebih lemah sesaat setelahnya.
        if (hash01(k * 7 + 19) < 0.48f) {
            val dt2 = dt - 0.17f
            if (dt2 >= 0f) intensity += 0.72f * exp(-dt2 * 16f)
        }
        if (intensity > best) {
            best = intensity
            bestIndex = k
        }
    }
    return bestIndex to clamp01(best)
}

private fun DrawScope.drawBolt(
    assets: WeatherSceneAssets, strikeIndex: Int, intensity: Float,
    topX: Float, topY: Float, bottomY: Float
) {
    if (strikeIndex < 0 || intensity <= 0.06f) return
    val height = (bottomY - topY).coerceAtLeast(10f)
    val path = assets.boltPaths[((strikeIndex % 3) + 3) % 3]
    val flicker = clamp01(intensity * 1.35f)
    withTransform({ translate(topX, topY); scale(height, height, pivot = Offset.Zero) }) {
        val join = StrokeJoin.Round
        drawPath(
            path, Color(0xFFB9A7FF).copy(alpha = 0.20f * flicker),
            style = Stroke(width = 10.dp.toPx() / height, cap = StrokeCap.Round, join = join)
        )
        drawPath(
            path, Color(0xFFFFE9A8).copy(alpha = 0.48f * flicker),
            style = Stroke(width = 4.6.dp.toPx() / height, cap = StrokeCap.Round, join = join)
        )
        drawPath(
            path, Color(0xFFFFFBEB).copy(alpha = 0.95f * flicker),
            style = Stroke(width = 2.0.dp.toPx() / height, cap = StrokeCap.Round, join = join)
        )
    }
}

private fun DrawScope.drawFogBands(t: Float, assets: WeatherSceneAssets, front: Boolean) {
    val w = size.width
    val h = size.height
    for (band in assets.fogBands) {
        if (band.front != front) continue
        val bandW = w * band.widthFrac
        val total = w + bandW
        val x = wrap(band.phase * total + t * band.speedDp.dp.toPx(), total) - bandW
        val bandH = band.hDp.dp.toPx()
        val y = band.y * h + sin(t * 0.3f + band.phase * 6.28f) * 2.5.dp.toPx()
        val a = band.alpha * (if (front) 1f else 0.7f)
        // Pita gradien horizontal: tepi transparan, tengah padat — bukan balok kaku.
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = a * 0.55f),
                    Color.White.copy(alpha = a),
                    Color.White.copy(alpha = a * 0.55f),
                    Color.Transparent
                ),
                startX = x, endX = x + bandW
            ),
            topLeft = Offset(x, y), size = Size(bandW, bandH),
            cornerRadius = CornerRadius(bandH / 2f)
        )
        // Inti lebih terang dan tipis di tengah pita.
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = a * 0.8f), Color.Transparent),
                startX = x + bandW * 0.18f, endX = x + bandW * 0.82f
            ),
            topLeft = Offset(x + bandW * 0.18f, y + bandH * 0.30f),
            size = Size(bandW * 0.64f, bandH * 0.40f),
            cornerRadius = CornerRadius(bandH * 0.2f)
        )
    }
}

private fun DrawScope.drawSnow(t: Float, assets: WeatherSceneAssets) {
    val w = size.width
    val h = size.height
    val tau = (2f * PI).toFloat()
    for (flake in assets.snow) {
        val ph = frac(t * flake.speed + flake.phase)
        val y = -6.dp.toPx() + ph * (h + 4.dp.toPx())
        val x = flake.x * w + sin(ph * tau * flake.swayFreq + flake.phase * tau) * flake.swayAmpDp.dp.toPx() +
            sin(t * 0.5f + flake.phase * tau) * 3.dp.toPx()
        val fade = sin(clamp01(ph * 1.06f) * PI.toFloat())
        val alpha = flake.alpha * (0.35f + 0.65f * fade)
        val r = flake.rDp.dp.toPx()
        if (flake.rDp > 2.6f) {
            // Kepingan besar: salib halus + inti, berkilau pelan.
            val arm = r * 1.9f
            val c = Color.White.copy(alpha = alpha * 0.55f)
            for (rot in 0..2) {
                val a = rot * tau / 6f + t * 0.25f + flake.phase * tau
                drawLine(
                    c, Offset(x - cos(a) * arm, y - sin(a) * arm),
                    Offset(x + cos(a) * arm, y + sin(a) * arm),
                    1.dp.toPx(), StrokeCap.Round
                )
            }
        }
        drawCircle(Color.White.copy(alpha = alpha), r * 0.72f, Offset(x, y))
    }
    // Tumpukan tipis di dasar + kilau kristal.
    val groundH = 17.dp.toPx()
    withTransform({ translate(0f, h - groundH); scale(w, groundH, pivot = Offset.Zero) }) {
        drawPath(
            assets.snowGround,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.62f), Color(0xFFDCEAF8).copy(alpha = 0.28f)),
                startY = 0.45f, endY = 1f
            )
        )
    }
    for (i in 0 until 12) {
        val gx = hash01(i * 13 + 5) * w
        val gy = h - (2f + hash01(i * 17 + 9) * 9f).dp.toPx()
        val tw = 0.5f + 0.5f * sin(t * (1.4f + hash01(i) * 1.8f) + i * 1.9f)
        drawCircle(Color.White.copy(alpha = 0.15f + 0.6f * tw * tw), 1.1.dp.toPx(), Offset(gx, gy))
    }
}

private fun DrawScope.drawMotes(t: Float, assets: WeatherSceneAssets, warm: Boolean) {
    val w = size.width
    val h = size.height
    for (mote in assets.motes) {
        val x = wrap(mote.x * w + t * mote.driftDp.dp.toPx(), w + 12.dp.toPx()) - 6.dp.toPx()
        val y = mote.y * h + sin(t * 0.55f + mote.phase) * 5.dp.toPx()
        val tw = 0.5f + 0.5f * sin(t * 1.1f + mote.phase * 2f)
        val color = if (warm) Color(0xFFFFE9A8) else Color.White
        drawCircle(color.copy(alpha = 0.10f + 0.26f * tw), mote.rDp.dp.toPx(), Offset(x, y))
    }
}

// ───────────────────────── adegan per kondisi ─────────────────────────

private fun DrawScope.drawWeatherScene(
    kind: WeatherKind, t: Float, assets: WeatherSceneAssets,
    focalX: Float, windKmh: Float, drizzle: Boolean, hour: Int, isDay: Boolean
) {
    val w = size.width
    val h = size.height
    val dusk = isDay && (hour in 17..18 || hour in 5..6)
    val nightScene = !isDay || kind == WeatherKind.NIGHT || kind == WeatherKind.PARTLY_NIGHT
    val palette = cloudPalette(kind, night = nightScene)
    val cloudScaleX = 45.9.dp.toPx()
    val cloudScaleY = 35.5.dp.toPx()

    when (kind) {
        WeatherKind.SUN -> {
            // Sapuan cahaya hangat dari arah matahari.
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFFFFB84D).copy(alpha = if (dusk) 0.34f else 0.26f), Color.Transparent),
                    center = Offset(focalX, h * 0.40f), radius = w * 0.72f
                ),
                size = size
            )
            drawAmbientClouds(t, assets, palette, alpha = 0.20f, speedDp = 4.5f, centerX = focalX)
            drawSun(focalX, h * 0.44f, 21.5.dp.toPx(), t, dusk)
            // Awan tipis melayang rendah di bawah matahari.
            val drift = sin(t * 0.20f) * 5.9.dp.toPx()
            drawCloud(
                focalX + 11.8.dp.toPx() + drift, h * 0.86f, 32.6.dp.toPx(), 12.6.dp.toPx(),
                assets.cloudPaths[1], assets, palette, alpha = 0.62f
            )
            drawCloud(
                focalX - 28.1.dp.toPx() - drift * 0.7f, h * 0.94f, 25.2.dp.toPx(), 9.6.dp.toPx(),
                assets.cloudPaths[2], assets, palette, alpha = 0.48f
            )
            drawMotes(t, assets, warm = true)
        }
        WeatherKind.PARTLY -> {
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFFFFC46B).copy(alpha = if (dusk) 0.30f else 0.20f), Color.Transparent),
                    center = Offset(focalX - 17.8.dp.toPx(), h * 0.30f), radius = w * 0.62f
                ),
                size = size
            )
            drawAmbientClouds(t, assets, palette, alpha = 0.28f, speedDp = 5f, centerX = focalX)
            drawSun(focalX - 20.dp.toPx(), h * 0.31f, 17.dp.toPx(), t, dusk)
            // Awan belakang kecil lebih lambat, awan utama di depan (parallax).
            drawCloud(
                focalX + 26.6.dp.toPx() + sin(t * 0.16f + 1.4f) * 5.2.dp.toPx(), h * 0.30f,
                26.6.dp.toPx(), 19.2.dp.toPx(), assets.cloudPaths[2], assets, palette, alpha = 0.82f
            )
            drawCloud(
                focalX + 7.4.dp.toPx() + sin(t * 0.26f) * 4.4.dp.toPx(),
                h * 0.58f + sin(t * 0.42f + 0.8f) * 1.6.dp.toPx(),
                cloudScaleX, cloudScaleY, assets.cloudPaths[0], assets, palette, alpha = 0.96f
            )
            // Helai depan rendah melintas berlawanan arah, matahari tetap mengintip.
            drawCloud(
                focalX - 4.4.dp.toPx() - sin(t * 0.20f + 2.2f) * 6.7.dp.toPx(), h * 0.90f,
                37.dp.toPx(), 11.8.dp.toPx(), assets.cloudPaths[1], assets, palette, alpha = 0.50f
            )
            drawMotes(t, assets, warm = true)
        }
        WeatherKind.NIGHT -> {
            // Malam cerah (kode 0): bintang + bulan jadi bintang utama,
            // hanya helai awan sangat tipis jauh di bawah bulan.
            drawStars(t, assets)
            drawMoon(focalX, h * 0.43f, 21.5.dp.toPx(), t, assets)
            val drift = sin(t * 0.14f + 0.6f) * 8.9.dp.toPx()
            drawCloud(
                focalX + 10.4.dp.toPx() + drift, h * 0.76f, 37.dp.toPx(), 15.5.dp.toPx(),
                assets.cloudPaths[1], assets, palette, alpha = 0.62f
            )
            drawCloud(
                focalX - 31.1.dp.toPx() - drift * 0.6f, h * 0.92f, 26.6.dp.toPx(), 11.1.dp.toPx(),
                assets.cloudPaths[2], assets, palette, alpha = 0.48f
            )
        }
        WeatherKind.PARTLY_NIGHT -> {
            // Berawan tipis malam: lapisan awan transparan menutupi sebagian
            // besar langit. Bintang digambar duluan dan diredupkan, jadi hanya
            // mengintip di celah antar awan; bulan kecil mengintip dari baliknya.
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFF9DB8E8).copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(focalX - 19.2.dp.toPx(), h * 0.28f), radius = w * 0.60f
                ),
                size = size
            )
            drawStars(t, assets, maxAlpha = 0.55f)
            drawAmbientClouds(t, assets, palette, alpha = 0.40f, speedDp = 4.5f, centerX = focalX)
            drawMoon(focalX - 22.2.dp.toPx(), h * 0.30f, 14.8.dp.toPx(), t, assets)
            // Lapisan belakang: lebih kecil, lebih transparan, gerak paling lambat.
            drawCloud(
                focalX + 25.2.dp.toPx() + sin(t * 0.15f + 1.6f) * 5.9.dp.toPx(), h * 0.32f,
                28.1.dp.toPx(), 20.dp.toPx(), assets.cloudPaths[2], assets, palette, alpha = 0.82f
            )
            drawCloud(
                focalX - 35.5.dp.toPx() - sin(t * 0.12f + 0.4f) * 5.2.dp.toPx(), h * 0.24f,
                25.2.dp.toPx(), 16.3.dp.toPx(), assets.cloudPaths[1], assets, palette, alpha = 0.70f
            )
            // Awan utama tipis tapi nyata, melayang di tengah focal.
            drawCloud(
                focalX + 5.9.dp.toPx() + sin(t * 0.24f) * 4.4.dp.toPx(),
                h * 0.58f + sin(t * 0.40f + 0.9f) * 1.6.dp.toPx(),
                44.4.dp.toPx(), 31.8.dp.toPx(), assets.cloudPaths[0], assets, palette, alpha = 0.92f
            )
            // Helai depan lebar-rendah melintas berlawanan arah (parallax terdekat).
            drawCloud(
                focalX - 1.5.dp.toPx() - sin(t * 0.19f + 2.4f) * 7.4.dp.toPx(), h * 0.88f,
                41.4.dp.toPx(), 13.3.dp.toPx(), assets.cloudPaths[1], assets, palette, alpha = 0.68f
            )
        }
        WeatherKind.CLOUD -> {
            // Berawan pekat: awan lebih banyak dan lebih padat dari berawan tipis.
            // Malam hari bintang redup hanya mengintip di celah (digambar duluan).
            if (nightScene) drawStars(t, assets, maxAlpha = 0.30f)
            drawAmbientClouds(t, assets, palette, alpha = 0.42f, speedDp = 6f, centerX = focalX)
            // Lapisan-lapisan beda kecepatan/arah gerak halus (parallax).
            drawCloud(
                focalX - 25.2.dp.toPx() + sin(t * 0.15f + 2.0f) * 6.7.dp.toPx(), h * 0.28f,
                29.6.dp.toPx(), 21.5.dp.toPx(), assets.cloudPaths[2], assets, palette, alpha = 0.90f
            )
            drawCloud(
                focalX + 26.6.dp.toPx() - sin(t * 0.19f + 0.5f) * 5.9.dp.toPx(), h * 0.40f,
                34.dp.toPx(), 24.4.dp.toPx(), assets.cloudPaths[1], assets, palette, alpha = 0.94f
            )
            drawCloud(
                focalX + sin(t * 0.27f) * 4.4.dp.toPx(),
                h * 0.62f + sin(t * 0.45f + 1.1f) * 1.8.dp.toPx(),
                cloudScaleX, cloudScaleY, assets.cloudPaths[0], assets, palette, alpha = 1f
            )
            // Helai depan rendah menutup dasar langit, gerak berlawanan.
            drawCloud(
                focalX + 3.dp.toPx() - sin(t * 0.21f + 1.2f) * 7.4.dp.toPx(), h * 0.90f,
                40.dp.toPx(), 13.3.dp.toPx(), assets.cloudPaths[2], assets, palette, alpha = 0.68f
            )
        }
        WeatherKind.FOG -> {
            // Elemen belakang redup: cakram cahaya pucat + siluet awan di balik
            // pita kabut. Malam: bintang nyaris tertutup kabut.
            if (nightScene) drawStars(t, assets, maxAlpha = 0.12f)
            val disc = if (nightScene) Color(0xFFDCE7FF) else Color(0xFFFFE9C4)
            drawCircle(
                Brush.radialGradient(
                    listOf(disc.copy(alpha = 0.42f), disc.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(focalX, h * 0.36f), radius = 42.9.dp.toPx()
                ),
                radius = 42.9.dp.toPx(), center = Offset(focalX, h * 0.36f)
            )
            drawCircle(disc.copy(alpha = 0.30f), 15.5.dp.toPx(), Offset(focalX, h * 0.36f))
            drawCloud(
                focalX - 29.6.dp.toPx() - sin(t * 0.10f + 1.1f) * 5.9.dp.toPx(), h * 0.34f,
                29.6.dp.toPx(), 20.7.dp.toPx(), assets.cloudPaths[2], assets, palette, alpha = 0.58f
            )
            drawCloud(
                focalX + sin(t * 0.12f) * 5.2.dp.toPx(), h * 0.52f,
                cloudScaleX, cloudScaleY * 0.9f, assets.cloudPaths[1], assets, palette, alpha = 0.74f
            )
            drawFogBands(t, assets, front = false)
            drawFogBands(t, assets, front = true)
            // Kabut dasar menebal ke bawah.
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.16f)),
                    startY = h * 0.62f, endY = h
                ),
                size = size
            )
        }
        WeatherKind.RAIN -> {
            // Gerimis dan hujan sama-sama berawan nyata, siang maupun malam;
            // bedanya hanya kerapatan/kehalusan hujan di drawRain.
            if (nightScene) drawStars(t, assets, maxAlpha = 0.18f)
            drawAmbientClouds(t, assets, palette, alpha = 0.38f, speedDp = 7f, centerX = focalX)
            val cloudCy = h * 0.34f + sin(t * 0.40f) * 1.5.dp.toPx()
            val cloudCx = focalX + sin(t * 0.22f) * 3.7.dp.toPx()
            // Lapisan belakang lebih gelap & lambat, mengapit awan utama.
            drawCloud(
                cloudCx - 28.1.dp.toPx() + sin(t * 0.14f + 1.8f) * 5.9.dp.toPx(), cloudCy - 8.9.dp.toPx(),
                31.1.dp.toPx(), 22.9.dp.toPx(), assets.cloudPaths[2], assets,
                cloudPalette(WeatherKind.STORM, night = nightScene), alpha = 0.88f
            )
            drawCloud(
                cloudCx + 26.6.dp.toPx() - sin(t * 0.17f + 0.6f) * 5.9.dp.toPx(), cloudCy - 5.9.dp.toPx(),
                29.6.dp.toPx(), 21.5.dp.toPx(), assets.cloudPaths[1], assets, palette, alpha = 0.90f
            )
            drawRain(
                t, assets, cloudCx, cloudCy + cloudScaleY * 0.40f, cloudScaleX,
                windKmh, drizzle = drizzle, storm = false
            )
            drawCloud(
                cloudCx, cloudCy, cloudScaleX, cloudScaleY,
                assets.cloudPaths[0], assets, palette, alpha = 1f
            )
            // Embun/mist tipis di dasar saat hujan.
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xFFB9DCFF).copy(alpha = if (drizzle) 0.05f else 0.09f)),
                    startY = h * 0.78f, endY = h
                ),
                size = size
            )
        }
        WeatherKind.STORM -> {
            val (strikeIndex, flash) = lightningAt(t)
            val litPalette = cloudPalette(WeatherKind.STORM, flash, night = nightScene)
            drawAmbientClouds(t, assets, litPalette, alpha = 0.44f, speedDp = 9f, centerX = focalX)
            val cloudCy = h * 0.32f + sin(t * 0.46f) * 1.6.dp.toPx()
            val cloudCx = focalX + sin(t * 0.26f) * 4.4.dp.toPx()
            // Dua lapisan awan gelap mengapit awan utama, ikut menyala saat kilat.
            drawCloud(
                cloudCx - 31.1.dp.toPx() + sin(t * 0.15f + 2.1f) * 6.7.dp.toPx(), cloudCy - 9.6.dp.toPx(),
                31.1.dp.toPx(), 22.2.dp.toPx(), assets.cloudPaths[2], assets, litPalette, alpha = 0.88f
            )
            drawCloud(
                cloudCx + 25.2.dp.toPx() - sin(t * 0.17f + 0.9f) * 6.7.dp.toPx(), cloudCy - 7.4.dp.toPx(),
                34.dp.toPx(), 24.4.dp.toPx(), assets.cloudPaths[1], assets, litPalette, alpha = 0.92f
            )
            drawRain(
                t, assets, cloudCx, cloudCy + cloudScaleY * 0.40f, cloudScaleX,
                windKmh, drizzle = false, storm = true
            )
            drawCloud(
                cloudCx, cloudCy, cloudScaleX * 1.04f, cloudScaleY,
                assets.cloudPaths[0], assets, litPalette, alpha = 1f
            )
            // Kilat menerangi seluruh kartu sesaat (putih-ungu).
            if (flash > 0.01f) {
                drawRect(Color(0xFFE6DEFF).copy(alpha = flash * 0.26f), size = size)
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = flash * 0.38f), Color.Transparent),
                        center = Offset(cloudCx, cloudCy + cloudScaleY * 0.5f),
                        radius = w * 0.58f
                    ),
                    size = size
                )
            }
            drawBolt(
                assets, strikeIndex, flash,
                topX = cloudCx + 3.7.dp.toPx(),
                topY = cloudCy + cloudScaleY * 0.38f,
                bottomY = h - 6.7.dp.toPx()
            )
        }
        WeatherKind.SNOW -> {
            if (nightScene) drawStars(t, assets, maxAlpha = 0.30f)
            drawAmbientClouds(t, assets, palette, alpha = 0.34f, speedDp = 4f, centerX = focalX)
            val cloudCy = h * 0.32f + sin(t * 0.36f + 0.7f) * 1.5.dp.toPx()
            val cloudCx = focalX + sin(t * 0.18f) * 4.4.dp.toPx()
            drawCloud(
                cloudCx - 28.1.dp.toPx() + sin(t * 0.13f + 2.2f) * 5.9.dp.toPx(), cloudCy - 8.1.dp.toPx(),
                29.6.dp.toPx(), 21.5.dp.toPx(), assets.cloudPaths[2], assets, palette, alpha = 0.88f
            )
            drawCloud(
                cloudCx + 26.6.dp.toPx() - sin(t * 0.16f + 0.8f) * 5.9.dp.toPx(), cloudCy - 5.2.dp.toPx(),
                28.1.dp.toPx(), 20.dp.toPx(), assets.cloudPaths[1], assets, palette, alpha = 0.90f
            )
            drawSnow(t, assets)
            drawCloud(
                cloudCx, cloudCy, cloudScaleX, cloudScaleY,
                assets.cloudPaths[0], assets, palette, alpha = 1f
            )
        }
    }
    // Awan bergerak tambahan di sebelah KANAN untuk semua kondisi,
    // biar sisi kanan tidak sepi; lebih kecil + transparan dari awan
    // utama kiri dan tidak menutupi teks tengah.
    val rightX = w - minOf(56.dp.toPx(), w * 0.16f)
    drawCloud(
        rightX + sin(t * 0.21f + 0.7f) * 7.dp.toPx(),
        h * 0.34f + sin(t * 0.33f) * 2.dp.toPx(),
        30.dp.toPx(), 20.dp.toPx(), assets.cloudPaths[1], assets, palette, alpha = 0.55f
    )
    drawCloud(
        rightX - 18.dp.toPx() - sin(t * 0.16f + 2.1f) * 6.dp.toPx(),
        h * 0.72f + sin(t * 0.27f + 1.3f) * 2.dp.toPx(),
        36.dp.toPx(), 14.dp.toPx(), assets.cloudPaths[2], assets, palette, alpha = 0.38f
    )
}
