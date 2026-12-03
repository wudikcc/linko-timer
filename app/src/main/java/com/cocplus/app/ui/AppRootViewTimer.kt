package com.cocplus.app.ui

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
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.UpgradeCatalog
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
                    iconButton("plus", "导入 JSON") { actions?.openImport() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }
    internal fun AppRootView.addPhoneTimerContent(container: LinearLayout) {
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val account = repo.currentAccount()
        val now = System.currentTimeMillis()
        val ongoingTasks = account.pendingTasks(now)
        val completedTasks = account.completedTasks(now)
        var any = false
        list.addView(Components.groupTitle(context, "账号切换"))
        list.addView(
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
        if (completedTasks.isNotEmpty()) {
            any = true
            list.addView(
                Components.groupTitle(context, "已完成"),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 6f)
                },
            )
            completedTasks.forEach { task ->
                list.addView(
                    completedTaskRow(task),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 10f)
                    },
                )
            }
        }
        listOf(GROUP_BUILDING, GROUP_ARMY).forEach { group ->
            val items = ongoingTasks.filter { it.group == group }
            if (items.isEmpty()) return@forEach
            any = true
            list.addView(
                Components.groupTitle(context, if (group == GROUP_BUILDING) "建筑和英雄" else "军队升级"),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, if (list.childCount == 0) 0f else 6f)
                },
            )
            items.forEach { task ->
                list.addView(
                    phoneTaskRow(task),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 10f)
                    },
                )
            }
        }
        if (!any) {
            list.addView(
                emptyState("phone"),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 12f)
                },
            )
        }
        container.addView(
            list,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 12f)
            },
        )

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
                        "在游戏设置复制 JSON，点右上角导入按钮读取剪贴板导入",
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
        val levelRange = if (currentLevel > 0) "Lv.$currentLevel → Lv.${currentLevel + 1}" else ""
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
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        setOnClickListener { toggleTask(task.id) }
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
                if (parts.levelRange.isNotEmpty() || parts.helperAssigned) {
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            if (parts.levelRange.isNotEmpty()) {
                                addView(
                                    Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true),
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
                        },
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = Design.dp(context, 4f) },
                    )
                }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 8f), 0)
            },
        )
        addView(
            Design.text(
                context,
                Design.formatEnd(task.endAtMillis),
                14f,
                Color.parseColor("#FFE0AC"),
                bold = true,
                monospace = true,
            ).apply { gravity = Gravity.END },
            LinearLayout.LayoutParams(
                Design.dp(context, 114f),
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = Design.dp(context, 10f) },
        )
        addView(taskSwitch(task, "46"))
    }

    /** 已完成任务：只展示名称、等级与完成时间，不提供提醒开关，记录保留到下次导入 JSON。 */
    internal fun AppRootView.completedTaskRow(task: AppTask): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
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
                            addView(Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true))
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
                        ViewGroup.LayoutParams.WRAP_CONTENT,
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
                    iconButton("plus", "导入 JSON") { actions?.openImport() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 10f)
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
        val completedTasks = account.completedTasks()
        grid.addView(Components.groupTitle(context, "账号切换", tablet = true))
        grid.addView(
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
