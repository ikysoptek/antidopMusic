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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.floor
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

    var overlayOpacity by remember { mutableFloatStateOf(0.92f) }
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
        // Angin padding besar agar medan pekat tidak pernah menampakkan
        // tepi kotak saat digeser; Cuaca padding kecil agar sel rapat.
        val padFactor = if (layer == WmLayer.ANGIN) 0.30 else 0.06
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
        gridLoading = true
        try {
            // Cuaca hanya weather_code yang dirender; variabel lain
            // murni beban respons (akar timeout di jaringan HP).
            val vars = if (forLayer == WmLayer.CUACA) {
                "weather_code"
            } else {
                "wind_speed_10m,wind_direction_10m"
            }
            // Grid lebih kecil (12x9 / 10x8): respons Open-Meteo jauh
            // lebih ringan di jaringan HP; sel cuaca digambar rapat
            // lewat sub-sel, jadi visual tetap seperti referensi.
            // Gagal sekali -> coba lagi grid mungil 8x6 sebelum menyerah.
            val fetched = try {
                if (forLayer == WmLayer.CUACA) {
                    WmClient.loadGrid(latTop, latBottom, lonLeft, lonRight,
                        cols = 12, rows = 9, hourlyVars = vars)
                } else {
                    WmClient.loadGrid(latTop, latBottom, lonLeft, lonRight,
                        cols = 10, rows = 8, hourlyVars = vars)
                }
            } catch (first: Exception) {
                if (first is kotlinx.coroutines.CancellationException) throw first
                WmClient.loadGrid(latTop, latBottom, lonLeft, lonRight,
                    cols = 8, rows = 6, hourlyVars = vars)
            }
            // Fetch basi (layer sudah pindah) tidak boleh menimpa
            // grid/error layer aktif — akar banner sisa di foto.
            if (layer == forLayer) {
                grid = fetched
                gridLayer = forLayer
                gridError = null
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // Data terakhir tetap ditampilkan; banner error hanya bila
            // benar-benar belum ada data untuk layer ini.
            gridError = if (layer == forLayer && (grid == null || gridLayer != forLayer)) {
                "Gagal memuat data grid ${forLayer.title.lowercase()}. Periksa koneksi internetmu."
            } else {
                null
            }
        } finally {
            gridLoading = false
        }
    }

    fun loadLayer(target: WmLayer, force: Boolean = false) {
        if (loadingMap[target] == true) return
        when (target) {
            WmLayer.CUACA, WmLayer.ANGIN -> {
                // Satu sumber fetch: LaunchedEffect(layer, cameraBucket).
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
        if (layer == WmLayer.TOPAN) sheet = WmSheet.TYPHOON
    }

    // Grid cuaca/angin mengikuti wilayah terlihat (debounce + bucket kamera).
    val bucketScale = 1.5 * (1 shl (zoom.roundToInt() - 7).coerceIn(0, 7))
    val cameraBucket = Triple(
        (centerLat * bucketScale).roundToInt(),
        (centerLon * bucketScale).roundToInt(),
        zoom.roundToInt(),
    )
    LaunchedEffect(layer, cameraBucket) {
        if (layer == WmLayer.CUACA || layer == WmLayer.ANGIN) {
            delay(550)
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
            g.points.forEachIndexed { idx, point ->
                val spd = point.windSpeedKmh.getOrElse(gridHourIdx) { Float.NaN }
                val dir = point.windDirDeg.getOrElse(gridHourIdx) { Float.NaN }
                if (!spd.isNaN() && !dir.isNaN()) {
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
            mapSize.width.toFloat(), mapSize.height.toFloat(), overlayTileZoom, margin = 0,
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

    // Medan warna halus khusus Angin (bitmap interpolasi + blur).
    // Cuaca digambar sebagai sel persegi rapat, bukan medan halus.
    val gridField = remember(grid, gridHourIdx, layer) {
        val g = grid
        if (g != null && layer == WmLayer.ANGIN && gridLayer == WmLayer.ANGIN) {
            buildGridFieldBitmap(g, gridHourIdx)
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
            drawRect(color = Basemap.background)
            for (tile in baseTiles) {
                val bmp = tileStore.peek(Basemap.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(floor(tile.leftPx).toInt(), floor(tile.topPx).toInt()),
                    dstSize = IntSize(ceil(tile.sizePx).toInt() + 1, ceil(tile.sizePx).toInt() + 1),
                    // Angin: basemap nyaris penuh di bawah medan warna
                    // transparan — garis pantai + label tetap terbaca.
                    alpha = if (layer == WmLayer.ANGIN) 0.92f else 1f,
                    colorFilter = Basemap.tintFilter,
                    filterQuality = FilterQuality.Medium,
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
                        // Overzoom: tile native diperbesar mulus melewati zoom aslinya.
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(floor(tile.leftPx).toInt(), floor(tile.topPx).toInt()),
                            dstSize = IntSize(ceil(tile.sizePx).toInt() + 1, ceil(tile.sizePx).toInt() + 1),
                            // Satelit semi-transparan: awan putih di atas,
                            // basemap + label tetap kelihatan di bawahnya.
                            alpha = if (layer == WmLayer.SATELIT) {
                                overlayOpacity * 0.88f
                            } else {
                                overlayOpacity
                            },
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                }
                isGridLayer && grid != null && gridLayer == layer -> {
                    if (layer == WmLayer.CUACA) {
                        drawCuacaCells(
                            grid = grid!!,
                            hourIdx = gridHourIdx,
                            opacity = overlayOpacity,
                            centerLat = centerLat,
                            centerLon = centerLon,
                            zoom = zoom,
                        )
                    } else {
                        val field = gridField
                        if (field != null) {
                            drawGridField(
                                field = field,
                                grid = grid!!,
                                // Medan angin transparan: basemap, garis
                                // pantai, dan label tetap terbaca di bawahnya.
                                opacity = overlayOpacity.coerceIn(0.35f, 0.72f),
                                centerLat = centerLat,
                                centerLon = centerLon,
                                zoom = zoom,
                            )
                        }
                        if (particlesOn) {
                            drawParticles(particles)
                        }
                        // Crosshair tengah halus seperti referensi.
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val arm = 26f
                        drawLine(
                            color = Color.Black.copy(alpha = 0.35f),
                            start = Offset(cx - arm, cy + 1f),
                            end = Offset(cx + arm, cy + 1f),
                            strokeWidth = 2.5f,
                        )
                        drawLine(
                            color = Color.Black.copy(alpha = 0.35f),
                            start = Offset(cx + 1f, cy - arm),
                            end = Offset(cx + 1f, cy + arm),
                            strokeWidth = 2.5f,
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(cx - arm, cy),
                            end = Offset(cx + arm, cy),
                            strokeWidth = 1.6f,
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(cx, cy - arm),
                            end = Offset(cx, cy + arm),
                            strokeWidth = 1.6f,
                        )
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
            // Label kota putih-abu + batas wilayah di atas overlay,
            // seperti referensi — termasuk Angin (dulu dimatikan,
            // membuat medan hijau terlihat polos tanpa label).
            for (tile in baseTiles) {
                val bmp = tileStore.peek(Basemap.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(floor(tile.leftPx).toInt(), floor(tile.topPx).toInt()),
                    dstSize = IntSize(ceil(tile.sizePx).toInt() + 1, ceil(tile.sizePx).toInt() + 1),
                    alpha = 1f,
                    colorFilter = Basemap.labelFilter,
                    filterQuality = FilterQuality.Medium,
                )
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

        // Popup presipitasi titik di atas pin (Radar Hujan saja, dan
        // hanya bila endpoint precipPoint benar-benar menjawab).
        if (layer == WmLayer.RADAR && sheet == WmSheet.NONE && mapSize.width > 0) {
            val precip = precipPoint
            if (precip != null) {
                val density = LocalDensity.current
                val pinPx = Slippy.project(
                    pinLat, pinLon, centerLat, centerLon, zoom,
                    mapSize.width.toFloat(), mapSize.height.toFloat(),
                )
                if (pinPx.x in -80f..(mapSize.width + 80f) &&
                    pinPx.y in 0f..(mapSize.height + 80f)
                ) {
                    val bubbleText = buildString {
                        append(
                            String.format(
                                java.util.Locale("id", "ID"),
                                "%.2f mm",
                                precip.mm,
                            )
                        )
                        precip.label?.let { append(" ($it)") }
                    }
                    Column(
                        modifier = Modifier.offset {
                            IntOffset(
                                (pinPx.x - with(density) { 62.dp.toPx() }).roundToInt(),
                                (pinPx.y - with(density) { 86.dp.toPx() }).roundToInt(),
                            )
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = bubbleText,
                            color = Color(0xFF10222E),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .width(124.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.96f))
                                .clickable {
                                    sheet = WmSheet.PINPOINT
                                    loadPinpoint(pinLat, pinLon)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        // Ekor kecil bubble mengarah ke pin.
                        Box(
                            modifier = Modifier
                                .size(width = 12.dp, height = 8.dp)
                                .background(Color.White.copy(alpha = 0.96f))
                        )
                    }
                }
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
            RoundMapButton(
                icon = Icons.Rounded.Settings,
                description = "Pengaturan peta",
                onClick = { sheet = WmSheet.SETTINGS },
            )
        }

        if (sheet == WmSheet.NONE && !showWarningInfo) {
            val controlsBottom = (if (hasTimeline) 228.dp else 150.dp) +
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
                        if (pillText != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = pillText,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.Black.copy(alpha = 0.78f))
                                        .clickable { playing = !playing }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                )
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
            Text(
                text = fmtPillTime(targetSec) + " (Prakiraan)",
                color = Color(0xFFFFB74D),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 62.dp, bottom = if (activeError != null) 292.dp else 234.dp)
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
    0 -> Color(0xFFFFB300)
    1 -> Color(0xFFFFCF3F)
    2 -> Color(0xFFFFD54F)
    3 -> Color(0xFF9E9E9E)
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

private fun windSpeedColor(speedKmh: Float): Color {
    val stops = listOf(
        0f to Color(0xFF2B7CD3),
        4f to Color(0xFF29B6C8),
        12f to Color(0xFF35C48D),
        20f to Color(0xFF43C465),
        30f to Color(0xFF8ED94F),
        40f to Color(0xFFF2D13D),
        55f to Color(0xFFF28C28),
        70f to Color(0xFFE64B35),
        90f to Color(0xFFB03A8C),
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
 * Medan warna halus khusus layer Angin: bitmap hasil interpolasi
 * bilinear antar pusat sel grid Open-Meteo lalu blur lembut, pekat
 * (alfa hampir penuh) dan TANPA pudar tepi, sehingga menutupi layar
 * penuh tanpa kotak/seam dan basemap di bawahnya tinggal samar.
 * Wilayah grid diberi padding 12% di luar layar oleh fetchGrid.
 */
private fun buildGridFieldBitmap(grid: GridData, hourIdx: Int): ImageBitmap {
    val scale = 18
    val w = grid.cols * scale
    val h = grid.rows * scale
    val pixels = IntArray(w * h)
    for (py in 0 until h) {
        val fy = ((py + 0.5f) / scale - 0.5f).coerceIn(0f, (grid.rows - 1).toFloat())
        val y0 = floor(fy).toInt()
        val y1 = min(y0 + 1, grid.rows - 1)
        val ty = fy - y0
        for (px in 0 until w) {
            val fx = ((px + 0.5f) / scale - 0.5f).coerceIn(0f, (grid.cols - 1).toFloat())
            val x0 = floor(fx).toInt()
            val x1 = min(x0 + 1, grid.cols - 1)
            val tx = fx - x0
            val idx = intArrayOf(
                y0 * grid.cols + x0, y0 * grid.cols + x1,
                y1 * grid.cols + x0, y1 * grid.cols + x1,
            )
            val wgt = floatArrayOf(
                (1f - tx) * (1f - ty), tx * (1f - ty),
                (1f - tx) * ty, tx * ty,
            )
            var speedSum = 0f
            var weightSum = 0f
            for (k in 0 until 4) {
                val point = grid.points.getOrNull(idx[k]) ?: continue
                val spd = point.windSpeedKmh.getOrElse(hourIdx) { Float.NaN }
                if (!spd.isNaN()) {
                    speedSum += spd * wgt[k]
                    weightSum += wgt[k]
                }
            }
            pixels[py * w + px] = if (weightSum > 0f) {
                val color = windSpeedColor(speedSum / weightSum)
                packArgb(0.78f, color.red, color.green, color.blue)
            } else {
                // Tanpa data angin: transparan, basemap terlihat —
                // bukan hijau karangan yang menutup peta.
                packArgb(0f, 0f, 0f, 0f)
            }
        }
    }
    var blurred = pixels
    repeat(2) {
        blurred = boxBlurArgb(blurred, w, h, radius = 4, horizontal = true)
        blurred = boxBlurArgb(blurred, w, h, radius = 4, horizontal = false)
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

/** Blur kotak satu arah (tepi dijepit) untuk melembutkan medan warna grid. */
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
                a += (argb ushr 24) and 0xFF
                r += (argb ushr 16) and 0xFF
                g += (argb ushr 8) and 0xFF
                b += argb and 0xFF
            }
            out[y * w + x] = ((a / count) shl 24) or ((r / count) shl 16) or
                ((g / count) shl 8) or (b / count)
        }
    }
    return out
}

/** Gambar bitmap medan grid tepat menutupi batas lat/lon wilayah grid. */
private fun DrawScope.drawGridField(
    field: ImageBitmap,
    grid: GridData,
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
    drawImage(
        image = field,
        dstOffset = IntOffset(floor(cx - widthPx / 2.0).toInt(), floor(cy - heightPx / 2.0).toInt()),
        dstSize = IntSize(ceil(widthPx).toInt() + 1, ceil(heightPx).toInt() + 1),
        alpha = opacity,
        filterQuality = FilterQuality.Medium,
    )
}

/**
 * Sel grid Cuaca rapat gaya referensi: tiap sel data dibagi sub-sel
 * 3x3 berbatas tipis, warna kategori cuaca semi-transparan sehingga
 * peta + label basemap di bawahnya tetap terbaca (bukan blok opak).
 * Tepi sel dihitung dari proyeksi lat/lon sebenarnya, jadi menempel
 * tepat di peta saat digeser/di-zoom.
 */
private fun DrawScope.drawCuacaCells(
    grid: GridData,
    hourIdx: Int,
    opacity: Float,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
) {
    val dLat = (grid.latTop - grid.latBottom) / grid.rows
    val dLon = (grid.lonRight - grid.lonLeft) / grid.cols
    val border = Color.White.copy(alpha = 0.16f * opacity)
    for (r in 0 until grid.rows) {
        val latTop = grid.latTop - r * dLat
        val latBottom = latTop - dLat
        for (c in 0 until grid.cols) {
            val point = grid.points.getOrNull(r * grid.cols + c) ?: continue
            val lonLeft = grid.lonLeft + c * dLon
            val topLeft = Slippy.project(
                latTop, lonLeft, centerLat, centerLon, zoom, size.width, size.height,
            )
            val bottomRight = Slippy.project(
                latBottom, lonLeft + dLon, centerLat, centerLon, zoom,
                size.width, size.height,
            )
            if (bottomRight.x < 0f || bottomRight.y < 0f ||
                topLeft.x > size.width || topLeft.y > size.height
            ) {
                continue
            }
            val rectSize = androidx.compose.ui.geometry.Size(
                width = (bottomRight.x - topLeft.x).coerceAtLeast(1f),
                height = (bottomRight.y - topLeft.y).coerceAtLeast(1f),
            )
            drawRect(
                color = cuacaCellColor(point.weatherCode.getOrElse(hourIdx) { -1 })
                    .copy(alpha = 0.46f * opacity),
                topLeft = topLeft,
                size = rectSize,
            )
            // Sub-sel rapat 3x3 di dalam tiap sel data: tampilan grid
            // kecil seperti referensi tanpa menambah titik fetch, dan
            // alfa rendah membuat peta+label tetap terbaca.
            val subW = rectSize.width / 3f
            val subH = rectSize.height / 3f
            for (sy in 0 until 3) {
                for (sx in 0 until 3) {
                    drawRect(
                        color = border,
                        topLeft = Offset(topLeft.x + sx * subW, topLeft.y + sy * subH),
                        size = androidx.compose.ui.geometry.Size(subW, subH),
                        style = Stroke(width = 0.7f),
                    )
                }
            }
        }
    }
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
                color = color.copy(alpha = 0.38f * opacity),
            )
            drawPath(
                path = path,
                color = color.copy(alpha = 0.95f * opacity),
                style = Stroke(width = 2.2f),
            )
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
    // Setengah tinggi bolt dalam px layar: ikon kuning jelas terlihat
    // tersebar seperti referensi di semua zoom (overzoom dari z7).
    val baseSize = when {
        zoom < 5f -> 21f
        zoom < 8f -> 25f
        else -> 29f
    }
    val bolt = Path()
    for (tile in tiles) {
        val points = store.peek(frame.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
        for (point in points) {
            val cx = tile.leftPx + point.x * tile.sizePx
            val cy = tile.topPx + point.y * tile.sizePx
            if (cx < -40f || cy < -40f || cx > size.width + 40f || cy > size.height + 40f) {
                continue
            }
            val ageMin = if (point.timeSec > 0L) {
                ((frame.timeSec - point.timeSec) / 60f).coerceIn(0f, 120f)
            } else {
                30f
            }
            val freshness = 1f - ageMin / 120f * 0.65f
            val s = baseSize * (0.8f + 0.35f * freshness)
            drawCircle(
                color = Color(0xFFFFC400).copy(alpha = 0.30f * freshness * opacity),
                radius = s * 1.15f,
                center = Offset(cx, cy),
            )
            bolt.reset()
            bolt.moveTo(cx + 0.22f * s, cy - s)
            bolt.lineTo(cx - 0.48f * s, cy + 0.18f * s)
            bolt.lineTo(cx - 0.06f * s, cy + 0.18f * s)
            bolt.lineTo(cx - 0.22f * s, cy + s)
            bolt.lineTo(cx + 0.52f * s, cy - 0.22f * s)
            bolt.lineTo(cx + 0.08f * s, cy - 0.22f * s)
            bolt.close()
            drawPath(
                path = bolt,
                color = Color(0xFFFFC400).copy(
                    alpha = ((0.55f + 0.45f * freshness) * opacity).coerceIn(0f, 1f)
                ),
            )
            drawPath(
                path = bolt,
                color = Color.Black.copy(alpha = 0.35f * freshness * opacity),
                style = Stroke(width = 1.2f),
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
    for (quake in quakes) {
        val p = Slippy.project(quake.lat, quake.lon, centerLat, centerLon, zoom, size.width, size.height)
        if (p.x < -50f || p.y < -50f || p.x > size.width + 50f || p.y > size.height + 50f) continue
        val radius = (9f + quake.magnitude.toFloat() * 4.5f).coerceAtMost(34f)
        val color = parseHexColor(quake.colorHex) ?: quakeBadgeColor(quake.magnitude)
        drawCircle(color = color.copy(alpha = 0.88f), radius = radius, center = p)
        drawCircle(
            color = Color.White.copy(alpha = 0.9f),
            radius = radius,
            center = p,
            style = Stroke(width = 2f),
        )
        if (selected != null && quake.timeSec == selected.timeSec && quake.name == selected.name) {
            drawCircle(
                color = Color(0xFFFF8A00),
                radius = radius + 7f,
                center = p,
                style = Stroke(width = 3f),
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
        val p = Slippy.project(storm.lat, storm.lon, centerLat, centerLon, zoom, size.width, size.height)
        if (p.x < -80f || p.y < -80f || p.x > size.width + 80f || p.y > size.height + 80f) continue
        val color = parseHexColor(storm.colorHex) ?: Color(0xFFFA940F)
        drawCircle(color = color.copy(alpha = 0.22f), radius = 34f, center = p)
        drawCircle(color = color, radius = 34f, center = p, style = Stroke(width = 3f))
        drawCircle(color = color.copy(alpha = 0.85f), radius = 19f, center = p, style = Stroke(width = 2.5f))
        drawCircle(color = Color.White, radius = 5f, center = p)
        drawContext.canvas.nativeCanvas.drawText(
            storm.name,
            p.x,
            p.y - 44f,
            labelPaint,
        )
    }
}

private class WindParticle(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var age: Float = 0f,
    var life: Float = 3f,
)

private fun respawnParticle(p: WindParticle, widthPx: Float, heightPx: Float) {
    p.x = (Math.random() * widthPx).toFloat()
    p.y = (Math.random() * heightPx).toFloat()
    p.vx = 0f
    p.vy = 0f
    p.age = 0f
    p.life = 2.5f + (Math.random() * 3.0).toFloat()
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
    while (particles.size < 330) {
        val p = WindParticle()
        respawnParticle(p, widthPx, heightPx)
        p.age = (Math.random() * p.life).toFloat()
        particles.add(p)
    }
    val speedScale = 2.2f + zoom * 0.18f
    for (p in particles) {
        p.age += dt
        if (p.age > p.life || p.x < -20f || p.y < -20f || p.x > widthPx + 20f || p.y > heightPx + 20f) {
            respawnParticle(p, widthPx, heightPx)
            continue
        }
        val (lat, lon) = Slippy.unproject(p.x, p.y, centerLat, centerLon, zoom, widthPx, heightPx)
        var lonUnwrapped = lon
        while (lonUnwrapped < grid.lonLeft - 180.0) lonUnwrapped += 360.0
        while (lonUnwrapped > grid.lonRight + 180.0) lonUnwrapped -= 360.0
        val fx = ((lonUnwrapped - grid.lonLeft) / (grid.lonRight - grid.lonLeft) * grid.cols - 0.5)
            .toFloat().coerceIn(0f, (grid.cols - 1).toFloat())
        val fy = ((grid.latTop - lat) / (grid.latTop - grid.latBottom) * grid.rows - 0.5)
            .toFloat().coerceIn(0f, (grid.rows - 1).toFloat())
        val x0 = fx.toInt().coerceIn(0, grid.cols - 1)
        val y0 = fy.toInt().coerceIn(0, grid.rows - 1)
        val x1 = min(x0 + 1, grid.cols - 1)
        val y1 = min(y0 + 1, grid.rows - 1)
        val tx = fx - x0
        val ty = fy - y0
        fun bilinear(arr: FloatArray): Float {
            val a = arr[y0 * grid.cols + x0]
            val b = arr[y0 * grid.cols + x1]
            val c = arr[y1 * grid.cols + x0]
            val d = arr[y1 * grid.cols + x1]
            return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
        }
        val targetVx = bilinear(windU) * speedScale
        val targetVy = bilinear(windV) * speedScale
        p.vx += (targetVx - p.vx) * 0.08f
        p.vy += (targetVy - p.vy) * 0.08f
        p.x += p.vx * dt
        p.y += p.vy * dt
    }
}

private fun DrawScope.drawParticles(particles: List<WindParticle>) {
    for (p in particles) {
        val fade = sin((PI * (p.age / p.life).coerceIn(0f, 1f)).toFloat())
        if (fade <= 0.02f) continue
        // Garis bawah gelap + streak putih: partikel tetap jelas di
        // atas basemap terang maupun medan angin transparan.
        drawLine(
            color = Color.Black.copy(alpha = 0.38f * fade),
            start = Offset(p.x - p.vx * 0.09f, p.y - p.vy * 0.09f),
            end = Offset(p.x, p.y),
            strokeWidth = 3.8f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.85f * fade),
            start = Offset(p.x - p.vx * 0.09f, p.y - p.vy * 0.09f),
            end = Offset(p.x, p.y),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round,
        )
    }
}
