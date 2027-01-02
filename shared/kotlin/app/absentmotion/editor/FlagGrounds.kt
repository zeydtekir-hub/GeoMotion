package app.absentmotion.editor

class FlagGround(val colour: Int, val width: Int, val height: Int) {
    val plain: Boolean get() = width == 0
}

class FlagGrounds(table: String) {
    private val known = table.lines().filter { it.isNotEmpty() }.map { it.split('\t') }.associate { (key, colour, width, height) ->
        key to FlagGround(0xFF000000.toInt() or colour.drop(1).toInt(16), width.toInt(), height.toInt())
    }

    operator fun get(key: String): FlagGround? = known[key]
}
