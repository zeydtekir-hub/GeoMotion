package app.absentmotion.model

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

class PlaneArea(val left: Double, val top: Double, val width: Double, val height: Double) {
    val right get() = left + width
    val bottom get() = top - height

    fun contains(other: PlaneArea) = other.left >= left - SLIP && other.right <= right + SLIP && other.top <= top + SLIP && other.bottom >= bottom - SLIP

    fun joined(other: PlaneArea): PlaneArea {
        val west = min(left, other.left)
        val north = max(top, other.top)
        return PlaneArea(west, north, max(right, other.right) - west, north - min(bottom, other.bottom))
    }

    fun shaped(ratio: Double): PlaneArea {
        val wide = max(width, height * ratio)
        val tall = wide / ratio
        return PlaneArea(left - (wide - width) / 2, top + (tall - height) / 2, wide, tall)
    }

    fun grown(factor: Double) = PlaneArea(left - width * (factor - 1) / 2, top + height * (factor - 1) / 2, width * factor, height * factor)

    fun onTiles(): PlaneArea {
        val share = min(1.0, 2 * PI / max(width, height))
        val fitted = grown(share)
        return PlaneArea(fitted.left, fitted.top.coerceIn(-PI + fitted.height, PI), fitted.width, fitted.height)
    }

    fun frame(projection: WorldProjection, width: Int, height: Int): WorldFrame {
        val scale = width / this.width
        val part = WorldFrame(projection, width, height).scale / scale
        val middle = (projection.top + projection.bottom) / 2
        return WorldFrame(projection, width, height, 0.5 + left * scale * part / width, 0.5 - (top - middle) * scale * part / height, part)
    }

    private companion object { const val SLIP = 1e-9 }
}

private const val ISLANDS = 2.0

internal fun WorldCountry.area(projection: WorldProjection): PlaneArea? {
    val boxes = rings.map { ring ->
        var west = Double.MAX_VALUE
        var east = -Double.MAX_VALUE
        var south = Double.MAX_VALUE
        var north = -Double.MAX_VALUE
        for (i in ring.marks.indices) {
            val lon = ring.points[2 * i] / 10_000.0
            val lat = ring.points[2 * i + 1] / 10_000.0
            val x = projection.x(lon, lat)
            val y = projection.y(lat)
            west = min(west, x); east = max(east, x)
            south = min(south, y); north = max(north, y)
        }
        PlaneArea(west, north, east - west, north - south)
    }.sortedByDescending { it.width * it.height }
    val mainland = boxes.firstOrNull() ?: return null
    val limit = mainland.width * mainland.height * ISLANDS
    return boxes.fold(mainland) { all, next -> all.joined(next).takeIf { it.width * it.height <= limit } ?: all }
}
