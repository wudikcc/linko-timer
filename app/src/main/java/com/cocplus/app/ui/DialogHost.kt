package com.cocplus.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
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
     * @param adaptiveHeight 与 [stickyHeader] / [footer] 搭配使用：弹窗高度随内容自适应，但最高不超过屏幕约 82%；
     *                       超出时只有中间的正文区域滚动。此时 [show] 不要再传 heightFraction。
     */
    fun createDialog(
        title: String,
        subtitle: String,
        widthDp: Float = 440f,
        headerExtra: View? = null,
        dense: Boolean = false,
        footer: ((Dialog) -> View?)? = null,
        stickyHeader: Boolean = false,
        adaptiveHeight: Boolean = false,
    ): Pair<Dialog, LinearLayout> {
        val dialog = Dialog(activity, R.style.Theme_LinkoDialog)
        // 浮窗在 WRAP_CONTENT 高度下不会自动按屏幕封顶，列表类弹窗内容多时会溢出屏幕；
        // 这里统一限制正文最大高度，超出部分在弹窗内部滚动。
        val body = BoundedScrollView(activity).apply {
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
            // 有固定头/底时：外层负责圆角背景与纵向排布，ScrollView 只占中间区域。
            // 固定高度模式由内部权重占满剩余空间；自适应模式则由容器按实际高度计算正文上限。
            val container = if (adaptiveHeight) {
                val maxTotalHeight = (activity.resources.displayMetrics.heightPixels * 0.82f).toInt()
                AdaptiveDialogContainer(activity, maxTotalHeight).apply {
                    setBackgroundResource(R.drawable.bg_dialog)
                }
            } else {
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_dialog)
                }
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
                if (adaptiveHeight) {
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                } else {
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                },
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

/** 高度不超过屏幕约 82% 的 ScrollView：窗口按内容自适应，但内容再长也不会撑出屏幕。 */
internal class BoundedScrollView(context: Context) : ScrollView(context) {
    var maxHeight = (context.resources.displayMetrics.heightPixels * 0.82f).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val size = MeasureSpec.getSize(heightMeasureSpec)
        val boundedSpec = if (mode == MeasureSpec.EXACTLY) {
            heightMeasureSpec
        } else {
            val limit = if (mode != MeasureSpec.UNSPECIFIED && size > 0) minOf(size, maxHeight) else maxHeight
            MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST)
        }
        super.onMeasure(widthMeasureSpec, boundedSpec)
    }
}

/**
 * 头尾固定的自适应容器：先测出顶部标题与底部操作区占用的高度，
 * 再把剩余空间作为中间滚动正文的最大高度，使弹窗总高不超过屏幕约 82%。
 */
private class AdaptiveDialogContainer(
    context: Context,
    private val maxTotalHeight: Int,
) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var fixedHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child is BoundedScrollView) continue
            val lp = child.layoutParams as? LayoutParams ?: continue
            measureChildWithMargins(
                child,
                widthMeasureSpec,
                0,
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                0,
            )
            fixedHeight += child.measuredHeight + lp.topMargin + lp.bottomMargin
        }
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child is BoundedScrollView) {
                // 键盘弹出等场景下系统可能只给到更小的可用高度，取两者中的较小值。
                val available = when (MeasureSpec.getMode(heightMeasureSpec)) {
                    MeasureSpec.UNSPECIFIED -> maxTotalHeight
                    else -> minOf(maxTotalHeight, MeasureSpec.getSize(heightMeasureSpec))
                }
                child.maxHeight = (available - fixedHeight).coerceAtLeast(Design.dp(context, 140f))
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
