package com.cocplus.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BoostsTest {

    @Test
    fun `十小时剩余用一小时十倍药水，省下九小时`() {
        val now = 1_000_000L
        val endAt = now + 10 * 3_600_000L
        val result = Boosts.apply(endAt, now, Boosts.potions.first { it.id == "builder" })!!
        assertEquals(9 * 3_600_000L, result.savedMillis)
        assertEquals(now + 3_600_000L, result.endAtMillis)
        assertEquals(now + 3_600_000L, result.boostEndAtMillis)
    }

    @Test
    fun `剩余不足一小时时按比例压缩到十分之一`() {
        val now = 5_000_000L
        val endAt = now + 30 * 60_000L
        val result = Boosts.apply(endAt, now, Boosts.potions.first { it.id == "research" })!!
        assertEquals(now + 3 * 60_000L, result.endAtMillis)
        assertEquals(27 * 60_000L, result.savedMillis)
    }

    @Test
    fun `已经结束的计时不折算`() {
        val now = 10_000L
        assertEquals(null, Boosts.apply(now - 1, now, Boosts.potions.first()))
    }
}

class IdleAdvisorTest {

    private fun task(
        id: String,
        dataId: Int,
        endAt: Long,
        group: String = GROUP_BUILDING,
        section: String = "buildings",
        sourceKey: String = "",
    ): AppTask = AppTask(
        id = id,
        group = group,
        name = "任务$id",
        icon = "crown",
        tone = "gold",
        endAtMillis = endAt,
        dataId = dataId,
        section = section,
        sourceKey = sourceKey,
    )

    private fun account(vararg tasks: AppTask): AppAccount = AppAccount(
        id = "a",
        name = "主号",
        role = "游戏账号",
        tasks = tasks.toMutableList(),
    )

    /** 5 个工人全在升级时必须报 0 空闲——这是线上反馈的回归用例。 */
    @Test
    fun `五个工人都在忙时不报空闲`() {
        val now = 1_000_000L
        val acc = account(
            task("a", 1_000_002, now + 3_600_000L),
            task("b", 1_000_003, now + 3_600_000L),
            task("c", 28_000_000, now + 3_600_000L),
            task("d", 12_000_001, now + 3_600_000L),
            task("e", 1_000_005, now + 3_600_000L),
        )
        val state = AppState(accounts = mutableListOf(acc), builderCount = 5)
        assertEquals(0, IdleAdvisor.idleBuilders(acc, state, now))
        assertEquals(5, IdleAdvisor.busyBuilders(acc, now))
    }

    /** 两座同类型建筑各自一条计时，必须各算一个工人。 */
    @Test
    fun `同 dataId 的两条计时各占一个工人`() {
        val now = 1_000_000L
        val acc = account(
            task("a", 1_000_002, now + 3_600_000L, sourceKey = "buildings:3:1000002"),
            task("b", 1_000_002, now + 7_200_000L, sourceKey = "buildings:9:1000002"),
        )
        assertEquals(2, IdleAdvisor.busyBuilders(acc, now))
    }

    /** 夜世界（建筑大师基地）的建筑由建筑大师负责，不占主世界工人名额。 */
    @Test
    fun `夜世界的计时不占主世界工人`() {
        val now = 1_000_000L
        val acc = account(
            task("a", 1_000_002, now + 3_600_000L),
            task("b", 1_000_041, now + 3_600_000L, section = "buildings2"),
        )
        assertEquals(1, IdleAdvisor.busyBuilders(acc, now))
    }

    /** 实验室与战宠不占工人，但 team 分组是 army，本来也不会被算进去。 */
    @Test
    fun `部队与战宠升级不算工人占用`() {
        val now = 1_000_000L
        val acc = account(
            task("a", 4_000_004, now + 3_600_000L, group = GROUP_ARMY, section = "units"),
            task("b", 73_000_000, now + 3_600_000L, group = GROUP_ARMY, section = "pets"),
        )
        assertEquals(0, IdleAdvisor.busyBuilders(acc, now))
    }

    /** 已结束的计时不再占工人。 */
    @Test
    fun `已结束的计时释放工人`() {
        val now = 1_000_000L
        val acc = account(
            task("a", 1_000_002, now - 1),
            task("b", 1_000_003, now + 3_600_000L),
        )
        assertEquals(1, IdleAdvisor.busyBuilders(acc, now))
    }

    /** 合并导入按 sourceKey 对齐，不能把同 dataId 的两条计时并成一条。 */
    @Test
    fun `sourceKey 不同的同类升级不互相匹配`() {
        val a = task("a", 1_000_002, 1L, sourceKey = "buildings:3:1000002")
        val b = task("b", 1_000_002, 2L, sourceKey = "buildings:9:1000002")
        assertFalse(a.matchesImport(b))
        assertTrue(a.matchesImport(task("c", 1_000_002, 3L, sourceKey = "buildings:3:1000002")))
    }

    /** 旧数据没有 sourceKey 时退回 dataId + 分组。 */
    @Test
    fun `缺少 sourceKey 时退回 dataId 匹配`() {
        val a = task("a", 1_000_002, 1L)
        val b = task("b", 1_000_002, 2L)
        assertTrue(a.matchesImport(b))
        assertFalse(a.matchesImport(task("c", 1_000_003, 2L)))
    }
}

class GameEventsTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int): Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun `十二月中旬的联赛窗口指向下月一到十一号`() {
        val now = at(2026, 12, 15, 12)
        val cwl = GameEvents.cwl(now)
        val start = Calendar.getInstance().apply { timeInMillis = cwl.startAtMillis }
        val end = Calendar.getInstance().apply { timeInMillis = cwl.endAtMillis }
        assertEquals(2027, start.get(Calendar.YEAR))
        assertEquals(0, start.get(Calendar.MONTH))
        assertEquals(1, start.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, start.get(Calendar.HOUR_OF_DAY))
        assertEquals(11, end.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `英雄升级结束时间落在联赛窗口内会被标记`() {
        val now = at(2026, 12, 15, 12)
        val cwl = GameEvents.cwl(now)
        assertTrue(GameEvents.heroBlockedByCwl(now, cwl.startAtMillis + 86_400_000L))
        assertFalse(GameEvents.heroBlockedByCwl(now, cwl.startAtMillis - 86_400_000L))
    }

    @Test
    fun `突袭周末窗口跨三天`() {
        val now = at(2026, 12, 8, 12)
        val raid = GameEvents.raidWeekend(now)
        assertEquals(3 * 86_400_000L, raid.endAtMillis - raid.startAtMillis)
        assertTrue(raid.startAtMillis > now)
    }

    @Test
    fun `周六十点仍指向本周正在进行的突袭`() {
        // 2026-12-11 是周五，15:00 开突袭，周一 15:00 结束。周六应在窗口内。
        val now = at(2026, 12, 12, 10)
        val raid = GameEvents.raidWeekend(now)
        val start = Calendar.getInstance().apply { timeInMillis = raid.startAtMillis }
        assertEquals(11, start.get(Calendar.DAY_OF_MONTH))
        assertEquals(15, start.get(Calendar.HOUR_OF_DAY))
        assertTrue(raid.isOngoing(now))
    }

    @Test
    fun `周一十四点仍在突袭窗口内`() {
        val now = at(2026, 12, 14, 14)
        val raid = GameEvents.raidWeekend(now)
        assertTrue(raid.isOngoing(now))
    }

    @Test
    fun `周五十五点前指向当天要开的突袭`() {
        val now = at(2026, 12, 11, 10)
        val raid = GameEvents.raidWeekend(now)
        val start = Calendar.getInstance().apply { timeInMillis = raid.startAtMillis }
        assertEquals(11, start.get(Calendar.DAY_OF_MONTH))
        assertEquals(15, start.get(Calendar.HOUR_OF_DAY))
    }
}

class UpgradeRequirementTest {

    @Test
    fun `大本营等级不够时给出前置说明`() {
        val gaps = requirementGaps(
            hallName = "大本营",
            requiredHallLevel = 12,
            hallLevel = 11,
            buildings = emptyList(),
        )
        assertEquals(listOf("需要 12 级大本营（当前 11 级）"), gaps)
    }

    @Test
    fun `前置建筑不够时列出名字与等级`() {
        val gaps = requirementGaps(
            hallName = "大本营",
            requiredHallLevel = 0,
            hallLevel = 12,
            buildings = listOf(
                BuildingGap("兵营", 10, 8),
                BuildingGap("实验室", 6, 6),
            ),
        )
        assertEquals(listOf("需要 兵营 Lv.10（当前 Lv.8）"), gaps)
    }

    @Test
    fun `快照没读到大本营等级时不误报`() {
        assertTrue(requirementGaps("大本营", 12, 0, emptyList()).isEmpty())
    }

    @Test
    fun `条件全部满足时返回空`() {
        assertTrue(requirementGaps("大本营", 11, 12, listOf(BuildingGap("实验室", 5, 9))).isEmpty())
    }
}
