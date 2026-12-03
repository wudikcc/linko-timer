package com.cocplus.reminder

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerRecord

/**
 * 统一的通知发出逻辑。闹钟到点由 [ReminderReceiver] 调用；
 * 开机、改系统时间、升级安装后由 [ReminderScheduler.catchUpMissed] 对刚到期
 * 但没发出的提醒做一次补发，补发同样走这里的去重表，不会重复打扰。
 */
object ReminderDelivery {

    const val CATCH_UP_WINDOW_MS = 30 * 60_000L

    /** 闹钟提前几毫秒触发时仍然照发，避免被去重逻辑误判为「还没到点」。 */
    private const val EARLY_TOLERANCE_MS = 5_000L

    private const val PREFS_NAME = "coc_plus_reminder_delivery"
    private const val KEY_DELIVERED = "delivered"
    private const val MAX_KEYS = 80

    fun deliver(
        context: Context,
        record: TimerRecord,
        lead: Int,
        scheduledAt: Long,
        receivedAt: Long,
        dedupe: Boolean = false,
        catchUp: Boolean = false,
    ): Boolean {
        if (record.status == RecordStatus.DELETED || !record.reminderEnabled) return false
        val quietHours = QuietHoursStore(context).read()
        if (QuietHoursPolicy.shouldSuppress(quietHours, scheduledAt, receivedAt)) return false

        if (dedupe) {
            if (receivedAt < scheduledAt - EARLY_TOLERANCE_MS) return false
            if (receivedAt - scheduledAt > CATCH_UP_WINDOW_MS) return false
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val key = "${record.id}|$lead|$scheduledAt"
            val existing = prefs.getStringSet(KEY_DELIVERED, emptySet()).orEmpty()
            if (existing.contains(key)) return false
            prefs.edit()
                .putStringSet(KEY_DELIVERED, (existing + key).toList().takeLast(MAX_KEYS).toSet())
                .apply()
        }

        ReminderScheduler.ensureChannel(context)
        val title = if (catchUp) "升级已完成 · 补发" else if (lead > 0) "$lead 分钟后升级完成" else "升级完成"
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(record.name)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(record.id.hashCode(), notification)
        return true
    }
}
