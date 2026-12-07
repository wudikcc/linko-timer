package com.cocplus.jsonimport

import org.json.JSONArray
import org.json.JSONObject

class VillageJsonImporter {

    fun parse(raw: String): VillageImportResult {
        val root = JSONObject(raw)
        val tag = root.optString("tag").ifBlank { DEFAULT_TAG }
        val exportedSeconds = root.optLong("timestamp", 0L)
        val exportedAtMillis = if (exportedSeconds in MIN_REASONABLE_SECONDS..MAX_REASONABLE_SECONDS) {
            exportedSeconds * 1000L
        } else {
            System.currentTimeMillis()
        }

        val helper = readBuilderApprentice(root)
        val items = mutableListOf<VillageTimer>()
        var skipped = 0
        root.keys().forEach { section ->
            val value = root.opt(section) ?: return@forEach
            if (value !is JSONArray) return@forEach
            for (i in 0 until value.length()) {
                val entry = value.optJSONObject(i) ?: continue
                if (!entry.has("timer")) continue
                val seconds = entry.optLong("timer", -1L)
                if (seconds <= 0L) {
                    skipped++
                    continue
                }
                val dataId = entry.optInt("data", 0)
                if (dataId == 0) {
                    skipped++
                    continue
                }
                val helperAssigned = entry.optBoolean("helper_recurrent", false)
                val baseEnd = exportedAtMillis + seconds * 1000L
                val effectiveEnd = if (helperAssigned && helper != null) {
                    applyApprentice(baseEnd, seconds, helper.cooldownSeconds, helper.level)
                } else baseEnd
                items += VillageTimer(
                    key = "$section:$i:$dataId",
                    dataId = dataId,
                    level = entry.optInt("lvl", 0).takeIf { it > 0 },
                    section = section,
                    durationSeconds = seconds,
                    endAtMillis = effectiveEnd,
                    rawJson = entry.toString(),
                    helperAssigned = helperAssigned,
                )
            }
            collectCraftedDefenseTimers(value, section, exportedAtMillis, helper, items)
        }

        return VillageImportResult(
            tag = tag,
            exportedAtMillis = exportedAtMillis,
            items = items.sortedBy { it.endAtMillis },
            skippedCount = skipped,
        )
    }

    private fun collectCraftedDefenseTimers(
        array: JSONArray,
        section: String,
        exportedAtMillis: Long,
        helper: ApprenticeInfo?,
        items: MutableList<VillageTimer>,
    ) {
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val types = entry.optJSONArray("types") ?: continue
            for (t in 0 until types.length()) {
                val type = types.optJSONObject(t) ?: continue
                val typeName = "精制台·精工防御${t + 1}"
                addNestedTimer(type, section, "$section:$i:type:$t", exportedAtMillis, helper, typeName, items)
                val modules = type.optJSONArray("modules") ?: continue
                for (m in 0 until modules.length()) {
                    val module = modules.optJSONObject(m) ?: continue
                    addNestedTimer(
                        module,
                        section,
                        "$section:$i:type:$t:module:$m",
                        exportedAtMillis,
                        helper,
                        "$typeName·模组${m + 1}",
                        items,
                    )
                }
            }
        }
    }

    private fun addNestedTimer(
        entry: JSONObject,
        section: String,
        key: String,
        exportedAtMillis: Long,
        helper: ApprenticeInfo?,
        nameOverride: String,
        items: MutableList<VillageTimer>,
    ) {
        val seconds = entry.optLong("timer", -1L)
        if (seconds <= 0L) return
        val dataId = entry.optInt("data", 0)
        if (dataId == 0) return
        val helperAssigned = entry.optBoolean("helper_recurrent", false)
        val baseEnd = exportedAtMillis + seconds * 1000L
        val effectiveEnd = if (helperAssigned && helper != null) {
            applyApprentice(baseEnd, seconds, helper.cooldownSeconds, helper.level)
        } else baseEnd
        items += VillageTimer(
            key = "$key:$dataId",
            dataId = dataId,
            level = entry.optInt("lvl", 0).takeIf { it > 0 },
            section = section,
            durationSeconds = seconds,
            endAtMillis = effectiveEnd,
            rawJson = entry.toString(),
            helperAssigned = helperAssigned,
            nameOverride = nameOverride,
        )
    }

    fun parseSnapshot(raw: String): VillageSnapshot {
        val root = JSONObject(raw)
        val tag = root.optString("tag").ifBlank { DEFAULT_TAG }
        val exportedSeconds = root.optLong("timestamp", 0L)
        val exportedAtMillis = if (exportedSeconds in MIN_REASONABLE_SECONDS..MAX_REASONABLE_SECONDS) {
            exportedSeconds * 1000L
        } else {
            System.currentTimeMillis()
        }

        val homeGroups = buildGroupsForWorld(root, HOME_GROUPS, "buildings", DEFENSE_IDS)
        val nightGroups = buildGroupsForWorld(root, NIGHT_GROUPS, "buildings2", NIGHT_DEFENSE_IDS)
        return VillageSnapshot(
            tag = tag,
            exportedAtMillis = exportedAtMillis,
            home = VillageWorld(homeGroups),
            night = VillageWorld(nightGroups),
        )
    }

    private fun buildGroupsForWorld(
        root: JSONObject,
        groups: List<Pair<String, String>>,
        buildingKey: String,
        defenseIds: Set<Int>,
    ): List<VillageGroup> {
        val result = mutableListOf<VillageGroup>()
        groups.forEach { (key, title) ->
            if (key == buildingKey) {
                buildGroup(root, key, "普通建筑", exclude = defenseIds)?.let { result += it }
                buildGroup(root, key, "防御建筑", includeOnly = defenseIds)?.let { result += it }
            } else {
                buildGroup(root, key, title)?.let { result += it }
            }
        }
        return result
    }

    private fun buildGroup(
        root: JSONObject,
        key: String,
        title: String,
        includeOnly: Set<Int>? = null,
        exclude: Set<Int>? = null,
    ): VillageGroup? {
        val array = root.optJSONArray(key) ?: return null
        if (array.length() == 0) return null
        val items = mutableListOf<VillageEntity>()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val dataId = entry.optInt("data", 0)
            if (dataId == 0) continue
            if (includeOnly != null && dataId !in includeOnly) continue
            if (exclude != null && dataId in exclude) continue
            items += VillageEntity(
                dataId = dataId,
                level = entry.optInt("lvl", 0),
                count = entry.optInt("cnt", 1).coerceAtLeast(1),
                cooldownSeconds = entry.optLong("helper_cooldown", 0),
            )
        }
        if (items.isEmpty()) return null
        val sorted = items.sortedWith(
            compareBy<VillageEntity> { PRIORITY_IDS.indexOf(it.dataId).let { if (it < 0) Int.MAX_VALUE else it } }
                .thenByDescending { it.level }
        )
        return VillageGroup(key, title, sorted)
    }

    private fun readBuilderApprentice(root: JSONObject): ApprenticeInfo? {
        val helpers = root.optJSONArray("helpers") ?: return null
        for (i in 0 until helpers.length()) {
            val entry = helpers.optJSONObject(i) ?: continue
            if (entry.optInt("data", 0) == BUILDER_APPRENTICE_ID) {
                return ApprenticeInfo(
                    level = entry.optInt("lvl", 1).coerceAtLeast(1),
                    cooldownSeconds = entry.optLong("helper_cooldown", 0),
                )
            }
        }
        return null
    }

    /**
     * 学徒每次工作省 level 小时，每 23 小时一次。
     * 从当前冷却结束时刻起，反复扣减，直到升级完成。
     */
    private fun applyApprentice(baseEnd: Long, remainingSeconds: Long, cooldownSeconds: Long, level: Int): Long {
        val savePerCycle = level * 3600L
        if (savePerCycle <= 0) return baseEnd
        var end = baseEnd
        var nextWork = baseEnd - remainingSeconds * 1000L + cooldownSeconds * 1000L
        var guard = 0
        while (nextWork < end && guard++ < 100) {
            end -= savePerCycle * 1000L
            nextWork += HELPER_CYCLE_SECONDS * 1000L
        }
        return end
    }

    /**
     * 建筑工人负责的升级：建筑、陷阱、英雄、守卫，都算「建筑和英雄」；
     * 其余（部队、法术、攻城机器、战宠、装备等）不占建筑工人，算「军队升级」。
     * 优先按 dataId 段判定，dataId 不认识时再退回分区名。
     */
    fun suggestGroup(section: String, dataId: Int = 0): String = when {
        isBuilderUpgradeDataId(dataId) -> GROUP_BUILDING
        isArmyUpgradeDataId(dataId) -> GROUP_ARMY
        isBuilderSection(section) -> GROUP_BUILDING
        else -> GROUP_ARMY
    }

    private fun isBuilderSection(section: String): Boolean =
        section.contains("building", ignoreCase = true) ||
            section.contains("trap", ignoreCase = true) ||
            section.contains("hero", ignoreCase = true) ||
            section.contains("guardian", ignoreCase = true)

    private data class ApprenticeInfo(val level: Int, val cooldownSeconds: Long)

    private companion object {
        const val DEFAULT_TAG = "#UNKNOWN"
        const val GROUP_BUILDING = "building"
        const val GROUP_ARMY = "army"
        const val MIN_REASONABLE_SECONDS = 1_000_000_000L
        const val MAX_REASONABLE_SECONDS = 4_000_000_000L
        const val BUILDER_APPRENTICE_ID = 124000000
        const val HELPER_CYCLE_SECONDS = 82_800L
        val PRIORITY_IDS = listOf(
            1000001, 1000014, 1000005, 1000003, 1000024,
            1000034, 1000038, 1000036,
        )
        val DEFENSE_IDS = setOf(
            1000008, 1000009, 1000011, 1000012, 1000013, 1000019, 1000021,
            1000027, 1000028, 1000031, 1000032, 1000067, 1000077, 1000079,
            1000084, 1000085, 1000086, 1000089, 1000102, 1000107, 1000108,
        )
        val NIGHT_DEFENSE_IDS = setOf(
            1000041, 1000043, 1000044, 1000045, 1000048, 1000050, 1000051,
            1000052, 1000054, 1000055, 1000056, 1000057, 1000058, 1000063,
        )

        val HOME_GROUPS = listOf(
            "buildings" to "建筑",
            "traps" to "陷阱",
            "heroes" to "英雄",
            "pets" to "战宠",
            "units" to "部队",
            "siege_machines" to "攻城机器",
            "spells" to "法术",
            "equipment" to "装备",
            "helpers" to "助手",
            "guardians" to "守护者",
            "decos" to "装饰",
            "obstacles" to "障碍物",
        )
        val NIGHT_GROUPS = listOf(
            "buildings2" to "建筑",
            "traps2" to "陷阱",
            "heroes2" to "英雄",
            "units2" to "部队",
            "decos2" to "装饰",
            "obstacles2" to "障碍物",
        )
    }
}

/** 陷阱（弹簧、各类炸弹、地雷、飓风陷阱等）的 dataId 段为 12000000..12000099，属于建筑工人的升级。 */
fun isTrapDataId(dataId: Int): Boolean = dataId in 12_000_000..12_999_999

/**
 * 占用建筑工人的升级在游戏 JSON 里的 dataId 段：
 * 建筑 1xxxxxx、陷阱 12xxxxxx、英雄 28xxxxxx、守卫 107xxxxxx。
 * 战宠（73xxxxxx）、装备（106xxxxxx）、部队 / 法术（4xxxxxx / 26xxxxxx）不占建筑工人。
 */
fun isBuilderUpgradeDataId(dataId: Int): Boolean = when (dataId) {
    in 1_000_000..1_999_999 -> true
    in 12_000_000..12_999_999 -> true
    in 28_000_000..28_999_999 -> true
    in 107_000_000..107_999_999 -> true
    else -> false
}

/**
 * 不占建筑工人的升级：部队 / 攻城机器 4xxxxxx、法术 26xxxxxx、战宠 73xxxxxx、
 * 英雄装备 106xxxxxx（只花矿石，本身没有升级时间）、助手 124xxxxxx。
 */
fun isArmyUpgradeDataId(dataId: Int): Boolean = when (dataId) {
    in 4_000_000..4_999_999 -> true
    in 26_000_000..26_999_999 -> true
    in 73_000_000..73_999_999 -> true
    in 106_000_000..106_999_999 -> true
    in 124_000_000..124_999_999 -> true
    else -> false
}
