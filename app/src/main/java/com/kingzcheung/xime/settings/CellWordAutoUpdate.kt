package com.kingzcheung.xime.settings

import android.content.Context

/** 已移除词库自动检查更新功能，保留最小壳体兼容旧调用点与单元测试。 */
object CellWordAutoUpdate {
    const val KEY_ENABLED = "cell_word_auto_update"
    internal const val INTERVAL_MS = 24L * 60 * 60 * 1000

    @Suppress("UNUSED_PARAMETER")
    fun isEnabled(context: Context): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun setEnabled(context: Context, enabled: Boolean) {
        SettingsPreferences.getPrefsPublic(context).edit().putBoolean(KEY_ENABLED, false).apply()
    }

    internal fun due(now: Long, checkedAt: Long): Boolean = now < checkedAt || now - checkedAt >= INTERVAL_MS

    internal fun shouldApply(state: CellDictionaryState): Boolean =
        !state.reimportPending && state.downloadedWordRevision != state.appliedWordRevision &&
            state.selected == state.applied && state.selectedEnglish == state.appliedEnglish

    @Suppress("UNUSED_PARAMETER")
    fun onKeyboardHidden(context: Context) = Unit
}
