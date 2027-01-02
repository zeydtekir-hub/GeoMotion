package app.absentmotion.editor

import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.XmlNode
import app.absentmotion.model.area
import app.absentmotion.model.effects
import app.absentmotion.model.keyframes
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LandJourneyTest {
    private val geo = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo") }.first { it.exists() }
    private val atlases = HashMap<Int, WorldAtlas>()
    private fun atlas(year: Int) = atlases.getOrPut(year) { (if (year == 0) "countries" else "history/$year").let { WorldAtlas.read(File(geo, "$it.tsv").readText(), File(geo, "$it.bin").readBytes(), year) } }
    private fun land(year: Int, name: String): WorldCountry = atlas(year).countries.first { it.name("en") == name || it.code == name }
    private val turks get() = listOf(land(1400, "Ottoman Empire"), land(1600, "Ottoman Empire"), land(1914, "Ottoman Empire"), land(0, "TR"))
    private fun picture(name: String, width: Int = 400, height: Int = 300) = MediaDeclaration(XmlNode("media", mapOf("uri" to "file:/$name.png", "width" to "$width", "height" to "$height", "type" to "image/png")))
    private val names = JourneyNames("Camera", "Territory", "Map", "Detail", "Credit", "Year", "Grunge", WorldNames("Ocean", "World") { "${it.name("en")} ${it.year}" }, { it.name("en") }, { if (it < 0) "${-it} BC" else "$it" })

    private fun made(stations: List<WorldCountry>, satellite: Boolean = false, flags: List<JourneyFlag?> = stations.map { null }, titled: Boolean = true, start: Int = 0, scene: Scene = Scene.create("J", 1080, 1920, 60, 0)): Scene {
        val plan = JourneyPlan.of(stations, if (satellite) WorldProjection.Mercator else WorldProjection.Robinson, scene.width, scene.height, titled)!!
        val maps = if (satellite) JourneyMaps(plan.pictures.indices.map { picture("map$it", 2160, 3840) }, picture("credit", 1080, 1920)) else null
        return JourneyMaker(scene, plan, JourneyTiming.of(stations.size, scene.fps, start, emptyList()), List(stations.size - 1) { picture("growth$it") }, flags, JourneyLook(WorldLook.Violet, atlas(stations.last().year), maps, titled, 2027), names).made().first
    }

    @Test fun grungeLiesOnTheTerritory() {
        val plan = JourneyPlan.of(turks, WorldProjection.Robinson, 1080, 1920, true)!!
        val scene = Scene.create("J", 1080, 1920, 60, 0)
        val made = JourneyMaker(scene, plan, JourneyTiming.of(turks.size, scene.fps, 0, emptyList()), List(turks.size - 1) { picture("growth$it") }, turks.map { null },
            JourneyLook(WorldLook.Violet, atlas(0), null, false, 2027, picture("grunge", 800, 800)), names).made().first
        val grunge = made.layers.single { it.node["label"] == "Grunge" }
        assertEquals("multiply", grunge.node["blending"])
        assertEquals("true", grunge.node["clippingMask"])
        assertEquals("Territory", made.layers[made.layers.indexOf(grunge) - 1].node["label"])
    }

    @Test fun everyStationFitsItsView() {
        for (projection in WorldProjection.entries) for ((width, height) in listOf(1080 to 1920, 1920 to 1080)) {
            val plan = JourneyPlan.of(turks, projection, width, height, true)!!
            plan.views.forEachIndexed { i, view ->
                assertTrue(plan.whole.contains(view))
                assertEquals(width.toDouble() / height, view.width / view.height, 1e-6)
                val (x, y) = plan.middle(view)
                val zoom = plan.zooms[i]
                val box = flagBox(plan.outlines[i].rings)!!
                val left = (box.x - box.halfWidth - width / 2 - x) * zoom
                val right = (box.x + box.halfWidth - width / 2 - x) * zoom
                val top = (box.y - box.halfHeight - height / 2 - y) * zoom
                val bottom = (box.y + box.halfHeight - height / 2 - y) * zoom
                assertTrue("$projection $i $left $right", left > -width / 2f && right < width / 2f)
                assertTrue("$projection $i $top $bottom", top > -height * 0.3f && bottom < height / 2f)
            }
        }
    }

    @Test fun theMapPicturesLieOnTheTiles() {
        val plan = JourneyPlan.of(turks + land(0, "RU"), WorldProjection.Mercator, 1080, 1920, true)!!
        for (area in plan.pictures) {
            assertTrue(area.top <= PI + 1e-6 && area.bottom >= -PI - 1e-6)
            assertEquals(1080.0 / 1920, area.width / area.height, 1e-6)
        }
        plan.closes.forEach { close -> for (i in close.first..close.last) assertTrue(close.area.contains(plan.views[i])) }
        val seen = plan.frame
        for ((lon, lat) in listOf(28.9 to 41.0, 13.3 to 47.6)) {
            assertEquals((Math.toRadians(lon) - plan.whole.left) / plan.whole.width * 1080, seen.x(lon, lat).toDouble(), 0.05)
            assertEquals((plan.whole.top - WorldProjection.Mercator.y(lat)) / plan.whole.height * 1920, seen.y(lat).toDouble(), 0.05)
        }
    }

    @Test fun everyChangeIsFastestOnItsBeatAndRunsIntoTheNext() {
        val beats = listOf(160, 490, 1144, 1798, 2452, 3106)
        val music = JourneyTiming.of(4, 60, 0, beats)
        for ((i, beat) in listOf(490, 1144, 1798).withIndex()) assertEquals(beat * 0.06, (music.leaving(i) + music.arrivals[i]) / 2.0, 1.0)
        for (i in 1..2) assertEquals(1, music.leaving(i) - music.arrivals[i - 1])
        assertTrue(music.end - music.arrivals.last() >= 90)
        val fast = JourneyTiming.of(3, 60, 0, List(20) { it * 250 })
        assertEquals(30.0, (fast.leaving(1) + fast.arrivals[1] - fast.leaving(0) - fast.arrivals[0]) / 2.0, 1.0)
        val slow = JourneyTiming.of(3, 60, 30, emptyList())
        assertEquals(54, slow.arrivals[1] - slow.arrivals[0])
        val rare = JourneyTiming.of(3, 60, 0, listOf(2000, 4000, 6000))
        assertEquals(54.0, (rare.arrivals[0] - rare.leaving(0)).toDouble(), 1.0)
    }

    @Test fun thePiecesOfAnEaseFollowTheWholeOne() {
        val parts = EasePart(0.8, 0.0, 0.2, 1.0).parts(4)
        assertEquals(1.0, parts.last().first, 1e-9)
        assertEquals(0.5, parts[1].first, 1e-6)
        assertEquals(1 - parts[2].first, parts[0].first, 1e-6)
    }

    @Test fun landOnBothSidesOfAStraitIsAllInView() {
        val plan = JourneyPlan.of(turks.take(2), WorldProjection.Mercator, 1440, 1800, true)!!
        val (x, _) = plan.middle(plan.views[0])
        val rings = plan.outlines[0].rings
        for (ring in rings.sortedByDescending { it.size }.take(2)) for (i in ring.indices step 2) assertTrue((ring[i] - 720 - x) * plan.zooms[0] in -720f..720f)
        val france = land(0, "FR").area(WorldProjection.Mercator)!!
        assertTrue(france.width < 0.4)
    }

    @Test fun theEmblemNeverSwells() {
        val emblem = JourneyFlag(FlagPicture(picture("moon"), "Moon"), 0xFFE30A17.toInt())
        val scene = made(turks, satellite = true, flags = turks.map { emblem })
        val camera = scene.layers.single { it.kind == "nullobj" }
        val moon = scene.layers.single { it.label == "Moon" }
        val sizes = (0 until scene.frameAt(camera.endTime)).map { f ->
            fun Layer.size() = at(scene.frameStart(f), scene.fps, drawn = true).scale[0]
            camera.size() * moon.size() * moon.prop("size")!![0]
        }
        assertTrue("${sizes.min()} ${sizes.max()}", sizes.max() <= maxOf(sizes.first(), sizes.last(), 0.19f * 1080 * 1.16f) * 1.1f)
    }

    @Test fun theTerritoryHasNoGapBetweenItsStates() {
        val scene = made(turks, start = 60)
        val group = scene.layers.single { it.kind == "embedScene" }
        val parts = group.nested!!.layers
        assertEquals(7, parts.size)
        assertEquals(0, parts.first().startTime)
        parts.zipWithNext { a, b -> assertTrue("${a.endTime} ${b.startTime}", b.startTime - a.endTime in 0..1) }
        assertEquals(group.endTime - group.startTime, parts.last().endTime)
        assertEquals(3, parts.count { layer -> layer.effects.any { it["id"] == "absent.landgrowth" } })
        assertEquals(scene.layers.map { it.node.toXml() }, Scene.parse(scene.toXml()).layers.map { it.node.toXml() })
    }

    @Test fun everythingHangsOnTheCamera() {
        val scene = made(turks, satellite = true)
        val camera = scene.layers.single { it.kind == "nullobj" }
        assertEquals(7, camera.element(PropRef.Scale)!!.keyframes.size)
        val hung = scene.layers.filter { it.node["parent"] == "${camera.id}" }.map { it.label }
        assertEquals(listOf("Map", "Territory"), hung.filter { it != "Detail" })
        assertTrue("Detail" in hung)
        assertTrue(scene.layers.any { it.label == "Credit" })
    }

    @Test fun wholeFlagsAreCutAndEmblemsLieAboveThem() {
        val red = 0xFFE30A17.toInt()
        val emblem = JourneyFlag(FlagPicture(picture("moon"), "Moon"), red)
        val stripes = JourneyFlag(FlagPicture(picture("stripes"), "Stripes"), null)
        val scene = made(turks, flags = listOf(emblem, emblem, stripes, JourneyFlag(null, red)))
        val land = scene.layers.indexOfFirst { it.kind == "embedScene" }
        assertEquals(listOf("Stripes", "Moon"), scene.layers.subList(land + 1, land + 3).map { it.label })
        assertEquals("true", scene.layers[land + 1].node["clippingMask"])
        assertNull(scene.layers[land + 2].node["clippingMask"])
        assertTrue(scene.layers.drop(land + 1).filter { it.label == "Moon" }.size == 1)
    }

    @Test fun theYearCountsAndTheNameStays() {
        val scene = made(turks)
        val year = scene.layers.single { it.label == "Year" }
        assertEquals("1400", year.node.child("content")!!.text)
        val add = year.effects.first { it["id"] == "absent.countupdown" }.children.first { it["name"] == "add" }.keyframes
        assertEquals(listOf(0f, 0f, 200f, 200f, 514f, 514f, 627f), add.map { it.v.toFloat() })
        assertEquals(1, scene.layers.count { it.label == "Ottoman Empire" })
        assertNotNull(scene.layers.firstOrNull { it.label == land(0, "TR").name("en") })
        assertEquals(0, made(turks, titled = false).layers.count { it.kind == "text" })
        assertEquals(2, made(listOf(land(0, "AT"), land(0, "TR"))).layers.count { it.kind == "text" })
    }

    @Test fun yearsBeforeChristCountDown() {
        val scene = made(listOf(land(-200, "Seleucid Kingdom"), land(-100, "Roman Republic"), land(100, "Roman Empire")))
        val years = scene.layers.filter { it.label == "Year" }
        assertEquals(listOf("200 BC", "100"), years.map { it.node.child("content")!!.text })
        val add = years[0].effects.first { it["id"] == "absent.countupdown" }.children.first { it["name"] == "add" }.keyframes
        assertEquals(-100f, add.last().v.toFloat(), 0f)
    }

    @Test fun everyEmblemHasItsPicture() {
        val rows = File(geo, "flags/grounds.tsv").readLines()
        val grounds = FlagGrounds(rows.joinToString("\n"))
        for (key in rows.map { it.substringBefore('\t') }) {
            val ground = grounds[key]!!
            val file = File(geo, "flags/emblems/$key.png")
            assertEquals(key, !ground.plain, file.exists())
            if (ground.plain) continue
            val image = javax.imageio.ImageIO.read(file)
            assertTrue(key, abs(image.width - ground.width) + abs(image.height - ground.height) == 0 && image.colorModel.hasAlpha())
        }
        assertEquals(0xFFE30A17.toInt(), grounds["tr"]!!.colour)
    }
}
