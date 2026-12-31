package app.absentmotion.model

const val SLOWEST_SHOWN = -1f
const val FASTEST_SHOWN = 5f
private const val LEAST_REACH = 0.02f

fun curveSpeed(values: FloatArray): FloatArray {
    if (values.size < 2) return FloatArray(values.size)
    val step = 1f / (values.size - 1)
    return FloatArray(values.size) { i ->
        val a = maxOf(i - 1, 0)
        val b = minOf(i + 1, values.lastIndex)
        ((values[b] - values[a]) / ((b - a) * step)).coerceIn(2 * SLOWEST_SHOWN, 2 * FASTEST_SHOWN)
    }
}

fun Easing.speedHandles(): List<EasingHandle> {
    if (type != "linear" && type != "cubicBezier" || prefixes.isNotEmpty()) return emptyList()
    val (x1, y1, x2, y2) = if (type == "linear") listOf(1 / 3f, 1 / 3f, 2 / 3f, 2 / 3f) else p
    fun curve(a: Float, b: Float, c: Float, d: Float) = Easing("cubicBezier", listOf(a, b.coerceIn(-2f, 3f), c, d.coerceIn(-2f, 3f)))
    val leaves = (y1 / x1.coerceAtLeast(LEAST_REACH)).coerceIn(SLOWEST_SHOWN, FASTEST_SHOWN)
    val arrives = ((1 - y2) / (1 - x2).coerceAtLeast(LEAST_REACH)).coerceIn(SLOWEST_SHOWN, FASTEST_SHOWN)
    return listOf(
        EasingHandle(x1, leaves, fromX = 0f, fromY = leaves, allowOvershoot = true) { x, speed ->
            val reach = x.coerceIn(LEAST_REACH, 1f)
            curve(reach, speed * reach, x2, y2)
        },
        EasingHandle(x2, arrives, fromX = 1f, fromY = arrives, allowOvershoot = true) { x, speed ->
            val reach = (1 - x).coerceIn(LEAST_REACH, 1f)
            curve(x1, y1, 1 - reach, 1 - speed * reach)
        },
    )
}
