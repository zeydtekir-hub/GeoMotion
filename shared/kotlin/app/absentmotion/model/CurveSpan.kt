package app.absentmotion.model

import kotlin.math.abs
import kotlin.math.acos

private const val LENGTH_STEPS = 48
private const val TINY = 1e-4f

internal fun Pt.unit(): Pt? = length.let { if (it < TINY) null else this * (1f / it) }

internal fun turnBetween(a: Pt?, b: Pt?): Float = if (a == null || b == null) 0f else acos((a.x * b.x + a.y * b.y).coerceIn(-1f, 1f))

internal fun Pt.distanceToLine(a: Pt, b: Pt): Float {
    val d = b - a
    val square = d.x * d.x + d.y * d.y
    if (square < TINY * TINY) return distanceTo(a)
    val along = (((x - a.x) * d.x + (y - a.y) * d.y) / square).coerceIn(0f, 1f)
    return distanceTo(a + d * along)
}

internal class CurveSpan(val from: Pt, out: Pt?, into: Pt?, val to: Pt) {
    val curved = out != null || into != null
    val c1 = out ?: from
    val c2 = into ?: to
    val outHandle: Pt? get() = c1.takeIf { curved && it != from }
    val inHandle: Pt? get() = c2.takeIf { curved && it != to }

    fun at(t: Float): Pt {
        if (!curved) return from + (to - from) * t
        val u = 1 - t
        return from * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + to * (t * t * t)
    }

    val startDirection: Pt? get() = (c1 - from).unit() ?: (c2 - from).unit() ?: (to - from).unit()
    val endDirection: Pt? get() = (to - c2).unit() ?: (to - c1).unit() ?: (to - from).unit()

    private val lengths: FloatArray by lazy {
        val out = FloatArray(LENGTH_STEPS + 1)
        var last = from
        for (i in 1..LENGTH_STEPS) {
            val next = at(i / LENGTH_STEPS.toFloat())
            out[i] = out[i - 1] + last.distanceTo(next)
            last = next
        }
        out
    }

    val length: Float get() = if (curved) lengths.last() else from.distanceTo(to)

    fun timeAt(distance: Float): Float {
        val whole = length
        if (whole < TINY) return 0f
        if (!curved) return (distance / whole).coerceIn(0f, 1f)
        if (distance <= 0f) return 0f
        if (distance >= whole) return 1f
        val i = (1..LENGTH_STEPS).first { lengths[it] >= distance }
        val step = lengths[i] - lengths[i - 1]
        return (i - 1 + if (abs(step) < TINY) 0f else (distance - lengths[i - 1]) / step) / LENGTH_STEPS
    }

    fun part(start: Float, end: Float): CurveSpan {
        if (start <= 0f && end >= 1f) return this
        if (!curved) return CurveSpan(at(start), null, null, at(end))
        val left = split(end).first
        return if (start <= 0f) left else left.split(if (end < TINY) 0f else start / end).second
    }

    private fun split(t: Float): Pair<CurveSpan, CurveSpan> {
        fun mix(p: Pt, q: Pt) = p + (q - p) * t
        val ab = mix(from, c1); val bc = mix(c1, c2); val cd = mix(c2, to)
        val abc = mix(ab, bc); val bcd = mix(bc, cd)
        val middle = mix(abc, bcd)
        return CurveSpan(from, ab, abc, middle) to CurveSpan(middle, bcd, cd, to)
    }
}

internal fun Contour.spans(): List<CurveSpan> = List(if (closed) knots.size else maxOf(knots.size - 1, 0)) { i ->
    val a = knots[i]
    val b = knots[(i + 1) % knots.size]
    CurveSpan(a.p, a.outHandle, b.inHandle, b.p)
}

internal fun List<Contour>.extent(): Pair<Pt, Pt>? {
    val points = flatMap { c -> c.knots.map { it.p } + c.spans().filter { it.curved }.flatMap { s -> (1..15).map { s.at(it / 16f) } } }
    if (points.isEmpty()) return null
    return Pt(points.minOf { it.x }, points.minOf { it.y }) to Pt(points.maxOf { it.x }, points.maxOf { it.y })
}

internal fun List<Contour>.reach(): Float = extent()?.let { (low, high) -> maxOf(high.x - low.x, high.y - low.y) } ?: 0f
