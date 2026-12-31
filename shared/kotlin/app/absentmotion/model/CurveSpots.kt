package app.absentmotion.model

import kotlin.math.ceil
import kotlin.math.sqrt

internal const val CURVE_TOLERANCE = 0.1f
private const val MOST_STEPS = 64

internal class CurveSpot(val edge: Int, val u: Float, val p: Pt)

internal fun Contour.isCurved(edge: Int) = knots[edge].outHandle != null || knots[(edge + 1) % knots.size].inHandle != null

internal fun Contour.spots(tolerance: Float): List<CurveSpot> {
    val out = ArrayList<CurveSpot>(knots.size)
    for (i in knots.indices) {
        val a = knots[i]
        val b = knots[(i + 1) % knots.size]
        out += CurveSpot(i, 0f, a.p)
        if (!isCurved(i)) continue
        val c1 = a.outHandle ?: a.p
        val c2 = b.inHandle ?: b.p
        val bend = maxOf((a.p - c1 * 2f + c2).length, (c1 - c2 * 2f + b.p).length)
        val steps = ceil(sqrt(0.75f * bend / tolerance)).coerceIn(2f, MOST_STEPS.toFloat()).toInt()
        for (k in 1 until steps) {
            val t = k / steps.toFloat()
            val u = 1 - t
            out += CurveSpot(i, t, a.p * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + b.p * (t * t * t))
        }
    }
    return out
}

internal fun Contour.withCuts(cuts: List<List<Float>>, curved: List<Boolean>): Contour {
    val out = ArrayList<Knot>(knots.size + cuts.sumOf { it.size })
    var arriving: Pt? = knots[0].inHandle
    for (i in knots.indices) {
        val a = knots[i]
        val b = knots[(i + 1) % knots.size]
        var c1 = a.outHandle ?: a.p
        var c2 = b.inHandle ?: b.p
        var last = Knot(a.p, arriving, a.outHandle)
        arriving = b.inHandle
        var done = 0f
        for (cut in cuts[i]) {
            if (!curved[i]) {
                out += last
                last = Knot(a.p + (b.p - a.p) * cut)
                continue
            }
            val t = if (done < 1f) ((cut - done) / (1 - done)).coerceIn(0f, 1f) else 0f
            val first = last.p + (c1 - last.p) * t
            val middle = c1 + (c2 - c1) * t
            val third = c2 + (b.p - c2) * t
            val before = first + (middle - first) * t
            val after = middle + (third - middle) * t
            out += last.copy(outHandle = first)
            last = Knot(before + (after - before) * t, before, after)
            c1 = after
            c2 = third
            done = cut
            arriving = third
        }
        out += last
    }
    if (arriving != out[0].inHandle) out[0] = out[0].copy(inHandle = arriving)
    return copy(knots = out)
}
