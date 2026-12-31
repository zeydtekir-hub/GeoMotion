package app.absentmotion.ui.editor.panels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntSize
import app.absentmotion.editor.EditorState
import app.absentmotion.editor.keyLayer
import app.absentmotion.engine.NativeEngine
import app.absentmotion.model.Easing
import app.absentmotion.model.FASTEST_SHOWN
import app.absentmotion.model.SLOWEST_SHOWN
import app.absentmotion.model.curveSpeed
import app.absentmotion.model.speedHandles
import kotlin.math.roundToInt

class SpeedGraphPad(val state: EditorState, density: Float) : Pad(density) {
    var easing by mutableStateOf<Easing?>(null)

    private fun geo(size: IntSize): Geo? {
        if (size.width == 0 || size.height == 0) return null
        val k = size.width / 575f
        val h = size.height / k
        if (h <= 84f) return null
        return Geo(k, h, (h - 84f) / (FASTEST_SHOWN - SLOWEST_SHOWN), (SLOWEST_SHOWN + FASTEST_SHOWN) / 2f, SLOWEST_SHOWN, FASTEST_SHOWN)
    }

    init { pointer.listen { easingGraphGestures(state, { geo(pointer.size) }, { easing?.speedHandles() ?: emptyList() }, { true }) } }

    override fun draw(scope: DrawScope) {
        val current = easing ?: return
        val geo = geo(IntSize(scope.size.width.roundToInt(), scope.size.height.roundToInt())) ?: return
        val speeds = curveSpeed(NativeEngine.ease(current.toString(), FloatArray(SAMPLES) { it / (SAMPLES - 1f) }))
        val progress = state.keyTarget?.ref?.let { state.keyLayer?.stretchProgress(it) }
        with(scope) { scale(geo.k, geo.k, Offset.Zero) { drawGraph(geo, speeds, current.speedHandles(), progress, false, speeds.first(), speeds.last()) } }
    }
}
