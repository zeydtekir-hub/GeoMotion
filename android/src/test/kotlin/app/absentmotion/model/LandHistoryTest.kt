package app.absentmotion.model

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LandHistoryTest {
    private val geo = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo") }.first { it.exists() }
    private fun atlas(year: Int) = (if (year == 0) "countries" else "history/$year").let { WorldAtlas.read(File(geo, "$it.tsv").readText(), File(geo, "$it.bin").readBytes(), year) }

    @Test fun turkeyWasRuledByTheseRealms() {
        val history = LandHistory(atlas(0).countries.first { it.code == "TR" })
        val years = File(geo, "history/years.txt").readText().lines().mapNotNull { it.toIntOrNull() }.sorted()
        for (year in years) history.add(atlas(year))
        val names = history.steps.map { it.country.year to it.country.name("en") }
        println(history.steps.joinToString("\n") { "${it.country.year} ${it.country.name("en")} ${it.changed}" })
        assertTrue(names.any { it.first == 1600 && it.second == "Ottoman Empire" } || names.any { it.second == "Ottoman Empire" })
        assertTrue(names.any { "Byzantine" in it.second })
        assertEquals(names, names.sortedBy { it.first })
        assertTrue(history.steps.count { it.changed } < history.steps.size)
    }
}
