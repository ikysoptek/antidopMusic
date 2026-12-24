package com.antidop.music.weathermap

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
                // Ukuran persis tanpa tumpang tindih: overlay
                // semi-transparan yang tumpang tindih menggambar alfa
                // ganda di tepi tile = garis kotak seam yang terlihat.
                // Tile dasar opak diperluas 0,6px saat digambar untuk
                // menutup celah subpiksel; titik/poligon vektor memakai
                // sizePx ini sebagai skala persis tile-nya.
                out.add(PlacedTile(tileZoom, tx, ty, left, top, tileSizePx))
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
     * Warna latar di balik tile: teal yang sama persis dengan laut hasil
     * tint di bawah, jadi celah tile yang belum termuat tidak terlihat
     * sebagai seam/kotak.
     */
    val background: Color = Color(0xFF2C6466)

    /**
     * Filter warna peta dasar ke palet referensi: darat krem OSM
     * (242,239,233) menjadi sage abu-hijau redup sekitar (96,108,93),
     * laut biru muda (170,211,223) menjadi teal pekat sekitar
     * (44,100,101) = warna [background], hutan menjadi sage lebih gelap.
     * Bukan hijau terang: saturasi diturunkan lewat koefisien silang.
     */
    private val tintMatrix = floatArrayOf(
        0.78f, 0f, -0.38f, 0f, -4f,
        0.02f, 0.16f, 0.20f, 0f, 18f,
        -0.20f, 0.05f, 0.50f, 0f, 12f,
        0f, 0f, 0f, 1f, 0f,
    )

    val tintFilter: ColorFilter = ColorFilter.colorMatrix(ColorMatrix(tintMatrix))

    /** Versi native [tintFilter] untuk menggambar tile ke RectF persis. */
    val tintNativeFilter: android.graphics.ColorMatrixColorFilter =
        android.graphics.ColorMatrixColorFilter(tintMatrix)

    /**
     * Pass kedua di atas overlay: hanya piksel gelap (label kota, batas
     * wilayah, garis pantai) yang digambar ulang sebagai putih-abu
     * transparan, sisanya hilang. Hasilnya label kecil putih-abu dan
     * batas wilayah putih tipis seperti referensi, tetap di atas
     * radar/satelit. Darat/laut hasil tint cukup terang sehingga
     * alfanya negatif (tidak ikut tergambar).
     */
    // Alfa = 330 - 0,70*(r+g+b): darat krem/laut teal sumber tetap
    // negatif (tidak tergambar), inti label gelap pekat, tepi anti-alias
    // label abu ikut terbaca tipis di atas overlay.
    private val labelMatrix = floatArrayOf(
        0f, 0f, 0f, 0f, 242f,
        0f, 0f, 0f, 0f, 246f,
        0f, 0f, 0f, 0f, 248f,
        -0.70f, -0.70f, -0.70f, 0f, 330f,
    )

    val labelFilter: ColorFilter = ColorFilter.colorMatrix(ColorMatrix(labelMatrix))

    /** Versi native [labelFilter] untuk menggambar tile ke RectF persis. */
    val labelNativeFilter: android.graphics.ColorMatrixColorFilter =
        android.graphics.ColorMatrixColorFilter(labelMatrix)

    // Alfa = 6*(B-R): laut/sungai OSM (170,211,223) -> pekat, darat krem
    // (242,239,233) dan darat lain B<=R -> hilang. Dipakai sebagai masker
    // laut di atas medan Cuaca (biru hanya di darat, tepi mengikuti garis
    // pantai persis seperti aslinya) dan, versi hitamnya, sebagai outline
    // garis pantai di atas medan Angin yang opak.
    private val seaAlphaRow = floatArrayOf(-6f, 0f, 6f, 0f, 0f)

    private val seaMaskMatrix = floatArrayOf(
        0f, 0f, 0f, 0f, 44f,
        0f, 0f, 0f, 0f, 100f,
        0f, 0f, 0f, 0f, 101f,
        seaAlphaRow[0], seaAlphaRow[1], seaAlphaRow[2], seaAlphaRow[3], seaAlphaRow[4],
    )

    /** Laut teal pekat, darat transparan (masker pantai layer Cuaca). */
    val seaMaskNativeFilter: android.graphics.ColorMatrixColorFilter =
        android.graphics.ColorMatrixColorFilter(seaMaskMatrix)

    private val seaBlackMatrix = floatArrayOf(
        0f, 0f, 0f, 0f, 8f,
        0f, 0f, 0f, 0f, 18f,
        0f, 0f, 0f, 0f, 16f,
        seaAlphaRow[0], seaAlphaRow[1], seaAlphaRow[2], seaAlphaRow[3], seaAlphaRow[4],
    )

    /** Bentuk laut hitam pekat; digeser beberapa px lalu interiornya
     * dilubangi masker laut, menyisakan outline hitam garis pantai. */
    val seaBlackNativeFilter: android.graphics.ColorMatrixColorFilter =
        android.graphics.ColorMatrixColorFilter(seaBlackMatrix)

    // Label gelap untuk Satelit: awan abu-putih opak, label putih hilang
    // di atasnya; aslinya label + garis pantai abu gelap di atas awan.
    private val darkLabelMatrix = floatArrayOf(
        0f, 0f, 0f, 0f, 38f,
        0f, 0f, 0f, 0f, 42f,
        0f, 0f, 0f, 0f, 46f,
        -0.70f, -0.70f, -0.70f, 0f, 330f,
    )

    val darkLabelNativeFilter: android.graphics.ColorMatrixColorFilter =
        android.graphics.ColorMatrixColorFilter(darkLabelMatrix)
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

    /**
     * Buang tile [urls] dari cache memori DAN disk agar muat berikutnya
     * benar-benar mengambil ulang dari jaringan (tombol refresh).
     */
    fun invalidate(urls: Collection<String>) {
        if (urls.isEmpty()) return
        synchronized(mem) { urls.forEach { mem.remove(it) } }
        urls.forEach { url -> runCatching { diskFile(url).delete() } }
        version.intValue++
    }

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

/**
 * Satu sambaran petir dari tile vektor Weathernews.
 * [x]/[y] adalah fraksi 0..1 di dalam tile-nya, [timeSec] waktu sambaran.
 */
data class ThunderPoint(val x: Float, val y: Float, val timeSec: Long)

/** Pembaca protobuf minimal untuk tile vektor (petir & peringatan). */
private class MvtReader(private val bytes: ByteArray) {
    var pos = 0
    val done: Boolean get() = pos >= bytes.size

    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (pos < bytes.size) {
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 63) break
        }
        return result
    }

    fun lengthDelimited(): ByteArray {
        val len = varint().toInt().coerceIn(0, bytes.size - pos)
        val out = bytes.copyOfRange(pos, pos + len)
        pos += len
        return out
    }

    /** Bilangan fixed32 little-endian (wire type 5), untuk nilai float. */
    fun fixed32(): Int {
        var result = 0
        repeat(4) { i ->
            if (pos < bytes.size) result = result or ((bytes[pos++].toInt() and 0xFF) shl (8 * i))
        }
        return result
    }

    /** Bilangan fixed64 little-endian (wire type 1), untuk nilai double. */
    fun fixed64(): Long {
        var result = 0L
        repeat(8) { i ->
            if (pos < bytes.size) {
                result = result or ((bytes[pos++].toLong() and 0xFFL) shl (8 * i))
            }
        }
        return result
    }

    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> pos = minOf(bytes.size, pos + 8)
            2 -> lengthDelimited()
            5 -> pos = minOf(bytes.size, pos + 4)
            else -> pos = bytes.size
        }
    }
}

/**
 * Parser tile vektor (format protobuf Mapbox Vector Tile) khusus layer petir.
 *
 * Terverifikasi dari VM 2026-12-24: katalog thunder memberi tile BUKAN gambar
 * raster melainkan vector tile (layer "thunder", extent 4096, fitur POINT,
 * tag "tm" = epoch detik sambaran). Itulah sebabnya layer petir dulu selalu
 * kosong: byte-nya gagal didekode sebagai bitmap. Data hanya ada sampai z7
 * (z8 ke atas selalu HTTP 204, di atas z10 HTTP 400), tile tanpa sambaran
 * juga menjawab HTTP 204.
 */
object ThunderTiles {
    fun parse(data: ByteArray): List<ThunderPoint> =
        runCatching { parseTile(data) }.getOrDefault(emptyList())

    private fun zigzag(value: Long): Long = (value ushr 1) xor -(value and 1L)

    private fun parseTile(data: ByteArray): List<ThunderPoint> {
        val out = ArrayList<ThunderPoint>()
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            // Field 3 = layer.
            if (field == 3 && wire == 2) parseLayer(reader.lengthDelimited(), out)
            else reader.skip(wire)
        }
        return out
    }

    private fun parseLayer(data: ByteArray, out: MutableList<ThunderPoint>) {
        var extent = 4096
        val keys = ArrayList<String>()
        val values = ArrayList<Long>()
        val features = ArrayList<ByteArray>()
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 2 && wire == 2 -> features.add(reader.lengthDelimited())
                field == 3 && wire == 2 -> keys.add(String(reader.lengthDelimited(), Charsets.UTF_8))
                field == 4 && wire == 2 -> values.add(parseValue(reader.lengthDelimited()))
                field == 5 && wire == 0 -> extent = reader.varint().toInt().coerceAtLeast(1)
                else -> reader.skip(wire)
            }
        }
        for (feature in features) parseFeature(feature, keys, values, extent, out)
    }

    /** Nilai numerik tag (int64/uint64/sint64); tipe lain dianggap 0. */
    private fun parseValue(data: ByteArray): Long {
        var result = 0L
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                (field == 4 || field == 5) && wire == 0 -> result = reader.varint()
                field == 6 && wire == 0 -> result = zigzag(reader.varint())
                else -> reader.skip(wire)
            }
        }
        return result
    }

    private fun parseFeature(
        data: ByteArray,
        keys: List<String>,
        values: List<Long>,
        extent: Int,
        out: MutableList<ThunderPoint>,
    ) {
        val tags = ArrayList<Int>()
        val geometry = ArrayList<Long>()
        var geomType = 0
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 2 && wire == 2 -> {
                    val packed = MvtReader(reader.lengthDelimited())
                    while (!packed.done) tags.add(packed.varint().toInt())
                }
                field == 2 && wire == 0 -> tags.add(reader.varint().toInt())
                field == 3 && wire == 0 -> geomType = reader.varint().toInt()
                field == 4 && wire == 2 -> {
                    val packed = MvtReader(reader.lengthDelimited())
                    while (!packed.done) geometry.add(packed.varint())
                }
                field == 4 && wire == 0 -> geometry.add(reader.varint())
                else -> reader.skip(wire)
            }
        }
        // Hanya fitur titik (tipe 1) yang digambar sebagai sambaran.
        if (geomType != 1) return
        var timeSec = 0L
        var i = 0
        while (i + 1 < tags.size) {
            if (keys.getOrNull(tags[i]) == "tm") {
                timeSec = values.getOrElse(tags[i + 1]) { 0L }
            }
            i += 2
        }
        var x = 0L
        var y = 0L
        var g = 0
        while (g < geometry.size) {
            val command = geometry[g++]
            val cmd = (command and 7L).toInt()
            val count = (command ushr 3).toInt()
            when (cmd) {
                1, 2 -> repeat(count) {
                    if (g + 1 >= geometry.size) return
                    x += zigzag(geometry[g++])
                    y += zigzag(geometry[g++])
                    if (cmd == 1) {
                        out.add(
                            ThunderPoint(
                                x = x.toFloat() / extent,
                                y = y.toFloat() / extent,
                                timeSec = timeSec,
                            )
                        )
                    }
                }
                7 -> Unit
                else -> return
            }
        }
    }
}

/**
 * Cache tile vektor petir di memori (daftar kosong = tile sah tanpa sambaran,
 * HTTP 204). Terpisah dari [TileStore] karena isinya bukan bitmap.
 */
class ThunderStore {
    private val mem = object : LinkedHashMap<String, List<ThunderPoint>>(256, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<ThunderPoint>>,
        ): Boolean = size > 256
    }

    /** Naik setiap ada tile petir baru masuk; dibaca Canvas agar menggambar ulang. */
    val version = mutableIntStateOf(0)

    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun peek(url: String): List<ThunderPoint>? = synchronized(mem) { mem[url] }

    fun isKnown(url: String): Boolean = synchronized(mem) { mem.containsKey(url) }

    /** Buang tile [urls] dari cache memori agar dimuat ulang (refresh). */
    fun invalidate(urls: Collection<String>) {
        if (urls.isEmpty()) return
        synchronized(mem) { urls.forEach { mem.remove(it) } }
        version.intValue++
    }

    private fun put(url: String, points: List<ThunderPoint>) {
        synchronized(mem) { mem[url] = points }
        version.intValue++
    }

    suspend fun load(url: String) {
        if (isKnown(url) || !inFlight.add(url)) return
        try {
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url(url).header("User-Agent", "okhttp/4.12.0").build()
                WmClient.http.newCall(req).execute().use { resp ->
                    when {
                        resp.code == 204 -> put(url, emptyList())
                        resp.isSuccessful -> {
                            val bytes = resp.body?.bytes() ?: ByteArray(0)
                            put(url, if (bytes.isEmpty()) emptyList() else ThunderTiles.parse(bytes))
                        }
                        else -> Unit
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally {
            inFlight.remove(url)
        }
    }
}

/**
 * Satu area peringatan cuaca dari tile vektor Weathernews.
 * [rings] adalah cincin poligon (fraksi 0..1 di dalam tile-nya, cincin
 * pertama luar, berikutnya lubang). [colorHex]/[level] apa adanya dari
 * data tile; [headline]/[title]/[areaName]/[org] hanya terisi pada zoom
 * detail (z7, mis. peringatan BMKG), di zoom jauh kosong.
 */
data class WarningPolygon(
    val rings: List<List<Offset>>,
    val colorHex: String?,
    val level: Int?,
    val headline: String,
    val title: String,
    val areaName: String,
    val org: String,
)

/**
 * Parser tile vektor khusus layer peringatan.
 *
 * Terverifikasi dari VM 2026-12-24: tile peringatan BUKAN raster
 * melainkan vector tile (layer "warning", extent 4096, fitur POLYGON
 * tipe 3, properti color/level/display; di z7 juga TITLE/HEADLN/
 * AREA_NAME/ORG dari BMKG, mis. kuning #f9f551 level 2 "Hujan Lebat
 * disertai Petir di Jakarta"). Data ada di z2..z7, z8 ke atas HTTP 204,
 * di atas z10 HTTP 400. Kamera zoom lebih dekat memakai overzoom z7.
 */
object WarningTiles {
    fun parse(data: ByteArray): List<WarningPolygon> =
        runCatching { parseTile(data) }.getOrDefault(emptyList())

    private fun zigzag(value: Long): Long = (value ushr 1) xor -(value and 1L)

    private fun parseTile(data: ByteArray): List<WarningPolygon> {
        val out = ArrayList<WarningPolygon>()
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            if (field == 3 && wire == 2) parseLayer(reader.lengthDelimited(), out)
            else reader.skip(wire)
        }
        return out
    }

    private fun parseLayer(data: ByteArray, out: MutableList<WarningPolygon>) {
        var extent = 4096
        val keys = ArrayList<String>()
        val values = ArrayList<Any?>()
        val features = ArrayList<ByteArray>()
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 2 && wire == 2 -> features.add(reader.lengthDelimited())
                field == 3 && wire == 2 -> keys.add(String(reader.lengthDelimited(), Charsets.UTF_8))
                field == 4 && wire == 2 -> values.add(parseValue(reader.lengthDelimited()))
                field == 5 && wire == 0 -> extent = reader.varint().toInt().coerceAtLeast(1)
                else -> reader.skip(wire)
            }
        }
        for (feature in features) parseFeature(feature, keys, values, extent, out)
    }

    /** Nilai tag: string, angka (int/uint/sint/float/double), atau boolean. */
    private fun parseValue(data: ByteArray): Any? {
        var result: Any? = null
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 1 && wire == 2 -> result = String(reader.lengthDelimited(), Charsets.UTF_8)
                field == 2 && wire == 5 -> {
                    val bits = reader.fixed32()
                    result = java.lang.Float.intBitsToFloat(bits).toDouble()
                }
                field == 3 && wire == 1 -> {
                    val bits = reader.fixed64()
                    result = java.lang.Double.longBitsToDouble(bits)
                }
                (field == 4 || field == 5) && wire == 0 -> result = reader.varint()
                field == 6 && wire == 0 -> result = zigzag(reader.varint())
                field == 7 && wire == 0 -> result = reader.varint() != 0L
                else -> reader.skip(wire)
            }
        }
        return result
    }

    private fun parseFeature(
        data: ByteArray,
        keys: List<String>,
        values: List<Any?>,
        extent: Int,
        out: MutableList<WarningPolygon>,
    ) {
        val tags = ArrayList<Int>()
        val geometry = ArrayList<Long>()
        var geomType = 0
        val reader = MvtReader(data)
        while (!reader.done) {
            val tag = reader.varint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 2 && wire == 2 -> {
                    val packed = MvtReader(reader.lengthDelimited())
                    while (!packed.done) tags.add(packed.varint().toInt())
                }
                field == 2 && wire == 0 -> tags.add(reader.varint().toInt())
                field == 3 && wire == 0 -> geomType = reader.varint().toInt()
                field == 4 && wire == 2 -> {
                    val packed = MvtReader(reader.lengthDelimited())
                    while (!packed.done) geometry.add(packed.varint())
                }
                field == 4 && wire == 0 -> geometry.add(reader.varint())
                else -> reader.skip(wire)
            }
        }
        // Hanya fitur poligon (tipe 3) yang digambar sebagai area peringatan.
        if (geomType != 3) return
        val props = HashMap<String, Any?>()
        var i = 0
        while (i + 1 < tags.size) {
            val key = keys.getOrNull(tags[i])
            if (key != null) props[key] = values.getOrNull(tags[i + 1])
            i += 2
        }
        // display = 0 berarti sumber meminta area ini tidak ditampilkan.
        val display = (props["display"] as? Number)?.toInt()
        if (display == 0) return
        fun text(key: String): String =
            (props[key] as? String)?.substringBefore('|')?.trim().orEmpty()
        val rings = ArrayList<List<Offset>>()
        var ring = ArrayList<Offset>()
        var x = 0L
        var y = 0L
        var g = 0
        while (g < geometry.size) {
            val command = geometry[g++]
            val cmd = (command and 7L).toInt()
            val count = (command ushr 3).toInt()
            when (cmd) {
                1, 2 -> repeat(count) {
                    if (g + 1 >= geometry.size) return
                    x += zigzag(geometry[g++])
                    y += zigzag(geometry[g++])
                    if (cmd == 1 && ring.isNotEmpty()) {
                        rings.add(ring)
                        ring = ArrayList()
                    }
                    ring.add(Offset(x.toFloat() / extent, y.toFloat() / extent))
                }
                7 -> {
                    if (ring.isNotEmpty()) {
                        rings.add(ring)
                        ring = ArrayList()
                    }
                }
                else -> return
            }
        }
        if (ring.isNotEmpty()) rings.add(ring)
        if (rings.isEmpty()) return
        out.add(
            WarningPolygon(
                rings = rings,
                colorHex = (props["color"] as? String)?.ifBlank { null },
                level = (props["level"] as? Number)?.toInt()
                    ?: (props["WARN_LVL"] as? Number)?.toInt(),
                headline = text("HEADLN"),
                title = text("TITLE"),
                areaName = text("AREA_NAME"),
                org = text("ORG"),
            )
        )
    }
}

/**
 * Cache tile vektor peringatan di memori (daftar kosong = tile sah tanpa
 * area peringatan, HTTP 204). Terpisah dari [TileStore] karena isinya
 * bukan bitmap, sama seperti [ThunderStore].
 */
class WarningStore {
    private val mem = object : LinkedHashMap<String, List<WarningPolygon>>(128, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<WarningPolygon>>,
        ): Boolean = size > 128
    }

    /** Naik setiap ada tile peringatan baru masuk; dibaca Canvas agar menggambar ulang. */
    val version = mutableIntStateOf(0)

    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun peek(url: String): List<WarningPolygon>? = synchronized(mem) { mem[url] }

    fun isKnown(url: String): Boolean = synchronized(mem) { mem.containsKey(url) }

    /** Buang tile [urls] dari cache memori agar dimuat ulang (refresh). */
    fun invalidate(urls: Collection<String>) {
        if (urls.isEmpty()) return
        synchronized(mem) { urls.forEach { mem.remove(it) } }
        version.intValue++
    }

    private fun put(url: String, polygons: List<WarningPolygon>) {
        synchronized(mem) { mem[url] = polygons }
        version.intValue++
    }

    suspend fun load(url: String) {
        if (isKnown(url) || !inFlight.add(url)) return
        try {
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url(url).header("User-Agent", "okhttp/4.12.0").build()
                WmClient.http.newCall(req).execute().use { resp ->
                    when {
                        resp.code == 204 -> put(url, emptyList())
                        resp.isSuccessful -> {
                            val bytes = resp.body?.bytes() ?: ByteArray(0)
                            put(url, if (bytes.isEmpty()) emptyList() else WarningTiles.parse(bytes))
                        }
                        else -> Unit
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally {
            inFlight.remove(url)
        }
    }
}
