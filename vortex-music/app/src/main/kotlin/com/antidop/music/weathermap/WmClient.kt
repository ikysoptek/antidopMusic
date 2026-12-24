package com.antidop.music.weathermap

import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** Layer peta cuaca yang tersedia (urutan = urutan chip di layar). */
enum class WmLayer(val title: String) {
    RADAR("Radar Hujan"),
    CUACA("Cuaca"),
    SATELIT("Satelit"),
    ANGIN("Angin"),
    PERINGATAN("Peringatan"),
    GEMPA("Gempa"),
    PETIR("Petir"),
    TOPAN("Topan"),
}

/**
 * Satu frame tile overlay. [template] adalah URL dasar dari katalog:
 * - gaya biasa: mengandung placeholder z/x/y dalam kurung kurawal
 * - gaya satelit: tanpa placeholder, tile diakses sebagai template/z_x_y.png
 */
data class TileFrame(
    val template: String,
    val timeSec: Long,
    val isForecast: Boolean,
    val satelliteStyle: Boolean,
) {
    fun tileUrl(z: Int, x: Int, y: Int): String =
        if (satelliteStyle) "$template/${z}_${x}_$y.png"
        else template.replace("{z}", z.toString()).replace("{x}", x.toString()).replace("{y}", y.toString())
}

data class QuakePoint(
    val name: String,
    val lat: Double,
    val lon: Double,
    val magnitude: Double,
    val depthKm: Double?,
    val timeSec: Long,
    val source: String,
    val colorHex: String?,
)

/** Satu titik lintasan topan dari geojson detail (PAST/ANLSIS/FCAS). */
data class TyphoonTrackPoint(
    val lat: Double,
    val lon: Double,
    val timeSec: Long,
    val isForecast: Boolean,
    val isCurrent: Boolean,
)

data class TyphoonPoint(
    val name: String,
    val category: String,
    val lat: Double,
    val lon: Double,
    val windKt: Double?,
    val pressureMb: Double?,
    val dirDeg: Double?,
    val speedKmh: Double?,
    val timeSec: Long,
    val colorHex: String?,
    // Lintasan + poligon angin kencang (kuadran hijau) dari url detail
    // geojson yang disertakan daftar topan; kosong bila detail gagal.
    val track: List<TyphoonTrackPoint> = emptyList(),
    val windPolygon: List<Pair<Double, Double>> = emptyList(),
)

data class PinHour(val timeSec: Long, val tempC: Double?, val precipMm: Double?, val windMs: Double?)

data class PinDay(
    val timeSec: Long,
    val tempMaxC: Double?,
    val tempMinC: Double?,
    val rainChance: Int?,
    val precipMm: Double?,
)

data class PinpointData(
    val city: String,
    val timezone: String,
    val tempC: Double?,
    val humidityPct: Int?,
    val pressureHpa: Double?,
    val precipMm: Double?,
    val windMs: Double?,
    val rainChanceToday: Int?,
    val hourly: List<PinHour>,
    val daily: List<PinDay>,
)

data class GeoResult(val name: String, val fullAddress: String, val lat: Double, val lon: Double)

/**
 * Presipitasi titik di pin: dari endpoint radar_prec, atau fallback
 * observasi pinpoint global bila radar_prec gagal/auth NG. [label]
 * adalah teks rank/code/text dari respons apa adanya (mis. "Gerimis"),
 * atau kategori Gerimis/Hujan dari nilai mm pada jalur fallback; null
 * bila tidak ada label/kategori — angka tidak pernah dikarang.
 */
data class PrecipPoint(val mm: Double, val label: String?)

class GridPointData(
    val tempC: FloatArray,
    val weatherCode: IntArray,
    val precipProbPct: FloatArray,
    val precipMm: FloatArray,
    val windSpeedKmh: FloatArray,
    val windDirDeg: FloatArray,
)

/**
 * Hasil sampling grid Open-Meteo untuk wilayah terlihat.
 * Titik tersusun row-major: baris 0 = paling utara, kolom 0 = paling barat.
 * Batas lat/lon adalah tepi luar grid (pusat sel digeser setengah sel).
 */
class GridData(
    val cols: Int,
    val rows: Int,
    val latTop: Double,
    val latBottom: Double,
    val lonLeft: Double,
    val lonRight: Double,
    val timesSec: List<Long>,
    val points: List<GridPointData>,
) {
    fun hourIndexFor(targetSec: Long): Int {
        if (timesSec.isEmpty()) return 0
        var best = 0
        var bestDiff = Long.MAX_VALUE
        for (i in timesSec.indices) {
            val diff = kotlin.math.abs(timesSec[i] - targetSec)
            if (diff < bestDiff) {
                bestDiff = diff
                best = i
            }
        }
        return best
    }
}

/**
 * Klien data Peta Cuaca. Semua endpoint publik tanpa API key:
 * katalog tile/pinpoint/pencarian/gempa/topan dari Weathernews,
 * grid cuaca-angin dari Open-Meteo. Frame premium SELALU disaring keluar.
 */
object WmClient {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun getText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "okhttp/4.12.0")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            return resp.body?.string() ?: throw IllegalStateException("Respons kosong")
        }
    }

    private fun catalogUrl(layer: WmLayer): String? = when (layer) {
        WmLayer.RADAR -> "https://apltile.weathernews.jp/glbl/amagumo/app/i"
        WmLayer.SATELIT -> "https://wxtech-tile.weathernews.jp/tile/apl/radar/global/cloud"
        WmLayer.PETIR -> "https://apltile.weathernews.jp/glbl/thunder/app/i"
        WmLayer.PERINGATAN -> "https://apltile.weathernews.jp/glbl/warning/app/i"
        else -> null
    }

    /**
     * Zoom tile overlay maksimum yang diambil dari server per layer.
     * Terverifikasi dari VM 2026-12-24: radar menjawab HTTP 400 di atas
     * z10. Satelit berhenti di z7 (max_zoom katalog = 7, z10 HTTP 404).
     * Petir (vektor) berisi data z3..z7, z8 ke atas HTTP 204 kosong.
     * Peringatan (vektor poligon) berisi data z2..z7, z8 ke atas 204.
     * Kamera boleh zoom sampai z14; tile native terakhir diperbesar
     * mulus (overzoom), titik/poligon vektor tetap persis posisinya.
     */
    fun overlayMaxZoom(layer: WmLayer): Int = when (layer) {
        WmLayer.SATELIT, WmLayer.PETIR, WmLayer.PERINGATAN -> 7
        else -> 10
    }

    suspend fun loadFrames(layer: WmLayer): List<TileFrame> = withContext(Dispatchers.IO) {
        val url = catalogUrl(layer) ?: return@withContext emptyList()
        val root = JSONObject(getText(url))
        val arr = root.optJSONArray("tile") ?: JSONArray()
        val frames = ArrayList<TileFrame>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            // Frame premium tidak pernah dipakai/ditampilkan.
            if (o.optBoolean("isPremium", false)) continue
            val d = o.optString("d")
            if (d.isBlank()) continue
            frames.add(
                TileFrame(
                    template = d,
                    timeSec = o.optLong("tm", 0L),
                    isForecast = o.optBoolean("isForecast", false),
                    satelliteStyle = layer == WmLayer.SATELIT,
                )
            )
        }
        val sorted = frames.sortedBy { it.timeSec }
        // Jepit timeline ke jendela referensi (frame premium sudah
        // dieksklusi di atas, jadi ujung prakiraan radar mengikuti frame
        // non-premium terakhir yang benar-benar ada di dalam jendela):
        // radar -70 menit .. +6 jam, satelit -72 jam .. sekarang.
        val nowSec = System.currentTimeMillis() / 1000L
        when (layer) {
            WmLayer.RADAR -> sorted.filter {
                it.timeSec in (nowSec - 70L * 60L)..(nowSec + 6L * 3600L)
            }
            WmLayer.SATELIT -> sorted.filter {
                it.timeSec in (nowSec - 72L * 3600L)..nowSec
            }
            else -> sorted
        }
    }

    suspend fun loadQuakes(): List<QuakePoint> = withContext(Dispatchers.IO) {
        val root = JSONObject(getText("https://site.weathernews.jp/app/glbl/quake/world/list.json"))
        val arr = root.optJSONArray("points") ?: JSONArray()
        val out = ArrayList<QuakePoint>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val depth = o.optDouble("depth", Double.NaN)
            out.add(
                QuakePoint(
                    name = o.optString("name").ifBlank { "Gempa" },
                    lat = o.optDouble("lat", 0.0),
                    lon = o.optDouble("lon", 0.0),
                    magnitude = o.optDouble("magnitude", 0.0),
                    // 888 = kedalaman tidak diketahui di data sumber.
                    depthKm = if (depth.isNaN() || depth >= 800.0) null else depth,
                    timeSec = o.optLong("time", 0L),
                    source = o.optString("source"),
                    colorHex = o.optString("color").ifBlank { null },
                )
            )
        }
        out.sortedByDescending { it.timeSec }
    }

    suspend fun loadTyphoons(): List<TyphoonPoint> = withContext(Dispatchers.IO) {
        val root = JSONObject(getText("https://site.weathernews.jp/app/glbl/tc/list.json"))
        val arr = root.optJSONArray("points") ?: JSONArray()
        val out = ArrayList<TyphoonPoint>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optBoolean("is_final", false)) continue
            // Detail geojson (url dari daftar yang sama): titik lintasan
            // PAST/ANLSIS/FCAS berstempel waktu + poligon ANLSIS_SGWIND.
            // Gagal ambil detail = topan tetap tampil sebagai titik saja.
            var track = emptyList<TyphoonTrackPoint>()
            var windPolygon = emptyList<Pair<Double, Double>>()
            val detailUrl = o.optString("url")
            if (detailUrl.startsWith("https://") && out.size < 10) {
                runCatching {
                    val features = JSONObject(getText(detailUrl))
                        .optJSONArray("features") ?: JSONArray()
                    val points = ArrayList<TyphoonTrackPoint>()
                    var polygon = emptyList<Pair<Double, Double>>()
                    for (j in 0 until features.length()) {
                        val feature = features.optJSONObject(j) ?: continue
                        val props = feature.optJSONObject("properties") ?: JSONObject()
                        val geometry = feature.optJSONObject("geometry") ?: continue
                        val type = props.optString("TYPE")
                        when (geometry.optString("type")) {
                            "Point" -> {
                                if (type != "PAST" && type != "ANLSIS" &&
                                    type != "FCAS"
                                ) {
                                    continue
                                }
                                val coords = geometry.optJSONArray("coordinates")
                                    ?: continue
                                if (coords.length() < 2) continue
                                points.add(
                                    TyphoonTrackPoint(
                                        lat = coords.optDouble(1, 0.0),
                                        lon = coords.optDouble(0, 0.0),
                                        timeSec = props.optLong("UNIXTIME", 0L),
                                        isForecast = type == "FCAS",
                                        isCurrent = type == "ANLSIS",
                                    )
                                )
                            }
                            "Polygon" -> {
                                if (type != "ANLSIS_SGWIND") continue
                                val ring = geometry.optJSONArray("coordinates")
                                    ?.optJSONArray(0) ?: continue
                                val ringPoints =
                                    ArrayList<Pair<Double, Double>>(ring.length())
                                for (k in 0 until ring.length()) {
                                    val pair = ring.optJSONArray(k) ?: continue
                                    if (pair.length() < 2) continue
                                    ringPoints.add(
                                        pair.optDouble(1, 0.0) to
                                            pair.optDouble(0, 0.0)
                                    )
                                }
                                if (ringPoints.size >= 3) polygon = ringPoints
                            }
                        }
                    }
                    track = points.sortedBy { it.timeSec }
                    windPolygon = polygon
                }
            }
            out.add(
                TyphoonPoint(
                    name = o.optString("name").ifBlank { "Tanpa nama" },
                    category = o.optString("category"),
                    lat = o.optDouble("lat", 0.0),
                    lon = o.optDouble("lon", 0.0),
                    windKt = o.optDouble("wind_kt", Double.NaN).takeIf { !it.isNaN() },
                    pressureMb = o.optDouble("pressure_mb", Double.NaN).takeIf { !it.isNaN() },
                    dirDeg = o.optDouble("dir_deg", Double.NaN).takeIf { !it.isNaN() },
                    speedKmh = o.optDouble("spd_kmh", Double.NaN).takeIf { !it.isNaN() },
                    timeSec = o.optLong("time", 0L),
                    colorHex = o.optString("color").ifBlank { null },
                    track = track,
                    windPolygon = windPolygon,
                )
            )
        }
        out
    }

    /**
     * Presipitasi titik untuk popup di pin layer Radar Hujan.
     * Jalur utama endpoint radar_prec (aplapi.weathernews.jp/lba/wxdata/
     * radar_prec, ver=70504, UA okhttp seperti request lain di sini);
     * terverifikasi dari VM 2026-12-24 endpoint itu menjawab auth NG,
     * jadi bila radar_prec gagal/auth NG dipakai fallback observasi
     * pinpoint global (field observation.precipitation, mm). Kategori
     * fallback diturunkan dari nilai mm: di bawah 1 mm Gerimis, 1 mm ke
     * atas Hujan, 0 mm tanpa label kategori. Bila keduanya gagal fungsi
     * mengembalikan null dan popup TIDAK ditampilkan (tidak ada angka
     * palsu).
     */
    suspend fun loadPrecipPoint(lat: Double, lon: Double): PrecipPoint? =
        withContext(Dispatchers.IO) {
            loadRadarPrecipPoint(lat, lon) ?: loadPinpointPrecipPoint(lat, lon)
        }

    /** radar_prec apa adanya; null bila gagal, auth NG, atau tanpa angka. */
    private fun loadRadarPrecipPoint(lat: Double, lon: Double): PrecipPoint? =
        runCatching {
            val url = "https://aplapi.weathernews.jp/lba/wxdata/radar_prec/" +
                "?ver=70504&lat=$lat&lon=$lon"
            val root = JSONObject(getText(url))
            if (root.optString("auth").equals("NG", ignoreCase = true)) {
                return@runCatching null
            }
            val list = root.optJSONArray("prec_list") ?: return@runCatching null
            val valueKeys = listOf(
                "prec", "value", "precipitation", "amount", "mm", "rain", "intensity",
            )
            val labelKeys = listOf("text", "label", "name", "rank_text", "rank")
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                var mm: Double? = null
                for (key in valueKeys) {
                    if (!item.has(key) || item.isNull(key)) continue
                    val raw = item.opt(key)
                    mm = when (raw) {
                        is Number -> raw.toDouble()
                        is String -> raw.replace(',', '.').toDoubleOrNull()
                        else -> null
                    }
                    if (mm != null) break
                }
                val value = mm ?: continue
                if (value.isNaN() || value < 0.0) continue
                var label: String? = null
                for (key in labelKeys) {
                    val raw = item.opt(key) as? String ?: continue
                    val text = raw.trim()
                    // Label murni angka (kode/rank numerik) tidak
                    // diterjemahkan sendiri; tampilkan angka mm saja.
                    if (text.isNotEmpty() && text.toDoubleOrNull() == null) {
                        label = text
                        break
                    }
                }
                return@runCatching PrecipPoint(mm = value, label = label)
            }
            null
        }.getOrElse { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }

    /**
     * Fallback pinpoint global: observation.precipitation (mm) untuk
     * label popup. Nilai -999/tidak ada = null (popup tidak tampil).
     */
    private fun loadPinpointPrecipPoint(lat: Double, lon: Double): PrecipPoint? =
        runCatching {
            val url = "https://aplapi.weathernews.jp/lbd/global/pinpoint/v1/" +
                "?os=android&version=70504&lat=$lat&lon=$lon"
            val obs = JSONObject(getText(url)).optJSONObject("observation")
                ?: return@runCatching null
            val mm = clean(obs.optDouble("precipitation", Double.NaN))
                ?: return@runCatching null
            if (mm < 0.0) return@runCatching null
            val label = when {
                mm <= 0.0 -> null
                mm < 1.0 -> "Gerimis"
                else -> "Hujan"
            }
            PrecipPoint(mm = mm, label = label)
        }.getOrElse { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }

    // Nilai -999 pada pinpoint berarti data tidak ada.
    private fun clean(value: Double): Double? =
        if (value.isNaN() || value <= -900.0) null else value

    suspend fun loadPinpoint(lat: Double, lon: Double): PinpointData = withContext(Dispatchers.IO) {
        val url = "https://aplapi.weathernews.jp/lbd/global/pinpoint/v1/" +
            "?os=android&version=70504&lat=$lat&lon=$lon"
        val root = JSONObject(getText(url))
        val obs = root.optJSONObject("observation") ?: JSONObject()
        val forecast = root.optJSONObject("forecast") ?: JSONObject()
        val nowSec = System.currentTimeMillis() / 1000L

        // Per jam: forecast.srf (suhu, presipitasi, angin per jam).
        val hourly = ArrayList<PinHour>()
        val srf = forecast.optJSONArray("srf") ?: JSONArray()
        for (i in 0 until srf.length()) {
            val o = srf.optJSONObject(i) ?: continue
            val t = o.optLong("time", 0L)
            if (t < nowSec - 1800L) continue
            hourly.add(
                PinHour(
                    timeSec = t,
                    tempC = clean(o.optDouble("temperature", Double.NaN)),
                    precipMm = clean(o.optDouble("precipitation", Double.NaN)),
                    windMs = clean(o.optDouble("wind_speed", Double.NaN)),
                )
            )
            if (hourly.size >= 24) break
        }

        // Harian: four_days untuk hari terdekat, dilanjutkan mrf untuk hari berikutnya.
        val daily = ArrayList<PinDay>()
        fun addDaily(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val t = o.optLong("time", 0L)
                if (t + 86400L <= nowSec) continue
                if (daily.any { kotlin.math.abs(it.timeSec - t) < 43200L }) continue
                daily.add(
                    PinDay(
                        timeSec = t,
                        tempMaxC = clean(o.optDouble("temperature_max", Double.NaN)),
                        tempMinC = clean(o.optDouble("temperature_min", Double.NaN)),
                        rainChance = clean(o.optDouble("rain_chance", Double.NaN))?.toInt(),
                        precipMm = clean(o.optDouble("precipitation", Double.NaN)),
                    )
                )
            }
        }
        addDaily(forecast.optJSONArray("four_days"))
        addDaily(forecast.optJSONArray("mrf"))
        val dailySorted = daily.sortedBy { it.timeSec }.take(7)

        PinpointData(
            city = root.optString("cityname").ifBlank { "Lokasi terpilih" },
            timezone = root.optString("timezone"),
            tempC = clean(obs.optDouble("temperature", Double.NaN)),
            humidityPct = clean(obs.optDouble("humidity", Double.NaN))?.toInt(),
            pressureHpa = clean(obs.optDouble("pressure", Double.NaN)),
            precipMm = clean(obs.optDouble("precipitation", Double.NaN)),
            windMs = clean(obs.optDouble("wind_speed", Double.NaN)),
            rainChanceToday = dailySorted.firstOrNull()?.rainChance,
            hourly = hourly,
            daily = dailySorted,
        )
    }

    suspend fun searchLocation(query: String): List<GeoResult> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val arr = JSONArray(getText("https://aplapi.weathernews.jp/lbd/geo/v1/search?query=$q"))
        val out = ArrayList<GeoResult>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                GeoResult(
                    name = o.optString("name").ifBlank { o.optString("address") },
                    fullAddress = o.optString("full_address").ifBlank { o.optString("address_with_country") },
                    lat = o.optDouble("lat", 0.0),
                    lon = o.optDouble("lon", 0.0),
                )
            )
        }
        out
    }

    /**
     * Sampling grid Open-Meteo: request multi-koordinat per chunk sel.
     * Batas yang diberikan adalah tepi wilayah; titik sampel = pusat tiap sel.
     */
    suspend fun loadGrid(
        latTop: Double,
        latBottom: Double,
        lonLeft: Double,
        lonRight: Double,
        cols: Int,
        rows: Int,
        hourlyVars: String =
            "temperature_2m,precipitation_probability,precipitation," +
                "weather_code,wind_speed_10m,wind_direction_10m",
    ): GridData = withContext(Dispatchers.IO) {
        val dLat = (latTop - latBottom) / rows
        val dLon = (lonRight - lonLeft) / cols
        val lats = ArrayList<Double>()
        val lons = ArrayList<Double>()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                lats.add((latTop - (r + 0.5) * dLat).coerceIn(-85.0, 85.0))
                var lon = lonLeft + (c + 0.5) * dLon
                while (lon > 180.0) lon -= 360.0
                while (lon < -180.0) lon += 360.0
                lons.add(lon)
            }
        }
        fun fmt(values: List<Double>): String =
            values.joinToString(",") { String.format(Locale.US, "%.4f", it) }

        // forecast_days=4 cukup untuk timeline Sekarang..+72 jam dan
        // variabel dibatasi per layer agar grid rapat tetap ringan.
        // Request dipecah per chunk 32 titik: satu request raksasa
        // (80-130 lokasi x 96 jam) gampang timeout/429 di jaringan HP
        // dan dulu menggagalkan SELURUH layer (banner "Gagal memuat
        // data grid angin" tanpa partikel sama sekali di build #79).
        // Chunk yang gagal dicoba sekali lagi; chunk yang tetap gagal
        // diisi NaN dan medan warna menginterpolasi melewatinya,
        // jadi keberhasilan sebagian tetap tampil menempel geografis.
        val timeFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        var timesSec: List<Long> = emptyList()
        val merged = arrayOfNulls<GridPointData>(lats.size)

        fun floatArray(hourly: JSONObject, key: String, size: Int): FloatArray {
            val arr = hourly.optJSONArray(key)
            return FloatArray(size) { i ->
                val v = arr?.optDouble(i, Double.NaN) ?: Double.NaN
                if (v.isNaN()) Float.NaN else v.toFloat()
            }
        }

        fun fetchChunk(from: Int, until: Int) {
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${fmt(lats.subList(from, until))}" +
                "&longitude=${fmt(lons.subList(from, until))}" +
                "&hourly=$hourlyVars" +
                "&forecast_days=4&timezone=UTC"
            val body = getText(url).trim()
            val locations: JSONArray = if (body.startsWith("[")) JSONArray(body)
            else JSONArray().put(JSONObject(body))
            for (i in 0 until locations.length()) {
                if (from + i >= until) break
                val loc = locations.optJSONObject(i) ?: continue
                val hourly = loc.optJSONObject("hourly") ?: JSONObject()
                val timeArr = hourly.optJSONArray("time") ?: JSONArray()
                if (timesSec.isEmpty() && timeArr.length() > 0) {
                    timesSec = (0 until timeArr.length()).map { idx ->
                        runCatching {
                            (timeFmt.parse(timeArr.optString(idx))?.time ?: 0L) / 1000L
                        }.getOrDefault(0L)
                    }
                }
                val size = timeArr.length()
                if (size == 0) continue
                val codeArr = hourly.optJSONArray("weather_code")
                merged[from + i] = GridPointData(
                    tempC = floatArray(hourly, "temperature_2m", size),
                    weatherCode = IntArray(size) { idx -> codeArr?.optInt(idx, -1) ?: -1 },
                    precipProbPct = floatArray(hourly, "precipitation_probability", size),
                    precipMm = floatArray(hourly, "precipitation", size),
                    windSpeedKmh = floatArray(hourly, "wind_speed_10m", size),
                    windDirDeg = floatArray(hourly, "wind_direction_10m", size),
                )
            }
        }

        var from = 0
        while (from < lats.size) {
            val until = minOf(from + 32, lats.size)
            try {
                fetchChunk(from, until)
            } catch (first: Exception) {
                if (first is kotlinx.coroutines.CancellationException) throw first
                kotlinx.coroutines.delay(700)
                try {
                    fetchChunk(from, until)
                } catch (second: Exception) {
                    if (second is kotlinx.coroutines.CancellationException) throw second
                    // Chunk ini tetap kosong (NaN); chunk lain tetap tampil.
                }
            }
            from = until
        }
        if (timesSec.isEmpty() || merged.all { it == null }) {
            throw IllegalStateException("Data grid kosong")
        }
        val size = timesSec.size
        val points = merged.map { point ->
            point ?: GridPointData(
                tempC = FloatArray(size) { Float.NaN },
                weatherCode = IntArray(size) { -1 },
                precipProbPct = FloatArray(size) { Float.NaN },
                precipMm = FloatArray(size) { Float.NaN },
                windSpeedKmh = FloatArray(size) { Float.NaN },
                windDirDeg = FloatArray(size) { Float.NaN },
            )
        }
        GridData(
            cols = cols,
            rows = rows,
            latTop = latTop,
            latBottom = latBottom,
            lonLeft = lonLeft,
            lonRight = lonRight,
            timesSec = timesSec,
            points = points,
        )
    }
}
