package com.kingzcheung.xime.clipboard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import com.kingzcheung.xime.settings.SettingsPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 短信验证码直接交给键盘（同一个进程），不绕系统剪贴板。
 *
 * 以前只走剪贴板：短信到了写进系统剪贴板，键盘再从剪贴板读出来。这条路好几处会丢（用户 12-08「不太稳定」）：
 * - 系统短信应用自己也「自动复制验证码」，紧接着把我们写的那条盖掉：键盘读到的是别人的复制，候选栏不出验证码，
 *   验证码反而当普通复制进了剪贴板历史。
 * - 键盘收着时短信到了，弹出键盘只补读最新那一条；中间有别的复制、或系统那会儿不给读，就没了。
 * - 有的系统在后台写剪贴板会被拦或弹确认。
 * 现在短信一到先交到这里，候选栏从这里拿；系统剪贴板照旧写一份，只为手动粘贴。
 *
 * 只在内存里放验证码；收到短信、认出验证码的时间另记（不记内容），设置页据此告诉用户短信到没到 CyIME。
 */
object SmsCodeInbox {
    data class Code(val text: String, val arrivedAt: Long)

    private val _latest = MutableStateFlow<Code?>(null)
    val latest: StateFlow<Code?> = _latest.asStateFlow()

    fun post(code: String, arrivedAt: Long) {
        if (!VerificationCodeExtractor.isCode(code)) return
        _latest.value = Code(code, arrivedAt)
    }

    // —— 收到情况：只记时间，不记短信和验证码 ——

    private const val TAG = "SmsCodeInbox"
    private const val PREFS = "sms_code_status"
    private const val KEY_LAST_SMS = "last_sms_at"
    private const val KEY_LAST_CODE = "last_code_at"
    private const val KEY_ENABLED_AT = "enabled_at"
    private const val KEY_LAST_SMS_ID = "last_sms_id"

    /** 记录用户开启短信验证码读取的时间，后续只检查开启后的新短信，不读历史短信。 */
    fun markEnabled(context: Context, now: Long = System.currentTimeMillis()) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_ENABLED_AT, 0L) <= 0L) {
            prefs.edit().putLong(KEY_ENABLED_AT, now).apply()
        }
    }

    fun clearEnabled(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_ENABLED_AT)
            .remove(KEY_LAST_SMS_ID)
            .apply()
    }

    /** 收到一条新短信（开关开着、有权限时才会到这里）；[recognized]：认出了验证码。 */
    fun recordSms(context: Context, at: Long, recognized: Boolean) {
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_LAST_SMS, at)
        if (recognized) edit.putLong(KEY_LAST_CODE, at)
        edit.apply()
    }

    data class Status(val lastSmsAt: Long, val lastCodeAt: Long)

    fun status(context: Context): Status {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Status(prefs.getLong(KEY_LAST_SMS, 0L), prefs.getLong(KEY_LAST_CODE, 0L))
    }

    /**
     * 兜底读取系统收件箱（`content://sms/inbox`）中的新验证码短信：
     * 部分系统（如 HyperOS / MIUI 验证码保护、RCS 消息）会拦截或延迟 `SMS_RECEIVED` 广播，
     * 通过 `READ_SMS` 只查询开启功能后且仍在有效期内的最新短信。
     */
    @Synchronized
    fun checkInbox(context: Context, lifetimeMs: Long): Code? {
        if (!SettingsPreferences.isSmsCodeEnabled(context)) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var enabledAt = prefs.getLong(KEY_ENABLED_AT, 0L)
        if (enabledAt <= 0L) {
            // 升级后首次运行：从当前时刻开始只读新短信，避免翻出历史短信。
            enabledAt = now
            prefs.edit().putLong(KEY_ENABLED_AT, enabledAt).apply()
        }
        val minDate = maxOf(enabledAt, now - lifetimeMs)
        val lastId = prefs.getLong(KEY_LAST_SMS_ID, -1L)
        val lastSmsAt = prefs.getLong(KEY_LAST_SMS, 0L)

        var newestId = -1L
        var newestDate = 0L
        var newestBody: String? = null

        runCatching {
            val projection = arrayOf(Telephony.Sms._ID, Telephony.Sms.DATE, Telephony.Sms.BODY)
            val selection = "${Telephony.Sms.DATE} >= ?"
            val selectionArgs = arrayOf(minDate.toString())
            val sortOrder = "${Telephony.Sms.DATE} DESC LIMIT 5"
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                while (cursor.moveToNext()) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    if (id <= lastId && date <= lastSmsAt) break
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    if (newestId < 0L) {
                        newestId = id
                        newestDate = date
                        newestBody = body
                    }
                    val code = VerificationCodeExtractor.extract(body)
                    if (code != null) {
                        prefs.edit().putLong(KEY_LAST_SMS_ID, maxOf(id, lastId)).apply()
                        // 若广播刚在 5 秒内已记录同一条短信，避免重复更新状态。
                        if (kotlin.math.abs(date - lastSmsAt) > 5_000L) {
                            recordSms(context, date, true)
                        }
                        post(code, date)
                        return Code(code, date)
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Failed to query SMS inbox", it) }

        if (newestId > lastId && newestBody != null) {
            prefs.edit().putLong(KEY_LAST_SMS_ID, newestId).apply()
            if (kotlin.math.abs(newestDate - lastSmsAt) > 5_000L) {
                recordSms(context, newestDate, false)
            }
        }
        return null
    }

    /** 监听短信收件箱变化；权限未开或功能关闭时在回调内立即短路。 */
    fun observeInbox(context: Context, onChanged: () -> Unit): ContentObserver? {
        val app = context.applicationContext
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (SettingsPreferences.isSmsCodeEnabled(app) &&
                    ContextCompat.checkSelfPermission(app, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
                ) {
                    onChanged()
                }
            }
        }
        return runCatching {
            app.contentResolver.registerContentObserver(Telephony.Sms.Inbox.CONTENT_URI, true, observer)
            observer
        }.onFailure { Log.w(TAG, "Failed to register SMS inbox observer", it) }.getOrNull()
    }
}
