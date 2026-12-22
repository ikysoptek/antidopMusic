package com.antidop.music.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/**
 * Memuat aset dari src/main/assets:
 *  - layers/ (PNG)
 *  - choreography.json.gz
 *  - layers/currency-type.json
 */
class AntidopAssets(private val context: Context) {

    private val layers = ConcurrentHashMap<String, Bitmap>()

    @Volatile
    private var cachedChoreography: Choreography? = null

    @Volatile
    private var cachedCurrencyLetters: Map<String, List<List<FloatArray>>>? = null

    fun layer(name: String): Bitmap = layers.getOrPut(name) {
        context.assets.open("layers/$name.png").use { input ->
            val decoded = BitmapFactory.decodeStream(input)
                ?: error("Layer tidak ditemukan: layers/$name.png")
            if (isOpaqueGrayscale(decoded)) toAlphaMask(decoded) else decoded
        }
    }

    /**
     * PNG glyph (mode L) didekode sebagai ARGB dengan R=G=B dan alpha 255.
     * PorterDuffColorFilter(SRC_IN) hanya memakai alpha, jadi mask harus dipindah
     * ke channel alpha agar bentuk huruf tetap utuh.
     */
    private fun isOpaqueGrayscale(bitmap: Bitmap): Boolean {
        val step = maxOf(1, minOf(bitmap.width, bitmap.height) / 48)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val p = bitmap.getPixel(x, y)
                if (android.graphics.Color.alpha(p) < 255) return false
                val r = android.graphics.Color.red(p)
                if (r != android.graphics.Color.green(p) || r != android.graphics.Color.blue(p)) return false
                x += step
            }
            y += step
        }
        return true
    }

    private fun toAlphaMask(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val v = android.graphics.Color.red(pixels[i])
            pixels[i] = (v shl 24) or 0x00FFFFFF
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    fun hasLayer(name: String): Boolean = try {
        context.assets.open("layers/$name.png").close()
        true
    } catch (_: Exception) {
        false
    }

    val choreography: Choreography
        get() = cachedChoreography ?: synchronized(this) {
            cachedChoreography ?: Choreography.load(
                runCatching { GZIPInputStream(context.assets.open("choreography.json.gz")) }
                    .getOrElse { context.assets.open("choreography.json") }
            ).also { cachedChoreography = it }
        }

    /** Peta huruf DOLLAR/YEN dari layers/currency-type.json. */
    val currencyLetters: Map<String, List<List<FloatArray>>>
        get() = cachedCurrencyLetters ?: synchronized(this) {
            cachedCurrencyLetters ?: run {
                val text = context.assets.open("layers/currency-type.json")
                    .bufferedReader().use { it.readText() }
                val json = JSONObject(text)
                val map = LinkedHashMap<String, List<List<FloatArray>>>()
                for (key in json.keys()) {
                    val loops = json.getJSONArray(key)
                    val parsed = ArrayList<List<FloatArray>>()
                    for (i in 0 until loops.length()) {
                        val loop = loops.getJSONArray(i)
                        val points = ArrayList<FloatArray>()
                        for (j in 0 until loop.length()) {
                            val pair = loop.getJSONArray(j)
                            points += floatArrayOf(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
                        }
                        parsed += points
                    }
                    map[key] = parsed
                }
                map
            }.also { cachedCurrencyLetters = it }
        }

    /** Buka stream aset. */
    fun open(name: String): InputStream = context.assets.open(name)

    companion object {
        fun samplePhotoUri(): android.net.Uri =
            android.net.Uri.parse("file:///android_asset/sample_portrait.jpg")

        fun sampleMusicUri(): android.net.Uri =
            android.net.Uri.parse("file:///android_asset/Kasih-Aba-Aba.m4a")

        fun sampleClipUri(): android.net.Uri =
            android.net.Uri.parse("file:///android_asset/04-tenxi.mp4")
    }
}
