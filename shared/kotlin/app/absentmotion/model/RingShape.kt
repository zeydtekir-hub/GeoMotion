package app.absentmotion.model

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt

internal class RingShape(points: FloatArray) {
    val points = points.withoutRepeats()
    val count = this.points.size / 2
    val area = this.points.ringArea()
    val size = sqrt(abs(area))
    private val lengths = DoubleArray(count + 1).also { sum ->
        for (i in 0 until count) sum[i + 1] = sum[i] + hypot((x(i + 1) - x(i)).toDouble(), (y(i + 1) - y(i)).toDouble())
    }
    val length get() = lengths[count]
    val centreX: Float
    val centreY: Float

    init {
        var sx = 0.0
        var sy = 0.0
        for (i in 0 until count) {
            val part = lengths[i + 1] - lengths[i]
            sx += part * (x(i) + x(i + 1)) / 2
            sy += part * (y(i) + y(i + 1)) / 2
        }
        centreX = (sx / length).toFloat()
        centreY = (sy / length).toFloat()
    }

    fun x(i: Int) = points[2 * (i % count)]
    fun y(i: Int) = points[2 * (i % count) + 1]
    fun position(i: Int) = lengths[i] / length

    fun at(position: Double): Pt {
        val whole = (position - floor(position)) * length
        var low = 0
        var high = count
        while (high - low > 1) {
            val mid = (low + high) / 2
            if (lengths[mid] <= whole) low = mid else high = mid
        }
        val part = lengths[low + 1] - lengths[low]
        val t = if (part > 0) ((whole - lengths[low]) / part).toFloat() else 0f
        return Pt(x(low) + (x(low + 1) - x(low)) * t, y(low) + (y(low + 1) - y(low)) * t)
    }

    fun reversed() = RingShape(FloatArray(points.size) { i -> points[points.size - 2 - i + 2 * (i % 2)] })

    fun contains(px: Float, py: Float): Boolean {
        var inside = false
        for (i in 0 until count) {
            val ay = y(i)
            val by = y(i + 1)
            if ((ay > py) != (by > py) && px < x(i) + (py - ay) / (by - ay) * (x(i + 1) - x(i))) inside = !inside
        }
        return inside
    }

    fun simplified(limit: Int): RingShape {
        if (count <= limit) return this
        val far = (0 until count).maxByOrNull { hypot(x(it) - x(0), y(it) - y(0)) }!!
        val weights = FloatArray(count)
        weights[0] = Float.MAX_VALUE
        weights[far] = Float.MAX_VALUE
        val open = ArrayList<Triple<Int, Int, Float>>()
        open += Triple(0, far, Float.MAX_VALUE)
        open += Triple(far, count, Float.MAX_VALUE)
        while (open.isNotEmpty()) {
            val (from, to, most) = open.removeAt(open.lastIndex)
            if (to - from < 2) continue
            val best = (from + 1 until to).maxByOrNull { offLine(it, from, to) }!!
            val weight = minOf(offLine(best, from, to), most)
            weights[best] = weight
            open += Triple(from, best, weight)
            open += Triple(best, to, weight)
        }
        val kept = weights.indices.sortedByDescending { weights[it] }.take(limit).sorted()
        return RingShape(FloatArray(kept.size * 2) { points[2 * kept[it / 2] + it % 2] })
    }

    private fun offLine(i: Int, from: Int, to: Int): Float {
        val dx = x(to) - x(from)
        val dy = y(to) - y(from)
        val square = dx * dx + dy * dy
        val t = if (square > 0) (((x(i) - x(from)) * dx + (y(i) - y(from)) * dy) / square).coerceIn(0f, 1f) else 0f
        return hypot(x(i) - x(from) - dx * t, y(i) - y(from) - dy * t)
    }
}

internal fun FloatArray.ringArea(): Double {
    var sum = 0.0
    for (i in indices step 2) {
        val j = (i + 2) % size
        sum += (this[i] - this[0]).toDouble() * (this[j + 1] - this[1]) - (this[j] - this[0]).toDouble() * (this[i + 1] - this[1])
    }
    return sum / 2
}

private fun FloatArray.withoutRepeats(): FloatArray {
    val out = FloatArray(size)
    var used = 0
    for (i in 0 until size - 1 step 2) {
        if (used > 0 && out[used - 2] == this[i] && out[used - 1] == this[i + 1]) continue
        out[used++] = this[i]
        out[used++] = this[i + 1]
    }
    while (used > 2 && out[used - 2] == out[0] && out[used - 1] == out[1]) used -= 2
    return out.copyOf(used)
}
