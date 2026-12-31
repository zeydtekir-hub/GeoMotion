package app.absentmotion.editor

import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.contours
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldActionsTest {
    private val folder = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo") }.first { it.exists() }
    private val atlas = WorldAtlas.read(File(folder, "countries.tsv").readText(), File(folder, "countries.bin").readBytes())
    private val names = WorldNames("Ocean", "World") { it.name("de") }
    private fun country(code: String) = atlas.countries.first { it.code == code }
    private fun qhd() = Scene.create("World", 2560, 1440, 60, 0)

    @Test fun everyCountryHasAShapeAndNames() {
        assertTrue(atlas.countries.size > 240)
        assertTrue(atlas.countries.all { it.rings.isNotEmpty() })
        assertEquals("Österreich", country("AT").name("de"))
        assertEquals("Türkiye", country("TR").name("tr"))
        assertTrue("AUT" in country("AT").searchable)
    }

    @Test fun theWholeWorldFitsIntoTheLandscapeFrame() {
        for (projection in WorldProjection.entries) {
            val frame = WorldFrame(projection, 2560, 1440)
            val points = atlas.countries.flatMap { atlas.outline(it, frame, 0.5) }
            val xs = points.flatMap { p -> p.indices.step(2).map { p[it] } }
            val ys = points.flatMap { p -> p.indices.step(2).map { p[it + 1] } }
            assertTrue("$projection", xs.min() >= 0 && xs.max() <= 2560 && ys.min() >= 0 && ys.max() <= 1440)
            assertTrue("$projection", xs.max() - xs.min() > 2400 || ys.max() - ys.min() > 1300)
        }
    }

    @Test fun northIsUpAndEastIsRight() {
        for (projection in WorldProjection.entries) {
            val frame = WorldFrame(projection, 2560, 1440)
            assertEquals(1280f, frame.x(0.0, 0.0), 0.01f)
            assertTrue(frame.x(30.0, 40.0) > frame.x(10.0, 40.0))
            assertTrue(frame.y(50.0) < frame.y(40.0))
        }
        val equal = WorldProjection.EqualEarth
        assertEquals(equal.width / 2, equal.x(180.0, 0.0), 1e-4)
        assertEquals(equal.top, equal.y(90.0), 1e-4)
        assertEquals(0.8487 * 0.8679 * Math.PI, WorldProjection.Robinson.x(180.0, 50.0), 1e-9)
    }

    @Test fun aPartOfTheMapGetsMorePoints() {
        val austria = country("AT")
        val whole = WorldFrame(WorldProjection.Robinson, 2560, 1440)
        val left = whole.x(9.0, 49.5) / 2560.0
        val top = whole.y(49.5) / 1440.0
        val near = WorldFrame(WorldProjection.Robinson, 2560, 1440, left, top, 0.03)
        val far = atlas.outline(austria, whole, 0.5).sumOf { it.size }
        val close = atlas.outline(austria, near, 0.5)
        assertTrue(close.sumOf { it.size } > far * 3)
        assertEquals(0f, near.x(9.0, 49.5), 1f)
        assertTrue(atlas.outline(country("AU"), near, 0.5).isEmpty())
    }

    @Test fun pickedCountriesBecomeLayersThatFollowTheWorld() {
        val picked = listOf(country("AT").index, country("TR").index)
        val (scene, id) = qhd().withWorld(atlas, WorldFrame(WorldProjection.Robinson, 2560, 1440), WorldLook.Violet, picked, 0, 5, names)!!
        assertEquals(listOf("Ocean", "World", "Österreich", "Türkei"), scene.layers.map { it.label })
        val (_, world, austria, turkey) = scene.layers
        assertEquals(turkey.id, id)
        assertEquals("${world.id}", austria.node["parent"])
        val place = scene.place(austria, 0)
        assertEquals(WorldFrame(WorldProjection.Robinson, 2560, 1440).x(13.3, 47.6), place.x, 6f)
        assertTrue(turkey.contours!!.isNotEmpty())
        val size = world.node.child("path")!!["d"]!!.length
        println("world path $size characters, ${world.contours!!.sumOf { it.knots.size }} points")
        assertTrue("$size", size < 300_000)
        assertEquals(scene.layers.map { it.node }, Scene.parse(scene.toXml()).layers.map { it.node })
    }

    @Test fun everyPartOfTheWorldStaysLight() {
        fun points(frame: WorldFrame) = atlas.countries.sumOf { c -> atlas.outline(c, frame, 1.0).sumOf { it.size / 2 } }
        val counts = listOf(1.0, 0.5, 0.3, 0.1, 0.05).associateWith { part ->
            points(WorldFrame(WorldProjection.Robinson, 2560, 1440, (0.55 - part / 2).coerceIn(0.0, 1 - part), (0.25 - part / 2).coerceIn(0.0, 1 - part), part))
        }
        println("points per part $counts")
        assertTrue("$counts", counts.values.all { it < 30_000 })
    }

    @Test fun mercatorLeavesAntarcticaOut() {
        assertTrue(atlas.outline(country("AQ"), WorldFrame(WorldProjection.Mercator, 2560, 1440), 0.5).isEmpty())
        val (scene) = qhd().withWorld(atlas, WorldFrame(WorldProjection.Mercator, 2560, 1440), WorldLook.Light, listOf(country("AQ").index), 0, 5, names)!!
        assertEquals(2, scene.layers.size)
    }

    @Test fun anEmptyPartAddsNothing() {
        assertNull(qhd().withWorld(atlas, WorldFrame(WorldProjection.Robinson, 2560, 1440, 0.0, 0.0, 0.001), WorldLook.Violet, emptyList(), 0, 5, names))
    }
}
