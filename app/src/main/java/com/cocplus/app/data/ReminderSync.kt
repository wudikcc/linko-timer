package com.cocplus.app.data

import android.content.Context
import com.cocplus.model.RecordStatus
import com.cocplus.model.ReminderLeads
import com.cocplus.model.TimerCategory
import com.cocplus.model.TimerRecord
import com.cocplus.model.TimerSource
import com.cocplus.record.TimerRecordRepository
import com.cocplus.reminder.QuietHours
import com.cocplus.reminder.QuietHoursStore
import com.cocplus.reminder.ReminderScheduler

object ReminderSync {

    private val allLeads = ReminderLeads.minutes

    fun sync(context: Context, task: AppTask, state: AppState) {
        cancel(context, task.id)
        if (!task.enabled || !state.notifications) return
        val record = toRecord(task, state)
        TimerRecordRepository(context).save(record)
        ReminderScheduler.schedule(context, record)
    }

    fun cancel(context: Context, taskId: String) {
        allLeads.forEach { lead ->
            ReminderScheduler.cancel(
                context,
                TimerRecord(
                    id = taskId,
                    name = "",
                    category = TimerCategory.OTHER,
                    rawText = "",
                    durationSeconds = 0,
                    endAtMillis = 0,
                    source = TimerSource.MANUAL,
                    status = RecordStatus.ACTIVE,
                    reminderEnabled = true,
                    leadTimesMinutes = listOf(lead),
                )
            )
        }
        TimerRecordRepository(context).delete(taskId)
    }

    fun syncQuietHours(context: Context, state: AppState) {
        QuietHoursStore(context).write(
            QuietHours(
                enabled = state.quietHoursEnabled,
                startMinutes = state.quietHoursStartMinutes,
                endMinutes = state.quietHoursEndMinutes,
            ),
        )
    }

    fun rescheduleAll(context: Context, state: AppState) {
        syncQuietHours(context, state)
        state.accounts.forEach { account ->
            account.tasks.forEach { task -> sync(context, task, state) }
        }
        // 关机、改时间、升级安装期间错过的提醒补一条，去重表保证不会重复打扰
        ReminderScheduler.catchUpMissed(context)
    }

    private fun toRecord(task: AppTask, state: AppState): TimerRecord = TimerRecord(
        id = task.id,
        name = task.name,
        category = when (task.group) {
            GROUP_BUILDING -> TimerCategory.BUILDING
            else -> TimerCategory.ARMY
        },
        rawText = task.rawText,
        durationSeconds = task.durationSeconds,
        endAtMillis = task.endAtMillis,
        source = TimerSource.MANUAL,
        status = RecordStatus.ACTIVE,
        reminderEnabled = true,
        leadTimesMinutes = listOf(state.reminderLead),
    )
}
