package app.absentmotion.editor

import app.absentmotion.model.Contour
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.contours
import app.absentmotion.model.isShapeAnimated
import app.absentmotion.model.parseSvgPath
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.signedArea
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphActionsTest {
    private val folder = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo") }.first { it.exists() }
    private val atlas = WorldAtlas.read(File(folder, "countries.tsv").readText(), File(folder, "countries.bin").readBytes())
    private val frame = WorldFrame(WorldProjection.Robinson, 2560, 1440)
    private fun country(code: String) = atlas.countries.first { it.code == code }
    private val made = Scene.create("Morph", 2560, 1440, 60, 0)
        .withWorld(atlas, frame, WorldLook.Violet, listOf(country("AT")), 0, 5, WorldNames("Ocean", "World") { it.name("de") })!!
    private val scene = made.first
    private val id = made.second
    private fun target(travels: Boolean) = atlas.morphTarget(country("AT"), country("TR"), frame, travels)!!
    private fun Scene.shapeAt(frame: Int) = layerAt(id, frameStart(frame), drawn = true)!!.contours!!
    private fun List<Contour>.middle() = maxBy { abs(it.signedArea()) }.knots.map { it.p.x }.let { (it.min() + it.max()) / 2 }

    @Test fun theMorphIsTwoOrdinaryPathKeyframes() {
        val morphed = scene.withMorph(id, target(false), 30, 90, "cubicBezier 0.42 0.0 0.58 1.0")!!
        val layer = morphed.layer(id)!!
        assertTrue(layer.isShapeAnimated)
        assertEquals(listOf(30, 90), layer.shapeKeys.map { morphed.frameAt(layer.timeOf(it.t)) })
        assertEquals(listOf(null, "cubicBezier 0.42 0.0 0.58 1.0"), layer.shapeKeys.map { it.e })
        assertEquals("evenodd", layer.node.child("path")!!["fillRule"])
        assertEquals(scene.layer(id)!!.node.children.filter { it.name != "path" }, layer.node.children.filter { it.name != "path" })
        val before = scene.shapeAt(0).sumOf { abs(it.signedArea()) }
        val after = target(false).sumOf { abs(parseSvgPath("M" + it.toList().chunked(2).joinToString("L") { p -> "${p[0]},${p[1]}" } + "Z").single().signedArea()) }
        for (at in listOf(0, 30)) assertEquals(before, morphed.shapeAt(at).sumOf { abs(it.signedArea()) }, before * 0.005)
        for (at in listOf(90, 200)) assertEquals(after, morphed.shapeAt(at).sumOf { abs(it.signedArea()) }, after * 0.005)
        assertTrue(morphed.shapeAt(60).sumOf { abs(it.signedArea()) } in before * 1.2..after * 0.95)
    }

    @Test fun savingAndLoadingKeepsTheMorph() {
        val morphed = scene.withMorph(id, target(true), 0, 120)!!
        val text = morphed.toXml()
        val back = Scene.parse(text)
        assertEquals(morphed.layers.map { it.node }, back.layers.map { it.node })
        assertEquals(morphed.shapeAt(60), back.shapeAt(60))
        assertTrue("${text.length - scene.toXml().length}", text.length - scene.toXml().length < 400_000)
    }

    @Test fun travellingMovesTheCountryToItsPlaceOnTheMap() {
        val still = scene.withMorph(id, target(false), 0, 60)!!
        val moving = scene.withMorph(id, target(true), 0, 60)!!
        val way = frame.x(35.0, 39.0) - frame.x(13.3, 47.6)
        assertEquals(0f, still.shapeAt(60).middle(), 12f)
        assertEquals(way, moving.shapeAt(60).middle(), 12f)
        val original = scene.shapeAt(0)
        for (first in listOf(still.shapeAt(0), moving.shapeAt(0))) {
            val shown = first.filter { abs(it.signedArea()) > 0.01f }
            assertEquals(original.size, shown.size)
            assertEquals(original.sumOf { abs(it.signedArea()) }, shown.sumOf { abs(it.signedArea()) }, 1.0)
            val corners = shown.flatMap { c -> c.knots.map { it.p } }
            val farthest = original.flatMap { c -> c.knots.map { it.p } }.maxOf { p -> corners.minOf { it.distanceTo(p) } }
            println("first frame is off by $farthest pixels")
            assertTrue("$farthest", farthest < 0.5f)
        }
    }

    @Test fun twoPickedCountriesBecomeOneChangingLayer() {
        val names = WorldNames("Ocean", "World") { it.name("de") }
        val (scene, id) = Scene.create("Morph", 2560, 1440, 60, 0).withWorldMorph(atlas, frame, WorldLook.Violet, listOf(country("AT"), country("TR")), 0, 2, names)!!
        val layer = scene.layer(id)!!
        assertEquals(listOf("Ocean", "World", "Österreich → Türkei"), scene.layers.map { it.label })
        assertEquals(listOf(23, 95), layer.shapeKeys.map { scene.frameAt(layer.timeOf(it.t)) })
        assertNull(Scene.create("Morph", 2560, 1440, 60, 0).withWorldMorph(atlas, frame, WorldLook.Violet, listOf(country("AT")), 0, 2, names))
    }

    @Test fun undoBringsTheStillShapeBack() {
        var now = scene
        val history = EditHistory({ now }) { next, _ -> now = next }
        history.edit(null, scene.withMorph(id, target(false), 0, 60)!!)
        assertTrue(now.layer(id)!!.isShapeAnimated)
        history.undo()
        assertEquals(scene.node, now.node)
        history.redo()
        assertTrue(now.layer(id)!!.isShapeAnimated)
    }

    @Test fun layersThatCannotMorphAreLeftAlone() {
        val ocean = scene.layers.first().id
        assertNull(scene.withMorph(ocean, target(false), 0, 60))
        assertNull(scene.withMorph(id, target(false), 60, 60))
        assertNull(scene.withMorph(id, emptyList(), 0, 60))
        assertNull(scene.withMorph(-1, target(false), 0, 60))
        assertNull(scene.update(id) { it.withLock("all") }.withMorph(id, target(false), 0, 60))
        val morphed = scene.withMorph(id, target(false), 0, 60)!!
        assertNull(morphed.withMorph(id, target(false), 30, 120))
        assertEquals(3, morphed.withMorph(id, target(true), 60, 120)!!.layer(id)!!.shapeKeys.size)
        assertFalse(scene.layer(id)!!.isShapeAnimated)
    }
}
