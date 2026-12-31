package app.absentmotion.editor

import app.absentmotion.R
import app.absentmotion.i18n.AppText
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.Scene

internal fun Scene.withMap(map: MediaDeclaration, credit: MediaDeclaration, frame: Int, seconds: Int, label: String, creditLabel: String): Pair<Scene, Long>? {
    val picture = imageLayer(map, frame, seconds)?.withLabel(label) ?: return null
    val notice = imageLayer(credit, frame, seconds)?.withLabel(creditLabel) ?: return null
    return add(picture, listOf(map)).add(notice, listOf(credit)) to picture.id
}

fun EditorState.addMap(map: MediaDeclaration, credit: MediaDeclaration, label: String): Boolean {
    val at = landingFrame()
    return show(scene.withMap(map, credit, at, settings.defaultLayerDuration, label, AppText.get(R.string.map_credit_layer)), at)
}

fun EditorState.addMovingMap(pictures: MapPictures, label: String, bpm: Int): Boolean {
    val at = landingFrame()
    val names = MapNames(label, AppText.get(R.string.map_detail_layer), AppText.get(R.string.map_credit_layer), AppText.get(R.string.map_move_layer))
    return show(scene.withMovingMap(pictures, at, MapMove.markedBeats(scene, at) ?: MapMove.countedBeats(scene, at, bpm), names), at)
}

val EditorState.mapFollowsMarks: Boolean get() = MapMove.markedBeats(scene, landingFrame()) != null

private fun EditorState.show(made: Pair<Scene, Long>?, at: Int): Boolean {
    val (next, id) = made ?: return false
    edit { next }
    if (at != frame) frame = at
    selectedId = id
    panel = EditorPanel.Tools
    addOpen = false
    return true
}
