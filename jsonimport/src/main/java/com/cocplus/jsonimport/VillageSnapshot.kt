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
    val name: String get() = CocNames.of(dataId) ?: dataId.toString()
}
