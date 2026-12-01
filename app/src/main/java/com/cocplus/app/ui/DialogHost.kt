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

    fun createDialog(title: String, subtitle: String, widthDp: Float = 440f): Pair<Dialog, LinearLayout> {
        val dialog = Dialog(activity, R.style.Theme_LinkoDialog)
        val body = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            setBackgroundResource(R.drawable.bg_dialog)
        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(activity, 24f), Design.dp(activity, 24f), Design.dp(activity, 24f), Design.dp(activity, 24f))
        }
        root.addView(Components.dialogHeader(activity, title, subtitle) { dialog.dismiss() })
        root.addView(
            View(activity).apply { setBackgroundColor(Color.parseColor("#14FFFFFF")) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                topMargin = Design.dp(activity, 18f)
                bottomMargin = Design.dp(activity, 18f)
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

    fun show(dialog: Dialog, widthDp: Float) {
        val maxWidth = activity.resources.displayMetrics.widthPixels - Design.dp(activity, 32f)
        val width = minOf(Design.dp(activity, widthDp), maxWidth)
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        activeDialog = dialog
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
        }
        dialog.show()
    }
}
