package com.cocplus.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.ReminderSync

/**
 * 重建闹钟。
 *
 * 系统闹钟不会跨重启或改时间保留，所以这几类事件都要重排一遍：
 * - BOOT_COMPLETED：开机
 * - TIME_SET / TIMEZONE_CHANGED：用户改时间或换时区
 * - MY_PACKAGE_REPLACED：应用升级安装后
 *
 * 这里和运行时一样读 AppStateRepository，避免再读 record 模块的镜像数据，
 * 防止两边状态不一致导致按旧任务恢复闹钟。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> Unit

            else -> return
        }
        val appContext = context.applicationContext
        runCatching {
            ReminderSync.rescheduleAll(appContext, AppStateRepository.get(appContext).state)
        }
    }
}
