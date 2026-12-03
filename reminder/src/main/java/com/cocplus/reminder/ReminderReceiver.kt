package com.cocplus.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cocplus.model.RecordStatus
import com.cocplus.record.TimerRecordRepository

/**
 * 闹钟到点的落地点。
 *
 * 由 AlarmManager 通过显式 PendingIntent 拉起：进程没在跑会被系统创建，
 * 被冻结会被临时解冻，`onReceive` 期间系统自动持有 CPU 唤醒锁。
 * 所以这里只需「读记录 + 发通知」，几毫秒内返回，不要启服务、不要做网络操作。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_RECORD_ID) ?: return
        val lead = intent.getIntExtra(ReminderScheduler.EXTRA_LEAD, 0)
        val record = TimerRecordRepository(context).find(id) ?: return
        if (record.status == RecordStatus.DELETED || !record.reminderEnabled) return

        // 优先用排程时写进 Intent 的时间戳：记录可能已被改动，重算会和真实触发点对不上
        val triggerAt = intent.getLongExtra(ReminderScheduler.EXTRA_TRIGGER_AT, 0L)
            .takeIf { it > 0L }
            ?: (record.endAtMillis - lead * 60_000L)

        ReminderDelivery.deliver(
            context = context,
            record = record,
            lead = lead,
            scheduledAt = triggerAt,
            receivedAt = System.currentTimeMillis(),
            dedupe = true,
        )
    }
}
