package app.absentmotion.editor

import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.effects
import app.absentmotion.model.floats
import app.absentmotion.model.appliesToChildren
import app.absentmotion.model.valueAt
import app.absentmotion.sceneOf
import app.absentmotion.shapeNode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapMoveTest {
    private val names = MapNames("Map", "Close-up", "Credit", "Camera")
    private fun picture(uri: String, width: Int, height: Int) = MediaDeclaration(XmlNode("media", mapOf("uri" to uri, "width" to "$width", "height" to "$height", "type" to "image/png")))
    private fun pictures(scene: Scene) = MapPictures(picture("file:/wide.jpg", scene.width * 2, scene.height * 2), picture("file:/near.jpg", scene.width * 2, scene.height * 2), picture("file:/credit.png", scene.width, scene.height))
    private fun moving(before: Scene = sceneOf(shapeNode(id = 1)), start: Int = 0, bpm: Int = 87): Triple<Scene, Long, List<Int>> {
        val beats = MapMove.countedBeats(before, start, bpm)
        val (scene, id) = before.withMovingMap(pictures(before), start, beats, names)!!
        return Triple(scene, id, beats)
    }
    private fun Scene.value(layer: Layer, ref: PropRef, frame: Int) = layer.at(frameStart(frame), fps, drawn = true).let { floats(it.element(ref)!!.valueAt(it.t), floatArrayOf(0f, 0f)) }
    private fun Layer.effectOf(id: String) = effects.first { it["id"] == id }

    @Test fun theMapsHangOnTheCameraAndTheCreditDoesNot() {
        val (scene, id, beats) = moving(start = 10)
        val (camera, wide, near, credit) = scene.layers.drop(1)
        assertEquals(id, camera.id)
        assertEquals("nullobj", camera.kind)
        assertEquals(listOf("$id", "$id", null), listOf(wide, near, credit).map { it.node["parent"] })
        for (layer in scene.layers.drop(1)) {
            assertEquals(scene.frameStart(10), layer.startTime)
            assertEquals(beats.last() - 1, scene.frameAt(layer.endTime))
        }
        assertEquals(3, scene.media.size)
        assertTrue(camera.effectOf("absent.exposure").appliesToChildren)
        assertTrue(listOf(wide, near).all { it.effectOf("absent.motionblur").children.isNotEmpty() })
    }

    @Test fun theCameraPullsBackEvenlyAndJumpsOnEveryBeat() {
        val (scene, id, beats) = moving()
        val camera = scene.layer(id)!!
        val sizes = (0 until beats.last()).map { scene.value(camera, PropRef.Scale, it)[0] }
        val steps = sizes.zipWithNext { a, b -> b / a }
        val jumps = beats.dropLast(1).map { it - 1 }
        val calm = steps.filterIndexed { i, _ -> i !in jumps }
        assertTrue("${calm.min()} ${calm.max()}", calm.max() - calm.min() < 0.002f && calm.max() < 1f)
        for (jump in jumps) assertEquals(MapMove.JUMP, steps[jump], 0.001f)
        assertEquals(1f, sizes.first(), 0.0001f)
        assertEquals(1 / MapMove.farthest, scene.value(camera, PropRef.Scale, beats.last())[0], 0.001f)
    }

    @Test fun shakeBlurAndFlashOnlyLastAroundTheCut() {
        val (scene, id, beats) = moving()
        fun strength(layer: Layer, effect: String, name: String, frame: Int) = layer.at(scene.frameStart(frame), scene.fps, drawn = true).let { at ->
            at.effectOf(effect).children.first { it["name"] == name }.valueAt(at.t)!!.toFloat()
        }
        val camera = scene.layer(id)!!
        for ((layer, effect, name) in listOf(Triple(camera, "absent.autoshake", "magnitude"), Triple(camera, "absent.exposure", "stops"), Triple(scene.layers[2], "absent.motionblur", "tune"))) {
            assertTrue(strength(layer, effect, name, 0) > 0.5f)
            for (frame in beats[0]..beats[2]) assertEquals(0f, strength(layer, effect, name, frame), 0f)
            assertTrue(strength(layer, effect, name, beats.last() - 1) > 0f)
        }
    }

    @Test fun thePictureAlwaysCoversTheFrame() {
        for ((width, height) in listOf(1080 to 1920, 1920 to 1080, 1080 to 1080, 2560 to 1080)) {
            val empty = sceneOf(shapeNode(id = 1)).let { Scene(it.node.with("width", "$width").with("height", "$height")) }
            val (scene, id, beats) = moving(empty)
            val camera = scene.layer(id)!!
            val (wide, near) = scene.layers.drop(2)
            for (frame in 0 until beats.last()) {
                val size = scene.value(camera, PropRef.Scale, frame)[0]
                val turn = Math.toRadians(abs(scene.value(camera, PropRef.Rotation, frame)[0]).toDouble())
                val shake = camera.at(scene.frameStart(frame), scene.fps, drawn = true).let { at -> at.effectOf("absent.autoshake").children.first { it["name"] == "magnitude" }.valueAt(at.t)!!.toFloat() }
                val across = width / 2 * cos(turn) + height / 2 * sin(turn) + shake
                val down = height / 2 * cos(turn) + width / 2 * sin(turn) + shake
                val seen = if (scene.value(near, PropRef.Opacity, frame)[0] > 0f) listOf(wide, near) else listOf(wide)
                for (layer in seen) {
                    val reach = layer.scale[0] * size
                    assertTrue("$width x $height ${layer.label} $frame", reach * width / 2 >= across && reach * height / 2 >= down)
                }
            }
        }
    }

    @Test fun everySecondMapTurnsTheOtherWay() {
        val (first, a, beats) = moving()
        val (second, b, _) = moving(first, beats.last())
        fun turn(id: Long) = second.layer(id)!!.element(PropRef.Rotation)!!.valueAt(0f)!!.toFloat()
        assertEquals(-turn(a), turn(b), 0.0001f)
    }

    @Test fun beatMarksSetTheTempo() {
        val marks = listOf(500, 600, 1000, 1500, 2000, 2500).map { XmlNode("bookmark", mapOf("t" to "$it")) }
        val scene = sceneOf(shapeNode(id = 1)).let { Scene(it.node.copy(children = it.node.children + marks)) }
        assertEquals(listOf(500, 1000, 1500, 2000).map(scene::frameAt), MapMove.markedBeats(scene, 0))
        assertNull(MapMove.markedBeats(scene, scene.frameAt(1500)))
    }

    @Test fun everyTempoGivesAscendingBeats() {
        val scene = sceneOf(shapeNode(id = 1))
        for (bpm in MapMove.SLOWEST..MapMove.FASTEST) {
            val beats = MapMove.countedBeats(scene, 7, bpm)
            assertEquals(beats.sorted().distinct(), beats)
            assertTrue(scene.withMovingMap(pictures(scene), 7, beats, names) != null)
        }
    }
}
