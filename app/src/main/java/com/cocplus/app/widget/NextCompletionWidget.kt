package com.cocplus.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.cocplus.app.MainActivity
import com.cocplus.app.R
import com.cocplus.app.data.AppState
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.AppTask
import com.cocplus.app.design.Design

class NextCompletionWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in REFRESH_ACTIONS) refreshAll(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        updateWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onDisabled(context: Context) {
        cancelRefreshAlarm(context)
    }

    private fun refreshAll(context: Context) {
        updateWidgets(context, AppWidgetManager.getInstance(context), widgetIds(context))
    }

    private fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) {
            cancelRefreshAlarm(context)
            return
        }
        val repo = runCatching { AppStateRepository.get(context) }.getOrNull() ?: return
        val exportedAt = runCatching { repo.villageSnapshot?.exportedAtMillis }.getOrNull()
        val data = runCatching {
            buildData(context, repo.state, exportedAt, System.currentTimeMillis())
        }.getOrNull() ?: return
        ids.forEach { id ->
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
            // 大布局需要约 90dp 高，只有用户把组件拉到两行以上时才切换；
            // 单纯拉宽（例如 4×1）仍用紧凑布局，避免内容被裁掉。
            val expanded = options != null &&
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) >= 100
            val views = buildViews(context, expanded, data)
            runCatching { manager.updateAppWidget(id, views) }
        }
        scheduleRefreshAlarm(context, repo.state)
    }

    private fun widgetIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, NextCompletionWidget::class.java))

    private fun buildViews(context: Context, expanded: Boolean, data: WidgetData): RemoteViews {
        val layout = if (expanded) {
            R.layout.widget_next_completion_expanded
        } else {
            R.layout.widget_next_completion
        }
        return RemoteViews(context.packageName, layout).apply {
            setOnClickPendingIntent(R.id.widget_root, openPendingIntent(context, data.openImport))
            setImageViewResource(R.id.widget_state_dot, data.dotRes)
            setTextViewText(R.id.widget_primary, data.primary)
            setTextColor(R.id.widget_primary, data.primaryColor)
            setTextViewText(R.id.widget_secondary, data.secondary)
            setTextViewText(R.id.widget_badge, data.badge)
            setTextColor(R.id.widget_badge, data.badgeColor)
            setViewVisibility(R.id.widget_badge, if (data.badge.isEmpty()) View.GONE else View.VISIBLE)
            setViewVisibility(R.id.widget_countdown, if (data.showCountdown) View.VISIBLE else View.GONE)
            if (data.showCountdown) {
                setChronometer(
                    R.id.widget_countdown,
                    SystemClock.elapsedRealtime() + data.remainingMillis,
                    context.getString(R.string.widget_countdown_format),
                    true,
                )
            }
            if (expanded) {
                setTextViewText(R.id.widget_label, data.label)
                setTextViewText(R.id.widget_freshness, data.freshness)
                setViewVisibility(R.id.widget_progress, if (data.showProgress) View.VISIBLE else View.GONE)
                setProgressBar(R.id.widget_progress, 1000, data.progress, false)
            }
        }
    }

    private fun buildData(
        context: Context,
        state: AppState,
        exportedAt: Long?,
        now: Long,
    ): WidgetData {
        val account = state.currentAccount
        val pending = account.tasks.filter { it.endAtMillis <= now }
        val next = account.tasks.filter { it.endAtMillis > now }.minByOrNull { it.endAtMillis }
        val freshness = exportedAt?.let {
            context.getString(R.string.widget_freshness, formatAge(context, now - it))
        } ?: context.getString(R.string.widget_no_snapshot)
        val muted = context.getColor(R.color.muted)
        val rose = context.getColor(R.color.rose)

        if (pending.isNotEmpty()) {
            val earliest = pending.minOf { it.endAtMillis }
            val upcoming = next?.let {
                context.getString(R.string.widget_next_suffix, Design.formatEnd(it.endAtMillis))
            }.orEmpty()
            return WidgetData(
                label = context.getString(R.string.widget_pending_label, account.name),
                primary = context.getString(R.string.widget_pending_primary, pending.size),
                secondary = context.getString(
                    R.string.widget_pending_secondary,
                    Design.formatEnd(earliest),
                    upcoming,
                ),
                badge = context.getString(R.string.widget_pending_badge, pending.size),
                badgeColor = rose,
                primaryColor = rose,
                dotRes = R.drawable.widget_bar_rose,
                showProgress = true,
                progress = 1000,
                freshness = freshness,
            )
        }

        if (next != null) {
            val durationMillis = next.durationSeconds * 1000L
            val progress = if (durationMillis > 0) {
                val elapsed = now - (next.endAtMillis - durationMillis)
                ((elapsed.toDouble() / durationMillis.toDouble()) * 1000).toInt().coerceIn(0, 1000)
            } else {
                0
            }
            val level = if (next.level > 0) {
                context.getString(R.string.widget_level_prefix, next.level, next.level + 1)
            } else {
                ""
            }
            return WidgetData(
                label = context.getString(R.string.widget_upcoming_label, account.name),
                primary = displayName(context, next),
                secondary = level + Design.formatEnd(next.endAtMillis),
                badge = Design.formatEnd(next.endAtMillis),
                badgeColor = context.getColor(R.color.gold),
                primaryColor = context.getColor(R.color.on_surface),
                dotRes = R.drawable.widget_bar_gold,
                remainingMillis = next.endAtMillis - now,
                showCountdown = true,
                showProgress = durationMillis > 0,
                progress = progress,
                freshness = freshness,
            )
        }

        return WidgetData(
            label = context.getString(R.string.widget_empty_label, account.name),
            primary = context.getString(R.string.widget_empty_primary),
            secondary = context.getString(R.string.widget_empty_secondary),
            badge = "",
            badgeColor = muted,
            primaryColor = context.getColor(R.color.gold),
            dotRes = R.drawable.widget_bar_dim,
            freshness = freshness,
            openImport = true,
        )
    }

    private fun displayName(context: Context, task: AppTask): String = task.name
        .replace(Regex("""\s*·\s*Lv\.\d+"""), "")
        .replace(Regex("""\s*·\s*学徒持续指派"""), "")
        .trim()
        .ifBlank { context.getString(R.string.widget_name_untitled) }

    private fun formatAge(context: Context, millis: Long): String {
        val minutes = (millis / 60_000L).coerceAtLeast(0L)
        return when {
            minutes < 1L -> context.getString(R.string.widget_age_now)
            minutes < 60L -> context.getString(R.string.widget_age_minutes, minutes)
            minutes < 1_440L -> context.getString(R.string.widget_age_hours, minutes / 60L)
            else -> context.getString(R.string.widget_age_days, minutes / 1_440L)
        }
    }

    private fun openPendingIntent(context: Context, openImport: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_IMPORT, openImport)
        val requestCode = if (openImport) REQUEST_OPEN_IMPORT else REQUEST_OPEN_APP
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 在下一个计时归零时准时切换成「待收」状态；系统 30 分钟周期刷新作为兜底。 */
    private fun scheduleRefreshAlarm(context: Context, state: AppState) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = refreshPendingIntent(context)
        alarm.cancel(pending)
        val now = System.currentTimeMillis()
        val next = state.currentAccount.tasks
            .map { it.endAtMillis }
            .filter { it > now }
            .minOrNull() ?: return
        val triggerAt = next + 1_000L
        val scheduled = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarm.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }.isSuccess
        if (!scheduled) runCatching { alarm.set(AlarmManager.RTC_WAKEUP, triggerAt, pending) }
    }

    private fun cancelRefreshAlarm(context: Context) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .cancel(refreshPendingIntent(context))
    }

    private fun refreshPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_REFRESH,
            Intent(context, NextCompletionWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private data class WidgetData(
        val label: String,
        val primary: String,
        val secondary: String,
        val badge: String,
        val badgeColor: Int,
        val primaryColor: Int,
        val dotRes: Int,
        val freshness: String,
        val remainingMillis: Long = 0L,
        val showCountdown: Boolean = false,
        val showProgress: Boolean = false,
        val progress: Int = 0,
        val openImport: Boolean = false,
    )

    companion object {
        const val ACTION_REFRESH = "com.cocplus.app.action.WIDGET_REFRESH"
        const val EXTRA_OPEN_IMPORT = "com.cocplus.app.extra.OPEN_IMPORT"

        private const val REQUEST_REFRESH = 0x5747
        private const val REQUEST_OPEN_APP = 0x5748
        private const val REQUEST_OPEN_IMPORT = 0x5749

        private val REFRESH_ACTIONS = setOf(
            ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AppWidgetManager.ACTION_APPWIDGET_ENABLED,
        )

        /** 供 App 内数据变更处调用，显式广播不受隐式广播限制。 */
        fun requestRefresh(context: Context) {
            context.applicationContext.sendBroadcast(
                Intent(context, NextCompletionWidget::class.java).setAction(ACTION_REFRESH),
            )
        }
    }
}
