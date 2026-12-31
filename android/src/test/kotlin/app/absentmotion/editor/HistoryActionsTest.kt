package app.absentmotion.editor

import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.contours
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.signedArea
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryActionsTest {
    private val folder = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo/history") }.first { it.exists() }
    private val years = File(folder, "years.txt").readLines().map { it.toInt() }
    private val names = WorldNames("Ocean", "World") { "${it.name("de")} ${it.year}" }
    private val whole = WorldFrame(WorldProjection.Robinson, 2560, 1440)
    private fun atlas(year: Int) = WorldAtlas.read(File(folder, "$year.tsv").readText(), File(folder, "$year.bin").readBytes(), year)
    private fun WorldAtlas.find(name: String) = countries.first { it.name("en") == name }
    private fun scene() = Scene.create("History", 2560, 1440, 60, 0)

    @Test fun everyYearIsCompleteAndStaysLight() {
        assertEquals(years.sorted(), years)
        assertEquals(59, years.size)
        for (year in years) {
            val atlas = atlas(year)
            assertTrue("$year", atlas.overlapping && atlas.countries.all { it.rings.isNotEmpty() && it.year == year })
            assertEquals("$year", 1, atlas.countries.count { !it.named })
            val (made) = scene().withWorld(atlas, whole, WorldLook.Violet, emptyList(), 0, 5, names)!!
            val path = made.layers.last().node.child("path")!!
            assertEquals("nonzero", path["fillRule"])
            assertTrue("$year ${path["d"]!!.length}", path["d"]!!.length < 450_000)
        }
    }

    @Test fun namesCanBeFoundInGermanAndTurkish() {
        val ottomans = atlas(1700).find("Ottoman Empire")
        assertEquals("Osmanisches Reich", ottomans.name("de"))
        assertEquals("Osmanlı İmparatorluğu", ottomans.name("tr"))
        val ruled = atlas(1914).countries.filter { it.ruler("en") != null }
        assertTrue("${ruled.size}", ruled.size > 20)
        assertTrue(ruled.all { it.ruler("de")!! in it.searchable })
        assertNull(ottomans.ruler("de"))
    }

    private fun Scene.area(id: Long, frame: Int) = layerAt(id, frameStart(frame), drawn = true)!!.contours!!.sumOf { abs(it.signedArea()) }

    @Test fun anEmpireChangesThroughTheYears() {
        val stations = listOf(1500, 1700, 1914).map { atlas(it).find("Ottoman Empire") }
        val frame = WorldFrame(WorldProjection.Robinson, 2560, 1440, 0.45, 0.15, 0.25)
        val (made, id) = scene().withWorldMorph(atlas(1914), frame, WorldLook.Violet, stations, 0, 5, names)!!
        val layer = made.layer(id)!!
        assertEquals("Osmanisches Reich 1500 → Osmanisches Reich 1700 → Osmanisches Reich 1914", layer.label)
        val keys = layer.shapeKeys.map { made.frameAt(layer.timeOf(it.t)) }
        assertEquals(4, keys.size)
        assertTrue("$keys", keys.zipWithNext().all { (a, b) -> a < b })
        fun still(country: WorldCountry) = scene().withWorld(atlas(1914), frame, WorldLook.Violet, listOf(country), 0, 5, names)!!.let { (s, i) -> s.area(i, 0) }
        for ((station, at) in stations.zip(listOf(keys[0], keys[1], keys[3]))) still(station).let { assertEquals(it, made.area(id, at), it * 0.01) }
        assertEquals(made.layers.map { it.node }, Scene.parse(made.toXml()).layers.map { it.node })
    }

    @Test fun historyAndTodayCanChangeIntoEachOther() {
        val today = folder.parentFile.let { WorldAtlas.read(File(it, "countries.tsv").readText(), File(it, "countries.bin").readBytes()) }
        val (made, id) = scene().withWorldMorph(today, whole, WorldLook.Night, listOf(atlas(100).find("Roman Empire"), today.countries.first { it.code == "IT" }), 0, 5, names)!!
        assertEquals("Römisches Reich 100 → Italien 0", made.layer(id)!!.label)
        assertTrue(made.area(id, 290) < made.area(id, 0) / 5)
    }

    @Test fun picksFromSeveralYearsBecomeSeparateLayers() {
        val picked = listOf(1500, 1700).map { atlas(it).find("Ottoman Empire") }
        val (made) = scene().withWorld(atlas(1700), whole, WorldLook.Violet, picked, 0, 5, names)!!
        assertEquals(listOf("Ocean", "World", "Osmanisches Reich 1500", "Osmanisches Reich 1700"), made.layers.map { it.label })
    }
}
