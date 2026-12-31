package app.absentmotion.tools

internal fun safeName(title: String): String {
    val clean = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().trim('.')
    return clean.take(80).trim().ifEmpty { "Download" }
}
