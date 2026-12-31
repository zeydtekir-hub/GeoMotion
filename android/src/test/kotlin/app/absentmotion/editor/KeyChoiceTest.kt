package app.absentmotion.editor

import app.absentmotion.model.Contour
import app.absentmotion.model.Easing
import app.absentmotion.model.HoldEasing
import app.absentmotion.model.Knot
import app.absentmotion.model.PropRef
import app.absentmotion.model.Pt
import app.absentmotion.model.Scene
import app.absentmotion.model.ShapeKey
import app.absentmotion.model.XmlNode
import app.absentmotion.model.keyframes
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.withShapeKeys
import app.absentmotion.sceneOf
import app.absentmotion.shapeLayer
import app.absentmotion.shapeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyChoiceTest {
    private val curve = Easing("cubicBezier", listOf(0.8f, 0f, 0.1f, 1f))

    private fun keyed(name: String, vararg keys: Triple<Float, String, String?>) =
        XmlNode(name, children = keys.map { (t, v, e) -> XmlNode("kf", linkedMapOf("t" to "$t", "v" to v) + (e?.let { mapOf("e" to it) } ?: emptyMap())) })

    private fun four(name: String, value: (Int) -> String) = keyed(name, *Array(4) { Triple(it / 4f, value(it), null) })

    private fun layer(id: Long) = shapeNode(id = id, children = listOf(
        XmlNode("transform", children = listOf(four("location") { "${it * 10},0,0" }, four("rotation") { "${it * 30}" }))))

    private fun Scene.easings(id: Long, ref: PropRef) = layer(id)!!.keyframes(ref).map { it.e }

    @Test fun oneCopiedCurveLandsOnTenKeyframesOfSeveralPropertiesAndLayers() {
        val scene = sceneOf(layer(1), layer(2))
        val picks = scene.layers.flatMap { it.keyRows() }.flatMap { it.picks }.filter { it.index > 0 }.take(10).toSet()
        assertEquals(10, picks.size)
        val done = scene.withCurveOn(picks, curve)
        var set = 0
        for (before in scene.layers) for (row in before.keyRows()) {
            val now = done.layer(before.id)!!.keyframes(row.ref)
            assertEquals(before.keyframes(row.ref).map { it.t to it.v }, now.map { it.t to it.v })
            for ((i, key) in now.withIndex()) {
                val picked = KeyPick(before.id, row.ref, i) in picks
                assertEquals(if (picked) curve.toString() else null, key.e)
                if (picked) set++
            }
        }
        assertEquals(10, set)
    }

    @Test fun theFirstKeyframeTakesNoCurveAndLinearClearsOne() {
        val scene = sceneOf(layer(1))
        val row = scene.layers[0].keyRows().first { it.ref == PropRef.Location }
        val done = scene.withCurveOn(row.picks.toSet(), curve)
        assertEquals(listOf(null, curve.toString(), curve.toString(), curve.toString()), done.easings(1, PropRef.Location))
        assertEquals(List(4) { null }, done.withCurveOn(row.picks.toSet(), Easing.Linear).easings(1, PropRef.Location))
        assertEquals(List(4) { null }, done.easings(1, PropRef.Rotation))
    }

    @Test fun aCurveAlsoLandsOnShapeKeyframes() {
        fun shape(x: Float) = listOf(Contour(listOf(Knot(Pt(0f, 0f)), Knot(Pt(x, 0f)), Knot(Pt(x, x))), true))
        val drawn = shapeLayer(children = listOf(XmlNode("path"))).withShapeKeys(listOf(ShapeKey(0f, shape(10f)), ShapeKey(0.5f, shape(20f)), ShapeKey(1f, shape(30f))))
        val scene = sceneOf(drawn.node)
        val row = scene.layers[0].keyRows().single()
        val done = scene.withCurveOn(row.picks.toSet(), curve).layers[0].shapeKeys
        assertEquals(scene.layers[0].shapeKeys.map { it.contours }, done.map { it.contours })
        assertEquals(curve.toString(), done[1].e)
        assertEquals(curve.toString(), done[2].e)
    }

    @Test fun turningKeyframesMirrorsTimesValuesAndCurvesAndUndoesItself() {
        val scene = sceneOf(shapeNode(children = listOf(XmlNode("transform", children = listOf(
            keyed("rotation", Triple(0f, "0", null), Triple(0.2f, "10", curve.toString()), Triple(0.6f, "90", null), Triple(1f, "5", null)))))))
        val picks = (0..2).map { KeyPick(1, PropRef.Rotation, it) }.toSet()
        val turned = scene.withPicksReversed(picks).layers[0].keyframes(PropRef.Rotation)
        assertEquals(listOf("90", "10", "0", "5"), turned.map { it.v })
        assertEquals(listOf(0f, 0.4f, 0.6f, 1f), turned.map { Math.round(it.t * 1000) / 1000f })
        assertNull(turned[1].e)
        assertEquals(Easing("cubicBezier", listOf(0.9f, 0f, 0.2f, 1f)).toString(), Easing.parse(turned[2].e).let { e -> e.copy(p = e.p.map { Math.round(it * 1000) / 1000f }) }.toString())
        val back = scene.withPicksReversed(picks).withPicksReversed(picks).layers[0].keyframes(PropRef.Rotation)
        assertEquals(scene.layers[0].keyframes(PropRef.Rotation).map { it.v }, back.map { it.v })
    }

    @Test fun stretchingPushesLaterKeyframesAndStaysInsideTheLayer() {
        val scene = sceneOf(shapeNode(children = listOf(XmlNode("transform", children = listOf(
            keyed("rotation", Triple(0f, "0", null), Triple(0.2f, "10", HoldEasing), Triple(0.4f, "90", null)))))))
        fun times(factor: Float) = scene.withPicksStretched((0..1).map { KeyPick(1, PropRef.Rotation, it) }.toSet(), factor).layers[0].keyframes(PropRef.Rotation).map { Math.round(it.t * 1000) / 1000f }
        assertEquals(listOf(0f, 0.4f, 0.6f), times(2f))
        assertEquals(listOf(0f, 0.1f, 0.3f), times(0.5f))
        assertEquals(listOf(0f, 0.8f, 1f), times(50f))
    }
}
