package app.absentmotion.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.absentmotion.model.Contour
import app.absentmotion.model.Handle
import app.absentmotion.model.Layer
import app.absentmotion.model.PointGroups
import app.absentmotion.model.XmlNode
import app.absentmotion.model.allPoints

private const val SHAPING_KEY = "point-shape"

class PointShaping(val kind: Shaping, val whole: Boolean, layer: Layer, points: PointGroups, private val picks: PointGroups, private val contour: Int, private val point: Int) {
    val plan = ShapePlan(layer, kind, points)
    val usable: Boolean get() = plan.limit > 0f
    val pointsBefore: Int get() = plan.sizes(contour)
    internal var live by mutableStateOf<Float?>(null)
    private var results by mutableStateOf(emptyList<Pair<XmlNode?, Float>>())

    internal fun amountFor(path: XmlNode?): Float? = if (path == plan.base) 0f else results.firstOrNull { it.first == path }?.second

    internal fun finish(path: XmlNode?) {
        live?.let { amount -> results = results.filter { it.first != path } + (path to amount) }
        live = null
    }

    internal fun follow(mode: PointMode, contours: List<Contour>, amount: Float) {
        mode.contour = contour
        mode.point = plan.indexOf(contour, point, amount)
        if (mode.handle != Handle.Add) mode.handle = Handle.Main
        if (mode.multi) mode.picks = PointPicks.of(contours, plan.picksAfter(picks, amount))
    }
}

private fun EditorState.shapedLayer(mode: PointMode): Layer? = scene.layerAt(mode.layerId, sampleMs, drawn = true)

fun EditorState.openShaping(mode: PointMode, kind: Shaping, whole: Boolean) {
    val layer = shapedLayer(mode) ?: return
    val contours = pointContours(mode)
    val picks = mode.pickedPoints(contours)
    val knots = contours.getOrNull(mode.contour)?.knots.orEmpty()
    val points = when {
        whole || kind == Shaping.Simplify -> if (knots.isEmpty()) emptyMap() else mapOf(mode.contour to contours[mode.contour].allPoints())
        mode.multi -> picks
        mode.handle != Handle.Add && mode.point in knots.indices -> mapOf(mode.contour to setOf(mode.point))
        else -> emptyMap()
    }
    mode.shaping = PointShaping(kind, whole, layer, points, picks, mode.contour, mode.point)
}

fun EditorState.closeShaping(mode: PointMode) {
    endShaping(mode)
    mode.shaping = null
}

internal fun EditorState.renewShaping(mode: PointMode) {
    mode.shaping?.let { openShaping(mode, it.kind, it.whole) }
}

fun EditorState.shapingAmount(mode: PointMode): Float =
    mode.shaping?.let { it.live ?: it.amountFor(shapedLayer(mode)?.node?.child("path")) } ?: 0f

fun EditorState.shapePoints(mode: PointMode, amount: Float) {
    val open = mode.shaping ?: return
    if (open.live == null && open.amountFor(shapedLayer(mode)?.node?.child("path")) == null) openShaping(mode, open.kind, open.whole)
    val shaping = mode.shaping?.takeIf { it.usable } ?: return
    shaping.live = amount
    edit(SHAPING_KEY) { s -> s.update(mode.layerId, sampleMs, drawn = true) { shaping.plan.shaped(it, amount) } }
    shaping.follow(mode, pointContours(mode), amount)
}

fun EditorState.endShaping(mode: PointMode) {
    val shaping = mode.shaping?.takeIf { it.live != null } ?: return
    shaping.finish(shapedLayer(mode)?.node?.child("path"))
    endGesture()
}
