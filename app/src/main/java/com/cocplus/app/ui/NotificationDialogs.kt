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

class NotificationDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val toast: ToastHost,
    private val host: DialogHost,
) {
    fun openSettings() {
        if (host.isShowing()) return
        val (dialog, root) = host.createDialog("通知与提醒", "控制任务完成时的系统通知。")
        root.addView(buildNotificationsView())
        host.show(dialog, 440f)
    }

    fun buildNotificationsView(): View {
        val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun sectionCard(title: String, iconName: String): LinearLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(activity, 18f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f))
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(Components.iconBox(activity, iconName, "gold", 30f, 16f, 10f))
                    addView(
                        Components.groupTitle(activity, title),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            leftMargin = Design.dp(activity, 10f)
                        },
                    )
                },
            )
        }

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 16f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f))
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(activity, "系统通知", 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(activity, "系统通知权限已授权", 11f, Color.parseColor("#57E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            val switch = PillSwitch(activity)
            switch.setCheckedSilently(repo.state.notifications)
            switch.addOnCheckedChangeListener {
                repo.update { notifications = it }
                ReminderSync.rescheduleAll(activity, repo.state)
                toast.show("系统通知已${if (it) "开启" else "关闭"}")
            }
            addView(switch)
        }
        root.addView(row)

        val exactOn = com.cocplus.reminder.ReminderScheduler.canScheduleExact(activity)
        val exactRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 16f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 12f), Design.dp(activity, 14f), Design.dp(activity, 12f))
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(activity, "精确提醒", 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(
                            activity,
                            if (exactOn) {
                                "由系统在到点瞬间唤醒，平时不后台运行、无常驻通知"
                            } else {
                                "未授权 · 提醒可能延迟，点此前往系统设置开启"
                            },
                            11f,
                            Color.parseColor("#57E2EAFA"),
                        ).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            if (!exactOn) {
                setOnClickListener {
                    com.cocplus.reminder.ReminderScheduler.requestExactAlarmPermission(activity)
                }
            }
        }
        root.addView(
            exactRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 10f)
            },
        )

        val leadCard = sectionCard("统一提醒时间", "clock")
        root.addView(
            leadCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )
        val select = CustomSelect(
            activity,
            Design.leadOptions(),
            Design.leadValues(),
            repo.state.reminderLead.toString(),
            onSelected = { value ->
                repo.update { reminderLead = value.toInt() }
                ReminderSync.rescheduleAll(activity, repo.state)
                toast.show("已设置为${Design.leadText(repo.state)}")
            },
        )
        leadCard.addView(
            Components.formField(activity, "所有已开启提醒的任务", select.view),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 12f)
            },
        )

        val quietCard = sectionCard("免打扰时间段", "bell")
        root.addView(
            quietCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )
        val quietSwitch = PillSwitch(activity).apply {
            contentDescription = "免打扰时间段"
            setCheckedSilently(repo.state.quietHoursEnabled)
        }
        val quietRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(activity, "免打扰", 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(activity, "时段内提醒直接跳过，不补发", 11f, Color.parseColor("#57E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(quietSwitch)
        }
        quietCard.addView(
            quietRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 12f)
            },
        )

        fun quietTimeField(minutes: Int): TextView = TextView(activity).apply {
            text = timeText(minutes)
            setTextColor(Color.parseColor("#FFEEF2FB"))
            textSize = 12f
            gravity = Gravity.CENTER_VERTICAL
            background = Components.inputBackground(activity)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
            isClickable = true
            Design.focusable(this)
        }
        val startField = quietTimeField(repo.state.quietHoursStartMinutes)
        val endField = quietTimeField(repo.state.quietHoursEndMinutes)
        val quietTimeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                Components.formField(activity, "开始时间", startField),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(
                Components.formField(activity, "结束时间", endField),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = Design.dp(activity, 12f)
                },
            )
        }
        quietCard.addView(
            quietTimeRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 14f)
            },
        )
        quietCard.addView(
            Design.text(activity, "开始与结束时间相同时，免打扰不生效。", 10.5f, Color.parseColor("#57E2EAFA")),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 8f)
            },
        )

        fun renderQuietHours() {
            val enabled = repo.state.quietHoursEnabled
            startField.isEnabled = enabled
            endField.isEnabled = enabled
            quietTimeRow.alpha = if (enabled) 1f else 0.45f
        }
        startField.setOnClickListener {
            pickTime(repo.state.quietHoursStartMinutes) { minutes ->
                repo.update { quietHoursStartMinutes = minutes }
                startField.text = timeText(minutes)
                ReminderSync.syncQuietHours(activity, repo.state)
                toast.show("免打扰开始时间已设为${timeText(minutes)}")
            }
        }
        endField.setOnClickListener {
            pickTime(repo.state.quietHoursEndMinutes) { minutes ->
                repo.update { quietHoursEndMinutes = minutes }
                endField.text = timeText(minutes)
                ReminderSync.syncQuietHours(activity, repo.state)
                toast.show("免打扰结束时间已设为${timeText(minutes)}")
            }
        }
        quietSwitch.addOnCheckedChangeListener {
            repo.update { quietHoursEnabled = it }
            ReminderSync.syncQuietHours(activity, repo.state)
            renderQuietHours()
            toast.show("免打扰已${if (it) "开启" else "关闭"}")
        }
        renderQuietHours()

        val workerCard = sectionCard("工人与空闲提醒", "user")
        root.addView(
            workerCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )
        // 游戏内建筑工人为 2 名起步、最多 6 名（含第 6 工人）。
        val countLabels = (2..6).map { "$it 名" }.toTypedArray()
        val countValues = (2..6).map(Int::toString).toTypedArray()
        val countSelect = CustomSelect(
            activity,
            countLabels,
            countValues,
            repo.state.builderCount.toString(),
            onSelected = { value ->
                repo.update { builderCount = value.toInt() }
                toast.show("已设为 ${value} 名建筑工人")
            },
        )
        workerCard.addView(
            Components.formField(activity, "建筑工人数量（含第 6 工人）", countSelect.view),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 12f)
            },
        )
        val idleRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Design.dp(activity, 4f), 0, 0)
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(activity, "工人空闲提醒", 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(activity, "有工人空着时每天提醒一次，并带上一条升级建议", 11f, Color.parseColor("#57E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
        }
        val idleSwitch = PillSwitch(activity).apply {
            contentDescription = "工人空闲提醒"
            setCheckedSilently(repo.state.idleReminders)
            addOnCheckedChangeListener { checked ->
                repo.update { idleReminders = checked }
                toast.show("工人空闲提醒已${if (checked) "开启" else "关闭"}")
            }
        }
        idleRow.addView(idleSwitch)
        workerCard.addView(
            idleRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 14f)
            },
        )
        workerCard.addView(
            Design.text(
                activity,
                "按计时条数估算：建筑和英雄占用工人，部队、法术占用实验室，战宠占用战宠小屋。",
                10f,
                Color.parseColor("#57E2EAFA"),
            ),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 10f)
            },
        )
        return root
    }

    private fun pickTime(initialMinutes: Int, onPicked: (Int) -> Unit) {
        val pickerContext = ContextThemeWrapper(activity, R.style.Theme_LinkoPicker)
        TimePickerDialog(
            pickerContext,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            initialMinutes / 60,
            initialMinutes % 60,
            true,
        ).show()
    }

    private fun timeText(minutes: Int): String {
        val hour = (minutes / 60).toString().padStart(2, '0')
        val minute = (minutes % 60).toString().padStart(2, '0')
        return "$hour:$minute"
    }

    private fun errorText(): TextView = Design.text(activity, "", 11f, Color.parseColor("#FFFF9B9B")).apply {
        minimumHeight = Design.dp(activity, 18f)
        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, Design.dp(activity, 8f))
    }
}
