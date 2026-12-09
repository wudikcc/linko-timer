package com.cocplus.app.data

/** 升级占用的并行轨道。建造成本按轨道分别排队。 */
enum class UpgradeLane(val key: String, val label: String) {
    WORKER("worker", "建筑工人"),
    LAB("lab", "实验室"),
    PET("pet", "战宠小屋"),
    ;

    companion object {
        fun of(key: String): UpgradeLane = entries.firstOrNull { it.key == key } ?: WORKER
    }
}

fun laneOfDataId(dataId: Int): UpgradeLane = when (dataId) {
    in 4_000_000..4_999_999, in 26_000_000..26_999_999 -> UpgradeLane.LAB
    in 73_000_000..73_999_999 -> UpgradeLane.PET
    else -> UpgradeLane.WORKER
}

fun AppTask.lane(): UpgradeLane = laneOfDataId(dataId)

/**
 * 加速物品。倍率与时长按游戏内描述取值（建筑/研究/战宠药水都是 1 小时 10 倍）。
 * lane 为 null 表示对三条轨道都适用。
 */
data class SpeedPotion(
    val id: String,
    val label: String,
    val multiplier: Int,
    val minutes: Int,
    val lane: UpgradeLane? = null,
)

object Boosts {

    val potions = listOf(
        SpeedPotion("builder", "建筑药水", 10, 60, UpgradeLane.WORKER),
        SpeedPotion("research", "研究药水", 10, 60, UpgradeLane.LAB),
        SpeedPotion("pet", "战宠药水", 10, 60, UpgradeLane.PET),
    )

    fun potionsFor(lane: UpgradeLane): List<SpeedPotion> = potions.filter { it.lane == lane }

    data class Applied(val endAtMillis: Long, val boostEndAtMillis: Long, val savedMillis: Long, val label: String)

    /**
     * 把「从现在开始的 N 分钟 × 倍率」折算到结束时间上。
     * 加速窗口内游戏时间走得快，等价于把剩余时长按倍率压缩：
     * 剩余 R、窗口 D、倍率 M → 省下 (M-1) × min(D, R/M)。
     */
    fun apply(
        endAtMillis: Long,
        nowMillis: Long,
        potion: SpeedPotion,
        minutes: Int = potion.minutes,
    ): Applied? {
        val remaining = endAtMillis - nowMillis
        if (remaining <= 0L) return null
        val windowMillis = minutes.coerceAtLeast(1) * 60_000L
        val multiplier = potion.multiplier.coerceAtLeast(1)
        val acceleratedMillis = minOf(windowMillis, remaining / multiplier)
        val saved = (multiplier - 1).toLong() * acceleratedMillis
        return Applied(
            endAtMillis = endAtMillis - saved,
            boostEndAtMillis = nowMillis + windowMillis,
            savedMillis = saved,
            label = potion.label,
        )
    }
}
