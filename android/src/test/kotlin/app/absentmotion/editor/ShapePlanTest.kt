package app.absentmotion.editor

import app.absentmotion.model.Contour
import app.absentmotion.model.Knot
import app.absentmotion.model.Layer
import app.absentmotion.model.Pt
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.allPoints
import app.absentmotion.model.contours
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.withContours
import app.absentmotion.model.withContoursAt
import app.absentmotion.model.withDirectionReversed
import app.absentmotion.model.withEveryShape
import app.absentmotion.model.withPointsRemoved
import app.absentmotion.model.withShapeKeyToggled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShapePlanTest {
    private val square = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(100f, 0f)), Knot(Pt(100f, 100f)), Knot(Pt(0f, 100f))), closed = true)
    private val wide = Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(200f, 0f), Pt(200f, -30f), Pt(200f, 30f)), Knot(Pt(200f, 100f)), Knot(Pt(0f, 100f))), closed = true)
    private val still = Layer(XmlNode("shape", linkedMapOf("id" to "1", "startTime" to "0", "endTime" to "1000"))).withContours(listOf(square))

    private fun Layer.at(time: Float) = copy(t = time, snap = time - 0.01f..time + 0.01f)

    private val moving = still.at(0.2f).withShapeKeyToggled().at(0.6f).withContoursAt(listOf(wide))

    private fun scene(layer: Layer) = Scene(XmlNode("scene", linkedMapOf("width" to "1920", "height" to "1080"), listOf(layer.node)))

    private class Editing(var scene: Scene) {
        val history = EditHistory({ scene }) { next, _ -> scene = next }
        val shape get() = scene.layer(1)!!.contours!!
        fun edit(key: Any? = null, change: (Layer) -> Layer) = history.edit(key, scene.update(1, change = change))
    }

    @Test fun aSliderDragStartsFromTheOriginalEveryTimeAndIsOneUndoStep() {
        val editing = Editing(scene(still))
        val plan = ShapePlan(still, Shaping.Round, mapOf(0 to setOf(1)))
        for (amount in listOf(0.1f, 0.5f, 0.9f, 0.2f)) editing.edit("point-shape") { plan.shaped(it, amount) }
        editing.history.endGesture()
        assertEquals(5, editing.shape.single().knots.size)
        assertEquals(Pt(100f - plan.strength(0.2f), 0f), editing.shape.single().knots[1].p)
        editing.edit("point-shape") { plan.shaped(it, 0.4f) }
        editing.history.endGesture()
        assertEquals(5, editing.shape.single().knots.size)
        editing.history.undo()
        assertEquals(Pt(100f - plan.strength(0.2f), 0f), editing.shape.single().knots[1].p)
        editing.history.undo()
        assertEquals(listOf(square), editing.shape)
        assertNull(editing.history.undo())
        editing.history.redo()
        assertEquals(5, editing.shape.single().knots.size)
    }

    @Test fun goingBackToZeroRestoresThePathExactly() {
        for (layer in listOf(still, moving)) for (kind in Shaping.entries) {
            val plan = ShapePlan(layer, kind, mapOf(0 to square.allPoints()))
            assertEquals(layer.node, plan.shaped(plan.shaped(layer, 0.7f), 0f).node)
        }
    }

    @Test fun roundingReachesEveryShapeKeyframe() {
        val plan = ShapePlan(moving, Shaping.Round, mapOf(0 to square.allPoints()))
        val shaped = plan.shaped(moving, 0.3f)
        assertEquals(listOf(0.2f, 0.6f), shaped.shapeKeys.map { it.t })
        assertEquals(1, shaped.shapeKeys.map { it.contours.single().knots.size }.distinct().size)
        assertTrue(shaped.shapeKeys[0].contours.single().knots.size > 4)
        assertEquals(shaped.shapeKeys[0].contours.single().knots.size, shaped.at(0.4f).contours!!.single().knots.size)
        assertEquals(200f, shaped.shapeKeys[1].contours.single().knots.maxOf { it.p.x }, 0.01f)
    }

    @Test fun simplifyingAnAnimatedPathKeepsTheSamePointsInEveryShape() {
        val dense = Contour(List(9) { Knot(Pt(it * 10f, 0f)) }, closed = false)
        val bent = Contour(List(9) { Knot(Pt(it * 10f, if (it == 4) 50f else 0f)) }, closed = false)
        val layer = still.withContours(listOf(dense)).at(0.2f).withShapeKeyToggled().at(0.6f).withContoursAt(listOf(bent))
        val plan = ShapePlan(layer, Shaping.Simplify, mapOf(0 to dense.allPoints()))
        val shaped = plan.shaped(layer, 0.4f)
        assertEquals(listOf(0f, 30f, 40f, 50f, 80f), shaped.shapeKeys[0].contours.single().knots.map { it.p.x })
        assertEquals(listOf(0f, 30f, 40f, 50f, 80f), shaped.shapeKeys[1].contours.single().knots.map { it.p.x })
        assertEquals(2, plan.indexOf(0, 4, 0.4f))
        assertEquals(1, plan.indexOf(0, 3, 0.4f))
        assertEquals(mapOf(0 to setOf(2, 4)), plan.picksAfter(mapOf(0 to setOf(4, 6, 8)), 0.4f))
    }

    @Test fun picksFollowRoundedCorners() {
        val plan = ShapePlan(still, Shaping.Round, mapOf(0 to setOf(1, 2)))
        assertEquals(mapOf(0 to setOf(1, 2, 3, 4)), plan.picksAfter(mapOf(0 to setOf(1, 2)), 0.5f))
        assertEquals(mapOf(0 to setOf(1, 2)), plan.picksAfter(mapOf(0 to setOf(1, 2)), 0f))
        assertEquals(5, plan.indexOf(0, 3, 0.5f))
    }

    @Test fun otherContoursStayUntouched() {
        val layer = still.withContours(listOf(square, square.copy(exclude = true)))
        val shaped = ShapePlan(layer, Shaping.Round, mapOf(1 to setOf(0))).shaped(layer, 1f).contours!!
        assertEquals(square, shaped[0])
        assertEquals(5, shaped[1].knots.size)
        assertTrue(shaped[1].exclude)
    }

    @Test fun nothingToRoundOrSimplifyHasNoRange() {
        assertEquals(0f, ShapePlan(still, Shaping.Round, emptyMap()).limit, 0f)
        val triangle = still.withContours(listOf(Contour(square.knots.take(3), closed = true)))
        assertEquals(0f, ShapePlan(triangle, Shaping.Simplify, mapOf(0 to setOf(0, 1, 2))).limit, 0f)
    }

    @Test fun deletingSeveralPointsAndReversingAreOneUndoStepEach() {
        val editing = Editing(scene(moving))
        val before = editing.scene.layer(1)!!.shapeKeys
        editing.edit { l -> l.withEveryShape { it.withPointsRemoved(mapOf(0 to setOf(0, 3))) } }
        assertEquals(listOf(2, 2), editing.scene.layer(1)!!.shapeKeys.map { it.contours.single().knots.size })
        editing.edit { l -> l.withEveryShape { list -> list.map { it.withDirectionReversed() } } }
        assertEquals(listOf(Pt(100f, 100f), Pt(100f, 0f)), editing.scene.layer(1)!!.shapeKeys[0].contours.single().knots.map { it.p })
        editing.history.undo()
        editing.history.undo()
        assertEquals(before, editing.scene.layer(1)!!.shapeKeys)
        assertFalse(editing.history.canUndo)
    }
}
