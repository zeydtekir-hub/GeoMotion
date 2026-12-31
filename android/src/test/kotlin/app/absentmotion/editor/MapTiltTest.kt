package app.absentmotion.editor

import app.absentmotion.effects.EffectCatalog
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.ShapeOutlines
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.XmlNode
import app.absentmotion.model.effects
import app.absentmotion.model.cameraZoomOf
import app.absentmotion.model.floats
import app.absentmotion.model.keyframes
import app.absentmotion.model.valueAt
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MapTiltTest {
    private val assets = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets") }.first { File(it, "geo").exists() }
    private val catalog = EffectCatalog.parse { File(assets, "effects/$it").inputStream() }
    private val atlas = WorldAtlas.read(File(assets, "geo/countries.tsv").readText(), File(assets, "geo/countries.bin").readBytes(), 0)
    private val effects = TiltEffects(catalog.find("absent.backdrop")!!.instance(), catalog.find("absent.flip")!!.instance())
    private val names = TiltNames("Camera", "3D map", "Credit")
    private val beats = listOf(37, 74, 108, 145)

    private val native = ShapeOutlines.native

    @Before fun drawOutlines() {
        ShapeOutlines.native = { xml, _, _ -> Regex("""<path [^>]*?d="([^"]*)"""").find(xml)?.groupValues?.get(1) }
    }

    @After fun restoreOutlines() {
        ShapeOutlines.native = native
    }

    private fun world(width: Int = 2560, height: Int = 1440, picked: List<String> = listOf("AT", "TR")): Scene =
        Scene.create("World", width, height, 60, 0).withWorld(atlas, WorldFrame(WorldProjection.Robinson, width, height), WorldLook.Violet, picked.map { code -> atlas.countries.first { it.code == code } }, 0, 5, WorldNames("Ocean", "World") { it.name("en") })!!.first
    private fun Scene.tilted(chosen: Long? = null, timing: MapTiming = MapTiming(0, beats)) = with3dMap(chosen, timing, effects, names)!!
    private fun Scene.camera() = layers.single { it.kind == "camera" }
    private fun Scene.tilt() = layers.single { it.node["map3d"] == "tilt" }
    private fun Scene.value(layer: Layer, ref: PropRef, frame: Int) = layer.at(frameStart(frame), fps, drawn = true).let { floats(it.element(ref)!!.valueAt(it.t), FloatArray(3)) }

    @Test fun theCameraPullsBackAndJumpsOnTheBeats() {
        val scene = world().tilted().first
        val camera = scene.camera()
        val sizes = (0..144).map { abs(scene.value(camera, PropRef.Location, it)[2]) / cameraDistance(scene) }
        assertEquals(8, camera.element(PropRef.Location)!!.keyframes.size)
        assertTrue(sizes.zipWithNext().all { (a, b) -> b > a })
        for (beat in beats.dropLast(1)) assertTrue("$beat", sizes[beat] - sizes[beat - 1] > 5 * (sizes[beat - 1] - sizes[beat - 2]))
        assertEquals(1f, sizes.last(), 0.001f)
        assertEquals(MapTilt.TURN, scene.value(camera, PropRef.Rotation, 0)[0], 0.01f)
        assertEquals(0f, scene.value(camera, PropRef.Rotation, 144)[0], 0.01f)
    }

    private fun cameraDistance(scene: Scene) = cameraZoomOf(60f, max(scene.width, scene.height))

    @Test fun theTiltLiesOnTopWithKeyframesToMove() {
        val scene = world().tilted().first
        val tilt = scene.tilt()
        assertEquals(tilt.id, scene.layers.filter { it.kind != "camera" }.last().id)
        assertEquals("true", tilt.node["ignoreCamera"])
        assertEquals(listOf("absent.backdrop", "absent.flip"), tilt.effects.map { it["id"] })
        val flip = tilt.effects.last().children.associateBy { it["name"] }
        for (name in listOf("rotX", "scale", "position")) assertEquals(2, flip[name]!!.keyframes.size)
        assertEquals(34f, flip["rotX"]!!.valueAt(0f)!!.toFloat(), 0.001f)
        assertEquals(1.24f, flip["scale"]!!.valueAt(0f)!!.toFloat(), 0.02f)
        assertEquals("0", flip["shading"]!!["value"])
    }

    @Test fun theTiltedMapFillsTheFrame() {
        for ((width, height) in listOf(2560 to 1440, 1080 to 1920, 1440 to 1880, 1080 to 1080, 1920 to 816)) {
            val flip = world(width, height).tilted().first.tilt().effects.last().children.associateBy { it["name"] }
            fun value(name: String) = floats(flip[name]!!.valueAt(0f)!!, floatArrayOf(0f, 0f))
            val side = minOf(width, height).toFloat()
            val angle = Math.toRadians(value("rotX")[0].toDouble()).toFloat()
            val distance = max(2 + 40 * (1 - value("perspective")[0]).pow(3), hypot(width / side, height / side) + 0.5f)
            fun edge(y: Float): Pair<Float, Float> {
                val shrink = value("scale")[0] * distance / (distance - y * sin(angle))
                return width / side * shrink to y * cos(angle) * shrink * side / 2 + value("position")[1]
            }
            val (far, top) = edge(-height / side)
            val (near, bottom) = edge(height / side)
            assertTrue("$width $height", far >= width / side && near > far)
            assertTrue("$width $height $top $bottom", top <= -height / 2f && bottom >= height / 2f)
        }
    }

    @Test fun theFlightStartsAtTheChosenLand() {
        val before = world(picked = listOf("BR", "AT"))
        val brazil = before.layers.first { it.label == "Brazil" }
        val chosen = before.tilted(brazil.id).first.let { it.value(it.camera(), PropRef.Location, 0) }
        val last = before.tilted().first.let { it.value(it.camera(), PropRef.Location, 0) }
        assertTrue("${chosen[0]}", chosen[0] < last[0] && chosen[1] > last[1])
        assertTrue(abs(chosen[2]) > abs(last[2]))
    }

    @Test fun pressingAgainKeepsMovedKeyframes() {
        val (first, id) = world().tilted()
        val moved = first.update(id) { it.withElement(PropRef.Location, XmlNode("location", mapOf("value" to "1,2,-300"), it.element(PropRef.Location)!!.children)) }
        val (again, same) = moved.tilted(id)
        assertEquals(id, same)
        assertEquals(moved.layer(id)!!.node, again.layer(id)!!.node)
        assertEquals(first.layers.size, again.layers.size)
        again.tilt()
    }

    @Test fun shortLayersShortenTheFlight() {
        val before = world().let { scene -> scene.layers.fold(scene) { all, layer -> all.update(layer.id) { it.copy(node = it.node.with("endTime", "1500")) } } }
        val scene = before.tilted().first
        assertEquals(1500, scene.tilt().endTime)
        assertEquals(1f, abs(scene.value(scene.camera(), PropRef.Location, 89)[2]) / cameraDistance(scene), 0.001f)
        assertNull(before.with3dMap(null, MapTiming(85, listOf(120, 150, 180, 210)), effects, names))
        assertNull(Scene.create("Empty", 1080, 1920, 60, 0).with3dMap(null, MapTiming(0, beats), effects, names))
    }

    @Test fun mapPicturesHandOverBeforeTheyGetTooSmall() {
        fun picture(uri: String) = MediaDeclaration(XmlNode("media", mapOf("uri" to uri, "width" to "2304", "height" to "4096", "type" to "image/png")))
        val (scene) = Scene.create("Map", 1080, 1920, 60, 0).withFlyingMap(TiltPictures(listOf("a", "b", "c").map(::picture), picture("credit")), MapTiming(0, beats), effects, names, "Map", "Detail", 5)!!
        val maps = scene.layers.filter { it.kind == "shape" }.take(3)
        assertEquals(MapTilt.REACHES, maps.map { it.scale[0] })
        for (frame in 0..144) {
            val seen = abs(scene.value(scene.camera(), PropRef.Location, frame)[2]) / cameraDistance(scene)
            val reach = maps.filter { it.at(scene.frameStart(frame), scene.fps, drawn = true).opacity > 0.99f }.minOf { it.scale[0] }
            assertTrue("$frame", reach >= minOf(seen * 1.05f, 1.1f))
        }
        val credit = scene.layers.first { it.label == "Credit" }
        assertEquals("true", credit.node["ignoreCamera"])
        assertTrue(scene.layers.indexOfFirst { it.id == credit.id } > scene.layers.indexOfFirst { it.id == scene.tilt().id })
        assertNotNull(Scene.parse(scene.toXml()).tilt())
        assertEquals(scene.layers.map { it.node }, Scene.parse(scene.toXml()).layers.map { it.node })
    }
}
