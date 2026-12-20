package com.antidop.music.canvas

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Easing dan interpolasi yang sama persis dengan scripts/scene.py (Python).
 * Jangan mengubah rumus ini jika ingin hasil gerak 1:1 dengan video asli.
 */
object Easing {
    fun sat(x: Float): Float = x.coerceIn(0f, 1f)

    fun ease(x: Float): Float {
        val t = sat(x)
        return t * t * (3f - 2f * t)
    }

    /**
     * Shape-preserving Hermite interpolation.
     * [points] berisi array [tick, nilai], mis. floatArrayOf(0f, 10f).
     */
    fun key(t: Float, vararg points: FloatArray): Float {
        if (points.isEmpty()) return 0f
        if (t <= points.first()[0]) return points.first()[1]
        if (t >= points.last()[0]) return points.last()[1]

        fun tangent(i: Int): Float {
            if (i == 0 || i == points.size - 1) return 0f
            val a = points[i - 1][0]; val x = points[i - 1][1]
            val b = points[i][0];     val y = points[i][1]
            val c = points[i + 1][0]; val z = points[i + 1][1]
            val u = (y - x) / (b - a)
            val v = (z - y) / (c - b)
            if (u * v <= 0f) return 0f
            val w = 2f * (c - b) + b - a
            val q = 2f * (b - a) + c - b
            return (w + q) / (w / u + q / v)
        }

        for (i in 0 until points.size - 1) {
            val a = points[i][0]
            val x = points[i][1]
            val b = points[i + 1][0]
            val y = points[i + 1][1]
            if (t <= b) {
                val f = (t - a) / (b - a)
                return x + (y - x) * ease(f) +
                    (b - a) * f * (1f - f) * ((1f - f) * tangent(i) - f * tangent(i + 1))
            }
        }
        return points.last()[1]
    }

    /** Python sample(values, t): keyframe dengan indeks 0..n-1. */
    fun sample(values: FloatArray, t: Float): Float {
        val points = values.mapIndexed { i, v -> floatArrayOf(i.toFloat(), v) }.toTypedArray()
        return key(t, *points)
    }

    /** Python motion(t, *pts): setiap baris [tick, v1, v2, ...]. */
    fun motion(t: Float, vararg rows: FloatArray): FloatArray {
        if (rows.isEmpty()) return FloatArray(0)
        val columns = rows.first().size - 1
        return FloatArray(columns) { col ->
            key(t, *rows.map { floatArrayOf(it[0], it[col + 1]) }.toTypedArray())
        }
    }

    /** Python brake(x). */
    fun brake(x: Float): Float =
        1f - exp(-5.7f * x) * (cos(6.4f * x) + 0.44f * sin(6.4f * x))
}

/** Derajat -> radian. kotlin.math tidak menyediakan fungsi radians(). */
fun radians(degrees: Float): Float = (degrees / 180f) * Math.PI.toFloat()
