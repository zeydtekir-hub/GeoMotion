package app.absentmotion.model

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurveTextTest {
    private fun bezier(vararg p: Float) = Easing("cubicBezier", p.toList())

    @Test fun aBezierIsWrittenAndReadAsCss() {
        assertEquals("cubic-bezier(0.8, 0, 0.1, 1)", CurveText.write(bezier(0.8f, 0f, 0.1f, 1f)))
        assertEquals(bezier(0.8f, 0f, 0.1f, 1f), CurveText.read("cubic-bezier(0.8, 0, 0.1, 1)"))
        assertEquals(bezier(0.68f, -0.6f, 0.32f, 1.6f), CurveText.read("  transition: CUBIC-BEZIER( .68,-0.6 , 0.32,1.6 );  "))
    }

    @Test fun plainNumbersAndNamesAreRead() {
        assertEquals(bezier(0.8f, 0f, 0.1f, 1f), CurveText.read("0.8, 0, 0.1, 1"))
        assertEquals(bezier(0.8f, 0f, 0.1f, 1f), CurveText.read("0,8; 0; 0,1; 1"))
        assertEquals(bezier(0.8f, 0f, 0.1f, 1f), CurveText.read("0.8 0 0.1 1"))
        assertEquals(bezier(0.42f, 0f, 0.58f, 1f), CurveText.read("ease-in-out"))
        assertTrue(CurveText.read("linear")!!.isLinear)
    }

    @Test fun unusableTextIsRefused() {
        for (text in listOf(null, "", "hello", "cubic-bezier(1.2, 0, 0.1, 1)", "cubic-bezier(0.8, 0, 0.1)", "cubic-bezier(0.8, 9, 0.1, 1)", "cubic-bezier(NaN, 0, 0, 1)", "1 2")) {
            assertNull("$text", CurveText.read(text))
        }
    }

    @Test fun everyBuiltInCurveSurvivesTheText() {
        val curves = EasingCatalog.families.flatten().map { it.easing } + CurvePresets.map { it.easing }
        for (curve in curves) {
            val back = CurveText.read(CurveText.write(curve))
            assertTrue("$curve became $back", back != null && (curve.isLinear && back.isLinear || EasingCatalog.matches(curve, back)))
        }
    }

    @Test fun mirroringSwapsTimeAndValueAndUndoesItself() {
        val curve = bezier(0.8f, 0f, 0.1f, 1f)
        assertEquals(bezier(0f, 0.8f, 1f, 0.1f), curve.mirrored())
        assertEquals(curve, curve.mirrored()!!.mirrored())
        assertNull(Easing("bounce", emptyList()).mirrored())
    }

    @Test fun holdIsWrittenTheWayTheEngineKnowsIt() {
        val hold = CurvePresets.last().easing
        assertEquals(HoldEasing, hold.toString())
        assertEquals(hold, Easing.parse(HoldEasing))
    }

    @Test fun speedIsTheSlopeOfTheCurve() {
        assertArrayEquals(FloatArray(11) { 1f }, curveSpeed(FloatArray(11) { it / 10f }), 1e-4f)
        val square = curveSpeed(FloatArray(101) { (it / 100f) * (it / 100f) })
        assertEquals(1f, square[50], 1e-3f)
        assertEquals(1.6f, square[80], 1e-3f)
    }

    @Test fun speedHandlesDescribeAndKeepTheCurve() {
        val curve = bezier(0.5f, 0.25f, 0.75f, 0.5f)
        val (leaves, arrives) = curve.speedHandles()
        assertEquals(0.5f, leaves.y, 1e-4f)
        assertEquals(2f, arrives.y, 1e-4f)
        for (handle in listOf(leaves, arrives)) {
            val same = handle.moved(handle.x, handle.y)
            assertTrue(same.p.zip(curve.p).all { (a, b) -> abs(a - b) < 1e-3f })
        }
        assertEquals(bezier(0.5f, 1f, 0.75f, 0.5f), leaves.moved(0.5f, 2f))
        assertTrue(Easing("bounce", emptyList()).speedHandles().isEmpty())
    }
}
