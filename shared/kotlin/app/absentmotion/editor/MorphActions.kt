package app.absentmotion.editor

import app.absentmotion.model.CURVE_TOLERANCE
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.withMorph

fun WorldAtlas.morphTarget(from: WorldCountry, to: WorldCountry, frame: WorldFrame, travels: Boolean): List<FloatArray>? {
    val target = Outline(outline(to, frame, COUNTRY_DETAIL).ifEmpty { return null })
    val origin = if (travels) Outline(outline(from, frame, COUNTRY_DETAIL).ifEmpty { return null }) else target
    return target.rings.map { ring -> FloatArray(ring.size) { ring[it] - if (it % 2 == 0) origin.x else origin.y } }
}

fun Scene.withMorph(id: Long, target: List<FloatArray>, firstFrame: Int, lastFrame: Int, easing: String? = null, tolerance: Float = CURVE_TOLERANCE): Scene? {
    val layer = layer(id) ?: return null
    if (layer.locked || layer.kind != "shape") return null
    fun time(frame: Int) = layer.at(frameStart(frame), fps, drawn = true).t.coerceIn(0f, 1f)
    val start = layer.shapeKeys.lastOrNull()?.t?.takeIf { frameAt(layer.timeOf(it)) == firstFrame } ?: time(firstFrame)
    val morphed = layer.withMorph(target, start, time(lastFrame), easing, tolerance) ?: return null
    return update(id) { it.copy(node = morphed.node) }
}

internal fun Scene.withWorldMorph(atlas: WorldAtlas, frame: WorldFrame, look: WorldLook, from: Int, to: Int, at: Int, seconds: Int, names: WorldNames): Pair<Scene, Long>? {
    val start = atlas.countries.getOrNull(from) ?: return null
    val end = atlas.countries.getOrNull(to) ?: return null
    val target = atlas.morphTarget(start, end, frame, travels = true) ?: return null
    val label = "${names.country(start)} → ${names.country(end)}"
    val (world, id) = withWorld(atlas, frame, look, listOf(from), at, seconds, names) ?: return null
    val layer = world.layer(id)?.takeIf { it.label == names.country(start) } ?: return null
    val first = frameAt(layer.startTime)
    val length = frameAt(layer.endTime) - first
    val morphed = world.withMorph(id, target, first + length / 5, first + length * 4 / 5, MORPH_EASING) ?: return null
    return morphed.update(id) { it.withLabel(label) } to id
}

internal const val MORPH_EASING = "cubicBezier 0.42 0.0 0.58 1.0"
