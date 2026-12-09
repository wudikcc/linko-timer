package com.cocplus.app.data

const val GROUP_BUILDING = "building"
const val GROUP_ARMY = "army"

data class AppTask(
    val id: String,
    val group: String,
    val name: String,
    val icon: String,
    val tone: String,
    val endAtMillis: Long,
    val enabled: Boolean = true,
    val progress: Int = 0,
    val rawText: String = "",
    val durationSeconds: Long = 0L,
    val source: String = "manual",
    val dataId: Int = 0,
    val level: Int = -1,
    /** 用户手写的备注，导入合并时按 dataId 保留。 */
    val note: String = "",
    /** 收藏的计时置顶显示，导入合并时保留。 */
    val favorite: Boolean = false,
    /** 加速窗口的结束时刻；0 表示当前没有加速。 */
    val boostEndAtMillis: Long = 0L,
    /** 正在生效的加速名称，例如「建筑药水」。 */
    val boostLabel: String = "",
    /** 导出 JSON 里的分区名，例如 buildings / heroes / buildings2；手动补录时为空。 */
    val section: String = "",
    /**
     * 导出条目在 JSON 里的位置标识（`分区:下标:dataId`）。
     * 合并导入时按它逐条对齐，否则两座同类型建筑（同 dataId）会被错误地合成一条。
     */
    val sourceKey: String = "",
)

fun AppTask.isPending(nowMillis: Long = System.currentTimeMillis()): Boolean = endAtMillis > nowMillis

/** 夜世界（建筑大师基地）的分区都以 2 结尾：buildings2 / traps2 / heroes2 / units2 … */
fun AppTask.isNightWorld(): Boolean = section.endsWith("2") && section.isNotEmpty()

/**
 * 是否占用「主世界建筑工人」。
 *
 * 只认建筑和英雄这一组（建筑、陷阱、英雄、守卫），并排除夜世界的计时——
 * 夜世界建筑由建筑大师负责，不占主世界的工人名额。空闲判定、排期、分享卡
 * 全部走这一处，避免各页面口径不一致（曾经出现「5 个工人全在忙却显示 1 个空档」）。
 */
fun AppTask.occupiesBuilder(): Boolean = group == GROUP_BUILDING && !isNightWorld()

/** 同一升级的判定键：优先用导出里的位置，其次退回 dataId + 分组。 */
internal fun AppTask.matchesImport(other: AppTask): Boolean = when {
    sourceKey.isNotBlank() && other.sourceKey.isNotBlank() -> sourceKey == other.sourceKey
    dataId > 0 && other.dataId > 0 -> dataId == other.dataId && group == other.group
    else -> name == other.name
}

fun AppAccount.pendingTasks(nowMillis: Long = System.currentTimeMillis()): List<AppTask> =
    tasks.filter { it.isPending(nowMillis) }

/** 结束时间已到的任务；最近完成的排在前面。重新导入 JSON 会替换任务列表，从而清空这里的内容。 */
fun AppAccount.completedTasks(nowMillis: Long = System.currentTimeMillis()): List<AppTask> =
    tasks.filter { !it.isPending(nowMillis) }
        .sortedByDescending { it.endAtMillis }

data class AppAccount(
    val id: String,
    var name: String,
    val role: String,
    val tasks: MutableList<AppTask> = mutableListOf(),
    var villageSnapshotRaw: String? = null,
)

data class AppState(
    val accounts: MutableList<AppAccount> = mutableListOf(),
    var currentAccountId: String = "default",
    var notifications: Boolean = true,
    var reminderLead: Int = 5,
    var quietHoursEnabled: Boolean = false,
    var quietHoursStartMinutes: Int = 22 * 60,
    var quietHoursEndMinutes: Int = 7 * 60,
    var phonePage: String = "timer",
    var tabletPage: String = "timer",
    /** 建筑工人数量，用于判断是否有工人空转。 */
    var builderCount: Int = 5,
    /** 工人/实验室空闲时发一条提醒。 */
    var idleReminders: Boolean = true,
) {
    val currentAccount: AppAccount
        get() = accounts.firstOrNull { it.id == currentAccountId } ?: accounts.first()
}

internal fun emptyState(): AppState = AppState(
    accounts = mutableListOf(AppAccount(id = "default", name = "默认账号", role = "游戏账号")),
    currentAccountId = "default",
)
