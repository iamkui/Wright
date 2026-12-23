package com.kingzcheung.xime.ui.keyboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kingzcheung.xime.keyboard.ToolbarAction
import com.kingzcheung.xime.keyboard.ToolbarButtonItem
import com.kingzcheung.xime.speech.RecognitionState

/**
 * 底部功能栏：
 * 默认三区布局（左：剪贴板，中：无按键空白区长按左右移动光标，右：收起键盘）；
 * 若用户自行在「排列」中增减到其他按钮数量，则回退到可排序等分布局。
 */
@Composable
internal fun KeyboardBottomButtonRow(
    actions: List<ToolbarAction>,
    visuals: CandidateBarVisuals,
    voiceAmplitude: Float,
    voiceState: RecognitionState,
    onReorder: ((List<String>) -> Unit)?,
    onCursorMove: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // 玻璃时字色和工具栏一样按玻璃算（CandidateBar 同一套），深色应用透上来也看得清。
    val glass = LocalKeyboardInputPreferences.current.frostedGlass
    val themeSurface = com.kingzcheung.xime.ui.theme.LocalMaterialPalette.current?.surface
        ?: visuals.preeditBackgroundColor.takeUnless { it == Color.Unspecified || it.alpha == 0f }
        ?: if (visuals.isDarkTheme) Color(0xFF202020) else Color(0xFFF2F2F2)
    val themeKey = com.kingzcheung.xime.ui.theme.LocalKeyboardPalette.current?.key ?: themeSurface
    val shadowRadius = with(LocalDensity.current) { 1.dp.toPx() }
    val glassNormalized = glass.normalized()
    val panelOpacity = com.kingzcheung.xime.ui.theme.LocalSharedKeyboardBackdrop.current?.opacity
        ?: glassNormalized.backgroundOpacity
    val stripGlass = glass.copy(backgroundOpacity = maxOf(panelOpacity, glassNormalized.keyOpacity))
    val textSurface = remember(stripGlass, themeSurface, themeKey, shadowRadius, visuals.textColor, visuals.selectedTextColor, visuals.accentColor) {
        if (glass.enabled) resolveFrostedTextSurface(themeSurface, visuals.textColor,
            visuals.selectedTextColor, visuals.accentColor, stripGlass, themeKey, shadowRadius) else null
    }
    val protectedVisuals = visuals.withTextSurface(textSurface)
    val buttonBounds = remember(actions) { HashMap<String, Rect>() }
    val buttons = actions.filterNot { it.item is ToolbarButtonItem.Blank }.map { it.item.id }
    val isLeftCenterRight = actions.size == 2 && actions.none { it.item is ToolbarButtonItem.Blank }
    val prefs = LocalKeyboardInputPreferences.current
    val verticalOffsetDp = prefs.bottomRowVerticalOffsetDp
    val horizontalPaddingDp = prefs.bottomRowHorizontalPaddingDp
    Box(modifier.glassTextHalo(textSurface?.halo).testTag("keyboard-bottom-row")) {
        val strip = if (onCursorMove == null) Modifier else Modifier.bottomLiftCursor(
            onCursorMove = onCursorMove,
            buttonsInRoot = { buttons.mapNotNull { buttonBounds[it] } },
            longPressToMoveCursor = true,
        )
        Box(Modifier.fillMaxSize().then(strip), contentAlignment = Alignment.Center) {
            if (isLeftCenterRight) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPaddingDp.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEach { action ->
                        val hit = Modifier.width(52.dp).onGloballyPositioned {
                            buttonBounds[action.item.id] = it.boundsInRoot()
                        }
                        ToolbarActionButton(
                            action, protectedVisuals, protectedVisuals.textColor, voiceAmplitude, voiceState,
                            modifier = hit,
                            iconSize = 27.dp,
                            iconVerticalOffsetDp = verticalOffsetDp.toFloat(),
                        )
                    }
                }
            } else {
                ReorderableToolbar(
                    actions,
                    protectedVisuals.accentColor,
                    onReorder,
                    Modifier.fillMaxWidth().padding(horizontal = horizontalPaddingDp.dp),
                ) { action ->
                    // 保持整行等分。开了移光标时，宽格只把图标周围留给点按和长按换位。
                    val hit = if (onCursorMove == null || action.item is ToolbarButtonItem.Blank) Modifier
                        else Modifier.widthIn(max = 52.dp).onGloballyPositioned {
                            buttonBounds[action.item.id] = it.boundsInRoot()
                        }
                    ToolbarActionButton(action, protectedVisuals, protectedVisuals.textColor, voiceAmplitude, voiceState,
                        modifier = hit.fillMaxWidth(),
                        iconSize = 27.dp,
                        iconVerticalOffsetDp = verticalOffsetDp.toFloat())
                }
            }
        }
    }
}
