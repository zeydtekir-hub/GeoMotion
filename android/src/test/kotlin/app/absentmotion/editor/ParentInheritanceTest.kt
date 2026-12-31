package app.absentmotion.editor

import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.keyframes
import app.absentmotion.sceneOf
import app.absentmotion.shapeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentInheritanceTest {
    private fun prop(name: String, value: String) = XmlNode(name, mapOf("value" to value))

    private fun layer(id: Long, location: String, rotation: String = "0", scale: String = "1,1", opacity: String = "1", parent: Long? = null, inherit: String? = null) =
        shapeNode(id = id, end = 1000, parent = parent, attrs = inherit?.let { mapOf("inherit" to it) } ?: emptyMap(),
            children = listOf(XmlNode("transform", children = listOf(prop("location", location), prop("rotation", rotation), prop("scale", scale), prop("opacity", opacity)))))

    private val every = Inheritance.Part.entries.indices.fold(listOf(Inheritance(false, false, false, false))) { all, i -> all.flatMap { listOf(it, it.toggled(Inheritance.Part.entries[i])) } }

    private fun Scene.with(changed: app.absentmotion.model.Layer) = update(changed.id) { changed }

    private fun Scene.shown(id: Long): FloatArray = layer(id)!!.let { l ->
        val p = place(l, 0)
        floatArrayOf(p.x, p.y, p.sx, p.sy, p.rot, p.z, shownOpacity(l, 0))
    }

    private fun same(what: String, a: FloatArray, b: FloatArray) = a.indices.forEach { assertEquals("$what [$it]", a[it], b[it], 2e-2f) }

    private val loose = sceneOf(layer(1, "300,310,5", "35", "1.5,0.8", "0.5"), layer(2, "120,80,9", "12", "2,1", "0.8"))

    @Test fun theTextOfTheChannelsSurvivesAndTheDefaultWritesNothing() {
        assertNull(Inheritance().text())
        for (inherit in every) assertEquals(inherit, Inheritance.parse(inherit.text()))
        assertEquals(16, every.toSet().size)
    }

    @Test fun nothingJumpsWhenLinkingSwitchingChannelsAndUnlinking() {
        val before = loose.shown(2)
        for (from in every) for (to in every) {
            val linked = loose.with(loose.rebased(loose.layer(2)!!, 1, 0, from)!!)
            same("link $from", before, linked.shown(2))
            val switched = linked.with(linked.rebased(linked.layer(2)!!, 1, 0, to)!!)
            assertEquals(to, switched.layer(2)!!.inheritance)
            same("switch $from to $to", before, switched.shown(2))
            val free = switched.with(switched.rebased(switched.layer(2)!!, null, 0)!!)
            same("unlink $to", before, free.shown(2))
            assertNull(free.layer(2)!!.node["inherit"])
            assertNull(free.layer(2)!!.node["inheritOpacityFrom"])
        }
    }

    @Test fun onlyTheChosenChannelsFollowTheParent() {
        val moved = layer(1, "340,350,25", "80", "3,1.6", "0.25")
        for (inherit in every) {
            val linked = loose.with(loose.rebased(loose.layer(2)!!, 1, 0, inherit)!!)
            val before = linked.shown(2)
            val after = linked.update(1) { app.absentmotion.model.Layer(moved) }.shown(2)
            assertEquals("$inherit x", inherit.position, kotlin.math.abs(after[0] - before[0]) > 1f)
            assertEquals("$inherit z", inherit.position, kotlin.math.abs(after[5] - before[5]) > 1f)
            assertEquals("$inherit scale", if (inherit.scale) before[2] * 2 else before[2], after[2], 1e-2f)
            assertEquals("$inherit rotation", if (inherit.rotation) before[4] + 45 else before[4], after[4], 1e-2f)
            assertEquals("$inherit opacity", if (inherit.opacity) before[6] / 2 else before[6], after[6], 1e-3f)
        }
    }

    @Test fun opacityRunsThroughAChainOfParents() {
        val scene = sceneOf(layer(1, "0,0,0", opacity = "0.5"), layer(2, "0,0,0", opacity = "0.5", parent = 1, inherit = "opacity"), layer(3, "0,0,0", opacity = "0.8", parent = 2, inherit = "opacity"))
        assertEquals(0.2f, scene.shownOpacity(scene.layer(3)!!, 0), 1e-5f)
    }

    @Test fun removingAFadingParentKeepsTheFade() {
        val fade = XmlNode("opacity", children = listOf(XmlNode("kf", linkedMapOf("t" to "0", "v" to "1")), XmlNode("kf", linkedMapOf("t" to "1", "v" to "0"))))
        val parent = shapeNode(id = 1, end = 1000, children = listOf(XmlNode("transform", children = listOf(prop("location", "0,0,0"), fade))))
        val scene = sceneOf(parent, layer(2, "10,0,0", opacity = "0.8", parent = 1, inherit = "position rotation scale opacity"))
        val child = scene.layer(2)!!
        val free = child.copy(node = scene.fadeBaked(child, child.node).unlinked())
        assertTrue(free.keyframes(PropRef.Opacity).size > 1)
        for (ms in listOf(0, 250, 500, 900)) assertEquals("$ms", scene.shownOpacity(child, ms), free.at(ms, 30).opacity, 0.02f)
    }

    @Test fun circlesAreFoundAtAnyDepth() {
        val chain = (1L..100L).map { layer(it, "0,0,0", parent = if (it == 1L) null else it - 1) }
        val scene = sceneOf(*chain.toTypedArray())
        assertTrue(scene.hangsOn(100, 1))
        assertFalse(scene.hangsOn(1, 100))
        val broken = sceneOf(layer(1, "0,0,0", parent = 2), layer(2, "0,0,0", parent = 1))
        assertFalse(broken.hangsOn(1, 3))
    }
}
