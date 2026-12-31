package app.absentmotion.editor

import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.sceneOf
import app.absentmotion.shapeNode
import org.junit.Assert.assertEquals
import org.junit.Assume
import org.junit.Before
import org.junit.Test

class ParentInheritanceEngineTest {
    @Before fun needsTheHostEngine() = Assume.assumeTrue("build it with tools/pivot.sh --lib", PivotEngine.loaded)

    private fun prop(name: String, vararg keys: String) =
        if (keys.size == 1) XmlNode(name, mapOf("value" to keys[0]))
        else XmlNode(name, children = keys.mapIndexed { i, v -> XmlNode("kf", linkedMapOf("t" to "${i / (keys.size - 1f)}", "v" to v)) })

    private fun square(id: Long, inherit: String?, vararg transform: XmlNode, parent: Long? = null) =
        shapeNode(id = id, end = 1000, parent = parent, attrs = linkedMapOf("s" to ".rect", "fillType" to "color", "fillColor" to "#ffffffff") + (inherit?.let { mapOf("inherit" to it) } ?: emptyMap()),
            children = listOf(XmlNode("transform", children = transform.toList()), XmlNode("property", linkedMapOf("name" to "size", "type" to "vec2", "value" to "120,120"))))

    private val channels = listOf(null, "none", "position", "rotation", "scale", "opacity", "position scale", "position rotation", "rotation scale opacity", "position rotation scale opacity")

    private fun scene(inherit: String?, tilt: String = "0,0"): Scene = sceneOf(
        square(1, null, prop("location", "120,140,0", "220,180,60"), prop("rotation", "10", "80"), prop("scale", "1,1", "1.6,0.7"), prop("tilt", tilt), prop("opacity", "1", "0.2")),
        square(2, inherit, prop("location", "30,-20,10"), prop("rotation", "15"), prop("scale", "0.8,1.1"), prop("opacity", "0.9", "0.5"), parent = 1),
        square(3, inherit, prop("location", "10,25,0"), prop("rotation", "-5"), prop("scale", "1.2,1.2"), prop("opacity", "0.8"), parent = 2),
    )

    private fun seen(m: FloatArray, x: Float, y: Float, row: Int): Float = (m[3 * row] * x + m[3 * row + 1] * y + m[3 * row + 2]) / (m[6] * x + m[7] * y + m[8])

    @Test fun theEngineAndTheEditorAgreeOnEveryChoice() {
        val times = listOf(0, 250, 500, 900)
        for (inherit in channels) {
            val scene = scene(inherit)
            for (id in listOf(2L, 3L)) for (ms in times) {
                val m = PivotEngine.nativePlaces(scene.toXml(), longArrayOf(id), doubleArrayOf(ms.toDouble()))!!
                val p = scene.place(scene.layer(id)!!, ms)
                val expected = listOf("x" to p.x, "y" to p.y, "z" to p.z, "sx" to p.sx, "sy" to p.sy, "rotation" to p.rot)
                val actual = listOf(m[9], m[10], m[11], m[14], m[15], m[16])
                for (i in expected.indices) assertEquals("$inherit layer $id at $ms ${expected[i].first}", expected[i].second, actual[i], 0.05f)
            }
        }
    }

    @Test fun nothingJumpsInTheEngineWhenAChannelIsSwitched() {
        for (from in channels) for (part in Inheritance.Part.entries) {
            val scene = scene(from, "20,0")
            val child = scene.layer(2)!!
            val switched = scene.update(2) { scene.rebased(child, 1, 500, child.inheritance.toggled(part))!! }
            val before = PivotEngine.nativePlaces(scene.toXml(), longArrayOf(2), doubleArrayOf(500.0))!!
            val after = PivotEngine.nativePlaces(switched.toXml(), longArrayOf(2), doubleArrayOf(500.0))!!
            for ((x, y) in listOf(0f to 0f, 60f to 0f, 0f to 60f, -60f to -60f)) for (row in 0..1) assertEquals("$from $part", seen(before, x, y, row), seen(after, x, y, row), 0.05f)
        }
    }

    @Test fun theEngineFadesTheChildAsTheEditorSays() {
        for (inherit in channels) {
            val whole = scene(inherit)
            val alone = whole.update(1) { it.copy(node = it.node.with("hidden", "true")) }.update(3) { it.copy(node = it.node.with("hidden", "true")) }
            for (ms in listOf(0, 250, 500, 900)) {
                val strongest = PivotEngine.nativeDrawn(alone.toXml(), ms.toDouble())!!.maxOf { it.toInt() and 255 }
                assertEquals("$inherit at $ms", whole.shownOpacity(whole.layer(2)!!, ms) * 255f, strongest.toFloat(), 1.5f)
            }
        }
    }
}
