package com.kingzcheung.xime.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 分体键盘：左右两半键盘，中间留缝。采用线性单色描边风格，颜色由 Icon 的 tint 决定。
 */
internal val SplitKeyboardIcon: ImageVector = ImageVector.Builder("SplitKeyboard", 24.dp, 24.dp, 24f, 24f).apply {
    // 两半的外框（线性单色，无双色底填充）。
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
        roundRect(2f, 6f, 10f, 18f, 1.5f)
        roundRect(14f, 6f, 22f, 18f, 1.5f)
        // 每半两排线性按键短横与一段空格线。
        for (left in listOf(4.2f, 16.2f)) {
            moveTo(left, 9.2f); lineTo(left + 1.4f, 9.2f)
            moveTo(left + 2.4f, 9.2f); lineTo(left + 3.8f, 9.2f)
            moveTo(left, 12f); lineTo(left + 1.4f, 12f)
            moveTo(left + 2.4f, 12f); lineTo(left + 3.8f, 12f)
            moveTo(left, 14.8f); lineTo(left + 3.8f, 14.8f)
        }
    }
}.build()

private fun PathBuilder.roundRect(left: Float, top: Float, right: Float, bottom: Float, corner: Float) {
    moveTo(left + corner, top)
    lineTo(right - corner, top)
    arcTo(corner, corner, 0f, false, true, right, top + corner)
    lineTo(right, bottom - corner)
    arcTo(corner, corner, 0f, false, true, right - corner, bottom)
    lineTo(left + corner, bottom)
    arcTo(corner, corner, 0f, false, true, left, bottom - corner)
    lineTo(left, top + corner)
    arcTo(corner, corner, 0f, false, true, left + corner, top)
    close()
}
