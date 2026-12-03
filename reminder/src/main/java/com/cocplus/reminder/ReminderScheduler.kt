package com.cocplus.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerRecord
import com.cocplus.record.TimerRecordRepository

/**
 * 提醒入口：为每个「记录 × 提前量」在系统里排一个一次性精确闹钟。
 *
 * 不用前台服务的原因：
 * 1. 闹钟到点时由系统（AlarmManagerService）直接拉起进程投递广播，
 *    进程被冻结、被回收都不影响投递 —— 前台服务在国产 ROM 上做不到这一点；
 * 2. 投递广播期间系统自动持有 CPU 唤醒锁，所以既不需要常驻锁，也不用申请 WAKE_LOCK；
 * 3. 只在到点那一刻唤醒几十毫秒，其余时间零占用，也就不用留常驻通知。
 *
 * 精度：一次只排一个时间点，不存在轮询节流问题。仅在「同一条应用、多个闹钟间隔
 * 不足 9 分钟且设备处于深度休眠」时，系统才可能把后面的压到下一个唤醒点。
 */
object ReminderScheduler {

    const val CHANNEL_ID = "coc_upgrade_complete"

    /** 早期版本用过的「后台计时」常驻通知渠道，升级时清掉，避免设置里残留。 */
    private const val LEGACY_SERVICE_CHANNEL_ID = "coc_timer_service"

    const val EXTRA_RECORD_ID = "recordId"
    const val EXTRA_LEAD = "lead"

    /**
     * 排程时算好的到点时间戳，随 Intent 一起带给接收器。
     *
     * 不能到点后再用「记录的 endAtMillis - lead」重算：记录可能已经被改过或镜像滞后，
     * 重算出来的时间会和闹钟实际触发时刻对不上，导致去重逻辑把这次投递判成「还没到点」。
     */
    const val EXTRA_TRIGGER_AT = "triggerAt"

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
        if (manager.getNotificationChannel(LEGACY_SERVICE_CHANNEL_ID) != null) {
            manager.deleteNotificationChannel(LEGACY_SERVICE_CHANNEL_ID)
        }
    }

    /**
     * 是否允许排精确闹钟。
     *
     * 清单里声明的是 USE_EXACT_ALARM（安装即授予、用户无法撤销），
     * 正常情况恒为 true；这里仍然检查一次，兼容用户手动撤销特殊权限，
     * 以及将来若要上架 Google Play 换成 SCHEDULE_EXACT_ALARM 的情形。
     */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return runCatching {
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        }.getOrDefault(false)
    }

    /** 跳到系统的「闹钟和提醒」授权页。仅在未授权时需要。 */
    fun requestExactAlarmPermission(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun schedule(context: Context, record: TimerRecord) {
        if (!record.reminderEnabled || record.status == RecordStatus.DELETED) return
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exact = canScheduleExact(context)
        ReminderTiming.upcomingTriggers(record, System.currentTimeMillis()).forEach { trigger ->
            val pendingIntent = pendingIntent(context, record.id, trigger.lead, trigger.at)
            runCatching {
                when {
                    exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.at, pendingIntent)

                    exact ->
                        alarmManager.setExact(AlarmManager.RTC_WAKEUP, trigger.at, pendingIntent)

                    // 未授权时的降级路径：不精确闹钟，可能延后，但不会漏掉
                    else ->
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.at, pendingIntent)
                }
            }
        }
    }

    fun cancel(context: Context, record: TimerRecord) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        record.leadTimesMinutes.forEach { lead ->
            runCatching { alarmManager.cancel(pendingIntent(context, record.id, lead, 0L)) }
        }
    }

    /**
     * 补发：开机、改系统时间、升级安装后重新排程时，把过去 [ReminderDelivery.CATCH_UP_WINDOW_MS]
     * 内本该响但没响的提醒补一条通知（同一条提醒不会重复补，[ReminderDelivery] 里有去重表）。
     */
    fun catchUpMissed(context: Context) {
        val now = System.currentTimeMillis()
        runCatching { TimerRecordRepository(context).all() }.getOrDefault(emptyList())
            .forEach { record ->
                ReminderTiming.recentTriggers(record, now, ReminderDelivery.CATCH_UP_WINDOW_MS)
                    .forEach { trigger ->
                        ReminderDelivery.deliver(
                            context = context,
                            record = record,
                            lead = trigger.lead,
                            scheduledAt = trigger.at,
                            receivedAt = now,
                            dedupe = true,
                            catchUp = true,
                        )
                    }
            }
    }

    private fun pendingIntent(context: Context, recordId: String, lead: Int, triggerAt: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_RECORD_ID, recordId)
            .putExtra(EXTRA_LEAD, lead)
            .putExtra(EXTRA_TRIGGER_AT, triggerAt)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, requestCode(recordId, lead), intent, flags)
    }

    /** 请求码必须稳定：同一条记录的同档提前量要落在同一个 PendingIntent 上，才能被 cancel 覆盖。 */
    private fun requestCode(recordId: String, lead: Int): Int =
        (recordId.hashCode() and 0x00FFFFFF) xor (lead shl 24)
}
