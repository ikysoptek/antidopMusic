package com.antidop.music.weathermap

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private enum class WmSheet { NONE, QUAKE, TYPHOON, PINPOINT, SEARCH, SETTINGS }

private val gridOffsetHours = listOf(0, 24, 48, 72)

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
    var gridOffsetIdx by remember { mutableIntStateOf(0) }

    var grid by remember { mutableStateOf<GridData?>(null) }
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

    var overlayOpacity by remember { mutableFloatStateOf(0.85f) }
    var showLegend by remember { mutableStateOf(true) }
    var particlesOn by remember { mutableStateOf(true) }

    var flyJob by remember { mutableStateOf<Job?>(null) }
    var flyGen by remember { mutableIntStateOf(0) }

    val tempPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 0f, 1f, android.graphics.Color.argb(160, 0, 0, 0))
        }
    }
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
        val latPad = (latTop - latBottom) * 0.12
        val lonPad = (lonRight - lonLeft) * 0.12
        latTop = min(84.0, latTop + latPad)
        latBottom = max(-84.0, latBottom - latPad)
        lonLeft -= lonPad
        lonRight += lonPad
        if (lonRight - lonLeft > 350.0) {
            lonLeft = -180.0
            lonRight = 180.0
        }
        gridLoading = true
        try {
            grid = WmClient.loadGrid(latTop, latBottom, lonLeft, lonRight, cols = 8, rows = 6)
            gridError = null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            gridError = "Gagal memuat data grid ${layer.title.lowercase()}. Periksa koneksi internetmu."
        } finally {
            gridLoading = false
        }
    }

    fun loadLayer(target: WmLayer, force: Boolean = false) {
        if (loadingMap[target] == true) return
        when (target) {
            WmLayer.CUACA, WmLayer.ANGIN -> {
                gridJob?.cancel()
                gridJob = scope.launch { fetchGrid() }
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
                        if (frames.isEmpty()) {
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
    val cameraBucket = Triple(
        (centerLat * 1.5).roundToInt(),
        (centerLon * 1.5).roundToInt(),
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
                    gridOffsetIdx = (gridOffsetIdx + 1) % gridOffsetHours.size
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
    val gridHourIdx = grid?.hourIndexFor(nowSec + gridOffsetHours[gridOffsetIdx] * 3600L) ?: 0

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
    val baseTileZoom = zoom.roundToInt().coerceIn(2, 13)
    val baseTiles = if (mapSize.width > 0) {
        Slippy.placedTiles(
            centerLat, centerLon, zoom,
            mapSize.width.toFloat(), mapSize.height.toFloat(), baseTileZoom, margin = 1,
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
    val neededUrls = remember(baseTiles, overlayTiles, currentFrame, layer) {
        val urls = ArrayList<String>()
        baseTiles.forEach { urls.add(Basemap.tileUrl(it.z, it.urlX, it.y)) }
        if (currentFrame != null) {
            overlayTiles.forEach { urls.add(currentFrame.tileUrl(it.z, it.urlX, it.y)) }
        }
        urls.distinct()
    }
    LaunchedEffect(neededUrls) {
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

    val activeLoading = loadingMap[layer] == true || (isGridLayer && gridLoading)
    val activeError = if (isGridLayer) gridError else errorMap[layer]
    val showCenterLoading = (loadingMap[layer] == true && frames.isEmpty() && isTileLayer) ||
        (isGridLayer && gridLoading && grid == null) ||
        (layer == WmLayer.GEMPA && loadingMap[layer] == true && quakes.isEmpty() && sheet == WmSheet.NONE)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2E6F79)),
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
                        val newZoom = (oldZoom + log2(zoomChange)).coerceIn(2.5f, 12.5f)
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
                                    targetZoom = (zoom + 1f).coerceAtMost(12.5f),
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
            particleTick
            val w = size.width
            val h = size.height
            drawRect(color = Color(0xFF2E6F79))
            for (tile in baseTiles) {
                val bmp = tileStore.peek(Basemap.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(tile.leftPx.roundToInt(), tile.topPx.roundToInt()),
                    dstSize = IntSize(tile.sizePx.roundToInt(), tile.sizePx.roundToInt()),
                    colorFilter = Basemap.tintFilter,
                )
            }
            when {
                isTileLayer && currentFrame != null -> {
                    for (tile in overlayTiles) {
                        val bmp = tileStore.peek(
                            currentFrame.tileUrl(tile.z, tile.urlX, tile.y)
                        ) ?: continue
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(tile.leftPx.roundToInt(), tile.topPx.roundToInt()),
                            dstSize = IntSize(tile.sizePx.roundToInt(), tile.sizePx.roundToInt()),
                            alpha = if (layer == WmLayer.SATELIT) overlayOpacity * 0.8f else overlayOpacity,
                        )
                    }
                }
                isGridLayer && grid != null -> {
                    drawGridCells(
                        grid = grid!!,
                        hourIdx = gridHourIdx,
                        layer = layer,
                        opacity = overlayOpacity,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        zoom = zoom,
                        tempPaint = tempPaint,
                    )
                    if (layer == WmLayer.ANGIN && particlesOn) {
                        drawParticles(particles)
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
            // Label kota putih di atas overlay, seperti referensi.
            for (tile in baseTiles) {
                val bmp = tileStore.peek(Basemap.tileUrl(tile.z, tile.urlX, tile.y)) ?: continue
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(tile.leftPx.roundToInt(), tile.topPx.roundToInt()),
                    dstSize = IntSize(tile.sizePx.roundToInt(), tile.sizePx.roundToInt()),
                    alpha = 0.95f,
                    colorFilter = Basemap.labelFilter,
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

        if (sheet == WmSheet.NONE) {
            val controlsBottom = if (hasTimeline) 228.dp else 150.dp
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
                        flyTo(centerLat, centerLon, (zoom + 1f).coerceAtMost(12.5f), durationMs = 320)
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
                    // Pill waktu tengah + tombol play.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (hasTimeline) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.78f))
                                    .clickable { playing = !playing },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playing) {
                                        Icons.Rounded.Pause
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = if (playing) "Jeda animasi" else "Putar animasi",
                                    tint = Color(0xFFFFB74D),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        val pillText = when {
                            isGridLayer -> {
                                val targetSec = (nowSec / 3600L + gridOffsetHours[gridOffsetIdx]) * 3600L
                                fmtPillTime(targetSec) +
                                    if (gridOffsetHours[gridOffsetIdx] > 0) " (Prakiraan)" else ""
                            }
                            isTileLayer && currentFrame != null ->
                                fmtPillTime(currentFrame.timeSec) +
                                    if (currentFrame.isForecast) " (Prakiraan)" else ""
                            layer == WmLayer.GEMPA ->
                                "${filteredQuakes.size} gempa • ${quakeFilter.label}"
                            layer == WmLayer.TOPAN ->
                                if (typhoons.isEmpty()) {
                                    "Tidak ada topan aktif"
                                } else {
                                    "${typhoons.size} topan aktif"
                                }
                            else -> layer.title
                        }
                        Text(
                            text = pillText,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .clickable {
                                    if (layer == WmLayer.GEMPA) sheet = WmSheet.QUAKE
                                    if (layer == WmLayer.TOPAN) sheet = WmSheet.TYPHOON
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    if (hasTimeline) {
                        val total: Int
                        val selectedIdx: Int
                        val marks: List<Pair<Float, String>>
                        if (isGridLayer) {
                            total = gridOffsetHours.size
                            selectedIdx = gridOffsetIdx
                            marks = gridOffsetHours.mapIndexed { idx, offset ->
                                (idx.toFloat() / (gridOffsetHours.size - 1)) to
                                    if (offset == 0) "Sekarang" else "+$offset"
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
                                onSelect = { idx ->
                                    playing = false
                                    if (isGridLayer) {
                                        gridOffsetIdx = idx
                                    } else {
                                        frameIndexMap[layer] = idx
                                    }
                                },
                            )
                        }
                    }
                    if (showLegend) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 10.dp, top = 6.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            LayerLegend(layer = layer)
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
    val offsets = when (layer) {
        WmLayer.RADAR -> listOf(-24, -12, -6, -1, 0, 1, 3)
        WmLayer.SATELIT -> listOf(-24, -12, -6, 0)
        WmLayer.PETIR -> listOf(-3, -2, -1, 0)
        else -> listOf(0)
    }
    val firstTime = frames.first().timeSec
    val lastTime = frames.last().timeSec
    val marks = ArrayList<Pair<Float, String>>()
    for (offset in offsets) {
        val target = nowSec + offset * 3600L
        if (target < firstTime - 1800L || target > lastTime + 1800L) continue
        val idx = frames.indices.minByOrNull { abs(frames[it].timeSec - target) } ?: continue
        val fraction = idx.toFloat() / (frames.size - 1)
        if (marks.any { abs(it.first - fraction) < 0.04f }) continue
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
    0, 1 -> Color(0xFFFFB300)
    2 -> Color(0xFFFFD54F)
    3 -> Color(0xFF90A4AE)
    45, 48 -> Color(0xFFB0BEC5)
    51, 53, 55, 56, 57 -> Color(0xFF4FC3F7)
    61, 63, 65, 66, 67, 80, 81, 82 -> Color(0xFF1E88E5)
    71, 73, 75, 77, 85, 86 -> Color(0xFFECEFF1)
    95, 96, 99 -> Color(0xFF7E57C2)
    else -> Color(0xFF90A4AE)
}

private fun windSpeedColor(speedKmh: Float): Color {
    val stops = listOf(
        0f to Color(0xFF1B6CA8),
        10f to Color(0xFF29B6C8),
        20f to Color(0xFF43C465),
        30f to Color(0xFF8ED94F),
        45f to Color(0xFFF2D13D),
        60f to Color(0xFFF28C28),
        75f to Color(0xFFE64B35),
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

private fun DrawScope.drawGridCells(
    grid: GridData,
    hourIdx: Int,
    layer: WmLayer,
    opacity: Float,
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
    tempPaint: Paint,
) {
    val dLat = (grid.latTop - grid.latBottom) / grid.rows
    val dLon = (grid.lonRight - grid.lonLeft) / grid.cols
    tempPaint.textSize = 13.sp.toPx()
    for (r in 0 until grid.rows) {
        for (c in 0 until grid.cols) {
            val point = grid.points.getOrNull(r * grid.cols + c) ?: continue
            val latT = grid.latTop - r * dLat
            val latB = latT - dLat
            val lonL = grid.lonLeft + c * dLon
            val lonR = lonL + dLon
            val p1 = Slippy.project(latT, lonL, centerLat, centerLon, zoom, size.width, size.height)
            val p2 = Slippy.project(latB, lonR, centerLat, centerLon, zoom, size.width, size.height)
            val left = min(p1.x, p2.x)
            val top = min(p1.y, p2.y)
            val cellW = abs(p2.x - p1.x) + 1f
            val cellH = abs(p2.y - p1.y) + 1f
            if (left + cellW < 0f || top + cellH < 0f || left > size.width || top > size.height) {
                continue
            }
            val color: Color
            val alpha: Float
            if (layer == WmLayer.CUACA) {
                val code = point.weatherCode.getOrElse(hourIdx) { -1 }
                color = cuacaCellColor(code)
                alpha = 0.72f * opacity
            } else {
                val spd = point.windSpeedKmh.getOrElse(hourIdx) { Float.NaN }
                color = windSpeedColor(spd)
                alpha = 0.62f * opacity
            }
            if (color != Color.Transparent) {
                drawRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(left, top),
                    size = Size(cellW, cellH),
                )
            }
            if (layer == WmLayer.CUACA && cellW > 54f && cellH > 40f) {
                val temp = point.tempC.getOrElse(hourIdx) { Float.NaN }
                if (!temp.isNaN()) {
                    drawContext.canvas.nativeCanvas.drawText(
                        "${temp.roundToInt()}°",
                        left + cellW / 2f,
                        top + cellH / 2f + tempPaint.textSize / 3f,
                        tempPaint,
                    )
                }
            }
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
        val color = parseHexColor(quake.colorHex) ?: when {
            quake.magnitude >= 4.5 -> Color(0xFFFF7043)
            quake.magnitude >= 3.0 -> Color(0xFF38E319)
            quake.magnitude >= 2.5 -> Color(0xFF42CFD4)
            else -> Color(0xFF707DDC)
        }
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
    while (particles.size < 220) {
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
        drawLine(
            color = Color.White.copy(alpha = 0.55f * fade),
            start = Offset(p.x - p.vx * 0.07f, p.y - p.vy * 0.07f),
            end = Offset(p.x, p.y),
            strokeWidth = 2.2f,
            cap = StrokeCap.Round,
        )
    }
}
