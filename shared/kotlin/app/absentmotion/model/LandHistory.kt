package app.absentmotion.model

import kotlin.math.abs
import kotlin.math.sqrt

class HistoryStep(val country: WorldCountry, val changed: Boolean)

private const val SAMPLES = 240
private const val ENOUGH = 0.2
private const val GROWN = 0.25

class LandHistory(today: WorldCountry) {
    private val samples: List<Pair<Double, Double>> = samples(today)
    private var lastName: String? = null
    private var lastSize = 0.0
    private var lastShape = 0
    private val found = ArrayList<HistoryStep>()

    val steps: List<HistoryStep> get() = found

    fun add(atlas: WorldAtlas) {
        if (samples.isEmpty()) return
        var best: WorldCountry? = null
        var bestHits = 0
        var bestSize = 0.0
        for (country in atlas.countries) {
            if (!country.named) continue
            val hits = hits(country)
            if (hits == 0 || hits < bestHits) continue
            val size = size(country)
            if (hits > bestHits || size < bestSize) { best = country; bestHits = hits; bestSize = size }
        }
        val ruler = best?.takeIf { bestHits >= samples.size * ENOUGH } ?: return
        val shape = ruler.rings.fold(0) { sum, ring -> sum * 31 + ring.points.contentHashCode() }
        val name = ruler.name("en")
        if (name == lastName && shape == lastShape) return
        val changed = name != lastName || abs(bestSize - lastSize) > lastSize * GROWN
        found += HistoryStep(ruler, changed)
        lastName = name
        lastShape = shape
        if (changed) lastSize = bestSize
    }

    private fun hits(country: WorldCountry): Int {
        val inside = BooleanArray(samples.size)
        for (ring in country.rings) cross(ring, samples, inside)
        return inside.count { it }
    }

    private fun samples(country: WorldCountry): List<Pair<Double, Double>> {
        val all = country.rings.filter { it.points.size >= 6 }
        if (all.isEmpty()) return emptyList()
        val main = all.maxBy(::size)
        val xs = main.points.indices.step(2).map { main.points[it] / UNITS }
        val ys = main.points.indices.step(2).map { main.points[it + 1] / UNITS }
        val west = xs.min()
        val south = ys.min()
        val step = sqrt(maxOf((xs.max() - west) * (ys.max() - south), 1e-6) / SAMPLES)
        val grid = ArrayList<Pair<Double, Double>>()
        var x = west + step / 2
        while (x < xs.max()) {
            var y = south + step / 2
            while (y < ys.max()) { grid += x to y; y += step }
            x += step
        }
        val inside = BooleanArray(grid.size)
        cross(main, grid, inside)
        return grid.filterIndexed { i, _ -> inside[i] }.ifEmpty { listOf(xs.average() to ys.average()) }
    }

    private fun cross(ring: WorldRing, points: List<Pair<Double, Double>>, inside: BooleanArray) {
        val p = ring.points
        val count = p.size / 2
        if (count < 3) return
        var j = count - 1
        for (i in 0 until count) {
            val ax = p[2 * i] / UNITS
            val ay = p[2 * i + 1] / UNITS
            val bx = p[2 * j] / UNITS
            val by = p[2 * j + 1] / UNITS
            j = i
            if (ay == by) continue
            for (k in points.indices) {
                val (x, y) = points[k]
                if ((ay > y) != (by > y) && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside[k] = !inside[k]
            }
        }
    }

    private fun size(ring: WorldRing): Double {
        val p = ring.points
        var sum = 0.0
        var j = p.size - 2
        for (i in p.indices step 2) {
            sum += (p[j] / UNITS) * (p[i + 1] / UNITS) - (p[i] / UNITS) * (p[j + 1] / UNITS)
            j = i
        }
        return abs(sum) / 2
    }

    private fun size(country: WorldCountry) = country.rings.sumOf(::size)

    private companion object { const val UNITS = 10_000.0 }
}
