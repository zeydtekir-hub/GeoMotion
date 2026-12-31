package app.absentmotion.model

private const val LINE_SAMPLES = 4
private const val CURVE_SAMPLES = 8

class PathSimplify(private val shapes: List<Contour>) {
    private val size = shapes.first().knots.size
    private val closed = shapes.first().closed
    private val spans = shapes.map { it.spans() }
    val usable = shapes.all { it.knots.size == size && it.closed == closed } && size > if (closed) 3 else 2

    fun kept(tolerance: Float): List<Int> {
        if (!usable || tolerance <= 0f) return List(size) { it }
        val kept = sortedSetOf<Int>()
        val anchors = anchors()
        kept += anchors
        val open = ArrayDeque(anchors.zipWithNext())
        if (closed) open += anchors.last() to size
        while (open.isNotEmpty()) {
            val (from, to) = open.removeLast()
            if (to - from < 2) continue
            val fits = spans.map { fit(it, from, to, tolerance) }
            val worst = fits.maxBy { it.error }
            if (worst.error <= tolerance) continue
            val split = worst.worst.coerceIn(from + 1, to - 1)
            kept += split
            open += from to split
            open += split to to
        }
        return kept.toList()
    }

    fun simplified(shape: Contour, kept: List<Int>, tolerance: Float): Contour {
        if (kept.size >= shape.knots.size) return shape
        val own = shape.spans()
        val links = kept.indices.mapNotNull { i ->
            val to = kept.getOrNull(i + 1) ?: if (closed) size else return@mapNotNull null
            if (to - kept[i] == 1) own[kept[i]] else fit(own, kept[i], to, tolerance).span
        }
        return shape.copy(knots = kept.mapIndexed { i, k ->
            val into = links.getOrNull(if (i > 0) i - 1 else if (closed) links.lastIndex else -1)
            val out = links.getOrNull(i)
            Knot(shape.knots[k].p, if (into == null) shape.knots[k].inHandle else into.inHandle, if (out == null) shape.knots[k].outHandle else out.outHandle)
        })
    }

    private fun anchors(): List<Int> {
        if (!closed) return listOf(0, size - 1)
        val far = (1 until size).maxBy { i -> shapes.sumOf { it.knots[i].p.distanceTo(it.knots[0].p).toDouble() } }
        val side = (1 until size).filter { it != far }.maxBy { i -> shapes.sumOf { it.knots[i].p.distanceToLine(it.knots[0].p, it.knots[far].p).toDouble() } }
        return listOf(0, far, side).sorted()
    }

    private fun fit(spans: List<CurveSpan>, from: Int, to: Int, tolerance: Float): CurveFit {
        val bent = (from until to).any { spans[it].curved }
        val points = ArrayList<Pt>()
        val owners = ArrayList<Int>()
        points += spans[from].from
        owners += from
        for (i in from until to) {
            val steps = if (spans[i].curved) CURVE_SAMPLES else if (bent) LINE_SAMPLES else 1
            for (k in 1..steps) {
                points += spans[i].at(k / steps.toFloat())
                owners += if (k * 2 > steps) i + 1 else i
            }
        }
        val trace = Trace(points, owners.toIntArray())
        if (!bent) return trace.lineFit()
        val curve = trace.curveFit(spans[from].startDirection, spans[to - 1].endDirection)
        if (curve.error <= tolerance) return curve
        return trace.lineFit().takeIf { it.error < curve.error } ?: curve
    }
}
