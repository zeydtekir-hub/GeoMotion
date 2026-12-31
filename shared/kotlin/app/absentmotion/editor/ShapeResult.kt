package app.absentmotion.editor

import androidx.annotation.StringRes
import app.absentmotion.R
import app.absentmotion.model.Contour
import app.absentmotion.model.Scene
import app.absentmotion.platform.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ShapeResult private constructor(val scene: Scene?, @StringRes val problem: Int) {
    constructor(scene: Scene) : this(scene, 0)
    constructor(@StringRes problem: Int) : this(null, problem)
}

internal fun List<Contour>.mapped(by: Matrix): List<Contour> = map { contour ->
    contour.copy(knots = contour.knots.map { it.copy(p = by.map(it.p), inHandle = it.inHandle?.let(by::map), outHandle = it.outHandle?.let(by::map)) })
}

internal fun Matrix.inverted(): Matrix? = Matrix().takeIf { invert(it) }?.takeIf { inverse -> FloatArray(9).also(inverse::getValues).all(Float::isFinite) }

internal suspend fun EditorState.applyShape(layerId: Long, make: (Scene) -> ShapeResult): Int? {
    val before = scene
    val made = withContext(Dispatchers.Default) { make(before) }
    val next = made.scene ?: return made.problem
    if (scene.node !== before.node) return R.string.combine_changed
    edit { next }
    if (scene.node === before.node) return null
    MultiSelect.clear()
    selectedId = layerId
    panel = EditorPanel.Tools
    return null
}
