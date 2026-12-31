package app.absentmotion.editor

import app.absentmotion.R
import app.absentmotion.audio.soundUri
import app.absentmotion.i18n.AppText
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.Scene
import app.absentmotion.platform.Context
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

internal fun Scene.withMap(map: MediaDeclaration, credit: MediaDeclaration, frame: Int, seconds: Int, label: String, creditLabel: String): Pair<Scene, Long>? {
    val picture = imageLayer(map, frame, seconds)?.withLabel(label) ?: return null
    val notice = imageLayer(credit, frame, seconds)?.withLabel(creditLabel) ?: return null
    return add(picture, listOf(map)).add(notice, listOf(credit)) to picture.id
}

fun EditorState.addMap(map: MediaDeclaration, credit: MediaDeclaration, label: String): Boolean {
    val at = landingFrame()
    return show(scene.withMap(map, credit, at, settings.defaultLayerDuration, label, AppText.get(R.string.map_credit_layer)), at)
}

suspend fun EditorState.addMovingMap(context: Context, pictures: MapPictures, label: String, bpm: Int): Boolean {
    val timing = mapTiming(context, bpm)
    val names = MapNames(label, AppText.get(R.string.map_detail_layer), AppText.get(R.string.map_credit_layer), AppText.get(R.string.map_move_layer))
    return show(scene.withMovingMap(pictures, timing, names), timing.start)
}

private suspend fun EditorState.mapTiming(context: Context, bpm: Int): MapTiming {
    val at = landingFrame()
    return MapMove.onMarks(scene, at) ?: scene.musicAt(at)?.let { MapMove.onBeats(scene, at, heardBeats(context, it)) } ?: MapMove.counted(scene, at, bpm)
}

private suspend fun EditorState.heardBeats(context: Context, music: Layer): List<Int> = try {
    val analysis = analyzeLayerBeats(context, scene, music)
    if (analysis.rhythmic) MapMove.calmed(analysis.pick()).map { (music.startTime + it).roundToInt() } else emptyList()
} catch (e: IllegalStateException) {
    if (e is CancellationException) throw e
    emptyList()
}

internal fun Scene.musicAt(frame: Int): Layer? = layers
    .filter { it.soundUri != null && !it.hidden && frame in frameAt(it.startTime)..frameAt(it.endTime) }
    .maxWithOrNull(compareBy({ it.kind == "audio" }, { it.endTime - it.startTime }))

enum class MapTempo { Marks, Music, Counted }

val EditorState.mapTempo: MapTempo get() {
    val at = landingFrame()
    return when {
        MapMove.onMarks(scene, at) != null -> MapTempo.Marks
        scene.musicAt(at) != null -> MapTempo.Music
        else -> MapTempo.Counted
    }
}

private fun EditorState.show(made: Pair<Scene, Long>?, at: Int): Boolean {
    val (next, id) = made ?: return false
    edit { next }
    if (at != frame) frame = at
    selectedId = id
    panel = EditorPanel.Tools
    addOpen = false
    return true
}
