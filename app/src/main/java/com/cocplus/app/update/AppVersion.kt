package com.cocplus.app.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * 版本号工具。tag 与 CI 使用同一公式：MAJOR * 1_000_000 + MINOR * 1_000 + PATCH。
 */
object AppVersion {

    fun name(context: Context): String = runCatching {
        val manager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(context.packageName, 0)
        }
        info.versionName.orEmpty()
    }.getOrDefault("")

    fun code(context: Context): Int = runCatching {
        val manager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(context.packageName, 0).versionCode
        }
        info
    }.getOrDefault(0)

    /** 把 v0.3.3 / 0.3.3 这类 tag 换算成 versionCode；不符合约定时返回 null。 */
    fun codeFromTag(tag: String): Int? {
        val match = Regex("""^[vV]?(\d+)\.(\d+)\.(\d+)$""").matchEntire(tag.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        if (major > 2_147 || minor > 999 || patch > 999) return null
        return major * 1_000_000 + minor * 1_000 + patch
    }
}
