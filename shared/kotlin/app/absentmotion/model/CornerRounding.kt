package app.absentmotion.model

import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

private const val CORNER_TURN = 0.03f
private const val STEEPEST = 1e4f

class CornerRounding(shapes: List<List<Contour>>, points: PointGroups) {
    private val corners: Map<Int, Set<Int>> = points.mapValues { (c, chosen) ->
        chosen.filterTo(LinkedHashSet()) { i -> shapes.any { shape -> shape.getOrNull(c)?.let { it.turnAt(it.spans(), i) > CORNER_TURN } == true } }
    }.filterValues { it.isNotEmpty() }

    val limit: Float = min(
        shapes.maxOfOrNull { shape -> corners.maxOfOrNull { (c, chosen) -> shape.getOrNull(c)?.largestRadius(chosen) ?: 0f } ?: 0f } ?: 0f,
        shapes.maxOfOrNull { shape -> corners.keys.mapNotNull { shape.getOrNull(it) }.reach() } ?: 0f,
    )

    fun rounded(shape: List<Contour>, radius: Float): List<Contour> =
        if (radius <= 0f) shape else shape.mapIndexed { i, c -> corners[i]?.let { c.rounded(it, radius) } ?: c }

    fun indexOf(contour: Int, point: Int): Int = point + (corners[contour]?.count { it < point } ?: 0)

    fun isCorner(contour: Int, point: Int): Boolean = corners[contour]?.contains(point) == true
}

private fun Contour.before(i: Int): Int = if (i > 0) i - 1 else if (closed) knots.size - 1 else -1

private fun Contour.turnAt(spans: List<CurveSpan>, i: Int): Float {
    val into = spans.getOrNull(before(i)) ?: return 0f
    val out = spans.getOrNull(i) ?: return 0f
    return turnBetween(into.endDirection, out.startDirection)
}

private fun Contour.steepness(spans: List<CurveSpan>, i: Int): Float =
    tan(turnAt(spans, i) / 2).let { if (it < 0f || it > STEEPEST) STEEPEST else it }

private fun Contour.largestRadius(corners: Set<Int>): Float {
    val spans = spans()
    val steep = FloatArray(knots.size) { if (it in corners) steepness(spans, it) else 0f }
    fun room(span: Int): Float = spans[span].length / (steep[span] + steep[(span + 1) % knots.size])
    return corners.filter { turnAt(spans, it) > CORNER_TURN }.maxOfOrNull { min(room(before(it)), room(it)) } ?: 0f
}

private fun Contour.rounded(corners: Set<Int>, radius: Float): Contour {
    val spans = spans()
    val cut = FloatArray(knots.size) { if (it in corners) steepness(spans, it) * radius else 0f }
    val fits = FloatArray(spans.size) { i -> (cut[i] + cut[(i + 1) % knots.size]).let { both -> if (both <= spans[i].length) 1f else spans[i].length / both } }
    for (i in corners) cut[i] *= min(fits[before(i)], fits[i])
    val parts = spans.mapIndexed { i, s ->
        val start = if (i in corners) s.timeAt(cut[i]) else 0f
        val end = if ((i + 1) % knots.size in corners) s.timeAt(s.length - cut[(i + 1) % knots.size]) else 1f
        s.part(start, end.coerceAtLeast(start))
    }
    return copy(knots = knots.flatMapIndexed { i, k ->
        if (i !in corners) return@flatMapIndexed listOf(k.copy(
            inHandle = parts.getOrNull(before(i))?.inHandle ?: k.inHandle.takeIf { before(i) < 0 },
            outHandle = parts.getOrNull(i)?.outHandle ?: k.outHandle.takeIf { i >= parts.size },
        ))
        val into = parts[before(i)]
        val out = parts[i]
        val ahead = into.endDirection ?: spans[before(i)].endDirection
        val away = out.startDirection ?: spans[i].startDirection
        val reach = arcHandle(into.to.distanceTo(out.from), turnBetween(ahead, away))
        listOf(
            Knot(into.to, into.inHandle, ahead?.let { into.to + it * reach }),
            Knot(out.from, away?.let { out.from - it * reach }, out.outHandle),
        )
    })
}

private fun arcHandle(chord: Float, turn: Float): Float =
    if (turn < 1e-3f) chord / 3 else 4f / 3 * tan(turn / 4) * chord / (2 * sin(turn / 2))
