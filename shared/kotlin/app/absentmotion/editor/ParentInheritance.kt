package app.absentmotion.editor

import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.finiteFloat
import app.absentmotion.model.formatFloats
import app.absentmotion.model.isKeyframed
import app.absentmotion.model.keyframes
import app.absentmotion.model.valueAt
import app.absentmotion.model.withKeyframes

data class Inheritance(val position: Boolean = true, val rotation: Boolean = true, val scale: Boolean = true, val opacity: Boolean = false) {
    val wholePlace: Boolean get() = position && rotation && scale

    fun has(part: Part): Boolean = when (part) { Part.Position -> position; Part.Rotation -> rotation; Part.Scale -> scale; Part.Opacity -> opacity }

    fun toggled(part: Part): Inheritance = when (part) {
        Part.Position -> copy(position = !position)
        Part.Rotation -> copy(rotation = !rotation)
        Part.Scale -> copy(scale = !scale)
        Part.Opacity -> copy(opacity = !opacity)
    }

    fun text(): String? = if (this == Inheritance()) null else Part.entries.filter(::has).joinToString(" ") { it.name.lowercase() }.ifEmpty { "none" }

    enum class Part { Position, Rotation, Scale, Opacity }

    companion object {
        fun parse(text: String?): Inheritance {
            val parts = text?.split(' ')?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: return Inheritance()
            return Inheritance("position" in parts, "rotation" in parts, "scale" in parts, "opacity" in parts)
        }
    }
}

private const val INHERIT = "inherit"
private const val FADE_BASE = "inheritOpacityFrom"
private const val LEAST_BASE = 1e-3f
private const val MOST_PARENTS = 16

val Layer.inheritance: Inheritance get() = Inheritance.parse(node[INHERIT])

private val Layer.fadeBase: Float get() = node[FADE_BASE]?.finiteFloat()?.takeIf { it > LEAST_BASE } ?: 1f

internal fun XmlNode.unlinked(): XmlNode = with("parent", null).with(INHERIT, null).with(FADE_BASE, null)

internal fun Scene.hangsOn(id: Long, on: Long): Boolean {
    val seen = HashSet<Long>()
    var walk: Long? = id
    while (walk != null && seen.add(walk)) {
        if (walk == on) return true
        walk = layer(walk)?.let(::parentOf)?.id
    }
    return false
}

internal fun Scene.inheritedOpacity(layer: Layer, timeMs: Int, depth: Int = 0): Float {
    if (!layer.inheritance.opacity || depth >= MOST_PARENTS) return 1f
    val parent = parentOf(layer) ?: return 1f
    return shownOpacity(parent, timeMs, depth + 1) / layer.fadeBase
}

internal fun Scene.shownOpacity(layer: Layer, timeMs: Int, depth: Int = 0): Float =
    layer.at(timeMs, fps).opacity.coerceAtLeast(0f) * inheritedOpacity(layer, timeMs, depth)

private fun XmlNode.opacityElement(): XmlNode = child("transform")?.child("opacity") ?: XmlNode("opacity")

private fun XmlNode.opacityTimes(factor: Float): XmlNode {
    if (factor == 1f) return this
    fun times(text: String?) = formatFloats(floatArrayOf(((text?.finiteFloat() ?: 1f) * factor).coerceIn(0f, 1f)))
    val element = opacityElement()
    return withMoved("opacity", if (element.isKeyframed) element.withKeyframes(element.keyframes.map { it.copy(v = times(it.v)) }) else element.with("value", times(element["value"])))
}

internal fun Scene.refaded(layer: Layer, node: XmlNode, parentId: Long?, atMs: Int, inherit: Inheritance): XmlNode {
    val parent = parentId?.let(::layer) ?: return node.opacityTimes(inheritedOpacity(layer, atMs)).unlinked()
    val named = node.with(INHERIT, inherit.text())
    if (inherit.opacity && layer.inheritance.opacity && parentOf(layer)?.id == parentId) return named
    val kept = named.opacityTimes(inheritedOpacity(layer, atMs))
    val base = shownOpacity(parent, atMs).takeIf { inherit.opacity && it > LEAST_BASE && it != 1f }
    return kept.with(FADE_BASE, base?.let { formatFloats(floatArrayOf(it)) })
}

internal fun Scene.fadeBaked(layer: Layer, node: XmlNode): XmlNode {
    if (!layer.inheritance.opacity || parentOf(layer) == null) return node
    val outer = chain(layer).drop(1)
    if (outer.none { it.keyframes(PropRef.Opacity).isNotEmpty() }) return node.opacityTimes(inheritedOpacity(layer, layer.startTime))
    val element = node.opacityElement()
    val length = (layer.endTime - layer.startTime).coerceAtLeast(1)
    val frames = generateSequence(0) { it + 1 }.map { (it * 1000L / fps).toInt() }.takeWhile { it < length }.map { layer.startTime + it } + layer.endTime
    val keys = frames.map { ms ->
        val t = (ms - layer.startTime).toFloat() / length
        val own = element.valueAt(t)?.finiteFloat() ?: 1f
        Keyframe(t, formatFloats(floatArrayOf((own * inheritedOpacity(layer, ms)).coerceIn(0f, 1f))))
    }.toList()
    val needed = keys.filterIndexed { i, key -> i == 0 || i == keys.lastIndex || key.v != keys[i - 1].v || key.v != keys[i + 1].v }
    return node.withMoved("opacity", element.withKeyframes(needed))
}

fun EditorState.toggleInheritance(part: Inheritance.Part) {
    val layer = selected ?: return
    val parent = scene.parentOf(layer) ?: return
    val next = scene.rebased(layer, parent.id, sampleMs, layer.inheritance.toggled(part)) ?: return
    editSelected { next }
}
