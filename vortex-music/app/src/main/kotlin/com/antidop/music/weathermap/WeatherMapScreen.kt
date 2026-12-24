package com.antidop.music.weathermap

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Paint
import android.location.LocationManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.ui.mode.PersistentModeAccess
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private enum class WmSheet { NONE, QUAKE, TYPHOON, PINPOINT, SEARCH, SETTINGS }

// Timeline grid Cuaca/Angin: scrub per jam 0..72, tanda di 0/24/48/72.
private const val GRID_MAX_OFFSET_HOUR = 72

/**
 * Layar mode Peta Cuaca: peta Canvas slippy-tile buatan sendiri dengan
 * layer radar/satelit/petir/peringatan (tile Weathernews), cuaca & angin
 * (grid Open-Meteo), gempa, dan topan. Pin lokasi + prakiraan pinpoint,
 * pencarian lokasi, timeline scrub + play, legenda, dan pengaturan layer.
 */
@Composable
fun WeatherMapScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tileStore = remember { TileStore(context.applicationContext) }
    val thunderStore = remember { ThunderStore() }
    val warningStore = remember { WarningStore() }
    val initial = remember { initialLocation(context) }

    var centerLat by remember { mutableDoubleStateOf(initial.first) }
    var centerLon by remember { mutableDoubleStateOf(initial.second) }
    var zoom by remember { mutableFloatStateOf(7f) }
    var pinLat by remember { mutableDoubleStateOf(initial.first) }
    var pinLon by remember { mutableDoubleStateOf(initial.second) }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }

    var layer by remember { mutableStateOf(WmLayer.RADAR) }
    val framesMap = remember { mutableStateMapOf<WmLayer, List<TileFrame>>() }
    val frameIndexMap = remember { mutableStateMapOf<WmLayer, Int>() }
    val loadingMap = remember { mutableStateMapOf<WmLayer, Boolean>() }
    val errorMap = remember { mutableStateMapOf<WmLayer, String>() }
    var playing by remember { mutableStateOf(false) }
    var gridOffsetHour by remember { mutableIntStateOf(0) }
    var precipPoint by remember { mutableStateOf<PrecipPoint?>(null) }
    var showWarningInfo by remember { mutableStateOf(false) }

    var grid by remember { mutableStateOf<GridData?>(null) }
    // Layer pemilik grid saat ini; grid layer lain tidak digambar ulang
    // sebagai data layer yang sedang aktif selagi fetch berjalan.
    var gridLayer by remember { mutableStateOf<WmLayer?>(null) }
    var gridLoading by remember { mutableStateOf(false) }
    var gridError by remember { mutableStateOf<String?>(null) }
    var gridJob by remember { mutableStateOf<Job?>(null) }
    // Cache grid per layer + zoom saat disampel: pindah layer bolak-balik
    // atau geser di dalam wilayah sampul tidak fetch ulang (dulu bucket
    // kamera memicu fetch beruntun sampai Open-Meteo menolak dan layer
    // Angin tinggal banner error). Sampel ulang hanya bila viewport
    // keluar dari sampul grid atau zoom berubah jauh (lihat efek di bawah).
    val gridCache = remember { mutableStateMapOf<WmLayer, GridData>() }
    val gridZoomCache = remember { mutableStateMapOf<WmLayer, Float>() }
    var gridFetchGen by remember { mutableIntStateOf(0) }

    var quakes by remember { mutableStateOf<List<QuakePoint>>(emptyList()) }
    var quakeFilter by remember { mutableStateOf(quakeFilters[0]) }
    var selectedQuake by remember { mutableStateOf<QuakePoint?>(null) }
    var typhoons by remember { mutableStateOf<List<TyphoonPoint>>(emptyList()) }

    var sheet by remember { mutableStateOf(WmSheet.NONE) }
    var pinpoint by remember { mutableStateOf<PinpointData?>(null) }
    var pinpointLoading by remember { mutableStateOf(false) }
    var pinpointError by remember { mutableStateOf<String?>(null) }
    var pinpointLat by remember { mutableDoubleStateOf(Double.NaN) }
    var pinpointLon by remember { mutableDoubleStateOf(Double.NaN) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<GeoResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var overlayOpacity by remember { mutableFloatStateOf(1f) }
    var showLegend by remember { mutableStateOf(true) }
    var particlesOn by remember { mutableStateOf(true) }

    // Naik saat tombol refresh ditekan: memicu ulang efek muat tile
    // sesudah cache tile layer aktif dibersihkan.
    var tileRefreshTick by remember { mutableIntStateOf(0) }
    var flyJob by remember { mutableStateOf<Job?>(null) }
    var flyGen by remember { mutableIntStateOf(0) }

    val labelPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(5f, 0f, 1f, android.graphics.Color.argb(180, 0, 0, 0))
        }
    }

    // Paint native untuk menggambar tile/bitmap medan ke RectF float
    // persis (drawImage Compose hanya IntOffset/IntSize, pembulatannya
    // membuat tile bertumpuk 1-3px dan alfa overlay menumpuk jadi garis
    // kotak seam di setiap tepi tile).
    val tilePaint = remember {
        Paint().apply { isFilterBitmap = true; isAntiAlias = false }
    }
    val fieldPaint = remember {
        Paint().apply { isFilterBitmap = true; isAntiAlias = false }
    }
    // Tile radar/satelit digambar tanpa filter: blob hujan & awan aslinya
    // pixel tegas saat overzoom, bukan blur halus.
    val pixelPaint = remember {
        Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    }

    fun flyTo(lat: Double, lon: Double, targetZoom: Float, durationMs: Int = 750) {
        flyJob?.cancel()
        val gen = ++flyGen
        val startLat = centerLat
        val startLon = centerLon
        val startZoom = zoom
        val dLon = Slippy.wrapLon(lon - startLon)
        flyJob = scope.launch {
            val startTime = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                if (gen != flyGen) break
                val fraction = ((now - startTime) / 1_000_000.0 / durationMs).coerceIn(0.0, 1.0)
                val eased = fraction * fraction * (3.0 - 2.0 * fraction)
                centerLat = startLat + (lat - startLat) * eased
                centerLon = Slippy.wrapLon(startLon + dLon * eased)
                zoom = startZoom + (targetZoom - startZoom) * eased.toFloat()
                if (fraction >= 1.0) break
            }
        }
    }

    suspend fun fetchGrid() {
        val w = mapSize.width.toFloat()
        val h = mapSize.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val topLeft = Slippy.unproject(0f, 0f, centerLat, centerLon, zoom, w, h)
        val bottomRight = Slippy.unproject(w, h, centerLat, centerLon, zoom, w, h)
        var latTop = topLeft.first
        var latBottom = bottomRight.first
        var lonLeft = topLeft.second
        var lonRight = bottomRight.second
        if (lonRight < lonLeft) lonRight += 360.0
        // Padding sampul di luar viewport: medan warna digambar pada
        // koordinat geografis sampulnya sendiri, jadi saat kamera
        // digeser medan ikut menempel peta (bukan diregangkan ke layar)
        // dan tepi bitmap yang memudar tetap di luar layar.
        val padFactor = if (layer == WmLayer.ANGIN) 0.28 else 0.18
        val latPad = (latTop - latBottom) * padFactor
        val lonPad = (lonRight - lonLeft) * padFactor
        latTop = min(84.0, latTop + latPad)
        latBottom = max(-84.0, latBottom - latPad)
        lonLeft -= lonPad
        lonRight += lonPad
        if (lonRight - lonLeft > 350.0) {
            lonLeft = -180.0
            lonRight = 180.0
        }
        val forLayer = layer
        val forZoom = zoom
        // Generasi fetch: hasil fetch lama yang selesai belakangan
        // (mis. retry manual + efek sampul bersamaan) tidak menimpa
        // grid yang lebih baru.
        val gen = ++gridFetchGen
        gridLoading = true
        try {
            // Cuaca hanya weather_code yang dirender; variabel lain
            // murni beban respons (akar timeout di jaringan HP).
            val vars = if (forLayer == WmLayer.CUACA) {
                "weather_code"
            } else {
                "wind_speed_10m,wind_direction_10m"
            }
            // Kerapatan titik sampel; kehalusan visual datang dari
            // interpolasi bilinear bitmap medan, bukan dari kotak sel.
            // loadGrid sendiri sudah memecah request per chunk dan
            // menoleransi chunk gagal, jadi di sini cukup satu percobaan
            // ulang grid lebih mungil bila semuanya gagal.
            val fetched = try {
                if (forLayer == WmLayer.CUACA) {
                    WmClient.loadGrid(latTop, latBottom, lonLeft, lonRight,
                        cols = 13, rows = 10, hourlyVars = vars)
                } else {
                    WmClient.loadGrid(latTop, latBottom, lonLeft, lonRight,
                        cols = 11, rows = 9, hourlyVars = vars)
                }
            } catch (first: Exception) {
                if (first is kotlinx.coroutines.CancellationException) throw first
                delay(1200)
                WmClient.loadGrid(latTop, latBottom, lonLeft, lonRight,
                    cols = 8, rows = 6, hourlyVars = vars)
            }
            // Fetch basi (layer sudah pindah) tidak boleh menimpa
            // grid/error layer aktif — akar banner sisa di foto.
            if (gen != gridFetchGen) return
            gridCache[forLayer] = fetched
            gridZoomCache[forLayer] = forZoom
            if (layer == forLayer) {
                grid = fetched
                gridLayer = forLayer
                gridError = null
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // Data terakhir tetap ditampilkan; banner error hanya bila
            // benar-benar belum ada data untuk layer ini.
            if (gen != gridFetchGen) return
            gridError = if (layer == forLayer && (grid == null || gridLayer != forLayer)) {
                "Gagal memuat data grid ${forLayer.title.lowercase()}. Periksa koneksi internetmu."
            } else {
                null
            }
        } finally {
            if (gen == gridFetchGen) gridLoading = false
        }
    }

    fun loadLayer(target: WmLayer, force: Boolean = false) {
        if (loadingMap[target] == true) return
        when (target) {
            WmLayer.CUACA, WmLayer.ANGIN -> {
                // Satu sumber fetch: efek sampul grid di bawah.
                // Dulu loadLayer + efek itu fetch ganda konkuren dan yang
                // gagal belakangan memasang banner di atas grid tampil.
                // Retry manual tetap memanggil fetchGrid langsung.
                return
            }
            WmLayer.GEMPA -> if (!force && quakes.isNotEmpty()) return
            WmLayer.TOPAN -> if (!force && typhoons.isNotEmpty()) return
            else -> if (!force && framesMap[target]?.isNotEmpty() == true) return
        }
        loadingMap[target] = true
        errorMap.remove(target)
        scope.launch {
            try {
                when (target) {
                    WmLayer.GEMPA -> quakes = WmClient.loadQuakes()
                    WmLayer.TOPAN -> typhoons = WmClient.loadTyphoons()
                    else -> {
                        val frames = WmClient.loadFrames(target)
                        if (frames.isEmpty() && target != WmLayer.PETIR) {
                            throw IllegalStateException("Katalog kosong")
                        }
                        framesMap[target] = frames
                        val nowSec = System.currentTimeMillis() / 1000L
                        frameIndexMap[target] = frames.indices.minByOrNull { idx ->
                            abs(frames[idx].timeSec - nowSec)
                        } ?: frames.lastIndex
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                errorMap[target] =
                    "Gagal memuat data ${target.title.lowercase()}. Periksa koneksi internetmu."
            } finally {
                loadingMap[target] = false
            }
        }
    }

    fun loadPinpoint(lat: Double, lon: Double, force: Boolean = false) {
        if (!force && pinpoint != null && pinpointLat == lat && pinpointLon == lon) return
        pinpointLat = lat
        pinpointLon = lon
        pinpointLoading = true
        pinpointError = null
        scope.launch {
            try {
                pinpoint = WmClient.loadPinpoint(lat, lon)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                pinpointError = "Gagal memuat prakiraan lokasi ini. Periksa koneksi internetmu."
            } finally {
                pinpointLoading = false
            }
        }
    }

    fun selectLayer(target: WmLayer) {
        if (target == layer) {
            if (target == WmLayer.GEMPA) sheet = WmSheet.QUAKE
            if (target == WmLayer.TOPAN) sheet = WmSheet.TYPHOON
            return
        }
        playing = false
        showWarningInfo = false
        if (target != WmLayer.GEMPA) selectedQuake = null
        if (sheet == WmSheet.QUAKE || sheet == WmSheet.TYPHOON) sheet = WmSheet.NONE
        layer = target
    }

    LaunchedEffect(Unit) {
        launch(kotlinx.coroutines.Dispatchers.IO) { tileStore.pruneDiskIfNeeded() }
        loadLayer(WmLayer.RADAR)
    }
    LaunchedEffect(layer) {
        loadLayer(layer)
        if (layer == WmLayer.GEMPA) sheet = WmSheet.QUAKE
        // Topan aslinya langsung terbang ke badainya + kartu bawah
        // thumbnail+nama, bukan sheet daftar menutupi peta.
    }
    var topanFlown by remember { mutableStateOf(false) }
    LaunchedEffect(layer, typhoons) {
        if (layer != WmLayer.TOPAN) {
            topanFlown = false
        } else if (!topanFlown && typhoons.isNotEmpty()) {
            topanFlown = true
            val storm = typhoons.first()
            flyTo(storm.lat, storm.lon, 5f, durationMs = 900)
        }
    }

    // Grid cuaca/angin mengikuti wilayah terlihat: sampel ulang hanya
    // bila viewport sudah keluar dari sampul geografis grid yang ada
    // (atau zoom berubah >= 0,9 dari zoom sampling, agar detail medan
    // mengikuti zoom), sesudah kamera berhenti 600 ms. Selama viewport
    // masih di dalam sampul, grid lama tetap digambar pada koordinat
    // sampulnya sendiri — menempel peta saat pan/zoom, tanpa fetch
    // beruntun yang dulu membuat Open-Meteo menolak layer Angin.
    LaunchedEffect(layer, centerLat, centerLon, zoom, mapSize) {
        if (layer != WmLayer.CUACA && layer != WmLayer.ANGIN) return@LaunchedEffect
        if (mapSize.width <= 0 || mapSize.height <= 0) return@LaunchedEffect
        // Pulihkan cache layer ini seketika selagi menunggu debounce.
        if (gridLayer != layer) {
            gridCache[layer]?.let { cached ->
                grid = cached
                gridLayer = layer
                gridError = null
            }
        }
        delay(600)
        val w = mapSize.width.toFloat()
        val h = mapSize.height.toFloat()
        val g = grid
        val covered = if (g != null && gridLayer == layer) {
            val topLeft = Slippy.unproject(0f, 0f, centerLat, centerLon, zoom, w, h)
            val bottomRight = Slippy.unproject(w, h, centerLat, centerLon, zoom, w, h)
            var vpLonLeft = topLeft.second
            var vpLonRight = bottomRight.second
            if (vpLonRight < vpLonLeft) vpLonRight += 360.0
            // Samakan rentang lon viewport dengan rentang sampul grid.
            while (vpLonLeft < g.lonLeft - 180.0) { vpLonLeft += 360.0; vpLonRight += 360.0 }
            while (vpLonLeft > g.lonRight + 180.0) { vpLonLeft -= 360.0; vpLonRight -= 360.0 }
            val fetchZoom = gridZoomCache[layer] ?: zoom
            topLeft.first <= g.latTop && bottomRight.first >= g.latBottom &&
                vpLonLeft >= g.lonLeft && vpLonRight <= g.lonRight &&
                abs(zoom - fetchZoom) < 0.9f
        } else {
            false
        }
        if (covered) return@LaunchedEffect
        fetchGrid()
        // Sekali coba lagi otomatis sesudah jeda bila belum ada data
        // sama sekali, sebelum pengguna harus menekan "Coba lagi".
        if (gridError != null && gridLayer != layer) {
            delay(5000)
            fetchGrid()
        }
    }

    // Animasi play timeline.
    LaunchedEffect(playing, layer) {
        if (!playing) return@LaunchedEffect
        while (true) {
            delay(700)
            when (layer) {
                WmLayer.CUACA, WmLayer.ANGIN ->
                    gridOffsetHour = (gridOffsetHour + 3) % (GRID_MAX_OFFSET_HOUR + 1)
                WmLayer.RADAR, WmLayer.SATELIT, WmLayer.PETIR -> {
                    val frames = framesMap[layer]
                    if (!frames.isNullOrEmpty()) {
                        val current = frameIndexMap[layer] ?: 0
                        frameIndexMap[layer] = (current + 1) % frames.size
                    }
                }
                else -> playing = false
            }
        }
    }

    // Pencarian lokasi dengan debounce.
    LaunchedEffect(searchQuery) {
        if (sheet != WmSheet.SEARCH) return@LaunchedEffect
        if (searchQuery.trim().length < 2) {
            searchResults = emptyList()
            searching = false
            searchError = null
            return@LaunchedEffect
        }
        delay(400)
        searching = true
        searchError = null
        try {
            searchResults = WmClient.searchLocation(searchQuery)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            searchResults = emptyList()
            searchError = "Pencarian gagal. Periksa koneksi internetmu."
        } finally {
            searching = false
        }
    }

    val nowSec = System.currentTimeMillis() / 1000L
    val isGridLayer = layer == WmLayer.CUACA || layer == WmLayer.ANGIN
    val isTileLayer = layer == WmLayer.RADAR || layer == WmLayer.SATELIT ||
        layer == WmLayer.PETIR || layer == WmLayer.PERINGATAN
    val hasTimeline = layer == WmLayer.RADAR || layer == WmLayer.SATELIT ||
        layer == WmLayer.PETIR || isGridLayer
    val frames = framesMap[layer].orEmpty()
    val frameIndex = (frameIndexMap[layer] ?: 0).coerceIn(0, max(0, frames.lastIndex))
    val currentFrame = frames.getOrNull(frameIndex)
    val gridHourIdx = grid?.hourIndexFor(nowSec + gridOffsetHour * 3600L) ?: 0

    val filteredQuakes = remember(quakes, quakeFilter, nowSec / 60) {
        val minTime = nowSec - quakeFilter.maxAgeHours * 3600L
        quakes.filter { it.magnitude >= quakeFilter.minMagnitude && it.timeSec >= minTime }
    }

    // Komponen angin layar (u = ke timur, v = ke selatan) per titik grid.
    val windComponents = remember(grid, gridHourIdx) {
        val g = grid
        if (g == null) {
            FloatArray(0) to FloatArray(0)
        } else {
            val u = FloatArray(g.points.size)
            val v = FloatArray(g.points.size)
            u.fill(Float.NaN)
            v.fill(Float.NaN)
            g.points.forEachIndexed { idx, point ->
                val spd = point.windSpeedKmh.getOrElse(gridHourIdx) { Float.NaN }
                val dir = point.windDirDeg.getOrElse(gridHourIdx) { Float.NaN }
                if (!spd.isNaN() && !dir.isNaN()) {
                    // Arah meteorologi = dari mana angin datang.
                    // u = komponen ke timur, v = komponen ke selatan.
                    val rad = Math.toRadians(dir.toDouble())
                    u[idx] = (-sin(rad) * spd).toFloat()
                    v[idx] = (cos(rad) * spd).toFloat()
                }
            }
            u to v
        }
    }

    // Partikel angin.
    val particles = remember { ArrayList<WindParticle>() }
    var particleTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(layer, particlesOn, grid, gridHourIdx) {
        val g = grid
        if (layer != WmLayer.ANGIN || !particlesOn || g == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val t = withFrameNanos { it }
            val dt = ((t - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
            last = t
            updateParticles(
                particles = particles,
                dt = dt,
                grid = g,
                windU = windComponents.first,
                windV = windComponents.second,
                centerLat = centerLat,
                centerLon = centerLon,
                zoom = zoom,
                widthPx = mapSize.width.toFloat(),
                heightPx = mapSize.height.toFloat(),
            )
            particleTick++
        }
    }

    // Tile yang dibutuhkan layar saat ini (basemap + overlay frame terpilih).
    val baseTileZoom = zoom.roundToInt().coerceIn(2, 14)
    val baseTiles = if (mapSize.width > 0) {
        Slippy.placedTiles(
            centerLat, centerLon, zoom,
            mapSize.width.toFloat(), mapSize.height.toFloat(), baseTileZoom,
            margin = 1,
        )
    } else {
        emptyList()
    }
    val overlayTileZoom = min(baseTileZoom, WmClient.overlayMaxZoom(layer)).coerceAtLeast(3)
    val overlayTiles = if (isTileLayer && currentFrame != null && mapSize.width > 0) {
        Slippy.placedTiles(
            centerLat, centerLon, zoom,
            mapSize.width.toFloat(), mapSize.height.toFloat(), overlayTileZoom, margin = 1,
        )
    } else {
        emptyList()
    }
    val nextFrame = frames.getOrNull(frameIndex + 1)
    val neededUrls = remember(baseTiles, overlayTiles, currentFrame, nextFrame, layer) {
        val urls = ArrayList<String>()
        baseTiles.forEach { urls.add(Basemap.tileUrl(it.z, it.urlX, it.y)) }
        // Petir & peringatan adalah tile vektor, dimuat store masing-masing.
        if (currentFrame != null && layer != WmLayer.PETIR && layer != WmLayer.PERINGATAN) {
            overlayTiles.forEach { urls.add(currentFrame.tileUrl(it.z, it.urlX, it.y)) }
            // Prefetch frame berikutnya agar scrub/play radar-satelit mulus.
            if (nextFrame != null) {
                overlayTiles.forEach { urls.add(nextFrame.tileUrl(it.z, it.urlX, it.y)) }
            }
        }
        urls.distinct()
    }
    LaunchedEffect(neededUrls, tileRefreshTick) {
        delay(80)
        val missing = neededUrls.filter { !tileStore.isKnown(it) }
        if (missing.isEmpty()) return@LaunchedEffect
        val semaphore = Semaphore(8)
        coroutineScope {
            missing.forEach { url ->
                async { semaphore.withPermit { tileStore.load(url) } }
            }
        }
    }

    val thunderUrls = remember(overlayTiles, currentFrame, layer) {
        if (layer == WmLayer.PETIR && currentFrame != null) {
            overlayTiles.map { currentFrame.tileUrl(it.z, it.urlX, it.y) }.distinct()
        } else {
            emptyList()
        }
    }
    LaunchedEffect(thunderUrls, tileRefreshTick) {
        delay(60)
        val missing = thunderUrls.filter { !thunderStore.isKnown(it) }
        if (missing.isEmpty()) return@LaunchedEffect
        val semaphore = Semaphore(8)
        coroutineScope {
            missing.forEach { url ->
                async { semaphore.withPermit { thunderStore.load(url) } }
            }
        }
    }

    val warningUrls = remember(overlayTiles, currentFrame, layer) {
        if (layer == WmLayer.PERINGATAN && currentFrame != null) {
            overlayTiles.map { currentFrame.tileUrl(it.z, it.urlX, it.y) }.distinct()
        } else {
            emptyList()
        }
    }
    LaunchedEffect(warningUrls, tileRefreshTick) {
        delay(60)
        val missing = warningUrls.filter { !warningStore.isKnown(it) }
        if (missing.isEmpty()) return@LaunchedEffect
        val semaphore = Semaphore(8)
        coroutineScope {
            missing.forEach { url ->
                async { semaphore.withPermit { warningStore.load(url) } }
            }
        }
    }

    // Popup presipitasi titik di pin (khusus Radar Hujan). Endpoint
    // gagal = null = popup tidak tampil, tidak ada angka palsu.
    LaunchedEffect(layer, pinLat, pinLon) {
        precipPoint = null
        if (layer == WmLayer.RADAR) {
            precipPoint = WmClient.loadPrecipPoint(pinLat, pinLon)
        }
    }

    // Medan warna halus Cuaca + Angin: bitmap interpolasi bilinear
    // antar pusat sampel (tanpa sel kotak/tepi sub-grid), dibangun
    // dalam ruang Mercator agar sejajar persis tile basemap.
    val gridField = remember(grid, gridHourIdx, layer, gridLayer) {
        val g = grid
        if (g != null && gridLayer == layer &&
            (layer == WmLayer.CUACA || layer == WmLayer.ANGIN)
        ) {
            buildGridFieldBitmap(g, gridHourIdx, layer)
        } else {
            null
        }
    }

    // Peringatan unik yang terlihat, untuk kartu penjelasan tombol ?.
    warningStore.version.intValue
    val visibleWarnings = remember(warningUrls, warningStore.version.intValue) {
        warningUrls.flatMap { warningStore.peek(it).orEmpty() }
            .distinctBy { it.headline.ifBlank { it.title } + "|" + it.areaName + "|" + it.colorHex }
    }
    val warningsLoaded = warningUrls.isNotEmpty() &&
        warningUrls.all { warningStore.isKnown(it) }

    // Petir: katalog kosong / semua tile terlihat sah tapi tanpa sambaran.
    thunderStore.version.intValue
    val thunderEmptyVisible = layer == WmLayer.PETIR &&
        framesMap.containsKey(WmLayer.PETIR) &&
        loadingMap[WmLayer.PETIR] != true &&
        (frames.isEmpty() ||
            (thunderUrls.isNotEmpty() &&
                thunderUrls.all { thunderStore.isKnown(it) } &&
                thunderUrls.all { thunderStore.peek(it).isNullOrEmpty() }))

    val activeLoading = loadingMap[layer] == true || (isGridLayer && gridLoading)
    val activeError = if (isGridLayer) gridError else errorMap[layer]
    val showCenterLoading = (loadingMap[layer] == true && frames.isEmpty() && isTileLayer) ||
        (isGridLayer && gridLoading && gridLayer != layer) ||
        (layer == WmLayer.GEMPA && loadingMap[layer] == true && quakes.isEmpty() && sheet == WmSheet.NONE)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Basemap.background),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { mapSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoomChange, _ ->
                        flyGen++
                        flyJob?.cancel()
                        val w = mapSize.width.toFloat()
                        val h = mapSize.height.toFloat()
                        if (w <= 0f || h <= 0f || zoomChange <= 0f) return@detectTransformGestures
                        val oldZoom = zoom
                        val newZoom = (oldZoom + log2(zoomChange)).coerceIn(2.5f, 14f)
                        val worldOld = Slippy.worldSizePx(oldZoom)
                        val worldNew = Slippy.worldSizePx(newZoom)
                        val centerWorldX = (centerLon + 180.0) / 360.0 * worldOld
                        val centerWorldY = Slippy.mercYFraction(centerLat) * worldOld
                        val pointWorldX = centerWorldX + (centroid.x - w / 2.0)
                        val pointWorldY = centerWorldY + (centroid.y - h / 2.0)
                        val scale = worldNew / worldOld
                        val newCenterWorldX = pointWorldX * scale - (centroid.x - w / 2.0) - pan.x
                        val newCenterWorldY = pointWorldY * scale - (centroid.y - h / 2.0) - pan.y
                        centerLon = Slippy.wrapLon(newCenterWorldX / worldNew * 360.0 - 180.0)
                        centerLat = Slippy.latFromMercYFraction(newCenterWorldY / worldNew)
                            .coerceIn(-82.0, 82.0)
                        zoom = newZoom
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            val w = mapSize.width.toFloat()
                            val h = mapSize.height.toFloat()
                            if (w > 0f) {
                                val pinPx = Slippy.project(pinLat, pinLon, centerLat, centerLon, zoom, w, h)
                                if ((offset - pinPx).getDistance() < 64f) {
                                    sheet = WmSheet.PINPOINT
                                    loadPinpoint(pinLat, pinLon)
                                }
                            }
                        },
                        onDoubleTap = { offset ->
                            val w = mapSize.width.toFloat()
                            val h = mapSize.height.toFloat()
                            if (w > 0f) {
                                val (lat, lon) = Slippy.unproject(
                                    offset.x, offset.y, centerLat, centerLon, zoom, w, h,
                                )
                                flyTo(
                                    lat = centerLat + (lat - centerLat) * 0.5,
                                    lon = Slippy.wrapLon(
                                        centerLon + Slippy.wrapLon(lon - centerLon) * 0.5
                                    ),
                                    targetZoom = (zoom + 1f).coerceAtMost(14f),
                                    durationMs = 380,
                                )
                            }
                        },
                        onLongPress = { offset ->
                            val w = mapSize.width.toFloat()
                            val h = mapSize.height.toFloat()
                            if (w > 0f) {
                                val (lat, lon) = Slippy.unproject(
                                    offset.x, offset.y, centerLat, centerLon, zoom, w, h,
                                )
                                pinLat = lat
                                pinLon = lon
                                sheet = WmSheet.PINPOINT
                                loadPinpoint(lat, lon, force = true)
                            }
                        },
                    )
                },
        ) {
            // Baca versi cache + tick partikel agar Canvas menggambar ulang.
            tileStore.version.intValue
            thunderStore.version.intValue
            warningStore.version.intValue
            particleTick
            val w = size.width
            val h = size.height
            // Satelit: latar gelap di balik tile awan abu-putih opak;
            // label gelap digambar ulang di atas awan (lihat bawah).
            drawRect(
                color = if (layer == WmLayer.SATELIT) Color(0xFF0B1D26)
                else Basemap.background
            )
            for (tile in baseTiles) {
                val bmp = tileStore.peek(Basemap.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
                // Tile dasar opak: perluas 0,6px menutup celah subpiksel
                // antar tile tanpa seam; alfa penuh jadi tumpukan tepi
                // tidak mengubah warna.
                drawTileExact(
                    bmp, tile, tilePaint,
                    alpha = 1f,
                    nativeFilter = Basemap.tintNativeFilter,
                    expandPx = 0.6f,
                )
            }
            when {
                layer == WmLayer.PETIR && currentFrame != null -> {
                    // Titik vektor sambaran di atas basemap (label tetap di atasnya).
                    drawThunderTiles(
                        tiles = overlayTiles,
                        frame = currentFrame,
                        store = thunderStore,
                        opacity = overlayOpacity,
                        zoom = zoom,
                    )
                }
                layer == WmLayer.PERINGATAN && currentFrame != null -> {
                    drawWarningTiles(
                        tiles = overlayTiles,
                        frame = currentFrame,
                        store = warningStore,
                        opacity = overlayOpacity,
                    )
                }
                isTileLayer && currentFrame != null -> {
                    for (tile in overlayTiles) {
                        val bmp = tileStore.peek(
                            currentFrame.tileUrl(tile.z, tile.urlX, tile.y)
                        ) ?: continue
                        // Overzoom: tile native diperbesar mulus melewati
                        // zoom aslinya, digambar persis sebesar wilayah
                        // geografisnya tanpa tumpang tindih tepi (alfa
                        // ganda di tepi = garis kotak seam).
                        drawTileExact(
                            bmp, tile, pixelPaint,
                            alpha = overlayOpacity,
                            nativeFilter = null,
                            expandPx = 0f,
                        )
                    }
                }
                isGridLayer && grid != null && gridLayer == layer -> {
                    // Cuaca dan Angin: medan opak pada sampul geografis
                    // grid-nya (Mercator persis), label di atasnya.
                    val field = gridField
                    if (field != null) {
                        // Medan Cuaca & Angin aslinya OPAK menutupi basemap
                        // (bukan transparan): label digambar ulang di atasnya.
                        drawGridField(
                            field = field,
                            grid = grid!!,
                            paint = fieldPaint,
                            opacity = overlayOpacity,
                            centerLat = centerLat,
                            centerLon = centerLon,
                            zoom = zoom,
                        )
                        if (layer == WmLayer.CUACA) {
                            drawCuacaGridLines(centerLat, centerLon, zoom)
                        }
                    }
                    if (layer == WmLayer.ANGIN) {
                        if (particlesOn) {
                            drawParticles(
                                particles, centerLat, centerLon, zoom,
                            )
                        }
                    }
                }
                layer == WmLayer.GEMPA -> {
                    drawQuakeMarkers(
                        quakes = filteredQuakes,
                        selected = selectedQuake,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        zoom = zoom,
                    )
                }
                layer == WmLayer.TOPAN -> {
                    labelPaint.textSize = 13.sp.toPx()
                    drawTyphoonMarkers(
                        typhoons = typhoons,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        zoom = zoom,
                        labelPaint = labelPaint,
                    )
                }
            }
            // Crosshair tengah layar halus (Radar/Cuaca/Angin aslinya).
            if (layer == WmLayer.RADAR || layer == WmLayer.CUACA ||
                layer == WmLayer.ANGIN
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, size.height),
                    strokeWidth = 1.2f,
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = 1.2f,
                )
            }
            when (layer) {
                WmLayer.CUACA -> {
                    // Masker laut di atas medan+grid: biru kategori hanya
                    // di darat, tepi tangga mengikuti garis pantai persis.
                    for (tile in baseTiles) {
                        val bmp = tileStore.peek(
                            Basemap.tileUrl(tile.z, tile.urlX, tile.y)
                        ) ?: continue
                        drawTileExact(
                            bmp, tile, tilePaint,
                            alpha = 1f,
                            nativeFilter = Basemap.seaMaskNativeFilter,
                            expandPx = 0.6f,
                        )
                    }
                    drawBasemapLabels(baseTiles, tileStore, tilePaint, dark = false)
                }
                WmLayer.ANGIN -> {
                    // Outline hitam garis pantai di atas medan opak:
                    // bentuk laut hitam digeser 4 arah, interiornya
                    // dilubangi masker laut (DST_OUT) sehingga medan laut
                    // tetap tampil dan hanya rim pantai yang tersisa.
                    // Tanpa label kota, seperti aslinya.
                    val outlinePaint = Paint().apply {
                        isFilterBitmap = true
                        isAntiAlias = false
                    }
                    val shift = 1.6f
                    drawContext.canvas.nativeCanvas.saveLayer(null, null)
                    for ((dx, dy) in listOf(
                        -shift to 0f, shift to 0f, 0f to -shift, 0f to shift,
                    )) {
                        for (tile in baseTiles) {
                            val bmp = tileStore.peek(
                                Basemap.tileUrl(tile.z, tile.urlX, tile.y)
                            ) ?: continue
                            drawTileExact(
                                bmp, tile, outlinePaint,
                                alpha = 0.9f,
                                nativeFilter = Basemap.seaBlackNativeFilter,
                                expandPx = 0f,
                                dxPx = dx,
                                dyPx = dy,
                            )
                        }
                    }
                    outlinePaint.xfermode = android.graphics.PorterDuffXfermode(
                        android.graphics.PorterDuff.Mode.DST_OUT
                    )
                    for (tile in baseTiles) {
                        val bmp = tileStore.peek(
                            Basemap.tileUrl(tile.z, tile.urlX, tile.y)
                        ) ?: continue
                        drawTileExact(
                            bmp, tile, outlinePaint,
                            alpha = 1f,
                            nativeFilter = Basemap.seaMaskNativeFilter,
                            expandPx = 0f,
                        )
                    }
                    drawContext.canvas.nativeCanvas.restore()
                }
                WmLayer.SATELIT ->
                    drawBasemapLabels(baseTiles, tileStore, tilePaint, dark = true)
                else ->
                    drawBasemapLabels(baseTiles, tileStore, tilePaint, dark = false)
            }
            // Penanda titik tengah halus tidak digambar; pin adalah composable di atas.
            if (w <= 0f || h <= 0f) return@Canvas
        }

        // Pin lokasi merah.
        if (mapSize.width > 0) {
            val density = LocalDensity.current
            val pinPx = Slippy.project(
                pinLat, pinLon, centerLat, centerLon, zoom,
                mapSize.width.toFloat(), mapSize.height.toFloat(),
            )
            if (pinPx.x in -80f..(mapSize.width + 80f) && pinPx.y in -80f..(mapSize.height + 80f)) {
                val iconPx = with(density) { 38.dp.toPx() }
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = "Pin lokasi",
                    tint = Color(0xFFE53935),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pinPx.x - iconPx / 2f).roundToInt(),
                                (pinPx.y - iconPx).roundToInt(),
                            )
                        }
                        .size(38.dp),
                )
            }
        }

        // Header gelap + chip layer.
        Column(modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0C1220).copy(alpha = 0.97f))
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color.White,
                    )
                }
                Text(
                    text = "Peta",
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            LayerChips(selected = layer, onSelect = { selectLayer(it) })
        }

        // Refresh + gear kanan atas.
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 140.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RoundMapButton(
                icon = Icons.Rounded.Refresh,
                description = "Muat ulang layer",
                loading = activeLoading,
                onClick = {
                    // Paksa muat ulang tile: bersihkan cache tile yang
                    // sedang dibutuhkan layer aktif (memori + disk untuk
                    // tile bitmap) lalu picu ulang efek pemuatnya.
                    tileStore.invalidate(neededUrls)
                    thunderStore.invalidate(thunderUrls)
                    warningStore.invalidate(warningUrls)
                    tileRefreshTick++
                    if (isGridLayer) {
                        gridJob?.cancel()
                        gridJob = scope.launch { fetchGrid() }
                    } else {
                        loadLayer(layer, force = true)
                    }
                },
            )
            // Gear kanan atas hanya di layer tile/gempa/topan seperti
            // aslinya; Cuaca/Angin cukup refresh (pengaturan tetap ada
            // di bottom bar).
            if (layer != WmLayer.CUACA && layer != WmLayer.ANGIN) {
                RoundMapButton(
                    icon = Icons.Rounded.Settings,
                    description = "Pengaturan peta",
                    onClick = { sheet = WmSheet.SETTINGS },
                )
            }
        }

        if (sheet == WmSheet.NONE && !showWarningInfo) {
            val controlsBottom = (if (hasTimeline) 188.dp else 118.dp) +
                if (activeError != null) 58.dp else 0.dp
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = controlsBottom),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RoundMapButton(
                    icon = Icons.Rounded.Add,
                    description = "Perbesar peta",
                    onClick = {
                        flyTo(centerLat, centerLon, (zoom + 1f).coerceAtMost(14f), durationMs = 320)
                    },
                )
                RoundMapButton(
                    icon = Icons.Rounded.Remove,
                    description = "Perkecil peta",
                    onClick = {
                        flyTo(centerLat, centerLon, (zoom - 1f).coerceAtLeast(2.5f), durationMs = 320)
                    },
                )
            }
            RoundMapButton(
                icon = Icons.Rounded.MyLocation,
                description = "Kembali ke pin lokasi",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = controlsBottom),
                onClick = {
                    flyTo(pinLat, pinLon, if (zoom < 7f) 7f else zoom, durationMs = 650)
                },
            )
        }

        if (showCenterLoading) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    color = Color(0xFFFF8A00),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "Memuat data ${layer.title.lowercase()}…",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Tumpukan bawah: sheet / pill waktu + timeline + legenda, bottom bar, atribusi.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            if (sheet == WmSheet.NONE && layer == WmLayer.GEMPA && selectedQuake != null) {
                val quake = selectedQuake!!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF14181F).copy(alpha = 0.95f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "M${String.format(java.util.Locale.US, "%.1f", quake.magnitude)} • ${quake.name}",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = buildString {
                                append(fmtDateTime(quake.timeSec))
                                quake.depthKm?.let { append(" • kedalaman ${it.roundToInt()} km") }
                                if (quake.depthKm == null) append(" • kedalaman tidak diketahui")
                                if (quake.source.isNotBlank()) append(" • ${quake.source}")
                            },
                            color = WmTextDim,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = "Tutup",
                        color = Color(0xFFFF8A65),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedQuake = null }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
            if (sheet == WmSheet.NONE && activeError != null) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    WmErrorRow(
                        message = activeError,
                        onDismiss = {
                            if (isGridLayer) gridError = null else errorMap.remove(layer)
                        },
                        onRetry = {
                            if (isGridLayer) {
                                gridJob?.cancel()
                                gridJob = scope.launch { fetchGrid() }
                            } else {
                                loadLayer(layer, force = true)
                            }
                        },
                    )
                }
            }
            if (sheet == WmSheet.NONE && thunderEmptyVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Tidak ada petir terdeteksi saat ini",
                        color = Color(0xFFFFE082),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
            when (sheet) {
                WmSheet.QUAKE -> Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    QuakeSheet(
                        quakes = filteredQuakes,
                        filter = quakeFilter,
                        onFilterChange = { quakeFilter = it },
                        loading = loadingMap[WmLayer.GEMPA] == true,
                        error = errorMap[WmLayer.GEMPA],
                        onRetry = { loadLayer(WmLayer.GEMPA, force = true) },
                        onSelect = { quake ->
                            selectedQuake = quake
                            sheet = WmSheet.NONE
                            flyTo(quake.lat, quake.lon, 6f, durationMs = 850)
                        },
                        onClose = { sheet = WmSheet.NONE },
                    )
                }
                WmSheet.TYPHOON -> Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    TyphoonSheet(
                        typhoons = typhoons,
                        loading = loadingMap[WmLayer.TOPAN] == true,
                        error = errorMap[WmLayer.TOPAN],
                        onRetry = { loadLayer(WmLayer.TOPAN, force = true) },
                        onSelect = { storm ->
                            sheet = WmSheet.NONE
                            flyTo(storm.lat, storm.lon, 5.5f, durationMs = 850)
                        },
                        onClose = { sheet = WmSheet.NONE },
                    )
                }
                WmSheet.PINPOINT -> Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    PinpointSheet(
                        data = pinpoint,
                        loading = pinpointLoading,
                        error = pinpointError,
                        lat = pinLat,
                        lon = pinLon,
                        onRetry = { loadPinpoint(pinLat, pinLon, force = true) },
                        onClose = { sheet = WmSheet.NONE },
                    )
                }
                WmSheet.SEARCH -> Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    SearchSheet(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        results = searchResults,
                        searching = searching,
                        error = searchError,
                        onSelect = { result ->
                            pinLat = result.lat
                            pinLon = result.lon
                            flyTo(result.lat, result.lon, 9f, durationMs = 850)
                            sheet = WmSheet.PINPOINT
                            loadPinpoint(result.lat, result.lon, force = true)
                        },
                        onClose = { sheet = WmSheet.NONE },
                    )
                }
                WmSheet.SETTINGS -> Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    SettingsSheet(
                        opacity = overlayOpacity,
                        onOpacityChange = { overlayOpacity = it },
                        showLegend = showLegend,
                        onShowLegendChange = { showLegend = it },
                        particles = particlesOn,
                        onParticlesChange = { particlesOn = it },
                        onClose = { sheet = WmSheet.NONE },
                    )
                }
                WmSheet.NONE -> {
                    if (layer == WmLayer.PERINGATAN && showWarningInfo) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                            WarningInfoCard(
                                warnings = visibleWarnings,
                                loaded = warningsLoaded,
                                frameTimeSec = currentFrame?.timeSec,
                                onClose = { showWarningInfo = false },
                            )
                        }
                    } else {
                        // Kartu bawah Topan: thumbnail + nama badai
                        // terdekat/pertama; ketuk membuka daftar lengkap.
                        if (layer == WmLayer.TOPAN && typhoons.isNotEmpty()) {
                            val storm = typhoons.first()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF173F3F).copy(alpha = 0.96f))
                                    .clickable { sheet = WmSheet.TYPHOON }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    TyphoonThumb(
                                        storm = storm,
                                        modifier = Modifier.size(
                                            width = 84.dp, height = 48.dp,
                                        ),
                                    )
                                    Text(
                                        text = storm.name,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(top = 5.dp),
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = typhoonCategoryLabel(storm.category),
                                        color = Color(0xFFFFB74D),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                    val detail = listOfNotNull(
                                        storm.windKt?.let {
                                            "Angin maks ${it.toInt()} kt"
                                        },
                                        storm.pressureMb?.let {
                                            "${it.toInt()} mb"
                                        },
                                    ).joinToString("  •  ")
                                    if (detail.isNotBlank()) {
                                        Text(
                                            text = detail,
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        text = "Ketuk untuk daftar topan",
                                        color = WmTextDim,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        // Pill waktu tengah hitam gaya referensi. Angin
                        // memakai label oranye kiri bawah (overlay terpisah),
                        // peringatan/gempa/topan tanpa pill.
                        val pillText = when {
                            layer == WmLayer.CUACA -> {
                                val targetSec =
                                    (nowSec / 3600L + gridOffsetHour) * 3600L
                                fmtPillHour(targetSec)
                            }
                            layer == WmLayer.RADAR || layer == WmLayer.SATELIT ||
                                layer == WmLayer.PETIR ->
                                currentFrame?.let { fmtPillTime(it.timeSec) }
                            else -> null
                        }
                        // Baris kedua pill: Radar = presipitasi di pin
                        // ("0,00 mm ( - )"), Cuaca = kondisi kategori di
                        // pin; hanya bila datanya benar-benar ada.
                        val pillSubText = when (layer) {
                            WmLayer.RADAR -> precipPoint?.let { precip ->
                                String.format(
                                    java.util.Locale("id", "ID"),
                                    "%.2f mm ( %s )",
                                    precip.mm,
                                    precip.label ?: "-",
                                )
                            }
                            WmLayer.CUACA -> grid?.takeIf { gridLayer == layer }
                                ?.let { g ->
                                    val col = (((pinLon - g.lonLeft) /
                                        (g.lonRight - g.lonLeft) * g.cols - 0.5)
                                        .roundToInt()).coerceIn(0, g.cols - 1)
                                    val row = (((g.latTop - pinLat) /
                                        (g.latTop - g.latBottom) * g.rows - 0.5)
                                        .roundToInt()).coerceIn(0, g.rows - 1)
                                    val code = g.points
                                        .getOrNull(row * g.cols + col)
                                        ?.weatherCode
                                        ?.getOrElse(gridHourIdx) { -1 } ?: -1
                                    cuacaCategoryLabel(code)
                                }
                            else -> null
                        }
                        if (pillText != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.Black.copy(alpha = 0.82f))
                                        .clickable { playing = !playing }
                                        .padding(horizontal = 22.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = pillText,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                    if (pillSubText != null) {
                                        Text(
                                            text = pillSubText,
                                            color = Color.White.copy(alpha = 0.92f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        if (hasTimeline) {
                            val total: Int
                            val selectedIdx: Int
                            val marks: List<Pair<Float, String>>
                            if (isGridLayer) {
                                total = GRID_MAX_OFFSET_HOUR + 1
                                selectedIdx = gridOffsetHour
                                marks = listOf(0, 24, 48, 72).map { offset ->
                                    (offset.toFloat() / GRID_MAX_OFFSET_HOUR) to when {
                                        offset == 0 -> "Sekarang"
                                        layer == WmLayer.ANGIN -> "$offset"
                                        else -> "+$offset"
                                    }
                                }
                            } else {
                                total = frames.size
                                selectedIdx = frameIndex
                                marks = timelineMarks(layer, frames, nowSec)
                            }
                            if (total > 1) {
                                TimelineScrubber(
                                    totalCount = total,
                                    selectedIndex = selectedIdx,
                                    marks = marks,
                                    dotColor = if (layer == WmLayer.SATELIT) {
                                        Color.White
                                    } else {
                                        Color(0xFFFFB74D)
                                    },
                                    showJumpButtons = layer == WmLayer.RADAR,
                                    barTicks = layer == WmLayer.RADAR,
                                    barbTicks = layer == WmLayer.ANGIN,
                                    onSelect = { idx ->
                                        playing = false
                                        if (isGridLayer) {
                                            gridOffsetHour = idx
                                        } else {
                                            frameIndexMap[layer] = idx
                                        }
                                    },
                                )
                            }
                        }
                        if (showLegend && layer != WmLayer.PERINGATAN) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                                    .padding(top = 6.dp),
                                horizontalArrangement = if (layer == WmLayer.CUACA) {
                                    Arrangement.Center
                                } else {
                                    Arrangement.End
                                },
                            ) {
                                LayerLegend(layer = layer)
                            }
                        }
                    }
                }
            }
            WmBottomBar(
                quakeActive = layer == WmLayer.GEMPA,
                onSettings = { sheet = WmSheet.SETTINGS },
                onSearch = { sheet = WmSheet.SEARCH },
                onPinpoint = {
                    sheet = WmSheet.PINPOINT
                    loadPinpoint(pinLat, pinLon)
                },
                onGlobe = { flyTo(pinLat, pinLon, 3.4f, durationMs = 800) },
                onQuake = {
                    if (layer == WmLayer.GEMPA) {
                        sheet = WmSheet.QUAKE
                    } else {
                        selectLayer(WmLayer.GEMPA)
                    }
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Text(
                text = Basemap.ATTRIBUTION,
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 9.sp,
                modifier = Modifier.padding(start = 10.dp, bottom = 3.dp),
            )
        }

        // Label waktu oranye kiri bawah khusus Angin, di samping tombol target.
        if (layer == WmLayer.ANGIN && sheet == WmSheet.NONE) {
            val targetSec = (nowSec / 3600L + gridOffsetHour) * 3600L
            // Arah+kecepatan di pin dari interpolasi bilinear grid,
            // format asli "NW10,44 km/j"; tanpa data grid label waktu saja.
            val windSuffix = grid?.takeIf { gridLayer == layer }?.let { g ->
                windAtPoint(
                    g, windComponents.first, windComponents.second, pinLat, pinLon,
                )?.let { (dirDeg, speedKmh) ->
                    " " + compass16Name(dirDeg) + String.format(
                        java.util.Locale("id", "ID"), "%.2f km/j", speedKmh,
                    )
                }
            } ?: ""
            Text(
                text = fmtPillTime(targetSec) + " (Prakiraan)" + windSuffix,
                color = Color(0xFFFFB74D),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 62.dp, bottom = if (activeError != null) 254.dp else 196.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable { playing = !playing }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        // Tombol ? kanan bawah khusus Peringatan: penjelasan legenda.
        if (layer == WmLayer.PERINGATAN && sheet == WmSheet.NONE && !showWarningInfo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 104.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable { showWarningInfo = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "?",
                    color = Color.Black,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        PersistentModeAccess(current = "cuaca")
    }
}

/** Label jam relatif timeline tile dari waktu frame sebenarnya. */
private fun timelineMarks(
    layer: WmLayer,
    frames: List<TileFrame>,
    nowSec: Long,
): List<Pair<Float, String>> {
    if (frames.size < 2) return emptyList()
    // Tanda timeline referensi. Tanda hanya tampil bila frame non-premium
    // di sekitar jam itu benar-benar ada (mis. +6 radar / -72 satelit /
    // +3 petir adalah frame premium, jadi tidak ditampilkan sebagai
    // tanda kosong yang menyesatkan).
    val offsets = when (layer) {
        WmLayer.RADAR -> listOf(-1, 0, 1, 3, 6)
        WmLayer.SATELIT -> listOf(-72, -48, -24, -6, 0)
        WmLayer.PETIR -> listOf(-3, 0, 3)
        else -> listOf(0)
    }
    val firstTime = frames.first().timeSec
    val lastTime = frames.last().timeSec
    val marks = ArrayList<Pair<Float, String>>()
    for (offset in offsets) {
        val target = nowSec + offset * 3600L
        if (target < firstTime - 3600L || target > lastTime + 3600L) continue
        val idx = frames.indices.minByOrNull { abs(frames[it].timeSec - target) } ?: continue
        val fraction = idx.toFloat() / (frames.size - 1)
        if (marks.any { abs(it.first - fraction) < 0.03f }) continue
        val label = when {
            offset == 0 -> "Sekarang"
            offset > 0 -> "+$offset"
            else -> "$offset"
        }
        marks.add(fraction to label)
    }
    return marks
}

/**
 * Lokasi awal: lokasi perangkat terakhir yang diketahui bila izin lokasi
 * sudah diberikan (kartu cuaca Beranda tidak menyimpan koordinat ke prefs),
 * selain itu cadangan Ipuh, Bengkulu.
 */
@SuppressLint("MissingPermission")
private fun initialLocation(context: Context): Pair<Double, Double> {
    val fallback = -2.7 to 101.4
    val granted = context.checkSelfPermission(
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    if (!granted) return fallback
    return runCatching {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
            LocationManager.GPS_PROVIDER,
        ).mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
        if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
            loc.latitude to loc.longitude
        } else {
            fallback
        }
    }.getOrDefault(fallback)
}

// --- Gambar layer grid, marker, dan partikel di Canvas ---

private fun cuacaCellColor(code: Int): Color = when (code) {
    0 -> Color(0xFFFF8A00)
    1 -> Color(0xFFFFB300)
    2 -> Color(0xFFFFCE3A)
    3 -> Color(0xFFD8B25C)
    45, 48 -> Color(0xFFBDBDBD)
    51, 53, 55 -> Color(0xFF4FC3F7)
    56, 57, 66, 67 -> Color(0xFFEC407A)
    61, 80 -> Color(0xFF29B6F6)
    63, 81 -> Color(0xFF1E88E5)
    65, 82 -> Color(0xFF0D47A1)
    71, 73, 75, 77, 85, 86 -> Color(0xFFF5F5F5)
    95, 96, 99 -> Color(0xFFD6339E)
    else -> Color(0xFF9E9E9E)
}

/** Kategori legenda Cuaca dari kode WMO Open-Meteo (bukan label kode WX). */
private fun cuacaCategoryLabel(code: Int): String? = when (code) {
    0, 1 -> "Cerah"
    2, 3, 45, 48 -> "Berawan"
    51, 53, 55, 61, 63, 65, 80, 81, 82, 95, 96, 99 -> "Hujan"
    56, 57, 66, 67 -> "Hujan salju"
    71, 73, 75, 77, 85, 86 -> "Salju"
    else -> null
}

private fun windSpeedColor(speedKmh: Float): Color {
    // Skala legenda asli km/h 4-30-60-90: biru-sian lambat, hijau
    // sedang, kuning-oranye kencang, merah-ungu ekstrem.
    val stops = listOf(
        0f to Color(0xFF2B7CD3),
        4f to Color(0xFF29B6C8),
        10f to Color(0xFF2FBF71),
        20f to Color(0xFF7ED321),
        30f to Color(0xFFF2D13D),
        45f to Color(0xFFF28C28),
        60f to Color(0xFFE64B35),
        75f to Color(0xFFD6339E),
        90f to Color(0xFF7B1FA2),
    )
    if (speedKmh.isNaN()) return Color.Transparent
    if (speedKmh <= stops.first().first) return stops.first().second
    for (i in 1 until stops.size) {
        if (speedKmh <= stops[i].first) {
            val (s0, c0) = stops[i - 1]
            val (s1, c1) = stops[i]
            val f = (speedKmh - s0) / (s1 - s0)
            return Color(
                red = c0.red + (c1.red - c0.red) * f,
                green = c0.green + (c1.green - c0.green) * f,
                blue = c0.blue + (c1.blue - c0.blue) * f,
            )
        }
    }
    return stops.last().second
}

/**
 * Gambar tile bitmap persis sebesar wilayah geografisnya (RectF float,
 * tanpa pembulatan IntOffset/IntSize dan tanpa tumpang tindih tepi).
 * [expandPx] hanya untuk tile dasar opak penutup celah subpiksel;
 * overlay semi-transparan harus 0 agar alfanya tidak menumpuk menjadi
 * garis kotak seam di tepi tile.
 */
private fun DrawScope.drawTileExact(
    image: ImageBitmap,
    tile: Slippy.PlacedTile,
    paint: Paint,
    alpha: Float,
    nativeFilter: android.graphics.ColorFilter?,
    expandPx: Float,
    dxPx: Float = 0f,
    dyPx: Float = 0f,
) {
    if (tile.leftPx + tile.sizePx < -expandPx || tile.topPx + tile.sizePx < -expandPx ||
        tile.leftPx > size.width + expandPx || tile.topPx > size.height + expandPx
    ) {
        return
    }
    paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    paint.colorFilter = nativeFilter
    drawContext.canvas.nativeCanvas.drawBitmap(
        image.asAndroidBitmap(),
        null,
        android.graphics.RectF(
            tile.leftPx - expandPx + dxPx,
            tile.topPx - expandPx + dyPx,
            tile.leftPx + tile.sizePx + expandPx + dxPx,
            tile.topPx + tile.sizePx + expandPx + dyPx,
        ),
        paint,
    )
}

private fun smoothstep01(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private val cuacaPalette = listOf(
    0, 1, 2, 3, 45, 51, 56, 61, 63, 65, 71, 95,
).map { cuacaCellColor(it) }.distinct()

private fun snapCuacaColor(red: Float, green: Float, blue: Float): Color =
    cuacaPalette.minByOrNull { color ->
        val dr = color.red - red
        val dg = color.green - green
        val db = color.blue - blue
        dr * dr + dg * dg + db * db
    } ?: Color(0xFF1E88E5)

/** Label kota/batas dari tile basemap di atas overlay (putih, atau gelap di Satelit). */
private fun DrawScope.drawBasemapLabels(
    baseTiles: List<Slippy.PlacedTile>,
    tileStore: TileStore,
    paint: Paint,
    dark: Boolean,
) {
    for (tile in baseTiles) {
        val bmp = tileStore.peek(Basemap.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
        drawTileExact(
            bmp, tile, paint,
            alpha = 1f,
            nativeFilter = if (dark) {
                Basemap.darkLabelNativeFilter
            } else {
                Basemap.labelNativeFilter
            },
            expandPx = 0f,
        )
    }
}

/**
 * Grid garis halus Cuaca di koordinat geografis persis: garis vertikal
 * pada kelipatan lon dan horizontal pada kelipatan lat (y lewat Mercator
 * yang sama dengan tile), jadi grid menempel peta saat pan/zoom dan
 * tidak pernah melayang/geser seperti kotak bug lama. Langkah dipilih
 * agar jarak antar garis sekitar 9-18 dp di layar.
 */
private fun DrawScope.drawCuacaGridLines(
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
) {
    val world = Slippy.worldSizePx(zoom)
    val pxPerDeg = world / 360.0
    val minSpacingPx = 9.dp.toPx().toDouble()
    val step = listOf(0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0)
        .firstOrNull { it * pxPerDeg >= minSpacingPx } ?: 10.0
    val lineColor = Color(0xFF0B3556).copy(alpha = 0.30f)
    val halfLonDeg = size.width / 2.0 / pxPerDeg
    var lon = floor((centerLon - halfLonDeg) / step) * step
    while (lon <= centerLon + halfLonDeg) {
        val x = (size.width / 2.0 + (lon - centerLon) * pxPerDeg).toFloat()
        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        lon += step
    }
    val topLat = Slippy.latFromMercYFraction(
        Slippy.mercYFraction(centerLat) - size.height / 2.0 / world
    )
    val bottomLat = Slippy.latFromMercYFraction(
        Slippy.mercYFraction(centerLat) + size.height / 2.0 / world
    )
    var lat = floor(bottomLat / step) * step
    val centerMercY = Slippy.mercYFraction(centerLat)
    while (lat <= topLat) {
        if (lat in -85.0..85.0) {
            val y = (size.height / 2.0 +
                (Slippy.mercYFraction(lat) - centerMercY) * world).toFloat()
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        lat += step
    }
}

/**
 * Medan warna halus Cuaca/Angin: bitmap interpolasi bilinear antar
 * pusat sampel grid, dibangun dalam ruang Web Mercator yang sama
 * persis dengan tile basemap. Baris bitmap dipetakan lewat fraksi Y
 * Mercator -> lat -> posisi antar pusat sampel; memetakan baris
 * secara linear-lat lalu meregangkannya di ruang Mercator (cara lama)
 * menggeser medan dari wilayah geografisnya makin jauh dari khatulistiwa.
 *
 * Cuaca: warna kategori diinterpolasi RGB lalu dijepit ke warna
 * kategori terdekat (isian solid + grid garis geografis + masker laut
 * di layar), Angin: kecepatan diinterpolasi dulu baru
 * diwarnai gradien, jadi medan kecepatan kontinu.
 * Titik tanpa data (chunk fetch gagal) dilewati dan bobot
 * dinormalisasi ulang; alfa memudar di tepi sampul bitmap agar
 * batas wilayah sampel tidak pernah tampil sebagai kotak keras.
 */
private fun buildGridFieldBitmap(grid: GridData, hourIdx: Int, layer: WmLayer): ImageBitmap {
    val scale = 20
    val w = grid.cols * scale
    val h = grid.rows * scale
    val pixels = IntArray(w * h)
    val mercTop = Slippy.mercYFraction(grid.latTop)
    val mercBottom = Slippy.mercYFraction(grid.latBottom)
    val latSpan = grid.latTop - grid.latBottom
    // Medan opak seperti aslinya; alfa hanya turun di lubang data/tepi sampul.
    val baseAlpha = 1f
    // Nilai tiap pusat sampel dihitung sekali (bukan per piksel):
    // scrub timeline membangun ulang bitmap ini tiap langkah jam.
    val cornerValid = BooleanArray(grid.points.size)
    val cornerRed = FloatArray(grid.points.size)
    val cornerGreen = FloatArray(grid.points.size)
    val cornerBlue = FloatArray(grid.points.size)
    val cornerSpeed = FloatArray(grid.points.size)
    grid.points.forEachIndexed { i, point ->
        if (layer == WmLayer.CUACA) {
            val code = point.weatherCode.getOrElse(hourIdx) { -1 }
            if (code >= 0) {
                val color = cuacaCellColor(code)
                cornerValid[i] = true
                cornerRed[i] = color.red
                cornerGreen[i] = color.green
                cornerBlue[i] = color.blue
            }
        } else {
            val spd = point.windSpeedKmh.getOrElse(hourIdx) { Float.NaN }
            if (!spd.isNaN()) {
                cornerValid[i] = true
                cornerSpeed[i] = spd
            }
        }
    }
    for (py in 0 until h) {
        val mercFrac = mercTop + (py + 0.5) / h * (mercBottom - mercTop)
        val lat = Slippy.latFromMercYFraction(mercFrac)
        val fy = ((grid.latTop - lat) / latSpan * grid.rows - 0.5)
            .toFloat().coerceIn(0f, (grid.rows - 1).toFloat())
        val y0 = floor(fy).toInt()
        val y1 = min(y0 + 1, grid.rows - 1)
        val tyRaw = fy - y0
        val ty = if (layer == WmLayer.CUACA) smoothstep01(tyRaw) else tyRaw
        for (px in 0 until w) {
            val fx = ((px + 0.5f) / scale - 0.5f).coerceIn(0f, (grid.cols - 1).toFloat())
            val x0 = floor(fx).toInt()
            val x1 = min(x0 + 1, grid.cols - 1)
            val txRaw = fx - x0
            val tx = if (layer == WmLayer.CUACA) smoothstep01(txRaw) else txRaw
            val idx = intArrayOf(
                y0 * grid.cols + x0, y0 * grid.cols + x1,
                y1 * grid.cols + x0, y1 * grid.cols + x1,
            )
            val wgt = floatArrayOf(
                (1f - tx) * (1f - ty), tx * (1f - ty),
                (1f - tx) * ty, tx * ty,
            )
            var weightSum = 0f
            var redSum = 0f
            var greenSum = 0f
            var blueSum = 0f
            var speedSum = 0f
            for (k in 0 until 4) {
                val corner = idx[k]
                if (wgt[k] <= 0f || corner !in cornerValid.indices ||
                    !cornerValid[corner]
                ) {
                    continue
                }
                redSum += cornerRed[corner] * wgt[k]
                greenSum += cornerGreen[corner] * wgt[k]
                blueSum += cornerBlue[corner] * wgt[k]
                speedSum += cornerSpeed[corner] * wgt[k]
                weightSum += wgt[k]
            }
            pixels[py * w + px] = if (weightSum > 0f) {
                // Alfa ikut memudar bila sebagian sudut tanpa data,
                // supaya lubang data bertransisi halus, bukan kotak.
                val alpha = baseAlpha * (0.35f + 0.65f * weightSum.coerceAtMost(1f))
                if (layer == WmLayer.CUACA) {
                    // Isian kategori pekat: warna interpolasi dijepit ke
                    // warna kategori terdekat, jadi wilayah solid biru/
                    // kuning dengan tepi tangga, bukan gradasi kusam.
                    val snapped = snapCuacaColor(
                        redSum / weightSum,
                        greenSum / weightSum,
                        blueSum / weightSum,
                    )
                    packArgb(alpha, snapped.red, snapped.green, snapped.blue)
                } else {
                    val color = windSpeedColor(speedSum / weightSum)
                    packArgb(alpha, color.red, color.green, color.blue)
                }
            } else {
                packArgb(0f, 0f, 0f, 0f)
            }
        }
    }
    var blurred = pixels
    if (layer == WmLayer.ANGIN) {
        repeat(2) {
            blurred = boxBlurArgb(blurred, w, h, radius = 4, horizontal = true)
            blurred = boxBlurArgb(blurred, w, h, radius = 4, horizontal = false)
        }
    }
    // Pudar tepi sampul: saat kamera digeser melewati wilayah sampel
    // sebelum data baru datang, medan memudar ke basemap, bukan
    // berhenti sebagai tepi kotak lurus.
    val fadeDist = (min(w, h) * 0.03f).coerceAtLeast(1f)
    for (py in 0 until h) {
        for (px in 0 until w) {
            val edge = min(min(px, w - 1 - px), min(py, h - 1 - py)).toFloat()
            if (edge >= fadeDist) continue
            val i = py * w + px
            val argb = blurred[i]
            val a = ((argb ushr 24) and 0xFF) * smoothstep01(edge / fadeDist)
            blurred[i] = (a.roundToInt() shl 24) or (argb and 0x00FFFFFF)
        }
    }
    return Bitmap.createBitmap(blurred, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun packArgb(alpha: Float, red: Float, green: Float, blue: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    val r = (red.coerceIn(0f, 1f) * 255f).roundToInt()
    val g = (green.coerceIn(0f, 1f) * 255f).roundToInt()
    val b = (blue.coerceIn(0f, 1f) * 255f).roundToInt()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * Blur kotak satu arah sadar premultiply (tepi dijepit): RGB dirata-rata
 * berbobot alfa, jadi piksel transparan tanpa data tidak menggelapkan
 * medan di sekitarnya menjadi noda hitam.
 */
private fun boxBlurArgb(src: IntArray, w: Int, h: Int, radius: Int, horizontal: Boolean): IntArray {
    val out = IntArray(src.size)
    val count = radius * 2 + 1
    for (y in 0 until h) {
        for (x in 0 until w) {
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (d in -radius..radius) {
                val sx = if (horizontal) (x + d).coerceIn(0, w - 1) else x
                val sy = if (horizontal) y else (y + d).coerceIn(0, h - 1)
                val argb = src[sy * w + sx]
                val pa = (argb ushr 24) and 0xFF
                a += pa
                r += ((argb ushr 16) and 0xFF) * pa
                g += ((argb ushr 8) and 0xFF) * pa
                b += (argb and 0xFF) * pa
            }
            out[y * w + x] = if (a > 0) {
                ((a / count) shl 24) or ((r / a) shl 16) or ((g / a) shl 8) or (b / a)
            } else {
                0
            }
        }
    }
    return out
}

/**
 * Gambar bitmap medan tepat menutupi sampul lat/lon wilayah grid-nya
 * sendiri (bukan diregangkan mengikuti layar): saat kamera pan/zoom
 * sebelum sampel baru datang, medan bergerak bersama geografi peta.
 * Tepi dihitung dari proyeksi Mercator yang sama dengan tile basemap.
 */
private fun DrawScope.drawGridField(
    field: ImageBitmap,
    grid: GridData,
    paint: Paint,
    opacity: Float,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
) {
    val world = Slippy.worldSizePx(zoom)
    val midLon = (grid.lonLeft + grid.lonRight) / 2.0
    val cx = size.width / 2.0 + Slippy.wrapLon(midLon - centerLon) / 360.0 * world
    val mercTop = Slippy.mercYFraction(grid.latTop)
    val mercBottom = Slippy.mercYFraction(grid.latBottom)
    val cy = size.height / 2.0 +
        ((mercTop + mercBottom) / 2.0 - Slippy.mercYFraction(centerLat)) * world
    val widthPx = (grid.lonRight - grid.lonLeft) / 360.0 * world
    val heightPx = (mercBottom - mercTop) * world
    if (widthPx <= 0.0 || heightPx <= 0.0) return
    val left = (cx - widthPx / 2.0).toFloat()
    val top = (cy - heightPx / 2.0).toFloat()
    if (left + widthPx < 0.0 || top + heightPx < 0.0 ||
        left > size.width || top > size.height
    ) {
        return
    }
    paint.alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt()
    paint.colorFilter = null
    drawContext.canvas.nativeCanvas.drawBitmap(
        field.asAndroidBitmap(),
        null,
        android.graphics.RectF(
            left,
            top,
            (left + widthPx).toFloat(),
            (top + heightPx).toFloat(),
        ),
        paint,
    )
}

/**
 * Area peringatan sebagai poligon vektor berwarna sesuai data tile
 * (isi semi-transparan + garis tepi pekat warna yang sama, mis. kuning
 * BMKG level 2). Tile diambil di zoom native maks z7 lalu poligon
 * diproyeksikan ke layar, jadi tetap tepat saat kamera zoom ke z14.
 */
private fun DrawScope.drawWarningTiles(
    tiles: List<Slippy.PlacedTile>,
    frame: TileFrame,
    store: WarningStore,
    opacity: Float,
) {
    for (tile in tiles) {
        val polygons = store.peek(frame.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
        // Geometri MVT menyertakan buffer di luar tile dan terduplikasi
        // di tile tetangga; tanpa clip, isi semi-transparan tergambar
        // ganda di pita tepi tile (kotak lebih gelap). Clip ke wilayah
        // tile sendiri: potongan tetangga menyambung persis di tepinya.
        clipRect(
            left = tile.leftPx,
            top = tile.topPx,
            right = tile.leftPx + tile.sizePx,
            bottom = tile.topPx + tile.sizePx,
        ) {
        for (polygon in polygons) {
            val color = parseHexColor(polygon.colorHex) ?: Color(0xFFF9F551)
            val path = Path().apply {
                fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            }
            for (ring in polygon.rings) {
                if (ring.size < 2) continue
                ring.forEachIndexed { idx, point ->
                    val px = tile.leftPx + point.x * tile.sizePx
                    val py = tile.topPx + point.y * tile.sizePx
                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
            drawPath(
                path = path,
                color = color.copy(alpha = 0.85f * opacity),
            )
            drawPath(
                path = path,
                color = color.copy(alpha = 0.95f * opacity),
                style = Stroke(width = 2.2f),
            )
        }
        }
    }
}

/**
 * Sambaran petir sebagai ikon kilat kuning berpendar. Tile diambil di zoom
 * native-nya (maks z7) lalu titik vektornya diproyeksikan ke layar, jadi
 * tetap tajam dan tepat posisi walau kamera zoom sampai z14 (overzoom).
 * Sambaran yang lebih baru lebih terang dan sedikit lebih besar.
 */
private fun DrawScope.drawThunderTiles(
    tiles: List<Slippy.PlacedTile>,
    frame: TileFrame,
    store: ThunderStore,
    opacity: Float,
    zoom: Float,
) {
    // Setengah tinggi bolt dalam dp LAYAR-konstan (bukan px mentah:
    // 25px di HP density 2,75 hanya ~9dp, itulah petir tak kelihatan).
    // Aslinya bolt kuning besar ~30dp, pekat, outline hitam tipis, rapat
    // di semua zoom; tile vektor z7 di-overzoom ke kamera z14.
    val halfHeight = when {
        zoom < 5f -> 15.dp
        zoom < 8f -> 17.dp
        else -> 19.dp
    }.toPx()
    val fillAlpha = opacity.coerceIn(0.92f, 1f)
    val bolt = Path()
    for (tile in tiles) {
        val points = store.peek(frame.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
        for (point in points) {
            val cx = tile.leftPx + point.x * tile.sizePx
            val cy = tile.topPx + point.y * tile.sizePx
            // Titik buffer MVT terduplikasi di tile tetangga; gambar
            // hanya dari tile pemiliknya agar bolt tidak dobel.
            if (cx < tile.leftPx || cx >= tile.leftPx + tile.sizePx ||
                cy < tile.topPx || cy >= tile.topPx + tile.sizePx
            ) {
                continue
            }
            if (cx < -70f || cy < -70f || cx > size.width + 70f ||
                cy > size.height + 70f
            ) {
                continue
            }
            val ageMin = if (point.timeSec > 0L) {
                ((frame.timeSec - point.timeSec) / 60f).coerceIn(0f, 180f)
            } else {
                30f
            }
            // Sambaran baru sedikit lebih besar; alfa TIDAK diturunkan
            // (aslinya semua bolt sama pekat kuningnya).
            val freshness = 1f - ageMin / 180f
            val s = halfHeight * (0.88f + 0.20f * freshness)
            bolt.reset()
            bolt.moveTo(cx + 0.24f * s, cy - s)
            bolt.lineTo(cx - 0.52f * s, cy + 0.20f * s)
            bolt.lineTo(cx - 0.07f * s, cy + 0.20f * s)
            bolt.lineTo(cx - 0.24f * s, cy + s)
            bolt.lineTo(cx + 0.56f * s, cy - 0.24f * s)
            bolt.lineTo(cx + 0.09f * s, cy - 0.24f * s)
            bolt.close()
            // Bayangan hitam tipis agar bolt lepas dari basemap terang.
            translate(left = 1.5.dp.toPx(), top = 1.5.dp.toPx()) {
                drawPath(
                    path = bolt,
                    color = Color.Black.copy(alpha = 0.38f * fillAlpha),
                )
            }
            drawPath(
                path = bolt,
                color = Color(0xFFFFD600).copy(alpha = fillAlpha),
            )
            drawPath(
                path = bolt,
                color = Color.Black.copy(alpha = 0.85f * fillAlpha),
                style = Stroke(width = 1.3.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawQuakeMarkers(
    quakes: List<QuakePoint>,
    selected: QuakePoint?,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
) {
    // Marker X berwarna skala magnitudo seperti aslinya (bukan lingkaran).
    for (quake in quakes) {
        val p = Slippy.project(quake.lat, quake.lon, centerLat, centerLon, zoom, size.width, size.height)
        if (p.x < -60f || p.y < -60f || p.x > size.width + 60f || p.y > size.height + 60f) continue
        val arm = (7f + quake.magnitude.toFloat() * 1.6f).coerceAtMost(15f).dp.toPx()
        val color = parseHexColor(quake.colorHex) ?: quakeBadgeColor(quake.magnitude)
        val ends = listOf(
            Offset(p.x - arm, p.y - arm) to Offset(p.x + arm, p.y + arm),
            Offset(p.x - arm, p.y + arm) to Offset(p.x + arm, p.y - arm),
        )
        for ((a, b) in ends) {
            drawLine(
                color = Color.Black.copy(alpha = 0.55f),
                start = a, end = b,
                strokeWidth = 6.5.dp.toPx(), cap = StrokeCap.Round,
            )
        }
        for ((a, b) in ends) {
            drawLine(
                color = color,
                start = a, end = b,
                strokeWidth = 4.5.dp.toPx(), cap = StrokeCap.Round,
            )
        }
        if (selected != null && quake.timeSec == selected.timeSec &&
            quake.name == selected.name
        ) {
            drawCircle(
                color = Color.White,
                radius = arm + 7.dp.toPx(),
                center = p,
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawTyphoonMarkers(
    typhoons: List<TyphoonPoint>,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
    labelPaint: Paint,
) {
    for (storm in typhoons) {
        val center = Slippy.project(
            storm.lat, storm.lon, centerLat, centerLon, zoom, size.width, size.height,
        )
        // Poligon angin kencang: kuadran hijau zaitun opak seperti aslinya.
        if (storm.windPolygon.size >= 3) {
            val path = Path()
            storm.windPolygon.forEachIndexed { idx, (lat, lon) ->
                val p = Slippy.project(
                    lat, lon, centerLat, centerLon, zoom, size.width, size.height,
                )
                if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path = path, color = Color(0xFF8FA31F).copy(alpha = 0.88f))
        }
        // Garis lintasan putih menghubungkan titik lampau-sekarang-prakiraan.
        val trackPx = storm.track.map { point ->
            point to Slippy.project(
                point.lat, point.lon, centerLat, centerLon, zoom,
                size.width, size.height,
            )
        }
        for (i in 1 until trackPx.size) {
            drawLine(
                color = Color.White.copy(alpha = 0.92f),
                start = trackPx[i - 1].second,
                end = trackPx[i].second,
                strokeWidth = 1.6.dp.toPx(),
            )
        }
        labelPaint.textSize = 10.sp.toPx()
        for ((point, p) in trackPx) {
            if (p.x < -90f || p.y < -90f || p.x > size.width + 90f ||
                p.y > size.height + 90f
            ) {
                continue
            }
            when {
                point.isCurrent -> Unit // X digambar di bawah
                point.isForecast -> drawCircle(
                    color = Color.White,
                    radius = 5.5.dp.toPx(),
                    center = p,
                )
                else -> {
                    drawCircle(
                        color = Color(0xFF9AA5AD),
                        radius = 4.dp.toPx(),
                        center = p,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = 4.dp.toPx(),
                        center = p,
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                }
            }
            if (!point.isCurrent && point.timeSec > 0L && zoom >= 3.5f) {
                drawContext.canvas.nativeCanvas.drawText(
                    fmtTrackTime(point.timeSec),
                    p.x,
                    p.y + 15.dp.toPx(),
                    labelPaint,
                )
            }
        }
        if (center.x < -90f || center.y < -90f ||
            center.x > size.width + 90f || center.y > size.height + 90f
        ) {
            continue
        }
        // Pusat badai: X putih besar + nama di atasnya, seperti aslinya.
        val arm = 9.dp.toPx()
        for ((a, b) in listOf(
            Offset(center.x - arm, center.y - arm) to
                Offset(center.x + arm, center.y + arm),
            Offset(center.x - arm, center.y + arm) to
                Offset(center.x + arm, center.y - arm),
        )) {
            drawLine(
                color = Color.Black.copy(alpha = 0.45f),
                start = a, end = b,
                strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White,
                start = a, end = b,
                strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round,
            )
        }
        labelPaint.textSize = 14.sp.toPx()
        drawContext.canvas.nativeCanvas.drawText(
            storm.name,
            center.x.coerceIn(48.dp.toPx(), (size.width - 48.dp.toPx()).coerceAtLeast(48.dp.toPx())),
            (center.y - arm - 7.dp.toPx()).coerceAtLeast(20.dp.toPx()),
            labelPaint,
        )
    }
}

/**
 * Partikel angin berposisi GEOGRAFIS (lat/lon), bukan piksel layar:
 * saat kamera digeser/di-zoom partikel bergerak bersama wilayahnya di
 * peta (angin Bengkulu tetap di Bengkulu), bukan melayang diam di
 * layar seperti cara lama. vx/vy adalah kecepatan setara piksel layar
 * per detik hasil interpolasi vektor u/v grid di posisi partikel.
 */
private class WindParticle(
    var lat: Double = 0.0,
    var lon: Double = 0.0,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var age: Float = 0f,
    var life: Float = 3f,
)

private fun respawnParticle(
    p: WindParticle,
    widthPx: Float,
    heightPx: Float,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
) {
    val x = (Math.random() * widthPx).toFloat()
    val y = (Math.random() * heightPx).toFloat()
    val (lat, lon) = Slippy.unproject(x, y, centerLat, centerLon, zoom, widthPx, heightPx)
    p.lat = lat
    p.lon = lon
    p.vx = 0f
    p.vy = 0f
    p.age = 0f
    p.life = 2.5f + (Math.random() * 3.0).toFloat()
}

/**
 * Angin di satu titik dari interpolasi bilinear komponen u/v grid:
 * pasangan arah datang (derajat) + kecepatan km/j, null bila titik di
 * luar sampul grid atau semua sudut tanpa data.
 */
private fun windAtPoint(
    grid: GridData,
    windU: FloatArray,
    windV: FloatArray,
    lat: Double,
    lon: Double,
): Pair<Double, Double>? {
    var lonUnwrapped = lon
    while (lonUnwrapped < grid.lonLeft - 180.0) lonUnwrapped += 360.0
    while (lonUnwrapped > grid.lonRight + 180.0) lonUnwrapped -= 360.0
    if (lat > grid.latTop || lat < grid.latBottom ||
        lonUnwrapped < grid.lonLeft || lonUnwrapped > grid.lonRight
    ) {
        return null
    }
    val fx = ((lonUnwrapped - grid.lonLeft) / (grid.lonRight - grid.lonLeft) *
        grid.cols - 0.5).toFloat().coerceIn(0f, (grid.cols - 1).toFloat())
    val fy = ((grid.latTop - lat) / (grid.latTop - grid.latBottom) *
        grid.rows - 0.5).toFloat().coerceIn(0f, (grid.rows - 1).toFloat())
    val x0 = floor(fx).toInt()
    val y0 = floor(fy).toInt()
    val x1 = min(x0 + 1, grid.cols - 1)
    val y1 = min(y0 + 1, grid.rows - 1)
    val tx = fx - x0
    val ty = fy - y0
    val corners = intArrayOf(
        y0 * grid.cols + x0, y0 * grid.cols + x1,
        y1 * grid.cols + x0, y1 * grid.cols + x1,
    )
    val weights = floatArrayOf(
        (1f - tx) * (1f - ty), tx * (1f - ty),
        (1f - tx) * ty, tx * ty,
    )
    fun bilinear(arr: FloatArray): Float? {
        var sum = 0f
        var weightSum = 0f
        for (k in 0 until 4) {
            val value = arr.getOrElse(corners[k]) { Float.NaN }
            if (!value.isNaN() && weights[k] > 0f) {
                sum += value * weights[k]
                weightSum += weights[k]
            }
        }
        return if (weightSum > 0f) sum / weightSum else null
    }
    val u = bilinear(windU) ?: return null
    val v = bilinear(windV) ?: return null
    val speed = hypot(u.toDouble(), v.toDouble())
    // u = -sin(dir)*spd, v = cos(dir)*spd untuk arah datang dir.
    var dir = Math.toDegrees(atan2(-u.toDouble(), v.toDouble()))
    if (dir < 0.0) dir += 360.0
    return dir to speed
}

private fun updateParticles(
    particles: ArrayList<WindParticle>,
    dt: Float,
    grid: GridData,
    windU: FloatArray,
    windV: FloatArray,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
    widthPx: Float,
    heightPx: Float,
) {
    if (widthPx <= 0f || heightPx <= 0f || windU.isEmpty()) return
    while (particles.size < 420) {
        val p = WindParticle()
        respawnParticle(p, widthPx, heightPx, centerLat, centerLon, zoom)
        p.age = (Math.random() * p.life).toFloat()
        particles.add(p)
    }
    val world = Slippy.worldSizePx(zoom)
    val speedScale = 2.2f + zoom * 0.18f
    val blend = (dt * 5f).coerceIn(0f, 0.5f)
    for (p in particles) {
        p.age += dt
        val head = Slippy.project(p.lat, p.lon, centerLat, centerLon, zoom, widthPx, heightPx)
        if (p.age > p.life || head.x < -90f || head.y < -90f ||
            head.x > widthPx + 90f || head.y > heightPx + 90f
        ) {
            respawnParticle(p, widthPx, heightPx, centerLat, centerLon, zoom)
            continue
        }
        var lonUnwrapped = p.lon
        while (lonUnwrapped < grid.lonLeft - 180.0) lonUnwrapped += 360.0
        while (lonUnwrapped > grid.lonRight + 180.0) lonUnwrapped -= 360.0
        // Di luar sampul sampel kita tidak tahu anginnya; partikel
        // yang sudah cukup umur dilahirkan ulang di viewport, bukan
        // mengalir memakai angin tepi grid untuk wilayah lain.
        val outsideGrid = p.lat > grid.latTop || p.lat < grid.latBottom ||
            lonUnwrapped < grid.lonLeft || lonUnwrapped > grid.lonRight
        if (outsideGrid && p.age > 1f) {
            respawnParticle(p, widthPx, heightPx, centerLat, centerLon, zoom)
            continue
        }
        // Posisi antar pusat sampel: kolom linear-lon, baris linear-lat
        // (pusat sampel memang tersusun begitu), vektor u/v diinterpolasi
        // bilinear dengan sudut tanpa data (NaN) dilewati.
        val fx = ((lonUnwrapped - grid.lonLeft) / (grid.lonRight - grid.lonLeft) * grid.cols - 0.5)
            .toFloat().coerceIn(0f, (grid.cols - 1).toFloat())
        val fy = ((grid.latTop - p.lat) / (grid.latTop - grid.latBottom) * grid.rows - 0.5)
            .toFloat().coerceIn(0f, (grid.rows - 1).toFloat())
        val x0 = fx.toInt().coerceIn(0, grid.cols - 1)
        val y0 = fy.toInt().coerceIn(0, grid.rows - 1)
        val x1 = min(x0 + 1, grid.cols - 1)
        val y1 = min(y0 + 1, grid.rows - 1)
        val tx = fx - x0
        val ty = fy - y0
        val corners = intArrayOf(
            y0 * grid.cols + x0, y0 * grid.cols + x1,
            y1 * grid.cols + x0, y1 * grid.cols + x1,
        )
        val weights = floatArrayOf(
            (1f - tx) * (1f - ty), tx * (1f - ty),
            (1f - tx) * ty, tx * ty,
        )
        fun bilinear(arr: FloatArray): Float {
            var sum = 0f
            var weightSum = 0f
            for (k in 0 until 4) {
                val value = arr.getOrElse(corners[k]) { Float.NaN }
                if (!value.isNaN() && weights[k] > 0f) {
                    sum += value * weights[k]
                    weightSum += weights[k]
                }
            }
            return if (weightSum > 0f) sum / weightSum else 0f
        }
        val targetVx = bilinear(windU) * speedScale
        val targetVy = bilinear(windV) * speedScale
        p.vx += (targetVx - p.vx) * blend
        p.vy += (targetVy - p.vy) * blend
        // Gerak geografis setara vx/vy piksel layar: 360 derajat lon =
        // selebar dunia Mercator; sumbu lat dikali cos(lat) karena
        // piksel-per-derajat Mercator membesar sebesar sec(lat).
        p.lon = Slippy.wrapLon(p.lon + p.vx * dt * 360.0 / world)
        p.lat = (p.lat - p.vy * dt * 360.0 / world *
            cos(Math.toRadians(p.lat))).coerceIn(-85.0, 85.0)
    }
}

private fun DrawScope.drawParticles(
    particles: List<WindParticle>,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
) {
    val world = Slippy.worldSizePx(zoom)
    for (p in particles) {
        val fade = sin((PI * (p.age / p.life).coerceIn(0f, 1f)).toFloat())
        if (fade <= 0.02f) continue
        val head = Slippy.project(
            p.lat, p.lon, centerLat, centerLon, zoom, size.width, size.height,
        )
        if (head.x < -60f || head.y < -60f ||
            head.x > size.width + 60f || head.y > size.height + 60f
        ) {
            continue
        }
        // Ekor streak = posisi geografis 0,09 detik lalu menurut
        // vektor angin partikel, diproyeksikan dengan kamera sekarang,
        // jadi streak ikut menempel peta saat kamera bergerak.
        val tail = Slippy.project(
            p.lat + p.vy * 0.09 * 360.0 / world * cos(Math.toRadians(p.lat)),
            p.lon - p.vx * 0.09 * 360.0 / world,
            centerLat, centerLon, zoom, size.width, size.height,
        )
        // Titik/streak putih di atas medan opak, seperti aslinya.
        drawLine(
            color = Color.White.copy(alpha = 0.92f * fade),
            start = tail,
            end = head,
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
