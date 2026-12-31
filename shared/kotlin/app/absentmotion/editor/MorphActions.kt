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

internal fun Scene.withWorldMorph(atlas: WorldAtlas, frame: WorldFrame, look: WorldLook, stations: List<WorldCountry>, at: Int, seconds: Int, names: WorldNames, flags: Map<WorldCountry, FlagPicture> = emptyMap()): Pair<Scene, Long>? {
    val start = stations.firstOrNull() ?: return null
    val targets = stations.drop(1).map { atlas.morphTarget(start, it, frame, travels = true) ?: return null }.ifEmpty { return null }
    val named = names.country(start)
    val (world, shown) = withWorld(atlas, frame, look, listOf(start), at, maxOf(seconds, SECONDS_PER_MORPH * targets.size), names, flags) ?: return null
    val id = world.layer(shown)?.let { it.flaggedLayer ?: it.id }
    val layer = id?.let(world::layer)?.takeIf { it.label == named } ?: return null
    val first = frameAt(layer.startTime)
    val length = frameAt(layer.endTime) - first
    val parts = 4 * targets.size + 1
    val morphed = targets.foldIndexed(world) { i, scene, target ->
        val leaving = first + length * (4 * i + 1) / parts
        val arriving = first + length * (4 * i + 4) / parts
        val changed = scene.withMorph(id, target, leaving, arriving, MORPH_EASING) ?: return null
        val from = if (i == 0) atlas.morphTarget(start, start, frame, travels = true) else targets[i - 1]
        changed.withFlagMorph(id, flags[stations[i + 1]], flagBox(from.orEmpty()) ?: return@foldIndexed changed, flagBox(target) ?: return@foldIndexed changed, leaving, arriving)
    }
    return morphed.update(id) { it.withLabel(stations.joinToString(" → ", transform = names.country)) } to id
}

private const val SECONDS_PER_MORPH = 2
internal const val MORPH_EASING = "cubicBezier 0.42 0.0 0.58 1.0"
