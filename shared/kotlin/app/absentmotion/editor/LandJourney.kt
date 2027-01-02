package app.absentmotion.editor

import app.absentmotion.model.LandPicture
import app.absentmotion.model.PlaneArea
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import app.absentmotion.model.area
import app.absentmotion.model.landGrowth
import app.absentmotion.model.landHeart
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val LAND_WIDE = 0.84
private const val LAND_TALL = 0.6
private const val LAND_MIDDLE = 0.56
private const val ROOM = 1.04
private const val CLOSER = 1.7
private const val SMALLEST_VIEW = 0.004
private const val SIDE = 2048f
private const val SKETCH = 384f
private const val DENSITY = 1.6f
private const val PAD = 3f

class JourneyBox(val x: Float, val y: Float, val width: Float, val height: Float)

class JourneyPlan internal constructor(
    val stations: List<WorldCountry>,
    val projection: WorldProjection,
    val width: Int,
    val height: Int,
    val whole: PlaneArea,
    internal val views: List<PlaneArea>,
) {
    internal val frame: WorldFrame = whole.frame(projection, width, height)
    internal val zooms: List<Float> = views.map { (whole.width / it.width).toFloat() }
    internal val outlines: List<Outline> = stations.mapIndexed { i, country -> Outline(WorldAtlas(emptyList()).outline(country, frame, COUNTRY_DETAIL / zooms[i])) }

    internal fun middle(view: PlaneArea): Pair<Float, Float> {
        val x = ((view.left + view.width / 2 - whole.left) / whole.width * width - width / 2.0).toFloat()
        val y = ((whole.top - view.top + view.height / 2) / whole.height * height - height / 2.0).toFloat()
        return x to y
    }

    class Close(val area: PlaneArea, val first: Int, val last: Int)

    val closes: List<Close> by lazy {
        val found = ArrayList<Close>()
        views.forEachIndexed { i, view ->
            if (zooms[i] < CLOSER) return@forEachIndexed
            val last = found.lastOrNull()?.takeIf { it.last == i - 1 }
            val both = last?.area?.joined(view.grown(ROOM))?.shaped(width.toDouble() / height)
            if (last != null && both != null && both.width / views.subList(last.first, i + 1).minOf { it.width } < CLOSER) found[found.lastIndex] = Close(both, last.first, i)
            else found += Close(view.grown(ROOM), i, i)
        }
        found
    }

    val pictures: List<PlaneArea> get() = listOf(whole) + closes.map { it.area }

    internal fun growthBox(i: Int): JourneyBox = box(outlines[i].rings + outlines[i + 1].rings, PAD)

    fun growth(i: Int): LandPicture {
        val box = growthBox(i)
        val scale = min(SIDE / max(box.width, box.height), DENSITY * max(zooms[i], zooms[i + 1]))
        val across = ceil(box.width * scale).toInt().coerceAtLeast(1)
        val down = ceil(box.height * scale).toInt().coerceAtLeast(1)
        return landGrowth(outlines[i].rings.onto(box, across / box.width, down / box.height), outlines[i + 1].rings.onto(box, across / box.width, down / box.height), across, down)
    }

    internal fun heart(i: Int): Pair<Float, Float> {
        val rings = outlines[i].rings
        val box = box(rings, PAD)
        val scale = SKETCH / max(box.width, box.height)
        val found = landHeart(rings.onto(box, scale), ceil(box.width * scale).toInt() + 2, ceil(box.height * scale).toInt() + 2)
            ?: return box.x + box.width / 2 to box.y + box.height / 2
        return box.x + found.first / scale to box.y + found.second / scale
    }

    private fun box(rings: List<FloatArray>, pad: Float): JourneyBox {
        fun List<FloatArray>.bounds(offset: Int) = minOf { r -> (offset until r.size step 2).minOf { r[it] } } to maxOf { r -> (offset until r.size step 2).maxOf { r[it] } }
        val (west, east) = rings.bounds(0).let { max(it.first, -width / 4f) to min(it.second, width * 1.25f) }
        val (north, south) = rings.bounds(1).let { max(it.first, -height / 4f) to min(it.second, height * 1.25f) }
        val spare = pad / zooms.max()
        return JourneyBox(west - spare, north - spare, east - west + 2 * spare, south - north + 2 * spare)
    }

    private fun List<FloatArray>.onto(box: JourneyBox, scaleX: Float, scaleY: Float = scaleX) =
        map { ring -> FloatArray(ring.size) { if (it % 2 == 0) (ring[it] - box.x) * scaleX else (ring[it] - box.y) * scaleY } }

    companion object {
        fun of(stations: List<WorldCountry>, projection: WorldProjection, width: Int, height: Int, titled: Boolean): JourneyPlan? {
            val ratio = width.toDouble() / height
            val views = stations.map { country ->
                val land = country.area(projection) ?: return null
                val wide = max(max(land.width / LAND_WIDE, land.height / LAND_TALL * ratio), projection.width * SMALLEST_VIEW)
                val tall = wide / ratio
                val middle = if (titled) LAND_MIDDLE else 0.5
                PlaneArea(land.left + land.width / 2 - wide / 2, land.top - land.height / 2 + tall * middle, wide, tall).let { if (projection == WorldProjection.Mercator) it.onTiles() else it }
            }.ifEmpty { return null }
            val whole = views.reduce(PlaneArea::joined).shaped(ratio).grown(ROOM).let { if (projection == WorldProjection.Mercator) it.onTiles() else it }
            return JourneyPlan(stations, projection, width, height, whole, views).takeIf { plan -> plan.outlines.all { it.rings.isNotEmpty() } }
        }
    }
}

class JourneyTiming(val start: Int, private val departures: List<Int>, val arrivals: List<Int>, val end: Int) {
    fun leaving(i: Int): Int = departures[i]

    companion object {
        private const val COUNTED_MS = 900
        private const val CLOSEST_MS = 480
        private const val LONGEST_MOVE_MS = 900
        private const val FIRST_LOOK_MS = 300
        private const val LAST_LOOK_MS = 1500

        fun of(stations: Int, fps: Int, start: Int, beats: List<Int>): JourneyTiming {
            fun frames(ms: Int) = (ms * fps / 1000.0).roundToInt().coerceAtLeast(1)
            val found = ArrayList<Int>()
            for (beat in beats.map { (it * fps / 1000.0).roundToInt() }.sorted()) if (beat - start >= frames(FIRST_LOOK_MS) && found.lastOrNull()?.let { beat - it < frames(CLOSEST_MS) } != true) found += beat
            val gap = found.zipWithNext { a, b -> b - a }.sorted().let { it.getOrNull(it.size / 2) } ?: frames(COUNTED_MS)
            while (found.size < stations) found += (found.lastOrNull() ?: start) + gap
            val reach = frames(LONGEST_MOVE_MS) / 2
            val departures = ArrayList<Int>()
            val arrivals = ArrayList<Int>()
            for (i in 0 until stations - 1) {
                val before = arrivals.lastOrNull() ?: maxOf(start, found[i] - gap / 2)
                departures += maxOf(before, found[i] - reach, start) + 1
                arrivals += minOf((found[i] + found[i + 1]) / 2, found[i] + reach)
            }
            return JourneyTiming(start, departures, arrivals, maxOf(found[stations - 1], (arrivals.lastOrNull() ?: start) + frames(LAST_LOOK_MS)))
        }
    }
}
