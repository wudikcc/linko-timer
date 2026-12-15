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
     */
    fun createDialog(
        title: String,
        subtitle: String,
        widthDp: Float = 440f,
        headerExtra: View? = null,
        dense: Boolean = false,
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
                Design.dp(activity, if (dense) 18f else 24f),
                Design.dp(activity, 24f),
                Design.dp(activity, 24f),
            )
        }
        // 标题行 = 标题 + 徽章 + 关闭按钮：给标题留出剩余宽度，长名字省略而不是挤掉关闭按钮。
        val titleMaxWidthDp = if (headerExtra != null) {
            (widthDp - 48f - 46f - 126f).coerceAtLeast(72f)
        } else null
        root.addView(
            Components.dialogHeader(activity, title, subtitle, headerExtra, titleMaxWidthDp) { dialog.dismiss() },
        )
        val dividerGap = if (dense) 12f else 18f
        root.addView(
            View(activity).apply { setBackgroundColor(Color.parseColor("#14FFFFFF")) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                topMargin = Design.dp(activity, dividerGap)
                bottomMargin = Design.dp(activity, dividerGap)
            },
        )
        body.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.setContentView(body)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                dialog.dismiss()
                true
            } else false
        }
        return dialog to root
    }

    fun show(dialog: Dialog, widthDp: Float, onDismiss: (() -> Unit)? = null) {
        val maxWidth = activity.resources.displayMetrics.widthPixels - Design.dp(activity, 32f)
        val width = minOf(Design.dp(activity, widthDp), maxWidth)
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        activeDialog = dialog
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
            onDismiss?.invoke()
        }
        dialog.show()
    }
}
