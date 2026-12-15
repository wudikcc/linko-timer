package com.cocplus.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import com.cocplus.app.R
import com.cocplus.app.design.Design
import com.cocplus.app.update.AppVersion
import com.cocplus.app.update.UpdateConfig
import java.util.Calendar

class AboutDialog(
    private val activity: Activity,
    private val host: DialogHost,
    private val onCheckUpdate: () -> Unit = {},
) {

    private data class Feature(val icon: String, val tone: String, val title: String, val desc: String)

    fun openAbout() {
        if (host.isShowing()) return
        val versionName = Design.versionName(activity).ifBlank { "?" }
        // 检查更新需要先关掉本弹窗再打开更新弹窗，用标记在 onDismiss 里接续。
        var pendingCheckUpdate = false
        val (dialog, root) = host.createDialog(
            activity.getString(R.string.about_title),
            activity.getString(R.string.about_subtitle, versionName),
            440f,
            stickyHeader = true,
            footer = { d ->
                buildFooter(d) {
                    pendingCheckUpdate = true
                    d.dismiss()
                }
            },
        )

        root.addView(buildHero(versionName))
        root.addView(buildIntro(), matchWidth(top = 12f))

        root.addView(Components.groupTitle(activity, "核心能力"), matchWidth(top = 16f))
        root.addView(buildFeatureGrid(), matchWidth(top = 10f))

        root.addView(Components.groupTitle(activity, "数据与说明"), matchWidth(top = 16f))
        root.addView(buildCredits(), matchWidth(top = 10f))
        root.addView(buildDisclaimer(), matchWidth(top = 10f))

        val year = Calendar.getInstance().get(Calendar.YEAR)
        root.addView(
            Design.text(activity, "© $year 临刻 · 仅供学习与交流", 9f, Color.parseColor("#66E2EAFA")).apply {
                gravity = Gravity.CENTER
            },
            matchWidth(top = 14f),
        )

        // 内容较长：限制在屏幕约 2/3 高度内，其余内容在弹窗内部滚动。
        host.show(dialog, 440f, heightFraction = 0.66f, onDismiss = {
            if (pendingCheckUpdate) onCheckUpdate()
        })
    }

    private fun matchWidth(top: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            if (top > 0f) topMargin = Design.dp(activity, top)
        }

    private fun buildHero(versionName: String): View = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(activity, 18f, gold = true)
        setPadding(Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f), Design.dp(activity, 14f))
        addView(
            ImageView(activity).apply {
                setImageResource(R.mipmap.ic_launcher)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 56f), Design.dp(activity, 56f))
            },
        )
        addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(
                            Design.text(
                                activity,
                                "临刻",
                                20f,
                                Color.parseColor("#FFEEF2FB"),
                                bold = true,
                                letterSpacing = 0.04f,
                            ),
                        )
                        addView(
                            Components.chip(activity, "V$versionName", gold = true, small = true),
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { leftMargin = Design.dp(activity, 8f) },
                        )
                    },
                )
                addView(
                    Design.text(
                        activity,
                        "LINKO TIMER",
                        8.5f,
                        Color.parseColor("#C7FFC46B"),
                        bold = true,
                        letterSpacing = 0.2f,
                    ),
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = Design.dp(activity, 5f) },
                )
                addView(
                    Design.text(
                        activity,
                        activity.getString(R.string.home_subtitle),
                        11f,
                        Color.parseColor("#B8E2EAFA"),
                    ),
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = Design.dp(activity, 6f) },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = Design.dp(activity, 13f)
            },
        )
    }

    private fun buildIntro(): View =
        Design.text(
            activity,
            "导入游戏内导出的村庄 JSON，临刻会自动算出建筑、兵种、法术、英雄、战宠与装备的完工时间；到点通过系统通知提醒你，不用再盯着倒计时。",
            11.5f,
            Color.parseColor("#B8E2EAFA"),
        ).apply {
            setLineSpacing(0f, 1.25f)
        }

    private fun buildFeatureGrid(): View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val features = listOf(
            Feature("clock", "gold", "精确计时", "按剩余秒数算完工"),
            Feature("bell", "mint", "到点提醒", "精确闹钟，不常驻"),
            Feature("world", "sky", "离线数据", "费用时长查得到"),
            Feature("window", "violet", "桌面组件", "桌面直达下一个完工"),
            Feature("user", "gold", "多账号", "计时彼此独立"),
            Feature("share", "mint", "分享卡片", "进度图发到部落群"),
        )
        features.chunked(2).forEachIndexed { rowIndex, rowItems ->
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowItems.forEachIndexed { columnIndex, feature ->
                        addView(
                            featureTile(feature),
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (columnIndex > 0) leftMargin = Design.dp(activity, 8f)
                            },
                        )
                    }
                    if (rowItems.size == 1) {
                        addView(
                            View(activity),
                            LinearLayout.LayoutParams(0, 1, 1f).apply { leftMargin = Design.dp(activity, 8f) },
                        )
                    }
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { if (rowIndex > 0) topMargin = Design.dp(activity, 8f) },
            )
        }
    }

    private fun featureTile(feature: Feature): View = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Visuals.innerCard(activity, 13f)
        setPadding(Design.dp(activity, 10f), Design.dp(activity, 10f), Design.dp(activity, 10f), Design.dp(activity, 10f))
        addView(Components.iconBox(activity, feature.icon, feature.tone, 28f, 14f, 9f))
        addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(activity, feature.title, 11f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    Design.text(activity, feature.desc, 9f, Color.parseColor("#80E2EAFA")).apply {
                        maxLines = 2
                        minLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setLineSpacing(0f, 1.1f)
                    },
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = Design.dp(activity, 3f) },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = Design.dp(activity, 8f)
            },
        )
    }

    private fun buildCredits(): View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = Visuals.innerCard(activity, 14f)
        setPadding(Design.dp(activity, 12f), Design.dp(activity, 11f), Design.dp(activity, 12f), Design.dp(activity, 11f))
        val rows = listOf(
            Triple("升级数据", "费用与时长来自 ClashKingAssets 客户端静态数据", "gold"),
            Triple("图标素材", "源自游戏客户端，版权归 Supercell 所有", "sky"),
            Triple("本机存储", "账号、计时与设置只保存在本机，不上传服务器", "mint"),
            Triple("提醒方式", "本地精确闹钟，不常驻后台、不持有唤醒锁", "violet"),
        )
        rows.forEachIndexed { index, (title, detail, tone) ->
            addView(
                creditRow(title, detail, tone),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { if (index > 0) topMargin = Design.dp(activity, 9f) },
            )
        }
    }

    private fun creditRow(title: String, detail: String, tone: String): View = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(
            Visuals.dot(activity, tone, 5f),
            LinearLayout.LayoutParams(Design.dp(activity, 5f), Design.dp(activity, 5f)).apply {
                topMargin = Design.dp(activity, 4f)
                rightMargin = Design.dp(activity, 9f)
            },
        )
        addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(Design.text(activity, title, 10.5f, Color.parseColor("#FFEEF2FB"), bold = true))
                addView(
                    Design.text(activity, detail, 9.5f, Color.parseColor("#8FE2EAFA")).apply {
                        setLineSpacing(0f, 1.15f)
                    },
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = Design.dp(activity, 2f) },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
    }

    private fun buildDisclaimer(): View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = Visuals.innerCard(activity, 12f, gold = true)
        setPadding(Design.dp(activity, 11f), Design.dp(activity, 10f), Design.dp(activity, 11f), Design.dp(activity, 10f))
        addView(
            Design.text(
                activity,
                "临刻是非官方粉丝工具，与 Supercell 没有任何关联；《部落冲突》名称、图标及游戏素材版权归 Supercell 所有。",
                9.5f,
                Color.parseColor("#B8E2EAFA"),
            ).apply { setLineSpacing(0f, 1.2f) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    /** 固定在弹窗底部的操作区：两个按钮并排，上方一条细分隔线，不随正文滚动。 */
    private fun buildFooter(dialog: Dialog, onCheckUpdate: () -> Unit): View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(Design.dp(activity, 24f), Design.dp(activity, 12f), Design.dp(activity, 24f), Design.dp(activity, 20f))
        addView(
            View(activity).apply { setBackgroundColor(Color.parseColor("#14FFFFFF")) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Design.dp(activity, 1f)).apply {
                bottomMargin = Design.dp(activity, 12f)
            },
        )
        addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    Components.primaryButton(activity, "检查更新", withIcon = "download").apply {
                        setOnClickListener { onCheckUpdate() }
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                addView(
                    Components.secondaryButton(activity, "GitHub 仓库", withIcon = "world").apply {
                        setOnClickListener { openRepo() }
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = Design.dp(activity, 10f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    private fun openRepo() {
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateConfig.REPO_URL)))
        }.onFailure {
            Toast.makeText(activity, "无法打开浏览器，请访问 ${UpdateConfig.REPO_URL}", Toast.LENGTH_LONG).show()
        }
    }
}
