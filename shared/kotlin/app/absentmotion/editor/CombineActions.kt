package app.absentmotion.editor

import androidx.annotation.StringRes
import app.absentmotion.R
import app.absentmotion.model.Layer
import app.absentmotion.model.Scene
import app.absentmotion.model.ShapeOutlines
import app.absentmotion.model.isSolidShape
import app.absentmotion.model.parseSvgPath
import app.absentmotion.model.signedArea
import app.absentmotion.model.toSvg
import app.absentmotion.model.withHoles
import app.absentmotion.model.withOutline
import kotlin.math.abs

private const val LEAST_AREA = 0.01

enum class ShapeCombine(@StringRes val label: Int, @StringRes val note: Int) {
    Unite(R.string.combine_unite, R.string.combine_unite_note),
    Subtract(R.string.combine_subtract, R.string.combine_subtract_note),
    Intersect(R.string.combine_intersect, R.string.combine_intersect_note),
    Exclude(R.string.combine_exclude, R.string.combine_exclude_note),
}

fun Scene.combinePartners(): List<Layer> = layers.filter { it.isSolidShape && !it.locked }

fun Scene.combined(ids: Set<Long>, how: ShapeCombine, timeMs: Int): ShapeResult {
    val failed = ShapeResult(R.string.combine_failed)
    val chosen = combinePartners().filter { it.id in ids }
    if (chosen.size < 2) return ShapeResult(R.string.combine_two)
    val base = chosen.first()
    val gone = chosen.drop(1).map { it.id }.toSet()
    val rest = gone.fold(unparentChildrenOf(gone, timeMs)) { scene, id -> scene.remove(id) }
    val toBase = rest.worldMatrix(base.id, timeMs)?.inverted() ?: return failed
    val paths = chosen.map { layer ->
        val svg = layerAt(layer.id, timeMs, drawn = true)?.let(ShapeOutlines::drawn) ?: return failed
        if (layer.id == base.id) return@map svg
        val place = worldMatrix(layer.id, timeMs)?.apply { postConcat(toBase) } ?: return failed
        parseSvgPath(svg).mapped(place).joinToString("") { it.toSvg() }
    }
    val svg = paths.reduce { below, above -> ShapeOutlines.combine(below, above, how.ordinal) ?: return failed }
    val outline = parseSvgPath(svg).filter { it.knots.size > 1 && abs(it.signedArea()) > LEAST_AREA }.withHoles(evenOdd = true)
    if (outline.isEmpty()) return ShapeResult(R.string.combine_nothing)
    return ShapeResult(rest.update(base.id) { it.withOutline(outline) })
}

suspend fun EditorState.combineShapes(ids: Set<Long>, how: ShapeCombine): Int? {
    val time = timeMs
    val base = scene.combinePartners().firstOrNull { it.id in ids } ?: return R.string.combine_two
    return applyShape(base.id) { it.combined(ids, how, time) }
}
