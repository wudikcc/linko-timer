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

class AppDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val toast: ToastHost,
    private val onStateChanged: () -> Unit = {},
) {

    private var activeDialog: Dialog? = null

    fun openAccounts() {
        if (activeDialog?.isShowing == true) return
        val (dialog, root) = createDialog("账号管理", "点击账号切换，点名称后的笔可直接改名。")
        root.addView(buildAccountsView { dialog.dismiss() })
        show(dialog, 440f)
    }

    fun openAbout() {
        if (activeDialog?.isShowing == true) return
        val (dialog, root) = createDialog(
            activity.getString(R.string.about_title),
            activity.getString(R.string.about_subtitle),
            440f,
        )
        root.addView(
            Design.text(activity, activity.getString(R.string.disclaimer_full), 11.5f, Color.parseColor("#DCE8F7")).apply {
                setLineSpacing(Design.dp(activity, 5f).toFloat(), 1f)
            },
        )
        show(dialog, 440f)
    }

    fun openUpgradeDetail(detail: UpgradeDetail) {
        if (activeDialog?.isShowing == true) return
        val (dialog, root) = createDialog(
            detail.name,
            "Lv.${detail.currentLevel} → Lv.${detail.nextLevel}",
            360f,
        )
        val status = when {
            detail.canUpgrade -> "按已校验条件可升级"
            detail.dataMissing -> "升级数据待补充"
            else -> "当前不可升级"
        }
        val statusColor = if (detail.canUpgrade) "#FF5FE3C0" else "#FFFFC46B"
        root.addView(upgradeSectionLabel("升级条件"))
        root.addView(upgradeStatusValue(status, statusColor))
        root.addView(upgradeRow("升级资源", detail.costText))
        root.addView(upgradeRow("升级时间", detail.durationText))
        root.addView(upgradeRow("大本营要求", detail.requiredHallText))
        root.addView(upgradeRow("功能建筑要求", detail.requiredBuildingsText))
        if (detail.reasons.isNotEmpty()) {
            root.addView(upgradeSectionLabel(if (detail.canUpgrade) "说明" else "原因"))
            detail.reasons.forEach {
                root.addView(upgradeBullet(it, "#FFFF9E9E"))
            }
        }
        if (detail.notes.isNotEmpty()) {
            root.addView(upgradeSectionLabel("校验范围"))
            detail.notes.forEach {
                root.addView(upgradeBullet(it, "#99E2EAFA"))
            }
        }
        show(dialog, 360f)
    }

    private fun upgradeStatusValue(status: String, color: String): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 10f, gold = true)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 10f), Design.dp(activity, 12f), Design.dp(activity, 10f))
            addView(Design.text(activity, status, 14f, Color.parseColor(color), bold = true))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Design.dp(activity, 10f) }
        }

    private fun upgradeRow(label: String, value: String): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 10f)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 10f), Design.dp(activity, 12f), Design.dp(activity, 10f))
            addView(
                Design.text(activity, label, 11f, Color.parseColor("#99E2EAFA")),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(Design.text(activity, value, 12f, Color.parseColor("#FFEEF2FB"), bold = true))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Design.dp(activity, 6f) }
        }

    private fun upgradeSectionLabel(text: String): View =
        Components.groupTitle(activity, text).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = Design.dp(activity, 10f)
                bottomMargin = Design.dp(activity, 6f)
            }
        }

    private fun upgradeBullet(text: String, color: String): View =
        Design.text(activity, "· $text", 11f, Color.parseColor(color)).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Design.dp(activity, 4f) }
        }

    fun buildAccountsView(onSwitched: () -> Unit): View {
        val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val options = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(
            Components.groupTitle(activity, "账号列表"),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = Design.dp(activity, 10f)
            },
        )
        root.addView(options)
        var activeCommit: (() -> Unit)? = null
        fun requestEdit(commit: () -> Unit) {
            activeCommit?.invoke()
            activeCommit = commit
        }
        fun renderOptions() {
            activeCommit?.invoke()
            activeCommit = null
            options.removeAllViews()
            val groupCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = Components.glass(activity, 18f)
                setPadding(Design.dp(activity, 4f), Design.dp(activity, 4f), Design.dp(activity, 4f), Design.dp(activity, 4f))
            }
            val accounts = repo.state.accounts
            accounts.forEachIndexed { index, account ->
                groupCard.addView(
                    accountOption(
                        account,
                        onSwitched = onSwitched,
                        onBeginEdit = { commit -> requestEdit(commit) },
                    ),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
                if (index < accounts.lastIndex) {
                    groupCard.addView(
                        View(activity).apply { setBackgroundColor(Color.parseColor("#12FFFFFF")) },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                            marginStart = Design.dp(activity, 12f)
                            marginEnd = Design.dp(activity, 12f)
                        },
                    )
                }
            }
            options.addView(groupCard)
        }
        renderOptions()

        val addCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(activity, 18f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f))
        }
        root.addView(
            Components.groupTitle(activity, "添加账号"),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 20f)
                bottomMargin = Design.dp(activity, 10f)
            },
        )
        root.addView(addCard)
        val input = EditText(activity).apply {
            hint = "例如：夜世界小号"
            maxLines = 1
            filters = arrayOf(InputFilter.LengthFilter(20))
            setTextColor(Color.parseColor("#FFEEF2FB"))
            setHintTextColor(Color.parseColor("#57E2EAFA"))
            textSize = 12f
            background = Components.inputBackground(activity)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
        }
        addCard.addView(
            Components.formField(activity, "账号名称", input),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 10f)
            },
        )
        val error = errorText()
        addCard.addView(error)
        val submit = Components.primaryButton(activity, "添加账号", "plus")
        submit.setOnClickListener {
            val name = input.text.toString().trim()
            if (name.isEmpty()) {
                error.text = "请输入账号名称。"
                input.requestFocus()
                return@setOnClickListener
            }
            val account = repo.addAccount(name)
            input.text?.clear()
            error.text = ""
            renderOptions()
            toast.show("已添加「${account.name}」，点击账号可切换")
        }
        addCard.addView(
            submit,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 14f)
            },
        )
        return root
    }

    private fun accountOption(
        account: AppAccount,
        onSwitched: () -> Unit,
        onBeginEdit: (commit: () -> Unit) -> Unit,
    ): View {
        val current = account.id == repo.state.currentAccountId
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(activity, 14f).toFloat()
                setColor(if (current) Color.parseColor("#17FFC46B") else Color.TRANSPARENT)
            }
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 12f), Design.dp(activity, 12f), Design.dp(activity, 12f))
            isClickable = true
            Design.focusable(this)
            addView(Components.iconBox(activity, "user", "gold", 38f, 18f, 12f))

            var editing = false
            var commitEdit: (() -> Unit)? = null
            val nameParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val inputParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            val nameText = Design.text(activity, account.name, 13f, Color.parseColor("#FFEEF2FB"), bold = true)
            val editIcon = Components.icon(activity, "edit", 13f, Color.parseColor("#FFFFC46B")).apply {
                isClickable = true
                Design.focusable(this)
                setOnLongClickListener { true }
            }
            val nameLine = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(nameText, nameParams)
                addView(
                    editIcon,
                    LinearLayout.LayoutParams(Design.dp(activity, 13f), Design.dp(activity, 13f)).apply {
                        leftMargin = Design.dp(activity, 4f)
                    },
                )
            }

            fun startInlineEdit() {
                if (editing) return
                editing = true
                val original = account.name
                val input = EditText(activity).apply {
                    setText(original)
                    setSelection(text.length)
                    hint = "账号名称"
                    maxLines = 1
                    filters = arrayOf(InputFilter.LengthFilter(20))
                    setTextColor(Color.parseColor("#FFEEF2FB"))
                    setHintTextColor(Color.parseColor("#57E2EAFA"))
                    textSize = 13f
                    background = Components.inputBackground(activity)
                    setPadding(Design.dp(activity, 6f), Design.dp(activity, 4f), Design.dp(activity, 6f), Design.dp(activity, 4f))
                    inputType = InputType.TYPE_CLASS_TEXT
                    imeOptions = EditorInfo.IME_ACTION_DONE
                    setSingleLine(true)
                    setOnLongClickListener { true }
                    setOnEditorActionListener { _, actionId, _ ->
                        if (
                            actionId == EditorInfo.IME_ACTION_DONE ||
                            actionId == EditorInfo.IME_ACTION_UNSPECIFIED ||
                            actionId == EditorInfo.IME_ACTION_GO ||
                            actionId == EditorInfo.IME_ACTION_SEND ||
                            actionId == EditorInfo.IME_ACTION_SEARCH
                        ) {
                            commitEdit?.invoke()
                            true
                        } else {
                            false
                        }
                    }
                }
                nameLine.removeView(nameText)
                nameLine.addView(input, 0, inputParams)
                editIcon.setImageResource(Design.icon(activity, "check"))

                fun finish(save: Boolean) {
                    if (!editing) return
                    editing = false
                    commitEdit = null
                    val typed = input.text.toString().trim()
                    nameLine.removeView(input)
                    nameLine.addView(nameText, 0, nameParams)
                    editIcon.setImageResource(Design.icon(activity, "edit"))
                    if (save && typed.isNotEmpty() && typed != original) {
                        repo.update { accounts.firstOrNull { it.id == account.id }?.name = typed }
                        nameText.text = typed
                        onStateChanged()
                        toast.show("账号名称已更新")
                    } else {
                        nameText.text = account.name
                    }
                    val imm = activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.hideSoftInputFromWindow(input.windowToken, 0)
                }
                commitEdit = { finish(true) }
                onBeginEdit { commitEdit?.invoke() }
                input.requestFocus()
                input.post {
                    val imm = activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
                }
            }

            editIcon.setOnClickListener {
                if (editing) commitEdit?.invoke() else startInlineEdit()
            }
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(nameLine, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    val worldTag = account.villageSnapshotRaw
                        ?.let { VillageSnapshotCodec.decode(it)?.tag }
                        ?.takeIf { it.isNotBlank() }
                    addView(
                        Design.text(
                            activity,
                            "${account.pendingTasks().size} 项计时${worldTag?.let { " · 世界编号 $it" } ?: ""}${if (current) " · 当前账号" else ""}",
                            10.5f,
                            Color.parseColor("#57E2EAFA"),
                        ).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 4f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(Design.dp(activity, 12f), 0, Design.dp(activity, 12f), 0)
                },
            )
            addView(
                FrameLayout(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 30f), Design.dp(activity, 30f)).apply {
                        leftMargin = Design.dp(activity, 4f)
                    }
                    background = Components.glass(activity, 10f, gold = true)
                    isClickable = true
                    Design.focusable(this)
                    contentDescription = "删除${account.name}"
                    addView(
                        Components.icon(activity, "delete", 14f, Color.parseColor("#FFFFC46B")).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER,
                            )
                        },
                    )
                    setOnLongClickListener { true }
                    setOnClickListener {
                        if (editing) commitEdit?.invoke()
                        confirmDelete(account)
                    }
                },
            )
            addView(
                Components.icon(activity, if (current) "check" else "chev", 16f, Color.parseColor(if (current) "#FFFFC46B" else "#80E2EAFA")).apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.leftMargin = Design.dp(activity, 12f)
                },
            )
            setOnClickListener {
                if (editing) {
                    commitEdit?.invoke()
                    return@setOnClickListener
                }
                if (current) return@setOnClickListener
                repo.update { currentAccountId = account.id }
                toast.show("已切换至${account.name}")
                onSwitched()
            }
            setOnLongClickListener {
                if (editing) return@setOnLongClickListener true
                confirmDelete(account)
                true
            }
        }
    }


    private fun confirmDelete(account: AppAccount) {
        val (dialog, root) = createDialog("删除账号", "删除后无法恢复。", 360f)
        root.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = Components.glass(activity, 16f)
                setPadding(Design.dp(activity, 12f), Design.dp(activity, 12f), Design.dp(activity, 12f), Design.dp(activity, 12f))
                addView(Components.iconBox(activity, "delete", "gold", 38f, 18f, 12f))
                addView(
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(Design.text(activity, "即将删除账号", 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                        addView(
                            Design.text(activity, "该操作不可撤销", 10.5f, Color.parseColor("#57E2EAFA")).apply {
                                (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(activity, 4f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = Design.dp(activity, 12f)
                    },
                )
            },
        )
        root.addView(
            Design.text(activity, "确定删除「${account.name}」吗？", 12f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(activity, 16f)
            },
        )
        root.addView(
            Design.text(activity, "该账号的计时任务和已导入的村庄数据都会一并移除。", 11f, Color.parseColor("#FFB0B0")).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(activity, 6f)
            },
        )
        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cancel = Components.secondaryButton(activity, "取消")
        val confirm = Components.primaryButton(activity, "删除")
        val gap = View(activity)
        gap.layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 9f), 1)
        actions.addView(cancel)
        actions.addView(gap)
        actions.addView(confirm)
        cancel.setOnClickListener { dialog.dismiss() }
        confirm.setOnClickListener {
            val deleted = repo.deleteAccount(account.id)
            dialog.dismiss()
            toast.show(if (deleted) "已删除${account.name}" else "至少需要保留一个游戏账号")
        }
        root.addView(
            actions,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 20f)
            },
        )
        show(dialog, 360f)
    }

    fun openTask() {
        if (activeDialog?.isShowing == true) return
        val (dialog, root) = createDialog("新增计时", "任务将保存到当前游戏账号，并同步到手机和平板。")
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
        show(dialog, 440f)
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

    private fun parseField(field: TextView): Long = runCatching {
        val parts = field.text.toString().split(" ", "-", ":")
        Calendar.getInstance().apply {
            set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), 0)
        }.timeInMillis
    }.getOrDefault(System.currentTimeMillis() + 60 * 60 * 1000L)

    fun openSettings() {
        if (activeDialog?.isShowing == true) return
        val (dialog, root) = createDialog("通知与提醒", "控制任务完成时的系统通知。")
        root.addView(buildNotificationsView())
        show(dialog, 440f)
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
        return root
    }

    private fun createDialog(title: String, subtitle: String, widthDp: Float = 440f): Pair<Dialog, LinearLayout> {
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

    private fun show(dialog: Dialog, widthDp: Float) {
        val maxWidth = activity.resources.displayMetrics.widthPixels - Design.dp(activity, 32f)
        val width = minOf(Design.dp(activity, widthDp), maxWidth)
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        activeDialog = dialog
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
        }
        dialog.show()
    }

    private fun errorText(): TextView = Design.text(activity, "", 11f, Color.parseColor("#FFFF9B9B")).apply {
        minimumHeight = Design.dp(activity, 18f)
        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, Design.dp(activity, 8f))
    }
}
