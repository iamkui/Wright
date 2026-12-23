package com.kingzcheung.xime.ui.keyboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.kingzcheung.xime.settings.SettingsPreferences

/** 上/下滑提示显示开关（键面提示与滑动气泡是否显示）。 */
data class SwipeHintsEnabled(val up: Boolean, val down: Boolean)

/** 当前渲染布局生效的独立角标开关，供 KeyButton 等子组件读取。 */
internal val LocalSwipeHintsEnabled = staticCompositionLocalOf<SwipeHintsEnabled?> { null }

/**
 * 记忆并监听「上滑/下滑提示」设置开关；[layoutKey] 非空时按对应布局独立读写（未单设时回退全局值），
 * 切换布局或在自定义按键页修改后即时生效。
 */
@Composable
internal fun rememberSwipeHintsEnabled(layoutKey: String? = null): SwipeHintsEnabled {
    val context = LocalContext.current
    fun readUp() = if (layoutKey != null) SettingsPreferences.isSwipeUpHintsEnabledFor(context, layoutKey)
        else SettingsPreferences.isSwipeUpHintsEnabled(context)
    fun readDown() = if (layoutKey != null) SettingsPreferences.isSwipeDownHintsEnabledFor(context, layoutKey)
        else SettingsPreferences.isSwipeDownHintsEnabled(context)

    var swipeUpHintsEnabled by remember(context, layoutKey) { mutableStateOf(readUp()) }
    var swipeDownHintsEnabled by remember(context, layoutKey) { mutableStateOf(readDown()) }

    DisposableEffect(context, layoutKey) {
        val prefs = SettingsPreferences.getPrefsPublic(context)
        val upKey = layoutKey?.let(SettingsPreferences::swipeUpHintsKey)
        val downKey = layoutKey?.let(SettingsPreferences::swipeDownHintsKey)
        val listener =
            android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                when (key) {
                    SettingsPreferences.KEY_SWIPE_UP_HINTS_ENABLED, upKey ->
                        swipeUpHintsEnabled = readUp()
                    SettingsPreferences.KEY_SWIPE_DOWN_HINTS_ENABLED, downKey ->
                        swipeDownHintsEnabled = readDown()
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return SwipeHintsEnabled(swipeUpHintsEnabled, swipeDownHintsEnabled)
}
