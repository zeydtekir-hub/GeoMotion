package app.absentmotion.model

val StrokeLines = listOf("solid", "dashed", "dotted")

data class StrokeDashes(val line: String, val dash: Float, val gap: Float, val offset: Float) {
    val gapped get() = line != "solid"
}

private const val DASH = 16f
private const val GAP = 12f

val Layer.strokeDashes: StrokeDashes
    get() = StrokeDashes(node.child("path-stroke")?.get("line")?.takeIf { it in StrokeLines } ?: "solid",
        number("path-stroke/dash", DASH), number("path-stroke/gap", GAP), number("path-stroke/dash-offset", 0f))

val Layer.takesDashes: Boolean get() = kind == "shape" || kind == "text"

fun Layer.withStrokeLine(line: String): Layer {
    val stroke = node.child("path-stroke") ?: return this
    if (line == "solid" || line !in StrokeLines) return copy(node = node.withChild("path-stroke", stroke.with("line", null)))
    val width = this.stroke.width
    val lengths = listOf("dash" to maxOf(width * 4, 4f), "gap" to maxOf(width * if (line == "dotted") 1.5f else 3f, 3f), "dash-offset" to 0f)
    val filled = lengths.fold(stroke.with("line", line)) { s, (name, v) -> if (s.child(name) != null) s else s.withChild(name, XmlNode(name, mapOf("value" to formatNumber(v)))) }
    return copy(node = node.withChild("path-stroke", filled))
}
