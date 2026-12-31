package app.absentmotion.editor

import app.absentmotion.R
import app.absentmotion.model.Layer
import app.absentmotion.model.Pt
import app.absentmotion.model.Scene
import app.absentmotion.model.ShapeOutlines
import app.absentmotion.model.XmlNode
import app.absentmotion.model.contours
import app.absentmotion.model.signedArea
import app.absentmotion.sceneOf
import app.absentmotion.shapeNode
import kotlin.math.PI
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test

class CombineActionsTest {
    private val outline = ShapeOutlines.native
    private val combine = ShapeOutlines.combine

    @Before fun useTheHostEngine() {
        Assume.assumeTrue("build it with tools/pivot.sh --lib", PivotEngine.loaded)
        ShapeOutlines.native = { scene, t, rounded -> PivotEngine.nativeShapeOutline(scene, t, rounded) }
        ShapeOutlines.combine = { a, b, how -> PivotEngine.nativeCombineOutlines(a, b, how) }
    }

    @After fun giveBack() {
        ShapeOutlines.native = outline
        ShapeOutlines.combine = combine
    }

    private fun place(x: Float, y: Float, scale: Float = 1f, turn: Float = 0f, vararg more: XmlNode) = XmlNode("transform", children = listOf(
        XmlNode("location", mapOf("value" to "$x,$y,0")), XmlNode("scale", mapOf("value" to "$scale,$scale")), XmlNode("rotation", mapOf("value" to "$turn")),
    ) + more)

    private fun size(w: Float, h: Float) = XmlNode("property", mapOf("name" to "size", "type" to "vec2", "value" to "$w,$h"))
    private fun box(id: Long, transform: XmlNode, half: Float = 50f, parent: Long? = null, color: String = "#ff00ff00") = shapeNode(
        id = id, parent = parent, attrs = mapOf("s" to ".rect", "fillType" to "color"),
        children = listOf(transform, XmlNode("fillColor", mapOf("value" to color)), size(half, half)),
    )

    private fun Scene.made(how: ShapeCombine, vararg ids: Long = longArrayOf(1, 2), at: Int = 0) = combined(ids.toSet(), how, at).also { assertEquals(0, it.problem) }.scene!!

    private fun Scene.covers(id: Long, points: List<Pt>, at: Int = 0): List<Boolean> {
        val back = worldMatrix(id, at)!!.inverted()!!
        val layer = layerAt(id, at)!!
        val own = points.map(back::map)
        val xml = XmlNode("scene", mapOf("width" to "1", "height" to "1"), listOf(layer.node)).toXml()
        return PivotEngine.nativeShapeHits(xml, layer.t, own.flatMap { listOf(it.x, it.y) }.toFloatArray())!!.toList()
    }

    private val grid = (0..39).flatMap { y -> (0..39).map { x -> Pt(x * 10 + 4.3f, y * 10 + 3.7f) } }

    private fun Scene.offTheEdges(at: Int): List<Pt> {
        val around = listOf(Pt(0f, 0f), Pt(0.5f, 0f), Pt(-0.5f, 0f), Pt(0f, 0.5f), Pt(0f, -0.5f)).map { by -> listOf(1L, 2L).map { covers(it, grid.map { p -> p + by }, at) } }
        return grid.filterIndexed { i, _ -> around.map { layers -> layers.map { it[i] } }.distinct().size == 1 }.also { assertTrue("${it.size}", it.size > 1400) }
    }

    private fun check(scene: Scene, at: Int = 0) {
        val points = scene.offTheEdges(at)
        val a = scene.covers(1, points, at)
        val b = scene.covers(2, points, at)
        val rules = mapOf<ShapeCombine, (Boolean, Boolean) -> Boolean>(
            ShapeCombine.Unite to { x, y -> x || y }, ShapeCombine.Subtract to { x, y -> x && !y },
            ShapeCombine.Intersect to { x, y -> x && y }, ShapeCombine.Exclude to { x, y -> x != y },
        )
        for ((how, rule) in rules) {
            val made = scene.made(how, at = at)
            assertEquals(listOf(1L), made.layers.map { it.id }.filter { it < 3 })
            val seen = made.covers(1, points, at)
            assertEquals("$how", emptyList<Pt>(), points.filterIndexed { i, _ -> rule(a[i], b[i]) != seen[i] })
        }
    }

    @Test fun theFourWaysOnTheScreen() = check(sceneOf(box(1, place(180f, 180f)), box(2, place(220f, 210f))))

    @Test fun turnedAndScaledLayersKeepTheirPlace() = check(sceneOf(box(1, place(180f, 190f, 0.5f, 30f), 180f), box(2, place(230f, 210f, 2f, -20f), 30f)))

    @Test fun parentsCount() = check(sceneOf(
        shapeNode("nullobj", id = 9, children = listOf(place(200f, 200f, 1.5f, 25f))),
        box(1, place(-20f, 0f), parent = 9), box(2, place(40f, 10f, 0.8f, 45f), 60f, parent = 9),
    ))

    @Test fun aMovingLayerIsCombinedWhereItIsAtThePlayhead() {
        val moving = XmlNode("transform", children = listOf(XmlNode("location", children = listOf(
            XmlNode("kf", mapOf("t" to "0", "v" to "0,0,0")), XmlNode("kf", mapOf("t" to "1", "v" to "400,400,0")),
        ))))
        check(sceneOf(box(1, place(180f, 210f)), box(2, moving)), at = 1000)
    }

    @Test fun starsAndCirclesWorkToo() {
        val star = shapeNode(id = 2, attrs = mapOf("s" to ".star", "fillType" to "color"), children = listOf(place(230f, 200f)) +
            listOf("pointCount" to "5", "outerRadius" to "90", "innerRadius" to "40").map { (n, v) -> XmlNode("property", mapOf("name" to n, "type" to "float", "value" to v)) })
        val circle = shapeNode(id = 1, attrs = mapOf("s" to ".circle", "fillType" to "color"), children = listOf(place(170f, 200f), XmlNode("property", mapOf("name" to "radius", "type" to "float", "value" to "60"))))
        check(sceneOf(circle, star))
        check(sceneOf(circle, shapeNode(id = 2, attrs = mapOf("outlineShape" to "gear", "fillType" to "color"), children = listOf(place(220f, 220f), size(80f, 80f)))))
    }

    @Test fun roundedCornersAreCombinedAsTheyLook() {
        val round = XmlNode("property", mapOf("name" to "roundCorners", "type" to "float", "value" to "40"))
        val path = shapeNode(id = 1, attrs = mapOf("fillType" to "color"), children = listOf(place(180f, 180f), XmlNode("path", mapOf("d" to "M -80 -80 L 80 -80 L 80 80 L -80 80 Z")), round))
        val scene = sceneOf(path, box(2, place(245f, 245f), 30f))
        check(scene)
        assertTrue(scene.made(ShapeCombine.Unite).layer(1)!!.node.children.none { it.name == "property" })
    }

    @Test fun theLowestLayerGivesTheLookAndTheRestIsOneOrdinaryPath() {
        val scene = sceneOf(box(1, place(180f, 180f), color = "#ff112233"), box(5, place(50f, 50f)), box(2, place(200f, 200f)), box(3, place(220f, 220f)))
        val made = scene.made(ShapeCombine.Unite, 3, 2, 1)
        assertEquals(listOf(1L, 5L), made.layers.map { it.id })
        val layer = made.layer(1)!!
        assertEquals("", layer.shape)
        assertEquals("#ff112233", layer.node.child("fillColor")!!["value"])
        assertEquals(scene.layer(1)!!.node.child("transform"), layer.node.child("transform"))
        assertEquals(1, layer.contours!!.size)
        assertEquals(17200.0, abs(layer.contours!!.single().signedArea()), 1.0)
        assertEquals(made.layer(1)!!.node, Scene.parse(made.toXml()).layer(1)!!.node)
    }

    @Test fun aHoleStaysAHole() {
        val made = sceneOf(box(1, place(200f, 200f), 100f), box(2, place(200f, 200f), 40f)).made(ShapeCombine.Subtract)
        assertEquals(listOf(false, true), made.layer(1)!!.contours!!.map { it.exclude })
        assertEquals(listOf(false, true), made.covers(1, listOf(Pt(200f, 200f), Pt(120f, 200f))))
    }

    @Test fun childrenAndABaseHangingOnAnUpperLayerStayInPlace() {
        val scene = sceneOf(box(1, place(-20f, 0f), parent = 2), box(2, place(200f, 200f, 1.5f, 30f)), box(4, place(60f, 0f), 20f, parent = 2))
        val made = scene.made(ShapeCombine.Unite)
        val before = scene.covers(1, grid).zip(scene.covers(2, grid)) { a, b -> a || b }
        assertEquals(before, made.covers(1, grid))
        assertNull(made.layer(1)!!.node["parent"])
        assertEquals(scene.covers(4, grid), made.covers(4, grid))
    }

    @Test fun nothingLeftIsSaidAndChangesNothing() {
        val apart = sceneOf(box(1, place(100f, 100f)), box(2, place(300f, 300f)))
        val none = apart.combined(setOf(1, 2), ShapeCombine.Intersect, 0)
        assertNull(none.scene)
        assertEquals(R.string.combine_nothing, none.problem)
        val covered = sceneOf(box(1, place(200f, 200f), 40f), box(2, place(200f, 200f), 50f))
        assertEquals(R.string.combine_nothing, covered.combined(setOf(1, 2), ShapeCombine.Subtract, 0).problem)
        assertEquals(R.string.combine_nothing, covered.update(2) { Layer(box(2, place(200f, 200f), 40f)) }.combined(setOf(1, 2), ShapeCombine.Exclude, 0).problem)
    }

    @Test fun whatCannotBeCombinedIsRefused() {
        val scene = sceneOf(box(1, place(100f, 100f)), box(2, place(120f, 120f)), shapeNode("text", id = 3))
        assertEquals(R.string.combine_two, scene.combined(setOf(1), ShapeCombine.Unite, 0).problem)
        assertEquals(R.string.combine_two, scene.combined(setOf(1, 3), ShapeCombine.Unite, 0).problem)
        assertEquals(R.string.combine_two, scene.update(2) { it.withLock("all") }.combined(setOf(1, 2), ShapeCombine.Unite, 0).problem)
        assertEquals(R.string.combine_failed, scene.update(1) { it.withTransform("scale", 0f, 0f) }.combined(setOf(1, 2), ShapeCombine.Unite, 0).problem)
    }

    @Test fun oneUndoBringsBothBack() {
        val scene = sceneOf(box(1, place(180f, 180f)), box(2, place(200f, 200f)))
        var now = scene
        val history = EditHistory({ now }) { next, _ -> now = next }
        history.edit(null, scene.made(ShapeCombine.Unite))
        assertEquals(1, now.layers.size)
        history.undo()
        assertEquals(scene.node, now.node)
        assertFalse(history.canUndo)
        history.redo()
        assertEquals(1, now.layers.size)
    }

    @Test fun aCircleStaysRound() {
        val circle = shapeNode(id = 1, attrs = mapOf("s" to ".circle", "fillType" to "color"), children = listOf(place(200f, 200f), XmlNode("property", mapOf("name" to "radius", "type" to "float", "value" to "100"))))
        val whole = sceneOf(circle, box(2, place(200f, 200f), 10f)).made(ShapeCombine.Unite).layer(1)!!.contours!!
        assertEquals(PI * 10000, whole.sumOf { abs(it.signedArea()) }, 100.0)
        assertTrue(whole.single().knots.any { it.outHandle != null })
    }
}
