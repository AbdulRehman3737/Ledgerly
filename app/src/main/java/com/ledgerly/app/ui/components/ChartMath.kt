package com.ledgerly.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path

/**
 * Monotone cubic interpolation (Fritsch–Carlson). Curves pass through every point and never
 * overshoot, so a cumulative spending line never appears to dip.
 */
object ChartMath {

    /** Tangents per point for a monotone curve through [ys] at evenly spaced x positions. */
    fun monotoneTangents(xs: FloatArray, ys: FloatArray): FloatArray {
        val n = xs.size
        val m = FloatArray(n)
        if (n < 2) return m
        val d = FloatArray(n - 1) { i -> (ys[i + 1] - ys[i]) / (xs[i + 1] - xs[i]).coerceAtLeast(1e-6f) }
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) {
            m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) / 2f
        }
        for (i in 0 until n - 1) {
            if (d[i] == 0f) {
                m[i] = 0f
                m[i + 1] = 0f
            } else {
                val a = m[i] / d[i]
                val b = m[i + 1] / d[i]
                val s = a * a + b * b
                if (s > 9f) {
                    val t = 3f / kotlin.math.sqrt(s)
                    m[i] = t * a * d[i]
                    m[i + 1] = t * b * d[i]
                }
            }
        }
        return m
    }

    /** Builds a smooth path through [points] (already in pixel space, x ascending). */
    fun smoothPath(points: List<Offset>, into: Path = Path()): Path {
        into.reset()
        if (points.isEmpty()) return into
        into.moveTo(points[0].x, points[0].y)
        if (points.size == 1) return into
        val xs = FloatArray(points.size) { points[it].x }
        val ys = FloatArray(points.size) { points[it].y }
        val m = monotoneTangents(xs, ys)
        for (i in 0 until points.size - 1) {
            val h = xs[i + 1] - xs[i]
            into.cubicTo(
                xs[i] + h / 3f, ys[i] + m[i] * h / 3f,
                xs[i + 1] - h / 3f, ys[i + 1] - m[i + 1] * h / 3f,
                xs[i + 1], ys[i + 1],
            )
        }
        return into
    }
}
