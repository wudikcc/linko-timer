package com.cocplus.app.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

object ApkInstaller {

    fun canInstall(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }

    /** 打开「安装未知应用」授权页；返回 false 表示没有找到对应设置页。 */
    fun openPermissionSettings(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val packageUri = Uri.parse("package:${activity.packageName}")
        val withPackage = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
        if (runCatching { activity.startActivity(withPackage) }.isSuccess) return true
        val generic = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        return runCatching { activity.startActivity(generic) }.isSuccess
    }

    fun install(activity: Activity, apk: File) {
        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, UpdateConfig.APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(intent)
    }
}
