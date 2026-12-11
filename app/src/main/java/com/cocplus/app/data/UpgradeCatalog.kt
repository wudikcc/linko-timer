package com.cocplus.app.data

import android.content.Context
import com.cocplus.jsonimport.CocNames
import com.cocplus.jsonimport.VillageEntity
import com.cocplus.jsonimport.VillageSnapshot
import com.cocplus.jsonimport.VillageWorld
import com.cocplus.jsonimport.isBuilderUpgradeDataId
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * 离线升级目录的解析与条件判断。
 *
 * 数据来源只记录在代码资源中，不向 APP 用户展示：
 * - `app/src/main/assets/upgrade_catalog.json` 的 `sources` 字段保存完整来源、URL、
 *   资源版本指纹与生成日期，由 `tools/build_upgrade_catalog.py` 生成。
 * - 主数据：https://github.com/ClashKingInc/ClashKingAssets/tree/main/assets/static_data
 *   使用 `buildings.json`、`traps.json`、`troops.json`、`spells.json`、`heroes.json`、
 *   `pets.json`、`equipment.json`、`helpers.json`、`guardians.json`。
 *   该目录由社区从 Supercell 客户端静态数据整理，含逐级费用、时间、大本营与
 *   功能建筑门槛，覆盖 TH19（2026-11）版本；游戏资产归原权利方。
 * - dataId 归一化：建筑/陷阱/兵种/法术/英雄/战宠/守护者直接用静态数据 `_id`；
 *   装备为 `106000000 + (_id - 90000000)`；助手为 `124000000 + (_id - 93000000)`。
 * - 中文物品名：`jsonimport/src/main/java/com/cocplus/jsonimport/CocNames.kt`
 *
 * 以下条目不提供升级信息，界面按「无需升级 / 已满级 / 尚未建造」区分：
 * - 障碍物（8000000~）与装饰（18000000~）：本身没有等级，不需要升级。
 * - 助手小屋、精制台、夜世界兵营等只有 1 级的建筑：没有后续升级。
 * - `106000062` 护盾胸针、`106000063` 暴雪战斧：尚未开放升级，原因写在 JSON 的
 *   `unavailable` 字段中。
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
    val noUpgrade: Boolean = false,
    val maxLevelReached: Boolean = false,
    val isBuild: Boolean = false,
    val notAvailable: Boolean = false,
    /** 大本营等级不够：得先把大本营升上来，这一项才可能解锁。 */
    val hallGap: Boolean = false,
    /** 功能建筑等级不够（含尚未建造）：升级那座建筑就能解锁。 */
    val buildingGap: Boolean = false,
    /**
     * 缺口只是「前置建筑没升到位」，而且那座建筑在当前大本营等级下升得动。
     * 这种才是「需前置」；需要更高本、或前置本身也被大本营卡住，都算现在升不了。
     */
    val prereqSolvable: Boolean = false,
) {
    /**
     * 只是「前置没到位」，把前置补上就能继续，和缺数据、已满级、未开放是两回事。
     * 界面据此显示「需前置」角标，而不是干脆不给任何提示。
     */
    val prerequisiteBlocked: Boolean get() = hallGap || buildingGap
}

/**
 * 一条可以直接排期/补录的升级：来自村庄快照的当前等级 + 离线目录里的下一级条件。
 * lane 决定它占用哪条并行轨道：worker（建筑工人）、lab（实验室）、pet（战宠小屋）。
 * unmet 是这一级的前置条件里当前还没满足的部分，非空说明现在升不了。
 */
data class UpgradeOffer(
    val dataId: Int,
    val name: String,
    val fromLevel: Int,
    val targetLevel: Int,
    val durationSeconds: Long,
    val costText: String,
    val gold: Long,
    val elixir: Long,
    val dark: Long,
    val group: String,
    val lane: String,
    val night: Boolean = false,
    val unmet: List<String> = emptyList(),
) {
    val durationText: String get() = formatOfferDuration(durationSeconds)
    val levelText: String get() = "Lv.$fromLevel → Lv.$targetLevel"
    val blocked: Boolean get() = unmet.isNotEmpty()
}

/** 前置建筑等级要求：名字 + 需要几级 + 快照里当前几级。 */
internal data class BuildingGap(
    val name: String,
    val requiredLevel: Int,
    val currentLevel: Int,
) {
    val satisfied: Boolean get() = currentLevel >= requiredLevel
}

/**
 * 把一条升级的前置条件折成给人看的一句话列表；空列表表示当前就能升。
 * 抽成纯函数，方便单测覆盖「大本营不够 / 前置建筑不够 / 快照缺等级」几种情况。
 */
internal fun requirementGaps(
    hallName: String,
    requiredHallLevel: Int,
    hallLevel: Int,
    buildings: List<BuildingGap>,
): List<String> {
    val gaps = mutableListOf<String>()
    // hallLevel <= 0 表示快照里没读到大本营等级，此时不判定，避免把能升的说成不能升。
    if (hallLevel > 0 && requiredHallLevel > hallLevel) {
        gaps += "需要 $requiredHallLevel 级$hallName（当前 $hallLevel 级）"
    }
    buildings.filterNot { it.satisfied }.forEach { gap ->
        gaps += "需要 ${gap.name} Lv.${gap.requiredLevel}（当前 Lv.${gap.currentLevel}）"
    }
    return gaps
}

fun formatOfferDuration(seconds: Long): String {
    if (seconds <= 0) return "立即完成"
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
    val altResource: String,
)

private data class ParsedCatalog(
    val notes: List<String>,
    val rules: List<UpgradeRule>,
    val unavailable: Map<Int, String>,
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
                unavailable = emptyMap(),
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
        val decorationNote = when (item.dataId) {
            in OBSTACLE_IDS -> "障碍物仅用于点缀村庄，没有等级，也不需要升级。"
            in DECORATION_IDS -> "装饰仅用于美化村庄，没有等级，也不需要升级。"
            else -> null
        }
        if (decorationNote != null) {
            return noUpgradeDetail(name, item.level, decorationNote)
        }

        val notes = catalog.notes + listOf(
            "导出 JSON 不含当前资源、矿石、建筑工人与正在升级状态，未校验这些条件。",
        )
        val rule = catalog.rules.firstOrNull {
            it.dataId == item.dataId && it.fromLevel == item.level && it.requiredHallId == hallId
        }
        if (rule == null) {
            val knownMax = catalog.rules
                .filter { it.dataId == item.dataId && it.requiredHallId == hallId }
                .maxOfOrNull { it.maxLevel } ?: 0
            catalog.unavailable[item.dataId]?.let { reason ->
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
                    dataMissing = false,
                    notes = notes,
                    notAvailable = true,
                )
            }
            if (knownMax in 1..1) {
                return noUpgradeDetail(name, item.level, "该建筑只有 1 级，没有后续升级。")
            }
            if (knownMax > 0 && item.level >= knownMax) {
                return UpgradeDetail(
                    name = name,
                    currentLevel = item.level,
                    nextLevel = nextLevel,
                    costText = "—",
                    durationText = "—",
                    requiredHallText = "—",
                    requiredBuildingsText = "—",
                    canUpgrade = false,
                    reasons = listOf("已达到最高等级 Lv.${maxOf(item.level, knownMax)}。"),
                    dataMissing = false,
                    notes = emptyList(),
                    maxLevelReached = true,
                )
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
                reasons = listOf("暂未收录「${name} Lv.${item.level} → Lv.${nextLevel}」的升级数据。"),
                dataMissing = true,
                notes = notes,
            )
        }

        val isBuild = item.level <= 0
        val prereqReasons = mutableListOf<String>()
        val capacityReasons = mutableListOf<String>()
        var hallGap = false
        var buildingGap = false
        if (hallLevel <= 0) {
            prereqReasons += "未从快照读取到${hallName}等级。"
        } else if (rule.requiredHallLevel > 0 && hallLevel < rule.requiredHallLevel) {
            prereqReasons += "需要 ${rule.requiredHallLevel} 级${hallName}，当前只有 $hallLevel 级。"
            hallGap = true
        }
        // 同一种建筑有多座时按最高等级判断：游戏里只要有一座达标就能升。
        val buildingLevels = rule.requiredBuildings.associate { required ->
            required.dataId to (allItems.filter { it.dataId == required.dataId }.maxOfOrNull { it.level } ?: 0)
        }
        val unmetBuildings = rule.requiredBuildings.filter { (buildingLevels[it.dataId] ?: 0) < it.level }
        for (required in unmetBuildings) {
            val buildingName = CocNames.of(required.dataId) ?: required.dataId.toString()
            prereqReasons += "需要 $buildingName Lv.${required.level}，当前为 Lv.${buildingLevels[required.dataId] ?: 0}。"
            buildingGap = true
        }
        // 城墙可以用金币或圣水任选其一支付，无法只凭一种资源判断容量是否足够。
        if (rule.altResource.isBlank()) {
            for (cost in rule.costs) {
                val capacity = capacityFor(cost.resource, goldCapacity, elixirCapacity, darkCapacity)
                if (capacity != Long.MAX_VALUE && cost.amount > capacity) {
                    capacityReasons += "${if (isBuild) "建造" else "升级"}需要 ${formatAmount(cost.amount)}${resourceLabel(cost.resource)}，" +
                        "但当前最大储量只有 ${formatAmount(capacity)}，仓库容量不足。"
                }
            }
        }
        val reasons = prereqReasons + capacityReasons
        /*
         * 只有「缺口里的前置建筑在当前大本营等级下升得动」才算「需前置」：
         * 需要更高本、或前置建筑本身就被大本营卡住，都属于这一档没法升，不给提示。
         * 仓库容量不够同理，那是钱的问题，不是前置的问题。
         */
        val prereqSolvable = !hallGap &&
            hallLevel > 0 &&
            unmetBuildings.isNotEmpty() &&
            capacityReasons.isEmpty() &&
            unmetBuildings.all { required ->
                canReachLevel(
                    dataId = required.dataId,
                    fromLevel = buildingLevels[required.dataId] ?: 0,
                    targetLevel = required.level,
                    hallLevel = hallLevel,
                    night = night,
                )
            }

        return UpgradeDetail(
            name = name,
            currentLevel = item.level,
            nextLevel = nextLevel,
            costText = costText(rule),
            durationText = formatDuration(rule.durationSeconds),
            requiredHallText = if (rule.requiredHallLevel > 0) {
                if (hallGap) "$hallName ${rule.requiredHallLevel} 级（当前 $hallLevel 级）"
                else "$hallName ${rule.requiredHallLevel} 级"
            } else {
                "未标注"
            },
            // 满足时只写要求等级；没满足时补上「当前几级」，点开就能看出还差多少。
            requiredBuildingsText = rule.requiredBuildings.joinToString("、") { req ->
                val buildingName = CocNames.of(req.dataId) ?: req.dataId.toString()
                val current = buildingLevels[req.dataId] ?: 0
                when {
                    current >= req.level -> "$buildingName Lv.${req.level}"
                    current <= 0 -> "$buildingName Lv.${req.level}（未建造）"
                    else -> "$buildingName Lv.${req.level}（当前 Lv.$current）"
                }
            }.ifBlank { "—" },
            canUpgrade = reasons.isEmpty(),
            reasons = reasons,
            dataMissing = false,
            notes = notes,
            isBuild = isBuild,
            hallGap = hallGap,
            buildingGap = buildingGap,
            prereqSolvable = prereqSolvable,
        )
    }

    /**
     * 一座前置建筑能不能只靠升级补到 [targetLevel]：从当前等级一路往上查目录，
     * 途经任何一级要求的大本营等级超过当前本，就说明这条路现在走不通。
     * 已经达标（targetLevel <= fromLevel）直接算通。
     */
    fun canReachLevel(
        dataId: Int,
        fromLevel: Int,
        targetLevel: Int,
        hallLevel: Int,
        night: Boolean = false,
    ): Boolean {
        if (targetLevel <= fromLevel) return true
        if (hallLevel <= 0) return false
        val hallId = if (night) 1000034 else 1000001
        var level = maxOf(0, fromLevel)
        while (level < targetLevel) {
            val rule = catalog.rules.firstOrNull {
                it.dataId == dataId && it.fromLevel == level && it.requiredHallId == hallId
            } ?: return false
            if (rule.requiredHallLevel > hallLevel) return false
            level += 1
        }
        return true
    }

    // ---------- 排期与补录用的「下一级升级」报价 ----------

    fun hallLevelOf(world: VillageWorld, night: Boolean = false): Int {
        val hallId = if (night) 1000034 else 1000001
        return world.groups.flatMap { it.items }.firstOrNull { it.dataId == hallId }?.level ?: 0
    }

    fun maxLevelOf(dataId: Int, night: Boolean = false): Int {
        val hallId = if (night) 1000034 else 1000001
        return catalog.rules
            .filter { it.dataId == dataId && it.requiredHallId == hallId }
            .maxOfOrNull { it.maxLevel } ?: 0
    }

    /** 这一级升级的前置条件里还没满足的部分：大本营等级 + 其它建筑等级。空 = 现在就能升。 */
    fun unmetRequirements(snapshot: VillageSnapshot, dataId: Int, fromLevel: Int, night: Boolean = false): List<String> =
        unmetRequirements(if (night) snapshot.night else snapshot.home, dataId, fromLevel, night)

    fun unmetRequirements(world: VillageWorld, dataId: Int, fromLevel: Int, night: Boolean = false): List<String> {
        val hallId = if (night) 1000034 else 1000001
        val hallName = if (night) "建筑大师大本营" else "大本营"
        val rule = catalog.rules.firstOrNull {
            it.dataId == dataId && it.fromLevel == fromLevel && it.requiredHallId == hallId
        } ?: return emptyList()
        val items = world.groups.flatMap { it.items }
        val buildings = rule.requiredBuildings.map { required ->
            BuildingGap(
                name = CocNames.of(required.dataId) ?: required.dataId.toString(),
                requiredLevel = required.level,
                // 同一种建筑有多座时按最高等级判断：游戏里只要有一座达标就能升。
                currentLevel = items.filter { it.dataId == required.dataId }.maxOfOrNull { it.level } ?: 0,
            )
        }
        return requirementGaps(
            hallName = hallName,
            requiredHallLevel = rule.requiredHallLevel,
            hallLevel = hallLevelOf(world, night),
            buildings = buildings,
        )
    }

    /** 当前等级升到下一级的报价；没有目录数据或该段不参与升级时返回 null。 */
    fun offerFor(dataId: Int, level: Int, night: Boolean = false): UpgradeOffer? {
        val lane = laneFor(dataId) ?: return null
        if (level < 0) return null
        val hallId = if (night) 1000034 else 1000001
        val rule = catalog.rules.firstOrNull {
            it.dataId == dataId && it.fromLevel == level && it.requiredHallId == hallId
        } ?: return null
        val gold = rule.costs.filter { it.resource in GOLD_RESOURCES }.sumOf { it.amount }
        val elixir = rule.costs.filter { it.resource in ELIXIR_RESOURCES }.sumOf { it.amount }
        val dark = rule.costs.filter { it.resource in DARK_RESOURCES }.sumOf { it.amount }
        return UpgradeOffer(
            dataId = dataId,
            name = CocNames.of(dataId) ?: dataId.toString(),
            fromLevel = level,
            targetLevel = level + 1,
            durationSeconds = rule.durationSeconds,
            costText = costText(rule),
            gold = gold,
            elixir = elixir,
            dark = dark,
            group = if (isBuilderUpgradeDataId(dataId)) GROUP_BUILDING else GROUP_ARMY,
            lane = lane,
            night = night,
        )
    }

    /** 村庄里所有还能升一级的条目，按轨道、等级排序；前置条件没满足的排在最后。 */
    fun offersFor(snapshot: VillageSnapshot, night: Boolean = false): List<UpgradeOffer> {
        val world = if (night) snapshot.night else snapshot.home
        val laneOrder = mapOf("worker" to 0, "lab" to 1, "pet" to 2)
        return world.groups
            .flatMap { group -> group.items }
            .filter { it.level > 0 }
            .filterNot { it.dataId in OBSTACLE_IDS || it.dataId in DECORATION_IDS }
            .mapNotNull { offerFor(it.dataId, it.level, night) }
            .distinctBy { it.dataId }
            .map { offer -> offer.copy(unmet = unmetRequirements(world, offer.dataId, offer.fromLevel, night)) }
            .sortedWith(compareBy({ it.blocked }, { laneOrder[it.lane] ?: 9 }, { it.fromLevel }, { it.name }))
    }

    private fun laneFor(dataId: Int): String? = when (dataId) {
        in 1_000_000..1_999_999,
        in 12_000_000..12_999_999,
        in 28_000_000..28_999_999,
        in 107_000_000..107_999_999,
        -> "worker"
        in 4_000_000..4_999_999,
        in 26_000_000..26_999_999,
        -> "lab"
        in 73_000_000..73_999_999 -> "pet"
        else -> null
    }

    private fun noUpgradeDetail(name: String, level: Int, reason: String): UpgradeDetail = UpgradeDetail(        name = name,
        currentLevel = level,
        nextLevel = level,
        costText = "—",
        durationText = "—",
        requiredHallText = "—",
        requiredBuildingsText = "—",
        canUpgrade = false,
        reasons = listOf(reason),
        dataMissing = false,
        notes = emptyList(),
        noUpgrade = true,
    )

    private fun costText(rule: UpgradeRule): String {
        if (rule.costs.isEmpty()) return "免费"
        val main = rule.costs.joinToString(" + ") { "${resourceLabel(it.resource)} ${formatAmount(it.amount)}" }
        if (rule.altResource.isBlank() || rule.costs.size != 1) return main
        val alt = resourceLabel(rule.altResource)
        return "$main 或 $alt ${formatAmount(rule.costs.first().amount)}（二选一）"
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
        val unavailableArray = root.optJSONArray("unavailable") ?: JSONArray()
        val unavailable = buildMap {
            for (index in 0 until unavailableArray.length()) {
                val entry = unavailableArray.optJSONObject(index) ?: continue
                val dataId = entry.optInt("dataId", 0)
                val reason = entry.optString("reason", "")
                if (dataId > 0 && reason.isNotBlank()) put(dataId, reason)
            }
        }
        return ParsedCatalog(notes, rules, unavailable)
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
            altResource = optString("altResource", ""),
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
        "gems", "Gems" -> "宝石"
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
        if (seconds <= 0) return "立即完成"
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

    private companion object {
        /** 障碍物 dataId 段：无等级、不可升级。 */
        val OBSTACLE_IDS = 8_000_000..8_009_999

        /** 装饰 dataId 段：无等级、不可升级。 */
        val DECORATION_IDS = 18_000_000..18_009_999

        val GOLD_RESOURCES = setOf("gold", "Gold", "builderGold", "Gold2", "BuilderGold")
        val ELIXIR_RESOURCES = setOf("elixir", "Elixir", "builderElixir", "Elixir2", "BuilderElixir")
        val DARK_RESOURCES = setOf("dark", "DarkElixir")
    }
}
