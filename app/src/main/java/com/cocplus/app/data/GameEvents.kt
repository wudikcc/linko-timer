package com.cocplus.app.data

import java.util.Calendar
import java.util.Locale

/**
 * 游戏内固定周期活动的本地推算。时间按设备时区估算，只做「什么时候该上线」的提醒，
 * 具体开启时间以游戏内公告为准。
 */
data class GameEvent(
    val id: String,
    val title: String,
    val startAtMillis: Long,
    val endAtMillis: Long,
    val hint: String,
    val milestone: Boolean = false,
) {
    fun isOngoing(now: Long): Boolean = !milestone && now in startAtMillis..endAtMillis
}

object GameEvents {

    /** 联赛窗口：每月 1 日 08:00 报名，11 日 08:00 结算。 */
    fun cwl(now: Long): GameEvent {
        var start = monthDay(now, day = 1, hour = 8)
        var end = monthDay(now, day = 11, hour = 8)
        if (now > end) {
            start = plusMonths(start, 1)
            end = plusMonths(end, 1)
        }
        return GameEvent(
            id = "cwl",
            title = "部落对战联赛",
            startAtMillis = start,
            endAtMillis = end,
            hint = "1 日报名、2 日开战、11 日结算奖章；英雄在期间升级会缺席",
        )
    }

    /** 部落竞赛：每月 22 日 08:00 起，6 天。 */
    fun clanGames(now: Long): GameEvent {
        var start = monthDay(now, day = 22, hour = 8)
        var end = start + 6 * 86_400_000L
        if (now > end) {
            start = plusMonths(start, 1)
            end = start + 6 * 86_400_000L
        }
        return GameEvent(
            id = "clan_games",
            title = "部落竞赛",
            startAtMillis = start,
            endAtMillis = end,
            hint = "做任务攒积分，结束前记得领取奖励",
        )
    }

    /** 突袭周末：每周五 15:00 至周一 15:00。 */
    fun raidWeekend(now: Long): GameEvent {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 15)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // 先定位本周五 15:00；若还在它之前，说明最近的起点是上周五。
        // 周六、周日、周一正处在窗口内，必须仍指向本周五，不能直接滚动到下周。
        val daysToFriday = (Calendar.FRIDAY - calendar.get(Calendar.DAY_OF_WEEK) + 7) % 7
        calendar.add(Calendar.DAY_OF_MONTH, daysToFriday)
        if (calendar.timeInMillis > now) calendar.add(Calendar.DAY_OF_MONTH, -7)
        var start = calendar.timeInMillis
        var end = start + 3 * 86_400_000L
        if (now > end) {
            calendar.add(Calendar.DAY_OF_MONTH, 7)
            start = calendar.timeInMillis
            end = start + 3 * 86_400_000L
        }
        return GameEvent(
            id = "raid",
            title = "部落都城突袭周末",
            startAtMillis = start,
            endAtMillis = end,
            hint = "周五 15:00 开始，周一 15:00 结束，别忘打突袭",
        )
    }

    /** 赛季结算：每月 1 日 08:00，属于整点节点。 */
    fun season(now: Long): GameEvent {
        var start = monthDay(now, day = 1, hour = 8)
        if (now > start) start = plusMonths(start, 1)
        return GameEvent(
            id = "season",
            title = "赛季结算 / 新赛季",
            startAtMillis = start,
            endAtMillis = start,
            hint = "赛季奖励与令牌进度在此时重置",
            milestone = true,
        )
    }

    fun upcoming(now: Long = System.currentTimeMillis(), limit: Int = 4): List<GameEvent> =
        listOf(cwl(now), clanGames(now), raidWeekend(now), season(now))
            .filter { it.endAtMillis >= now }
            .sortedBy { it.startAtMillis }
            .take(limit)

    /** 英雄升级跨进联赛窗口时，联赛期间不可用。 */
    fun heroBlockedByCwl(now: Long, heroEndAt: Long): Boolean {
        val window = cwl(now)
        return heroEndAt > window.startAtMillis && heroEndAt <= window.endAtMillis
    }

    fun formatClock(timestamp: Long): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
        return String.format(
            Locale.getDefault(),
            "%d月%d日 %02d:%02d",
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
        )
    }

    fun formatCountdown(now: Long, target: Long): String {
        val seconds = ((target - now) / 1000L).coerceAtLeast(0L)
        if (seconds == 0L) return "已开始"
        val days = seconds / 86_400
        val hours = (seconds % 86_400) / 3_600
        val minutes = (seconds % 3_600) / 60
        return when {
            days > 0 -> "${days} 天 ${hours} 小时后"
            hours > 0 -> "${hours} 小时 ${minutes} 分后"
            minutes > 0 -> "${minutes} 分钟后"
            else -> "即将开始"
        }
    }

    private fun monthDay(now: Long, day: Int, hour: Int): Long = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.DAY_OF_MONTH, day)
    }.timeInMillis

    private fun plusMonths(timestamp: Long, months: Int): Long = Calendar.getInstance().apply {
        timeInMillis = timestamp
        add(Calendar.MONTH, months)
    }.timeInMillis
}
