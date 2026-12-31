package app.absentmotion.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

private const val SAMPLES = 256
private const val SLACK = 48
private const val TURN_WEIGHT = 0.35
private const val STRETCH_WEIGHT = 0.02
private const val SAME_PLACE = 0.0004

private class Samples(ring: RingShape) {
    val x = DoubleArray(SAMPLES)
    val y = DoubleArray(SAMPLES)
    val dx = DoubleArray(SAMPLES)
    val dy = DoubleArray(SAMPLES)

    init {
        for (i in 0 until SAMPLES) {
            val p = ring.at(i / SAMPLES.toDouble())
            x[i] = p.x.toDouble() - ring.centreX
            y[i] = p.y.toDouble() - ring.centreY
        }
        val spread = sqrt(x.indices.sumOf { x[it] * x[it] + y[it] * y[it] } / SAMPLES)
        for (i in 0 until SAMPLES) {
            x[i] /= spread
            y[i] /= spread
        }
        for (i in 0 until SAMPLES) {
            val a = (i + SAMPLES - 3) % SAMPLES
            val b = (i + 3) % SAMPLES
            val length = max(hypot(x[b] - x[a], y[b] - y[a]), 1e-9)
            dx[i] = (x[b] - x[a]) / length
            dy[i] = (y[b] - y[a]) / length
        }
    }

    fun gap(i: Int, other: Samples, j: Int): Double {
        val a = i % SAMPLES
        val b = j % SAMPLES
        val gx = x[a] - other.x[b]
        val gy = y[a] - other.y[b]
        return gx * gx + gy * gy
    }

    fun cost(i: Int, other: Samples, j: Int) =
        gap(i, other, j) + TURN_WEIGHT * (1 - dx[i % SAMPLES] * other.dx[j % SAMPLES] - dy[i % SAMPLES] * other.dy[j % SAMPLES])
}

private class Pairing(from: RingShape, to: RingShape) {
    private val a = Samples(from)
    private val b = Samples(to)
    private val turn = (0 until SAMPLES).minByOrNull { k -> (0 until SAMPLES).sumOf { a.gap(it, b, it + k) } }!!
    private val anchor = (0 until SAMPLES).minByOrNull { a.cost(it, b, it + turn) }!!
    val fromStart = anchor / SAMPLES.toDouble()
    val toStart = (anchor + turn) % SAMPLES / SAMPLES.toDouble()
    private val steps = walk()

    private fun walk(): List<Pair<Int, Int>> {
        val side = SAMPLES + 1
        val total = DoubleArray(side * side) { Double.MAX_VALUE }
        val came = ByteArray(side * side)
        total[0] = 0.0
        for (i in 1..SAMPLES) for (j in max(1, i - SLACK)..minOf(SAMPLES, i + SLACK)) {
            val here = a.cost(anchor + i, b, anchor + turn + j)
            for ((kind, move) in MOVES.withIndex()) {
                if (i < move.first || j < move.second) continue
                val before = total[(i - move.first) * side + j - move.second]
                if (before == Double.MAX_VALUE) continue
                val sum = before + here * (move.first + move.second) / 2 + if (kind > 0) STRETCH_WEIGHT else 0.0
                if (sum < total[i * side + j]) {
                    total[i * side + j] = sum
                    came[i * side + j] = kind.toByte()
                }
            }
        }
        val path = ArrayList<Pair<Int, Int>>()
        var i = SAMPLES
        var j = SAMPLES
        path += i to j
        while (i > 0 || j > 0) {
            val move = MOVES[came[i * side + j].toInt()]
            i -= move.first
            j -= move.second
            path += i to j
        }
        return path.reversed()
    }

    fun forward(position: Double) = follow(position, { it.first }, { it.second })
    fun backward(position: Double) = follow(position, { it.second }, { it.first })

    private inline fun follow(position: Double, from: (Pair<Int, Int>) -> Int, to: (Pair<Int, Int>) -> Int): Double {
        val place = position * SAMPLES
        val next = steps.indexOfFirst { from(it) > place }.takeIf { it > 0 } ?: return 1.0
        val low = steps[next - 1]
        val high = steps[next]
        return (to(low) + (place - from(low)) * (to(high) - to(low)) / (from(high) - from(low))) / SAMPLES
    }

    private companion object { val MOVES = listOf(1 to 1, 1 to 2, 2 to 1) }
}

private class Stop(val from: Double, val to: Double, val a: Pt?, val b: Pt?, val corner: Int = -1)

internal class RingStop(val position: Double, val corner: Int, val from: Pt, val to: Pt, val kept: Boolean)

internal fun matchRings(from: RingShape, to: RingShape, limit: Int): Pair<FloatArray, FloatArray> {
    val turned = if (from.area * to.area < 0) to.reversed() else to
    val whole = mergedRings(from.simplified(limit), turned.simplified(limit))
    if (whole.first.size <= limit * 2) return whole
    val half = limit / 2
    return mergedRings(from.simplified(max(half, limit - turned.count)), turned.simplified(max(half, limit - from.count)))
}

internal fun ringStops(from: RingShape, to: RingShape): List<RingStop> {
    val pairing = Pairing(from, to)
    fun away(position: Double, start: Double) = (position - start).let { if (it < 0) it + 1 else it }
    val corners = (0 until from.count).map { i ->
        val s = away(from.position(i), pairing.fromStart)
        Stop(s, pairing.forward(s), Pt(from.x(i), from.y(i)), null, i)
    }.sortedBy { it.from }
    val others = (0 until to.count).map { i ->
        val s = away(to.position(i), pairing.toStart)
        Stop(pairing.backward(s), s, null, Pt(to.x(i), to.y(i)))
    }.sortedBy { it.to }
    val stops = ArrayList<Stop>(corners.size + others.size)
    var i = 0
    var j = 0
    while (i < corners.size || j < others.size) {
        val a = corners.getOrNull(i)
        val b = others.getOrNull(j)
        stops += when {
            a != null && b != null && abs(a.from - b.from) < SAME_PLACE && abs(a.to - b.to) < SAME_PLACE -> Stop(a.from, b.to, a.a, b.b, a.corner).also { i++; j++ }
            b == null || a != null && a.from <= b.from -> a!!.also { i++ }
            else -> b.also { j++ }
        }
    }
    return stops.map { stop ->
        val position = stop.from + pairing.fromStart
        RingStop(position % 1, stop.corner, stop.a ?: from.at(position), stop.b ?: to.at(stop.to + pairing.toStart), stop.b != null)
    }
}

private fun mergedRings(from: RingShape, to: RingShape): Pair<FloatArray, FloatArray> {
    val stops = ringStops(from, to)
    fun points(pick: (RingStop) -> Pt) = FloatArray(stops.size * 2) { i -> pick(stops[i / 2]).let { if (i % 2 == 0) it.x else it.y } }
    return points { it.from } to points { it.to }
}
