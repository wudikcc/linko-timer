package com.cocplus.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.ReminderSync

/**
 * 开机后重建提醒。
 *
 * 这里和运行时一样读 AppStateRepository，避免再读 record 模块的镜像数据，
 * 防止两边状态不一致导致开机后按旧任务恢复闹钟。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val appContext = context.applicationContext
        runCatching {
            ReminderSync.rescheduleAll(appContext, AppStateRepository.get(appContext).state)
        }
    }
}
