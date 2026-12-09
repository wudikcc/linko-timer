package com.cocplus.app.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cocplus.app.data.AppTask
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.Boosts
import com.cocplus.app.data.GROUP_ARMY
import com.cocplus.app.data.GROUP_BUILDING
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.UpgradeCatalog
import com.cocplus.app.data.UpgradeLane
import com.cocplus.app.data.UpgradeOffer
import com.cocplus.app.data.formatOfferDuration
import com.cocplus.app.data.lane
import com.cocplus.app.data.laneOfDataId
import com.cocplus.app.design.Design
import java.util.concurrent.TimeUnit

/**
 * 手动补录、升级详情（备注 / 收藏 / 加速）与「从村庄数据里挑升级」的选择器。
 * 这几个入口共用同一个 DialogHost，保证同时只存在一个弹窗。
 */
class TaskEditorDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val catalog: UpgradeCatalog,
    private val toast: ToastHost,
    private val host: DialogHost,
) {

    /** 选择器要能叠在「补录 / 详情」弹窗之上，所以单独用一个 DialogHost 跟踪。 */
    private val pickerHost = DialogHost(activity)

    // ---------- 手动补录 ----------

    fun openManualTask(prefill: UpgradeOffer? = null) {
        if (host.isShowing()) return
        val (dialog, root) = host.createDialog(
            if (prefill == null) "手动补录计时" else "补录升级",
            "导出之后才开工、或者只是想自己加一条计时，都可以在这里补上。",
        )
        var picked: UpgradeOffer? = prefill

        val name = input("例如：弓箭女皇 · 升级至 95 级")
        prefill?.let { name.setText(it.name) }
        root.addView(Components.formField(activity, "任务名称", name))

        val groupSelect = CustomSelect(
            activity,
            arrayOf("建筑和英雄", "军队升级"),
            arrayOf(GROUP_BUILDING, GROUP_ARMY),
            prefill?.group ?: GROUP_BUILDING,
            onSelected = {},
        )
        root.addView(
            Components.formField(activity, "任务分组", groupSelect.view).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 14f), 0, 0)
            },
        )

        val days = numberInput("0")
        val hours = numberInput("1")
        val minutes = numberInput("0")
        prefill?.let { offer -> fillDuration(days, hours, minutes, offer.durationSeconds) }
        // 三个数字框单独摆像三个孤岛，收进一张卡里，再给一行实时合计。
        val durationTotal = Design.text(activity, "按导出后的实际剩余时间填", 9f, Color.parseColor("#57E2EAFA"))
        fun refreshTotal() {
            val total = days.text.toString().toLongOrNull().orZero() * 86_400L +
                hours.text.toString().toLongOrNull().orZero() * 3_600L +
                minutes.text.toString().toLongOrNull().orZero() * 60L
            durationTotal.text = if (total <= 0L) {
                "按导出后的实际剩余时间填"
            } else {
                "合计 ${formatOfferDuration(total)}"
            }
        }
        listOf(days, hours, minutes).forEach { field ->
            field.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) = refreshTotal()
            })
        }
        val durationCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(activity, 16f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 12f), Design.dp(activity, 14f), Design.dp(activity, 12f))
            addView(Design.text(activity, "升级时长", 9f, Color.parseColor("#99E2EAFA"), letterSpacing = 0.06f))
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(durationField("天", days), weight())
                    addView(durationField("小时", hours), weight(10f))
                    addView(durationField("分钟", minutes), weight(10f))
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(activity, 9f)
                },
            )
            addView(durationTotal, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 9f)
            })
        }
        refreshTotal()
        root.addView(
            durationCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 14f)
            },
        )

        val note = input("备注（可选）：例如「联赛前必须升完」")
        note.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        note.maxLines = 3
        root.addView(
            Components.formField(activity, "备注", note).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 14f), 0, 0)
            },
        )

        val pickRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 14f)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
            isClickable = true
            Design.focusable(this)
            addView(Components.iconBox(activity, "list", "gold", 28f, 15f, 9f))
            addView(
                Design.text(activity, "从村庄数据选择升级", 12f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(activity, 10f), 0, 0, 0)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(Components.icon(activity, "chev", 13f, Color.parseColor("#80E2EAFA")))
        }
        pickRow.setOnClickListener {
            openOfferPicker("选择升级") { offer ->
                picked = offer
                name.setText(offer.name)
                groupSelect.setSelectedValue(offer.group)
                fillDuration(days, hours, minutes, offer.durationSeconds)
                toast.show("已填入 ${offer.name} ${offer.levelText} · ${offer.durationText}")
            }
        }
        root.addView(
            pickRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 14f)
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
        val gap = View(activity).apply { layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 9f), 1) }
        actions.addView(cancel)
        actions.addView(gap)
        actions.addView(save)
        cancel.setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            val taskName = name.text.toString().trim()
            val seconds = durationSeconds(days, hours, minutes)
            when {
                taskName.isEmpty() -> {
                    error.text = "请输入任务名称。"
                    name.requestFocus()
                }
                seconds <= 0 -> {
                    error.text = "请填写大于 0 的时长。"
                    days.requestFocus()
                }
                else -> {
                    val offer = picked
                    val task = repo.addTask(
                        name = taskName,
                        group = groupSelect.selectedValue,
                        endAtMillis = System.currentTimeMillis() + seconds * 1000L,
                        source = "manual",
                        durationSeconds = seconds,
                        dataId = if (offer != null && offer.name == taskName) offer.dataId else 0,
                        level = if (offer != null && offer.name == taskName) offer.fromLevel else -1,
                        note = note.text.toString().trim(),
                    )
                    ReminderSync.sync(activity, task, repo.state)
                    dialog.dismiss()
                    toast.show("已补录：$taskName · ${formatOfferDuration(seconds)}后完成")
                }
            }
        }
        root.addView(
            actions,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 18f)
            },
        )
        host.show(dialog, 440f)
    }

    // ---------- 升级详情 ----------

    fun openTaskDetail(taskId: String) {
        if (host.isShowing()) return
        val task = repo.findTask(taskId)?.second ?: return
        val (dialog, root) = host.createDialog("升级详情", "备注、收藏、加速与提醒开关。")

        val tone = when (task.lane()) {
            UpgradeLane.LAB -> "mint"
            UpgradeLane.PET -> "violet"
            else -> "gold"
        }
        val heroIcon = when (task.lane()) {
            UpgradeLane.LAB -> "flask"
            UpgradeLane.PET -> "shield"
            else -> "crown"
        }

        // 头部：图标 + 名称 + 等级，把「剩余」做成大字，下面用进度条表达剩余比例。
        val info = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(activity, 18f)
            setPadding(Design.dp(activity, 16f), Design.dp(activity, 15f), Design.dp(activity, 16f), Design.dp(activity, 15f))
        }
        val nameText = Design.text(activity, task.name, 16f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        val laneText = Design.text(activity, task.lane().label, 10f, Color.parseColor("#57E2EAFA"))
        info.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Components.iconBox(activity, heroIcon, tone, 38f, 19f, 12f))
                addView(
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(nameText)
                        addView(laneText.apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
                        })
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(Design.dp(activity, 12f), 0, Design.dp(activity, 8f), 0)
                    },
                )
                addView(
                    Components.chip(
                        activity,
                        if (task.level > 0) "Lv.${task.level} → ${task.level + 1}" else "手动补录",
                        gold = task.level > 0,
                        small = true,
                    ),
                )
            },
        )

        val remainLabel = Design.text(activity, "剩余", 8.5f, Color.parseColor("#99E2EAFA"), letterSpacing = 0.08f)
        val remainText = Design.text(activity, "", 22f, Color.parseColor("#FFE0AC"), bold = true, monospace = true)
        info.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(remainLabel)
                addView(remainText.apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 4f), 0, 0)
                })
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )

        val progress = Visuals.progressBar(activity, 6f, "gold") {
            val current = repo.findTask(taskId)?.second
            val total = (current?.durationSeconds ?: 0L) * 1000L
            if (current == null || total <= 0L) {
                0f
            } else {
                (total - (current.endAtMillis - System.currentTimeMillis())).toFloat() / total
            }
        }
        info.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Design.dp(activity, 6f)).apply {
            topMargin = Design.dp(activity, 11f)
        })

        val endText = Design.text(activity, "", 9.5f, Color.parseColor("#57E2EAFA"), monospace = true)
        info.addView(endText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 9f)
        })

        fun refresh() {
            val current = repo.findTask(taskId)?.second ?: return
            val finished = current.endAtMillis <= System.currentTimeMillis()
            remainLabel.text = if (finished) "状态" else "剩余"
            remainText.text = if (finished) "已完成" else Design.formatRemaining(current.endAtMillis)
            remainText.setTextColor(Color.parseColor(if (finished) "#FF5FE3C0" else "#FFFFE0AC"))
            endText.text = (if (finished) "完成于 " else "预计完成 ") + Design.formatEnd(current.endAtMillis)
            laneText.text = "${current.lane().label}${if (current.boostEndAtMillis > System.currentTimeMillis() && !finished) " · ${current.boostLabel}加速中" else ""}"
            progress.invalidate()
        }

        root.addView(info, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 4f)
        })

        val note = input("写点备注，例如「联赛前必须完成」")
        note.setText(task.note)
        note.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        note.maxLines = 3

        val noteRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val saveNote = Components.secondaryButton(activity, "保存备注", "check").apply {
            minimumHeight = Design.dp(activity, 34f)
        }
        noteRow.addView(note, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        noteRow.addView(saveNote, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = Design.dp(activity, 8f)
        })
        root.addView(
            Components.formField(activity, "备注", noteRow).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 16f), 0, 0)
            },
        )
        saveNote.setOnClickListener {
            val text = note.text.toString().trim()
            update(taskId) { it.copy(note = text) }
            toast.show(if (text.isBlank()) "备注已清空" else "备注已保存")
        }

        val favoriteRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 14f)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 10f), Design.dp(activity, 12f), Design.dp(activity, 10f))
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(activity, "收藏置顶", 12.5f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(activity, "收藏的计时排在列表最前面", 10f, Color.parseColor("#57E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 4f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
        }
        val favoriteSwitch = PillSwitch(activity).apply {
            setCheckedSilently(task.favorite)
            addOnCheckedChangeListener { checked ->
                update(taskId) { it.copy(favorite = checked) }
                toast.show(if (checked) "已收藏「${task.name}」" else "已取消收藏")
            }
        }
        favoriteRow.addView(favoriteSwitch)
        root.addView(favoriteRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 14f)
        })

        val boostCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(activity, 16f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 13f), Design.dp(activity, 14f), Design.dp(activity, 13f))
        }
        boostCard.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Components.iconBox(activity, "bolt", "gold", 28f, 15f, 9f))
                addView(
                    Design.text(activity, "使用了加速？", 12.5f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(activity, 9f), 0, 0, 0)
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
            },
        )
        boostCard.addView(
            Design.text(
                activity,
                "药水生效期间按倍率折算，点一下把剩余时间一起压缩。",
                10f,
                Color.parseColor("#57E2EAFA"),
            ).apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 6f), 0, 0) },
        )
        val boostButtons = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        Boosts.potionsFor(task.lane()).forEachIndexed { index, potion ->
            val button = Components.secondaryButton(activity, potion.label).apply {
                minimumHeight = Design.dp(activity, 36f)
                setOnClickListener {
                    val current = repo.findTask(taskId)?.second ?: return@setOnClickListener
                    val applied = Boosts.apply(current.endAtMillis, System.currentTimeMillis(), potion)
                    if (applied == null) {
                        toast.show("这条计时已经结束，不需要加速")
                        return@setOnClickListener
                    }
                    update(taskId) {
                        it.copy(
                            endAtMillis = applied.endAtMillis,
                            boostEndAtMillis = applied.boostEndAtMillis,
                            boostLabel = applied.label,
                        )
                    }
                    refresh()
                    toast.show("已按 ${potion.label} 重算：提前 ${formatOfferDuration(applied.savedMillis / 1000)}")
                }
            }
            boostButtons.addView(
                button,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (index > 0) marginStart = Design.dp(activity, 8f)
                },
            )
        }
        boostCard.addView(boostButtons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 10f)
        })
        root.addView(boostCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 14f)
        })

        val footer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val delete = Components.secondaryButton(activity, "删除计时", "delete").apply {
            setOnClickListener {
                repo.removeTask(taskId)
                ReminderSync.cancel(activity, taskId)
                dialog.dismiss()
                toast.show("已删除「${task.name}」")
            }
        }
        val close = Components.primaryButton(activity, "完成", "check").apply {
            setOnClickListener { dialog.dismiss() }
        }
        footer.addView(delete)
        footer.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 9f), 1) })
        footer.addView(close)
        root.addView(footer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 18f)
        })
        refresh()
        host.show(dialog, 440f)
    }

    // ---------- 升级选择器 ----------

    fun openOfferPicker(title: String, onPick: (UpgradeOffer) -> Unit) {
        if (pickerHost.isShowing()) return
        val snapshot = repo.villageSnapshot
        val (dialog, root) = pickerHost.createDialog(title, "按导入的村庄等级列出可升级项；快照里前置没满足的会标红，仍可手动填入。")
        if (snapshot == null) {
            root.addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = Components.glass(activity, 16f)
                    setPadding(Design.dp(activity, 16f), Design.dp(activity, 18f), Design.dp(activity, 16f), Design.dp(activity, 18f))
                    addView(Design.text(activity, "还没有导入村庄数据", 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(activity, "先在游戏里复制村庄 JSON 并导入，才能按等级带出费用与时长。", 11f, Color.parseColor("#57E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 6f), 0, 0)
                        },
                    )
                },
            )
            pickerHost.show(dialog, 440f)
            return
        }
        val offers = catalog.offersFor(snapshot)
        if (offers.isEmpty()) {
            root.addView(Design.text(activity, "当前村庄没有可排期的升级项。", 12f, Color.parseColor("#99E2EAFA")))
            pickerHost.show(dialog, 440f)
            return
        }

        var laneFilter: UpgradeLane? = null
        var query = ""
        val laneRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val listHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val countText = Design.text(activity, "", 10f, Color.parseColor("#57E2EAFA"))

        var refreshList: () -> Unit = {}

        fun renderLaneChips() {
            laneRow.removeAllViews()
            val options = listOf<UpgradeLane?>(null, UpgradeLane.WORKER, UpgradeLane.LAB, UpgradeLane.PET)
            options.forEachIndexed { index, lane ->
                val active = laneFilter == lane
                val label = lane?.label ?: "全部"
                val chip = Components.chip(activity, label, gold = active, small = false).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = Design.dp(activity, 999f).toFloat()
                        setColor(Color.parseColor(if (active) "#1AFFC46B" else "#0FFFFFFF"))
                        setStroke(Design.dp(activity, 1f), Color.parseColor(if (active) "#47FFC46B" else "#1FFFFFFF"))
                    }
                    isClickable = true
                    Design.focusable(this)
                    setOnClickListener {
                        laneFilter = lane
                        renderLaneChips()
                        refreshList()
                    }
                }
                laneRow.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (index > 0) marginStart = Design.dp(activity, 8f)
                })
            }
        }

        fun renderList() {
            listHost.removeAllViews()
            val filtered = offers.filter { offer ->
                (laneFilter == null || offer.lane == laneFilter?.key) &&
                    (query.isBlank() || offer.name.contains(query, ignoreCase = true))
            }
            countText.text = if (offers.any { it.blocked }) {
                "共 ${filtered.size} 项 · ${filtered.count { it.blocked }} 项前置未满足"
            } else {
                "共 ${filtered.size} 项可升级"
            }
            filtered.take(120).forEach { offer ->
                listHost.addView(
                    offerRow(offer) {
                        // 补录记的是「已经开工的事」，快照可能比实际旧，所以只提醒不拦。
                        dialog.dismiss()
                        onPick(offer)
                        if (offer.blocked) {
                            toast.show("${offer.name} 按实际开工填入（快照里前置未满足）")
                        }
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(activity, 9f)
                    },
                )
            }
            if (filtered.isEmpty()) {
                listHost.addView(
                    Design.text(activity, "没有匹配的升级项。", 11.5f, Color.parseColor("#99E2EAFA")).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 12f), 0, 0)
                    },
                )
            }
        }

        val search = input("搜索建筑、兵种或法术")
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                query = s?.toString()?.trim().orEmpty()
                renderList()
            }
        })
        root.addView(search)
        root.addView(laneRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 12f)
        })
        root.addView(countText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 12f)
        })
        root.addView(
            ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                addView(listHost)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Design.dp(activity, 300f)).apply {
                topMargin = Design.dp(activity, 6f)
            },
        )
        refreshList = ::renderList
        renderLaneChips()
        renderList()
        pickerHost.show(dialog, 470f)
    }

    private fun offerRow(offer: UpgradeOffer, onClick: () -> Unit): View = LinearLayout(activity).apply {
        val tone = when {
            offer.blocked -> "danger"
            offer.lane == UpgradeLane.LAB.key -> "mint"
            offer.lane == UpgradeLane.PET.key -> "violet"
            else -> "gold"
        }
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(activity, 15f)
        setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 10f), Design.dp(activity, 11f))
        isClickable = true
        Design.focusable(this)
        contentDescription = if (offer.blocked) {
            "${offer.name} ${offer.levelText}，前置未满足但可填入"
        } else {
            "填入${offer.name} ${offer.levelText}"
        }
        setOnClickListener { onClick() }
        addView(
            Components.iconBox(
                activity,
                when (offer.lane) {
                    UpgradeLane.LAB.key -> "flask"
                    UpgradeLane.PET.key -> "shield"
                    else -> "crown"
                },
                tone,
                34f,
                17f,
                11f,
            ),
        )
        addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(activity, offer.name, 12.5f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        if (offer.blocked) {
                            addView(Visuals.iconPill(activity, "lock", "前置未满足", "danger", 8.5f))
                            addView(
                                Components.chip(activity, offer.levelText, small = true),
                                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                    marginStart = Design.dp(activity, 5f)
                                },
                            )
                        } else {
                            addView(Components.chip(activity, offer.levelText, gold = true, small = true))
                        }
                        addView(
                            Visuals.iconPill(activity, "clock", offer.durationText, "sky", 8.5f),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                marginStart = Design.dp(activity, 5f)
                            },
                        )
                        if (!offer.blocked && offer.costText.isNotBlank()) {
                            addView(
                                Visuals.costPill(activity, offer.costText),
                                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                    marginStart = Design.dp(activity, 5f)
                                },
                            )
                        }
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(activity, 5f)
                    },
                )
                if (offer.blocked) {
                    addView(
                        Design.text(activity, offer.unmet.joinToString("；"), 9f, Color.parseColor("#FFFF9A9A")).apply {
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                        },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(activity, 5f)
                        },
                    )
                }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(activity, 11f), 0, Design.dp(activity, 8f), 0)
            },
        )
        addView(
            FrameLayout(activity).apply {
                layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 28f), Design.dp(activity, 28f))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(if (offer.blocked) "#1FFF7A7A" else "#1FFFC46B"))
                    setStroke(
                        Design.dp(activity, 1f),
                        Color.parseColor(if (offer.blocked) "#47FF7A7A" else "#47FFC46B"),
                    )
                }
                addView(
                    Components.icon(
                        activity,
                        "plus",
                        13f,
                        Color.parseColor(if (offer.blocked) "#FFFF9A9A" else "#FFFFC46B"),
                    ).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER,
                        )
                    },
                )
            },
        )
    }

    /** 卡片内的数字输入：小标签在上、输入框在下，间距比 formField 紧一点。 */
    private fun durationField(label: String, field: android.widget.EditText): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        addView(Design.text(activity, label, 9f, Color.parseColor("#80E2EAFA")))
        addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Design.dp(activity, 5f)
        })
    }

    private fun Long?.orZero(): Long = this ?: 0L

    // ---------- 工具 ----------

    private fun update(taskId: String, transform: (AppTask) -> AppTask) {
        repo.updateTask(taskId, transform)
        repo.findTask(taskId)?.second?.let { ReminderSync.sync(activity, it, repo.state) }
    }

    private fun weight(marginStart: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (marginStart > 0f) this.marginStart = Design.dp(activity, marginStart)
        }

    private fun input(hintText: String): EditText = EditText(activity).apply {
        hint = hintText
        maxLines = 1
        filters = arrayOf(InputFilter.LengthFilter(60))
        setTextColor(Color.parseColor("#FFEEF2FB"))
        setHintTextColor(Color.parseColor("#57E2EAFA"))
        textSize = 12f
        background = Components.inputBackground(activity)
        setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
    }

    private fun numberInput(default: String): EditText = input("0").apply {
        setText(default)
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(4))
        maxLines = 1
    }

    private fun fillDuration(days: EditText, hours: EditText, minutes: EditText, seconds: Long) {
        var rest = seconds.coerceAtLeast(0L)
        val d = TimeUnit.SECONDS.toDays(rest)
        rest -= d * 86_400
        val h = TimeUnit.SECONDS.toHours(rest)
        rest -= h * 3_600
        val m = TimeUnit.SECONDS.toMinutes(rest)
        days.setText(d.toString())
        hours.setText(h.toString())
        minutes.setText(m.toString())
    }

    private fun durationSeconds(days: EditText, hours: EditText, minutes: EditText): Long {
        val d = days.text.toString().toLongOrNull() ?: 0L
        val h = hours.text.toString().toLongOrNull() ?: 0L
        val m = minutes.text.toString().toLongOrNull() ?: 0L
        return d * 86_400 + h * 3_600 + m * 60
    }

    private fun errorText(): TextView = Design.text(activity, "", 11f, Color.parseColor("#FFFF9B9B")).apply {
        minimumHeight = Design.dp(activity, 18f)
        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 8f), 0, 0)
    }
}
