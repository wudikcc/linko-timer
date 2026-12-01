package com.cocplus.model

/**
 * 提前提醒档位（分钟）。
 *
 * UI 选项与闹钟取消逻辑必须共用这份定义；否则新增档位后，
 * 旧闹钟可能因为取消集合没同步而残留。
 */
object ReminderLeads {
    val minutes: List<Int> = listOf(0, 5, 15)
}
