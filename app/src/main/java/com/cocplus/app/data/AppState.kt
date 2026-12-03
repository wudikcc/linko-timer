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
)

fun AppTask.isPending(nowMillis: Long = System.currentTimeMillis()): Boolean = endAtMillis > nowMillis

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
) {
    val currentAccount: AppAccount
        get() = accounts.firstOrNull { it.id == currentAccountId } ?: accounts.first()
}

internal fun emptyState(): AppState = AppState(
    accounts = mutableListOf(AppAccount(id = "default", name = "默认账号", role = "游戏账号")),
    currentAccountId = "default",
)
