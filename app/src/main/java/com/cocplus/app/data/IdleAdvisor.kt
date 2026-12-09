package com.cocplus.app.data

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.cocplus.app.MainActivity
import com.cocplus.jsonimport.VillageSnapshot
import com.cocplus.reminder.QuietHoursPolicy
import com.cocplus.reminder.QuietHoursStore
import com.cocplus.reminder.ReminderScheduler
import java.util.Calendar

/**
 * 空闲判定与「下一步升什么」建议。
 *
 * 导出 JSON 里没有「哪个工人在升什么」，所以只能按计时条数估算：
 * 建筑和英雄的计时占用建筑工人，部队/法术占用实验室，战宠占用战宠小屋。
 */
object IdleAdvisor {

    data class Status(
        val idleBuilders: Int,
        /** 正在占用主世界建筑工人的升级条数。 */
        val busyBuilders: Int,
        /** 设置里登记的建筑工人总数。 */
        val builderTotal: Int,
        val labIdle: Boolean,
        val petIdle: Boolean,
        val suggestions: List<UpgradeOffer>,
    )

    /** 正在占工人的条数；不含夜世界（建筑大师基地）的计时。 */
    fun busyBuilders(account: AppAccount, now: Long = System.currentTimeMillis()): Int =
        account.tasks.count { it.endAtMillis > now && it.occupiesBuilder() }

    fun idleBuilders(account: AppAccount, state: AppState, now: Long = System.currentTimeMillis()): Int {
        val busy = busyBuilders(account, now)
        return (state.builderCount - busy).coerceAtLeast(0)
    }

    fun isLaneIdle(account: AppAccount, lane: UpgradeLane, now: Long = System.currentTimeMillis()): Boolean =
        account.tasks.none { it.endAtMillis > now && it.lane() == lane }

    fun suggestions(
        catalog: UpgradeCatalog,
        snapshot: VillageSnapshot?,
        account: AppAccount,
        lane: UpgradeLane,
        limit: Int = 3,
    ): List<UpgradeOffer> {
        if (snapshot == null) return emptyList()
        val now = System.currentTimeMillis()
        val active = account.tasks.filter { it.endAtMillis > now }.map { it.dataId }.toSet()
        return catalog.offersFor(snapshot)
            // 前置条件没满足的先不推荐：现在点下去也升不了。
            .filter { !it.blocked && it.lane == lane.key && it.dataId !in active }
            .sortedWith(compareBy({ it.durationSeconds }, { it.fromLevel }))
            .take(limit)
    }

    fun status(
        catalog: UpgradeCatalog,
        snapshot: VillageSnapshot?,
        account: AppAccount,
        state: AppState,
    ): Status {
        val now = System.currentTimeMillis()
        val busy = busyBuilders(account, now)
        return Status(
            idleBuilders = (state.builderCount - busy).coerceAtLeast(0),
            busyBuilders = busy.coerceAtMost(state.builderCount),
            builderTotal = state.builderCount,
            labIdle = isLaneIdle(account, UpgradeLane.LAB, now),
            petIdle = isLaneIdle(account, UpgradeLane.PET, now),
            suggestions = suggestions(catalog, snapshot, account, UpgradeLane.WORKER),
        )
    }

    /**
     * 导出数据距今多少天；返回 null 表示没有导出或导出自带的时间戳不可用。
     * 空闲判定完全依赖导出快照，数据越旧越可能「其实已经开工了」，所以提示要带上这个年龄。
     */
    fun exportAgeDays(snapshot: VillageSnapshot?, now: Long = System.currentTimeMillis()): Long? {
        val exported = snapshot?.exportedAtMillis ?: return null
        if (exported <= 0L) return null
        return ((now - exported) / 86_400_000L).coerceAtLeast(0L)
    }

    /**
     * 空闲提醒每天每账号只发一次，避免每次回到前台都弹。
     * 与升级完成提醒共用通知渠道，仍遵守免打扰时间段。
     */
    fun notifyIfNeeded(context: Context, repo: AppStateRepository, catalog: UpgradeCatalog) {
        val state = repo.state
        if (!state.notifications || !state.idleReminders) return
        val account = state.currentAccount
        if (account.tasks.isEmpty() || repo.villageSnapshot == null) return
        val now = System.currentTimeMillis()
        val busy = busyBuilders(account, now)
        val total = state.builderCount
        val idle = (total - busy).coerceAtLeast(0)
        if (idle <= 0) return
        val quiet = QuietHoursStore(context).read()
        if (QuietHoursPolicy.shouldSuppress(quiet, now, now)) return

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val day = Calendar.getInstance().apply { timeInMillis = now }.let {
            "${it.get(Calendar.YEAR)}-${it.get(Calendar.MONTH) + 1}-${it.get(Calendar.DAY_OF_MONTH)}"
        }
        // 只用「账号 + 日期」做去重键：同一账号一天最多一条，与文档一致。
        val key = "${account.id}|$day"
        if (prefs.getString(KEY_LAST_IDLE, null) == key) return

        val ageDays = exportAgeDays(repo.villageSnapshot, now)?.takeIf { it >= 1 }
        val ageSuffix = ageDays?.let { "（按 $it 天前的导出估算）" }.orEmpty()
        val first = suggestions(catalog, repo.villageSnapshot, account, UpgradeLane.WORKER, limit = 1).firstOrNull()
        val ratio = "（$busy / $total 在忙）"
        val text = if (first == null) {
            "$idle 名建筑工人空闲$ratio，可以开工了$ageSuffix"
        } else {
            "$idle 名建筑工人空闲 · 可升 ${first.name} ${first.levelText}$ageSuffix"
        }
        ReminderScheduler.ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("建筑工人空闲")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_LAST_IDLE, key).apply()
        }
    }

    private const val PREFS_NAME = "coc_plus_idle"
    private const val KEY_LAST_IDLE = "last_idle_key"
    private const val NOTIFICATION_ID = 0x1D1E
    private const val REQUEST_OPEN = 0x1D1F
}
