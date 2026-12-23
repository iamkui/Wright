package com.kingzcheung.xime.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun bottomBarStrokeIcon(
    name: String,
    draw: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(
    fill = null,
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 1.85f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
    pathBuilder = draw,
).build()

/** 极简线性剪贴板图标：圆角边框 + 顶部夹扣 + 两条居中短横线。 */
internal val ClipboardMinimalIcon: ImageVector by lazy {
    bottomBarStrokeIcon("ClipboardMinimal") {
        // 顶部夹扣圆角矩形
        moveTo(10.2f, 3.2f)
        horizontalLineTo(13.8f)
        quadTo(15.0f, 3.2f, 15.0f, 4.4f)
        verticalLineTo(5.0f)
        quadTo(15.0f, 6.2f, 13.8f, 6.2f)
        horizontalLineTo(10.2f)
        quadTo(9.0f, 6.2f, 9.0f, 5.0f)
        verticalLineTo(4.4f)
        quadTo(9.0f, 3.2f, 10.2f, 3.2f)
        close()

        // 剪贴板圆角外框（顶部给夹扣让出缺口，避免线重叠）
        moveTo(15.0f, 4.8f)
        horizontalLineTo(16.2f)
        quadTo(18.6f, 4.8f, 18.6f, 7.2f)
        verticalLineTo(18.0f)
        quadTo(18.6f, 20.4f, 16.2f, 20.4f)
        horizontalLineTo(7.8f)
        quadTo(5.4f, 20.4f, 5.4f, 18.0f)
        verticalLineTo(7.2f)
        quadTo(5.4f, 4.8f, 7.8f, 4.8f)
        horizontalLineTo(9.0f)

        // 内部两条极简内容横线
        moveTo(9.0f, 11.4f)
        horizontalLineTo(15.0f)
        moveTo(9.0f, 15.2f)
        horizontalLineTo(13.2f)
    }
}

/** 线性单色收起键盘图标：圆角键盘轮廓（四点顶排 + 居中空格条）+ 下方圆角收起箭头。 */
internal val HideKeyboardMinimalIcon: ImageVector by lazy {
    bottomBarStrokeIcon("HideKeyboardMinimal") {
        // 键盘圆角外框
        moveTo(5.4f, 4.0f)
        horizontalLineTo(18.6f)
        quadTo(20.8f, 4.0f, 20.8f, 6.2f)
        verticalLineTo(13.0f)
        quadTo(20.8f, 15.2f, 18.6f, 15.2f)
        horizontalLineTo(5.4f)
        quadTo(3.2f, 15.2f, 3.2f, 13.0f)
        verticalLineTo(6.2f)
        quadTo(3.2f, 4.0f, 5.4f, 4.0f)
        close()

        // 键盘内部按键：顶排 4 个极简按键 + 底部居中空格条
        moveTo(6.5f, 7.6f)
        horizontalLineTo(7.3f)
        moveTo(9.9f, 7.6f)
        horizontalLineTo(10.7f)
        moveTo(13.3f, 7.6f)
        horizontalLineTo(14.1f)
        moveTo(16.7f, 7.6f)
        horizontalLineTo(17.5f)
        moveTo(8.4f, 11.6f)
        horizontalLineTo(15.6f)

        // 下方收起箭头
        moveTo(9.0f, 18.0f)
        lineTo(12.0f, 20.8f)
        lineTo(15.0f, 18.0f)
    }
}
