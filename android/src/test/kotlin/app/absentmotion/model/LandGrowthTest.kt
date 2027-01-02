package app.absentmotion.model

import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LandGrowthTest {
    private fun box(left: Float, top: Float, right: Float, bottom: Float) = floatArrayOf(left, top, right, top, right, bottom, left, bottom)
    private fun LandPicture.at(x: Int, y: Int) = pixels[y * width + x].let { Triple(it shr 16 and 255, it shr 8 and 255, it and 255) }

    @Test fun coverageMeasuresTheLandWithItsHoles() {
        val land = coverage(listOf(box(2.5f, 2f, 12.25f, 10f), box(5f, 4f, 8f, 6f)), 16, 12)
        assertEquals(9.75f * 8 - 6, land.sum(), 0.01f)
        assertEquals(0.5f, land[3 * 16 + 2], 0.01f)
        assertEquals(0f, land[4 * 16 + 6], 0.01f)
        assertEquals(1f, land[8 * 16 + 6], 0.01f)
    }

    @Test fun distancesAreExact() {
        val (w, h) = 37 to 29
        val inside = FloatArray(w * h) { if (it % 97 == 5 || it == 700) 1f else 0f }
        val found = distances(inside, w, h)
        for (i in inside.indices) {
            val nearest = inside.indices.filter { inside[it] > 0 }.minOf { s -> val x = (s % w - i % w).toFloat(); val y = (s / w - i / w).toFloat(); sqrt(x * x + y * y) }
            assertEquals(nearest, found[i], 0.001f)
        }
    }

    @Test fun commonLandStaysAndNewLandGrowsFromTheBorder() {
        val picture = landGrowth(listOf(box(10f, 10f, 40f, 40f)), listOf(box(20f, 10f, 90f, 40f)), 100, 50)
        assertEquals(255 to 255, picture.at(30, 25).let { it.first to it.second })
        val grown = listOf(42, 55, 70, 88).map { picture.at(it, 25) }
        assertTrue(grown.all { it.first == 0 && it.second == 255 })
        assertEquals(grown.map { it.third }.sorted(), grown.map { it.third })
        assertTrue(grown.first().third < 20 && grown.last().third > 235)
        val lost = listOf(11, 15, 19).map { picture.at(it, 25) }
        assertTrue(lost.all { it.first == 255 && it.second == 0 })
        assertEquals(lost.map { it.third }.sorted(), lost.map { it.third })
        assertTrue(lost.first().third < 40 && lost.last().third > 200)
        assertEquals(0 to 0, picture.at(95, 5).let { it.first to it.second })
    }

    @Test fun anIslandStartsAtTheShoreFacingTheLand() {
        val picture = landGrowth(listOf(box(5f, 5f, 20f, 45f)), listOf(box(5f, 5f, 20f, 45f), box(60f, 10f, 90f, 40f)), 100, 50)
        assertTrue(picture.at(61, 25).third < 20)
        assertTrue(picture.at(89, 11).third > 220)
    }

    @Test fun theHeartLiesOnTheLand() {
        val horseshoe = floatArrayOf(10f, 10f, 90f, 10f, 90f, 90f, 70f, 90f, 70f, 30f, 30f, 30f, 30f, 90f, 10f, 90f)
        val (x, y) = landHeart(listOf(horseshoe), 100, 100)!!
        assertTrue(coverage(listOf(horseshoe), 100, 100)[y.toInt() * 100 + x.toInt()] > 0.9f)
        val (cx, cy) = landHeart(listOf(box(20f, 30f, 60f, 70f)), 100, 100)!!
        assertTrue(abs(cx - 40) < 2 && abs(cy - 50) < 2)
    }
}
