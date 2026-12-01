package com.cocplus.reminder

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

data class QuietHours(
    val enabled: Boolean = false,
    val startMinutes: Int = 22 * 60,
    val endMinutes: Int = 7 * 60,
)

object QuietHoursPolicy {

    fun shouldSuppress(
        quietHours: QuietHours,
        scheduledAtMillis: Long,
        receivedAtMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Boolean = isQuiet(quietHours, scheduledAtMillis, timeZone) ||
        isQuiet(quietHours, receivedAtMillis, timeZone)

    fun isQuiet(
        quietHours: QuietHours,
        timeInMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Boolean {
        if (!quietHours.enabled) return false
        val start = quietHours.startMinutes.coerceIn(0, 1439)
        val end = quietHours.endMinutes.coerceIn(0, 1439)
        if (start == end) return false

        val calendar = Calendar.getInstance(timeZone).apply {
            this.timeInMillis = timeInMillis
        }
        val minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        return if (start < end) {
            minute >= start && minute < end
        } else {
            minute >= start || minute < end
        }
    }
}

class QuietHoursStore(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(): QuietHours = QuietHours(
        enabled = preferences.getBoolean(KEY_ENABLED, false),
        startMinutes = preferences.getInt(KEY_START_MINUTES, 22 * 60),
        endMinutes = preferences.getInt(KEY_END_MINUTES, 7 * 60),
    )

    fun write(quietHours: QuietHours) {
        preferences.edit()
            .putBoolean(KEY_ENABLED, quietHours.enabled)
            .putInt(KEY_START_MINUTES, quietHours.startMinutes)
            .putInt(KEY_END_MINUTES, quietHours.endMinutes)
            .commit()
    }

    private companion object {
        const val PREFS_NAME = "coc_plus_reminder"
        const val KEY_ENABLED = "quiet_hours_enabled"
        const val KEY_START_MINUTES = "quiet_hours_start_minutes"
        const val KEY_END_MINUTES = "quiet_hours_end_minutes"
    }
}
