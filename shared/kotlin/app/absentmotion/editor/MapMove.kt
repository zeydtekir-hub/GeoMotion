package app.absentmotion.editor

import app.absentmotion.audio.BeatHit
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
import kotlin.math.abs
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
    private const val FASTEST_BEAT_MS = 375

    internal val farthest: Float get() = 1 / (DRIFT.pow(BEATS) * JUMP.pow(BEATS - 1))

    private fun margin(width: Int, height: Int, shaken: Boolean): Float {
        val shape = maxOf(width, height).toFloat() / minOf(width, height).coerceAtLeast(1)
        val turned = shape * tan(TURN_PER_BEAT * BEATS / 2 * PI.toFloat() / 180)
        return 1 + turned + if (shaken) 2 * SHAKE else 0f
    }

    fun wide(width: Int, height: Int): Float = farthest * margin(width, height, shaken = true)

    fun near(width: Int, height: Int): Float = maxOf(margin(width, height, shaken = true), margin(width, height, shaken = false) / (DRIFT * DRIFT * JUMP))

    internal fun onMarks(scene: Scene, at: Int): MapTiming? {
        val marks = scene.bookmarks
        if (following(marks, scene.frameStart(at)).size < BEATS) return null
        return onBeats(scene, at, marks)
    }

    internal fun onBeats(scene: Scene, at: Int, beats: List<Int>): MapTiming? {
        val gap = usualGap(beats) ?: return null
        val now = scene.frameStart(at)
        val nearest = beats.minBy { abs(it - now) }
        val begin = if (at > 0 && abs(nearest - now) <= gap / 2) nearest else now
        val next = ArrayList(following(beats, begin).ifEmpty { listOf(begin + gap) })
        while (next.size < BEATS) next += next.last() + gap
        fun frame(ms: Int) = (ms * scene.fps / 1000.0).roundToInt()
        return MapTiming(frame(begin), next.map(::frame))
    }

    internal fun calmed(hits: List<BeatHit>): List<Double> {
        val gap = usualGap(hits.map { it.atMs.roundToInt() }) ?: return emptyList()
        if (gap >= FASTEST_BEAT_MS) return hits.map { it.atMs }
        val phase = (0..1).maxBy { p -> hits.filterIndexed { i, _ -> i % 2 == p }.map { it.strength }.average() }
        return hits.filterIndexed { i, _ -> i % 2 == phase }.map { it.atMs }
    }

    private fun usualGap(beats: List<Int>): Int? =
        beats.zipWithNext { a, b -> b - a }.filter { it >= CALMEST_BEAT_MS }.sorted().let { it.getOrNull(it.size / 2) }

    private fun following(beats: List<Int>, begin: Int): List<Int> {
        var last = begin
        return beats.filter { beat -> (beat - last >= CALMEST_BEAT_MS).also { if (it) last = beat } }.take(BEATS)
    }

    internal fun counted(scene: Scene, start: Int, bpm: Int) = MapTiming(start, countedBeats(scene, start, bpm))

    internal fun countedBeats(scene: Scene, start: Int, bpm: Int): List<Int> {
        val beat = 60f / bpm.coerceIn(SLOWEST, FASTEST) * scene.fps
        return (1..BEATS).map { start + (it * beat).roundToInt().coerceAtLeast(it * 2) }
    }
}

class MapTiming(val start: Int, val beats: List<Int>)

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

internal fun Scene.withMovingMap(pictures: MapPictures, timing: MapTiming, names: MapNames, lands: MapLands? = null): Pair<Scene, Long>? {
    val start = timing.start
    val beats = timing.beats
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
    return add(camera).add(wide, listOf(pictures.wide)).add(near, listOf(pictures.near)).withLands(lands, wide.id, MapMove.wide(width, height)).add(credit, listOf(pictures.credit)) to id
}
