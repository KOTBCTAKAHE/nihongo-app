package com.nihongo.app.domain.writing

import kotlin.math.hypot
import kotlin.math.max

data class Pt(val x: Float, val y: Float) {
    fun dist(o: Pt): Float = hypot(x - o.x, y - o.y)
}

/** Минимальный парсер SVG path (M L H V C S Q T Z, абсолютные и относительные) → ломаная. */
object SvgPath {

    private val token = Regex("""[MmLlHhVvCcSsQqTtZz]|-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")

    fun parse(d: String, samplesPerCurve: Int = 10): List<Pt> {
        val tokens = token.findAll(d).map { it.value }.toList()
        val out = mutableListOf<Pt>()
        var i = 0
        var cmd = 'M'
        var cx = 0f
        var cy = 0f
        var startX = 0f
        var startY = 0f
        var lastCtrlX = 0f
        var lastCtrlY = 0f
        var lastWasCubic = false
        var lastWasQuad = false

        fun num(): Float = tokens[i++].toFloat()
        fun hasNum(): Boolean = i < tokens.size && !tokens[i][0].isLetter()

        fun cubic(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) {
            for (k in 1..samplesPerCurve) {
                val t = k.toFloat() / samplesPerCurve
                val mt = 1 - t
                val px = mt * mt * mt * cx + 3 * mt * mt * t * x1 + 3 * mt * t * t * x2 + t * t * t * x
                val py = mt * mt * mt * cy + 3 * mt * mt * t * y1 + 3 * mt * t * t * y2 + t * t * t * y
                out += Pt(px, py)
            }
            lastCtrlX = x2; lastCtrlY = y2
            cx = x; cy = y
        }

        fun quad(x1: Float, y1: Float, x: Float, y: Float) {
            for (k in 1..samplesPerCurve) {
                val t = k.toFloat() / samplesPerCurve
                val mt = 1 - t
                out += Pt(mt * mt * cx + 2 * mt * t * x1 + t * t * x, mt * mt * cy + 2 * mt * t * y1 + t * t * y)
            }
            lastCtrlX = x1; lastCtrlY = y1
            cx = x; cy = y
        }

        while (i < tokens.size) {
            if (tokens[i][0].isLetter()) cmd = tokens[i++][0]
            val rel = cmd.isLowerCase()
            val ox = if (rel) cx else 0f
            val oy = if (rel) cy else 0f
            var cubicNow = false
            var quadNow = false
            when (cmd.uppercaseChar()) {
                'M' -> {
                    cx = ox + num(); cy = oy + num()
                    startX = cx; startY = cy
                    out += Pt(cx, cy)
                    cmd = if (rel) 'l' else 'L' // последующие пары — линии
                }
                'L' -> { cx = ox + num(); cy = oy + num(); out += Pt(cx, cy) }
                'H' -> { cx = ox + num(); out += Pt(cx, cy) }
                'V' -> { cy = oy + num(); out += Pt(cx, cy) }
                'C' -> {
                    val x1 = ox + num(); val y1 = oy + num()
                    val x2 = ox + num(); val y2 = oy + num()
                    val x = ox + num(); val y = oy + num()
                    cubic(x1, y1, x2, y2, x, y); cubicNow = true
                }
                'S' -> {
                    val x1 = if (lastWasCubic) 2 * cx - lastCtrlX else cx
                    val y1 = if (lastWasCubic) 2 * cy - lastCtrlY else cy
                    val x2 = ox + num(); val y2 = oy + num()
                    val x = ox + num(); val y = oy + num()
                    cubic(x1, y1, x2, y2, x, y); cubicNow = true
                }
                'Q' -> {
                    val x1 = ox + num(); val y1 = oy + num()
                    val x = ox + num(); val y = oy + num()
                    quad(x1, y1, x, y); quadNow = true
                }
                'T' -> {
                    val x1 = if (lastWasQuad) 2 * cx - lastCtrlX else cx
                    val y1 = if (lastWasQuad) 2 * cy - lastCtrlY else cy
                    val x = ox + num(); val y = oy + num()
                    quad(x1, y1, x, y); quadNow = true
                }
                'Z' -> { cx = startX; cy = startY; out += Pt(cx, cy) }
                else -> i++
            }
            lastWasCubic = cubicNow
            lastWasQuad = quadNow
            if (cmd.uppercaseChar() == 'Z' && hasNum()) cmd = 'L'
        }
        return out
    }
}

object StrokeMatcher {

    const val BOX = 109f

    fun length(points: List<Pt>): Float = points.zipWithNext().sumOf { (a, b) -> a.dist(b).toDouble() }.toFloat()

    /** Равномерная передискретизация ломаной на [n] точек. */
    fun resample(points: List<Pt>, n: Int = 16): List<Pt> {
        if (points.isEmpty()) return emptyList()
        if (points.size == 1) return List(n) { points[0] }
        val total = length(points)
        if (total == 0f) return List(n) { points[0] }
        val step = total / (n - 1)
        val out = mutableListOf(points[0])
        var acc = 0f
        var prev = points[0]
        var idx = 1
        while (idx < points.size && out.size < n) {
            val cur = points[idx]
            val d = prev.dist(cur)
            if (acc + d >= step && d > 0f) {
                val t = (step - acc) / d
                val p = Pt(prev.x + t * (cur.x - prev.x), prev.y + t * (cur.y - prev.y))
                out += p
                prev = p
                acc = 0f
            } else {
                acc += d
                prev = cur
                idx++
            }
        }
        while (out.size < n) out += points.last()
        return out
    }

    /**
     * Совпадает ли нарисованная черта с эталоном. Координаты — в системе 109×109.
     * Проверяем среднее расстояние после передискретизации и направление (начало ближе к началу эталона).
     */
    fun matches(user: List<Pt>, expected: List<Pt>, tolerance: Float = 15f): Boolean {
        if (user.size < 2 || expected.isEmpty()) return false
        val expLen = length(expected)
        val userLen = length(user)
        val a = resample(user)
        val b = resample(expected)
        val mean = a.indices.sumOf { a[it].dist(b[it]).toDouble() }.toFloat() / a.size
        val tol = max(tolerance, expLen * 0.25f)
        if (mean > tol) return false
        if (expLen > 12f) {
            if (a.first().dist(b.first()) > a.first().dist(b.last())) return false
            if (userLen < expLen * 0.35f) return false
        }
        return true
    }
}
