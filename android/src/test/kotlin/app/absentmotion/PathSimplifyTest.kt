package app.absentmotion

import app.absentmotion.model.Contour
import app.absentmotion.model.Knot
import app.absentmotion.model.PathSimplify
import app.absentmotion.model.Pt
import app.absentmotion.model.distanceToLine
import app.absentmotion.model.spans
import app.absentmotion.model.withPointInserted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class PathSimplifyTest {
    private fun simplify(c: Contour, tolerance: Float) = PathSimplify(listOf(c)).let { it.simplified(c, it.kept(tolerance), tolerance) }

    private fun outline(c: Contour) = c.spans().flatMap { s -> (0..40).map { s.at(it / 40f) } }

    private fun furthest(a: Contour, b: Contour): Float {
        val line = outline(b)
        return outline(a).maxOf { p -> (1 until line.size).minOf { p.distanceToLine(line[it - 1], line[it]) } }
    }

    private fun polygon(n: Int, radius: Float) = Contour(List(n) { i -> (2 * PI * i / n).let { Knot(Pt(radius * cos(it).toFloat(), radius * sin(it).toFloat())) } }, closed = true)

    private val circle = Contour(List(4) { i ->
        val a = PI * i / 2
        val p = Pt(100 * cos(a).toFloat(), 100 * sin(a).toFloat())
        val side = Pt(-sin(a).toFloat(), cos(a).toFloat()) * 55.22847f
        Knot(p, p - side, p + side)
    }, closed = true)

    @Test fun pointsOnStraightEdgesDisappear() {
        val open = Contour(listOf(0f, 10f, 30f, 60f, 100f).map { Knot(Pt(it, it / 2)) }, closed = false)
        assertEquals(listOf(open.knots.first(), open.knots.last()), simplify(open, 0.1f).knots)
        val corners = Contour(listOf(Pt(0f, 0f), Pt(50f, 0f), Pt(100f, 0f), Pt(100f, 50f), Pt(100f, 100f), Pt(0f, 100f)).map { Knot(it) }, closed = true)
        assertEquals(listOf(Pt(0f, 0f), Pt(100f, 0f), Pt(100f, 100f), Pt(0f, 100f)), simplify(corners, 0.1f).knots.map { it.p })
    }

    @Test fun theOutlineStaysWithinTheTolerance() {
        val dense = polygon(180, 100f)
        var last = 181
        for (tolerance in listOf(0.2f, 1f, 5f)) {
            val c = simplify(dense, tolerance)
            assertTrue(c.knots.size < last && c.knots.size >= 3)
            assertTrue(furthest(dense, c) <= tolerance * 1.01f)
            last = c.knots.size
        }
    }

    @Test fun splitCurvesAreJoinedAgainAsCurves() {
        val many = (0 until 4).fold(circle) { c, i -> c.withPointInserted(i * 4, 0.5f).withPointInserted(i * 4, 0.5f).withPointInserted(i * 4 + 2, 0.5f) }
        assertEquals(16, many.knots.size)
        assertTrue(furthest(many, circle) < 0.05f)
        val c = simplify(many, 0.5f)
        assertTrue("${c.knots.size}", c.knots.size <= 5)
        assertTrue(c.knots.all { it.inHandle != null && it.outHandle != null })
        assertTrue("${furthest(many, c)}", furthest(many, c) < 0.6f)
        assertTrue("${furthest(c, many)}", furthest(c, many) < 0.6f)
    }

    @Test fun anOpenCurveKeepsItsEndsAndItsOuterHandles() {
        val wave = Contour(List(13) { i -> Pt(i * 20f, 30 * sin(i * PI.toFloat() / 6)).let { p -> Knot(p, p - Pt(6.7f, 5.2f * cos(i * PI.toFloat() / 6)), p + Pt(6.7f, 5.2f * cos(i * PI.toFloat() / 6))) } }, closed = false)
        val c = simplify(wave, 1f)
        assertTrue("${c.knots.size}", c.knots.size in 2..7)
        assertEquals(wave.knots.first().p, c.knots.first().p)
        assertEquals(wave.knots.first().inHandle, c.knots.first().inHandle)
        assertEquals(wave.knots.last().outHandle, c.knots.last().outHandle)
        assertTrue(furthest(wave, c) < 1.2f && furthest(c, wave) < 1.2f)
    }

    @Test fun noToleranceOrTooFewPointsChangeNothing() {
        assertEquals(circle, simplify(circle, 0f))
        val triangle = polygon(3, 50f)
        assertEquals(triangle, simplify(triangle, 1000f))
        assertEquals(3, simplify(polygon(40, 50f), 1000f).knots.size)
    }

    @Test fun aPointThatMattersInOneShapeStaysInAll() {
        val flat = Contour(listOf(0f, 50f, 100f).map { Knot(Pt(it, 0f)) }, closed = false)
        val bent = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(50f, 40f)), Knot(Pt(100f, 0f))), closed = false)
        assertEquals(listOf(0, 1, 2), PathSimplify(listOf(flat, bent)).kept(1f))
        assertEquals(listOf(0, 2), PathSimplify(listOf(flat, flat)).kept(1f))
    }

    @Test fun repeatedPointsDoNotBreakIt() {
        val same = Contour(List(6) { Knot(Pt(5f, 5f)) }, closed = true)
        assertTrue(simplify(same, 1f).knots.all { it.p == Pt(5f, 5f) })
    }
}
