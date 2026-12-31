package app.absentmotion

import app.absentmotion.model.Contour
import app.absentmotion.model.CornerRounding
import app.absentmotion.model.Knot
import app.absentmotion.model.Pt
import app.absentmotion.model.allPoints
import app.absentmotion.model.spans
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

class CornerRoundingTest {
    private val square = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(100f, 0f)), Knot(Pt(100f, 100f)), Knot(Pt(0f, 100f))), closed = true)

    private fun round(c: Contour, points: Set<Int>, radius: Float) = CornerRounding(listOf(listOf(c)), mapOf(0 to points)).rounded(listOf(c), radius).single()

    private fun near(expected: Pt, actual: Pt?, by: Float = 0.01f) = assertTrue("$expected but $actual", actual != null && expected.distanceTo(actual) < by)

    @Test fun oneCornerBecomesAnArcOfTheChosenRadius() {
        val c = round(square, setOf(1), 20f)
        assertEquals(5, c.knots.size)
        near(Pt(80f, 0f), c.knots[1].p)
        near(Pt(100f, 20f), c.knots[2].p)
        assertNull(c.knots[1].inHandle)
        assertNull(c.knots[2].outHandle)
        val arc = c.spans()[1]
        for (i in 0..20) assertEquals(20f, arc.at(i / 20f).distanceTo(Pt(80f, 20f)), 0.02f)
        assertEquals(square.knots.filterIndexed { i, _ -> i != 1 }, c.knots.filterIndexed { i, _ -> i != 1 && i != 2 })
    }

    @Test fun aHugeRadiusStopsWhereNeighbouringArcsMeet() {
        val all = CornerRounding(listOf(listOf(square)), mapOf(0 to square.allPoints()))
        assertEquals(50f, all.limit, 0.01f)
        val circle = all.rounded(listOf(square), 500f).single()
        assertEquals(8, circle.knots.size)
        assertEquals(all.rounded(listOf(square), 50f).single().knots.map { it.p }, circle.knots.map { it.p })
        for (s in circle.spans().filter { it.length > 1f }) for (i in 0..10) assertEquals(50f, s.at(i / 10f).distanceTo(Pt(50f, 50f)), 0.05f)
    }

    @Test fun arcsNeverOverlapOnUnevenShapes() {
        val shape = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(10f, 0f)), Knot(Pt(200f, 90f)), Knot(Pt(40f, 60f)), Knot(Pt(35f, 160f))), closed = true)
        for (radius in listOf(1f, 5f, 20f, 80f, 1000f)) {
            val c = round(shape, shape.allPoints(), radius)
            for (i in shape.knots.indices) {
                val a = shape.knots[i].p
                val b = shape.knots[(i + 1) % shape.knots.size].p
                val start = c.knots[i * 2 + 1].p.distanceTo(a)
                val end = c.knots[(i * 2 + 2) % c.knots.size].p.distanceTo(b)
                assertTrue("$radius $i", start + end <= a.distanceTo(b) + 0.02f)
            }
        }
    }

    @Test fun openEndsAndSmoothPointsStayAsTheyAre() {
        val open = Contour(listOf(Knot(Pt(0f, 0f), inHandle = Pt(-5f, 0f)), Knot(Pt(100f, 0f)), Knot(Pt(100f, 80f)), Knot(Pt(180f, 80f), Pt(140f, 80f), Pt(200f, 80f))), closed = false)
        val c = round(open, open.allPoints(), 10f)
        assertEquals(6, c.knots.size)
        assertEquals(open.knots.first(), c.knots.first())
        assertEquals(open.knots.last().p, c.knots.last().p)
        assertEquals(open.knots.last().outHandle, c.knots.last().outHandle)
        val smooth = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(50f, 0f)), Knot(Pt(100f, 0f))), closed = false)
        val none = CornerRounding(listOf(listOf(smooth)), mapOf(0 to smooth.allPoints()))
        assertEquals(0f, none.limit, 0f)
        assertEquals(smooth, none.rounded(listOf(smooth), 10f).single())
    }

    @Test fun aCornerBetweenCurvesJoinsBothSidesSmoothly() {
        val leaf = Contour(listOf(Knot(Pt(0f, 0f), Pt(30f, 60f), Pt(30f, -60f)), Knot(Pt(200f, 0f), Pt(170f, -60f), Pt(170f, 60f))), closed = true)
        val c = round(leaf, leaf.allPoints(), 15f)
        assertEquals(4, c.knots.size)
        for (k in c.knots) {
            val into = k.p - k.inHandle!!
            val out = k.outHandle!! - k.p
            assertEquals(1f, (into.x * out.x + into.y * out.y) / (into.length * out.length), 1e-3f)
        }
        val kept = c.spans()[1]
        val old = leaf.spans()[0]
        for (i in 0..10) assertTrue((0..400).minOf { old.at(it / 400f).distanceTo(kept.at(i / 10f)) } < 0.5f)
    }

    @Test fun everyShapeGetsTheSamePointsEvenWhereACornerIsStraight() {
        val flat = square.copy(knots = square.knots.mapIndexed { i, k -> if (i == 1) Knot(Pt(50f, 50f)) else k })
        val shapes = listOf(listOf(square), listOf(flat))
        val rounding = CornerRounding(shapes, mapOf(0 to setOf(1)))
        val sizes = shapes.map { rounding.rounded(it, 10f).single().knots.size }
        assertEquals(listOf(5, 5), sizes)
        assertTrue(rounding.rounded(shapes[1], 10f).single().knots.all { it.p.x.isFinite() && it.inHandle?.x?.isNaN() != true && it.outHandle?.x?.isNaN() != true })
        assertEquals(3, rounding.indexOf(0, 2))
        assertTrue(rounding.isCorner(0, 1))
        assertFalse(rounding.isCorner(0, 2))
    }

    @Test fun theArcTurnsByTheOutsideAngle() {
        val triangle = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(100f, 0f)), Knot(Pt(50f, 86.60254f))), closed = true)
        val c = round(triangle, setOf(1), 10f)
        val arc = c.spans()[1]
        assertEquals(10 * 2 * PI.toFloat() / 3, arc.length, 0.05f)
        assertTrue(abs(hypot(arc.from.x - 100f, arc.from.y) - hypot(arc.to.x - 100f, arc.to.y)) < 0.01f)
    }
}
