package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallToAction
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import com.kingzcheung.xime.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kingzcheung.xime.keyboard.KeyboardPanelLaunch
import com.kingzcheung.xime.settings.SettingsPreferences
import com.kingzcheung.xime.ui.keyboard.rememberBottomRowEnabled
import com.kingzcheung.xime.ui.keyboard.rememberFloatingGeometryLocked
import com.kingzcheung.xime.ui.keyboard.rememberInlineQuickActionEditing
import kotlin.math.roundToInt

internal fun keyboardPanelTitle(panel: KeyboardPanelLaunch.Panel) = when (panel) {
    KeyboardPanelLaunch.Panel.RESIZE -> "键盘尺寸与位置"
    KeyboardPanelLaunch.Panel.ARRANGE -> "工具栏与菜单排列"
}

@Composable
internal fun BottomRowIconPositionControls(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var verticalOffset by remember(context) { mutableIntStateOf(SettingsPreferences.getBottomRowVerticalOffsetDp(context)) }
    var horizontalPadding by remember(context) { mutableIntStateOf(SettingsPreferences.getBottomRowHorizontalPaddingDp(context)) }
    DisposableEffect(context) {
        val prefs = SettingsPreferences.getPrefsPublic(context)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                SettingsPreferences.KEY_BOTTOM_ROW_VERTICAL_OFFSET_DP ->
                    verticalOffset = SettingsPreferences.getBottomRowVerticalOffsetDp(context)
                SettingsPreferences.KEY_BOTTOM_ROW_HORIZONTAL_PADDING_DP ->
                    horizontalPadding = SettingsPreferences.getBottomRowHorizontalPaddingDp(context)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val verticalLabel = when {
        verticalOffset > 0 -> "上移 ${verticalOffset} dp"
        verticalOffset < 0 -> "下移 ${-verticalOffset} dp"
        else -> "居中 0 dp"
    }
    val isDefault = verticalOffset == SettingsPreferences.DEFAULT_BOTTOM_ROW_VERTICAL_OFFSET_DP &&
        horizontalPadding == SettingsPreferences.DEFAULT_BOTTOM_ROW_HORIZONTAL_PADDING_DP
    Column(
        modifier = modifier
            .fillMaxWidth()
            .settingsSearchAnchor("底部图标位置")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("底部图标位置", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    SettingsPreferences.setBottomRowVerticalOffsetDp(context, SettingsPreferences.DEFAULT_BOTTOM_ROW_VERTICAL_OFFSET_DP)
                    SettingsPreferences.setBottomRowHorizontalPaddingDp(context, SettingsPreferences.DEFAULT_BOTTOM_ROW_HORIZONTAL_PADDING_DP)
                },
                enabled = !isDefault,
            ) { Text("恢复默认") }
        }
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("上下位置", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text(verticalLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = verticalOffset.toFloat(),
                onValueChange = {
                    val v = it.roundToInt()
                    verticalOffset = v
                    SettingsPreferences.setBottomRowVerticalOffsetDp(context, v)
                },
                valueRange = SettingsPreferences.MIN_BOTTOM_ROW_VERTICAL_OFFSET_DP.toFloat()..SettingsPreferences.MAX_BOTTOM_ROW_VERTICAL_OFFSET_DP.toFloat(),
                modifier = Modifier.testTag("bottom-row-vertical-offset"),
            )
            Row(Modifier.fillMaxWidth()) {
                Text("靠下", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("靠上", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("左右边距", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text("${horizontalPadding} dp", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = horizontalPadding.toFloat(),
                onValueChange = {
                    val v = it.roundToInt()
                    horizontalPadding = v
                    SettingsPreferences.setBottomRowHorizontalPaddingDp(context, v)
                },
                valueRange = SettingsPreferences.MIN_BOTTOM_ROW_HORIZONTAL_PADDING_DP.toFloat()..SettingsPreferences.MAX_BOTTOM_ROW_HORIZONTAL_PADDING_DP.toFloat(),
                modifier = Modifier.testTag("bottom-row-horizontal-padding"),
            )
            Row(Modifier.fillMaxWidth()) {
                Text("靠边", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("靠中", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun KeyboardPanelSettingsContent(panel: KeyboardPanelLaunch.Panel, onBack: () -> Unit) {
    KeyboardSettingsScaffold(keyboardPanelTitle(panel), onBack, preview = true, editPanel = panel) { modifier ->
        Column(modifier) {
            if (panel == KeyboardPanelLaunch.Panel.RESIZE) {
                val context = LocalContext.current
                SettingsToggleItem(Icons.Outlined.Lock, "锁定悬浮键盘位置和大小",
                    "锁定后不能移动或缩放，长按底部横条解锁",
                    checked = rememberFloatingGeometryLocked(),
                    onCheckedChange = { SettingsPreferences.setFloatingGeometryLocked(context, it) })
            }
            if (panel == KeyboardPanelLaunch.Panel.ARRANGE) {
                val context = LocalContext.current
                val bottomEnabled = rememberBottomRowEnabled()
                SettingsToggleItem(Icons.Outlined.Edit, "在菜单里直接编辑",
                    "在展开的菜单里直接调整按钮顺序和显示",
                    checked = rememberInlineQuickActionEditing(),
                    onCheckedChange = { SettingsPreferences.setInlineQuickActionEditing(context, it) })
                // 键盘下方那排按钮：左剪贴板、右收起键盘；中间留白是否滑动移光标由「底部留白滑动移动光标」控制。
                SettingsToggleItem(Icons.Outlined.CallToAction, "键盘底部按钮",
                    "左：剪贴板 · 右：收起键盘（开启「底部留白滑动移动光标」后中间空白区可滑动移光标）",
                    checked = bottomEnabled,
                    onCheckedChange = { SettingsPreferences.setBottomRowEnabled(context, it) })
                if (bottomEnabled) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    BottomRowIconPositionControls()
                }
            }
            Text(
                when (panel) {
                    KeyboardPanelLaunch.Panel.RESIZE -> "点「调整尺寸」后拖动边框，调好点「确认」。"
                    KeyboardPanelLaunch.Panel.ARRANGE -> "点「编辑排列」后拖动按钮，点勾号保存。按钮少又想靠边时，拖几个「空位」占住其他格。"
                },
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
