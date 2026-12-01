package com.cocplus.app.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cocplus.app.R
import com.cocplus.app.data.AppAccount
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.GROUP_BUILDING
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.VillageSnapshotCodec
import java.util.Calendar

class TaskDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val toast: ToastHost,
    private val host: DialogHost,
) {
    fun openTask() {
        if (host.isShowing()) return
        val (dialog, root) = host.createDialog("新增计时", "任务将保存到当前游戏账号，并同步到手机和平板。")
        val name = EditText(activity).apply {
            hint = "例如：大本营 · 升级至 16 级"
            maxLines = 1
            filters = arrayOf(InputFilter.LengthFilter(50))
            setTextColor(Color.parseColor("#FFEEF2FB"))
            setHintTextColor(Color.parseColor("#57E2EAFA"))
            textSize = 12f
            background = Components.inputBackground(activity)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
        }
        root.addView(Components.formField(activity, "任务名称", name))

        val groupSelect = CustomSelect(
            activity,
            arrayOf("建筑和英雄", "军队升级"),
            arrayOf(GROUP_BUILDING, "army"),
            GROUP_BUILDING,
            onSelected = {},
        )
        root.addView(
            Components.formField(activity, "任务分组", groupSelect.view).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, Design.dp(activity, 14f))
            },
        )

        val defaultEnd = System.currentTimeMillis() + 60 * 60 * 1000L
        var endAt = defaultEnd
        val endField = TextView(activity).apply {
            text = Design.dateTimeField(endAt)
            setTextColor(Color.parseColor("#FFEEF2FB"))
            textSize = 12f
            background = Components.inputBackground(activity)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
            isClickable = true
            Design.focusable(this)
        }
        endField.setOnClickListener { pickDateTime(endField) { endAt = it } }
        root.addView(
            Components.formField(activity, "完成时间", endField).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, Design.dp(activity, 14f))
            },
        )

        val error = errorText()
        root.addView(error)
        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cancel = Components.secondaryButton(activity, "取消")
        val save = Components.primaryButton(activity, "保存计时", "check")
        val gap = View(activity)
        gap.layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 9f), 1)
        actions.addView(cancel)
        actions.addView(gap)
        actions.addView(save)
        cancel.setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            val taskName = name.text.toString().trim()
            when {
                taskName.isEmpty() -> {
                    error.text = "请输入任务名称。"
                    name.requestFocus()
                }
                endAt <= System.currentTimeMillis() -> {
                    error.text = "请选择晚于当前时间的完成时间。"
                    endField.requestFocus()
                }
                else -> {
                    val task = repo.addTask(taskName, groupSelect.selectedValue, endAt)
                    ReminderSync.sync(activity, task, repo.state)
                    dialog.dismiss()
                    toast.show("已新增计时：$taskName")
                }
            }
        }
        root.addView(
            actions,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 20f)
            },
        )
        host.show(dialog, 440f)
        name.requestFocus()
    }

    private fun pickDateTime(field: TextView, onPicked: (Long) -> Unit) {
        val pickerContext = ContextThemeWrapper(activity, R.style.Theme_LinkoPicker)
        val now = Calendar.getInstance()
        val initial = Calendar.getInstance().apply { timeInMillis = parseField(field) }
        DatePickerDialog(
            pickerContext,
            { _, year, month, day ->
                val chosen = Calendar.getInstance().apply {
                    set(year, month, day, initial.get(Calendar.HOUR_OF_DAY), initial.get(Calendar.MINUTE), 0)
                }
                TimePickerDialog(
                    pickerContext,
                    { _, hour, minute ->
                        chosen.set(Calendar.HOUR_OF_DAY, hour)
                        chosen.set(Calendar.MINUTE, minute)
                        chosen.set(Calendar.SECOND, 0)
                        field.text = Design.dateTimeField(chosen.timeInMillis)
                        onPicked(chosen.timeInMillis)
                    },
                    chosen.get(Calendar.HOUR_OF_DAY),
                    chosen.get(Calendar.MINUTE),
                    true,
                ).show()
            },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH),
        ).apply {
            datePicker.minDate = now.timeInMillis
        }.show()
    }

    private fun parseField(field: TextView): Long = runCatching {
        val parts = field.text.toString().split(" ", "-", ":")
        Calendar.getInstance().apply {
            set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), 0)
        }.timeInMillis
    }.getOrDefault(System.currentTimeMillis() + 60 * 60 * 1000L)

    private fun errorText(): TextView = Design.text(activity, "", 11f, Color.parseColor("#FFFF9B9B")).apply {
        minimumHeight = Design.dp(activity, 18f)
        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, Design.dp(activity, 8f))
    }
}
