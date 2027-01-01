package app.absentmotion.editor

import app.absentmotion.model.Layer
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.XmlNode
import app.absentmotion.model.effects
import app.absentmotion.model.formatFloats
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

class MapLand(val country: WorldCountry, val flag: FlagPicture?)

class MapLands(val atlas: WorldAtlas, val chosen: List<MapLand>, val x: Double, val y: Double, val width: Double, val height: Double, val name: (WorldCountry) -> String)

private const val LAND_BORDER = 0xFFFFFFFF.toInt()
private const val LAND_LINE = 2.4f
private const val SKETCH = 9
private const val ROOM = 0.15

fun landRings(country: WorldCountry): List<FloatArray> = country.rings.mapNotNull { ring ->
    val kept = ring.marks.indices.filter { ring.marks[it] >= SKETCH }
    if (kept.size < 3) null else FloatArray(kept.size * 2) { ring.points[2 * kept[it / 2] + it % 2] / 10_000f }
}

fun landBounds(countries: List<WorldCountry>): List<Double>? {
    val boxes = countries.mapNotNull { country -> flagBox(country.rings.map { ring -> FloatArray(ring.points.size) { ring.points[it] / 10_000f } }) }
    if (boxes.isEmpty()) return null
    val west = boxes.minOf { it.x - it.halfWidth }.toDouble()
    val east = boxes.maxOf { it.x + it.halfWidth }.toDouble()
    val south = boxes.minOf { it.y - it.halfHeight }.toDouble()
    val north = boxes.maxOf { it.y + it.halfHeight }.toDouble()
    val across = (east - west) * ROOM
    val up = (north - south) * ROOM
    return listOf(maxOf(west - across, -180.0), maxOf(south - up, -80.0), minOf(east + across, 180.0), minOf(north + up, 83.0))
}

internal fun mapFrame(x: Double, y: Double, areaWidth: Double, areaHeight: Double, width: Int, height: Int): WorldFrame {
    val shape = WorldProjection.Mercator
    val whole = WorldFrame(shape, width, height).scale
    val scale = width / (2 * PI * areaWidth)
    val part = whole / scale
    val greenwich = (0.5 - x) / areaWidth * width
    val equator = (0.5 - y) / areaHeight * height
    val middle = (shape.top + shape.bottom) / 2
    return WorldFrame(shape, width, height, 0.5 - greenwich * part / width, 0.5 - (equator - middle * scale) * part / height, part)
}

private fun MapLands.outline(country: WorldCountry, width: Int, height: Int, tolerance: Double): Outline? {
    val worlds = floor(x + 1e-9).toInt()..floor(x + this.width - 1e-9).toInt()
    return worlds.flatMap { atlas.outline(country, mapFrame(x - it, y, this.width, this.height, width, height), tolerance) }.ifEmpty { null }?.let(::Outline)
}

internal fun Scene.withLands(lands: MapLands?, mapId: Long, zoom: Float): Scene {
    if (lands == null) return this
    val map = layer(mapId) ?: return this
    val size = map.prop("size")?.takeIf { it.size >= 2 } ?: return this
    val wide = size[0] * 2
    val tall = size[1] * 2
    val line = maxOf(min(width, height) / 1440f * LAND_LINE / sqrt(zoom), 0.2f)
    val blur = map.effects.filter { it["id"] == "absent.motionblur" }
    var next = this
    for (land in lands.chosen) {
        val outline = lands.outline(land.country, wide.toInt(), tall.toInt(), COUNTRY_DETAIL / zoom) ?: continue
        val shape = Layer(XmlNode(
            "shape",
            linkedMapOf("id" to "${next.freeLayerId()}", "label" to lands.name(land.country), "startTime" to "${map.startTime}", "endTime" to "${map.endTime}", "fillType" to "color", "parent" to "$mapId"),
            landNodes(outline, outline.x - size[0], outline.y - size[1], WorldLook.Violet.picked, LAND_BORDER, line, fine = true) + blur,
        ))
        next = next.add(shape)
        if (land.flag != null) next = next.withFlag(shape.id, land.flag, flagBox(outline.centred()) ?: continue)
    }
    return next
}
