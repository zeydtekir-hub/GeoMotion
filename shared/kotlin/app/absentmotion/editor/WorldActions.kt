package app.absentmotion.editor

import app.absentmotion.R
import app.absentmotion.i18n.AppText
import app.absentmotion.model.Layer
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.XmlNode
import app.absentmotion.model.formatColor
import app.absentmotion.model.formatFloats
import kotlin.math.abs
import kotlin.math.roundToInt

enum class WorldLook(val ocean: Int, val land: Int, val border: Int, val picked: Int) {
    Violet(0xFF0F0B1E.toInt(), 0xFF332A57.toInt(), 0xFF7A66BD.toInt(), 0xFFB794FF.toInt()),
    Night(0xFF070A10.toInt(), 0xFF232B38.toInt(), 0xFF566377.toInt(), 0xFFFF9A3D.toInt()),
    Light(0xFFD9E9F8.toInt(), 0xFFFFFFFF.toInt(), 0xFF93A9C0.toInt(), 0xFF7440E8.toInt()),
    Nature(0xFF1D4F78.toInt(), 0xFF86AD62.toInt(), 0xFF3F5F30.toInt(), 0xFFF2C94C.toInt()),
}

class WorldNames(val ocean: String, val world: String, val country: (WorldCountry) -> String)

private const val WORLD_DETAIL = 1.0
internal const val COUNTRY_DETAIL = 0.3

private fun StringBuilder.number(value: Float, digits: Int) {
    val unit = if (digits == 1) 10 else 100
    val parts = (value * unit).roundToInt()
    if (parts < 0) append('-')
    append(abs(parts) / unit)
    if (parts % unit != 0) append('.').append("${abs(parts) % unit}".padStart(digits, '0').trimEnd('0'))
}

internal class Outline(val rings: List<FloatArray>) {
    private val xs = rings.flatMap { r -> listOf(r.indices.step(2).minOf { r[it] }, r.indices.step(2).maxOf { r[it] }) }
    private val ys = rings.flatMap { r -> listOf(r.indices.step(2).minOf { r[it + 1] }, r.indices.step(2).maxOf { r[it + 1] }) }
    val x = (xs.min() + xs.max()) / 2
    val y = (ys.min() + ys.max()) / 2

    fun centred() = rings.map { ring -> FloatArray(ring.size) { ring[it] - if (it % 2 == 0) x else y } }

    fun svg(digits: Int = 1) = buildString {
        for (ring in rings) {
            for (i in ring.indices step 2) {
                append(if (i == 0) 'M' else 'L')
                number(ring[i] - x, digits)
                append(',')
                number(ring[i + 1] - y, digits)
            }
            append('Z')
        }
    }
}

internal fun place(x: Float, y: Float) = XmlNode("transform", children = listOf(XmlNode("location", mapOf("value" to formatFloats(floatArrayOf(x, y, 0f))))))

internal fun fill(colour: Int) = XmlNode("fillColor", mapOf("value" to formatColor(colour)))

internal fun landNodes(outline: Outline, x: Float, y: Float, colour: Int, border: Int, line: Float, overlapping: Boolean = false, fine: Boolean = false) = listOf(
    place(x, y),
    fill(colour),
    XmlNode("path", linkedMapOf("d" to outline.svg(if (fine) 2 else 1), "fillRule" to if (overlapping) "nonzero" else "evenodd")),
    XmlNode("path-stroke", linkedMapOf("cap" to "round", "join" to "round"), listOf(XmlNode("color", mapOf("value" to formatColor(border))), XmlNode("size", mapOf("value" to formatFloats(floatArrayOf(line)))))),
)

internal fun Scene.withWorld(atlas: WorldAtlas, frame: WorldFrame, look: WorldLook, picked: List<WorldCountry>, at: Int, seconds: Int, names: WorldNames, flags: Map<WorldCountry, FlagPicture> = emptyMap()): Pair<Scene, Long>? {
    val world = Outline(atlas.countries.flatMap { atlas.outline(it, frame, WORLD_DETAIL) }.ifEmpty { return null })
    val line = maxOf(minOf(frame.width, frame.height) / 1440f * 1.6f, 0.5f)
    fun shape(scene: Scene, label: String, attrs: Map<String, String>, children: List<XmlNode>) = Layer(XmlNode(
        "shape",
        linkedMapOf("id" to "${scene.freeLayerId()}", "label" to label, "startTime" to "${frameStart(at)}", "endTime" to "${endTimeFor(at, seconds * 1000)}", "fillType" to "color") + attrs,
        children,
    ))
    val ocean = shape(this, names.ocean, mapOf("s" to ".rect"), listOf(place(width / 2f, height / 2f), fill(look.ocean))).withProp("size", "vec2", width / 2f, height / 2f)
    var next = add(ocean)
    val base = shape(next, names.world, emptyMap(), landNodes(world, world.x, world.y, look.land, look.border, line, atlas.overlapping))
    next = next.add(base)
    for (country in picked) {
        val outline = Outline(atlas.outline(country, frame, COUNTRY_DETAIL).ifEmpty { null } ?: continue)
        val land = shape(next, names.country(country), mapOf("parent" to "${base.id}"), landNodes(outline, outline.x - world.x, outline.y - world.y, look.picked, look.border, line))
        next = next.add(land)
        val flag = flags[country] ?: continue
        next = next.withFlag(land.id, flag, flagBox(outline.centred()) ?: continue)
    }
    return next to next.layers.last().id
}

fun EditorState.addWorld(made: Pair<Scene, Long>, before: Scene, at: Int): Boolean {
    if (scene.node !== before.node) return false
    edit { made.first }
    if (at != frame) frame = at
    selectedId = made.second
    panel = EditorPanel.Tools
    addOpen = false
    return true
}

fun yearName(year: Int): String = if (year < 0) AppText.get(R.string.world_bc, (-year).toString()) else "$year"

fun WorldCountry.label(language: String) = if (year == 0) name(language) else "${name(language)} ${yearName(year)}"

fun worldNames(language: String) = WorldNames(AppText.get(R.string.world_ocean), AppText.get(R.string.world_title)) { it.label(language) }
