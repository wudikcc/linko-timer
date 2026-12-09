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
        backfillTaskSections(it)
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
        dataId: Int = 0,
        level: Int = -1,
        note: String = "",
        favorite: Boolean = false,
    ): AppTask {
        val parsed = parseTaskIdentity(rawText)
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
            dataId = if (dataId > 0) dataId else parsed.first,
            level = if (level > 0) level else parsed.second,
            note = note,
            favorite = favorite,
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
        dataId: Int = 0,
        level: Int = -1,
        note: String = "",
        favorite: Boolean = false,
    ): AppTask {
        val task = createTask(
            name, group, endAtMillis, icon, tone, rawText, source, durationSeconds, dataId, level, note, favorite,
        )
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

    fun removeTask(id: String) {
        update { currentAccount.tasks.removeAll { it.id == id } }
    }

    fun updateTask(id: String, transform: (AppTask) -> AppTask) {
        update {
            accounts.forEach { account ->
                val index = account.tasks.indexOfFirst { it.id == id }
                if (index >= 0) account.tasks[index] = transform(account.tasks[index])
            }
        }
    }

    /**
     * 合并导入：同一升级（dataId + 分组）就地更新结束时间，保留备注、收藏与提醒开关；
     * 导出里没有但仍在进行的计时（多为导出后手动补录）原样保留，已完成的导入项清理掉。
     */
    fun mergeTasks(incoming: List<AppTask>): MergeResult {
        var added = 0
        var updated = 0
        var kept = 0
        update {
            val account = currentAccount
            val working = account.tasks.toMutableList()
            incoming.forEach { fresh ->
                // 按 sourceKey（分区:下标:dataId）逐条对齐：两座同类建筑各有自己的计时，
                // 只按 dataId + 分组匹配会把它们并成一条，导致「工人在忙却显示有空档」。
                val index = working.indexOfFirst { existing -> existing.matchesImport(fresh) }
                if (index >= 0) {
                    val old = working[index]
                    working[index] = old.copy(
                        name = fresh.name,
                        endAtMillis = fresh.endAtMillis,
                        durationSeconds = fresh.durationSeconds,
                        rawText = fresh.rawText,
                        source = fresh.source,
                        icon = fresh.icon,
                        tone = fresh.tone,
                        dataId = fresh.dataId,
                        level = fresh.level,
                        section = fresh.section,
                        sourceKey = fresh.sourceKey,
                    )
                    updated++
                } else {
                    working.add(fresh)
                    added++
                }
            }
            val now = System.currentTimeMillis()
            val merged = working.filter { task ->
                if (task.source != "json_import") return@filter true
                val represented = incoming.any { fresh -> task.matchesImport(fresh) }
                represented || task.endAtMillis > now || task.note.isNotBlank() || task.favorite
            }.toMutableList()
            kept = (merged.size - added - updated).coerceAtLeast(0)
            account.tasks.clear()
            account.tasks.addAll(merged)
        }
        return MergeResult(added = added, updated = updated, kept = kept)
    }

    data class MergeResult(val added: Int, val updated: Int, val kept: Int)

    // ---------- 导入指纹：用于识别剪贴板里的新导出 ----------

    fun markImported(raw: String) {
        prefs.edit().putString(KEY_LAST_IMPORT, signatureOf(raw)).apply()
    }

    fun isFreshClipboardExport(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val signature = signatureOf(raw)
        return signature != prefs.getString(KEY_LAST_IMPORT, null)
    }

    private fun signatureOf(raw: String): String {
        var hash = 1125899906842597L
        raw.forEach { char -> hash = 31 * hash + char.code }
        return "$hash|${raw.length}"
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

    /**
     * 旧版本的任务没有记录来源分区，夜世界（建筑大师基地）的计时会被当成主世界工人占用。
     * 这里按村庄快照反推一次：只在夜世界出现、不在主世界出现的 dataId 视为夜世界。
     */
    private fun backfillTaskSections(value: AppState) {
        val hasMissing = value.accounts.any { account ->
            account.tasks.any { it.source == "json_import" && it.section.isBlank() }
        }
        if (!hasMissing) return
        val snapshot = value.accounts.firstNotNullOfOrNull { account ->
            account.villageSnapshotRaw?.takeIf { it.isNotEmpty() }?.let {
                runCatching { VillageSnapshotCodec.decode(it) }.getOrNull()
            }
        } ?: return
        val homeIds = snapshot.home.groups.flatMap { it.items }.map { it.dataId }.toSet()
        val nightOnly = snapshot.night.groups.flatMap { it.items }.map { it.dataId }.toSet() - homeIds
        value.accounts.forEach { account ->
            for (index in account.tasks.indices) {
                val task = account.tasks[index]
                if (task.source != "json_import" || task.section.isNotBlank()) continue
                val section = when {
                    task.dataId in nightOnly -> "buildings2"
                    task.dataId in homeIds -> "buildings"
                    else -> continue
                }
                account.tasks[index] = task.copy(section = section)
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
                            note = task.optString("note", ""),
                            favorite = task.optBoolean("favorite", false),
                            boostEndAtMillis = task.optLong("boostEndAtMillis", 0L),
                            boostLabel = task.optString("boostLabel", ""),
                            section = task.optString("section", ""),
                            sourceKey = task.optString("sourceKey", ""),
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
                builderCount = json.optInt("builderCount", 5).coerceIn(1, 7),
                idleReminders = json.optBoolean("idleReminders", true),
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
                                    put("note", task.note)
                                    put("favorite", task.favorite)
                                    put("boostEndAtMillis", task.boostEndAtMillis)
                                    put("boostLabel", task.boostLabel)
                                    put("section", task.section)
                                    put("sourceKey", task.sourceKey)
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
            put("builderCount", value.builderCount)
            put("idleReminders", value.idleReminders)
        }
        prefs.edit().putString("state", json.toString()).apply()
    }

    companion object {
        private const val KEY_VILLAGE_SNAPSHOT = "village_snapshot"
        private const val KEY_SNAPSHOT_MIGRATED = "snapshot_migrated_v2"
        private const val KEY_PHONE_PAGE = "phone_page"
        private const val KEY_TABLET_PAGE = "tablet_page"
        private const val KEY_LAST_IMPORT = "last_import_signature"

        @Volatile
        private var instance: AppStateRepository? = null

        fun get(context: Context): AppStateRepository =
            instance ?: synchronized(this) {
                instance ?: AppStateRepository(context).also { instance = it }
            }
    }
}
