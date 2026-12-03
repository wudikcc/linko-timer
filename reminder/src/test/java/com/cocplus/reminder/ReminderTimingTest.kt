package com.cocplus.reminder

import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerCategory
import com.cocplus.model.TimerRecord
import com.cocplus.model.TimerSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderTimingTest {

    private val now = 1_700_000_000_000L
    private val minute = 60_000L

    @Test
    fun upcomingTriggersAppliesLeadOffsets() {
        val record = record(endAtMillis = now + 60 * minute, leads = listOf(0, 5, 15))

        assertEquals(
            listOf(now + 45 * minute, now + 55 * minute, now + 60 * minute),
            ReminderTiming.upcomingTriggers(record, now).map { it.at },
        )
        assertEquals(
            listOf(15, 5, 0),
            ReminderTiming.upcomingTriggers(record, now).map { it.lead },
        )
    }

    @Test
    fun upcomingTriggersDropsPassedOnes() {
        // 10 分钟后结束：提前 15 分钟那条已经过去，只剩提前 5 分钟和到点
        val record = record(endAtMillis = now + 10 * minute, leads = listOf(15, 5, 0))

        assertEquals(
            listOf(now + 5 * minute, now + 10 * minute),
            ReminderTiming.upcomingTriggers(record, now).map { it.at },
        )
    }

    @Test
    fun upcomingTriggersIsEmptyWhenAllPassed() {
        val record = record(endAtMillis = now - minute, leads = listOf(0, 5, 15))

        assertTrue(ReminderTiming.upcomingTriggers(record, now).isEmpty())
    }

    @Test
    fun upcomingTriggersIgnoresDeletedAndDisabled() {
        // 删掉的记录、关掉提醒的记录，一条闹钟都不该排
        assertTrue(
            ReminderTiming.upcomingTriggers(
                record(endAtMillis = now + 5 * minute, status = RecordStatus.DELETED), now,
            ).isEmpty(),
        )
        assertTrue(
            ReminderTiming.upcomingTriggers(
                record(endAtMillis = now + 5 * minute, reminderEnabled = false), now,
            ).isEmpty(),
        )
    }

    @Test
    fun recentTriggersOnlyCoversCatchUpWindow() {
        val record = record(endAtMillis = now + 20 * minute, leads = listOf(0, 5, 15))
        // 三个提醒时间点分别是 now+20、now+15、now+5，全部还在未来
        assertTrue(ReminderTiming.recentTriggers(record, now, 30 * minute).isEmpty())

        // 10 分钟后再看：now-10 视角下，now+5 那条已经过去 15 分钟，仍在 30 分钟补发窗口内
        val later = now + 10 * minute
        assertEquals(
            listOf(now + 5 * minute),
            ReminderTiming.recentTriggers(record, later, 30 * minute).map { it.at },
        )

        // 一小时后看：三个时间点分别过去 55/45/40 分钟，全部超出 30 分钟补发窗口
        assertTrue(ReminderTiming.recentTriggers(record, now + 60 * minute, 30 * minute).isEmpty())
    }

    @Test
    fun recentTriggersExcludesFutureOnes() {
        val record = record(endAtMillis = now + 30 * minute, leads = listOf(0))

        assertTrue(ReminderTiming.recentTriggers(record, now, 30 * minute).isEmpty())
    }

    private fun record(
        id: String = "id",
        endAtMillis: Long,
        leads: List<Int> = listOf(0),
        status: RecordStatus = RecordStatus.ACTIVE,
        reminderEnabled: Boolean = true,
    ) = TimerRecord(
        id = id,
        name = "测试",
        category = TimerCategory.OTHER,
        rawText = "",
        durationSeconds = 0,
        endAtMillis = endAtMillis,
        source = TimerSource.MANUAL,
        status = status,
        reminderEnabled = reminderEnabled,
        leadTimesMinutes = leads,
    )
}
