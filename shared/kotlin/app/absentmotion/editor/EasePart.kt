package app.absentmotion.editor

import java.util.Locale

internal class EasePart(private val x1: Double, private val y1: Double, private val x2: Double, private val y2: Double) {
    val written: String get() = "cubicBezier " + listOf(x1, y1, x2, y2).joinToString(" ") { String.format(Locale.US, "%.5f", it) }

    fun parts(count: Int): List<Pair<Double, String>> {
        val cuts = (0..count).map { if (it == 0) 0.0 else if (it == count) 1.0 else reaching(it.toDouble() / count) }
        return cuts.zipWithNext { from, to -> value(x1, x2, to) to section(from, to).written }
    }

    private fun value(a: Double, b: Double, t: Double) = 3 * (1 - t) * (1 - t) * t * a + 3 * (1 - t) * t * t * b + t * t * t

    private fun slope(a: Double, b: Double, t: Double) = 3 * (1 - t) * (1 - t) * a + 6 * (1 - t) * t * (b - a) + 3 * t * t * (1 - b)

    private fun reaching(share: Double): Double {
        var low = 0.0
        var high = 1.0
        repeat(40) { ((low + high) / 2).let { if (value(y1, y2, it) < share) low = it else high = it } }
        return (low + high) / 2
    }

    private fun section(from: Double, to: Double): EasePart {
        fun cut(a: Double, b: Double): Pair<Double, Double> {
            val begin = value(a, b, from)
            val size = (value(a, b, to) - begin).coerceAtLeast(1e-9)
            val reach = (to - from) / 3
            return slope(a, b, from) * reach / size to 1 - slope(a, b, to) * reach / size
        }
        val across = cut(x1, x2)
        val up = cut(y1, y2)
        return EasePart(across.first, up.first, across.second, up.second)
    }
}
