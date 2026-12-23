package com.kingzcheung.xime.model

import android.content.Context

/** 已移除后台自动更新检查功能，保留版本比较与用户安装状态记录方法供模型管理复用。 */
object ModelAutoUpdater {
    private const val PREFS = "model_auto_update"
    private const val KEY_ENABLED = "enabled"
    private const val PIN_PREFIX = "pinned_"
    private const val ATTEMPT_PREFIX = "attempt_"

    internal const val MAX_ATTEMPTS = 3
    internal const val RETRY_INTERVAL_MS = 6 * 60 * 60 * 1000L
    internal const val SCAN_INTERVAL_MS = 6 * 60 * 60 * 1000L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Suppress("UNUSED_PARAMETER")
    fun isEnabled(context: Context): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, false).apply()
    }

    /** 模型目录里可下载的最新版本（目录里第一个没退役的）。 */
    internal fun latestVersion(model: ModelInfo): ModelVersion? = model.downloadableVersions.firstOrNull()

    /** [candidate] 比 [installed] 新：目录里越靠前越新；认不出的版本不算更新的。 */
    internal fun isNewer(model: ModelInfo, candidate: ModelVersion, installed: ModelVersion): Boolean {
        val c = model.versions.indexOfFirst { it.version == candidate.version }
        val i = model.versions.indexOfFirst { it.version == installed.version }
        return c >= 0 && i >= 0 && c < i
    }

    internal fun pendingUpdate(model: ModelInfo, installed: ModelVersion?, pinned: String?): ModelVersion? {
        installed ?: return null
        val latest = latestVersion(model) ?: return null
        if (pinned != null && pinned == installed.version) return null
        return latest.takeIf { isNewer(model, it, installed) }
    }

    internal fun attemptAllowed(record: String?, version: String, now: Long): Boolean {
        val parts = record?.split('|') ?: return true
        if (parts.size != 3 || parts[0] != version) return true
        val count = parts[1].toIntOrNull() ?: return true
        val last = parts[2].toLongOrNull() ?: return true
        return count < MAX_ATTEMPTS && (now - last >= RETRY_INTERVAL_MS || now < last)
    }

    internal fun nextAttempt(record: String?, version: String, now: Long): String {
        val parts = record?.split('|')
        val count = if (parts?.size == 3 && parts[0] == version) parts[1].toIntOrNull() ?: 0 else 0
        return "$version|${count + 1}|$now"
    }

    fun pinnedVersion(context: Context, id: String): String? = prefs(context).getString(PIN_PREFIX + id, null)

    fun onUserInstalled(context: Context, model: ModelInfo, version: ModelVersion?) {
        val editor = prefs(context).edit().remove(ATTEMPT_PREFIX + model.id)
        val latest = latestVersion(model)
        if (version == null || latest == null || version.version == latest.version) editor.remove(PIN_PREFIX + model.id)
        else editor.putString(PIN_PREFIX + model.id, version.version)
        editor.apply()
    }

    fun onUserDeleted(context: Context, id: String) {
        prefs(context).edit().remove(PIN_PREFIX + id).remove(ATTEMPT_PREFIX + id).apply()
    }

    @Suppress("UNUSED_PARAMETER")
    fun updateNote(context: Context, model: ModelInfo, installedVersion: String?): String? = null

    internal fun scanDue(lastScanAt: Long, now: Long): Boolean =
        lastScanAt <= 0L || now < lastScanAt || now - lastScanAt >= SCAN_INTERVAL_MS

    @Suppress("UNUSED_PARAMETER")
    fun start(context: Context, force: Boolean = false) = Unit
}
