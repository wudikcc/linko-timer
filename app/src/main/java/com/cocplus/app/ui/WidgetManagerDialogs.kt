package com.cocplus.app.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.design.Design
import com.cocplus.app.widget.BuilderBoardWidget
import com.cocplus.app.widget.NextCompletionWidget

class WidgetManagerDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val toast: ToastHost,
    private val host: DialogHost,
) {

    fun openManager() {
        if (host.isShowing()) return
        val (dialog, root) = host.createDialog("桌面组件", "长按桌面空白处也能添加；这里可以一键请求系统放置。")

        root.addView(
            widgetCard(
                title = "下一个完成",
                subtitle = "显示最近一次完工时间，以及已完成待收的项数。",
                icon = "clock",
                component = NextCompletionWidget::class.java,
            ),
        )
        root.addView(
            widgetCard(
                title = "工人看板",
                subtitle = "按完成时间列出 4 项升级，适合放大在桌面左侧。",
                icon = "list",
                component = BuilderBoardWidget::class.java,
            ),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 12f)
            },
        )

        val accountCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(activity, 16f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 13f), Design.dp(activity, 14f), Design.dp(activity, 13f))
            addView(Design.text(activity, "当前显示账号", 11f, Color.parseColor("#57E2EAFA"), bold = true))
            addView(
                Design.text(activity, repo.currentAccount().name, 14f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
                },
            )
            addView(
                Design.text(
                    activity,
                    "组件跟随「当前账号」显示；切换账号后会自动刷新。",
                    10f,
                    Color.parseColor("#57E2EAFA"),
                ).apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 6f), 0, 0) },
            )
        }
        root.addView(
            accountCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )

        val tip = Design.text(
            activity,
            "部分启动器不支持一键添加，会直接跳转到组件选择界面；若桌面没有反应，长按桌面 → 小组件 → 临刻。",
            10f,
            Color.parseColor("#57E2EAFA"),
        )
        root.addView(tip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 12f)
        })

        val close = Components.primaryButton(activity, "知道了", "check").apply {
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(
            close,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )
        host.show(dialog, 440f)
    }

    private fun widgetCard(title: String, subtitle: String, icon: String, component: Class<*>): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 16f)
            setPadding(Design.dp(activity, 13f), Design.dp(activity, 13f), Design.dp(activity, 13f), Design.dp(activity, 13f))
            addView(Components.iconBox(activity, icon, "gold", 34f, 18f, 11f))
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(activity, title, 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(activity, subtitle, 10.5f, Color.parseColor("#57E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 4f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = Design.dp(activity, 10f)
                    marginEnd = Design.dp(activity, 8f)
                },
            )
            addView(
                Components.secondaryButton(activity, "添加到桌面", "plus").apply {
                    minimumHeight = Design.dp(activity, 34f)
                    setOnClickListener { pin(component) }
                },
            )
        }

    @Suppress("DEPRECATION")
    private fun pin(component: Class<*>) {
        val manager = AppWidgetManager.getInstance(activity)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
            val success = manager.requestPinAppWidget(ComponentName(activity, component), null, null)
            if (success) {
                toast.show("请在桌面弹窗中确认放置")
                return
            }
        }
        toast.show("当前启动器不支持一键添加，请长按桌面 → 小组件 → 临刻")
    }
}
