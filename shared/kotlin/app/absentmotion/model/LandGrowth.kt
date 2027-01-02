package app.absentmotion.model

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val ROWS = 4
private const val INSIDE = 0.5f
private const val FAR = 1e12f
private const val QUIET = 0.5f

class LandPicture(val width: Int, val height: Int, val pixels: IntArray)

internal fun coverage(rings: List<FloatArray>, width: Int, height: Int): FloatArray {
    val out = FloatArray(width * height)
    val crossings = Array(height * ROWS) { FloatArray(8) }
    val counts = IntArray(height * ROWS)
    for (ring in rings) for (i in ring.indices step 2) {
        val j = if (i + 2 < ring.size) i + 2 else 0
        val upward = ring[i + 1] <= ring[j + 1]
        val ax = ring[if (upward) i else j]
        val ay = ring[if (upward) i + 1 else j + 1] * ROWS - 0.5f
        val bx = ring[if (upward) j else i]
        val by = ring[if (upward) j + 1 else i + 1] * ROWS - 0.5f
        for (row in maxOf(ceil(ay).toInt(), 0)..minOf(ceil(by).toInt() - 1, counts.lastIndex)) {
            val n = counts[row]++
            if (n == crossings[row].size) crossings[row] = crossings[row].copyOf(n * 2)
            crossings[row][n] = ax + (bx - ax) * (row - ay) / (by - ay)
        }
    }
    for (row in counts.indices) {
        val xs = crossings[row]
        xs.sort(0, counts[row])
        val start = row / ROWS * width
        for (k in 0 until counts[row] - 1 step 2) {
            val from = xs[k].coerceIn(0f, width.toFloat())
            val to = xs[k + 1].coerceIn(0f, width.toFloat())
            if (to <= from) continue
            val first = floor(from).toInt()
            val last = minOf(ceil(to).toInt(), width) - 1
            for (x in first..last) out[start + x] += (minOf(to, x + 1f) - maxOf(from, x.toFloat())) / ROWS
        }
    }
    return out
}

internal fun distances(inside: FloatArray, width: Int, height: Int): FloatArray {
    val field = FloatArray(inside.size) { if (inside[it] >= INSIDE) 0f else FAR }
    val longest = maxOf(width, height)
    val line = FloatArray(longest)
    val hull = IntArray(longest)
    val edges = FloatArray(longest + 1)
    fun sweep(start: Int, step: Int, count: Int) {
        for (i in 0 until count) line[i] = field[start + i * step]
        var k = 0
        hull[0] = 0
        edges[0] = -FAR
        edges[1] = FAR
        for (q in 1 until count) {
            var s: Float
            while (true) {
                val p = hull[k]
                s = if (line[q] >= FAR && line[p] >= FAR) FAR else ((line[q] - line[p]) + (q - p).toFloat() * (q + p)) / (2f * (q - p))
                if (s > edges[k] || k == 0) break
                k--
            }
            if (s <= edges[k]) s = edges[k]
            k++
            hull[k] = q
            edges[k] = s
            edges[k + 1] = FAR
        }
        k = 0
        for (q in 0 until count) {
            while (edges[k + 1] < q) k++
            val d = (q - hull[k]).toFloat()
            field[start + q * step] = minOf(d * d + line[hull[k]], FAR)
        }
    }
    for (x in 0 until width) sweep(x, width, height)
    for (y in 0 until height) sweep(y * width, 1, width)
    for (i in field.indices) field[i] = sqrt(field[i])
    return field
}

private fun spread(part: BooleanArray, away: FloatArray, width: Int, height: Int, give: (Int, Float) -> Unit) {
    val queue = IntArray(part.size)
    for (seed in part.indices) {
        if (!part[seed]) continue
        var used = 0
        part[seed] = false
        queue[used++] = seed
        var at = 0
        var near = FAR
        var far = 0f
        while (at < used) {
            val i = queue[at++]
            near = minOf(near, away[i])
            far = maxOf(far, away[i])
            val x = i % width
            val y = i / width
            for (dy in -1..1) for (dx in -1..1) {
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height) continue
                val n = ny * width + nx
                if (part[n]) {
                    part[n] = false
                    queue[used++] = n
                }
            }
        }
        val reach = maxOf(far - near, 1f)
        for (k in 0 until used) give(queue[k], (away[queue[k]] - near) / reach)
    }
}

fun landGrowth(from: List<FloatArray>, to: List<FloatArray>, width: Int, height: Int): LandPicture {
    val before = coverage(from, width, height)
    val after = coverage(to, width, height)
    val time = FloatArray(before.size) { QUIET }
    spread(BooleanArray(before.size) { after[it] > before[it] }, distances(before, width, height), width, height) { i, t -> time[i] = t }
    spread(BooleanArray(before.size) { after[it] < before[it] }, distances(after, width, height), width, height) { i, t -> time[i] = 1 - t }
    fun level(value: Float) = (value.coerceIn(0f, 1f) * 255).roundToInt()
    return LandPicture(width, height, IntArray(before.size) {
        (255 shl 24) or (level(before[it]) shl 16) or (level(after[it]) shl 8) or level(time[it])
    })
}

fun landHeart(rings: List<FloatArray>, width: Int, height: Int): Pair<Float, Float>? {
    val land = coverage(rings, width, height)
    val depth = distances(FloatArray(land.size) { 1 - land[it] }, width, height)
    var total = 0.0
    var sumX = 0.0
    var sumY = 0.0
    for (i in land.indices) {
        total += land[i]
        sumX += land[i] * (i % width + 0.5)
        sumY += land[i] * (i / width + 0.5)
    }
    if (total <= 0) return null
    val middleX = (sumX / total).toFloat()
    val middleY = (sumY / total).toFloat()
    fun worth(i: Int): Float {
        val dx = i % width + 0.5f - middleX
        val dy = i / width + 0.5f - middleY
        return depth[i] - CENTRED * sqrt(dx * dx + dy * dy)
    }
    val best = land.indices.filter { land[it] >= INSIDE }.maxByOrNull(::worth) ?: return null
    return best % width + 0.5f to best / width + 0.5f
}

private const val CENTRED = 0.8f
