package app.absentmotion.editor

import app.absentmotion.model.Contour
import app.absentmotion.model.Handle
import app.absentmotion.model.PointGroups
import app.absentmotion.model.Pt
import app.absentmotion.model.allPoints
import app.absentmotion.model.pointCount
import app.absentmotion.model.reversedIndex
import app.absentmotion.model.withDirectionReversed
import app.absentmotion.model.withPointsMirrored
import app.absentmotion.model.withPointsMoved
import app.absentmotion.model.withPointsRemoved
import app.absentmotion.model.withPointsSharp
import app.absentmotion.model.withPointsSmoothed

class PointPicks(val points: PointGroups = emptyMap(), private val sizes: List<Int> = emptyList()) {
    fun fits(contours: List<Contour>): Boolean = sizes == contours.sizes()

    fun toggled(contours: List<Contour>, contour: Int, point: Int): PointPicks {
        val own = held(contours)
        val row = own[contour].orEmpty()
        return of(contours, own + (contour to if (point in row) row - point else row + point))
    }

    fun toggledContour(contours: List<Contour>, contour: Int): PointPicks {
        val all = contours.getOrNull(contour)?.allPoints().orEmpty()
        val own = held(contours)
        return of(contours, own + (contour to if (own[contour] == all) emptySet() else all))
    }

    fun held(contours: List<Contour>): PointGroups = if (fits(contours)) points else emptyMap()

    companion object {
        private fun List<Contour>.sizes() = map { it.knots.size }.filter { it > 0 }

        fun of(contours: List<Contour>, points: PointGroups) = PointPicks(points.filterValues { it.isNotEmpty() }, contours.sizes())
    }
}

internal fun PointMode.pickedPoints(contours: List<Contour>): PointGroups = if (multi) picks.held(contours) else emptyMap()

fun PointMode.isPicked(contours: List<Contour>, contour: Int, point: Int): Boolean = pickedPoints(contours)[contour]?.contains(point) == true

fun PointMode.pickCount(contours: List<Contour>): Int = pickedPoints(contours).pointCount

fun PointMode.holdsWholeContour(contours: List<Contour>): Boolean =
    contours.getOrNull(contour)?.knots?.size?.let { it > 0 && pickedPoints(contours)[contour]?.size == it } == true

fun PointMode.picksAreSharp(contours: List<Contour>): Boolean = pickedPoints(contours).any { (c, chosen) -> chosen.any { contours[c].knots[it].sharp } }

internal fun PointMode.leaveMulti() {
    multi = false
    picks = PointPicks()
    shaping = null
}

fun EditorState.toggleMulti(mode: PointMode) {
    if (mode.multi) {
        mode.multi = false
        mode.picks = PointPicks()
        val knots = pointContours(mode).getOrNull(mode.contour)?.knots.orEmpty()
        mode.point = mode.point.coerceIn(minOf(0, knots.lastIndex), maxOf(0, knots.lastIndex))
    } else {
        val contours = pointContours(mode)
        val knots = contours.getOrNull(mode.contour)?.knots?.takeIf { it.isNotEmpty() } ?: return
        val start = mode.point.takeIf { mode.handle != Handle.Add && it in knots.indices }
        mode.point = mode.point.coerceIn(knots.indices)
        mode.handle = Handle.Main
        mode.multi = true
        mode.picks = PointPicks.of(contours, if (start == null) emptyMap() else mapOf(mode.contour to setOf(start)))
    }
    renewShaping(mode)
}

fun EditorState.togglePick(mode: PointMode, contour: Int, point: Int) {
    if (!mode.multi) return
    mode.picks = mode.picks.toggled(pointContours(mode), contour, point)
    mode.contour = contour
    mode.point = point
    mode.handle = Handle.Main
    renewShaping(mode)
}

fun EditorState.toggleContourPick(mode: PointMode) {
    if (!mode.multi) toggleMulti(mode)
    if (!mode.multi) return
    mode.picks = mode.picks.toggledContour(pointContours(mode), mode.contour)
    renewShaping(mode)
}

fun EditorState.choosePoint(mode: PointMode, point: Int) = choose(mode, point, Handle.Main)

fun EditorState.chooseHandle(mode: PointMode, point: Int, out: Boolean) = choose(mode, point, if (out) Handle.Out else Handle.In)

private fun EditorState.choose(mode: PointMode, point: Int, handle: Handle) {
    mode.point = point
    mode.handle = handle
    renewShaping(mode)
}

internal fun EditorState.leadPick(mode: PointMode): Boolean {
    val contours = pointContours(mode)
    if (mode.isPicked(contours, mode.contour, mode.point)) return true
    val (contour, chosen) = mode.pickedPoints(contours).entries.firstOrNull() ?: return false
    mode.contour = contour
    mode.point = chosen.first()
    return true
}

internal fun EditorState.movePicks(mode: PointMode, to: Pt, key: Any?) {
    change(mode, key) { list ->
        val lead = list.getOrNull(mode.contour)?.knots?.getOrNull(mode.point) ?: return@change list
        list.withPointsMoved(mode.pickedPoints(list), to - lead.p)
    }
}

internal fun EditorState.deletePicks(mode: PointMode) {
    val points = mode.pickedPoints(pointContours(mode))
    if (points.isEmpty()) return
    reshape(mode) { it.withPointsRemoved(points) }
    mode.picks = PointPicks()
    val left = pointContours(mode)
    mode.contour = mode.contour.coerceIn(0, maxOf(left.indexOfLast { it.knots.isNotEmpty() }, 0))
    val knots = left.getOrNull(mode.contour)?.knots.orEmpty()
    mode.point = mode.point.coerceIn(0, maxOf(knots.lastIndex, 0))
    if (knots.isEmpty()) selectAdd(mode, mode.contour, -1) else renewShaping(mode)
}

internal fun PointMode.targets(contours: List<Contour>): PointGroups =
    pickedPoints(contours).ifEmpty { contours.getOrNull(contour)?.allPoints()?.takeIf { it.isNotEmpty() }?.let { mapOf(contour to it) }.orEmpty() }

internal fun EditorState.togglePickedCurves(mode: PointMode) {
    val contours = pointContours(mode)
    if (mode.pickCount(contours) > 0) if (mode.picksAreSharp(contours)) smoothPoints(mode) else sharpenPoints(mode)
}

fun EditorState.smoothPoints(mode: PointMode) = change(mode) { it.withPointsSmoothed(mode.targets(it)) }

fun EditorState.sharpenPoints(mode: PointMode) = change(mode) { it.withPointsSharp(mode.targets(it)) }

fun EditorState.mirrorPoints(mode: PointMode, horizontal: Boolean) = change(mode) { it.withPointsMirrored(mode.targets(it), horizontal) }

fun EditorState.reverseContour(mode: PointMode) {
    val contours = pointContours(mode)
    val own = contours.getOrNull(mode.contour)?.takeIf { it.knots.size > 1 } ?: return
    reshape(mode) { list -> list.mapIndexed { i, c -> if (i == mode.contour) c.withDirectionReversed() else c } }
    val points = mode.pickedPoints(contours)
    if (mode.point in own.knots.indices) mode.point = own.reversedIndex(mode.point)
    if (mode.handle == Handle.In) mode.handle = Handle.Out else if (mode.handle == Handle.Out) mode.handle = Handle.In
    if (mode.multi) mode.picks = PointPicks.of(contours, points.mapValues { (c, chosen) -> if (c == mode.contour) chosen.map(own::reversedIndex).toSet() else chosen })
}
