package com.cocplus.app.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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
        var activeCommit: (() -> Unit)? = null
        var addExpanded = false
        var refreshList: () -> Unit = {}
        val footerHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        // 底部固定区：未展开时显示「添加账号」按钮，展开时切换成添加表单。
        fun renderFooter() {
            footerHost.removeAllViews()
            if (addExpanded) {
                footerHost.addView(
                    buildAddForm(
                        onSubmit = { name ->
                            val account = repo.addAccount(name)
                            addExpanded = false
                            refreshList()
                            renderFooter()
                            toast.show("已添加「${account.name}」，点击账号可切换")
                        },
                        onCancel = {
                            addExpanded = false
                            renderFooter()
                        },
                    ),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            } else {
                footerHost.addView(
                    buildAddRow {
                        addExpanded = true
                        renderFooter()
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            }
        }

        val (dialog, root) = host.createDialog(
            "账号管理",
            "点击账号切换，点名称后的笔可直接改名。",
            440f,
            stickyHeader = true,
            adaptiveHeight = true,
            footer = { buildAccountsFooter(footerHost) },
        )
        // 键盘弹出时让窗口自身压缩到键盘上方，避免顶部标题被推出屏幕、底部表单被键盘挡住。
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        // 中间正文只放账号列表：头部与底部固定，列表超出时在此区域内滚动。
        val listHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = Components.glass(activity, 20f)
                setPadding(
                    Design.dp(activity, 4f), Design.dp(activity, 4f),
                    Design.dp(activity, 4f), Design.dp(activity, 4f),
                )
                addView(listHost)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )

        fun renderList() {
            activeCommit?.invoke()
            activeCommit = null
            listHost.removeAllViews()
            val accounts = repo.state.accounts
            accounts.forEachIndexed { index, account ->
                listHost.addView(
                    accountOption(
                        account,
                        onSwitched = { dialog.dismiss() },
                        onBeginEdit = { commit -> activeCommit = commit },
                    ),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
                if (index < accounts.lastIndex) listHost.addView(rowDivider(52f, 8f))
            }
        }
        refreshList = { renderList() }
        renderList()
        renderFooter()
        host.show(dialog, 440f)
    }

    /** 底部固定区的外壳：细分隔线 + 圆角卡片背景，与中间列表卡片同一套视觉。 */
    private fun buildAccountsFooter(content: View): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(activity, 24f), Design.dp(activity, 12f),
                Design.dp(activity, 24f), Design.dp(activity, 20f),
            )
            addView(
                View(activity).apply { setBackgroundColor(Color.parseColor("#14FFFFFF")) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Design.dp(activity, 1f)).apply {
                    bottomMargin = Design.dp(activity, 12f)
                },
            )
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = Components.glass(activity, 16f)
                    setPadding(
                        Design.dp(activity, 4f), Design.dp(activity, 4f),
                        Design.dp(activity, 4f), Design.dp(activity, 4f),
                    )
                    addView(content)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }

    /** 底部固定的「添加账号」入口。 */
    private fun buildAddRow(onClick: () -> Unit): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                Design.dp(activity, 10f), Design.dp(activity, 10f),
                Design.dp(activity, 10f), Design.dp(activity, 10f),
            )
            isClickable = true
            Design.focusable(this)
            contentDescription = "添加账号"
            addView(
                FrameLayout(activity).apply {
                    // 与账号行的 38dp 图标盒同尺寸，保证加号中心、文字起点都对齐。
                    layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 38f), Design.dp(activity, 38f))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = Design.dp(activity, 12f).toFloat()
                        setStroke(
                            Design.dp(activity, 1f),
                            Color.parseColor("#4DFFC46B"),
                            Design.dp(activity, 3f).toFloat(),
                            Design.dp(activity, 3f).toFloat(),
                        )
                    }
                    addView(
                        Components.icon(activity, "plus", 15f, Color.parseColor("#FFFFC46B")).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER,
                            )
                        },
                    )
                },
            )
            addView(
                Design.text(activity, "添加账号", 13f, Color.parseColor("#FFFFC46B"), bold = true),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { leftMargin = Design.dp(activity, 12f) },
            )
            setOnClickListener { onClick() }
        }

    /** 卡内分隔线：从文字起始处开始，和行内容对齐。 */
    private fun rowDivider(insetStartDp: Float, insetEndDp: Float): View =
        View(activity).apply {
            setBackgroundColor(Color.parseColor("#1FFFFFFF"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                marginStart = Design.dp(activity, insetStartDp)
                marginEnd = Design.dp(activity, insetEndDp)
            }
        }

    /** 点「添加账号」后就地展开成表单，不再常驻一整个区块抢走主次。 */
    private fun buildAddForm(onSubmit: (String) -> Unit, onCancel: () -> Unit): View {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(activity, 12f), Design.dp(activity, 10f),
                Design.dp(activity, 12f), Design.dp(activity, 12f),
            )
        }
        val input = EditText(activity).apply {
            hint = "例如：夜世界小号"
            maxLines = 1
            filters = arrayOf(InputFilter.LengthFilter(20))
            setTextColor(Color.parseColor("#FFEEF2FB"))
            setHintTextColor(Color.parseColor("#57E2EAFA"))
            textSize = 12f
            background = Components.inputBackground(activity)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    val name = text.toString().trim()
                    if (name.isNotEmpty()) onSubmit(name)
                    true
                } else {
                    false
                }
            }
        }
        box.addView(Components.formField(activity, "账号名称", input))
        val error = errorText()
        box.addView(error)
        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(Components.secondaryButton(activity, "取消").apply { setOnClickListener { onCancel() } })
            addView(View(activity), LinearLayout.LayoutParams(Design.dp(activity, 9f), 1))
            addView(
                Components.primaryButton(activity, "添加", "plus").apply {
                    setOnClickListener {
                        val name = input.text.toString().trim()
                        if (name.isEmpty()) {
                            error.text = "请输入账号名称。"
                            input.requestFocus()
                        } else {
                            onSubmit(name)
                        }
                    }
                },
            )
        }
        box.addView(
            actions,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 10f)
            },
        )
        input.post {
            input.requestFocus()
            val imm = activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
        return box
    }

    /**
     * 一行一个账号。右侧只留「状态 + 更多」两个符号：
     * 重命名与删除收进更多菜单，破坏性操作不再常驻在列表行上。
     */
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
            setPadding(Design.dp(activity, 10f), Design.dp(activity, 11f), Design.dp(activity, 6f), Design.dp(activity, 11f))
            isClickable = true
            Design.focusable(this)
            // 只有当前账号用金色图标盒，其余走中性灰，避免每一行看起来都像选中态。
            addView(
                if (current) {
                    Components.iconBox(activity, "user", "gold", 38f, 18f, 12f)
                } else {
                    FrameLayout(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 38f), Design.dp(activity, 38f))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = Design.dp(activity, 12f).toFloat()
                            setColor(Color.parseColor("#0DFFFFFF"))
                            setStroke(Design.dp(activity, 1f), Color.parseColor("#1FFFFFFF"))
                        }
                        addView(
                            Components.icon(activity, "user", 18f, Color.parseColor("#8CE2EAFA")).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    Gravity.CENTER,
                                )
                            },
                        )
                    }
                },
            )

            var editing = false
            var commitEdit: (() -> Unit)? = null
            val nameParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val inputParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            val nameText = Design.text(activity, account.name, 13f, Color.parseColor("#FFEEF2FB"), bold = true)
            // 编辑态才出现的确认键，替代原来常驻的铅笔图标。
            val confirmIcon = Components.icon(activity, "check", 13f, Color.parseColor("#FFFFC46B")).apply {
                isClickable = true
                Design.focusable(this)
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 13f), Design.dp(activity, 13f)).apply {
                    leftMargin = Design.dp(activity, 6f)
                }
                setOnClickListener { commitEdit?.invoke() }
            }
            val nameLine = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(nameText, nameParams)
                addView(confirmIcon)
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
                    setPadding(
                        Design.dp(activity, 6f), Design.dp(activity, 4f),
                        Design.dp(activity, 6f), Design.dp(activity, 4f),
                    )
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
                confirmIcon.visibility = View.VISIBLE

                fun finish(save: Boolean) {
                    if (!editing) return
                    editing = false
                    commitEdit = null
                    val typed = input.text.toString().trim()
                    nameLine.removeView(input)
                    nameLine.addView(nameText, 0, nameParams)
                    confirmIcon.visibility = View.GONE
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
                    setMargins(Design.dp(activity, 12f), 0, Design.dp(activity, 8f), 0)
                },
            )

            // 状态：只有当前账号挂勾，其余留白，避免每行右侧都堆符号。
            if (current) {
                addView(
                    Components.icon(activity, "check", 16f, Color.parseColor("#FFFFC46B")).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.leftMargin = Design.dp(activity, 4f)
                    },
                )
            }
            addView(
                FrameLayout(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 34f), Design.dp(activity, 34f)).apply {
                        leftMargin = Design.dp(activity, 2f)
                    }
                    isClickable = true
                    Design.focusable(this)
                    contentDescription = "${account.name} 的更多操作"
                    addView(
                        Components.icon(activity, "more", 16f, Color.parseColor("#80E2EAFA")).apply {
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
                        showAccountMenu(this, account) { startInlineEdit() }
                    }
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

    /**
     * 行内操作浮层。不用 PopupMenu：它的 popupBackground 走系统浅色样式，
     * 在这套深色界面上会弹出一块白底菜单。
     */
    private fun showAccountMenu(anchor: View, account: AppAccount, onRename: () -> Unit) {
        var popup: android.widget.PopupWindow? = null
        fun item(label: String, labelColor: String, action: () -> Unit): View =
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    Design.dp(activity, 14f), Design.dp(activity, 12f),
                    Design.dp(activity, 14f), Design.dp(activity, 12f),
                )
                isClickable = true
                Design.focusable(this)
                addView(Design.text(activity, label, 13f, Color.parseColor(labelColor), bold = true))
                setOnClickListener {
                    popup?.dismiss()
                    action()
                }
            }

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            // 浮层脱离弹窗的深色底，必须自带不透明底色，否则会透出后面的账号列表文字。
            background = LayerDrawable(
                arrayOf(
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = Design.dp(activity, 14f).toFloat()
                        setColor(Color.parseColor("#FA0D121C"))
                    },
                    Components.glass(activity, 14f),
                ),
            )
            setPadding(Design.dp(activity, 4f), Design.dp(activity, 4f), Design.dp(activity, 4f), Design.dp(activity, 4f))
            addView(item("重命名", "#FFEEF2FB") { onRename() })
            addView(item("删除账号", "#FFFF9B9B") { confirmDelete(account) })
        }
        popup = android.widget.PopupWindow(
            content,
            Design.dp(activity, 128f),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true,
        ).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            elevation = Design.dp(activity, 12f).toFloat()
        }
        // 右边缘与「更多」按钮的右边缘对齐。
        popup.showAsDropDown(anchor, Design.dp(activity, 34f) - Design.dp(activity, 128f), Design.dp(activity, 2f))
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
