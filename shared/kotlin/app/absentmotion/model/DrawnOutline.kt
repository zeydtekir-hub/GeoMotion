package app.absentmotion.model

private val Layer.isPlainPath: Boolean get() = kind == "shape" && shape.isEmpty() && outlineShape == null

private val XmlNode.roundsCorners: Boolean get() = name == "property" && this["name"] == "roundCorners"

val Layer.roundsCorners: Boolean
    get() = node.children.any { it.roundsCorners && (it.isKeyframed || (it["value"]?.finiteFloat() ?: 0f) > 0f) }

val Layer.isSolidShape: Boolean get() = kind == "shape" && shape != ".line" && mediaFill == null

fun Layer.drawnOutline(): List<Contour>? {
    if (kind != "shape") return null
    if (isPlainPath && !roundsCorners) contours?.singleOrNull()?.let { return listOf(it) }
    return parseSvgPath(ShapeOutlines.drawn(this) ?: return null).filter { it.knots.size > 1 }.withHoles(evenOdd = true)
}

fun Layer.withOutline(contours: List<Contour>): Layer {
    val plain = isPlainPath
    val kept = node.children.filter { it.name != "path" && (it.name != "property" || plain && !it.roundsCorners) }
    return copy(node = node.copy(attrs = node.attrs - setOf("s", "outlineShape", "outlineMark"), children = kept)).withContours(contours)
}
