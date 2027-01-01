package app.absentmotion.editor

import app.absentmotion.model.CameraFov
import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.cameraZoomOf
import app.absentmotion.model.canAnimate
import app.absentmotion.model.drawnOutline
import app.absentmotion.model.formatFloats
import app.absentmotion.model.isKeyframed
import app.absentmotion.model.rings
import app.absentmotion.model.withKeyframes
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object MapTilt {
    const val BPM = 99
    internal const val ANGLE = 34f
    internal const val TURN = 13f
    val REACHES = listOf(1.1f, 0.66f, 0.34f)

    internal const val MARK = "map3d"
    internal val SEEN = listOf(0.1233f, 0.2321f, 0.2913f, 0.4801f, 0.5588f, 0.6908f, 0.8276f, 1f)
    private const val VIEW = 2.8f
    private const val SPARE = 1.03f
    internal const val CLOSEST = 0.06f
    internal const val WIDEST = 0.45f

    val start: Float get() = SEEN.first()

    private fun half(width: Int, height: Int) = floatArrayOf(width / min(width, height).toFloat(), height / min(width, height).toFloat())

    private fun distance(width: Int, height: Int) = half(width, height).let { max(VIEW * it[1], sqrt(it[0] * it[0] + it[1] * it[1]) + 0.5f) }

    internal fun perspective(width: Int, height: Int): Float = 1 - ((distance(width, height) - 2) / 40).coerceIn(0f, 1f).pow(1 / 3f)

    internal fun cover(width: Int, height: Int): Pair<Float, Float> {
        val tall = half(width, height)[1]
        val d = distance(width, height)
        val a = abs(ANGLE) * PI.toFloat() / 180
        val scale = (1 + tall * sin(a) / d) * SPARE
        val top = scale * cos(a) * d / (d + tall * sin(a))
        return scale to (top - 1).coerceAtMost(0f) * height / 2 * SPARE
    }

    internal fun seen(first: Float): List<Float> = SEEN.map { exp(ln(first) * ln(it) / ln(SEEN.first())) }
}

class TiltNames(val camera: String, val tilt: String, val credit: String)

class TiltEffects(val copy: XmlNode, val flip: XmlNode)

private fun values(vararg all: Float) = formatFloats(all)

private fun Scene.holding(timing: MapTiming, end: Int): MapTiming? {
    val last = frameAt(end)
    if (timing.beats.last() <= last) return timing
    val room = last - timing.start
    if (room < MapMove.BEATS * 4) return null
    return MapTiming(timing.start, (1..MapMove.BEATS).map { timing.start + room * it / MapMove.BEATS })
}

private fun Layer.isSolid() = kind == "shape" && node["fillType"] == "color"

private fun Layer.isLand() = isSolid() && node["parent"] != null && node.child("path") != null

private fun Layer.activeAtMs(timeMs: Int) = !hidden && timeMs in startTime until endTime

private fun Scene.shapeBox(shape: Layer, timeMs: Int): FlagBox? {
    val box = shape.at(timeMs, fps, drawn = true).drawnOutline()?.rings()?.let(::flagBox) ?: return null
    val pose = place(shape, timeMs)
    return FlagBox(pose.x + (box.x - pose.px) * pose.sx, pose.y + (box.y - pose.py) * pose.sy, box.halfWidth * abs(pose.sx), box.halfHeight * abs(pose.sy))
}

private fun Scene.focus(chosen: Layer?, timeMs: Int): FlagBox {
    fun box(layer: Layer?) = layer?.let { shapeBox(it, timeMs) }?.takeIf { max(it.halfWidth / width, it.halfHeight / height) < 0.45f }
    val shown = layers.filter { it.activeAtMs(timeMs) }
    return box(chosen?.takeIf { it.isSolid() }) ?: box(shown.lastOrNull { it.flaggedLayer != null }?.flaggedLayer?.let(::layer)) ?: box(shown.lastOrNull { it.isLand() }) ?: middle()
}

private fun Scene.middle() = FlagBox(width / 2f, height / 2f, 0f, 0f)

private fun Layer.moves(chosen: Layer?): Boolean = when (kind) {
    "camera" -> element(PropRef.Location)?.isKeyframed == true && (node[MapTilt.MARK] == null || chosen?.isSolid() != true)
    else -> kind == "nullobj" && node[MapMove.MARK] == "true"
}

private fun Scene.flight(camera: Layer, timing: MapTiming, focus: FlagBox): Layer {
    val zoom = cameraZoomOf(60f, max(width, height))
    val wanted = if (focus.halfWidth > 0) max(focus.halfWidth / width, focus.halfHeight / height) * 1.1f else MapTilt.start
    val sizes = MapTilt.seen(wanted.coerceIn(MapTilt.CLOSEST, MapTilt.WIDEST))
    val beats = timing.beats
    val frames = listOf(timing.start) + beats.dropLast(1).flatMap { listOf(it - 1, it) } + (beats.last() - 1)
    fun at(frame: Int) = camera.at(frameStart(frame), fps, drawn = true).t
    val span = (frames.last() - frames.first()).toFloat()
    val places = frames.mapIndexed { i, frame ->
        val turn = MapTilt.TURN * (1 - (frame - frames.first()) / span) * PI.toFloat() / 180
        val wide = sizes[i] * (cos(turn) + sin(turn) * height / width) * width / 2
        val tall = sizes[i] * (cos(turn) + sin(turn) * width / height) * height / 2
        val x = if (wide * 2 >= width) width / 2f else focus.x.coerceIn(wide, width - wide)
        val y = if (tall * 2 >= height) height / 2f else focus.y.coerceIn(tall, height - tall)
        Keyframe(at(frame), values(x, y, -zoom * sizes[i]))
    }
    return camera
        .withElement(CameraFov, XmlNode("fov", mapOf("value" to "60")))
        .withElement(PropRef.Location, XmlNode("location").withKeyframes(places))
        .withElement(PropRef.Rotation, XmlNode("rotation").withKeyframes(listOf(Keyframe(at(frames.first()), values(MapTilt.TURN)), Keyframe(at(frames.last()), "0"))))
}

private fun Scene.newCamera(label: String, start: Int, end: Int) =
    Layer(cameraNode(linkedMapOf("id" to "${freeLayerId()}", "label" to label, "startTime" to "$start", "endTime" to "$end")))

private fun Scene.tilted(effects: TiltEffects, timing: MapTiming, end: Int, label: String): Layer {
    val start = frameStart(timing.start)
    val block = adjustmentBlock(linkedMapOf("id" to "${freeLayerId()}", "label" to label, "startTime" to "$start", "endTime" to "$end", "ignoreCamera" to "true", MapTilt.MARK to "tilt"), width, height, effects.copy)
    val layer = Layer(block)
    val first = 0f
    val last = layer.at(frameStart(timing.beats.last() - 1), fps, drawn = true).t
    val (scale, rise) = MapTilt.cover(width, height)
    val fixed = mapOf("perspective" to values(MapTilt.perspective(width, height)), "rotY" to "0", "shading" to "0", "shine" to "0", "style" to "0", "back" to "0")
    val keyed = mapOf("rotX" to values(MapTilt.ANGLE), "scale" to values(scale), "position" to values(0f, rise))
    val flip = effects.flip.copy(children = effects.flip.children.map { node ->
        val name = node["name"]
        keyed[name]?.let { node.withKeyframes(listOf(Keyframe(first, it), Keyframe(last, it))) } ?: fixed[name]?.let { node.with("value", it) } ?: node
    })
    return layer.copy(node = block.copy(children = block.children + flip))
}

internal fun Scene.with3dMap(chosenId: Long?, timing: MapTiming, effects: TiltEffects, names: TiltNames, centred: Boolean = false): Pair<Scene, Long>? {
    val now = frameStart(timing.start)
    val chosen = chosenId?.let(::layer)?.let { it.flaggedLayer?.let(::layer) ?: it }
    val clean = layers.filter { it.node[MapTilt.MARK] == "tilt" && it.activeAtMs(now) }.fold(this) { scene, old -> scene.remove(old.id) }
    val shown = clean.layers.filter { it.activeAtMs(now) }
    val pictures = shown.filter { it.canAnimate && it.kind != "nullobj" }
    val rig = shown.lastOrNull { it.moves(chosen) } ?: shown.firstOrNull { it.kind == "camera" }
    val end = min(pictures.maxOfOrNull { it.endTime } ?: return null, rig?.endTime ?: Int.MAX_VALUE)
    val time = clean.holding(timing, end) ?: return null
    var next = clean
    if (rig?.moves(chosen) != true) {
        val camera = clean.flight(rig ?: clean.newCamera(names.camera, now, end), time, if (centred) clean.middle() else clean.focus(chosen, now))
        val marked = camera.copy(node = camera.node.with(MapTilt.MARK, "camera"))
        next = if (rig == null) clean.add(marked) else clean.update(rig.id) { marked }
    }
    val below = pictures.lastOrNull { it.label != names.credit } ?: return null
    next = next.addAbove(clean.tilted(effects, time, end, names.tilt), below.id)
    for (credit in pictures.filter { it.label == names.credit }) next = next.update(credit.id) { it.copy(node = it.node.with("ignoreCamera", "true")) }
    return next to (rig?.id ?: next.layers.last { it.node[MapTilt.MARK] == "camera" }.id)
}

class TiltPictures(val maps: List<MediaDeclaration>, val credit: MediaDeclaration)

internal fun Scene.withFlyingMap(pictures: TiltPictures, timing: MapTiming, effects: TiltEffects, names: TiltNames, label: String, detail: String, seconds: Int, lands: MapLands? = null): Pair<Scene, Long>? {
    val start = timing.start
    val end = max(endTimeFor(start, seconds * 1000), frameEnd(timing.beats.last() - 1))
    fun placed(layer: Layer) = layer.copy(node = layer.node.with("startTime", "${frameStart(start)}").with("endTime", "$end"))
    var next = this
    var back: Long? = null
    pictures.maps.forEachIndexed { i, picture ->
        val reach = MapTilt.REACHES.getOrNull(i) ?: return null
        var layer = placed(imageLayer(picture, start, 1) ?: return null).withLabel(if (i == 0) label else detail).withTransform("scale", reach, reach)
        if (i > 0) {
            val seen = timing.beats[pictures.maps.lastIndex - i]
            fun at(frame: Int) = layer.at(frameStart(frame), fps, drawn = true).t
            layer = layer.withElement(PropRef.Opacity, XmlNode("opacity").withKeyframes(listOf(Keyframe(at(max(seen - 5, start)), "1"), Keyframe(at(seen - 1), "0"))))
        }
        next = next.add(layer, listOf(picture))
        back = back ?: layer.id
    }
    next = next.withLands(lands, back ?: return null, MapTilt.REACHES.first() / MapTilt.start)
    next = next.add(placed(imageLayer(pictures.credit, start, 1)?.withLabel(names.credit) ?: return null), listOf(pictures.credit))
    return next.with3dMap(back, timing, effects, names, centred = true)
}
