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
import com.cocplus.app.data.IdleAdvisor
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.VillageSnapshotCodec
import java.util.Calendar

class AccountDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val toast: ToastHost,
    private val onStateChanged: () -> Unit,
    private val host: DialogHost,
) {
    fun openAccounts() {
        if (host.isShowing()) return
        val (dialog, root) = host.createDialog("账号管理", "点击账号切换，点名称后的笔可直接改名。")
        root.addView(buildAccountsView { dialog.dismiss() })
        host.show(dialog, 440f)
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
                    val pendingNow = account.pendingTasks()
                    val nextTask = pendingNow.minByOrNull { it.endAtMillis }
                    val idleWorkers = IdleAdvisor.idleBuilders(account, repo.state)
                    addView(
                        LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            addView(Visuals.iconPill(activity, "clock", "${pendingNow.size} 项", "gold", 8.5f))
                            nextTask?.let { task ->
                                addView(
                                    Visuals.iconPill(activity, "bolt", "下次 ${Design.formatRemaining(task.endAtMillis)}", "sky", 8.5f),
                                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                        marginStart = Design.dp(activity, 6f)
                                    },
                                )
                            }
                        },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(activity, 6f)
                        },
                    )
                    val subParts = buildList {
                        worldTag?.let { add("世界编号 $it") }
                        if (idleWorkers > 0) add("$idleWorkers 名工人空闲")
                        if (current) add("当前账号")
                    }
                    if (subParts.isNotEmpty()) {
                        addView(
                            Design.text(activity, subParts.joinToString(" · "), 9f, Color.parseColor("#57E2EAFA")).apply {
                                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
                            },
                        )
                    }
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
        val (dialog, root) = host.createDialog("删除账号", "删除后无法恢复。", 360f)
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
        host.show(dialog, 360f)
    }

    private fun errorText(): TextView = Design.text(activity, "", 11f, Color.parseColor("#FFFF9B9B")).apply {
        minimumHeight = Design.dp(activity, 18f)
        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, Design.dp(activity, 8f))
    }
}
