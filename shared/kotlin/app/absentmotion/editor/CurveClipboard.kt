package app.absentmotion.editor

import app.absentmotion.model.CurveText
import app.absentmotion.model.Easing
import app.absentmotion.model.mirrored
import app.absentmotion.model.reversed

enum class CurvePaste {
    Same, Reversed, Mirrored;

    fun of(curve: Easing): Easing? = when (this) {
        Same -> curve
        Reversed -> if (curve.isLinear) curve else curve.reversed() ?: curve
        Mirrored -> if (curve.isLinear) curve else curve.mirrored()
    }
}

val EditorState.copiedCurve: Easing? get() = CurveText.read(settings.copiedCurve)

val EditorState.canPasteCurve: Boolean get() = canPasteCurve(CurvePaste.Same)

fun EditorState.canPasteCurve(how: CurvePaste): Boolean = keyTarget?.ref?.let { ref -> compatibleCurve(ref, copiedCurve?.let(how::of)) } != null

fun EditorState.copyCurve() {
    settings.copiedCurve = CurveText.write(easing ?: return)
}

fun EditorState.pasteCurve() = pasteCurve(CurvePaste.Same)

fun EditorState.pasteCurve(how: CurvePaste) {
    setEasing(copiedCurve?.let(how::of) ?: return)
}

fun EditorState.pasteCurveToAll() {
    val ref = keyTarget?.ref ?: return
    val curve = compatibleCurve(ref, copiedCurve) ?: return
    editKeyValue { it.withEasingEverywhere(ref, curve) }
}

fun EditorState.curveText(): String = CurveText.write(easing ?: Easing.Linear)

fun EditorState.takeCurveText(text: String?): Boolean {
    val curve = CurveText.read(text)?.let { compatibleCurve(keyTarget?.ref ?: return false, it) } ?: return false
    settings.copiedCurve = CurveText.write(curve)
    setEasing(curve)
    return true
}

fun EditorState.typeCurve() {
    val p = easing?.takeIf { it.type == "cubicBezier" && it.p.size >= 4 && it.prefixes.isEmpty() }?.p ?: listOf(0f, 0f, 1f, 1f)
    val low = if (panel == EditorPanel.Speed) 0f else -2f
    val high = if (panel == EditorPanel.Speed) 1f else 3f
    val fields = listOf(KeypadField("x1", p[0], "", 0f, 1f), KeypadField("y1", p[1], "", low, high), KeypadField("x2", p[2], "", 0f, 1f), KeypadField("y2", p[3], "", low, high))
    keypad = KeypadRequest(fields, 0) { v -> setEasing(Easing("cubicBezier", v.take(4))) }
}
