package app.absentmotion.editor

import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.XmlNode
import app.absentmotion.model.formatColor
import app.absentmotion.model.formatFloats
import app.absentmotion.model.withBlend
import app.absentmotion.model.withContent
import app.absentmotion.model.withKeyframes
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class JourneyFlag(val picture: FlagPicture?, val ground: Int?)

class JourneyMaps(val pictures: List<MediaDeclaration>, val credit: MediaDeclaration)

class JourneyNames(val camera: String, val land: String, val map: String, val detail: String, val credit: String, val year: String, val grunge: String, val world: WorldNames, val title: (WorldCountry) -> String, val writtenYear: (Int) -> String)

class JourneyLook(val look: WorldLook, val atlas: WorldAtlas, val maps: JourneyMaps?, val titled: Boolean, val today: Int, val grunge: MediaDeclaration? = null)

private val PAINTS = listOf(null, 0xFFE5484D.toInt(), 0xFF2F9E8F.toInt(), 0xFFE0A526.toInt(), 0xFF3E7BFA.toInt(), 0xFFC2569B.toInt())
private val SNAP = EasePart(0.8, 0.0, 0.2, 1.0)
private val GLIDE = SNAP.written
private const val EMBLEM = 0.52f
private const val SMALLEST_EMBLEM = 0.16f
private const val LARGEST_EMBLEM = 0.38f
private const val TITLE_SIZE = 0.1f
private const val TITLE_LETTERS = 12.5f
private const val YEAR_SIZE = 0.065f
private const val YEAR_BELOW = 0.1f
private const val CALM_ZOOM = 1.2f
private const val CALM_STEPS = 4
private const val TEXT_UNIT = 1 / 3f

private fun number(value: Float) = formatFloats(floatArrayOf(value))

private fun effect(id: String, vararg properties: XmlNode) = XmlNode("effect", linkedMapOf("id" to id, "hidden" to "false"), properties.toList())

private fun fixed(name: String, type: String, value: String) = XmlNode("property", linkedMapOf("name" to name, "type" to type, "value" to value))

private fun keyed(name: String, keys: List<Keyframe>) = XmlNode("property", linkedMapOf("name" to name, "type" to "float")).withKeyframes(keys)

private fun Layer.withEffect(effect: XmlNode) = copy(node = node.copy(children = node.children + effect))

private fun shadow(size: Float, opacity: Float, spread: Float, drop: Float = 0f, colour: String = "#ff000000") = effect("absent.dropshadow",
    fixed("color", "color", colour), fixed("opacity", "float", number(opacity)), fixed("blur", "float", number(size)),
    fixed("x", "float", "0"), fixed("y", "float", number(drop)), fixed("spread", "float", number(spread)))

internal class JourneyMaker(private val before: Scene, private val plan: JourneyPlan, private val timing: JourneyTiming, private val growths: List<MediaDeclaration>,
    private val flags: List<JourneyFlag?>, private val look: JourneyLook, private val names: JourneyNames) {
    private var scene = before
    private val width = before.width
    private val height = before.height
    private val last = plan.stations.lastIndex
    private val times = mapOf("startTime" to "${before.frameStart(timing.start)}", "endTime" to "${before.frameEnd(timing.end - 1)}")
    private val colours = plan.stations.map { names.title(it) }.distinct().let { all -> flags.mapIndexed { i, flag -> flag?.ground ?: PAINTS[all.indexOf(names.title(plan.stations[i])) % PAINTS.size] ?: look.look.picked } }

    private fun arrives(i: Int) = if (i == 0) timing.start else timing.arrivals[i - 1]
    private fun leaves(i: Int) = if (i == last) timing.end else timing.leaving(i)

    private fun layer(kind: String, label: String, attrs: Map<String, String> = emptyMap(), children: List<XmlNode> = emptyList()) =
        Layer(XmlNode(kind, linkedMapOf("id" to "${scene.freeLayerId()}", "label" to label) + times + attrs, children))

    private fun span(first: Int, end: Int) = mapOf("startTime" to "${before.frameStart(first)}", "endTime" to "${before.frameEnd(end - 1)}")

    private fun Layer.at(frame: Int) = at(before.frameStart(frame), before.fps, drawn = true).t.coerceIn(0f, 1f)

    private fun Layer.faded(keys: List<Triple<Int, Float, String?>>): Layer =
        withElement(PropRef.Opacity, XmlNode("opacity").withKeyframes(keys.map { (frame, value, easing) -> Keyframe(at(frame), number(value), easing) }.distinctBy { it.t }))

    private fun Layer.shownFor(first: Int, final: Int, from: Int, until: Int): Layer {
        val keys = ArrayList<Triple<Int, Float, String?>>()
        if (first > 0) { keys += Triple(from, 0f, null); keys += Triple(arrives(first), 1f, GLIDE) }
        if (final < last) { keys += Triple(leaves(final), 1f, null); keys += Triple(until - 1, 0f, GLIDE) }
        return if (keys.isEmpty()) this else faded(keys)
    }

    fun made(): Pair<Scene, Long> {
        val camera = camera()
        scene = scene.add(camera)
        val maps = look.maps
        if (maps == null) flatWorld(camera.id) else satellite(camera.id, maps)
        val land = territory(camera.id)
        scene = scene.add(land, growths)
        val shown = runs(plan.stations.indices) { a, b -> flags[a]?.picture?.media?.uri == flags[b]?.picture?.media?.uri }.mapNotNull { run -> flags[run.first]?.takeIf { it.picture != null }?.let { run to it } }
        val (emblems, filled) = shown.partition { it.second.ground != null }
        for ((run, flag) in filled) scene = scene.add(flagLayer(run, flag, flag.picture!!, land.id), listOf(flag.picture.media))
        grunge(times)
        for ((run, flag) in emblems) {
            val emblem = flagLayer(run, flag, flag.picture!!, land.id)
            scene = scene.add(emblem, listOf(flag.picture.media))
            grunge(emblem.node.attrs.filterKeys { it == "startTime" || it == "endTime" })
        }
        maps?.let { credit -> scene.imageLayer(credit.credit, timing.start, 1)?.let { scene = scene.add(it.copy(node = it.node.copy(attrs = it.node.attrs + times)).withLabel(names.credit), listOf(credit.credit)) } }
        if (look.titled) titles()
        return scene to camera.id
    }

    private fun grunge(span: Map<String, String>) {
        val picture = look.grunge ?: return
        val half = max(width, height) / 2f
        val made = layer("shape", names.grunge, mapOf("fillType" to "media", "fillImage" to picture.uri, "mediaFillMode" to "fill", "s" to ".rect", "clippingMask" to "true") + span,
            listOf(place(width / 2f, height / 2f))).withProp("size", "vec2", half, half).withBlend("multiply")
        scene = scene.add(made, listOf(picture))
    }

    private fun camera(): Layer {
        val empty = layer("nullobj", names.camera)
        val places = ArrayList<Keyframe>()
        val scales = ArrayList<Keyframe>()
        for (i in plan.stations.indices) {
            val (x, y) = plan.middle(plan.views[i])
            val zoom = plan.zooms[i]
            val place = formatFloats(floatArrayOf(width / 2f - x * zoom, height / 2f - y * zoom, 0f))
            val scale = formatFloats(floatArrayOf(zoom, zoom))
            val arrival = empty.at(arrives(i))
            places += Keyframe(arrival, place, if (i == 0) null else GLIDE)
            scales += Keyframe(arrival, scale, if (i == 0) null else GLIDE)
            if (i < last) {
                places += Keyframe(empty.at(leaves(i)), place)
                scales += Keyframe(empty.at(leaves(i)), scale)
            }
        }
        return empty.withElement(PropRef.Location, XmlNode("location").withKeyframes(places)).withElement(PropRef.Scale, XmlNode("scale").withKeyframes(scales))
    }

    private fun flatWorld(camera: Long) {
        val ocean = layer("shape", names.world.ocean, mapOf("fillType" to "color", "s" to ".rect"), listOf(place(width / 2f, height / 2f), fill(look.look.ocean))).withProp("size", "vec2", width / 2f, height / 2f)
        scene = scene.add(ocean)
        val zoom = plan.zooms.max()
        val rings = look.atlas.countries.flatMap { look.atlas.outline(it, plan.frame, 1.0 / sqrt(zoom)) }.ifEmpty { return }
        val world = Outline(rings)
        val line = min(width, height) / 1440f * 1.6f / sqrt(zoom)
        scene = scene.add(layer("shape", names.world.world, mapOf("fillType" to "color", "parent" to "$camera"),
            landNodes(world, world.x - width / 2f, world.y - height / 2f, look.look.land, look.look.border, line, look.atlas.overlapping, fine = true)))
    }

    private fun satellite(camera: Long, maps: JourneyMaps) {
        val blur = effect("absent.motionblur", fixed("tune", "float", "1"), fixed("position", "switch", "true"), fixed("scale", "switch", "true"), fixed("rotation", "switch", "true"))
        fun map(picture: MediaDeclaration, label: String, span: Map<String, String>) = scene.imageLayer(picture, timing.start, 1)?.let { made ->
            made.copy(node = made.node.copy(attrs = made.node.attrs + times + span + ("parent" to "$camera"))).withLabel(label).withTransform("location", 0f, 0f, 0f).withEffect(blur)
        }
        scene = scene.add(map(maps.pictures[0], names.map, emptyMap()) ?: return, listOf(maps.pictures[0]))
        plan.closes.forEachIndexed { i, close ->
            val picture = maps.pictures.getOrNull(i + 1) ?: return@forEachIndexed
            val from = if (close.first == 0) timing.start else leaves(close.first - 1)
            val until = if (close.last == last) timing.end else arrives(close.last + 1)
            val (x, y) = plan.middle(close.area)
            val size = (close.area.width / plan.whole.width).toFloat()
            val near = map(picture, names.detail, span(from, until)) ?: return@forEachIndexed
            scene = scene.add(near.withTransform("location", x, y, 0f).withTransform("scale", size, size).shownFor(close.first, close.last, from, until), listOf(picture))
        }
    }

    private fun territory(camera: Long): Layer {
        val inner = ArrayList<XmlNode>()
        val begin = before.frameStart(timing.start)
        fun inside(first: Int, end: Int) = mapOf("startTime" to "${before.frameStart(first) - begin}", "endTime" to "${before.frameEnd(end - 1) - begin}")
        var id = scene.freeLayerId()
        for (i in plan.stations.indices) {
            val outline = plan.outlines[i]
            inner += XmlNode("shape", linkedMapOf("id" to "${++id}", "label" to names.world.country(plan.stations[i]), "fillType" to "color") + inside(arrives(i), leaves(i)),
                landNodes(outline, outline.x, outline.y, colours[i], 0, 0f, fine = true).filter { it.name != "path-stroke" })
            if (i == last) continue
            val box = plan.growthBox(i)
            val grows = effect("absent.landgrowth",
                keyed("progress", listOf(Keyframe(0f, "0"), Keyframe(1f, "1", GLIDE))),
                fixed("before", "color", formatColor(colours[i])), fixed("after", "color", formatColor(colours[i + 1])), fixed("softness", "float", "0.03"))
            inner += Layer(XmlNode("shape", linkedMapOf("id" to "${++id}", "label" to names.world.country(plan.stations[i]) + " → " + names.world.country(plan.stations[i + 1]),
                "fillType" to "media", "fillImage" to growths[i].uri, "mediaFillMode" to "stretch", "s" to ".rect") + inside(leaves(i), arrives(i + 1)),
                listOf(place(box.x + box.width / 2, box.y + box.height / 2)))).withProp("size", "vec2", box.width / 2, box.height / 2).withEffect(grows).node
        }
        val total = before.frameEnd(timing.end - 1) - begin
        val group = layer("embedScene", names.land, mapOf("parent" to "$camera"), listOf(
            place(0f, 0f),
            XmlNode("scene", linkedMapOf("title" to "", "width" to "$width", "height" to "$height", "exportWidth" to "$width", "exportHeight" to "$height",
                "bgcolor" to "#00000000", "totalTime" to "$total", "fps" to "${before.fps}", "retime" to "off"), inner),
        ))
        return group.withEffect(shadow(min(width, height) * 0.03f, 0.75f, 0.25f))
    }

    private fun flagBoxAt(i: Int, flag: JourneyFlag, ratio: Float): FlagBox {
        val outline = plan.outlines[i]
        val land = flagBox(outline.rings) ?: FlagBox(outline.x, outline.y, 1f, 1f)
        if (flag.ground == null) return land.covered(ratio)
        val (x, y) = plan.heart(i)
        val side = min(width, height).toFloat()
        val wanted = (sqrt(land.halfWidth * land.halfHeight) * 2 * plan.zooms[i] * EMBLEM).coerceIn(side * SMALLEST_EMBLEM, side * LARGEST_EMBLEM) / plan.zooms[i] / 2
        return FlagBox(x, y, wanted * sqrt(ratio), wanted / sqrt(ratio))
    }

    private fun flagLayer(run: IntRange, flag: JourneyFlag, picture: FlagPicture, land: Long): Layer {
        val from = if (run.first == 0) timing.start else leaves(run.first - 1)
        val until = if (run.last == last) timing.end else arrives(run.last + 1)
        val ratio = picture.media.width.coerceAtLeast(1).toFloat() / picture.media.height.coerceAtLeast(1)
        val first = flagBoxAt(run.first, flag, ratio)
        val made = layer("shape", picture.label, mapOf("fillType" to "media", "fillImage" to picture.media.uri, "mediaFillMode" to "fill", "s" to ".rect",
            "parent" to "$land", "flag" to "true") + (if (flag.ground == null) mapOf("clippingMask" to "true") else emptyMap()) + span(from, until))
            .withTransform("location", first.x - width / 2f, first.y - height / 2f, 0f).withProp("size", "vec2", first.halfWidth, first.halfHeight)
            .shownFor(run.first, run.last, from, until)
        val along = (if (flag.ground == null) run else maxOf(run.first - 1, 0)..minOf(run.last + 1, last)).associateWith { flagBoxAt(it, flag, ratio) }
        if (along.size < 2) return made
        if (flag.ground != null) return made.calm(run, along, first, until)
        fun keys(value: (FlagBox) -> FloatArray): List<Keyframe> = along.keys.flatMap { i ->
            val written = formatFloats(value(along.getValue(i)))
            val arriving = if (i < run.first) null else Keyframe(made.at(minOf(arrives(i), until - 1)), written, if (i == along.keys.first()) null else GLIDE)
            val leaving = if (i > run.last || i == along.keys.last()) null else Keyframe(made.at(leaves(i)), written)
            listOfNotNull(arriving, leaving)
        }
        return made.withElement(PropRef.Location, XmlNode("location").withKeyframes(keys { floatArrayOf(it.x - width / 2f, it.y - height / 2f, 0f) }))
            .withElement(PropRef.Scale, XmlNode("scale").withKeyframes(keys { floatArrayOf(it.halfWidth / first.halfWidth, it.halfWidth / first.halfWidth) }))
    }

    private fun Layer.calm(run: IntRange, along: Map<Int, FlagBox>, first: FlagBox, until: Int): Layer {
        val places = ArrayList<Keyframe>()
        val sizes = ArrayList<Keyframe>()
        fun put(time: Float, box: FlagBox, easing: String?) {
            if (places.lastOrNull()?.let { it.t >= time } == true) return
            places += Keyframe(time, formatFloats(floatArrayOf(box.x - width / 2f, box.y - height / 2f, 0f)), easing)
            sizes += Keyframe(time, formatFloats(floatArrayOf(box.halfWidth / first.halfWidth, box.halfWidth / first.halfWidth)), easing)
        }
        val stops = along.keys.toList()
        if (stops.first() == run.first) put(at(arrives(run.first)), along.getValue(run.first), null)
        for ((a, b) in stops.zipWithNext()) {
            val from = at(leaves(a))
            val goal = at(minOf(arrives(b), until - 1))
            put(from, along.getValue(a), null)
            val steps = if (max(plan.zooms[a], plan.zooms[b]) / min(plan.zooms[a], plan.zooms[b]) > CALM_ZOOM) CALM_STEPS else 1
            SNAP.parts(steps).forEachIndexed { i, (time, easing) -> put(from + (goal - from) * time.toFloat(), between(a, b, along, (i + 1f) / steps), easing) }
        }
        return withElement(PropRef.Location, XmlNode("location").withKeyframes(places)).withElement(PropRef.Scale, XmlNode("scale").withKeyframes(sizes))
    }

    private fun between(a: Int, b: Int, along: Map<Int, FlagBox>, share: Float): FlagBox {
        val from = along.getValue(a)
        val goal = along.getValue(b)
        fun mixed(x: Float, y: Float) = x + (y - x) * share
        val zoom = mixed(plan.zooms[a], plan.zooms[b])
        fun level(x: Float, y: Float) = mixed(x * plan.zooms[a], y * plan.zooms[b]) / zoom
        return FlagBox(level(from.x - width / 2f, goal.x - width / 2f) + width / 2f, level(from.y - height / 2f, goal.y - height / 2f) + height / 2f,
            level(from.halfWidth, goal.halfWidth), level(from.halfHeight, goal.halfHeight))
    }

    private fun text(label: String, content: String, size: Float, y: Float, weight: Int, span: Map<String, String>) =
        layer("text", label, mapOf("fillType" to "color", "mediaFillMode" to "fill", "size" to number(min(width, height) * size * TEXT_UNIT),
            "font" to "googlefonts?name=Roboto&weight=$weight", "wrapWidth" to "${(width * 0.92f).toInt()}", "align" to "center", "textMetrics" to "pixel") + span)
            .withTransform("location", width / 2f, height * y, 0f).withFill("color", 0xFFFFFFFF.toInt()).withContent(content)
            .withEffect(shadow(min(width, height) * 0.03f, 0.5f, 0f, colour = "#ffffffff"))
            .withEffect(shadow(min(width, height) * 0.02f, 0.7f, 0.1f, min(width, height) * 0.004f))

    private fun runs(all: IntRange, same: (Int, Int) -> Boolean): List<IntRange> {
        val found = ArrayList<IntRange>()
        for (i in all) if (found.isNotEmpty() && same(i - 1, i)) found[found.lastIndex] = found.last().first..i else found += i..i
        return found
    }

    private fun titles() {
        val upright = height > width
        fun put(run: IntRange, label: String, content: String, size: Float, y: Float): Layer {
            val from = if (run.first == 0) timing.start else leaves(run.first - 1)
            val until = if (run.last == last) timing.end else arrives(run.last + 1)
            return text(label, content, size, y, 900, span(from, until)).shownFor(run.first, run.last, from, until)
        }
        for (run in runs(plan.stations.indices) { a, b -> names.title(plan.stations[a]) == names.title(plan.stations[b]) }) {
            val name = names.title(plan.stations[run.first])
            val room = if (upright) 1f else width.toFloat() / height
            scene = scene.add(put(run, name, name.uppercase(), min(TITLE_SIZE, TITLE_SIZE * TITLE_LETTERS * room / name.length), if (upright) 0.13f else 0.1f))
        }
        if (plan.stations.all { it.year == 0 }) return
        val years = plan.stations.map { if (it.year == 0) look.today else it.year }
        for (run in runs(plan.stations.indices) { a, b -> (years[a] < 0) == (years[b] < 0) }) {
            val begun = abs(years[run.first])
            val written = names.writtenYear(years[run.first])
            val base = put(run, names.year, written, YEAR_SIZE, (if (upright) 0.13f else 0.1f) + YEAR_BELOW * min(width, height) / height)
            val keys = run.flatMap { i ->
                val count = number((abs(years[i]) - begun).toFloat())
                listOfNotNull(Keyframe(base.at(arrives(i)), count, if (i == run.first) null else GLIDE), if (i < run.last) Keyframe(base.at(leaves(i)), count) else null)
            }
            scene = scene.add(if (run.first == run.last) base else base.withEffect(effect("absent.countupdown", keyed("add", keys), fixed("multiply", "float", "1"), fixed("decimals", "choice", "1"), fixed("separator", "choice", "0"))))
        }
    }
}
