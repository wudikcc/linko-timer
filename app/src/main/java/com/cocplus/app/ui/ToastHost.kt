package com.cocplus.app.ui

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.cocplus.app.R
import com.cocplus.app.design.Design

class ToastHost(private val activity: Activity) {

    private val handler = Handler(Looper.getMainLooper())
    private val hide = Runnable { current?.let { out(it) } }
    private var current: View? = null

    fun show(message: String) {
        handler.removeCallbacks(hide)
        current?.let { out(it, immediate = true) }
        val view = TextView(activity).apply {
            text = message
            textSize = 12f
            setTextColor(activity.resources.getColor(R.color.on_surface, null))
            background = activity.resources.getDrawable(R.drawable.bg_toast, null)
            setPadding(Design.dp(activity, 18f), Design.dp(activity, 11f), Design.dp(activity, 18f), Design.dp(activity, 11f))
            alpha = 0f
            translationY = -Design.dp(activity, 12f).toFloat()
        }
        val content = activity.window.decorView.findViewById<View>(android.R.id.content)
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = calculateTopMargin(content)
        }
        content?.let { anchor ->
            if (anchor is FrameLayout) anchor.addView(view, params) else Unit
        }
        current = view
        view.animate().alpha(1f).translationY(0f).setDuration(200).start()
        handler.postDelayed(hide, 2200L)
    }

    private fun calculateTopMargin(anchor: View?): Int {
        val insetTop = anchor?.let {
            ViewCompat.getRootWindowInsets(it)?.getInsets(WindowInsetsCompat.Type.systemBars())?.top
        } ?: 0
        return maxOf(insetTop, Design.statusBarHeight(activity)) + Design.dp(activity, 12f)
    }

    private fun out(view: View, immediate: Boolean = false) {
        if (immediate) {
            (view.parent as? FrameLayout)?.removeView(view)
            if (current == view) current = null
            return
        }
        view.animate().alpha(0f).translationY(-Design.dp(activity, 12f).toFloat()).setDuration(200).withEndAction {
            (view.parent as? FrameLayout)?.removeView(view)
            if (current == view) current = null
        }.start()
    }
}
