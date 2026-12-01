package com.cocplus.reminder

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.cocplus.model.RecordStatus
import com.cocplus.record.TimerRecordRepository

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_RECORD_ID) ?: return
        val lead = intent.getIntExtra(ReminderScheduler.EXTRA_LEAD, 0)
        val record = TimerRecordRepository(context).find(id) ?: return
        if (record.status == RecordStatus.DELETED || !record.reminderEnabled) return

        val quietHours = QuietHoursStore(context).read()
        val scheduledAt = record.endAtMillis - lead * 60_000L
        if (QuietHoursPolicy.shouldSuppress(quietHours, scheduledAt, System.currentTimeMillis())) return

        ReminderScheduler.ensureChannel(context)
        val title = if (lead > 0) "$lead 分钟后升级完成" else "升级完成"
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(record.name)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(record.id.hashCode(), notification)
    }
}
