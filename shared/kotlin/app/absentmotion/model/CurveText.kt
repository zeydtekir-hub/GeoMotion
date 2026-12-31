package app.absentmotion.model

import app.absentmotion.R

private val CssCurves = mapOf(
    "linear" to Easing.Linear,
    "ease" to bezier(0.25f, 0.1f, 0.25f, 1f),
    "ease-in" to bezier(0.42f, 0f, 1f, 1f),
    "ease-out" to bezier(0f, 0f, 0.58f, 1f),
    "ease-in-out" to bezier(0.42f, 0f, 0.58f, 1f),
)

private val CssCall = Regex("""cubic-bezier\s*\((.*)\)""", RegexOption.IGNORE_CASE)
private val OwnCurves = setOf("cubicBezier", "bounce", "elastic", "cyclic", "random", "step", "elasticStep")
private val Heights = -2f..3f

private fun bezier(x1: Float, y1: Float, x2: Float, y2: Float) = Easing("cubicBezier", listOf(x1, y1, x2, y2))

private fun plain(value: Float): String = value.toString().removeSuffix(".0")

private fun numbers(text: String): Easing? {
    val parts = when {
        ';' in text -> text.replace(',', '.').split(';')
        ',' in text -> text.split(',')
        else -> text.trim().split(Regex("\\s+"))
    }
    val v = parts.map { it.trim().finiteFloat() ?: return null }
    if (v.size != 4 || v[0] !in 0f..1f || v[2] !in 0f..1f || v[1] !in Heights || v[3] !in Heights) return null
    return bezier(v[0], v[1], v[2], v[3])
}

object CurveText {
    fun write(easing: Easing): String {
        val curve = if (easing.type == "cubicBezier" && easing.prefixes.count { it == "reverse" } % 2 == 1) easing.copy(prefixes = emptyList()).reversed() ?: easing else easing
        return when {
            curve.isLinear -> "linear"
            curve.type == "cubicBezier" && curve.p.size >= 4 -> "cubic-bezier(${curve.p.take(4).joinToString(", ", transform = ::plain)})"
            else -> curve.toString()
        }
    }

    fun read(text: String?): Easing? {
        val trimmed = text?.trim()?.removeSuffix(";")?.trim()?.takeIf { it.length in 1..200 } ?: return null
        CssCurves[trimmed.lowercase()]?.let { return it }
        CssCall.find(trimmed)?.let { return numbers(it.groupValues[1]) }
        val own = Easing.parse(trimmed)
        if (own.type in OwnCurves) return own
        return numbers(trimmed)
    }
}

fun Easing.mirrored(): Easing? {
    if (type != "cubicBezier" || p.size < 4 || isLinear || "reverse" in prefixes) return null
    return copy(p = listOf(p[1].coerceIn(0f, 1f), p[0], p[3].coerceIn(0f, 1f), p[2])).takeUnless { EasingCatalog.matches(it, this) }
}

val CurvePresets: List<EasingPreset> = listOf(
    EasingPreset(R.string.curve_expo_in, bezier(0.7f, 0f, 0.84f, 0f)),
    EasingPreset(R.string.curve_expo_out, bezier(0.16f, 1f, 0.3f, 1f)),
    EasingPreset(R.string.curve_expo_in_out, bezier(0.87f, 0f, 0.13f, 1f)),
    EasingPreset(R.string.curve_back_in, bezier(0.36f, 0f, 0.66f, -0.56f)),
    EasingPreset(R.string.curve_back_out, bezier(0.34f, 1.56f, 0.64f, 1f)),
    EasingPreset(R.string.curve_back_in_out, bezier(0.68f, -0.6f, 0.32f, 1.6f)),
    EasingPreset(R.string.curve_hold, Easing("step", listOf(1f, 0f))),
)
