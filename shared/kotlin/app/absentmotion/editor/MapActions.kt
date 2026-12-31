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
    val (made, id) = scene.withMap(map, credit, at, settings.defaultLayerDuration, label, AppText.get(R.string.map_credit_layer)) ?: return false
    edit { made }
    if (at != frame) frame = at
    selectedId = id
    panel = EditorPanel.Tools
    addOpen = false
    return true
}
