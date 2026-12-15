package com.cocplus.app.update

import android.content.Context

/**
 * 只保存「检查结果」，不保存下载进度；进程重启后仍能显示新版本角标。
 */
object UpdateStore {
    private const val KEY_LAST_ATTEMPT = "last_attempt_at"
    private const val KEY_LAST_FAILED = "last_attempt_failed"
    private const val KEY_LATEST_CODE = "latest_version_code"
    private const val KEY_LATEST_NAME = "latest_version_name"

    /** 上一次检查失败时不要等满 24 小时，否则断网启动一次就会整天看不到更新角标。 */
    private const val RETRY_AFTER_FAILURE_MS = 60L * 60L * 1000L

    private fun prefs(context: Context) =
        context.getSharedPreferences(UpdateConfig.PREF_NAME, Context.MODE_PRIVATE)

    fun shouldAutoCheck(context: Context): Boolean {
        val store = prefs(context)
        val last = store.getLong(KEY_LAST_ATTEMPT, 0L)
        if (last <= 0L) return true
        val interval = if (store.getBoolean(KEY_LAST_FAILED, false)) {
            RETRY_AFTER_FAILURE_MS
        } else {
            UpdateConfig.AUTO_CHECK_INTERVAL_MS
        }
        return System.currentTimeMillis() - last >= interval
    }

    fun markAttempt(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_ATTEMPT, System.currentTimeMillis()).apply()
    }

    fun markResult(context: Context, success: Boolean) {
        prefs(context).edit().putBoolean(KEY_LAST_FAILED, !success).apply()
    }

    fun recordLatest(context: Context, info: UpdateInfo) {
        prefs(context).edit()
            .putInt(KEY_LATEST_CODE, info.versionCode)
            .putString(KEY_LATEST_NAME, info.versionName)
            .apply()
    }

    fun latestVersionCode(context: Context): Int = prefs(context).getInt(KEY_LATEST_CODE, 0)

    fun latestVersionName(context: Context): String =
        prefs(context).getString(KEY_LATEST_NAME, "").orEmpty()

    fun hasUpdate(context: Context): Boolean {
        val latest = latestVersionCode(context)
        return latest > 0 && latest > AppVersion.code(context)
    }
}
