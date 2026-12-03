package com.cocplus.reminder

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.cocplus.model.RecordStatus
import com.cocplus.record.TimerRecordRepository
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 按用户要求不使用系统闹钟/AlarmManager，改为常驻前台服务轮询计时。
 * 优缺点：到点通知不依赖系统闹钟权限；代价是一条常驻通知和更高耗电。
 */
class ReminderForegroundService : Service() {

    companion object {
        private const val NOTIFICATION_ID = 20261203

        @Volatile
        var isRunning: Boolean = false
            private set

        fun ensureRunning(context: Context) {
            if (isRunning || !hasPending(context)) return
            val intent = Intent(context, ReminderForegroundService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun refresh(context: Context) {
            if (!hasPending(context)) {
                runCatching { context.stopService(Intent(context, ReminderForegroundService::class.java)) }
            }
        }

        private fun hasPending(context: Context): Boolean {
            val now = System.currentTimeMillis()
            return TimerRecordRepository(context).all().any {
                it.status != RecordStatus.DELETED && it.reminderEnabled && it.endAtMillis > now
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotificationText: String? = null
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    private val ticker = object : Runnable {
        override fun run() {
            runCatching {
                checkDue()
                updateNotification()
            }
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.ensureChannel(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "linko:reminder_timer")
            .apply { setReferenceCounted(false); acquire() }
        val notification = buildNotification()
        lastNotificationText = notificationText()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isRunning = true
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(ticker)
        runCatching { wakeLock?.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun checkDue() {
        val now = System.currentTimeMillis()
        TimerRecordRepository(this).all().forEach { record ->
            if (record.status == RecordStatus.DELETED || !record.reminderEnabled) return@forEach
            record.leadTimesMinutes.forEach { lead ->
                val scheduledAt = record.endAtMillis - lead * 60_000L
                if (scheduledAt <= now && now - scheduledAt <= ReminderDelivery.CATCH_UP_WINDOW_MS) {
                    ReminderDelivery.deliver(
                        context = this,
                        record = record,
                        lead = lead,
                        scheduledAt = scheduledAt,
                        receivedAt = now,
                        dedupe = true,
                    )
                }
            }
        }
    }

    private fun updateNotification() {
        val text = notificationText()
        if (text == lastNotificationText) return
        lastNotificationText = text
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(): android.app.Notification = buildNotification(notificationText())

    private fun buildNotification(text: String): android.app.Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
            ?: Intent()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val contentIntent = PendingIntent.getActivity(this, 0, launchIntent, flags)

        return NotificationCompat.Builder(this, ReminderScheduler.SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("临刻 · 后台计时")
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun notificationText(): String {
        val now = System.currentTimeMillis()
        val next = TimerRecordRepository(this).all()
            .filter { it.status != RecordStatus.DELETED && it.reminderEnabled && it.endAtMillis > now }
            .minByOrNull { it.endAtMillis }
        return if (next == null) {
            "暂无进行中的升级"
        } else {
            "下一个升级完成：${timeFormat.format(java.util.Date(next.endAtMillis))}"
        }
    }
}
