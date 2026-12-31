package app.absentmotion.editor

import app.absentmotion.model.HoldEasing
import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.applyingToChildren
import app.absentmotion.model.formatFloats
import app.absentmotion.model.withKeyframes
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

object MapMove {
    const val BEATS = 4
    const val BPM = 87
    const val SLOWEST = 60
    const val FASTEST = 200

    internal const val DRIFT = 0.82f
    internal const val JUMP = 0.93f
    internal const val TURN_PER_BEAT = 2.15f
    internal const val SHAKE = 0.11f
    internal const val FLASH = 0.6f
    internal const val MARK = "mapMove"
    private const val CALMEST_BEAT_MS = 280

    internal val farthest: Float get() = 1 / (DRIFT.pow(BEATS) * JUMP.pow(BEATS - 1))

    private fun margin(width: Int, height: Int, shaken: Boolean): Float {
        val shape = maxOf(width, height).toFloat() / minOf(width, height).coerceAtLeast(1)
        val turned = shape * tan(TURN_PER_BEAT * BEATS / 2 * PI.toFloat() / 180)
        return 1 + turned + if (shaken) 2 * SHAKE else 0f
    }

    fun wide(width: Int, height: Int): Float = farthest * margin(width, height, shaken = true)

    fun near(width: Int, height: Int): Float = maxOf(margin(width, height, shaken = true), margin(width, height, shaken = false) / (DRIFT * DRIFT * JUMP))

    internal fun markedBeats(scene: Scene, start: Int): List<Int>? {
        val beats = ArrayList<Int>(BEATS)
        var last = scene.frameStart(start)
        for (mark in scene.bookmarks) {
            if (mark - last < CALMEST_BEAT_MS) continue
            beats += scene.frameAt(mark)
            last = mark
            if (beats.size == BEATS) return beats
        }
        return null
    }

    internal fun countedBeats(scene: Scene, start: Int, bpm: Int): List<Int> {
        val beat = 60f / bpm.coerceIn(SLOWEST, FASTEST) * scene.fps
        return (1..BEATS).map { start + (it * beat).roundToInt().coerceAtLeast(it * 2) }
    }
}

class MapPictures(val wide: MediaDeclaration, val near: MediaDeclaration, val credit: MediaDeclaration)

class MapNames(val map: String, val detail: String, val credit: String, val camera: String)

private const val JUMP_LEAD_MS = 0.3f

private fun even(factor: Float): String {
    val k = -ln(factor)
    val first = k / (1 - exp(-k)) / 3
    val last = 1 - k * exp(-k) / (1 - exp(-k)) / 3
    return "cubicBezier 0.333333 $first 0.666667 $last"
}

private fun effect(id: String, vararg properties: XmlNode) = XmlNode("effect", linkedMapOf("id" to id, "hidden" to "false"), properties.toList())

private fun fixed(name: String, type: String, value: String) = XmlNode("property", linkedMapOf("name" to name, "type" to type, "value" to value))

private fun keyed(name: String, keys: List<Keyframe>) = XmlNode("property", linkedMapOf("name" to name, "type" to "float")).withKeyframes(keys)

private fun number(value: Float) = formatFloats(floatArrayOf(value))

private fun swell(start: Float, calm: Float, rising: Float, end: Float, first: Float, last: Float) = listOf(
    Keyframe(start, number(first)),
    Keyframe(calm, number(0f), "cubicBezier 0.15 0.6 0.4 1.0"),
    Keyframe(rising, number(0f)),
    Keyframe(end, number(last), "cubicBezier 0.6 0.0 0.85 0.4"),
)

internal fun Scene.withMovingMap(pictures: MapPictures, start: Int, beats: List<Int>, names: MapNames): Pair<Scene, Long>? {
    val last = beats.last()
    val times = mapOf("startTime" to "${frameStart(start)}", "endTime" to "${frameEnd(last - 1)}")
    fun placed(layer: Layer) = layer.copy(node = layer.node.copy(attrs = layer.node.attrs + times))
    val earlier = layers.count { it.node[MapMove.MARK] == "true" }
    val side = if (earlier % 2 == 0) 1f else -1f
    val id = freeLayerId()
    val empty = Layer(XmlNode("nullobj", linkedMapOf("id" to "$id", "label" to names.camera, MapMove.MARK to "true") + times))
        .withTransform("location", width / 2f, height / 2f, 0f)
    fun at(frame: Int) = empty.at(frameStart(frame), fps, drawn = true).t
    fun after(seconds: Float) = at(start + (seconds * fps).roundToInt().coerceIn(1, maxOf((beats[0] - start) / 2, 1)))
    fun before(seconds: Float) = at(last - (seconds * fps).roundToInt().coerceIn(1, maxOf((last - beats[beats.size - 2]) / 2, 1)))

    val early = JUMP_LEAD_MS / (empty.endTime - empty.startTime)
    var size = 1f
    val scale = arrayListOf(Keyframe(0f, formatFloats(floatArrayOf(size, size))))
    beats.forEachIndexed { i, beat ->
        size *= MapMove.DRIFT
        val end = i == beats.lastIndex
        scale += Keyframe(if (end) 1f else at(beat - 1), formatFloats(floatArrayOf(size, size)), even(MapMove.DRIFT))
        if (!end) {
            size *= MapMove.JUMP
            scale += Keyframe(at(beat) - early, formatFloats(floatArrayOf(size, size)), HoldEasing)
        }
    }
    val turn = side * MapMove.TURN_PER_BEAT * MapMove.BEATS / 2
    val shake = MapMove.SHAKE * minOf(width, height)
    val camera = empty
        .withElement(PropRef.Scale, XmlNode("scale").withKeyframes(scale))
        .withElement(PropRef.Rotation, XmlNode("rotation").withKeyframes(listOf(Keyframe(0f, number(-turn)), Keyframe(1f, number(turn)))))
        .let { layer ->
            layer.copy(node = layer.node.copy(children = layer.node.children + listOf(
                effect("absent.autoshake",
                    keyed("magnitude", swell(0f, after(0.35f), before(0.27f), 1f, shake, shake)),
                    fixed("frequency", "float", "16"), fixed("evolution", "float", "0"), fixed("seed", "float", number(earlier * 0.73f % 5)),
                    fixed("angle", "angle", "30"), fixed("slack", "float", "0.8"), fixed("zshake", "float", "0"),
                    fixed("pattern", "choice", "1"), fixed("style", "choice", "0"), fixed("alight", "choice", "0")),
                effect("absent.exposure",
                    keyed("stops", swell(0f, after(0.4f), before(0.18f), 1f, MapMove.FLASH, MapMove.FLASH * 0.75f)),
                    fixed("offset", "float", "0"), fixed("gamma", "float", "1"), fixed("soft", "switch", "false")).applyingToChildren(true),
            )))
        }
    val blur = effect("absent.motionblur", keyed("tune", swell(0f, after(0.35f), before(0.27f), 1f, 1f, 1f)),
        fixed("position", "switch", "true"), fixed("scale", "switch", "true"), fixed("rotation", "switch", "true"))
    fun map(picture: MediaDeclaration, label: String, reach: Float): Layer? = imageLayer(picture, start, 1)?.let { layer ->
        val hung = placed(layer).withLabel(label).withTransform("location", 0f, 0f, 0f).withTransform("scale", reach, reach)
        hung.copy(node = hung.node.with("parent", "$id").copy(children = hung.node.children + blur))
    }

    val wide = map(pictures.wide, names.map, MapMove.wide(width, height)) ?: return null
    val near = (map(pictures.near, names.detail, MapMove.near(width, height)) ?: return null)
        .withElement(PropRef.Opacity, XmlNode("opacity").withKeyframes(listOf(Keyframe(0f, "1"), Keyframe(at(beats[0]), "1"), Keyframe(at(beats[1] - 1), "0"))))
    val credit = placed(imageLayer(pictures.credit, start, 1)?.withLabel(names.credit) ?: return null)
    return add(camera).add(wide, listOf(pictures.wide)).add(near, listOf(pictures.near)).add(credit, listOf(pictures.credit)) to id
}
