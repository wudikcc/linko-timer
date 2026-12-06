package com.cocplus.jsonimport

data class VillageSnapshot(
    val tag: String,
    val exportedAtMillis: Long,
    val home: VillageWorld,
    val night: VillageWorld,
)

data class VillageWorld(
    val groups: List<VillageGroup>,
)

data class VillageGroup(
    val key: String,
    val title: String,
    val items: List<VillageEntity>,
)

data class VillageEntity(
    val dataId: Int,
    val level: Int,
    val count: Int,
    val cooldownSeconds: Long = 0,
) {
    /**
     * 夜世界部分基础障碍物只在导出 JSON 里出现 dataId，官方静态数据没有对应名称，
     * 这里按 ID 段给出通用名称，避免界面显示成裸数字。
     */
    val name: String get() = CocNames.of(dataId) ?: when (dataId) {
        in 8_000_000..8_009_999 -> "障碍物"
        in 18_000_000..18_009_999 -> "装饰"
        else -> dataId.toString()
    }
}
