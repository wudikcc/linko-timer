package com.cocplus.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.cocplus.app.R
import com.cocplus.app.design.Design

class CustomSelect(
    private val context: Context,
    private val labels: Array<String>,
    private val values: Array<String>,
    selectedValue: String,
    private val onSelected: (String) -> Unit,
) {
    var selectedValue: String = selectedValue
        private set

    private var expanded = false
    private val trigger = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = Design.dp(context, 41f)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(context, 12f).toFloat()
            setColor(Color.parseColor("#E6080F1A"))
            setStroke(Design.dp(context, 1f), Color.parseColor("#3DFFFFFF"))
        }
        setPadding(Design.dp(context, 12f), Design.dp(context, 10f), Design.dp(context, 12f), Design.dp(context, 10f))
        isClickable = true
        Design.focusable(this)
    }

    private val valueView = Design.text(
        context,
        labels[values.indexOf(selectedValue).coerceAtLeast(0)],
        12f,
        Color.parseColor("#FFEEF2FB"),
    ).apply {
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    private val arrow = ImageView(context).apply {
        setImageResource(R.drawable.ic_chevron)
        layoutParams = LinearLayout.LayoutParams(Design.dp(context, 17f), Design.dp(context, 17f))
        runCatching { drawable.setTint(Color.parseColor("#FFB8C7DC")) }
    }

    private val options = mutableListOf<LinearLayout>()
    private var popup: PopupWindow? = null

    val view: View
        get() = trigger

    init {
        trigger.addView(valueView)
        trigger.addView(arrow)
        trigger.setOnClickListener {
            if (expanded) dismiss() else show()
        }
        trigger.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_UP)) {
                show()
                true
            } else false
        }
        trigger.setOnTouchListener { v, event ->
            if (event.action == MotionEvent.ACTION_DOWN && !v.isFocused) v.requestFocus()
            false
        }
    }

    fun setSelectedValue(value: String, notify: Boolean = false) {
        if (value !in values) return
        selectedValue = value
        val index = values.indexOf(value)
        valueView.text = labels[index]
        options.forEachIndexed { i, option ->
            val selected = i == index
            option.background = optionBackground(selected)
            option.findViewById<ImageView>(R.id.custom_option_check).alpha = if (selected) 1f else 0f
            option.findViewById<TextView>(R.id.custom_option_label).setTextColor(
                Color.parseColor(if (selected) "#FFFFD18D" else "#FFDCE6F5")
            )
            option.isSelected = selected
        }
        if (notify) onSelected(value)
    }

    fun dismiss() {
        if (!expanded) return
        popup?.dismiss()
        popup = null
        expanded = false
        arrow.rotation = 0f
        trigger.requestFocus()
    }

    private fun show() {
        if (expanded) return
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 14f).toFloat()
                setColors(
                    intArrayOf(
                        Color.parseColor("#FF1B2230"),
                        Color.parseColor("#FF0A0F1A"),
                        Color.parseColor("#FF080D15"),
                    ),
                )
                orientation = GradientDrawable.Orientation.TL_BR
                setStroke(Design.dp(context, 1f), Color.parseColor("#66FFC46B"))
            }
            setPadding(Design.dp(context, 6f), Design.dp(context, 6f), Design.dp(context, 6f), Design.dp(context, 6f))
            elevation = Design.dp(context, 16f).toFloat()
        }
        options.clear()
        labels.forEachIndexed { index, label ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = Design.dp(context, 37f)
                setPadding(Design.dp(context, 10f), Design.dp(context, 8f), Design.dp(context, 10f), Design.dp(context, 8f))
                isClickable = true
                Design.focusable(this)
                background = optionBackground(values[index] == selectedValue)
            }
            val labelView = Design.text(
                context,
                label,
                12f,
                Color.parseColor(if (values[index] == selectedValue) "#FFFFD18D" else "#FFDCE6F5"),
            ).apply {
                id = R.id.custom_option_label
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val check = ImageView(context).apply {
                id = R.id.custom_option_check
                setImageResource(R.drawable.ic_check)
                layoutParams = LinearLayout.LayoutParams(Design.dp(context, 15f), Design.dp(context, 15f))
                alpha = if (values[index] == selectedValue) 1f else 0f
                runCatching { drawable.setTint(Color.parseColor("#FFFFD18D")) }
            }
            row.addView(labelView)
            row.addView(check)
            row.setOnClickListener { choose(index) }
            row.setOnKeyListener { v, keyCode, event ->
                if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (keyCode) {
                    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE -> {
                        choose(index)
                        true
                    }
                    KeyEvent.KEYCODE_ESCAPE -> {
                        dismiss()
                        true
                    }
                    KeyEvent.KEYCODE_TAB -> {
                        dismiss()
                        false
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        options[(index + 1) % options.size].requestFocus()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        options[(index - 1 + options.size) % options.size].requestFocus()
                        true
                    }
                    KeyEvent.KEYCODE_MOVE_HOME -> {
                        options.first().requestFocus()
                        true
                    }
                    KeyEvent.KEYCODE_MOVE_END -> {
                        options.last().requestFocus()
                        true
                    }
                    else -> {
                        @Suppress("UNUSED_VARIABLE")
                        val consumed = v.performClick()
                        false
                    }
                }
            }
            list.addView(row)
            options.add(row)
        }

        // 选项较多（例如建筑工人 2–6 名）且浮层靠近屏幕底部时，窗口会被裁掉导致最后几项点不到：
        // 套一层滚动容器，并按上下可用空间限制高度，必要时改为向上弹出。
        val contentHeight = Design.dp(context, 37f) * labels.size + Design.dp(context, 12f)
        val location = IntArray(2)
        trigger.getLocationOnScreen(location)
        val screenHeight = context.resources.displayMetrics.heightPixels
        val spaceBelow = screenHeight - (location[1] + trigger.height) - Design.dp(context, 12f)
        val spaceAbove = location[1] - Design.dp(context, 12f)
        val minHeight = Design.dp(context, 120f)
        val showAbove = spaceBelow < Design.dp(context, 160f) && spaceAbove > spaceBelow
        val available = (if (showAbove) spaceAbove else spaceBelow).coerceAtLeast(minHeight)
        val popupHeight = contentHeight.coerceAtMost(available)

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(
                list,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }

        popup = PopupWindow(scroll, trigger.width, popupHeight, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            animationStyle = android.R.style.Animation_Dialog
            setOnDismissListener {
                expanded = false
                arrow.rotation = 0f
            }
        }
        expanded = true
        arrow.animate().rotation(180f).setDuration(200).start()
        val offsetY = if (showAbove) -(trigger.height + popupHeight + Design.dp(context, 7f)) else Design.dp(context, 7f)
        popup?.showAsDropDown(trigger, 0, offsetY)
        list.post {
            val index = values.indexOf(selectedValue).coerceAtLeast(0)
            options[index].requestFocus()
        }
    }

    private fun choose(index: Int) {
        setSelectedValue(values[index], true)
        dismiss()
    }

    private fun optionBackground(selected: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = Design.dp(context, 9f).toFloat()
        setColor(if (selected) Color.parseColor("#24FFC46B") else Color.TRANSPARENT)
    }
}
