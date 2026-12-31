package app.absentmotion.model

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PathSimplifySpeedTest {
    @Test fun aDetailedCoastIsSimplifiedQuickly() {
        val folder = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared/assets/geo") }.first { it.exists() }
        val atlas = WorldAtlas.read(File(folder, "countries.tsv").readText(), File(folder, "countries.bin").readBytes())
        val ring = atlas.outline(atlas.countries.first { it.code == "CA" }, WorldFrame(WorldProjection.Robinson, 2560, 1440, 0.05, 0.0, 0.3), 0.1).maxBy { it.size }
        val coast = Contour(List(ring.size / 2) { Knot(Pt(ring[2 * it], ring[2 * it + 1])) }, closed = true)
        val simplify = PathSimplify(listOf(coast))
        for (tolerance in listOf(0.2f, 1f, 5f, 40f)) {
            simplify.kept(tolerance)
            val start = System.nanoTime()
            val kept = simplify.kept(tolerance)
            simplify.simplified(coast, kept, tolerance)
            val ms = (System.nanoTime() - start) / 1e6
            println("simplify ${coast.knots.size} points at $tolerance to ${kept.size} in $ms ms")
            assertTrue("$tolerance: $ms", ms < 200)
        }
    }
}
