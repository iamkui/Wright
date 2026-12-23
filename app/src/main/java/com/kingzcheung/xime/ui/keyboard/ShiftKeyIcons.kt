package com.kingzcheung.xime.ui.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.kingzcheung.xime.viewmodel.ShiftMode

/** 将键面字重档位（200/300/400/500）映射为 0..3 索引，便于按档位缓存矢量图标。 */
internal fun keyWeightBucket(fontWeight: Int): Int = when {
    fontWeight <= 200 -> 0
    fontWeight <= 300 -> 1
    fontWeight <= 400 -> 2
    else -> 3
}

/** 24×24 视口下的线宽：随「键面字体粗细」同步变化，保持上档/删除/回车与键面字母视觉粗细一致。 */
internal fun keyIconStrokeWidth(fontWeight: Int): Float = when (keyWeightBucket(fontWeight)) {
    0 -> 1.15f
    1 -> 1.45f
    2 -> 1.85f
    else -> 2.25f
}

private val KEY_ICON_BUCKET_WEIGHTS = intArrayOf(200, 300, 400, 500)

private fun keyVectorIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector = ImageVector.Builder(
    name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).apply(block).build()

/**
 * Shift 三态用标准上箭头区分：关闭为空心箭头，单次大写为实心箭头，
 * 大写锁定为实心箭头加底横线。三种状态只看形状就能分清，不依赖配色；
 * 线条粗细跟随「键面字体粗细」设置同步调整。
 */
internal object ShiftKeyIcons {
    private fun PathBuilder.arrow(stemBottom: Float) {
        moveTo(12f, 3.8f)
        lineTo(20.2f, 12.4f)
        lineTo(15.4f, 12.4f)
        lineTo(15.4f, stemBottom)
        lineTo(8.6f, stemBottom)
        lineTo(8.6f, 12.4f)
        lineTo(3.8f, 12.4f)
        close()
    }

    private val offByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("ShiftOff_$bucket") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) { arrow(19.4f) }
        }
    }

    private val singleByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("ShiftSingle_$bucket") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = (w * 0.65f).coerceAtLeast(0.75f),
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) { arrow(19.4f) }
        }
    }

    private val lockedByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("ShiftLocked_$bucket") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = (w * 0.65f).coerceAtLeast(0.75f),
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) { arrow(16.0f) }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.8f, 19.8f)
                lineTo(16.2f, 19.8f)
            }
        }
    }

    val Off: ImageVector get() = offByBucket[keyWeightBucket(DEFAULT_KEY_FONT_WEIGHT)]
    val Single: ImageVector get() = singleByBucket[keyWeightBucket(DEFAULT_KEY_FONT_WEIGHT)]
    val Locked: ImageVector get() = lockedByBucket[keyWeightBucket(DEFAULT_KEY_FONT_WEIGHT)]

    fun forMode(mode: ShiftMode, fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector {
        val bucket = keyWeightBucket(fontWeight)
        return when (mode) {
            ShiftMode.OFF -> offByBucket[bucket]
            ShiftMode.CAPS -> lockedByBucket[bucket]
            else -> singleByBucket[bucket]
        }
    }

    fun description(mode: ShiftMode): String = when (mode) {
        ShiftMode.OFF -> "Shift，小写"
        ShiftMode.CAPS -> "Shift，大写锁定"
        else -> "Shift，下一个字母大写"
    }
}

/**
 * 删除键与回车动作键的可变线宽线性单色图标，线条粗细随「键面字体粗细」同步变化。
 */
internal object KeyboardActionIcons {
    private val backspaceByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("KeyBackspace_$bucket") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.8f, 5.5f)
                lineTo(18.8f, 5.5f)
                quadTo(20.8f, 5.5f, 20.8f, 7.5f)
                lineTo(20.8f, 16.5f)
                quadTo(20.8f, 18.5f, 18.8f, 18.5f)
                lineTo(8.8f, 18.5f)
                lineTo(3.3f, 12.0f)
                close()
                // 内侧 × 符号
                moveTo(11.8f, 9.6f)
                lineTo(16.6f, 14.4f)
                moveTo(16.6f, 9.6f)
                lineTo(11.8f, 14.4f)
            }
        }
    }

    private val returnByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("KeyReturn_$bucket") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19.0f, 6.5f)
                lineTo(19.0f, 12.0f)
                quadTo(19.0f, 13.8f, 17.2f, 13.8f)
                lineTo(5.4f, 13.8f)
                moveTo(9.4f, 9.8f)
                lineTo(5.4f, 13.8f)
                lineTo(9.4f, 17.8f)
            }
        }
    }

    private val searchByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("KeySearch_$bucket") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // 半径 6.0、圆心 (10.5, 10.5)
                moveTo(16.5f, 10.5f)
                arcTo(6.0f, 6.0f, 0f, isMoreThanHalf = true, isPositiveArc = true, 4.5f, 10.5f)
                arcTo(6.0f, 6.0f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.5f, 10.5f)
                moveTo(15.0f, 15.0f)
                lineTo(19.8f, 19.8f)
            }
        }
    }

    private val sendByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("KeySend_$bucket") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.8f, 5.2f)
                lineTo(20.2f, 12.0f)
                lineTo(3.8f, 18.8f)
                lineTo(6.4f, 12.0f)
                close()
                moveTo(6.4f, 12.0f)
                lineTo(13.2f, 12.0f)
            }
        }
    }

    private val checkByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("KeyCheck_$bucket") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.6f, 12.5f)
                lineTo(9.6f, 17.5f)
                lineTo(19.4f, 6.8f)
            }
        }
    }

    private val navigateNextByBucket: Array<ImageVector> = Array(4) { bucket ->
        val w = keyIconStrokeWidth(KEY_ICON_BUCKET_WEIGHTS[bucket])
        keyVectorIcon("KeyNavigateNext_$bucket") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.0f, 6.0f)
                lineTo(15.5f, 12.0f)
                lineTo(9.0f, 18.0f)
            }
        }
    }

    fun backspace(fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector =
        backspaceByBucket[keyWeightBucket(fontWeight)]

    fun keyboardReturn(fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector =
        returnByBucket[keyWeightBucket(fontWeight)]

    fun search(fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector =
        searchByBucket[keyWeightBucket(fontWeight)]

    fun send(fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector =
        sendByBucket[keyWeightBucket(fontWeight)]

    fun check(fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector =
        checkByBucket[keyWeightBucket(fontWeight)]

    fun navigateNext(fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector =
        navigateNextByBucket[keyWeightBucket(fontWeight)]

    fun forAction(text: String, fontWeight: Int = DEFAULT_KEY_FONT_WEIGHT): ImageVector = when (text) {
        "删除" -> backspace(fontWeight)
        "搜索" -> search(fontWeight)
        "发送" -> send(fontWeight)
        "下一步", "下一个" -> navigateNext(fontWeight)
        "确定", "完成", "前往" -> check(fontWeight)
        else -> keyboardReturn(fontWeight)
    }
}
