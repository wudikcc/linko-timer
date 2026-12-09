package com.cocplus.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.cocplus.app.MainActivity
import com.cocplus.app.R
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.design.Design

/**
 * 工人看板：一次显示当前账号最先完成的 4 项升级，适合放在桌面占地更大的位置。
 * 每次数据变更由 [NextCompletionWidget.requestRefresh] 广播刷新，这里只负责渲染。
 */
class BuilderBoardWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in REFRESH_ACTIONS) updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context, manager, ids)
    }

    private fun updateAll(context: Context) {
        update(context, AppWidgetManager.getInstance(context), ids(context))
    }

    private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val repo = runCatching { AppStateRepository.get(context) }.getOrNull() ?: return
        val account = repo.state.currentAccount
        val now = System.currentTimeMillis()
        val pending = account.tasks.filter { it.endAtMillis > now }.sortedBy { it.endAtMillis }.take(4)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_builder_board)
            views.setTextViewText(R.id.board_title, context.getString(R.string.widget_board_title, account.name))
            views.setOnClickPendingIntent(R.id.board_root, openApp(context))
            val rows = listOf(
                R.id.row1_name to R.id.row1_time,
                R.id.row2_name to R.id.row2_time,
                R.id.row3_name to R.id.row3_time,
                R.id.row4_name to R.id.row4_time,
            )
            rows.forEachIndexed { index, (nameId, timeId) ->
                val task = pending.getOrNull(index)
                if (task == null) {
                    views.setViewVisibility(nameId, View.GONE)
                    views.setViewVisibility(timeId, View.GONE)
                } else {
                    views.setViewVisibility(nameId, View.VISIBLE)
                    views.setViewVisibility(timeId, View.VISIBLE)
                    views.setTextViewText(nameId, displayName(task.name))
                    views.setTextViewText(timeId, Design.formatEnd(task.endAtMillis))
                }
            }
            views.setViewVisibility(R.id.board_empty, if (pending.isEmpty()) View.VISIBLE else View.GONE)
            runCatching { manager.updateAppWidget(id, views) }
        }
    }

    private fun displayName(name: String): String = name
        .replace(Regex("""\s*·\s*Lv\.\d+"""), "")
        .replace(Regex("""\s*·\s*学徒持续指派"""), "")
        .trim()

    private fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, BuilderBoardWidget::class.java))

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_OPEN = 0x4242

        val REFRESH_ACTIONS = setOf(
            NextCompletionWidget.ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AppWidgetManager.ACTION_APPWIDGET_ENABLED,
        )
    }
}
