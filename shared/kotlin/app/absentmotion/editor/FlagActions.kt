package app.absentmotion.editor

import app.absentmotion.model.HoldEasing
import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.drawnOutline
import app.absentmotion.model.formatFloats
import app.absentmotion.model.keyframes
import app.absentmotion.model.rings
import app.absentmotion.model.withKeyframes
import kotlin.math.abs

private const val FLAG = "flag"
private const val ISLANDS_REACH = 2f
private const val MARGIN = 1.02f

class FlagPicture(val media: MediaDeclaration, val label: String)

internal class FlagBox(val x: Float, val y: Float, val halfWidth: Float, val halfHeight: Float) {
    fun covered(ratio: Float): FlagBox {
        val width = maxOf(halfWidth, halfHeight * ratio)
        return FlagBox(x, y, width, width / ratio)
    }
}

internal fun flagBox(rings: List<FloatArray>): FlagBox? {
    fun FloatArray.box() = floatArrayOf(
        indices.step(2).minOf { this[it] }, indices.step(2).minOf { this[it + 1] },
        indices.step(2).maxOf { this[it] }, indices.step(2).maxOf { this[it + 1] },
    )
    fun FloatArray.area() = (this[2] - this[0]) * (this[3] - this[1])
    val boxes = rings.filter { it.size >= 6 }.map { it.box() }.sortedByDescending { it.area() }
    val mainland = boxes.firstOrNull() ?: return null
    val limit = mainland.area() * ISLANDS_REACH
    val box = boxes.fold(mainland) { all, next ->
        floatArrayOf(minOf(all[0], next[0]), minOf(all[1], next[1]), maxOf(all[2], next[2]), maxOf(all[3], next[3])).takeIf { it.area() <= limit } ?: all
    }
    return FlagBox((box[0] + box[2]) / 2, (box[1] + box[3]) / 2, maxOf((box[2] - box[0]) / 2 * MARGIN, 1f), maxOf((box[3] - box[1]) / 2 * MARGIN, 1f))
}

val Layer.flaggedLayer: Long? get() = node["parent"]?.toLongOrNull()?.takeIf { node[FLAG] == "true" }

fun Scene.flags(id: Long): List<Layer> = layers.filter { it.flaggedLayer == id }

fun Scene.withTheirFlags(ids: Set<Long>): Set<Long> = ids + layers.filter { it.flaggedLayer in ids }.map { it.id }

fun Scene.flagAt(id: Long, frame: Int): Layer? =
    flags(id).map { it.at(frameStart(frame), fps, drawn = true) }.lastOrNull { !it.hidden && it.opacity > 0.01f }

private val MediaDeclaration.ratio: Float get() = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1)

private val Layer.flagSize: FloatArray get() = prop("size")?.takeIf { it.size >= 2 } ?: floatArrayOf(1f, 1f)

private fun Layer.shownBox(): FlagBox = FlagBox(location[0], location[1], flagSize[0] * scale[0], flagSize[1] * scale[1])

private fun Scene.flagLayer(id: Long, flag: FlagPicture, box: FlagBox): Layer? {
    val owner = layer(id) ?: return null
    val shown = box.covered(flag.media.ratio)
    return Layer(XmlNode("shape", linkedMapOf(
        "id" to "${freeLayerId()}", "label" to flag.label, "startTime" to "${owner.startTime}", "endTime" to "${owner.endTime}",
        "fillType" to "media", "fillImage" to flag.media.uri, "mediaFillMode" to "fill", "s" to ".rect",
        "parent" to "$id", "clippingMask" to "true", FLAG to "true",
    ))).withTransform("location", shown.x, shown.y, 0f).withProp("size", "vec2", shown.halfWidth, shown.halfHeight)
}

internal fun Scene.flagPicture(flag: Layer): FlagPicture? = flag.mediaFill?.let { media(it.uri) }?.let { FlagPicture(it, flag.label) }

private fun Scene.placed(flag: Layer, picture: FlagPicture, id: Long): Scene = withMedia(picture.media).addAbove(flag, id)

internal fun Scene.withFlag(id: Long, flag: FlagPicture, box: FlagBox): Scene = flagLayer(id, flag, box)?.let { placed(it, flag, id) } ?: this

fun Scene.withFlag(id: Long, flag: FlagPicture, frame: Int): Scene? {
    val owner = layerAt(id, frameStart(frame), drawn = true)?.takeIf { !it.locked } ?: return null
    val old = flagAt(id, frame)
    if (old == null) return withFlag(id, flag, flagBox(owner.drawnOutline()?.rings() ?: return null) ?: return null)
    val size = old.flagSize.let { FlagBox(0f, 0f, it[0], it[1]) }.covered(flag.media.ratio)
    return withMedia(flag.media).update(old.id) { layer ->
        layer.copy(node = layer.node.with("fillImage", flag.media.uri).with("label", flag.label)).withProp("size", "vec2", size.halfWidth, size.halfHeight)
    }
}

fun Scene.withoutFlag(id: Long, frame: Int): Scene = flagAt(id, frame)?.let { remove(it.id) } ?: this

private fun Layer.led(ref: PropRef, start: Keyframe, end: Keyframe): Layer {
    val element = element(ref) ?: XmlNode(ref.name)
    val kept = element.keyframes.filter { it.t < start.t - 1e-6f || it.t > end.t + 1e-6f }
    val arriving = element.keyframes.firstOrNull { abs(it.t - start.t) <= 1e-6f }
    return withElement(ref, element.withKeyframes(kept + (arriving?.copy(v = start.v) ?: start) + end))
}

private fun Layer.travelled(goal: FlagBox, start: Float, end: Float): Layer {
    val size = flagSize
    val ratio = size[0] / size[1]
    val now = copy(t = start)
    val shown = goal.covered(ratio)
    val factor = shown.halfWidth / size[0]
    return led(PropRef.Location, Keyframe(start, formatFloats(now.location)), Keyframe(end, formatFloats(floatArrayOf(shown.x, shown.y, 0f)), MORPH_EASING))
        .led(PropRef.Scale, Keyframe(start, formatFloats(now.scale)), Keyframe(end, formatFloats(floatArrayOf(factor, factor)), MORPH_EASING))
}

private fun Layer.faded(from: Float, to: Float, start: Float, end: Float, easing: String): Layer =
    led(PropRef.Opacity, Keyframe(start, formatFloats(floatArrayOf(from))), Keyframe(end, formatFloats(floatArrayOf(to)), easing))

internal fun Scene.withFlagMorph(id: Long, next: FlagPicture?, from: FlagBox, goal: FlagBox, firstFrame: Int, lastFrame: Int): Scene {
    val old = flagAt(id, firstFrame)
    if (old == null && next == null) return this
    fun Layer.time(frame: Int) = at(frameStart(frame), fps, drawn = true).t.coerceIn(0f, 1f)
    var scene = this
    if (old != null) {
        val start = old.time(firstFrame)
        val end = old.time(lastFrame)
        scene = scene.update(old.id) { it.travelled(goal, start, end).faded(old.opacity, 0f, start, end, if (next == null) MORPH_EASING else HoldEasing) }
    }
    val fresh = next?.let { scene.flagLayer(id, it, old?.shownBox() ?: from) } ?: return scene
    val start = fresh.time(firstFrame)
    val end = fresh.time(lastFrame)
    return scene.placed(fresh.travelled(goal, start, end).faded(0f, 1f, start, end, MORPH_EASING), next, id)
}
