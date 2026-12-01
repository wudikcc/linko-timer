package com.cocplus.jsonimport

data class VillageImportResult(
    val tag: String,
    val exportedAtMillis: Long,
    val items: List<VillageTimer>,
    val skippedCount: Int,
)

data class VillageTimer(
    val key: String,
    val dataId: Int,
    val level: Int?,
    val section: String,
    val durationSeconds: Long,
    val endAtMillis: Long,
    val rawJson: String,
    val helperAssigned: Boolean = false,
    val nameOverride: String? = null,
) {
    val displayName: String
        get() {
            val name = nameOverride ?: CocNames.of(dataId) ?: dataId.toString()
            val base = "$name${if (level != null) " · Lv.$level" else ""}"
            return if (helperAssigned) "$base · 学徒持续指派" else base
        }
}
