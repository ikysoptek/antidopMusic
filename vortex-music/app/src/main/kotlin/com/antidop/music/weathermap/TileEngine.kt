package com.antidop.music.weathermap

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Matematika slippy-map (Web Mercator) untuk mesin peta Canvas sendiri. */
object Slippy {
    fun worldSizePx(zoom: Float): Double = 256.0 * 2.0.pow(zoom.toDouble())

    /** Fraksi Y Mercator 0 (utara) .. 1 (selatan). */
    fun mercYFraction(lat: Double): Double {
        val clamped = lat.coerceIn(-85.0511, 85.0511)
        return (1.0 - asinh(tan(Math.toRadians(clamped))) / PI) / 2.0
    }

    fun latFromMercYFraction(y: Double): Double =
        Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y))))

    fun wrapLon(lon: Double): Double {
        var result = lon
        while (result > 180.0) result -= 360.0
        while (result < -180.0) result += 360.0
        return result
    }

    /** Proyeksi lat/lon ke piksel layar relatif kamera. Delta lon dibungkus -180..180. */
    fun project(
        lat: Double,
        lon: Double,
        centerLat: Double,
        centerLon: Double,
        zoom: Float,
        widthPx: Float,
        heightPx: Float,
    ): Offset {
        val world = worldSizePx(zoom)
        var dLon = lon - centerLon
        while (dLon > 180.0) dLon -= 360.0
        while (dLon < -180.0) dLon += 360.0
        val x = widthPx / 2.0 + dLon / 360.0 * world
        val y = heightPx / 2.0 + (mercYFraction(lat) - mercYFraction(centerLat)) * world
        return Offset(x.toFloat(), y.toFloat())
    }

    /** Kebalikan [project]: piksel layar menjadi lat/lon. */
    fun unproject(
        xPx: Float,
        yPx: Float,
        centerLat: Double,
        centerLon: Double,
        zoom: Float,
        widthPx: Float,
        heightPx: Float,
    ): Pair<Double, Double> {
        val world = worldSizePx(zoom)
        val lon = wrapLon(centerLon + (xPx - widthPx / 2.0) / world * 360.0)
        val yFrac = mercYFraction(centerLat) + (yPx - heightPx / 2.0) / world
        val lat = latFromMercYFraction(yFrac).coerceIn(-85.0511, 85.0511)
        return lat to lon
    }

    /** Tile yang siap digambar: posisi layar + koordinat tile (x belum dibungkus). */
    data class PlacedTile(
        val z: Int,
        val x: Int,
        val y: Int,
        val leftPx: Float,
        val topPx: Float,
        val sizePx: Float,
    ) {
        val urlX: Int
            get() {
                val n = 1 shl z
                return ((x % n) + n) % n
            }
    }

    /**
     * Daftar tile pada level bulat [tileZoom] yang menutupi layar, dengan
     * [margin] tile ekstra di sekelilingnya untuk prefetch saat digeser.
     */
    fun placedTiles(
        centerLat: Double,
        centerLon: Double,
        zoom: Float,
        widthPx: Float,
        heightPx: Float,
        tileZoom: Int,
        margin: Int = 1,
    ): List<PlacedTile> {
        if (widthPx <= 0f || heightPx <= 0f) return emptyList()
        val n = (1 shl tileZoom).toDouble()
        val tileSizePx = (256.0 * 2.0.pow((zoom - tileZoom).toDouble())).toFloat()
        val centerTileX = (centerLon + 180.0) / 360.0 * n
        val centerTileY = mercYFraction(centerLat) * n
        val halfW = widthPx / 2.0 / tileSizePx
        val halfH = heightPx / 2.0 / tileSizePx
        val xStart = floor(centerTileX - halfW).toInt() - margin
        val xEnd = ceil(centerTileX + halfW).toInt() + margin
        val yStart = (floor(centerTileY - halfH).toInt() - margin).coerceAtLeast(0)
        val yEnd = (ceil(centerTileY + halfH).toInt() + margin).coerceAtMost((1 shl tileZoom) - 1)
        val out = ArrayList<PlacedTile>()
        for (ty in yStart..yEnd) {
            for (tx in xStart..xEnd) {
                val left = (widthPx / 2.0 + (tx - centerTileX) * tileSizePx).toFloat()
                val top = (heightPx / 2.0 + (ty - centerTileY) * tileSizePx).toFloat()
                // +1px tumpang tindih agar tidak ada garis celah antar tile.
                out.add(PlacedTile(tileZoom, tx, ty, left, top, tileSizePx + 1f))
            }
        }
        return out
    }
}

/** URL tile peta dasar OpenStreetMap + atribusi yang ditampilkan apa adanya. */
object Basemap {
    const val ATTRIBUTION = "© OpenStreetMap contributors"

    fun tileUrl(z: Int, x: Int, y: Int): String = "https://tile.openstreetmap.org/$z/$x/$y.png"

    /**
     * Filter warna peta dasar agar menyerupai referensi: darat krem OSM
     * menjadi hijau sage, laut biru muda menjadi teal, hutan lebih gelap.
     */
    val tintFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.65f, 0.15f, -0.35f, 0f, -20f,
                -0.20f, 0.15f, 0.50f, 0f, 0f,
                -0.50f, 0.15f, 0.80f, 0f, -14f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )

    /**
     * Pass kedua di atas overlay: hanya piksel gelap (label kota/jalan)
     * yang digambar ulang sebagai putih transparan, sisanya hilang.
     * Hasilnya label putih kecil seperti referensi, tetap di atas radar.
     */
    val labelFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0f, 0f, 0f, 0f, 255f,
                0f, 0f, 0f, 0f, 255f,
                0f, 0f, 0f, 0f, 255f,
                -0.73f, -0.73f, -0.73f, 0f, 255f,
            )
        )
    )
}

/**
 * Cache tile dua lapis: LRU memori (maks 192 bitmap, nilai null = tile
 * kosong HTTP 204 yang sudah diketahui) + cache disk sederhana di cacheDir.
 */
class TileStore(context: Context) {
    private val diskDir = File(context.cacheDir, "wm_tiles").apply { mkdirs() }

    private val mem = object : LinkedHashMap<String, ImageBitmap?>(192, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>): Boolean =
            size > 192
    }

    /** Naik setiap ada tile baru masuk; dibaca Canvas agar menggambar ulang. */
    val version = mutableIntStateOf(0)

    /** Jumlah unduhan tile yang sedang berjalan (indikator loading halus). */
    val pending = mutableIntStateOf(0)

    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun peek(url: String): ImageBitmap? = synchronized(mem) { mem[url] }

    fun isKnown(url: String): Boolean = synchronized(mem) { mem.containsKey(url) }

    private fun diskFile(url: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(diskDir, "$name.img")
    }

    private fun put(url: String, bitmap: ImageBitmap?) {
        synchronized(mem) { mem[url] = bitmap }
        version.intValue++
    }

    /**
     * Muat satu tile (memori -> disk -> jaringan). Aman dipanggil berulang;
     * URL yang sama tidak diunduh dua kali bersamaan. Kegagalan jaringan
     * dibiarkan tidak ter-cache agar bisa dicoba lagi saat peta digeser.
     */
    suspend fun load(url: String) {
        if (isKnown(url) || !inFlight.add(url)) return
        pending.intValue++
        try {
            withContext(Dispatchers.IO) {
                val file = diskFile(url)
                if (file.exists() && file.length() > 0L) {
                    val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                    if (bmp != null) {
                        put(url, bmp.asImageBitmap())
                        return@withContext
                    }
                    runCatching { file.delete() }
                }
                val userAgent = if (url.contains("openstreetmap")) {
                    "antidopMusic/1.0 (Android)"
                } else {
                    "okhttp/4.12.0"
                }
                val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
                WmClient.http.newCall(req).execute().use { resp ->
                    when {
                        // 204 = tile sah tapi kosong (mis. tidak ada petir/peringatan).
                        resp.code == 204 -> put(url, null)
                        resp.isSuccessful -> {
                            val bytes = resp.body?.bytes()
                            val bmp = bytes?.let {
                                runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
                            }
                            if (bmp != null && bytes != null) {
                                runCatching { file.writeBytes(bytes) }
                                put(url, bmp.asImageBitmap())
                            } else if (bytes != null && bytes.isEmpty()) {
                                put(url, null)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        } catch (e: Exception) {
            // Jaringan gagal: tile dibiarkan kosong, basemap tetap tampil.
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally {
            inFlight.remove(url)
            pending.intValue = (pending.intValue - 1).coerceAtLeast(0)
        }
    }

    /** Pangkas cache disk bila melewati ~64 MB (file tertua dibuang). */
    fun pruneDiskIfNeeded() {
        runCatching {
            val files = diskDir.listFiles() ?: return
            var total = files.sumOf { it.length() }
            if (total <= 64L * 1024 * 1024) return
            for (file in files.sortedBy { it.lastModified() }) {
                if (total <= 48L * 1024 * 1024) break
                total -= file.length()
                file.delete()
            }
        }
    }
}
