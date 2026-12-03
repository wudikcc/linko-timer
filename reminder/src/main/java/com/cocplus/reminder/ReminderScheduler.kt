package com.cocplus.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerRecord

/**
 * 提醒入口。按用户要求不使用 AlarmManager / 系统闹钟：
 * 到点通知由常驻的前台计时服务轮询触发。
 */
object ReminderScheduler {

    const val CHANNEL_ID = "coc_upgrade_complete"
    const val SERVICE_CHANNEL_ID = "coc_timer_service"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "升级完成", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "部落冲突建筑、英雄或军队升级完成提醒"
                    enableVibration(true)
                }
            )
        }
        if (manager.getNotificationChannel(SERVICE_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(SERVICE_CHANNEL_ID, "后台计时", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "临刻在后台计时时显示的常驻通知"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
    }

    fun schedule(context: Context, record: TimerRecord) {
        if (!record.reminderEnabled || record.status == RecordStatus.DELETED) return
        ReminderForegroundService.ensureRunning(context)
    }

    fun cancel(context: Context, record: TimerRecord) {
        ReminderForegroundService.refresh(context)
    }
}
