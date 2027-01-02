package app.absentmotion.editor

import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.Scene
import app.absentmotion.model.ShapeOutlines
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFlags
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.XmlNode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlagActionsTest {
    private val folder = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo") }.first { it.exists() }
    private fun atlas(year: Int) = (if (year == 0) "countries" else "history/$year").let { WorldAtlas.read(File(folder, "$it.tsv").readText(), File(folder, "$it.bin").readBytes(), year) }
    private val today = atlas(0)
    private val names = WorldNames("Ocean", "World") { it.name("en") }
    private val frame = WorldFrame(WorldProjection.Robinson, 2560, 1440)
    private val austria = today.countries.first { it.code == "AT" }
    private val turkey = today.countries.first { it.code == "TR" }
    private val france = today.countries.first { it.code == "FR" }
    private fun empty() = Scene.create("World", 2560, 1440, 60, 0)
    private fun flag(name: String, width: Int = 1200, height: Int = 900) =
        FlagPicture(MediaDeclaration(XmlNode("media", mapOf("uri" to "file:/$name.png", "title" to name, "width" to "$width", "height" to "$height"))), name)

    private fun Scene.named(label: String) = layers.first { it.label == label }
    private fun Scene.shown(label: String, frame: Int) = named(label).at(frameStart(frame), fps, drawn = true)
    private fun Layer.halfWidth() = prop("size")!![0] * scale[0]
    private fun Layer.halfHeight() = prop("size")!![1] * scale[1]

    @Test fun theFlagIsItsOwnLayerCutToTheCountry() {
        val (scene) = empty().withWorld(today, frame, WorldLook.Violet, listOf(austria, turkey), 0, 5, names, mapOf(austria to flag("at"), turkey to flag("tr")))!!
        assertEquals(listOf("Ocean", "World", "Austria", "at", "Turkey", "tr").size, scene.layers.size)
        val country = scene.layers[2]
        val flag = scene.layers[3]
        assertEquals("true", flag.node["clippingMask"])
        assertEquals(country.id, flag.flaggedLayer)
        assertEquals(country.endTime, flag.endTime)
        assertEquals("file:/at.png", flag.mediaFill!!.uri)
        assertNotNull(scene.media("file:/at.png"))
        assertEquals(4f / 3, flag.halfWidth() / flag.halfHeight(), 0.001f)
        assertEquals(scene.layers.map { it.node }, Scene.parse(scene.toXml()).layers.map { it.node })
    }

    @Test fun theFlagCoversTheMainlandAndLeavesFarIslandsOut() {
        val mainland = floatArrayOf(-10f, -10f, 10f, -10f, 10f, 10f, -10f, 10f)
        val near = floatArrayOf(12f, 0f, 14f, 0f, 14f, 3f)
        val far = floatArrayOf(-500f, 400f, -490f, 400f, -490f, 410f)
        val box = flagBox(listOf(far, near, mainland))!!
        assertEquals(2f, box.x, 0.01f)
        assertEquals(0f, box.y, 0.01f)
        assertTrue(box.halfWidth in 12f..12.5f)
        assertNull(flagBox(emptyList()))
    }

    @Test fun theFlagTravelsAndBecomesTheNextOne() {
        val stations = listOf(austria, turkey, france)
        val (scene, id) = empty().withWorldMorph(today, frame, WorldLook.Violet, stations, 0, 5, names, mapOf(austria to flag("at"), turkey to flag("tr"), france to flag("fr")))!!
        assertEquals(6, scene.layers.size)
        assertEquals(id, scene.named("tr").flaggedLayer)
        val last = scene.frameAt(scene.layer(id)!!.endTime)
        val length = last
        val first = length / 9
        val second = length * 4 / 9
        assertEquals(1f, scene.shown("at", 0).opacity, 0f)
        assertEquals(0f, scene.shown("tr", 0).opacity, 0f)
        val middle = (first + second) / 2
        assertEquals(1f, scene.shown("at", middle).opacity, 0f)
        assertEquals(0.5f, scene.shown("tr", middle).opacity, 0.05f)
        assertEquals(scene.shown("at", middle).location[0], scene.shown("tr", middle).location[0], 0.5f)
        assertEquals(scene.shown("at", middle).halfWidth(), scene.shown("tr", middle).halfWidth(), 0.5f)
        assertEquals(1f, scene.shown("tr", second).opacity, 0.001f)
        assertEquals(0f, scene.shown("at", second).opacity, 0f)
        assertEquals("tr", scene.flagAt(id, second)!!.label)
        assertEquals(1f, scene.shown("fr", last).opacity, 0.001f)
        assertEquals(0f, scene.shown("tr", last).opacity, 0f)
        assertEquals("fr", scene.flagAt(id, last)!!.label)
        val goal = flagBox(today.morphTarget(austria, turkey, frame, travels = true)!!)!!
        assertEquals(goal.x, scene.shown("tr", second).location[0], 0.5f)
        assertEquals(goal.y, scene.shown("tr", second).location[1], 0.5f)
        assertTrue(scene.shown("tr", second).halfWidth() >= goal.halfWidth - 0.5f)
    }

    @Test fun aStationWithoutAFlagShowsItsColour() {
        val (scene, id) = empty().withWorldMorph(today, frame, WorldLook.Violet, listOf(austria, turkey), 0, 5, names, mapOf(austria to flag("at")))!!
        val last = scene.frameAt(scene.layer(id)!!.endTime)
        assertEquals(0.5f, scene.shown("at", last / 2).opacity, 0.2f)
        assertNull(scene.flagAt(id, last))
    }

    @Test fun aMovedFlagStaysMovedWhenItsPictureChanges() {
        val (world) = empty().withWorld(today, frame, WorldLook.Violet, listOf(turkey), 0, 5, names, mapOf(turkey to flag("tr")))!!
        val id = world.named("tr").flaggedLayer!!
        val moved = world.update(world.named("tr").id) { it.withTransform("location", 33f, -12f, 0f).withTransform("scale", 1.5f, 1.5f) }
        val changed = moved.withFlag(id, flag("ottoman"), 10)!!
        assertEquals(1, changed.flags(id).size)
        assertEquals(33f, changed.named("ottoman").location[0], 0f)
        assertEquals(1.5f, changed.named("ottoman").scale[0], 0f)
        assertNull(changed.media("file:/tr.png"))
        assertTrue(changed.withoutFlag(id, 10).flags(id).isEmpty())
    }

    @Test fun theMorphToolTakesTheFlagAlong() {
        val (world) = empty().withWorld(today, frame, WorldLook.Violet, listOf(austria, turkey), 0, 5, names, mapOf(austria to flag("at"), turkey to flag("tr")))!!
        val from = world.named("at").flaggedLayer!!
        val to = world.named("tr").flaggedLayer!!
        val native = ShapeOutlines.native
        ShapeOutlines.native = { xml, _, _ -> Regex("""<path [^>]*?d="([^"]*)"""").find(xml)?.groupValues?.get(1) }
        val result = try { world.withShapeMorph(from, MorphWish(to, 60, travels = true, hides = true), 30).scene!! } finally { ShapeOutlines.native = native }
        assertTrue(result.layer(to)!!.hidden)
        assertEquals(listOf("at", "tr"), result.flags(from).map { it.label })
        assertEquals("at", result.flagAt(from, 30)!!.label)
        assertEquals("tr", result.flagAt(from, 90)!!.label)
        val place = result.worldMatrix(result.flagAt(from, 90)!!.id, result.frameStart(90))!!
        val goal = world.worldMatrix(world.named("tr").id, 0)!!
        fun x(m: app.absentmotion.platform.Matrix) = FloatArray(9).also(m::getValues)[2]
        assertEquals(x(goal), x(place), 2f)
    }

    @Test fun deletingACountryNamesItsFlagsToo() {
        val (world) = empty().withWorld(today, frame, WorldLook.Violet, listOf(turkey), 0, 5, names, mapOf(turkey to flag("tr")))!!
        val flag = world.named("tr")
        assertEquals(setOf(flag.flaggedLayer!!, flag.id), world.withTheirFlags(setOf(flag.flaggedLayer!!)))
    }

    @Test fun everyRuleNamesAFlagAndAPictureThatExist() {
        val flags = WorldFlags(File(folder, "flags/list.tsv").readText(), File(folder, "flags/rules.tsv").readText())
        assertTrue(flags.all.size > 250)
        for (flag in flags.all) assertTrue(flag.key, File(folder, "flags/${flag.key}.png").length() > 100)
        val known = File(folder, "history").listFiles { f -> f.extension == "tsv" }!!.flatMap { f -> f.readLines().map { it.split('\t')[3] } }.toSet()
        for (row in File(folder, "flags/rules.tsv").readLines().filter { it.isNotEmpty() }.map { it.split('\t') }) {
            if (row[3] != "none") assertNotNull(row.toString(), flags[row[3]])
            assertTrue(row.toString(), row[0] in known && row[1].toInt() <= row[2].toInt())
        }
        fun at(year: Int, name: String): String? = atlas(year).countries.first { it.name("en") == name }.let(flags::of)?.key
        assertEquals("tr", flags.of(turkey)?.key)
        assertEquals("ottoman", at(1914, "Ottoman Empire"))
        assertEquals("german-empire", at(1914, "German Empire"))
        assertEquals("ussr", at(1945, "USSR"))
        assertEquals("fr", at(1914, "France"))
        assertNull(at(1938, "Germany"))
        assertNull(at(1914, "Antarctica"))
        assertNotEquals(WorldFlags.UNKNOWN, at(100, "Roman Empire"))
        assertEquals(WorldFlags.UNKNOWN, at(-123000, atlas(-123000).countries.first { it.named && it.name("en") != "Antarctica" }.name("en")))
        assertNull(atlas(1914).countries.firstOrNull { !it.named }?.let(flags::of))
        for (year in listOf(1700, 1815, 1900, 1914, 1938, 1960)) atlas(year).countries.filter(WorldCountry::named).let { all -> println("$year: ${all.count { flags.of(it)?.key.let { key -> key != null && key != WorldFlags.UNKNOWN } }} of ${all.size} have a flag") }
    }
}
