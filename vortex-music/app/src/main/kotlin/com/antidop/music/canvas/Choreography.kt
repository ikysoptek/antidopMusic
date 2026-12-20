package com.antidop.music.canvas

import android.util.JsonReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Data gerak Remotion hasil motion/compile.cjs.
 *
 * Tiap tick (1/30 detik) berisi path vektor tipografi, posisi wajah, kartu,
 * tower, uang, koper, dan peta. Kotlin hanya membaca data ini, tidak mengubahnya,
 * sehingga gerak tetap 1:1 dengan video asli.
 */
class Choreography private constructor(private val poses: List<Pose>) {

    data class PathShape(val ink: String, val amount: Float, val loops: List<FloatArray>)

    data class Pose(
        val paths: List<PathShape> = emptyList(),
        val face: FloatArray? = null,
        val card: FloatArray? = null,
        val titles: Array<FloatArray>? = null,
        val tower: Tower? = null,
        val cash: Cash? = null,
        val bag: FloatArray? = null,
        val map: FloatArray? = null
    )

    data class Tower(
        val x: Float,
        val y: Float,
        val width: Float,
        val facade: Float,
        val shafts: Float,
        val drift: Float
    )

    data class Cash(
        val grip: FloatArray? = null,
        val type: FloatArray,
        val alpha: FloatArray,
        val bend: Float = 0f,
        val bankTurn: Float = 0f,
        val zoom: Float = 1f,
        val flight: FloatArray? = null
    )

    val size: Int get() = poses.size

    fun pose(tick: Float): Pose {
        val index = tick.toInt().coerceIn(0, poses.lastIndex)
        return poses[index]
    }

    companion object {
        fun load(input: InputStream): Choreography {
            val poses = ArrayList<Pose>(864)
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) poses += readPose(reader)
                reader.endArray()
            }
            return Choreography(poses)
        }

        private fun readPose(reader: JsonReader): Pose {
            var paths = emptyList<PathShape>()
            var face: FloatArray? = null
            var card: FloatArray? = null
            var titles: Array<FloatArray>? = null
            var tower: Tower? = null
            var cash: Cash? = null
            var bag: FloatArray? = null
            var map: FloatArray? = null

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "paths" -> paths = readPaths(reader)
                    "face" -> face = readFloatArray(reader)
                    "card" -> card = readFloatArray(reader)
                    "titles" -> titles = readTitles(reader)
                    "tower" -> tower = readTower(reader)
                    "cash" -> cash = readCash(reader)
                    "bag" -> bag = readFloatArray(reader)
                    "map" -> map = readFloatArray(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            return Pose(paths, face, card, titles, tower, cash, bag, map)
        }

        private fun readPaths(reader: JsonReader): List<PathShape> {
            val result = ArrayList<PathShape>()
            reader.beginArray()
            while (reader.hasNext()) {
                reader.beginArray()
                val ink = reader.nextString()
                val amount = reader.nextDouble().toFloat()
                val loops = ArrayList<FloatArray>()
                reader.beginArray()
                while (reader.hasNext()) {
                    val loop = ArrayList<Float>()
                    reader.beginArray()
                    while (reader.hasNext()) {
                        reader.beginArray()
                        loop += reader.nextDouble().toFloat()
                        loop += reader.nextDouble().toFloat()
                        reader.endArray()
                    }
                    reader.endArray()
                    loops += loop.toFloatArray()
                }
                reader.endArray()
                reader.endArray()
                result += PathShape(ink, amount, loops)
            }
            reader.endArray()
            return result
        }

        private fun readFloatArray(reader: JsonReader): FloatArray {
            val values = ArrayList<Float>()
            reader.beginArray()
            while (reader.hasNext()) {
                if (reader.peek() == android.util.JsonToken.NUMBER) {
                    values += reader.nextDouble().toFloat()
                } else {
                    reader.skipValue()
                }
            }
            reader.endArray()
            return values.toFloatArray()
        }

        private fun readTitles(reader: JsonReader): Array<FloatArray> {
            val rows = ArrayList<FloatArray>()
            reader.beginArray()
            while (reader.hasNext()) rows += readFloatArray(reader)
            reader.endArray()
            return rows.toTypedArray()
        }

        private fun readTower(reader: JsonReader): Tower {
            var x = 0f; var y = 0f; var width = 0f
            var facade = 0f; var shafts = 0f; var drift = 0f
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "x" -> x = reader.nextDouble().toFloat()
                    "y" -> y = reader.nextDouble().toFloat()
                    "width" -> width = reader.nextDouble().toFloat()
                    "facade" -> facade = reader.nextDouble().toFloat()
                    "shafts" -> shafts = reader.nextDouble().toFloat()
                    "drift" -> drift = reader.nextDouble().toFloat()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            return Tower(x, y, width, facade, shafts, drift)
        }

        private fun readCash(reader: JsonReader): Cash {
            var grip: FloatArray? = null
            var type = FloatArray(0)
            var alpha = FloatArray(0)
            var bend = 0f
            var bankTurn = 0f
            var zoom = 1f
            var flight: FloatArray? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "grip" -> grip = readFloatArray(reader)
                    "type" -> type = readFloatArray(reader)
                    "alpha" -> alpha = readFloatArray(reader)
                    "bend" -> bend = reader.nextDouble().toFloat()
                    "bankTurn" -> bankTurn = reader.nextDouble().toFloat()
                    "zoom" -> zoom = reader.nextDouble().toFloat()
                    "flight" -> flight = readFloatArray(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            return Cash(grip, type, alpha, bend, bankTurn, zoom, flight)
        }
    }
}
