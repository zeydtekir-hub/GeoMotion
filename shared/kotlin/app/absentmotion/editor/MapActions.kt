package app.absentmotion.editor

import app.absentmotion.R
import app.absentmotion.audio.soundUri
import app.absentmotion.effects.EffectCatalog
import app.absentmotion.i18n.AppText
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.Scene
import app.absentmotion.platform.Context
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

internal fun Scene.withMap(map: MediaDeclaration, credit: MediaDeclaration, frame: Int, seconds: Int, label: String, creditLabel: String, lands: MapLands? = null): Pair<Scene, Long>? {
    val picture = imageLayer(map, frame, seconds)?.withLabel(label) ?: return null
    val notice = imageLayer(credit, frame, seconds)?.withLabel(creditLabel) ?: return null
    return add(picture, listOf(map)).withLands(lands, picture.id, 1f).add(notice, listOf(credit)) to picture.id
}

fun EditorState.addMap(map: MediaDeclaration, credit: MediaDeclaration, label: String, lands: MapLands? = null): Boolean {
    val at = landingFrame()
    return show(scene.withMap(map, credit, at, settings.defaultLayerDuration, label, AppText.get(R.string.map_credit_layer), lands), at)
}

suspend fun EditorState.addMovingMap(context: Context, pictures: MapPictures, label: String, bpm: Int, lands: MapLands? = null): Boolean {
    val timing = mapTiming(context, landingFrame(), bpm)
    val names = MapNames(label, AppText.get(R.string.map_detail_layer), AppText.get(R.string.map_credit_layer), AppText.get(R.string.map_move_layer))
    return show(scene.withMovingMap(pictures, timing, names, lands), timing.start)
}

private suspend fun EditorState.mapTiming(context: Context, at: Int, bpm: Int): MapTiming =
    MapMove.onMarks(scene, at) ?: scene.musicAt(at)?.let { MapMove.onBeats(scene, at, heardBeats(context, it)) } ?: MapMove.counted(scene, at, bpm)

private fun EditorState.tiltEffects(): TiltEffects? {
    val catalog = EffectCatalog.read(settings.context)
    return TiltEffects((catalog.find("absent.backdrop") ?: return null).instance(), (catalog.find("absent.flip") ?: return null).instance())
}

private fun tiltNames() = TiltNames(AppText.get(R.string.model_layer_camera), AppText.get(R.string.map_3d), AppText.get(R.string.map_credit_layer))

suspend fun EditorState.addFlyingMap(context: Context, maps: List<MediaDeclaration>, credit: MediaDeclaration, label: String, bpm: Int, lands: MapLands? = null): Boolean {
    val timing = mapTiming(context, landingFrame(), bpm)
    val made = scene.withFlyingMap(TiltPictures(maps, credit), timing, tiltEffects() ?: return false, tiltNames(), label, AppText.get(R.string.map_detail_layer), settings.defaultLayerDuration, lands)
    return show(made, timing.start)
}

suspend fun EditorState.add3dMap(context: Context): Boolean {
    if (inGroup) return false
    playing = false
    val chosen = selectedId
    val timing = mapTiming(context, frame, MapTilt.BPM)
    return show(scene.with3dMap(chosen, timing, tiltEffects() ?: return false, tiltNames()), timing.start)
}

internal suspend fun EditorState.journeyBeats(context: Context, at: Int): List<Int> {
    val marks = scene.bookmarks.filter { it > scene.frameStart(at) }
    return if (marks.size >= JOURNEY_MARKS) marks else scene.musicAt(at)?.let { heardBeats(context, it) }.orEmpty()
}

private const val JOURNEY_MARKS = 3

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
