package app.absentmotion.model

import kotlin.math.abs

private const val PIECES = 24
private const val ROUNDS = 4

internal class CurveFit(val span: CurveSpan, val error: Float, val worst: Int)

internal class Trace(val points: List<Pt>, val owners: IntArray) {
    val lengths = FloatArray(points.size).also { for (i in 1 until points.size) it[i] = it[i - 1] + points[i - 1].distanceTo(points[i]) }
    val length: Float get() = lengths.last()

    fun lineFit(): CurveFit = measured(CurveSpan(points.first(), null, null, points.last()))

    fun curveFit(start: Pt?, end: Pt?): CurveFit {
        if (start == null || end == null || length < 1e-3f) return lineFit()
        val times = FloatArray(points.size) { lengths[it] / length }
        var best = measured(curve(start, end, length / 3, length / 3))
        repeat(ROUNDS) {
            val (a, b) = handles(times, start, end) ?: return best
            val next = measured(curve(start, end, a, b))
            if (next.error < best.error) best = next
            for (i in 1 until points.lastIndex) times[i] = nearer(next.span, points[i], times[i])
        }
        return best
    }

    private fun curve(start: Pt, end: Pt, a: Float, b: Float) = CurveSpan(points.first(), points.first() + start * a, points.last() - end * b, points.last())

    private fun handles(times: FloatArray, start: Pt, end: Pt): Pair<Float, Float>? {
        val p = points.first()
        val q = points.last()
        var aa = 0.0; var ab = 0.0; var bb = 0.0; var ra = 0.0; var rb = 0.0
        for (i in points.indices) {
            val t = times[i].toDouble()
            val u = 1 - t
            val b1 = 3 * u * u * t
            val b2 = 3 * u * t * t
            val keep = u * u * u + b1
            val far = t * t * t + b2
            val dx = points[i].x - (p.x * keep + q.x * far)
            val dy = points[i].y - (p.y * keep + q.y * far)
            aa += b1 * b1
            ab -= b1 * b2 * (start.x * end.x + start.y * end.y)
            bb += b2 * b2
            ra += b1 * (dx * start.x + dy * start.y)
            rb -= b2 * (dx * end.x + dy * end.y)
        }
        val det = aa * bb - ab * ab
        if (abs(det) < 1e-12) return null
        val a = ((ra * bb - rb * ab) / det).toFloat()
        val b = ((aa * rb - ab * ra) / det).toFloat()
        return if (a > 0f && b > 0f && a <= length && b <= length) a to b else null
    }

    private fun nearer(span: CurveSpan, p: Pt, t: Float): Float {
        val u = 1 - t
        val d = span.at(t) - p
        val first = ((span.c1 - span.from) * (u * u) + (span.c2 - span.c1) * (2 * u * t) + (span.to - span.c2) * (t * t)) * 3f
        val second = ((span.c2 - span.c1 * 2f + span.from) * u + (span.to - span.c2 * 2f + span.c1) * t) * 6f
        val below = first.x * first.x + first.y * first.y + d.x * second.x + d.y * second.y
        return if (abs(below) < 1e-9f) t else (t - (d.x * first.x + d.y * first.y) / below).coerceIn(0f, 1f)
    }

    private fun measured(span: CurveSpan): CurveFit {
        val pieces = if (span.curved) List(PIECES + 1) { span.at(it / PIECES.toFloat()) } else listOf(span.from, span.to)
        var error = 0f
        var worst = points.size / 2
        for (i in 1 until points.lastIndex) {
            var near = Float.MAX_VALUE
            for (k in 1 until pieces.size) near = minOf(near, points[i].distanceToLine(pieces[k - 1], pieces[k]))
            if (near > error) { error = near; worst = i }
        }
        for (k in 1 until pieces.lastIndex) {
            var near = Float.MAX_VALUE
            for (i in 1 until points.size) near = minOf(near, pieces[k].distanceToLine(points[i - 1], points[i]))
            if (near > error) { error = near; worst = lengths.indexOfFirst { it >= length * k / PIECES }.coerceAtLeast(0) }
        }
        return CurveFit(span, error, owners[worst])
    }
}
