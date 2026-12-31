package app.absentmotion

import app.absentmotion.model.Contour
import app.absentmotion.model.Knot
import app.absentmotion.model.Pt
import app.absentmotion.model.allPoints
import app.absentmotion.model.reversedIndex
import app.absentmotion.model.signedArea
import app.absentmotion.model.withDirectionReversed
import app.absentmotion.model.withPointCurveToggled
import app.absentmotion.model.withPointRemoved
import app.absentmotion.model.withPointsMirrored
import app.absentmotion.model.withPointsMoved
import app.absentmotion.model.withPointsRemoved
import app.absentmotion.model.withPointsSharp
import app.absentmotion.model.withPointsSmoothed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PointGroupsTest {
    private val square = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(100f, 0f)), Knot(Pt(100f, 100f)), Knot(Pt(0f, 100f))), closed = true)
    private val line = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(50f, 40f), Pt(30f, 40f), Pt(70f, 40f)), Knot(Pt(100f, 0f))), closed = false)

    @Test fun movingSeveralPointsMovesTheirHandlesAndNothingElse() {
        val moved = listOf(square, line).withPointsMoved(mapOf(0 to setOf(1, 2), 1 to setOf(1)), Pt(5f, -3f))
        assertEquals(listOf(Pt(0f, 0f), Pt(105f, -3f), Pt(105f, 97f), Pt(0f, 100f)), moved[0].knots.map { it.p })
        assertEquals(Knot(Pt(55f, 37f), Pt(35f, 37f), Pt(75f, 37f)), moved[1].knots[1])
        assertEquals(line.knots[0], moved[1].knots[0])
    }

    @Test fun removingPointsOpensSmallPathsLikeRemovingThemOneByOne() {
        val one = listOf(square).withPointsRemoved(mapOf(0 to setOf(1))).single()
        assertEquals(square.withPointRemoved(1), one)
        assertTrue(one.closed)
        assertEquals(square.withPointRemoved(3).withPointRemoved(1), listOf(square).withPointsRemoved(mapOf(0 to setOf(1, 3))).single())
    }

    @Test fun removingAWholeContourDropsItButOneEmptyContourStays() {
        assertEquals(listOf(line), listOf(square, line).withPointsRemoved(mapOf(0 to square.allPoints())))
        assertEquals(listOf(Contour(emptyList(), closed = false)), listOf(square).withPointsRemoved(mapOf(0 to square.allPoints())))
    }

    @Test fun smoothingKeepsCurvesThatAreAlreadySmooth() {
        val smooth = listOf(square).withPointsSmoothed(mapOf(0 to square.allPoints())).single()
        assertTrue(smooth.knots.none { it.sharp })
        assertEquals(square.withPointCurveToggled(2).knots[2], smooth.knots[2])
        val open = listOf(line).withPointsSmoothed(mapOf(0 to line.allPoints())).single()
        assertEquals(line.knots[1], open.knots[1])
        assertNull(open.knots[0].inHandle)
        assertNotNull(open.knots[0].outHandle)
        assertNull(open.knots[2].outHandle)
        assertEquals(smooth, listOf(smooth).withPointsSmoothed(mapOf(0 to smooth.allPoints())).single())
    }

    @Test fun smoothingStraightensAKinkedPoint() {
        val kinked = line.copy(knots = line.knots.mapIndexed { i, k -> if (i == 1) k.copy(outHandle = Pt(50f, 10f)) else k })
        val k = listOf(kinked).withPointsSmoothed(mapOf(0 to setOf(1))).single().knots[1]
        assertEquals(k.p.y, k.inHandle!!.y, 1e-3f)
        assertEquals(k.p.y, k.outHandle!!.y, 1e-3f)
    }

    @Test fun sharpeningRemovesTheHandlesOfTheChosenPoints() {
        assertTrue(listOf(line).withPointsSharp(mapOf(0 to line.allPoints())).single().knots.all { it.sharp })
        assertEquals(line, listOf(line).withPointsSharp(mapOf(0 to setOf(0))).single())
    }

    @Test fun mirroringAContourKeepsItsPlaceAndTwoMirrorsRestoreIt() {
        val all = mapOf(0 to line.allPoints())
        val across = listOf(line).withPointsMirrored(all, horizontal = true).single()
        assertEquals(listOf(Pt(100f, 0f), Pt(50f, 40f), Pt(0f, 0f)), across.knots.map { it.p })
        assertEquals(Pt(70f, 40f), across.knots[1].inHandle)
        assertEquals(line, listOf(across).withPointsMirrored(all, horizontal = true).single())
        val down = listOf(square).withPointsMirrored(mapOf(0 to square.allPoints()), horizontal = false).single()
        assertEquals(listOf(Pt(0f, 100f), Pt(100f, 100f), Pt(100f, 0f), Pt(0f, 0f)), down.knots.map { it.p })
    }

    @Test fun mirroringChosenPointsUsesTheirOwnMiddle() {
        val part = listOf(square).withPointsMirrored(mapOf(0 to setOf(0, 1)), horizontal = true).single()
        assertEquals(listOf(Pt(100f, 0f), Pt(0f, 0f), Pt(100f, 100f), Pt(0f, 100f)), part.knots.map { it.p })
    }

    @Test fun reversingKeepsTheShapeAndTurnsTheDirection() {
        val back = square.withDirectionReversed()
        assertEquals(square.knots[0], back.knots[0])
        assertEquals(-square.signedArea(), back.signedArea(), 1e-3)
        assertEquals(square, back.withDirectionReversed())
        val open = line.withDirectionReversed()
        assertEquals(Knot(Pt(50f, 40f), Pt(70f, 40f), Pt(30f, 40f)), open.knots[1])
        assertFalse(open.closed)
        for (c in listOf(square, line)) for (i in c.knots.indices) assertEquals(c.knots[i].p, c.withDirectionReversed().knots[c.reversedIndex(i)].p)
    }
}
