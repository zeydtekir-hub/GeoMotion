package app.absentmotion.editor

import app.absentmotion.R
import app.absentmotion.model.CURVE_TOLERANCE
import app.absentmotion.model.Contour
import app.absentmotion.model.Layer
import app.absentmotion.model.Pt
import app.absentmotion.model.Scene
import app.absentmotion.model.contours
import app.absentmotion.model.drawnOutline
import app.absentmotion.model.isShapeAnimated
import app.absentmotion.model.isShapeTemplate
import app.absentmotion.model.isSolidShape
import app.absentmotion.model.rings
import app.absentmotion.model.roundsCorners
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.withOutline
import app.absentmotion.platform.Matrix
import kotlin.math.abs
import kotlin.math.sqrt

class MorphWish(val target: Long, val frames: Int, val travels: Boolean, val hides: Boolean)

fun Scene.morphTargets(id: Long): List<Layer> = if (layer(id)?.locked != false) emptyList() else layers.filter { it.isSolidShape && it.id != id }

fun Scene.morphRoom(id: Long, frame: Int): Int {
    val layer = layer(id) ?: return 0
    return if (frame < firstShownFrame(layer.startTime)) 0 else (lastShownFrame(layer.endTime) - frame).coerceAtLeast(0)
}

private val Layer.hasMorph: Boolean get() = isShapeAnimated && shape.isEmpty() && !isShapeTemplate

private fun List<Contour>.middle(): Pt {
    val points = flatMap { contour -> contour.knots.map { it.p } }
    return Pt((points.minOf { it.x } + points.maxOf { it.x }) / 2, (points.minOf { it.y } + points.maxOf { it.y }) / 2)
}

private val Matrix.size: Float get() = FloatArray(9).also(::getValues).let { sqrt(abs(it[0] * it[4] - it[1] * it[3])) }

fun Scene.withShapeMorph(id: Long, wish: MorphWish, frame: Int): ShapeResult {
    val failed = ShapeResult(R.string.morph_failed)
    val layer = layerAt(id, frameStart(frame), drawn = true)?.takeIf { it.isSolidShape && !it.locked } ?: return failed
    val frames = minOf(wish.frames, morphRoom(id, frame))
    if (frames <= 0) return ShapeResult(R.string.morph_no_time)
    val chained = layer.hasMorph
    if (chained && layer.roundsCorners) return ShapeResult(R.string.morph_rounded)
    if (chained && layer.shapeKeys.last().let { frameAt(layer.timeOf(it.t)) } > frame) return ShapeResult(R.string.morph_later)
    val now = (if (chained) layer.contours else layer.drawnOutline())?.ifEmpty { null } ?: return failed
    val end = frameStart(frame + frames)
    val place = worldMatrix(id, end) ?: return failed
    val toLayer = place.inverted() ?: return failed
    val there = worldMatrix(wish.target, end) ?: return failed
    val goal = layerAt(wish.target, end, drawn = true)?.drawnOutline()?.ifEmpty { null }?.mapped(there) ?: return failed
    if ((now + goal).any { !it.closed }) return ShapeResult(R.string.morph_open)
    val way = if (wish.travels) Pt(0f, 0f) else now.mapped(place).middle() - goal.middle()
    val tolerance = CURVE_TOLERANCE / place.size.coerceAtLeast(0.01f)
    val target = goal.map { contour -> contour.copy(knots = contour.knots.map { it.movedBy(way) }) }.mapped(toLayer).rings(tolerance) ?: return failed
    val still = if (chained) this else update(id) { it.withOutline(now) }
    val morphed = still.withMorph(id, target, frame, frame + frames, MORPH_EASING, tolerance) ?: return failed
    val flagged = morphed.withFlagMorph(id, flagAt(wish.target, frame + frames)?.let(::flagPicture),
        now.rings(tolerance)?.let(::flagBox) ?: return failed, flagBox(target) ?: return failed, frame, frame + frames)
    return ShapeResult(if (wish.hides && layer(wish.target)?.locked == false) flagged.update(wish.target) { it.withHidden(true) } else flagged)
}

suspend fun EditorState.morphShape(id: Long, wish: MorphWish): Int? {
    val from = frame
    return applyShape(id) { it.withShapeMorph(id, wish, from) }
}
