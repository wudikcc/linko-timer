package com.cocplus.reminder

import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerRecord

/**
 * 提醒时间的算术，与 AlarmManager / 通知解耦，便于单测。
 *
 * 一条记录会按 [TimerRecord.leadTimesMinutes] 展开成多个提醒时间点，
 * 每个点单独排一个一次性闹钟，到点即失效，不做轮询也不做重复闹钟。
 */
object ReminderTiming {

    /** 一个待提醒的时间点：提前多少分钟、绝对时间戳。 */
    data class Trigger(val lead: Int, val at: Long)

    /** 还没到点的提醒，按时间升序。 */
    fun upcomingTriggers(record: TimerRecord, now: Long): List<Trigger> {
        if (record.status == RecordStatus.DELETED || !record.reminderEnabled) return emptyList()
        return record.leadTimesMinutes
            .map { Trigger(it, record.endAtMillis - it * 60_000L) }
            .filter { it.at > now }
            .sortedBy { it.at }
    }

    /** 过去 [windowMs] 内本该响、但可能因为关机/改时间而错过的提醒。 */
    fun recentTriggers(record: TimerRecord, now: Long, windowMs: Long): List<Trigger> {
        if (record.status == RecordStatus.DELETED || !record.reminderEnabled) return emptyList()
        return record.leadTimesMinutes
            .map { Trigger(it, record.endAtMillis - it * 60_000L) }
            .filter { it.at <= now && now - it.at <= windowMs }
            .sortedBy { it.at }
    }
}
