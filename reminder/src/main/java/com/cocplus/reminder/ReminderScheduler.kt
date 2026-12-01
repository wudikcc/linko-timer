package com.cocplus.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerRecord
import com.cocplus.record.TimerRecordRepository

object ReminderScheduler {

    const val CHANNEL_ID = "coc_upgrade_complete"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "升级完成", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "部落冲突建筑、英雄或军队升级完成提醒"
                enableVibration(true)
            }
        )
    }

    fun schedule(context: Context, record: TimerRecord) {
        if (!record.reminderEnabled || record.status == RecordStatus.DELETED) return
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val canScheduleExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        record.leadTimesMinutes.forEach { lead ->
            val triggerAt = record.endAtMillis - lead * 60_000L
            if (triggerAt <= now) return@forEach
            val pendingIntent = pendingIntent(context, record.id, lead)
            runCatching {
                if (canScheduleExact) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    } else {
                        alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    }
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                }
            }
        }
    }

    fun cancel(context: Context, record: TimerRecord) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        record.leadTimesMinutes.forEach { lead ->
            alarmManager.cancel(pendingIntent(context, record.id, lead))
        }
    }

    fun rescheduleAll(context: Context) {
        TimerRecordRepository(context).all()
            .filter { it.status == RecordStatus.ACTIVE && it.reminderEnabled }
            .forEach { schedule(context, it) }
    }

    private fun pendingIntent(context: Context, recordId: String, lead: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_RECORD_ID, recordId)
            .putExtra(EXTRA_LEAD, lead)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, requestCode(recordId, lead), intent, flags)
    }

    private fun requestCode(recordId: String, lead: Int): Int =
        (recordId.hashCode() and 0x00FFFFFF) xor lead

    const val EXTRA_RECORD_ID = "recordId"
    const val EXTRA_LEAD = "lead"
}
