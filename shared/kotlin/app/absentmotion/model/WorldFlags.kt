package app.absentmotion.model

class WorldFlag(val key: String, private val called: List<String>) {
    val searchable: List<String> get() = (called + key).filter { it.isNotEmpty() }
    fun name(language: String): String = called.getOrNull(listOf("de", "en", "tr", "ar").indexOf(language))?.ifEmpty { null } ?: called[1]
}

private class FlagTime(val from: Int, val to: Int, val key: String)

class WorldFlags(list: String, rules: String) {
    val all: List<WorldFlag> = list.rows().map { WorldFlag(it[0], it.subList(1, 5)) }
    private val byKey = all.associateBy { it.key }
    private val times = rules.rows().groupBy({ it[0] }) { FlagTime(it[1].toInt(), it[2].toInt(), it[3]) }

    operator fun get(key: String): WorldFlag? = byKey[key]

    fun of(country: WorldCountry): WorldFlag? =
        if (country.year == 0) byKey[country.code.lowercase()]
        else if (!country.named) null
        else times[country.name("en")].let { known -> byKey[known?.firstOrNull { country.year in it.from..it.to }?.key ?: UNKNOWN] }

    companion object {
        const val UNKNOWN = "unknown"
        private fun String.rows() = lines().filter { it.isNotEmpty() }.map { it.split('\t') }
    }
}
