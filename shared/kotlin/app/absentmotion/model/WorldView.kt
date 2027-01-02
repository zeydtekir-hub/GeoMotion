package app.absentmotion.model

import kotlin.math.PI
import kotlin.math.abs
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
private const val SIZEABLE = 0.05
private const val NEARBY = 0.5

internal class LandPart(val west: Double, val north: Double, val east: Double, val south: Double, val size: Double) {
    val spread get() = (east - west) * (south - north)

    private fun apart(other: LandPart) = maxOf(other.west - east, west - other.east, other.north - south, north - other.south)

    private fun joined(other: LandPart) = LandPart(min(west, other.west), min(north, other.north), max(east, other.east), max(south, other.south), size + other.size)

    companion object {
        fun of(points: FloatArray): LandPart = of(points.size / 2, { points[2 * it].toDouble() }, { points[2 * it + 1].toDouble() })

        inline fun of(count: Int, x: (Int) -> Double, y: (Int) -> Double): LandPart {
            var west = Double.MAX_VALUE
            var east = -Double.MAX_VALUE
            var north = Double.MAX_VALUE
            var south = -Double.MAX_VALUE
            var twice = 0.0
            var beforeX = x(count - 1)
            var beforeY = y(count - 1)
            for (i in 0 until count) {
                val nowX = x(i)
                val nowY = y(i)
                west = min(west, nowX); east = max(east, nowX)
                north = min(north, nowY); south = max(south, nowY)
                twice += beforeX * nowY - nowX * beforeY
                beforeX = nowX
                beforeY = nowY
            }
            return LandPart(west, north, east, south, abs(twice) / 2)
        }

        fun together(parts: List<LandPart>): LandPart? {
            val sorted = parts.sortedByDescending { it.size }
            val mainland = sorted.firstOrNull() ?: return null
            var all = mainland
            var limit = mainland.spread * ISLANDS
            for (next in sorted.drop(1)) {
                val both = all.joined(next)
                val near = next.size >= mainland.size * SIZEABLE && all.apart(next) <= max(all.east - all.west, all.south - all.north) * NEARBY
                if (near) limit = max(limit, both.spread * ISLANDS)
                if (near || both.spread <= limit) all = both
            }
            return all
        }
    }
}

internal fun WorldCountry.area(projection: WorldProjection): PlaneArea? = LandPart.together(rings.map { ring ->
    fun lon(i: Int) = ring.points[2 * i] / 10_000.0
    fun lat(i: Int) = ring.points[2 * i + 1] / 10_000.0
    LandPart.of(ring.marks.size, { projection.x(lon(it), lat(it)) }, { -projection.y(lat(it)) })
})?.let { PlaneArea(it.west, -it.north, it.east - it.west, it.south - it.north) }
