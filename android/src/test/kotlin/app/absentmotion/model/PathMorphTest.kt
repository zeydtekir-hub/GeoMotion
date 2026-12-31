package app.absentmotion.model

import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PathMorphTest {
    private val folder = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo") }.first { it.exists() }
    private val atlas = WorldAtlas.read(File(folder, "countries.tsv").readText(), File(folder, "countries.bin").readBytes())
    private val frame = WorldFrame(WorldProjection.Robinson, 2560, 1440, 0.4, 0.1, 0.3)
    private val world = WorldFrame(WorldProjection.Robinson, 2560, 1440)
    private fun outline(code: String, seen: WorldFrame = frame) = atlas.outline(atlas.countries.first { it.code == code }, seen, 0.15)
    private fun box(x: Float, y: Float, half: Float) = floatArrayOf(x - half, y - half, x + half, y - half, x + half, y + half, x - half, y + half)
    private fun MorphRing.at(t: Float) = FloatArray(from.size) { from[it] + (to[it] - from[it]) * t }
    private fun FloatArray.edges() = indices.step(2).map { i -> floatArrayOf(this[i], this[i + 1], this[(i + 2) % size], this[(i + 3) % size]) }

    private fun folded(ring: FloatArray): Double {
        val edges = ring.edges()
        val xs = ring.indices.step(2).map { ring[it] }
        val ys = ring.indices.step(2).map { ring[it + 1] }
        var bad = 0.0
        var all = 0.0
        for (row in 0 until 300) {
            val y = ys.min() + (ys.max() - ys.min()) * (row + 0.5f) / 300
            val hits = edges.filter { (it[1] > y) != (it[3] > y) }.map { it[0] + (y - it[1]) / (it[3] - it[1]) * (it[2] - it[0]) to if (it[3] > it[1]) 1 else -1 }.sortedBy { it.first }
            var winding = 0
            hits.zipWithNext { a, b ->
                winding += a.second
                val width = (b.first - a.first).toDouble()
                if (winding != 0) all += width
                if (winding != 0 && winding != (if (ring.ringArea() > 0) -1 else 1)) bad += width
            }
        }
        assertTrue(xs.max() > xs.min() && all > 0)
        return bad / all
    }

    private fun away(ring: FloatArray, from: FloatArray): Float {
        val edges = from.edges()
        return ring.indices.step(2).maxOf { i ->
            edges.minOf { e ->
                val dx = e[2] - e[0]
                val dy = e[3] - e[1]
                val square = dx * dx + dy * dy
                val t = if (square > 0) (((ring[i] - e[0]) * dx + (ring[i + 1] - e[1]) * dy) / square).coerceIn(0f, 1f) else 0f
                hypot(ring[i] - e[0] - dx * t, ring[i + 1] - e[1] - dy * t)
            }
        }
    }

    private fun check(a: String, b: String) {
        val from = outline(a)
        val to = outline(b)
        val rings = morphRings(from, to)
        assertTrue(rings.all { it.from.size == it.to.size && it.from.size <= 1200 })
        assertTrue(rings.all { r -> (r.from + r.to).all { it.isFinite() } })
        val main = rings.first()
        assertTrue(main.from.ringArea() * main.to.ringArea() > 0)
        for (t in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) assertTrue("$a $b $t ${folded(main.at(t))}", folded(main.at(t)) < 0.02)
        for ((whole, half) in listOf<Pair<List<FloatArray>, (MorphRing) -> FloatArray>>(from to { it.from }, to to { it.to })) {
            val largest = whole.maxBy { abs(it.ringArea()) }
            assertTrue("${away(half(main), largest)}", away(half(main), largest) < 1f)
            assertTrue("${away(largest, half(main))}", away(largest, half(main)) < 1.5f)
            assertEquals(whole.sumOf { abs(it.ringArea()) }, rings.sumOf { abs(half(it).ringArea()) }, whole.sumOf { abs(it.ringArea()) } * 0.01)
        }
    }

    @Test fun austriaBecomesTurkey() = check("AT", "TR")

    @Test fun turkeyBecomesAustria() = check("TR", "AT")

    @Test fun otherNeighboursStayInOnePiece() {
        check("AT", "DE")
        check("DE", "FR")
        check("TR", "SA")
        check("CH", "AT")
    }

    @Test fun equalShapesStayUnchanged() {
        for (code in listOf("AT", "TR")) {
            val shape = outline(code)
            val rings = morphRings(shape, shape)
            assertEquals(shape.size, rings.size)
            for (ring in rings) assertArrayEquals(ring.from, ring.to, 1e-3f)
            for (s in shape) assertTrue("$code ${rings.minOf { away(s, it.from) }}", rings.minOf { away(s, it.from) } < 0.5f)
        }
    }

    @Test fun theOtherDirectionAndAnotherStartPointDoNotTurnTheShape() {
        val shape = outline("AT").first()
        val n = shape.size / 2
        val other = FloatArray(shape.size) { i -> shape[2 * ((n + n / 3 - i / 2) % n) + i % 2] }
        val ring = morphRings(listOf(shape), listOf(other)).single()
        assertTrue(ring.from.indices.step(2).maxOf { hypot(ring.from[it] - ring.to[it], ring.from[it + 1] - ring.to[it + 1]) } < 1f)
    }

    @Test fun cornersOfBothShapesAreKept() {
        val square = box(0f, 0f, 100f)
        val triangle = floatArrayOf(0f, -80f, 90f, 70f, -90f, 70f)
        val ring = morphRings(listOf(square), listOf(triangle)).single()
        fun FloatArray.has(x: Float, y: Float) = indices.step(2).any { this[it] == x && this[it + 1] == y }
        assertTrue(square.indices.step(2).all { ring.from.has(square[it], square[it + 1]) })
        assertTrue(triangle.indices.step(2).all { ring.to.has(triangle[it], triangle[it + 1]) })
    }

    @Test fun extraIslandsGrowFromAPointAndShrinkToOne() {
        val one = listOf(box(0f, 0f, 100f), box(200f, 0f, 20f))
        val three = listOf(box(50f, 20f, 100f), box(250f, 20f, 22f), box(-120f, 20f, 10f), box(50f, 220f, 15f))
        fun FloatArray.still() = indices.all { this[it] == this[it % 2] }
        val growing = morphRings(one, three)
        assertEquals(4, growing.size)
        assertEquals(2, growing.count { it.from.still() })
        assertTrue(growing.none { it.to.still() || it.hole })
        val paired = growing.single { it !== growing[0] && !it.from.still() }
        assertEquals(400.0, abs(paired.from.ringArea()) / 4, 1.0)
        assertEquals(484.0, abs(paired.to.ringArea()) / 4, 1.0)
        val shrinking = morphRings(three, one)
        assertEquals(2, shrinking.count { it.to.still() })
        assertTrue(shrinking.none { it.from.still() })
    }

    @Test fun holesPairWithHolesAndComeAfterTheLand() {
        val rings = morphRings(listOf(box(0f, 0f, 100f), box(20f, 0f, 30f)), listOf(box(0f, 0f, 100f), box(180f, 0f, 30f), box(-20f, 0f, 20f)))
        assertEquals(listOf(false, false, true), rings.map { it.hole })
        assertEquals(1600.0, abs(rings[2].to.ringArea()), 1.0)
        assertEquals(1, morphRings(outline("ZA", world), outline("AT", world)).count { it.hole })
    }

    @Test fun aPointLimitIsKept() {
        val rings = morphRings(outline("NO"), outline("GR"), 200)
        assertTrue(rings[0].from.size <= 400)
        assertTrue(rings.size <= 40 + 40)
    }

    @Test fun nothingComesFromAnEmptyShape() {
        assertTrue(morphRings(emptyList(), outline("AT")).isEmpty())
        assertTrue(morphRings(outline("AT"), listOf(floatArrayOf(0f, 0f, 1f, 1f))).isEmpty())
        assertTrue(morphRings(outline("AT"), listOf(FloatArray(8) { 5f })).isEmpty())
    }
}
