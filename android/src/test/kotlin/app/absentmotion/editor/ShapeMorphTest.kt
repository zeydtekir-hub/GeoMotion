package app.absentmotion.editor

import app.absentmotion.R
import app.absentmotion.model.Contour
import app.absentmotion.model.Pt
import app.absentmotion.model.Scene
import app.absentmotion.model.ShapeKey
import app.absentmotion.model.ShapeOutlines
import app.absentmotion.model.XmlNode
import app.absentmotion.model.contours
import app.absentmotion.model.isShapeAnimated
import app.absentmotion.model.parseSvgPath
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.signedArea
import app.absentmotion.model.withShapeKeys
import app.absentmotion.sceneOf
import app.absentmotion.shapeNode
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

class ShapeMorphTest {
    private val outline = ShapeOutlines.native

    @After fun giveBack() { ShapeOutlines.native = outline }

    private fun useTheHostEngine() {
        Assume.assumeTrue("build it with tools/pivot.sh --lib", PivotEngine.loaded)
        ShapeOutlines.native = { scene, t, rounded -> PivotEngine.nativeShapeOutline(scene, t, rounded) }
    }

    private fun place(x: Float, y: Float, scale: Float = 1f, turn: Float = 0f) = XmlNode("transform", children = listOf(
        XmlNode("location", mapOf("value" to "$x,$y,0")), XmlNode("scale", mapOf("value" to "$scale,$scale")), XmlNode("rotation", mapOf("value" to "$turn")),
    ))

    private fun path(id: Long, d: String, at: XmlNode, parent: Long? = null) =
        shapeNode(id = id, parent = parent, end = 4000, attrs = mapOf("fillType" to "color"), children = listOf(at, XmlNode("path", mapOf("d" to d))))

    private val square = "M -50 -50 L 50 -50 L 50 50 L -50 50 Z"
    private val triangle = "M 0 -60 L 60 60 L -60 60 Z"
    private val drop = "M 0 -70 C 40 -20, 60 10, 0 60 C -60 10, -40 -20, 0 -70 Z"
    private val scene = sceneOf(path(1, square, place(120f, 120f, 1.5f, 20f)), path(2, triangle, place(280f, 260f, 0.8f, -30f)), path(3, drop, place(90f, 300f)))
    private fun wish(target: Long, frames: Int = 30, travels: Boolean = true, hides: Boolean = false) = MorphWish(target, frames, travels, hides)
    private fun Scene.morphed(target: Long, frame: Int, frames: Int = 30, travels: Boolean = true) =
        withShapeMorph(1, wish(target, frames, travels), frame).also { assertEquals(0, it.problem) }.scene!!

    private fun Scene.shape(id: Long, frame: Int): List<Contour> {
        val at = frameStart(frame)
        return layerAt(id, at, drawn = true)!!.contours!!.mapped(worldMatrix(id, at)!!)
    }

    private fun Contour.line(): List<Pt> = knots.indices.flatMap { i ->
        val a = knots[i]
        val b = knots[(i + 1) % knots.size]
        val c1 = a.outHandle ?: a.p
        val c2 = b.inHandle ?: b.p
        (0 until 40).map { k ->
            val t = k / 40f
            val u = 1 - t
            a.p * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + b.p * (t * t * t)
        }
    }

    private fun Pt.awayFrom(line: List<Pt>): Float = line.indices.minOf { i ->
        val a = line[i]
        val way = line[(i + 1) % line.size] - a
        val square = way.x * way.x + way.y * way.y
        val t = if (square > 0) (((x - a.x) * way.x + (y - a.y) * way.y) / square).coerceIn(0f, 1f) else 0f
        distanceTo(a + way * t)
    }

    private fun same(expected: List<Contour>, actual: List<Contour>, slack: Float) {
        val seen = actual.filter { abs(it.signedArea()) > 0.05 }
        assertEquals(expected.size, seen.size)
        val a = expected.flatMap { it.line() }
        for (e in expected) {
            val near = seen.minBy { s -> e.line().maxOf { it.awayFrom(s.line()) } }
            val off = maxOf(e.line().maxOf { it.awayFrom(near.line()) }, near.line().maxOf { it.awayFrom(e.line()) })
            assertTrue("off by $off of ${a.size}", off < slack)
        }
    }

    @Test fun aShapeBecomesTheOtherOneWhereItIs() {
        val made = scene.morphed(2, 15)
        same(scene.shape(1, 0), made.shape(1, 0), 0.05f)
        same(scene.shape(1, 0), made.shape(1, 15), 0.05f)
        same(scene.shape(2, 45), made.shape(1, 45), 0.05f)
        assertEquals(listOf(15, 45), made.layer(1)!!.let { l -> l.shapeKeys.map { made.frameAt(l.timeOf(it.t)) } })
        same(scene.shape(3, 45), scene.morphed(3, 15).shape(1, 45), 0.3f)
    }

    @Test fun withoutTravellingTheShapeStaysWhereItWas() {
        fun List<Contour>.middle() = flatMap { it.line() }.let { p -> Pt((p.minOf { it.x } + p.maxOf { it.x }) / 2, (p.minOf { it.y } + p.maxOf { it.y }) / 2) }
        val made = scene.morphed(2, 0, travels = false)
        assertTrue(made.shape(1, 30).middle().distanceTo(Pt(120f, 120f)) < 0.5f)
        assertEquals(scene.shape(2, 0).sumOf { abs(it.signedArea()) }, made.shape(1, 30).sumOf { abs(it.signedArea()) }, 2.0)
    }

    @Test fun parentsAndMovementCount() {
        val moving = XmlNode("transform", children = listOf(XmlNode("location", children = listOf(
            XmlNode("kf", mapOf("t" to "0", "v" to "0,0,0")), XmlNode("kf", mapOf("t" to "1", "v" to "80,40,0")),
        ))))
        val nested = sceneOf(shapeNode("nullobj", id = 9, end = 4000, children = listOf(place(200f, 150f, 1.4f, 35f))), path(1, square, moving, parent = 9), path(2, triangle, place(100f, 280f)))
        val made = nested.morphed(2, 10, 60)
        same(nested.shape(1, 10), made.shape(1, 10), 0.05f)
        same(nested.shape(2, 70), made.shape(1, 70), 0.05f)
    }

    @Test fun aSecondTargetLeavesTheFirstMorphAsItWas() {
        val first = scene.morphed(2, 10, 20)
        val made = first.morphed(3, 50, 25)
        for (frame in listOf(0, 10, 14, 20, 27, 30, 40, 50)) same(first.shape(1, frame), made.shape(1, frame), 0.05f)
        same(scene.shape(3, 75), made.shape(1, 75), 0.3f)
        same(scene.shape(3, 75), made.shape(1, 110), 0.3f)
        val layer = made.layer(1)!!
        assertEquals(listOf(10, 30, 50, 75), layer.shapeKeys.map { made.frameAt(layer.timeOf(it.t)) })
        for (key in layer.shapeKeys) assertEquals(layer.shapeKeys[0].contours.map { it.knots.size }, key.contours.map { it.knots.size })
    }

    @Test fun aTargetOnTheLastKeyframeNeedsNoPauseAndLongChainsStaySmall() {
        val back = scene.morphed(2, 0, 20).morphed(3, 20, 20)
        assertEquals(3, back.layer(1)!!.shapeKeys.size)
        var now = scene
        for (step in 0 until 5) now = now.morphed(if (step % 2 == 0) 3 else 2, step * 20, 20)
        assertEquals(6, now.layer(1)!!.shapeKeys.size)
        same(scene.shape(3, 100), now.shape(1, 100), 0.3f)
        assertTrue("${now.layer(1)!!.contours!![0].knots.size}", now.layer(1)!!.contours!![0].knots.size < 600)
    }

    @Test fun curvesOfExistingKeyframesStayExact() {
        val a = parseSvgPath(drop).single()
        val b = a.copy(knots = a.knots.mapIndexed { i, k -> k.movedBy(Pt(if (i == 0) 60f else -20f, 15f)) })
        val animated = scene.update(1) { it.withShapeKeys(listOf(ShapeKey(0f, listOf(a)), ShapeKey(0.25f, listOf(b), "cubicBezier 0.42 0.0 0.58 1.0"))) }
        val made = animated.morphed(2, 40, 30)
        for (frame in listOf(0, 7, 15, 22, 30, 40)) same(animated.shape(1, frame), made.shape(1, frame), 0.1f)
        same(scene.shape(2, 70), made.shape(1, 70), 0.05f)
    }

    @Test fun ringsAppearAndDisappearAlongTheChain() {
        useTheHostEngine()
        val ring = "M -60 -60 L 60 -60 L 60 60 L -60 60 Z M -25 -25 L -25 25 L 25 25 L 25 -25 Z"
        val two = "M -80 -30 L -20 -30 L -20 30 L -80 30 Z M 20 -20 L 60 -20 L 60 20 L 20 20 Z"
        val start = sceneOf(path(1, square, place(200f, 200f)), path(2, ring, place(150f, 200f)), path(3, two, place(250f, 200f)))
        val first = start.morphed(2, 0, 30)
        val second = first.morphed(3, 30, 30)
        val third = second.morphed(2, 60, 30)
        for (frame in listOf(0, 10, 30)) assertEquals(first.shape(1, frame).sumOf { it.signedArea() }, third.shape(1, frame).sumOf { it.signedArea() }, 1.0)
        same(start.shape(2, 30), third.shape(1, 30), 0.1f)
        same(start.shape(3, 60), third.shape(1, 60), 0.1f)
        same(start.shape(2, 90), third.shape(1, 90), 0.1f)
        assertTrue("${third.shape(1, 0).size}", third.shape(1, 0).size <= 4)
        assertDrawnAlike(first, second, listOf(0, 10, 20, 30))
        assertDrawnAlike(second, third, listOf(40, 50, 60))
    }

    private fun assertDrawnAlike(a: Scene, b: Scene, frames: List<Int>) {
        for (frame in frames) {
            val (one, other) = listOf(a, b).map { PivotEngine.nativeDrawn(Scene(it.node.copy(children = it.node.children.take(1))).toXml(), it.frameStart(frame).toDouble())!! }
            assertTrue(one.any { it.toInt() != 0 })
            val worst = one.indices.maxOf { abs((one[it].toInt() and 255) - (other[it].toInt() and 255)) }
            assertTrue("frame $frame differs by $worst", worst <= 24)
        }
    }

    @Test fun starsAndRoundedShapesMorphAsTheyLook() {
        useTheHostEngine()
        fun shape(id: Long, s: String, at: XmlNode, vararg props: Pair<String, String>) = shapeNode(id = id, end = 4000, attrs = mapOf("s" to s, "fillType" to "color"),
            children = listOf(at) + props.map { (n, v) -> XmlNode("property", mapOf("name" to n, "type" to if (',' in v) "vec2" else "float", "value" to v)) })
        val mixed = sceneOf(shape(1, ".star", place(130f, 130f), "outerRadius" to "90", "innerRadius" to "40"), shape(2, ".circle", place(280f, 280f), "size" to "80,80", "radius" to "80"),
            shape(3, ".rect", place(200f, 200f), "size" to "70,50", "cornerRadius" to "20"))
        val made = mixed.morphed(2, 0, 30).morphed(3, 30, 30)
        assertEquals("", made.layer(1)!!.shape)
        for ((id, frame) in listOf(1L to 0, 2L to 30, 3L to 60)) {
            val whole = parseSvgPath(ShapeOutlines.drawn(mixed.layerAt(id, 0)!!)!!).mapped(mixed.worldMatrix(id, 0)!!)
            same(whole, made.shape(1, frame), 0.3f)
        }
    }

    @Test fun savingLoadingAndUndo() {
        val made = scene.morphed(2, 0).morphed(3, 40)
        val back = Scene.parse(made.toXml())
        assertEquals(made.layers.map { it.node }, back.layers.map { it.node })
        assertEquals(made.shape(1, 55), back.shape(1, 55))
        var now = scene
        val history = EditHistory({ now }) { next, _ -> now = next }
        history.edit(null, scene.morphed(2, 0))
        history.edit(null, now.morphed(3, 40))
        history.undo()
        assertEquals(2, now.layer(1)!!.shapeKeys.size)
        history.undo()
        assertEquals(scene.node, now.node)
        assertFalse(now.layer(1)!!.isShapeAnimated)
    }

    @Test fun theTargetCanBeHiddenAndTheEndOfTheLayerIsKept() {
        val made = scene.withShapeMorph(1, wish(2, frames = 9999, hides = true), 60).scene!!
        assertTrue(made.layer(2)!!.hidden)
        val layer = made.layer(1)!!
        assertEquals(scene.lastShownFrame(4000), made.frameAt(layer.timeOf(layer.shapeKeys.last().t)))
        val locked = scene.update(2) { it.withLock("all") }
        assertEquals(locked.layer(2)!!.node, locked.withShapeMorph(1, wish(2, hides = true), 0).scene!!.layer(2)!!.node)
    }

    @Test fun whatCannotMorphIsExplained() {
        fun Scene.problem(frame: Int, target: Long = 2) = withShapeMorph(1, wish(target), frame).also { assertNull(it.scene) }.problem
        assertEquals(R.string.morph_no_time, scene.problem(scene.lastShownFrame(4000)))
        assertEquals(R.string.morph_later, scene.morphed(3, 10).problem(20))
        val open = sceneOf(path(1, square, place(0f, 0f)), path(2, "M 0 0 L 50 0 L 50 50", place(0f, 0f)))
        assertEquals(R.string.morph_open, open.problem(0))
        assertEquals(R.string.morph_failed, scene.problem(0, target = 77))
        assertEquals(R.string.morph_failed, scene.update(1) { it.withLock("all") }.problem(0))
        val round = scene.morphed(3, 0).update(1) { it.withProp("roundCorners", "float", 12f) }
        assertEquals(R.string.morph_rounded, round.problem(60))
        assertEquals(listOf(2L, 3L), scene.morphTargets(1).map { it.id })
        assertEquals(0, scene.morphRoom(1, 5000))
    }
}
