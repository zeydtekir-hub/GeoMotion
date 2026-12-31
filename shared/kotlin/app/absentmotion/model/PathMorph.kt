package app.absentmotion.model

import kotlin.math.ln

private const val MAX_POINTS = 600
private const val MIN_POINTS = 24
private const val MAX_RINGS = 40
private const val SIZE_WEIGHT = 0.15

class MorphRing(val from: FloatArray, val to: FloatArray, val hole: Boolean)

private class Placed(val ring: RingShape, val depth: Int)

private class RingPair(val from: Placed?, val to: Placed?) {
    val depth = maxOf(from?.depth ?: 0, to?.depth ?: 0)
    val length = maxOf(from?.ring?.length ?: 0.0, to?.ring?.length ?: 0.0)
}

private fun placed(rings: List<FloatArray>): List<Placed> {
    val shapes = rings.filter { it.size >= 6 && it.all { v -> v.isFinite() } }.map(::RingShape).filter { it.count >= 3 && it.size > 0 }
        .sortedByDescending { it.size }.take(MAX_RINGS)
    return shapes.mapIndexed { i, ring -> Placed(ring, shapes.subList(0, i).count { it.contains(ring.x(0), ring.y(0)) }) }
}

private fun RingShape.moved(x: Float, y: Float, from: RingShape): Pt {
    val scale = (size / from.size).toFloat()
    return Pt(centreX + (x - from.centreX) * scale, centreY + (y - from.centreY) * scale)
}

private fun pairs(from: List<Placed>, to: List<Placed>): List<RingPair> {
    val mainFrom = from[0].ring
    val mainTo = to[0].ring
    class Choice(val a: Placed, val b: Placed, val cost: Double)
    val choices = from.drop(1).flatMap { a ->
        val at = mainTo.moved(a.ring.centreX, a.ring.centreY, mainFrom)
        to.drop(1).filter { it.depth % 2 == a.depth % 2 }.map { b ->
            val gap = at.distanceTo(Pt(b.ring.centreX, b.ring.centreY)) / mainTo.size
            val ratio = ln((a.ring.size / mainFrom.size) / (b.ring.size / mainTo.size))
            Choice(a, b, gap * gap + SIZE_WEIGHT * ratio * ratio)
        }
    }.sortedBy { it.cost }
    val used = HashSet<Placed>()
    val out = arrayListOf(RingPair(from[0], to[0]))
    for (c in choices) if (c.a !in used && c.b !in used) {
        used += c.a
        used += c.b
        out += RingPair(c.a, c.b)
    }
    from.drop(1).filter { it !in used }.mapTo(out) { RingPair(it, null) }
    to.drop(1).filter { it !in used }.mapTo(out) { RingPair(null, it) }
    return listOf(out[0]) + out.drop(1).sortedBy { it.depth }
}

fun morphRings(from: List<FloatArray>, to: List<FloatArray>, maxPoints: Int = MAX_POINTS): List<MorphRing> {
    val left = placed(from).ifEmpty { return emptyList() }
    val right = placed(to).ifEmpty { return emptyList() }
    val pairs = pairs(left, right)
    fun point(at: Pt, size: Int) = FloatArray(size) { if (it % 2 == 0) at.x else at.y }
    return pairs.map { pair ->
        val limit = if (pair === pairs[0]) maxPoints else (maxPoints * pair.length / pairs[0].length).toInt().coerceIn(MIN_POINTS, maxOf(maxPoints / 2, MIN_POINTS))
        val a = pair.from?.ring
        val b = pair.to?.ring
        val hole = pair.depth % 2 == 1
        when {
            a != null && b != null -> matchRings(a, b, limit).let { MorphRing(it.first, it.second, hole) }
            a != null -> a.simplified(limit).points.let { MorphRing(it, point(right[0].ring.moved(a.centreX, a.centreY, left[0].ring), it.size), hole) }
            else -> b!!.simplified(limit).points.let { MorphRing(point(left[0].ring.moved(b.centreX, b.centreY, right[0].ring), it.size), it, hole) }
        }
    }
}

fun List<Contour>.rings(): List<FloatArray>? = takeIf { it.isNotEmpty() && it.all(Contour::closed) }?.map { it.flattened() }

private const val CURVE_STEPS = 12

private fun Contour.flattened(): FloatArray {
    val out = ArrayList<Float>(knots.size * 2)
    fun add(p: Pt) { out += p.x; out += p.y }
    for (i in knots.indices) {
        val a = knots[i]
        val b = knots[(i + 1) % knots.size]
        add(a.p)
        if (a.outHandle == null && b.inHandle == null) continue
        val c1 = a.outHandle ?: a.p
        val c2 = b.inHandle ?: b.p
        for (k in 1 until CURVE_STEPS) {
            val t = k / CURVE_STEPS.toFloat()
            val u = 1 - t
            add(a.p * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + b.p * (t * t * t))
        }
    }
    return out.toFloatArray()
}

private fun List<MorphRing>.inDrawingOrder(): List<MorphRing> {
    val land = drop(1).takeWhile { !it.hole }
    return land + first() + drop(1 + land.size)
}

private fun List<MorphRing>.contours(points: (MorphRing) -> FloatArray) = inDrawingOrder().map { ring ->
    val p = points(ring)
    Contour(List(p.size / 2) { Knot(Pt(p[2 * it], p[2 * it + 1])) }, closed = true, exclude = ring.hole)
}

fun Layer.withMorph(target: List<FloatArray>, start: Float, end: Float, easing: String? = null): Layer? {
    if (isShapeAnimated || !(start < end)) return null
    val rings = morphRings(contours?.rings() ?: return null, target).ifEmpty { return null }
    return withShapeKeys(listOf(ShapeKey(start, rings.contours { it.from }), ShapeKey(end, rings.contours { it.to }, easing)))
}
