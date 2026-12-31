package app.absentmotion.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

internal object OutlineIcons {
    private const val PAIR = "M3 3L15 3L15 15L3 15ZM9 9L21 9L21 21L9 21Z"

    val Unite = icon("Unite", "M3 3L15 3L15 9L21 9L21 21L9 21L9 15L3 15Z", "")
    val Subtract = icon("Subtract", "M3 3L15 3L15 9L9 9L9 15L3 15Z", PAIR)
    val Intersect = icon("Intersect", "M9 9L15 9L15 15L9 15Z", PAIR)
    val Exclude = icon("Exclude", "M3 3L15 3L15 9L21 9L21 21L9 21L9 15L3 15ZM9 9L15 9L15 15L9 15Z", PAIR)
    val Flag = icon("Flag", "M5 21.5V3", "M5 4C8 2.4 11 5.6 14 4.2C15.8 3.4 17.4 3.4 19 4V13.5C17.4 12.9 15.8 12.9 14 13.7C11 15.1 8 11.9 5 13.5")
    val Morph = icon("Morph", "M3 6.5A3.5 3.5 0 1 0 10 6.5A3.5 3.5 0 1 0 3 6.5Z", "M14 14L21 14L21 21L14 21ZM13.5 5.5C16.5 5.5 18 7 18 10.5M15.5 8.5L18 11L20.5 8.5")
    val Map3d = icon("Map3d", "M8 13L16 13L20 21L4 21Z", "M12 3L12 9.5M9 6.5L12 9.5L15 6.5M8 13L16 13L20 21L4 21Z")
    val All = listOf(Unite, Subtract, Intersect, Exclude)

    private fun icon(name: String, filled: String, lines: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(addPathNodes(filled), PathFillType.EvenOdd, fill = SolidColor(Color.White))
        if (lines.isNotEmpty()) addPath(addPathNodes(lines), stroke = SolidColor(Color.White), strokeLineWidth = 1.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()
}
