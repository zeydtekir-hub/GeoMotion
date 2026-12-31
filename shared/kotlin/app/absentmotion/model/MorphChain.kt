package app.absentmotion.model

private const val SAME_PLACE = 1e-6
private const val SAME_TIME = 1e-6f
private const val LEAST_NEW_POINTS = 120

private class RingCorner(var first: CurveSpot, val last: CurveSpot, val knots: MutableList<Int>)

private class RingGoal(val knots: Array<Pt?>, val cuts: List<MutableList<Float>>, val goals: List<MutableList<Pt>>) {
    constructor(size: Int) : this(arrayOfNulls(size), List(size) { ArrayList() }, List(size) { ArrayList() })

    fun cut(edge: Int, u: Float, goal: Pt) {
        cuts[edge] += maxOf(u, cuts[edge].lastOrNull() ?: 0f)
        goals[edge] += goal
    }

    fun points(): List<Pt> = knots.indices.flatMap { i -> listOf(knots[i]!!) + goals[i] }
}

private class OldRing(contour: Contour, tolerance: Float) {
    val knots = contour.knots.size
    val hole = contour.exclude
    val centre = contour.knots[0].p
    val corners: List<RingCorner>
    val shape: RingShape

    init {
        val found = ArrayList<RingCorner>()
        for (spot in contour.spots(tolerance)) {
            val knot = if (spot.u == 0f) listOf(spot.edge) else emptyList()
            val before = found.lastOrNull()
            if (before != null && before.first.p == spot.p) found[found.lastIndex] = RingCorner(before.first, spot, (before.knots + knot).toMutableList())
            else found += RingCorner(spot, spot, knot.toMutableList())
        }
        while (found.size > 1 && found.last().first.p == found[0].first.p) {
            val end = found.removeAt(found.lastIndex)
            found[0].first = end.first
            found[0].knots += end.knots
        }
        corners = found
        shape = RingShape(FloatArray(found.size * 2) { i -> found[i / 2].last.p.let { if (i % 2 == 0) it.x else it.y } })
    }

    val solid = shape.count >= 3 && shape.size > 0

    fun toPoint(at: Pt) = RingGoal(knots).also { it.knots.fill(at) }

    fun toRing(goal: FloatArray): RingGoal {
        val count = goal.size / 2
        val track = RingGoal(knots)
        val whole = maxOf(knots, count)
        fun point(i: Int) = (i.toLong() * count / whole).toInt().let { Pt(goal[2 * it], goal[2 * it + 1]) }
        for (i in 0 until knots) track.knots[i] = point(i)
        for (i in knots until whole) track.cut(knots - 1, (i - knots + 1f) / (whole - knots + 1), point(i))
        return track
    }

    fun matched(goal: RingShape): RingGoal {
        val track = RingGoal(knots)
        val stops = ringStops(shape, if (shape.area * goal.area < 0) goal.reversed() else goal)
        val start = stops.indexOfFirst { it.corner == 0 }
        var at = 0
        for (k in stops.indices) {
            val stop = stops[(start + k) % stops.size]
            if (stop.corner >= 0) {
                at = stop.corner
                val corner = corners[at]
                for (knot in corner.knots) track.knots[knot] = stop.to
                if (corner.knots.isEmpty() && stop.kept) track.cut(corner.last.edge, corner.last.u, stop.to)
                continue
            }
            val from = corners[at].last
            val next = corners[(at + 1) % corners.size].first
            val low = shape.position(at)
            val way = ((stop.position - low + 1) % 1).let { if (it > 1 - SAME_PLACE) 0.0 else it }
            val part = way / ((if (at + 1 < corners.size) shape.position(at + 1) else 1.0) - low)
            val end = if (next.edge == from.edge && next.u > from.u) next.u else 1f
            track.cut(from.edge, from.u + (end - from.u) * part.coerceIn(0.0, 1.0).toFloat(), stop.to)
        }
        return track
    }
}

private class RingChange(val contours: List<Contour>, val goal: Contour)

private fun parts(keys: List<ShapeKey>, target: List<FloatArray>, tolerance: Float): List<RingChange>? {
    val now = keys.last().contours
    val old = now.map { OldRing(it, tolerance) }
    val right = placed(target).ifEmpty { return null }
    val solid = old.filter { it.solid }.sortedByDescending { it.shape.size }.ifEmpty { return null }
    val left = LinkedHashMap<Placed, OldRing>()
    solid.forEachIndexed { i, ring ->
        val depth = solid.subList(0, i).count { it.shape.contains(ring.shape.x(0), ring.shape.y(0)) }
        if (depth % 2 == 0 || ring.hole) left[Placed(ring.shape, depth)] = ring
    }
    val from = left.keys.toList()
    val pairs = pairs(from, right)
    val here = from[0].ring
    val there = right[0].ring
    fun room(pair: RingPair, taken: Int): Int {
        val share = if (pair === pairs[0]) MAX_POINTS else (MAX_POINTS * pair.length / pairs[0].length).toInt().coerceIn(MIN_POINTS, MAX_POINTS / 2)
        return maxOf(share - taken, if (pair === pairs[0]) LEAST_NEW_POINTS else MIN_POINTS)
    }
    val tracks = HashMap<OldRing, RingGoal>()
    for (pair in pairs) {
        val ring = left[pair.from ?: continue]!!
        val goal = pair.to?.ring
        tracks[ring] = if (goal != null) ring.matched(goal.simplified(room(pair, ring.knots))) else ring.toPoint(there.moved(ring.shape.centreX, ring.shape.centreY, here))
    }
    val spare = old.filterTo(ArrayList()) { !it.solid }
    val added = ArrayList<RingChange>()
    for (pair in pairs) if (pair.from == null) {
        val ring = pair.to!!.ring
        val hole = pair.depth % 2 == 1
        val goal = ring.simplified(room(pair, 0)).points
        val free = spare.firstOrNull { it.hole == hole }
        if (free != null) {
            spare -= free
            tracks[free] = free.toRing(goal)
            continue
        }
        val point = Contour(List(goal.size / 2) { Knot(here.moved(ring.centreX, ring.centreY, there)) }, closed = true, exclude = hole)
        added += RingChange(keys.map { point }, Contour(List(goal.size / 2) { Knot(Pt(goal[2 * it], goal[2 * it + 1])) }, closed = true, exclude = hole))
    }
    val kept = old.mapIndexed { i, ring ->
        val track = tracks[ring] ?: ring.toPoint(there.moved(ring.centre.x, ring.centre.y, here))
        val curved = List(ring.knots) { edge -> keys.any { it.contours[i].isCurved(edge) } }
        RingChange(keys.map { it.contours[i].withCuts(track.cuts, curved) }, now[i].copy(knots = track.points().map { Knot(it) }))
    }
    val (holes, land) = added.partition { it.goal.exclude }
    val holesFrom = now.indexOfFirst { it.exclude }.let { if (it < 0) now.size else maxOf(it, 1) }
    return kept.take(holesFrom) + land + kept.drop(holesFrom) + holes
}

internal fun Layer.withNextMorph(target: List<FloatArray>, start: Float, end: Float, easing: String?, tolerance: Float): Layer? {
    val keys = shapeKeys
    val last = keys.lastOrNull()?.takeIf { it.t <= start + SAME_TIME } ?: return null
    if (last.contours.isEmpty() || last.contours.any { !it.closed || it.knots.isEmpty() }) return null
    val parts = parts(keys, target, tolerance) ?: return null
    val extended = keys.mapIndexed { i, key -> key.copy(contours = parts.map { it.contours[i] }) }
    val held = if (start - last.t > SAME_TIME) listOf(ShapeKey(start, extended.last().contours)) else emptyList()
    return withShapeKeys(extended + held + ShapeKey(end, parts.map { it.goal }, easing))
}
