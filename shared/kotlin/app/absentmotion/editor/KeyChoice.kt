package app.absentmotion.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.absentmotion.model.Easing
import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.PathRef
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.effects
import app.absentmotion.model.keyframes
import app.absentmotion.model.reversed
import app.absentmotion.model.shapeKeys
import app.absentmotion.model.withKeyframes
import app.absentmotion.model.withShapeKeys

data class KeyPick(val layer: Long, val ref: PropRef, val index: Int)

data class KeyRow(val layer: Long, val ref: PropRef, val times: List<Float>) {
    val picks: List<KeyPick> get() = times.indices.map { KeyPick(layer, ref, it) }
}

internal fun Layer.keyRows(): List<KeyRow> =
    (keyframedRefs() + PropRef.FillColor + PathRef).distinct().mapNotNull { ref -> keyframes(ref).takeIf { it.size > 1 }?.let { keys -> KeyRow(id, ref, keys.map { it.t }) } }

private fun Layer.withKeys(ref: PropRef, change: (List<Keyframe>) -> List<Keyframe>): Layer {
    if (ref != PathRef) return element(ref)?.let { withElement(ref, it.withKeyframes(change(it.keyframes))) } ?: this
    val shapes = shapeKeys
    val changed = change(shapes.mapIndexed { i, key -> Keyframe(key.t, "$i", key.e) })
    return withShapeKeys(changed.map { shapes[it.v.toInt()].copy(t = it.t, e = it.e) })
}

internal fun Layer.withCurveOn(ref: PropRef, picked: Set<Int>, curve: Easing): Layer {
    val text = curve.takeUnless { it.isLinear }?.toString()
    return withKeys(ref) { keys -> keys.mapIndexed { i, key -> if (i > 0 && i in picked) key.copy(e = text) else key } }
}

internal fun List<Keyframe>.turnedBetween(first: Int, last: Int): List<Keyframe> {
    if (first !in indices || last !in indices || last <= first) return this
    val ends = this[first].t + this[last].t
    fun back(e: String?): String? = e?.let { text -> Easing.parse(text).let { if (it.isLinear) null else (it.reversed() ?: it).toString() } }
    val turned = (first..last).map { i ->
        val source = this[first + last - i]
        source.copy(t = ends - source.t, e = if (i == first) this[first].e else back(this[first + last - i + 1].e))
    }
    return take(first) + turned + drop(last + 1)
}

internal fun List<Keyframe>.stretchedBetween(first: Int, last: Int, factor: Float): List<Keyframe> {
    if (first !in indices || last !in indices || last <= first || !factor.isFinite() || factor <= 0f) return this
    val from = this[first].t
    val span = this[last].t - from
    val room = maxOf(1f, last().t) - last().t
    val most = if (span > 0f) (span + room) / span else 1f
    val scale = factor.coerceAtMost(most)
    val push = span * (scale - 1)
    return mapIndexed { i, key -> if (i <= first) key else if (i <= last) key.copy(t = from + (key.t - from) * scale) else key.copy(t = key.t + push) }
}

internal fun Scene.onPicks(picks: Set<KeyPick>, change: Layer.(PropRef, Set<Int>) -> Layer): Scene =
    updateAll(picks.mapTo(HashSet()) { it.layer }) { layer ->
        picks.filter { it.layer == layer.id }.groupBy { it.ref }.entries.fold(layer) { out, (ref, own) -> out.change(ref, own.mapTo(HashSet()) { it.index }) }
    }

internal fun Scene.withCurveOn(picks: Set<KeyPick>, curve: Easing): Scene = onPicks(picks) { ref, at -> withCurveOn(ref, at, curve) }

internal fun Scene.withPicksReversed(picks: Set<KeyPick>): Scene = onPicks(picks) { ref, at -> withKeys(ref) { it.turnedBetween(at.min(), at.max()) } }

internal fun Scene.withPicksStretched(picks: Set<KeyPick>, factor: Float): Scene = onPicks(picks) { ref, at -> withKeys(ref) { it.stretchedBetween(at.min(), at.max(), factor) } }

class KeyChoice(val state: EditorState) {
    var picks by mutableStateOf<Set<KeyPick>>(emptySet())
        private set

    val rows: List<KeyRow> get() = state.chosenLayers.filter { !it.locked }.flatMap { it.keyRows() }

    val valid: Set<KeyPick> get() = rows.flatMapTo(HashSet()) { it.picks }.let { all -> picks.filterTo(HashSet()) { it in all } }

    val count: Int get() = valid.size
    val curves: Int get() = valid.count { it.index > 0 }
    val canMoveKeys: Boolean get() = valid.groupBy { it.layer to it.ref }.values.any { it.size > 1 }
    val allPicked: Boolean get() = rows.sumOf { it.times.size }.let { it > 0 && it == count }

    fun picked(pick: KeyPick): Boolean = pick in picks

    fun toggle(pick: KeyPick) { picks = if (pick in picks) picks - pick else picks + pick }

    fun toggleRow(row: KeyRow) { picks = if (picks.containsAll(row.picks)) picks - row.picks.toSet() else picks + row.picks }

    fun toggleAll() { picks = if (allPicked) emptySet() else rows.flatMapTo(HashSet()) { it.picks } }

    fun canPaste(how: CurvePaste): Boolean = curves > 0 && state.copiedCurve?.let(how::of) != null

    fun paste(how: CurvePaste): Int = state.copiedCurve?.let(how::of)?.let(::set) ?: 0

    fun set(curve: Easing): Int {
        val chosen = valid
        state.edit { it.withCurveOn(chosen, curve) }
        return chosen.count { it.index > 0 }
    }

    fun reverse() { val chosen = valid; state.edit { it.withPicksReversed(chosen) } }

    fun stretch(percent: Int) { val chosen = valid; state.edit { it.withPicksStretched(chosen, percent / 100f) } }

    fun effectLabel(row: KeyRow): String? {
        if (row.ref.kind != PropRef.Kind.Effect) return null
        val id = state.scene.layer(row.layer)?.effects?.getOrNull(row.ref.effectIndex)?.get("id") ?: return null
        val effect = state.engine.effects.value.find(id) ?: return null
        return effect.name + " · " + (effect.params.firstOrNull { it.id == row.ref.name }?.label ?: row.ref.name)
    }
}
