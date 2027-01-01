package app.absentmotion.editor

import app.absentmotion.effects.EffectCatalog
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.XmlNode
import app.absentmotion.model.effects
import app.absentmotion.model.floats
import app.absentmotion.model.valueAt
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.tan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLandsTest {
    private val assets = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets") }.first { File(it, "geo").exists() }
    private val atlas = WorldAtlas.read(File(assets, "geo/countries.tsv").readText(), File(assets, "geo/countries.bin").readBytes(), 0)
    private val catalog = EffectCatalog.parse { File(assets, "effects/$it").inputStream() }
    private val effects = TiltEffects(catalog.find("absent.backdrop")!!.instance(), catalog.find("absent.flip")!!.instance())
    private val beats = listOf(37, 74, 108, 145)

    private fun picture(uri: String, width: Int = 2304, height: Int = 4096) = MediaDeclaration(XmlNode("media", mapOf("uri" to uri, "width" to "$width", "height" to "$height", "type" to "image/png")))
    private fun country(code: String) = atlas.countries.first { it.code == code }
    private fun across(lon: Double) = (lon + 180) / 360
    private fun down(lat: Double) = 0.5 - ln(tan(PI / 4 + lat * PI / 360)) / (2 * PI)
    private fun lands(codes: List<String>, x: Double, y: Double, width: Double, height: Double) =
        MapLands(atlas, codes.map { MapLand(country(it), FlagPicture(picture("file:/$it.png", 600, 400), "Flag")) }, x, y, width, height) { it.name("en") }
    private fun around(codes: List<String>, scene: Scene, width: Double = 0.1): MapLands {
        val height = width * scene.height / scene.width
        return lands(codes, across(13.3) - width / 2, down(47.6) - height / 2, width, height)
    }
    private fun empty(width: Int = 1080, height: Int = 1920) = Scene.create("Map", width, height, 60, 0)
    private fun Scene.named(name: String) = layers.single { it.label == name }
    private fun corners(layer: Layer): FloatArray {
        val numbers = Regex("-?[0-9.]+").findAll(layer.node.child("path")!!["d"]!!).map { it.value.toFloat() }.toList()
        val xs = numbers.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = numbers.filterIndexed { i, _ -> i % 2 == 1 }
        return floatArrayOf(layer.location[0] + xs.min(), layer.location[1] + ys.min(), layer.location[0] + xs.max(), layer.location[1] + ys.max())
    }

    @Test fun theFrameMatchesTheTilesOfTheMap() {
        for ((width, height) in listOf(1080 to 1920, 1920 to 1080, 1080 to 1080, 1080 to 607)) {
            val share = 0.03
            val tall = share * height / width
            val frame = mapFrame(0.52, 0.31, share, tall, width, height)
            for ((lon, lat) in listOf(16.37 to 48.2, 9.5 to 47.1, 28.9 to 41.0, -3.7 to 40.4)) {
                assertEquals((across(lon) - 0.52) / share * width, frame.x(lon, lat).toDouble(), 0.05)
                assertEquals((down(lat) - 0.31) / tall * height, frame.y(lat).toDouble(), 0.05)
            }
        }
    }

    @Test fun aCountryLiesWhereItIsOnTheMap() {
        val scene = empty()
        val lands = around(listOf("AT"), scene)
        val made = scene.withMap(picture("file:/map.jpg"), picture("file:/credit.png", 1080, 1920), 0, 5, "Map", "Credit", lands)!!.first
        val land = made.named("Austria")
        val box = corners(land)
        fun x(lon: Double) = ((across(lon) - lands.x) / lands.width * 1080 - 540).toFloat()
        fun y(lat: Double) = ((down(lat) - lands.y) / lands.height * 1920 - 960).toFloat()
        for ((seen, wanted) in box.toList().zip(listOf(x(9.53), y(49.02), x(17.16), y(46.37)))) assertEquals(wanted, seen, 3f)
        assertEquals("${made.named("Map").id}", land.node["parent"])
        assertEquals(listOf("Map", "Austria", "Flag", "Credit"), made.layers.map { it.label })
        assertEquals(land.id, made.named("Flag").flaggedLayer)
        assertEquals(made.layers.map { it.node }, Scene.parse(made.toXml()).layers.map { it.node })
    }

    @Test fun everyWayOfAddingAMapCarriesTheCountries() {
        for ((width, height) in listOf(1080 to 1920, 1920 to 1080, 1080 to 1080)) {
            val scene = empty(width, height)
            val lands = around(listOf("AT", "DE"), scene, 0.3)
            fun map(uri: String) = picture(uri, width * 2, height * 2)
            val moving = scene.withMovingMap(MapPictures(map("a"), map("b"), map("c")), MapTiming(0, beats), MapNames("Map", "Detail", "Credit", "Camera"), lands)!!.first
            val flying = scene.withFlyingMap(TiltPictures(listOf(map("a"), map("b"), map("c")), map("d")), MapTiming(0, beats), effects, TiltNames("Camera", "3D map", "Credit"), "Map", "Detail", 5, lands)!!.first
            for (made in listOf(moving, flying)) {
                val map = made.named("Map")
                for (name in listOf("Austria", "Germany")) {
                    val land = made.named(name)
                    assertEquals("${map.id}", land.node["parent"])
                    assertEquals(map.startTime to map.endTime, land.startTime to land.endTime)
                    assertTrue(made.layers.indexOf(land) > made.layers.indexOfLast { it.label == "Detail" })
                    assertTrue(made.layers.indexOf(land) < made.layers.indexOfFirst { it.label == "Credit" })
                    assertEquals(1, made.flags(land.id).size)
                }
            }
            assertTrue(moving.named("Austria").effects.any { it["id"] == "absent.motionblur" })
            val camera = flying.layers.single { it.kind == "camera" }
            val plain = scene.withFlyingMap(TiltPictures(listOf(map("a"), map("b"), map("c")), map("d")), MapTiming(0, beats), effects, TiltNames("Camera", "3D map", "Credit"), "Map", "Detail", 5)!!.first
            assertEquals(plain.layers.single { it.kind == "camera" }.element(PropRef.Location), camera.element(PropRef.Location))
            assertTrue(flying.layers.indexOfFirst { it.node["map3d"] == "tilt" } > flying.layers.indexOfLast { it.label == "Flag" })
        }
    }

    @Test fun countriesAcrossTheDateLineAreWhole() {
        val scene = empty(1920, 1080)
        val height = 0.1 * 1080 / 1920
        for (x in listOf(0.95, -0.05)) {
            val made = scene.withMap(picture("m", 1920, 1080), picture("c", 1920, 1080), 0, 5, "Map", "Credit", lands(listOf("FJ"), x, down(-17.5) - height / 2, 0.1, height))!!.first
            val box = corners(made.named("Fiji"))
            assertTrue(box.toList().toString(), box[0] < 0 && box[2] > 0 && box[2] - box[0] in 370f..395f)
        }
    }

    @Test fun countriesOutsideTheMapAreLeftOut() {
        val scene = empty()
        val made = scene.withMap(picture("m"), picture("c", 1080, 1920), 0, 5, "Map", "Credit", around(listOf("AU", "AT"), scene, 0.03))!!.first
        assertEquals(listOf("Map", "Austria", "Flag", "Credit"), made.layers.map { it.label })
    }

    @Test fun theViewFitsTheChosenCountries() {
        val (west, south, east, north) = landBounds(listOf(country("AT"), country("TR")))!!
        assertTrue("$west $south $east $north", west in 0.0..9.5 && east in 44.8..55.0 && south in 25.0..35.9 && north in 49.0..53.0)
        val russia = landBounds(listOf(country("RU")))!!
        assertTrue("$russia", russia[0] > -10 && russia[2] == 180.0)
        assertEquals(null, landBounds(emptyList()))
        for (country in atlas.countries) assertTrue(country.code, landRings(country).isNotEmpty() || landBounds(listOf(country)) != null)
    }
}
