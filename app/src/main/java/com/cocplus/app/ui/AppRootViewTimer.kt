package com.cocplus.app.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.TextUtils
import android.util.AttributeSet
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.cocplus.app.R
import com.cocplus.app.data.AppAccount
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.AppTask
import com.cocplus.app.data.GROUP_ARMY
import com.cocplus.app.data.GROUP_BUILDING
import com.cocplus.app.data.GameEvent
import com.cocplus.app.data.GameEvents
import com.cocplus.app.data.IdleAdvisor
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.UpgradeCatalog
import com.cocplus.app.data.UpgradeLane
import com.cocplus.app.data.UpgradeOffer
import com.cocplus.app.data.completedTasks
import com.cocplus.app.data.isPending
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.CocIcons
import com.cocplus.jsonimport.VillageEntity

    internal fun AppRootView.dropRemainingViews(view: View) {
        if (view is TextView) remainingViews.values.remove(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) dropRemainingViews(view.getChildAt(index))
        }
    }

    internal fun AppRootView.buildPhoneTimerHeader(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Design.dp(context, 20f), Design.dp(context, 18f), Design.dp(context, 20f), 0)
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(eyebrow("UPGRADE"))
                        addView(
                            Design.text(context, "升级计时", 27f, Color.parseColor("#FFEEF2FB"), bold = true),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 7f)
                            },
                        )
                        addView(
                            Design.text(context, "建筑与科技升级进度 · 到期自动提醒", 11.5f, Color.parseColor("#99E2EAFA")),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 6f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                addView(
                    iconButton("edit", "手动补录") { actions?.manualTask() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
                addView(
                    iconButton("plus", "导入 JSON") { actions?.openImport() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 8f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }
    internal fun AppRootView.addPhoneTimerContent(container: LinearLayout) {
        fun cardParams(top: Float) = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = Design.dp(context, top) }

        // 账号切换提到最上面：换号是这一页最高频的动作，先让人看清当前在哪个号上。
        addAccountSection(container, topDp = 16f)
        // 「接下来」紧跟账号一行，改成和下方计时列表同一套行样式。
        eventCard()?.let { container.addView(it, cardParams(16f)) }
        clipboardHintCard()?.let { container.addView(it, cardParams(14f)) }
        idleCard()?.let { container.addView(it, cardParams(14f)) }

        val account = repo.currentAccount()
        val now = System.currentTimeMillis()

        val listHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        container.addView(listHost, cardParams(14f))

        fun render() {
            listHost.removeAllViews()
            val ongoing = account.pendingTasks(now)
                .sortedWith(compareByDescending<AppTask> { it.favorite }.thenBy { it.endAtMillis })
            val completed = account.completedTasks(now)
            var any = false
            if (completed.isNotEmpty()) {
                any = true
                listHost.addView(
                    Components.groupTitle(context, "已完成"),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 8f)
                    },
                )
                completed.forEach { task ->
                    listHost.addView(
                        completedTaskRow(task),
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(context, 10f)
                        },
                    )
                }
            }
            listOf(GROUP_BUILDING, GROUP_ARMY).forEach { group ->
                val items = ongoing.filter { it.group == group }
                if (items.isEmpty()) return@forEach
                any = true
                listHost.addView(
                    Components.groupTitle(context, if (group == GROUP_BUILDING) "建筑和英雄" else "军队升级"),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, if (listHost.childCount == 0) 0f else 6f)
                    },
                )
                items.forEach { task ->
                    listHost.addView(
                        phoneTaskRow(task),
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(context, 10f)
                        },
                    )
                }
            }
            if (!any) {
                listHost.addView(
                    emptyState("phone"),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 12f)
                    },
                )
            }
        }
        render()

        container.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = Components.glass(context, 16f)
                setPadding(Design.dp(context, 14f), Design.dp(context, 12f), Design.dp(context, 14f), Design.dp(context, 12f))
                addView(Components.chip(context, "提示", gold = true, small = true))
                addView(
                    Design.text(
                        context,
                        "点计时可写备注、记加速；导出后开工的升级用右上角「补录」",
                        10f,
                        Color.parseColor("#80E2EAFA"),
                    ).apply {
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = Design.dp(context, 8f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 12f)
            },
        )
    }

    internal data class TaskDisplayParts(
        val name: String,
        val levelRange: String,
        val helperAssigned: Boolean,
    )

    internal fun AppRootView.taskDisplayParts(task: AppTask): TaskDisplayParts {
        val helperAssigned = task.name.contains("学徒持续指派") ||
            runCatching { org.json.JSONObject(task.rawText).optBoolean("helper_recurrent", false) }.getOrDefault(false)
        val currentLevel = if (task.level > 0) {
            task.level
        } else {
            Regex("""Lv\.(\d+)""").find(task.name)?.groupValues?.get(1)?.toIntOrNull() ?: -1
        }
        // 去掉箭头两侧的空格：窄行里能多挤出两三个字，标签就不用让位了。
        val levelRange = if (currentLevel > 0) "Lv.$currentLevel→Lv.${currentLevel + 1}" else ""
        val displayName = task.name
            .replace(Regex("""\s*·\s*Lv\.\d+"""), "")
            .replace(Regex("""\s*·\s*学徒持续指派"""), "")
            .trim()
        return TaskDisplayParts(displayName, levelRange, helperAssigned)
    }

    internal fun AppRootView.phoneTaskRow(task: AppTask): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 13f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        setOnClickListener { actions?.taskDetail(task.id) }
        addView(taskIconBox(task, 38f, 30f, 12f))
        val parts = taskDisplayParts(task)
        val boosting = task.boostEndAtMillis > System.currentTimeMillis() && task.endAtMillis > System.currentTimeMillis()
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    Design.text(context, parts.name, 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                if (parts.levelRange.isNotEmpty() || parts.helperAssigned || boosting) {
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            if (parts.levelRange.isNotEmpty()) {
                                addView(
                                    Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true).apply {
                                        maxLines = 1
                                        ellipsize = TextUtils.TruncateAt.END
                                    },
                                    // 等级文字让位给后面的小标签，窄行里也不会把「学徒」挤掉字。
                                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                                )
                            }
                            if (parts.helperAssigned) {
                                addView(
                                    Components.chip(context, "学徒", gold = true, small = true),
                                    LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ).apply { leftMargin = Design.dp(context, 6f) },
                                )
                            }
                            if (boosting) {
                                addView(
                                    Components.chip(context, "${task.boostLabel}加速中", gold = true, small = true),
                                    LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ).apply { leftMargin = Design.dp(context, 6f) },
                                )
                            }
                        },
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = Design.dp(context, 4f) },
                    )
                }
                if (task.note.isNotBlank()) {
                    addView(
                        Design.text(context, task.note, 9.5f, Color.parseColor("#7AE2EAFA")).apply {
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        },
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = Design.dp(context, 4f) },
                    )
                }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 6f), 0)
            },
        )
        addView(
            Design.text(
                context,
                Design.formatEnd(task.endAtMillis),
                13.5f,
                Color.parseColor("#FFE0AC"),
                bold = true,
                monospace = true,
            ).apply { gravity = Gravity.END },
            LinearLayout.LayoutParams(
                Design.dp(context, 104f),
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = Design.dp(context, 6f) },
        )
        addView(taskStar(task))
        addView(taskSwitch(task, "46"))
    }

    /** 已完成任务：只展示名称、等级与完成时间，不提供提醒开关，记录保留到下次导入 JSON。 */
    internal fun AppRootView.completedTaskRow(task: AppTask): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        setOnClickListener { actions?.taskDetail(task.id) }
        addView(taskIconBox(task, 38f, 30f, 12f))
        val parts = taskDisplayParts(task)
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    Design.text(context, parts.name, 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        if (parts.levelRange.isNotEmpty()) {
                            addView(
                                Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true).apply {
                                    maxLines = 1
                                    ellipsize = TextUtils.TruncateAt.END
                                },
                                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                            )
                        }
                        addView(
                            Components.chip(context, "已完成", mint = true, small = true),
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { leftMargin = if (parts.levelRange.isNotEmpty()) Design.dp(context, 6f) else 0 },
                        )
                    },
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = Design.dp(context, 4f) },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 8f), 0)
            },
        )
        addView(
            Design.text(
                context,
                Design.formatEnd(task.endAtMillis),
                12f,
                Color.parseColor("#99E2EAFA"),
                monospace = true,
            ).apply { gravity = Gravity.END },
            LinearLayout.LayoutParams(
                Design.dp(context, 114f),
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = Design.dp(context, 10f) },
        )
    }

    internal fun AppRootView.addTabletTimerContent(container: LinearLayout) {
        container.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Design.dp(context, 16f), Design.dp(context, 14f), Design.dp(context, 16f), 0)
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(eyebrow("UPGRADE"))
                        addView(
                            Design.text(context, "升级计时", 25f, Color.parseColor("#FFEEF2FB"), bold = true),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 6f)
                            },
                        )
                        addView(
                            Design.text(context, "建筑与科技升级进度 · 到期自动提醒", 11f, Color.parseColor("#99E2EAFA")),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 5f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                addView(
                    iconButton("edit", "手动补录") { actions?.manualTask() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
                addView(
                    iconButton("plus", "导入 JSON") { actions?.openImport() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 8f)
                    },
                )
            },
        )
        tabletScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 0, Design.dp(context, 4f), 0)
                    addAccountSection(this, topDp = 12f, tablet = true)
                    eventCard()?.let {
                        addView(
                            it,
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 12f)
                            },
                        )
                    }
                    clipboardHintCard()?.let {
                        addView(
                            it,
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 12f)
                            },
                        )
                    }
                    idleCard()?.let {
                        addView(
                            it,
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 12f)
                            },
                        )
                    }
                    addView(
                        tabletTaskGrid(),
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(context, 12f)
                        },
                    )
                },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            post { scrollY = tabletScrollTop }
        }
        container.addView(tabletScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = Design.dp(context, 10f)
        })
    }

    internal fun AppRootView.tabletTaskGrid(): View {
        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val account = repo.currentAccount()
        val ongoingTasks = account.pendingTasks()
            .sortedWith(compareByDescending<AppTask> { it.favorite }.thenBy { it.endAtMillis })
        val completedTasks = account.completedTasks()
        if (completedTasks.isNotEmpty()) {
            grid.addView(
                Components.groupTitle(context, "已完成", tablet = true),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 6f)
                },
            )
            var index = 0
            while (index < completedTasks.size) {
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(
                    completedTaskCard(completedTasks[index]),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                val second = completedTasks.getOrNull(index + 1)
                if (second != null) {
                    row.addView(
                        completedTaskCard(second),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(Design.dp(context, 10f), 0, 0, 0)
                        },
                    )
                } else {
                    row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                }
                grid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 9f)
                })
                index += 2
            }
        }
        listOf(GROUP_BUILDING, GROUP_ARMY).forEach { group ->
            val items = ongoingTasks.filter { it.group == group }
            if (items.isEmpty()) return@forEach
            grid.addView(
                Components.groupTitle(context, if (group == GROUP_BUILDING) "建筑和英雄" else "军队升级", tablet = true).apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 6f), 0, 0)
                },
            )
            var index = 0
            while (index < items.size) {
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                val first = items[index]
                val second = items.getOrNull(index + 1)
                row.addView(
                    tabletTaskCard(first),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                if (second != null) {
                    row.addView(
                        tabletTaskCard(second),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(Design.dp(context, 10f), 0, 0, 0)
                        },
                    )
                } else {
                    row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                }
                grid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 9f)
                })
                index += 2
            }
        }
        if (ongoingTasks.isEmpty() && completedTasks.isEmpty()) {
            grid.addView(emptyState("tablet"), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 10f)
            })
        }
        return grid
    }

    internal fun AppRootView.tabletTaskCard(task: AppTask): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = Components.glass(context, 15f)
        setPadding(Design.dp(context, 12f), Design.dp(context, 10f), Design.dp(context, 12f), Design.dp(context, 10f))
        isClickable = true
        Design.focusable(this)
        setOnClickListener { actions?.taskDetail(task.id) }
        val parts = taskDisplayParts(task)
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(taskIconBox(task, 28f, 24f, 10f))
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(Design.text(context, parts.name, 12f, Color.parseColor("#FFEEF2FB"), bold = true))
                        if (parts.helperAssigned) {
                            addView(
                                Components.chip(context, "学徒", gold = true, small = true),
                                LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                ).apply { topMargin = Design.dp(context, 3f) },
                            )
                        }
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(Design.dp(context, 8f), 0, Design.dp(context, 8f), 0)
                    },
                )
                addView(taskStar(task))
                addView(taskSwitch(task, "38"))
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
                if (parts.levelRange.isNotEmpty()) {
                    addView(
                        Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, Design.dp(context, 10f), 0)
                        },
                    )
                }
                addView(Design.text(context, Design.formatEnd(task.endAtMillis), 19f, Color.parseColor("#FFE0AC"), bold = true, monospace = true))
                addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                addView(
                    Design.text(context, "剩余 ${Design.formatRemaining(task.endAtMillis)}", 9.5f, Color.parseColor("#7AE2EAFA")).apply {
                        remainingViews[task.id] = this
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 7f)
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = Design.dp(context, 999f).toFloat()
                            setColor(Color.parseColor("#12FFFFFF"))
                        }
                        addView(
                            View(context).apply {
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.RECTANGLE
                                    cornerRadius = Design.dp(context, 999f).toFloat()
                                    setColor(Color.parseColor("#FFFF9F43"))
                                }
                            },
                            LinearLayout.LayoutParams(0, Design.dp(context, 3f), task.progress.toFloat()),
                        )
                        addView(View(context), LinearLayout.LayoutParams(0, Design.dp(context, 3f), (100 - task.progress).toFloat()))
                    },
                    LinearLayout.LayoutParams(0, Design.dp(context, 3f), 1f),
                )
                addView(
                    Design.text(context, "${task.progress}%", 9f, Color.parseColor("#CCE0AC"), bold = true, monospace = true).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(context, 8f), 0, 0, 0)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 7f)
            },
        )
        val boosting = task.boostEndAtMillis > System.currentTimeMillis() && task.endAtMillis > System.currentTimeMillis()
        if (boosting || task.note.isNotBlank()) {
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    if (boosting) {
                        addView(Components.chip(context, "${task.boostLabel}加速中", gold = true, small = true))
                    }
                    if (task.note.isNotBlank()) {
                        addView(
                            Design.text(context, task.note, 9f, Color.parseColor("#7AE2EAFA")).apply {
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                            },
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (boosting) marginStart = Design.dp(context, 6f)
                            },
                        )
                    }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 6f)
                },
            )
        }
    }

    internal fun AppRootView.completedTaskCard(task: AppTask): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = Components.glass(context, 15f)
        setPadding(Design.dp(context, 12f), Design.dp(context, 10f), Design.dp(context, 12f), Design.dp(context, 10f))
        val parts = taskDisplayParts(task)
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(taskIconBox(task, 28f, 24f, 10f))
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(
                            Design.text(context, parts.name, 12f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                            },
                        )
                        addView(
                            Components.chip(context, "已完成", mint = true, small = true),
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { topMargin = Design.dp(context, 3f) },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(Design.dp(context, 8f), 0, Design.dp(context, 8f), 0)
                    },
                )
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
                if (parts.levelRange.isNotEmpty()) {
                    addView(
                        Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true).apply {
                            maxLines = 1
                        },
                    )
                }
                addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                addView(
                    Design.text(context, Design.formatEnd(task.endAtMillis), 13f, Color.parseColor("#99E2EAFA"), bold = true, monospace = true).apply {
                        maxLines = 1
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 8f)
            },
        )
    }

    internal fun AppRootView.cocPackage(): String? {
        val pm = context.packageManager
        return listOf("com.tencent.tmgp.supercell.clashofclans", "com.supercell.clashofclans")
            .firstOrNull { runCatching { pm.getApplicationInfo(it, 0) }.isSuccess }
    }

    internal fun AppRootView.cocIconBox(): View {
        val box = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(Design.dp(context, 38f), Design.dp(context, 38f))
            background = Design.iconBoxDrawable(context, "gold", 12f)
        }
        val image = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(Design.dp(context, 30f), Design.dp(context, 30f), Gravity.CENTER)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val pkg = cocPackage()
        val appIcon = pkg?.let { runCatching { context.packageManager.getApplicationIcon(it) }.getOrNull() }
        if (appIcon != null) {
            image.setImageDrawable(appIcon)
        } else {
            image.setImageResource(Design.icon(context, "spark"))
            runCatching { image.drawable.setTint(Color.parseColor("#FFFFC46B")) }
        }
        box.addView(image)
        return box
    }

    internal fun AppRootView.launchCoc() {
        val pkg = cocPackage() ?: return
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(pkg) ?: Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkg)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    internal fun AppRootView.launchCocCard(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        addView(cocIconBox())
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(context, "启动COC", 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    Design.text(context, "打开部落冲突", 10.5f, Color.parseColor("#57E2EAFA")).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }.apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 4f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 12f), 0)
            },
        )
        setOnClickListener { launchCoc() }
    }

    /** 账号切换 + 启动 COC：计时页顶部的固定区块，手机与平板共用同一套排版。 */
    internal fun AppRootView.addAccountSection(container: LinearLayout, topDp: Float, tablet: Boolean = false) {
        container.addView(
            Components.groupTitle(context, "账号切换", tablet = tablet),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                this.topMargin = Design.dp(context, topDp)
            },
        )
        container.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(accountButton(), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(
                    launchCocCard(),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 10f)
            },
        )
    }

    internal fun AppRootView.accountButton(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        setOnClickListener { actions?.openAccounts() }
        addView(Components.iconBox(context, "user", "gold", 38f, 30f, 12f))
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(context, repo.currentAccount().name, 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    Design.text(
                        context,
                        repo.villageSnapshot?.tag?.takeIf { it.isNotBlank() } ?: "未导入村庄",
                        10.5f,
                        Color.parseColor("#57E2EAFA"),
                    ).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 4f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 4f), 0)
            },
        )
        addView(
            Components.icon(context, "chev", 12f, Color.parseColor("#FFFFC46B")).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.leftMargin = Design.dp(context, 4f)
            },
        )
    }

    internal fun AppRootView.taskSwitch(task: AppTask, variant: String): PillSwitch {
        val compact = variant == "38"
        return PillSwitch(
            context,
            widthDp = if (compact) 38f else 46f,
            heightDp = if (compact) 23f else 28f,
            thumbDp = if (compact) 17f else 20f,
        ).apply {
            setCheckedSilently(task.enabled)
            contentDescription = "${if (task.enabled) "关闭" else "开启"}${task.name}提醒"
            addOnCheckedChangeListener { toggleTask(task.id) }
        }
    }

    internal fun AppRootView.toggleTask(id: String) {
        val found = repo.findTask(id) ?: return
        val task = found.second
        val enabled = !task.enabled
        repo.update {
            accounts.forEach { account ->
                val index = account.tasks.indexOfFirst { it.id == id }
                if (index >= 0) account.tasks[index] = account.tasks[index].copy(enabled = enabled)
            }
        }
        ReminderSync.sync(context, task.copy(enabled = enabled), repo.state)
        actions?.toast("${task.name}：${if (enabled) "提醒已开启" else "提醒已关闭"}")
    }

    internal fun AppRootView.emptyState(device: String): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = Components.glass(context, 22f)
        setPadding(Design.dp(context, 18f), Design.dp(context, 30f), Design.dp(context, 18f), Design.dp(context, 30f))
        addView(
            Design.text(context, "当前账号还没有数据", 17f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = Design.dp(context, 20f)
            },
        )
        addView(
            Components.primaryButton(context, "导入 JSON").apply {
                minimumWidth = Design.dp(context, 176f)
                (getChildAt(0) as? TextView)?.textSize = 13f
                setOnClickListener { actions?.openImport() }
            },
        )
    }

    // ---------- P0：收藏、空闲与活动卡片 ----------

    /** 收藏星标：点一下切换，列表里收藏项会置顶。 */
    internal fun AppRootView.taskStar(task: AppTask): View = TextView(context).apply {
        text = if (task.favorite) "★" else "☆"
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor(if (task.favorite) "#FFFFC46B" else "#3DE2EAFA"))
        setPadding(Design.dp(context, 4f), Design.dp(context, 6f), Design.dp(context, 4f), Design.dp(context, 6f))
        isClickable = true
        Design.focusable(this)
        contentDescription = if (task.favorite) "取消收藏${task.name}" else "收藏${task.name}"
        setOnClickListener {
            val next = !task.favorite
            repo.updateTask(task.id) { it.copy(favorite = next) }
            actions?.toast(if (next) "已收藏「${task.name}」" else "已取消收藏")
        }
    }

    private const val CLIPBOARD_CACHE_MS = 120_000L

    private fun looksLikeVillageExport(text: String): Boolean =
        text.length > 200 && text.trimStart().startsWith("{") &&
            text.contains("\"timestamp\"") && text.contains("\"buildings\"")

    /** 打开 App 时检测剪贴板里是否有还没导入过的村庄导出。 */
    internal fun AppRootView.clipboardHintCard(): View? {
        val now = System.currentTimeMillis()
        if (now - clipboardCheckedAt > CLIPBOARD_CACHE_MS) {
            clipboardCachedRaw = runCatching {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                    ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            }.getOrNull()
            clipboardCheckedAt = now
        }
        val text = clipboardCachedRaw ?: return null
        if (!looksLikeVillageExport(text)) return null
        if (!repo.isFreshClipboardExport(text)) return null
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(context, 16f, gold = true)
            setPadding(Design.dp(context, 13f), Design.dp(context, 11f), Design.dp(context, 13f), Design.dp(context, 11f))
            isClickable = true
            Design.focusable(this)
            addView(Components.iconBox(context, "spark", "gold", 30f, 16f, 10f))
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(context, "剪贴板里有新的村庄导出", 12.5f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(context, "点此导入 · 可选合并，保留备注与补录", 10f, Color.parseColor("#57E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 4f), 0, 0)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = Design.dp(context, 10f)
                },
            )
            addView(Components.icon(context, "chev", 13f, Color.parseColor("#FFFFC46B")))
            setOnClickListener { actions?.openImport() }
        }
    }

    /** 有工人/实验室空着时给出建议，点建议直接补录。 */
    internal fun AppRootView.idleCard(): View? {
        val account = repo.currentAccount()
        // 没有导出数据时无法判断谁在忙，宁可不出卡片，也不要报一个假的「5 名工人空闲」。
        if (account.tasks.isEmpty() || repo.villageSnapshot == null) return null
        val status = IdleAdvisor.status(upgradeCatalog, repo.villageSnapshot, account, repo.state)
        val labIdle = status.labIdle && account.tasks.any { it.group == GROUP_ARMY }
        if (status.idleBuilders == 0 && !labIdle) return null
        val suggestions = status.suggestions
        val ageDays = IdleAdvisor.exportAgeDays(repo.villageSnapshot)?.takeIf { it >= 1 }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(context, 20f)
            setPadding(Design.dp(context, 16f), Design.dp(context, 15f), Design.dp(context, 16f), Design.dp(context, 15f))

            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    // 主要信息用「大数字 + 单位」表达，不用一句话。
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = Design.dp(context, 13f).toFloat()
                                setColors(intArrayOf(Color.parseColor("#33FFBE64"), Color.parseColor("#0EFFFFFF")))
                                setStroke(Design.dp(context, 1f), Color.parseColor("#47FFC46B"))
                            }
                            minimumWidth = Design.dp(context, 46f)
                            setPadding(Design.dp(context, 8f), Design.dp(context, 5f), Design.dp(context, 8f), Design.dp(context, 6f))
                            addView(
                                Design.text(
                                    context,
                                    if (status.idleBuilders > 0) status.idleBuilders.toString() else "0",
                                    18f,
                                    Color.parseColor("#FFFFD18D"),
                                    bold = true,
                                    monospace = true,
                                ),
                            )
                            addView(
                                Design.text(
                                    context,
                                    if (status.idleBuilders > 0) "名空闲" else "实验室",
                                    8f,
                                    Color.parseColor("#99FFC46B"),
                                ),
                            )
                        },
                    )
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(
                                Design.text(
                                    context,
                                    if (status.idleBuilders > 0) "建筑工人有空档" else "实验室空闲",
                                    13f,
                                    Color.parseColor("#FFEEF2FB"),
                                    bold = true,
                                ),
                            )
                            addView(
                                Design.text(
                                    context,
                                    // 把「几个在忙 / 一共几个」摊开写：工人数设错或漏导入，一眼就能对上。
                                    if (status.idleBuilders > 0) {
                                        "${status.busyBuilders} / ${status.builderTotal} 名在忙" +
                                            (if (ageDays != null) " · 数据是 $ageDays 天前的导出" else " · 导出后开工的记得补录")
                                    } else {
                                        "研究队列空着，可以开一项研究"
                                    },
                                    10f,
                                    Color.parseColor("#57E2EAFA"),
                                ).apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 4f), 0, 0) },
                            )
                        },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginStart = Design.dp(context, 12f)
                        },
                    )
                    addView(Components.chip(context, "建议", gold = true, small = true))
                },
            )

            if (suggestions.isEmpty()) {
                addView(
                    Design.text(context, "导入村庄数据后可以给出更准确的下一项建议。", 9.5f, Color.parseColor("#57E2EAFA")).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 12f), 0, 0)
                    },
                )
            } else {
                suggestions.take(2).forEachIndexed { index, offer ->
                    addView(
                        suggestionTile(offer),
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(context, if (index == 0) 12f else 8f)
                        },
                    )
                }
            }
        }
    }

    /** 建议项：图标 + 名称 + 等级/时长/费用小胶囊，右侧箭头提示可点。 */
    private fun AppRootView.suggestionTile(offer: UpgradeOffer): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Visuals.innerCard(context, 14f)
        setPadding(Design.dp(context, 11f), Design.dp(context, 9f), Design.dp(context, 11f), Design.dp(context, 9f))
        isClickable = true
        Design.focusable(this)
        contentDescription = "补录 ${offer.name} ${offer.levelText}"
        addView(Components.iconBox(context, if (offer.group == GROUP_BUILDING) "crown" else "flask", "gold", 26f, 14f, 9f))
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(context, offer.name, 11.5f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(Visuals.iconPill(context, "chev", offer.levelText, "gold", 8.5f))
                        addView(
                            Visuals.iconPill(context, "clock", offer.durationText, "sky", 8.5f),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                marginStart = Design.dp(context, 6f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 5f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Design.dp(context, 10f)
                marginEnd = Design.dp(context, 6f)
            },
        )
        addView(Components.icon(context, "chev", 13f, Color.parseColor("#FFFFC46B")))
        setOnClickListener { actions?.manualTask(offer) }
    }

    /** 活动倒计时 + 英雄撞上联赛的提醒。改成和计时列表同一套行样式，一列往下扫更快。 */
    internal fun AppRootView.eventCard(): View? {
        val now = System.currentTimeMillis()
        val events = GameEvents.upcoming(now, 3)
        val heroes = repo.currentAccount().pendingTasks(now).filter {
            it.dataId in 28_000_000..28_999_999 && GameEvents.heroBlockedByCwl(now, it.endAtMillis)
        }
        if (events.isEmpty() && heroes.isEmpty()) return null
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(
                        Components.groupTitle(context, "接下来"),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                    )
                    addView(
                        Components.chip(context, "参考时间", small = true),
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { leftMargin = Design.dp(context, 10f) },
                    )
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            events.forEach { event ->
                addView(
                    eventRow(event, now),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 10f)
                    },
                )
            }
            if (heroes.isNotEmpty()) {
                val names = heroes.joinToString("、") { it.name }
                addView(
                    Visuals.warningStrip(
                        context,
                        "${heroes.size} 个英雄会在联赛期间完成",
                        "$names 在联赛期间不可用",
                    ),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 10f)
                    },
                )
            }
            addView(
                Design.text(context, "具体开启时间以游戏内公告为准", 9f, Color.parseColor("#3DE2EAFA")),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 11f)
                },
            )
        }
    }

    /** 单条活动：与计时行同一套排版（左图标、中间标题/提示、右侧时间），高度对齐更好扫。 */
    private fun AppRootView.eventRow(event: GameEvent, now: Long): View = LinearLayout(context).apply {
        val ongoing = event.isOngoing(now)
        val tone = if (ongoing) "mint" else "gold"
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        addView(
            Components.iconBox(
                context,
                when (event.id) {
                    "cwl" -> "sword"
                    "raid" -> "shield"
                    "clan_games" -> "spark"
                    else -> "crown"
                },
                tone,
                38f,
                30f,
                12f,
            ),
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    Design.text(context, shortEventTitle(event), 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    Design.text(
                        context,
                        if (ongoing) "至 ${GameEvents.formatClock(event.endAtMillis)}" else shortEventHint(event),
                        10f,
                        Color.parseColor(if (ongoing) "#FF5FE3C0" else "#57E2EAFA"),
                    ).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 5f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 8f), 0)
            },
        )
        addView(
            Design.text(
                context,
                if (ongoing) "进行中" else GameEvents.formatCountdown(now, event.startAtMillis).removeSuffix("后"),
                12.5f,
                Visuals.accent(tone),
                bold = true,
            ).apply {
                gravity = Gravity.END
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(Design.dp(context, 96f), ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    /** 活动名压到两三个字，小卡里才不会挤成两行。 */
    private fun shortEventTitle(event: GameEvent): String = when (event.id) {
        "cwl" -> "部落联赛"
        "raid" -> "突袭周末"
        "clan_games" -> "部落竞赛"
        "season" -> "赛季结算"
        else -> event.title
    }

    /** 一句话节奏提示，替换掉原来过长会被截断的 hint。 */
    private fun shortEventHint(event: GameEvent): String = when (event.id) {
        "cwl" -> "1 日报名 · 11 日结算"
        "raid" -> "周五 15 点开"
        "clan_games" -> "22 日起 6 天"
        "season" -> "月底结算"
        else -> event.hint
    }
