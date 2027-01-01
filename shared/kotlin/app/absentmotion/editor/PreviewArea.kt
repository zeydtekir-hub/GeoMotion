package app.absentmotion.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.absentmotion.globalState
import kotlin.math.max
import kotlin.math.min

object PreviewArea {
    const val SHORTEST = 2
    private const val FIRST_SECONDS = 3

    private class Chosen(val project: String, val group: List<Long>, val frames: IntRange)

    private var chosen by globalState { mutableStateOf<Chosen?>(null) }
    var repeats by globalState { mutableStateOf(true) }

    fun of(state: EditorState): IntRange? = chosen
        ?.takeIf { it.project == state.projectId && it.group == state.groupPath }
        ?.let { within(it.frames.first, it.frames.last, state.scene.lastFrame) }

    fun suggested(state: EditorState): IntRange {
        val last = max(state.scene.lastFrame, 0)
        val length = FIRST_SECONDS * state.scene.fps
        val first = state.frame.coerceIn(0, max(last + 1 - length, 0))
        return first..min(last, first + length - 1)
    }

    fun choose(state: EditorState, first: Int, last: Int) {
        val frames = within(first, last, state.scene.lastFrame) ?: return clear()
        chosen = Chosen(state.projectId, state.groupPath, frames)
    }

    fun moveStart(state: EditorState, area: IntRange, frame: Int) =
        choose(state, frame.coerceIn(0, max(area.last + 1 - SHORTEST, 0)), area.last)

    fun moveEnd(state: EditorState, area: IntRange, frame: Int) =
        choose(state, area.first, max(frame, area.first + SHORTEST - 1))

    fun clear() {
        chosen = null
    }

    internal fun within(first: Int, last: Int, lastFrame: Int): IntRange? {
        val end = min(last, lastFrame)
        val start = max(first, 0)
        return (start..end).takeIf { end - start + 1 >= SHORTEST }
    }

    internal fun repeated(state: EditorState, frame: Int): IntRange? = of(state)?.takeIf { repeats && frame in it }
}
