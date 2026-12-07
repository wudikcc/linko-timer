package com.cocplus.app.data

import android.content.Context
import com.cocplus.app.widget.NextCompletionWidget
import com.cocplus.jsonimport.VillageSnapshot
import com.cocplus.jsonimport.VillageSnapshotCodec
import com.cocplus.jsonimport.isBuilderUpgradeDataId
import org.json.JSONArray
import org.json.JSONObject

class AppStateRepository private constructor(context: Context) {

    private val appContext = context.applicationContext

    private val prefs = appContext.getSharedPreferences("coc_plus_ui_state", Context.MODE_PRIVATE)

    private val listeners = mutableListOf<() -> Unit>()

    var state: AppState = (load() ?: emptyState()).also {
        clearDemoData(it)
        migrateLegacySnapshot(it)
        fixBuilderGroupTasks(it)
        persist(it)
        prefs.edit()
            .remove(KEY_VILLAGE_SNAPSHOT)
            .remove(KEY_PHONE_PAGE)
            .remove(KEY_TABLET_PAGE)
            .apply()
    }
        private set

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun currentAccount(): AppAccount = state.currentAccount

    fun account(id: String): AppAccount? = state.accounts.firstOrNull { it.id == id }

    fun update(block: AppState.() -> Unit) {
        block(state)
        if (state.accounts.isEmpty()) {
            state.accounts.add(AppAccount("default", "默认账号", "游戏账号"))
            state.currentAccountId = "default"
        }
        if (state.accounts.none { it.id == state.currentAccountId }) {
            state.currentAccountId = state.accounts.first().id
        }
        persist(state)
        listeners.toList().forEach { it() }
        NextCompletionWidget.requestRefresh(appContext)
    }

    fun setPhonePage(page: String) {
        if (state.phonePage == page) return
        state.phonePage = page
        persistPageSelection()
        listeners.toList().forEach { it() }
    }

    fun setTabletPage(page: String) {
        if (state.tabletPage == page) return
        state.tabletPage = page
        persistPageSelection()
        listeners.toList().forEach { it() }
    }

    private fun persistPageSelection() {
        prefs.edit()
            .putString(KEY_PHONE_PAGE, state.phonePage)
            .putString(KEY_TABLET_PAGE, state.tabletPage)
            .apply()
    }

    fun addAccount(name: String): AppAccount {
        val account = AppAccount(
            id = "account-${System.currentTimeMillis()}",
            name = name,
            role = "游戏账号",
        )
        update {
            accounts.add(account)
        }
        return account
    }

    fun deleteAccount(id: String): Boolean {
        if (state.accounts.size <= 1) return false
        update {
            accounts.removeAll { it.id == id }
        }
        return true
    }

    fun createTask(
        name: String,
        group: String,
        endAtMillis: Long,
        icon: String? = null,
        tone: String? = null,
        rawText: String = "",
        source: String = "manual",
        durationSeconds: Long = 0L,
    ): AppTask {
        val identity = parseTaskIdentity(rawText)
        return AppTask(
            id = "task-${System.currentTimeMillis()}-${(Math.random() * 1000).toInt()}",
            group = group,
            name = name,
            icon = icon ?: if (group == GROUP_BUILDING) "crown" else "flask",
            tone = tone ?: if (group == GROUP_BUILDING) "gold" else "mint",
            endAtMillis = endAtMillis,
            enabled = true,
            progress = 0,
            rawText = rawText,
            durationSeconds = durationSeconds,
            source = source,
            dataId = identity.first,
            level = identity.second,
        )
    }

    private fun parseTaskIdentity(rawText: String): Pair<Int, Int> = runCatching {
        val json = JSONObject(rawText)
        json.optInt("data", 0) to json.optInt("lvl", -1)
    }.getOrNull() ?: (0 to -1)

    fun addTask(
        name: String,
        group: String,
        endAtMillis: Long,
        icon: String? = null,
        tone: String? = null,
        rawText: String = "",
        source: String = "manual",
        durationSeconds: Long = 0L,
    ): AppTask {
        val task = createTask(name, group, endAtMillis, icon, tone, rawText, source, durationSeconds)
        addTasks(listOf(task))
        return task
    }

    fun addTasks(tasks: List<AppTask>) {
        if (tasks.isEmpty()) return
        update { currentAccount.tasks.addAll(tasks) }
    }

    fun replaceCurrentTasks(tasks: List<AppTask>) {
        update {
            currentAccount.tasks.clear()
            currentAccount.tasks.addAll(tasks)
        }
    }

    private var cachedSnapshotRaw: String? = null
    private var cachedSnapshot: VillageSnapshot? = null

    var villageSnapshot: VillageSnapshot?
        get() {
            val raw = state.currentAccount.villageSnapshotRaw
            if (raw == null) {
                cachedSnapshotRaw = null
                cachedSnapshot = null
                return null
            }
            if (raw == cachedSnapshotRaw) return cachedSnapshot
            val decoded = VillageSnapshotCodec.decode(raw)
            cachedSnapshotRaw = raw
            cachedSnapshot = decoded
            return decoded
        }
        set(value) {
            val raw = value?.let { VillageSnapshotCodec.encode(it) }
            state.currentAccount.villageSnapshotRaw = raw
            cachedSnapshotRaw = raw
            cachedSnapshot = value
            persist(state)
            listeners.toList().forEach { it() }
            NextCompletionWidget.requestRefresh(appContext)
        }

    fun findTask(id: String): Pair<AppAccount, AppTask>? {
        state.accounts.forEach { account ->
            account.tasks.firstOrNull { it.id == id }?.let { return account to it }
        }
        return null
    }

    private fun migrateLegacySnapshot(value: AppState) {
        if (prefs.getBoolean(KEY_SNAPSHOT_MIGRATED, false)) return
        val owner = value.accounts.maxByOrNull { account ->
            account.tasks.count { it.source == "json_import" } * 1000 + account.tasks.size
        } ?: return
        val holders = value.accounts.filter { !it.villageSnapshotRaw.isNullOrEmpty() }
        when {
            holders.isEmpty() -> {
                prefs.getString(KEY_VILLAGE_SNAPSHOT, null)?.takeIf { it.isNotEmpty() }?.let {
                    owner.villageSnapshotRaw = it
                }
            }
            holders.size == 1 && holders[0].id != owner.id && owner.villageSnapshotRaw.isNullOrEmpty() -> {
                owner.villageSnapshotRaw = holders[0].villageSnapshotRaw
                holders[0].villageSnapshotRaw = null
            }
        }
        prefs.edit().putBoolean(KEY_SNAPSHOT_MIGRATED, true).apply()
    }

    /**
     * 旧版本的导入按分区名推断分组，陷阱（traps / traps2）和守卫（guardians）都被误归到「军队升级」。
     * 这两类都由建筑工人升级，应在「建筑和英雄」里；这里按 dataId 纠正一次，幂等。
     */
    private fun fixBuilderGroupTasks(value: AppState) {
        value.accounts.forEach { account ->
            for (index in account.tasks.indices) {
                val task = account.tasks[index]
                if (task.source != "json_import" || task.group != GROUP_ARMY) continue
                if (!isBuilderUpgradeDataId(task.dataId)) continue
                account.tasks[index] = task.copy(
                    group = GROUP_BUILDING,
                    icon = "crown",
                    tone = "gold",
                )
            }
        }
    }

    private fun clearDemoData(value: AppState) {
        val demoTaskIds = setOf("th", "queen", "lab", "spell", "clock", "machine")
        val demoAccountIds = setOf("main", "builder", "war")
        value.accounts.forEach { account ->
            account.tasks.removeAll { it.id in demoTaskIds }
        }
        value.accounts.removeAll { it.id in demoAccountIds && it.tasks.isEmpty() }
        if (value.accounts.isEmpty()) {
            value.accounts.add(AppAccount("default", "默认账号", "游戏账号"))
        }
        if (value.accounts.none { it.id == value.currentAccountId }) {
            value.currentAccountId = value.accounts.first().id
        }
    }

    private fun load(): AppState? {
        val raw = prefs.getString("state", null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val accounts = JSONArray().let { json.optJSONArray("accounts") ?: JSONArray() }
            val parsedAccounts = mutableListOf<AppAccount>()
            for (i in 0 until accounts.length()) {
                val item = accounts.getJSONObject(i)
                val tasks = JSONArray().let { item.optJSONArray("tasks") ?: JSONArray() }
                val parsedTasks = mutableListOf<AppTask>()
                for (j in 0 until tasks.length()) {
                    val task = tasks.getJSONObject(j)
                    val rawText = task.optString("rawText")
                    val identity = if (task.has("dataId")) {
                        task.optInt("dataId", 0) to task.optInt("level", -1)
                    } else {
                        parseTaskIdentity(rawText)
                    }
                    parsedTasks.add(
                        AppTask(
                            id = task.optString("id"),
                            group = task.optString("group", GROUP_BUILDING),
                            name = task.optString("name"),
                            icon = task.optString("icon", "crown"),
                            tone = task.optString("tone", "gold"),
                            endAtMillis = task.optLong("endAtMillis"),
                            enabled = task.optBoolean("enabled", true),
                            progress = task.optInt("progress", 0),
                            rawText = rawText,
                            durationSeconds = task.optLong("durationSeconds"),
                            source = task.optString("source", "manual"),
                            dataId = identity.first,
                            level = identity.second,
                        )
                    )
                }
                parsedAccounts.add(
                    AppAccount(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        role = item.optString("role"),
                        tasks = parsedTasks,
                        villageSnapshotRaw = item.optString("villageSnapshotRaw").takeIf { it.isNotEmpty() },
                    )
                )
            }
            AppState(
                accounts = parsedAccounts,
                currentAccountId = json.optString("currentAccountId", "default"),
                notifications = json.optBoolean("notifications", true),
                reminderLead = json.optInt("reminderLead", 5),
                quietHoursEnabled = json.optBoolean("quietHoursEnabled", false),
                quietHoursStartMinutes = json.optInt("quietHoursStartMinutes", 22 * 60).coerceIn(0, 1439),
                quietHoursEndMinutes = json.optInt("quietHoursEndMinutes", 7 * 60).coerceIn(0, 1439),
                phonePage = "timer",
                tabletPage = "timer",
            )
        }.getOrNull()
    }

    private fun persist(value: AppState) {
        val json = JSONObject().apply {
            put("accounts", JSONArray().apply {
                value.accounts.forEach { account ->
                    put(JSONObject().apply {
                        put("id", account.id)
                        put("name", account.name)
                        put("role", account.role)
                        put("villageSnapshotRaw", account.villageSnapshotRaw ?: JSONObject.NULL)
                        put("tasks", JSONArray().apply {
                            account.tasks.forEach { task ->
                                put(JSONObject().apply {
                                    put("id", task.id)
                                    put("group", task.group)
                                    put("name", task.name)
                                    put("icon", task.icon)
                                    put("tone", task.tone)
                                    put("endAtMillis", task.endAtMillis)
                                    put("enabled", task.enabled)
                                    put("progress", task.progress)
                                    put("rawText", task.rawText)
                                    put("durationSeconds", task.durationSeconds)
                                    put("source", task.source)
                                    put("dataId", task.dataId)
                                    put("level", task.level)
                                })
                            }
                        })
                    })
                }
            })
            put("currentAccountId", value.currentAccountId)
            put("notifications", value.notifications)
            put("reminderLead", value.reminderLead)
            put("quietHoursEnabled", value.quietHoursEnabled)
            put("quietHoursStartMinutes", value.quietHoursStartMinutes)
            put("quietHoursEndMinutes", value.quietHoursEndMinutes)
            put("phonePage", value.phonePage)
            put("tabletPage", value.tabletPage)
        }
        prefs.edit().putString("state", json.toString()).apply()
    }

    companion object {
        private const val KEY_VILLAGE_SNAPSHOT = "village_snapshot"
        private const val KEY_SNAPSHOT_MIGRATED = "snapshot_migrated_v2"
        private const val KEY_PHONE_PAGE = "phone_page"
        private const val KEY_TABLET_PAGE = "tablet_page"

        @Volatile
        private var instance: AppStateRepository? = null

        fun get(context: Context): AppStateRepository =
            instance ?: synchronized(this) {
                instance ?: AppStateRepository(context).also { instance = it }
            }
    }
}
