package com.cocplus.app.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.cocplus.app.R
import com.cocplus.app.design.Design

class DialogHost(private val activity: Activity) {
    private var activeDialog: Dialog? = null

    fun isShowing(): Boolean = activeDialog?.isShowing == true

    /**
     * @param headerExtra 放在标题行右端的附加内容（如等级徽章），与标题垂直居中。
     * @param dense 头部更紧凑：上内边距与标题下方分隔线的上下留白各收窄，用于信息量大的详情弹窗。
     * @param footer 固定在弹窗底部的操作区（如按钮行），不随内容滚动；
     *               与 [show] 的 heightFraction 搭配使用，中间内容区自动占满剩余高度并滚动。
     * @param stickyHeader 标题区固定在弹窗顶部、使用紧凑样式，不随正文滚动；同样需要配合 [show] 的 heightFraction。
     */
    fun createDialog(
        title: String,
        subtitle: String,
        widthDp: Float = 440f,
        headerExtra: View? = null,
        dense: Boolean = false,
        footer: ((Dialog) -> View?)? = null,
        stickyHeader: Boolean = false,
    ): Pair<Dialog, LinearLayout> {
        val dialog = Dialog(activity, R.style.Theme_LinkoDialog)
        val body = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            setBackgroundResource(R.drawable.bg_dialog)
        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(activity, 24f),
                Design.dp(activity, if (stickyHeader) 0f else if (dense) 18f else 24f),
                Design.dp(activity, 24f),
                Design.dp(activity, 24f),
            )
        }
        // 标题行 = 标题 + 徽章 + 关闭按钮：给标题留出剩余宽度，长名字省略而不是挤掉关闭按钮。
        val titleMaxWidthDp = if (headerExtra != null) {
            (widthDp - 48f - 46f - 126f).coerceAtLeast(72f)
        } else null
        val headerView = Components.dialogHeader(
            activity,
            title,
            subtitle,
            headerExtra,
            titleMaxWidthDp,
            compact = stickyHeader,
        ) { dialog.dismiss() }
        val dividerView = View(activity).apply { setBackgroundColor(Color.parseColor("#14FFFFFF")) }
        var fixedHeader: View? = null
        if (stickyHeader) {
            // 紧凑标题栏固定在顶部：上留白、标题、副标题、细分隔线，下面的 ScrollView 独立滚动。
            fixedHeader = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    Design.dp(activity, 24f),
                    Design.dp(activity, 12f),
                    Design.dp(activity, 24f),
                    0,
                )
                addView(
                    headerView,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )
                addView(
                    dividerView,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Design.dp(activity, 1f)).apply {
                        topMargin = Design.dp(activity, 6f)
                        bottomMargin = Design.dp(activity, 8f)
                    },
                )
            }
        } else {
            root.addView(headerView)
            val dividerGap = if (dense) 12f else 18f
            root.addView(
                dividerView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                    topMargin = Design.dp(activity, dividerGap)
                    bottomMargin = Design.dp(activity, dividerGap)
                },
            )
        }
        body.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val footerView = footer?.invoke(dialog)
        if (footerView != null || stickyHeader) {
            // 有固定头/底时：外层负责圆角背景与纵向排布，ScrollView 只占中间剩余高度。
            val container = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_dialog)
            }
            body.background = null
            if (fixedHeader != null) {
                container.addView(
                    fixedHeader,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            }
            container.addView(
                body,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )
            if (footerView != null) {
                container.addView(
                    footerView,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            }
            dialog.setContentView(container)
        } else {
            dialog.setContentView(body)
        }
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                dialog.dismiss()
                true
            } else false
        }
        return dialog to root
    }

    /**
     * @param heightFraction 非空时把弹窗高度限制为屏幕高度的该比例，内容超出后在弹窗内部滚动；
     *                       为空时按内容自适应高度（受系统最大高度限制）。
     */
    fun show(
        dialog: Dialog,
        widthDp: Float,
        heightFraction: Float? = null,
        onDismiss: (() -> Unit)? = null,
    ) {
        val metrics = activity.resources.displayMetrics
        val maxWidth = metrics.widthPixels - Design.dp(activity, 32f)
        val width = minOf(Design.dp(activity, widthDp), maxWidth)
        val height = heightFraction?.let { (metrics.heightPixels * it).toInt() } ?: ViewGroup.LayoutParams.WRAP_CONTENT
        dialog.window?.setLayout(width, height)
        activeDialog = dialog
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
            onDismiss?.invoke()
        }
        dialog.show()
    }
}
