package app.absentmotion.model

typealias PointGroups = Map<Int, Set<Int>>

val PointGroups.pointCount: Int get() = values.sumOf { it.size }

fun Contour.allPoints(): Set<Int> = knots.indices.toSet()

private inline fun List<Contour>.changed(points: PointGroups, change: (Contour, Set<Int>) -> Contour): List<Contour> =
    mapIndexed { i, c -> points[i]?.takeIf { it.isNotEmpty() }?.let { change(c, it) } ?: c }

fun List<Contour>.withPointsMoved(points: PointGroups, by: Pt): List<Contour> = changed(points) { c, chosen ->
    c.copy(knots = c.knots.mapIndexed { i, k -> if (i in chosen) k.movedBy(by) else k })
}

fun List<Contour>.withPointsRemoved(points: PointGroups): List<Contour> {
    val left = changed(points) { c, chosen ->
        val knots = c.knots.filterIndexed { i, _ -> i !in chosen }
        c.copy(knots = knots, closed = c.closed && (knots.size == c.knots.size || knots.size >= 3))
    }
    return left.filterIndexed { i, c -> c.knots.isNotEmpty() || points[i].isNullOrEmpty() }.ifEmpty { listOf(Contour(emptyList(), closed = false)) }
}

private const val SMOOTH_TURN = 0.02f

private fun Knot.isSmooth(): Boolean {
    val into = inHandle?.let { (p - it).unit() } ?: return false
    val out = outHandle?.let { (it - p).unit() } ?: return false
    return turnBetween(into, out) < SMOOTH_TURN
}

fun List<Contour>.withPointsSmoothed(points: PointGroups): List<Contour> = changed(points) { c, chosen ->
    c.copy(knots = c.knots.mapIndexed { i, k -> if (i !in chosen || k.isSmooth()) k else c.smoothKnot(i) })
}

fun List<Contour>.withPointsSharp(points: PointGroups): List<Contour> = changed(points) { c, chosen ->
    c.copy(knots = c.knots.mapIndexed { i, k -> if (i in chosen) Knot(k.p) else k })
}

fun List<Contour>.withPointsMirrored(points: PointGroups, horizontal: Boolean): List<Contour> {
    val parts = points.mapNotNull { (i, chosen) ->
        getOrNull(i)?.let { c -> if (chosen.size == c.knots.size) c else Contour(c.knots.filterIndexed { k, _ -> k in chosen }.map { Knot(it.p) }, closed = false) }
    }
    val (low, high) = parts.extent() ?: return this
    fun mirrored(p: Pt) = if (horizontal) Pt(low.x + high.x - p.x, p.y) else Pt(p.x, low.y + high.y - p.y)
    return changed(points) { c, chosen ->
        c.copy(knots = c.knots.mapIndexed { i, k -> if (i in chosen) Knot(mirrored(k.p), k.inHandle?.let(::mirrored), k.outHandle?.let(::mirrored)) else k })
    }
}

fun Contour.withDirectionReversed(): Contour = copy(knots = knots.indices.map { i -> knots[reversedIndex(i)].let { Knot(it.p, it.outHandle, it.inHandle) } })

fun Contour.reversedIndex(i: Int): Int = if (closed) (knots.size - i) % knots.size else knots.size - 1 - i
