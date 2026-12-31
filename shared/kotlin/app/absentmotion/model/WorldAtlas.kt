package app.absentmotion.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val UNIT = 10_000.0
private const val FINEST = 0.001
private const val ANTARCTICA = "AQ"

enum class WorldProjection(val width: Double, val top: Double, val bottom: Double, val wholeGlobe: Boolean) {
    Robinson(2 * 0.8487 * PI, 1.3523, -1.3523, true),
    EqualEarth(5.41326, 1.31737, -1.31737, true),
    Mercator(2 * PI, mercator(83.7), mercator(-57.0), false);

    val height get() = top - bottom

    fun x(lon: Double, lat: Double): Double = when (this) {
        Robinson -> 0.8487 * robinson(ROBINSON_X, lat) * Math.toRadians(lon)
        EqualEarth -> {
            val a = equalEarthAngle(lat)
            val s = a * a
            val q = s * s * s
            2 * sqrt(3.0) * Math.toRadians(lon) * cos(a) / (3 * (9 * E4 * s * q + 7 * E3 * q + 3 * E2 * s + E1))
        }
        Mercator -> Math.toRadians(lon)
    }

    fun y(lat: Double): Double = when (this) {
        Robinson -> 1.3523 * robinson(ROBINSON_Y, lat) * if (lat < 0) -1 else 1
        EqualEarth -> {
            val a = equalEarthAngle(lat)
            val s = a * a
            val q = s * s * s
            a * (E4 * s * q + E3 * q + E2 * s + E1)
        }
        Mercator -> mercator(lat.coerceIn(-57.0, 83.7))
    }
}

private const val E1 = 1.340264
private const val E2 = -0.081106
private const val E3 = 0.000893
private const val E4 = 0.003796
private val ROBINSON_X = doubleArrayOf(1.0, 0.9986, 0.9954, 0.99, 0.9822, 0.973, 0.96, 0.9427, 0.9216, 0.8962, 0.8679, 0.835, 0.7986, 0.7597, 0.7186, 0.6732, 0.6213, 0.5722, 0.5322)
private val ROBINSON_Y = doubleArrayOf(0.0, 0.062, 0.124, 0.186, 0.248, 0.31, 0.372, 0.434, 0.4958, 0.5571, 0.6176, 0.6769, 0.7346, 0.7903, 0.8435, 0.8936, 0.9394, 0.9761, 1.0)

private fun equalEarthAngle(lat: Double) = asin(sqrt(3.0) / 2 * sin(Math.toRadians(lat)))

private fun mercator(lat: Double) = ln(tan(PI / 4 + Math.toRadians(lat) / 2))

private fun robinson(table: DoubleArray, lat: Double): Double {
    val at = min(abs(lat), 90.0) / 5
    val i = min(floor(at).toInt(), 17)
    val t = at - i
    val before = if (i > 0) table[i - 1] else if (table === ROBINSON_Y) -table[1] else table[1]
    val a = table[i]
    val b = table[i + 1]
    val after = if (i < 17) table[i + 2] else 2 * b - a
    return a + t * ((b - before) / 2 + t * (before - 2.5 * a + 2 * b - after / 2 + t * (1.5 * (a - b) + (after - before) / 2)))
}

class WorldRing(val points: IntArray, val marks: ByteArray)

class WorldCountry(val index: Int, val code: String, private val more: String, private val called: List<String>, val rings: List<WorldRing>, val year: Int = 0) {
    private val rulers = if (year == 0) emptyList() else more.split('|').filter { it.isNotEmpty() }
    val named get() = called[1].isNotEmpty()
    val ownNames: List<String> get() = called.filter { it.isNotEmpty() }
    val searchable: List<String> get() = (called + rulers + if (year == 0) listOf(code, more) else emptyList()).filter { it.isNotEmpty() }
    fun name(language: String): String = called[tongue(language)]
    fun ruler(language: String): String? = rulers.getOrNull(tongue(language))
    private fun tongue(language: String) = TONGUES.indexOf(language).takeIf { it >= 0 } ?: 1

    private companion object { val TONGUES = listOf("de", "en", "tr", "ar") }
}

class WorldFrame(val projection: WorldProjection, val width: Int, val height: Int, val left: Double = 0.0, val top: Double = 0.0, val part: Double = 1.0) {
    val scale = min(width / projection.width, height / projection.height) * MARGIN / part
    private val centreX = (0.5 - left) / part * width
    private val centreY = (0.5 - top) / part * height
    private val middle = (projection.top + projection.bottom) / 2

    fun x(lon: Double, lat: Double) = (centreX + projection.x(lon, lat) * scale).toFloat()
    fun y(lat: Double) = (centreY - (projection.y(lat) - middle) * scale).toFloat()
    fun far(x: Float, y: Float) = x < -width * 0.05f || x > width * 1.05f || y < -height * 0.05f || y > height * 1.05f
    fun level(pixels: Double) = floor(4 * log2(pixels / (scale * PI / 180) / FINEST)).toInt().coerceIn(0, 62)

    private companion object { const val MARGIN = 0.97 }
}

class WorldAtlas(val countries: List<WorldCountry>, val year: Int = 0) {
    val overlapping get() = year != 0

    fun outline(country: WorldCountry, frame: WorldFrame, tolerance: Double): List<FloatArray> {
        if (country.code == ANTARCTICA && !frame.projection.wholeGlobe) return emptyList()
        val level = frame.level(tolerance)
        val drawn = country.rings.mapNotNull { ring -> drawn(ring, frame, level) }
        val near = drawn.filter { it.reaches(frame) }
        return near.filter { it.span() >= SMALLEST }.ifEmpty { listOfNotNull(near.maxByOrNull { it.span() }) }
    }

    private fun drawn(ring: WorldRing, frame: WorldFrame, level: Int): FloatArray? {
        val out = FloatArray(ring.points.size)
        var used = 0
        for (i in ring.marks.indices) {
            if (ring.marks[i] < level) continue
            val lon = ring.points[2 * i] / UNIT
            val lat = ring.points[2 * i + 1] / UNIT
            val x = frame.x(lon, lat)
            val y = frame.y(lat)
            if (ring.marks[i] < level + FAR && frame.far(x, y)) continue
            out[used++] = x
            out[used++] = y
        }
        return if (used >= 6) out.copyOf(used) else null
    }

    private fun FloatArray.box(): FloatArray {
        val b = floatArrayOf(this[0], this[1], this[0], this[1])
        for (i in indices step 2) {
            b[0] = minOf(b[0], this[i]); b[1] = minOf(b[1], this[i + 1])
            b[2] = maxOf(b[2], this[i]); b[3] = maxOf(b[3], this[i + 1])
        }
        return b
    }

    private fun FloatArray.span() = box().let { maxOf(it[2] - it[0], it[3] - it[1]) }

    private fun FloatArray.reaches(frame: WorldFrame) = box().let {
        it[2] >= -frame.width / 4f && it[0] <= frame.width * 1.25f && it[3] >= -frame.height / 4f && it[1] <= frame.height * 1.25f
    }

    companion object {
        private const val SMALLEST = 1.5f
        private const val FAR = 16

        fun read(names: String, shapes: ByteArray, year: Int = 0): WorldAtlas {
            var at = 0
            fun next(): Int {
                var value = 0
                var shift = 0
                while (true) {
                    val b = shapes[at++].toInt()
                    value = value or ((b and 127) shl shift)
                    if (b >= 0) break
                    shift += 7
                }
                return (value ushr 1) xor -(value and 1)
            }
            return WorldAtlas(names.lines().filter { it.isNotEmpty() }.mapIndexed { index, line ->
                val cells = line.split('\t')
                WorldCountry(index, cells[0], cells[1], cells.subList(2, 7), List(next()) {
                    val points = IntArray(next() * 2)
                    val marks = ByteArray(points.size / 2)
                    for (i in marks.indices) {
                        points[2 * i] = next() + if (i > 0) points[2 * i - 2] else 0
                        points[2 * i + 1] = next() + if (i > 0) points[2 * i - 1] else 0
                        marks[i] = shapes[at++]
                    }
                    WorldRing(points, marks)
                }, year)
            }, year)
        }
    }
}
