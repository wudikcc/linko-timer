package com.cocplus.app.data

import android.content.Context
import com.cocplus.jsonimport.CocNames
import com.cocplus.jsonimport.VillageEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * 离线升级目录的解析与条件判断。
 *
 * 数据来源只记录在代码资源中，不向 APP 用户展示：
 * - `app/src/main/assets/upgrade_catalog.json` 的 `sources` 字段保存完整来源、URL、
 *   资源版本指纹、许可说明与生成日期。
 * - 主数据：https://github.com/Xayz-X/ClashOfClans/tree/main/assets
 *   使用 `buildings.json`、`characters.json`、`heroes.json`、`equipment.json`、
 *   `spells.json`、`pets.json`、`texts_EN.json`。
 * - dataId → 英文显示名映射：
 *   https://gist.github.com/rahulkhatri137/a8449943df45100c5f1e1359cd9ec67a
 * - 中文物品名：`jsonimport/src/main/java/com/cocplus/jsonimport/CocNames.kt`
 * - 补充数据（陷阱与后续新增装备）：
 *   https://github.com/Enjoyop2/Clash-of-Clans-data-assets/tree/main/v18.200.9/logic
 *   使用 `traps.csv`（GlobalID 即导出 JSON 的 dataId，VillageType=1 归夜世界）
 *   与 `character_items.csv`（按分组顺序对应 106000000+index，费用为矿石、
 *   RequiredBlacksmithLevel 对应 1000070 铁匠铺），版本 `v8.67.8-v18.200.9`。
 *   该仓库 README 标注为非官方、非商业的粉丝与教育用途，游戏资产归原权利方，
 *   未声明明确的开源许可证；已跳过 Deprecated / Disabled 占位条目。
 *
 * 快照中仍无升级数据的条目及原因（对应 `village_export.json`）：
 * - `1000093` 助手小屋、`1000097` 精制台、`1000042` 夜世界兵营：
 *   逻辑 CSV 仅有 1 级记录或缺少升级行，本身无升级数据。
 * - `1000106`、`4000195`、`4000196`：v18.200.9 逻辑 CSV 未收录。
 * - `106000016`：`character_items.csv` 对应分组为 Deprecated 占位，
 *   与中文名「电牙」无法可靠对应，故不写入；
 *   `106000060`~`106000063`：超出该版本 60 个装备分组，暂无可验证结构化来源。
 *
 * 目录版本、生成日期、来源清单和每条数据的 `sourceKey` 均只写在上述 JSON 资源中，
 * 界面不会读取或展示这些数据来源信息。
 */
data class UpgradeDetail(
    val name: String,
    val currentLevel: Int,
    val nextLevel: Int,
    val costText: String,
    val durationText: String,
    val requiredHallText: String,
    val requiredBuildingsText: String,
    val canUpgrade: Boolean,
    val reasons: List<String>,
    val dataMissing: Boolean,
    val notes: List<String>,
)

private data class UpgradeCost(val resource: String, val amount: Long)

private data class RequiredBuilding(val dataId: Int, val level: Int)

private data class UpgradeRule(
    val dataId: Int,
    val fromLevel: Int,
    val costs: List<UpgradeCost>,
    val durationSeconds: Long,
    val requiredHallId: Int,
    val requiredHallLevel: Int,
    val requiredBuildings: List<RequiredBuilding>,
    val maxLevel: Int,
)

private data class ParsedCatalog(
    val notes: List<String>,
    val rules: List<UpgradeRule>,
)

class UpgradeCatalog(context: Context) {

    private val appContext = context.applicationContext

    private val catalog: ParsedCatalog by lazy {
        runCatching {
            val raw = appContext.assets.open("upgrade_catalog.json").bufferedReader().use { it.readText() }
            parse(JSONObject(raw))
        }.getOrDefault(
            ParsedCatalog(
                notes = listOf("离线升级目录读取失败，所有条目将显示为数据待补充。"),
                rules = emptyList(),
            ),
        )
    }

    fun preload() {
        catalog
    }

    fun detailFor(
        item: VillageEntity,
        allItems: List<VillageEntity>,
        hallLevel: Int,
        night: Boolean,
        goldCapacity: Long,
        elixirCapacity: Long,
        darkCapacity: Long,
    ): UpgradeDetail {
        val hallId = if (night) 1000034 else 1000001
        val hallName = if (night) "建筑大师大本营" else "大本营"
        val name = CocNames.of(item.dataId) ?: item.dataId.toString()
        val nextLevel = item.level + 1
        val notes = catalog.notes + listOf(
            "导出 JSON 不含当前资源、矿石、建筑工人与正在升级状态，未校验这些条件。",
            "未计入黄金令牌、药水与活动加成。",
        )
        val rule = catalog.rules.firstOrNull {
            it.dataId == item.dataId && it.fromLevel == item.level && it.requiredHallId == hallId
        }
        if (rule == null) {
            val knownMax = catalog.rules
                .filter { it.dataId == item.dataId && it.requiredHallId == hallId }
                .maxOfOrNull { it.maxLevel } ?: 0
            val reason = if (knownMax > 0 && item.level >= knownMax) {
                "已达到当前离线数据收录的最高等级 Lv.${knownMax}，后续升级数据待补充。"
            } else {
                "暂未收录「${name} Lv.${item.level} → Lv.${nextLevel}」的升级数据。"
            }
            return UpgradeDetail(
                name = name,
                currentLevel = item.level,
                nextLevel = nextLevel,
                costText = "—",
                durationText = "—",
                requiredHallText = "—",
                requiredBuildingsText = "—",
                canUpgrade = false,
                reasons = listOf(reason),
                dataMissing = true,
                notes = notes,
            )
        }

        val reasons = mutableListOf<String>()
        if (hallLevel <= 0) {
            reasons += "未从快照读取到${hallName}等级。"
        } else if (rule.requiredHallLevel > 0 && hallLevel < rule.requiredHallLevel) {
            reasons += "需要 ${rule.requiredHallLevel} 级${hallName}，当前只有 $hallLevel 级。"
        }
        for (required in rule.requiredBuildings) {
            val buildingName = CocNames.of(required.dataId) ?: required.dataId.toString()
            val building = allItems.firstOrNull { it.dataId == required.dataId }
            if (building == null || building.level < required.level) {
                reasons += "需要 $buildingName Lv.${required.level}，当前为 Lv.${building?.level ?: 0}。"
            }
        }
        for (cost in rule.costs) {
            val capacity = capacityFor(cost.resource, goldCapacity, elixirCapacity, darkCapacity)
            if (capacity != Long.MAX_VALUE && cost.amount > capacity) {
                reasons += "升级需要 ${formatAmount(cost.amount)}${resourceLabel(cost.resource)}，但当前最大储量只有 " +
                    "${formatAmount(capacity)}，仓库容量不足。"
            }
        }

        return UpgradeDetail(
            name = name,
            currentLevel = item.level,
            nextLevel = nextLevel,
            costText = rule.costs.joinToString(" + ") { "${resourceLabel(it.resource)} ${formatAmount(it.amount)}" },
            durationText = formatDuration(rule.durationSeconds),
            requiredHallText = if (rule.requiredHallLevel > 0) {
                "$hallName ${rule.requiredHallLevel} 级"
            } else {
                "未标注"
            },
            requiredBuildingsText = rule.requiredBuildings.joinToString("、") { req ->
                "${CocNames.of(req.dataId) ?: req.dataId} Lv.${req.level}"
            }.ifBlank { "—" },
            canUpgrade = reasons.isEmpty(),
            reasons = reasons,
            dataMissing = false,
            notes = notes,
        )
    }

    private fun parse(root: JSONObject): ParsedCatalog {
        val notesArray = root.optJSONArray("notes") ?: JSONArray()
        val notes = (0 until notesArray.length()).mapNotNull {
            notesArray.optString(it, "").takeIf(String::isNotBlank)
        }
        val entries = root.optJSONArray("entries") ?: JSONArray()
        val rules = (0 until entries.length()).mapNotNull { index ->
            entries.optJSONObject(index)?.toRule()
        }
        return ParsedCatalog(notes, rules)
    }

    private fun JSONObject.toRule(): UpgradeRule {
        val from = optInt("fromLevel", 0)
        return UpgradeRule(
            dataId = optInt("dataId", 0),
            fromLevel = from,
            costs = toCosts(),
            durationSeconds = optLong("durationSeconds", 0L),
            requiredHallId = optInt("requiredHallId", 1000001),
            requiredHallLevel = optInt("requiredHallLevel", 0),
            requiredBuildings = toRequiredBuildings(),
            maxLevel = optInt("maxLevel", from + 1),
        )
    }

    private fun JSONObject.toCosts(): List<UpgradeCost> {
        val costsArray = optJSONArray("costs")
        if (costsArray != null) {
            return (0 until costsArray.length()).mapNotNull { index ->
                costsArray.optJSONObject(index)?.let { obj ->
                    val resource = obj.optString("resource", "")
                    val amount = obj.optLong("amount", 0L)
                    if (resource.isBlank() || amount <= 0) null else UpgradeCost(resource, amount)
                }
            }
        }
        val resource = optString("resource", "")
        val amount = optLong("amount", 0L)
        return if (resource.isBlank() || amount <= 0) emptyList() else listOf(UpgradeCost(resource, amount))
    }

    private fun JSONObject.toRequiredBuildings(): List<RequiredBuilding> {
        val requiredArray = optJSONArray("requiredBuildings")
        if (requiredArray != null) {
            return (0 until requiredArray.length()).mapNotNull { index ->
                requiredArray.optJSONObject(index)?.let { obj ->
                    val dataId = obj.optInt("dataId", 0)
                    val level = obj.optInt("level", 0)
                    if (dataId > 0 && level > 0) RequiredBuilding(dataId, level) else null
                }
            }
        }
        val dataId = optInt("requiredBuildingId", 0)
        val level = optInt("requiredBuildingLevel", 0)
        return if (dataId > 0 && level > 0) listOf(RequiredBuilding(dataId, level)) else emptyList()
    }

    private fun capacityFor(resource: String, gold: Long, elixir: Long, dark: Long): Long = when (resource) {
        "gold", "Gold", "builderGold", "Gold2", "BuilderGold" -> gold
        "elixir", "Elixir", "builderElixir", "Elixir2", "BuilderElixir" -> elixir
        "dark", "DarkElixir" -> dark
        else -> Long.MAX_VALUE
    }

    private fun resourceLabel(resource: String): String = when (resource) {
        "gold", "Gold" -> "金币"
        "elixir", "Elixir" -> "圣水"
        "dark", "DarkElixir" -> "暗黑重油"
        "builderGold", "Gold2", "BuilderGold" -> "建筑大师金币"
        "builderElixir", "Elixir2", "BuilderElixir" -> "建筑大师圣水"
        "shinyOre", "CommonOre" -> "闪亮矿石"
        "glowyOre", "RareOre" -> "璀璨矿石"
        "starryOre", "EpicOre" -> "星辉矿石"
        else -> resource
    }

    private fun formatAmount(value: Long): String {
        if (value < 10_000) return value.toString()
        val wan = value / 10_000.0
        return if (wan % 1.0 == 0.0) {
            "${wan.toLong()}万"
        } else {
            String.format(Locale.getDefault(), "%.1f万", wan)
        }
    }

    private fun formatDuration(seconds: Long): String {
        if (seconds <= 0) return "无升级时间"
        val days = seconds / 86_400
        val hours = (seconds % 86_400) / 3_600
        val minutes = (seconds % 3_600) / 60
        val parts = mutableListOf<String>()
        if (days > 0) parts += "${days}天"
        if (hours > 0) parts += "${hours}小时"
        if (minutes > 0) parts += "${minutes}分"
        if (parts.isEmpty()) parts += "${seconds}秒"
        return parts.joinToString("")
    }
}
