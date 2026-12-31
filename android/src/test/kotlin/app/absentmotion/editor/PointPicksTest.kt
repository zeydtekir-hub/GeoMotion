package app.absentmotion.editor

import app.absentmotion.model.Contour
import app.absentmotion.model.Handle
import app.absentmotion.model.Knot
import app.absentmotion.model.POINT_EDIT
import app.absentmotion.model.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PointPicksTest {
    private fun row(n: Int) = Contour(List(n) { Knot(Pt(it.toFloat(), 0f)) }, closed = false)
    private val shape = listOf(row(3), row(2))
    private val mode = PointMode(1, created = false, vector = false)

    @Test fun tappingAddsAndRemovesPointsInAnyContour() {
        val picks = PointPicks().toggled(shape, 0, 1).toggled(shape, 1, 0).toggled(shape, 0, 2).toggled(shape, 0, 1)
        assertEquals(mapOf(0 to setOf(2), 1 to setOf(0)), picks.points)
        assertTrue(picks.toggled(shape, 0, 2).toggled(shape, 1, 0).points.isEmpty())
    }

    @Test fun aWholeContourIsPickedAndReleased() {
        val all = PointPicks().toggled(shape, 1, 1).toggledContour(shape, 0)
        assertEquals(mapOf(0 to setOf(0, 1, 2), 1 to setOf(1)), all.points)
        assertEquals(mapOf(1 to setOf(1)), all.toggledContour(shape, 0).points)
    }

    @Test fun picksAreForgottenWhenThePointsNoLongerMatch() {
        val picks = PointPicks().toggled(shape, 0, 2)
        assertEquals(mapOf(0 to setOf(2)), picks.held(shape + Contour(emptyList(), closed = false)))
        assertTrue(picks.held(listOf(row(4), row(2))).isEmpty())
        assertEquals(mapOf(0 to setOf(3)), picks.toggled(listOf(row(4), row(2)), 0, 3).points)
    }

    @Test fun withoutMultiSelectTheModeBehavesAsBefore() {
        mode.point = 1
        mode.picks = PointPicks().toggled(shape, 0, 2)
        assertEquals(POINT_EDIT or (1 shl 4) or Handle.Main.ordinal, mode.handlesCode)
        assertEquals(0, mode.pickCount(shape))
        assertEquals(mapOf(0 to setOf(0, 1, 2)), mode.targets(shape))
    }

    @Test fun multiSelectActsOnThePicksOrTheWholeContour() {
        mode.multi = true
        mode.picks = PointPicks().toggled(shape, 0, 2)
        assertTrue(mode.isPicked(shape, 0, 2))
        assertFalse(mode.isPicked(shape, 0, 1))
        assertEquals(mapOf(0 to setOf(2)), mode.targets(shape))
        assertTrue(mode.picksAreSharp(shape))
        assertFalse(mode.holdsWholeContour(shape))
        mode.picks = PointPicks()
        assertEquals(mapOf(0 to setOf(0, 1, 2)), mode.targets(shape))
        mode.leaveMulti()
        assertFalse(mode.multi)
    }
}
