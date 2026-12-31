package app.absentmotion.editor

import app.absentmotion.model.Layer
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.strokeDashes
import app.absentmotion.model.takesDashes
import app.absentmotion.model.withStrokeEnabled
import app.absentmotion.model.withStrokeLine
import app.absentmotion.shapeLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeDashesTest {
    private val dash = PropRef(PropRef.Kind.Child, "path-stroke/dash")
    private val offset = PropRef(PropRef.Kind.Child, "path-stroke/dash-offset")
    private val old = """<scene width="100" height="100" fps="30" totalTime="2000">""" +
        """<shape id="1" startTime="0" endTime="2000" s=".rect"><path-stroke cap="butt" join="miter" kept="yes"><color value="#ff000000"/><size value="10.000000"/><later value="1"/></path-stroke></shape></scene>"""

    private fun Scene.changed(change: (Layer) -> Layer) = Scene(node.copy(children = node.children.map { if (it["id"] == "1") change(Layer(it)).node else it }))

    @Test fun projectsWithoutDashesStaySolidAndAreSavedUnchanged() {
        val scene = Scene.parse(old)
        assertEquals("solid", scene.layer(1)!!.strokeDashes.line)
        assertFalse(scene.layer(1)!!.strokeDashes.gapped)
        assertEquals(scene.layer(1)!!.node, Scene.parse(scene.toXml()).layer(1)!!.node)
        val stroke = scene.layer(1)!!.node.child("path-stroke")!!
        assertNull(stroke["line"])
        assertEquals(listOf("color", "size", "later"), stroke.children.map { it.name })
    }

    @Test fun lengthsStartFromTheStrokeWidthAndSurviveSaving() {
        val scene = Scene.parse(old).changed { it.withStrokeLine("dashed") }
        val loaded = Scene.parse(scene.toXml()).layer(1)!!
        assertEquals("dashed", loaded.strokeDashes.line)
        assertEquals(listOf(40f, 30f, 0f), loaded.strokeDashes.let { listOf(it.dash, it.gap, it.offset) })
        assertEquals("yes", loaded.node.child("path-stroke")!!["kept"])
        assertEquals("1", loaded.node.child("path-stroke")!!.child("later")!!["value"])
        assertEquals(15f, Scene.parse(old).layer(1)!!.withStrokeLine("dotted").strokeDashes.gap, 0f)
    }

    @Test fun solidAgainKeepsTheChosenLengthsForLater() {
        val dashed = shapeLayer().withStrokeEnabled(true).withStrokeLine("dashed").withValue(dash, "55")
        val solid = dashed.withStrokeLine("solid")
        assertFalse(solid.strokeDashes.gapped)
        assertNull(solid.node.child("path-stroke")!!["line"])
        assertEquals(55f, solid.withStrokeLine("dashed").strokeDashes.dash, 0f)
    }

    @Test fun theOffsetMarchesBetweenKeyframesAndTheyAreSaved() {
        val start = shapeLayer().withStrokeEnabled(true).withStrokeLine("dashed").withKeyframeToggled(offset, "0")
        val keyed = start.copy(t = 1f, snap = 1f..1f).withValue(offset, "120")
        assertEquals(listOf(0f, 1f), keyed.keyframes(offset).map { it.t })
        val loaded = Scene.parse(Scene.parse(old).changed { Layer(keyed.node) }.toXml()).layer(1)!!
        assertEquals(60f, loaded.copy(t = 0.5f, snap = 0.5f..0.5f).strokeDashes.offset, 0.01f)
        assertEquals(120f, loaded.copy(t = 1f, snap = 1f..1f).strokeDashes.offset, 0f)
    }

    @Test fun oneUndoTakesTheDashesAway() {
        var scene = Scene.parse(old)
        val first = scene
        val history = EditHistory({ scene }) { next, _ -> scene = next }
        history.edit(null, scene.changed { it.withStrokeLine("dotted") })
        assertEquals("dotted", scene.layer(1)!!.strokeDashes.line)
        assertEquals(first.node, history.undo()!!.node)
        assertEquals("dotted", history.redo()!!.layer(1)!!.strokeDashes.line)
    }

    @Test fun onlyShapesAndTextWithAStrokeTakeDashes() {
        assertEquals(listOf(true, true, false, false), listOf("shape", "text", "embedScene", "drawing").map { shapeLayer(it).takesDashes })
        val bare = shapeLayer()
        assertSame(bare, bare.withStrokeLine("dashed"))
        assertEquals("solid", bare.withStrokeEnabled(true).withStrokeLine("wavy").strokeDashes.line)
        assertTrue(bare.withStrokeEnabled(true).withStrokeLine("dotted").strokeDashes.gapped)
    }
}
