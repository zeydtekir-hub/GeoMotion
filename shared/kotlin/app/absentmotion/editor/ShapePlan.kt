package app.absentmotion.editor

import app.absentmotion.model.Contour
import app.absentmotion.model.CornerRounding
import app.absentmotion.model.Layer
import app.absentmotion.model.PathSimplify
import app.absentmotion.model.PointGroups
import app.absentmotion.model.XmlNode
import app.absentmotion.model.contours
import app.absentmotion.model.reach
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.withEveryShape

enum class Shaping { Round, Simplify }

private const val LOOSEST = 0.1f

class ShapePlan(layer: Layer, private val kind: Shaping, points: PointGroups) {
    internal val base: XmlNode? = layer.node.child("path")
    private val shapes = layer.shapeKeys.map { it.contours }.ifEmpty { listOf(layer.contours ?: emptyList()) }
    private val corners = if (kind == Shaping.Round) CornerRounding(shapes, points) else null
    private val paths = if (kind == Shaping.Simplify) points.keys.filter { c -> shapes.all { c in it.indices } }.associateWith { c -> PathSimplify(shapes.map { it[c] }) }.filterValues { it.usable } else emptyMap()
    private var last: Pair<Float, Map<Int, List<Int>>>? = null

    val limit: Float = corners?.limit ?: (paths.keys.maxOfOrNull { c -> shapes.maxOf { listOf(it[c]).reach() } }?.times(LOOSEST) ?: 0f)

    fun strength(amount: Float): Float = amount.coerceIn(0f, 1f).let { if (kind == Shaping.Simplify) it * it else it } * limit

    fun shaped(layer: Layer, amount: Float): Layer {
        val original = layer.copy(node = layer.node.withChild("path", base ?: return layer))
        val strength = strength(amount)
        if (strength <= 0f) return original
        val kept = kept(strength)
        return original.withEveryShape { shape ->
            corners?.rounded(shape, strength) ?: shape.mapIndexed { i, c -> kept[i]?.let { paths.getValue(i).simplified(c, it, strength) } ?: c }
        }
    }

    fun indexOf(contour: Int, point: Int, amount: Float): Int {
        val strength = strength(amount)
        if (strength <= 0f) return point
        return corners?.indexOf(contour, point) ?: kept(strength)[contour]?.indexOfLast { it <= point }?.coerceAtLeast(0) ?: point
    }

    fun picksAfter(picks: PointGroups, amount: Float): PointGroups {
        val strength = strength(amount)
        if (strength <= 0f) return picks
        val kept = kept(strength)
        return picks.mapValues { (c, chosen) ->
            corners?.let { r -> chosen.flatMap { i -> r.indexOf(c, i).let { if (r.isCorner(c, i)) listOf(it, it + 1) else listOf(it) } }.toSet() }
                ?: kept[c]?.let { left -> left.indices.filter { left[it] in chosen }.toSet() } ?: chosen
        }
    }

    private fun kept(tolerance: Float): Map<Int, List<Int>> = last?.takeIf { it.first == tolerance }?.second
        ?: paths.mapValues { it.value.kept(tolerance) }.also { last = tolerance to it }

    internal fun sizes(contour: Int): Int = shapes.first().getOrNull(contour)?.knots?.size ?: 0
}
