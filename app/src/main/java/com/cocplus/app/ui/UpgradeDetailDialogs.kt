package com.cocplus.app.ui

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design

class UpgradeDetailDialogs(
    private val activity: Activity,
    private val host: DialogHost,
) {
    /** 状态徽章：颜色 + 图标决定这条升级现在能不能做。 */
    private data class StatusSpec(val text: String, val color: String, val icon: String)

    fun openUpgradeDetail(detail: UpgradeDetail, ongoingEndAtMillis: Long = 0L) {
        if (host.isShowing()) return
        val spec = statusSpec(detail, ongoingEndAtMillis)
        val showLevels = !detail.noUpgrade && !detail.notAvailable && !detail.dataMissing
        // 状态已经在下面的状态条里，头部只放等级徽章，避免同一个词出现两次。
        // 徽章与标题同一行（标题行右端），头部整体用紧凑间距。
        val (dialog, root) = host.createDialog(
            title = detail.name,
            subtitle = "",
            widthDp = 380f,
            headerExtra = if (showLevels) levelChips(detail) else null,
            dense = true,
        )

        val hasFigures = !detail.noUpgrade && !detail.maxLevelReached && !detail.notAvailable && !detail.dataMissing
        root.addView(statusBanner(spec))
        if (hasFigures) {
            root.addView(sectionLabel(if (detail.isBuild) "建造条件" else "升级条件", 16f, 7f))
            val rows = mutableListOf<View>()
            rows += detailRow(
                if (detail.isBuild) "建造资源" else "升级资源",
                resourceValue(detail.costText),
            )
            rows += detailRow(if (detail.isBuild) "建造时间" else "升级时间", valueText(detail.durationText))
            rows += detailRow("大本营要求", valueText(hallValue(detail.requiredHallText), highlight = detail.hallGap))
            // 没有功能建筑要求时不占一行，免得整行只有一个「—」。
            if (detail.requiredBuildingsText.isNotBlank() && detail.requiredBuildingsText != "—") {
                rows += detailRow(
                    "功能建筑要求",
                    valueText(detail.requiredBuildingsText, highlight = detail.buildingGap),
                )
            }
            root.addView(detailCard(rows))
        }

        if (detail.reasons.isNotEmpty()) {
            val settled = detail.canUpgrade || detail.noUpgrade || detail.maxLevelReached || detail.notAvailable
            root.addView(sectionLabel(if (detail.canUpgrade) "说明" else "原因", 16f, 7f))
            val color = Color.parseColor(if (settled) "#93E2EAFA" else "#FFFF9E9E")
            detail.reasons.forEach { root.addView(bulletRow(it, color, 11.5f)) }
        }
        if (detail.notes.isNotEmpty()) {
            root.addView(dashedLine())
            root.addView(sectionLabel("校验范围", 10f, 7f))
            detail.notes.forEach { root.addView(bulletRow(it, Color.parseColor("#A3E2EAFA"), 10.5f)) }
        }
        host.show(dialog, 380f)
    }

    private fun statusSpec(detail: UpgradeDetail, ongoingEndAtMillis: Long): StatusSpec {
        // 已经在跑的那一级最优先：否则会一边显示进度、一边说「可升级」。
        // 时间点与计时页同一套写法（今天/明天/后天 + HH:mm），比倒计时更好对照。
        if (ongoingEndAtMillis > 0L) {
            val endsAt = Design.formatEnd(ongoingEndAtMillis)
            return StatusSpec(
                if (detail.isBuild) "正在建造 · $endsAt 完成" else "正在升级 · $endsAt 完成",
                "#FF7CC7FF",
                "clock",
            )
        }
        return when {
            detail.noUpgrade -> StatusSpec("无需升级", "#FFB9C6DA", "info")
            detail.notAvailable -> StatusSpec("尚未开放升级", "#FFB9C6DA", "lock")
            detail.maxLevelReached -> StatusSpec("已达到最高等级 Lv.${detail.currentLevel}", "#FFFFE0AC", "crown")
            detail.canUpgrade -> StatusSpec(
                if (detail.isBuild) "按已校验条件可建造" else "按已校验条件可升级",
                "#FF5FE3C0",
                "check",
            )
            detail.isBuild -> StatusSpec("尚未建造", "#FFFFC46B", "info")
            detail.dataMissing -> StatusSpec("升级数据待补充", "#FF7CC7FF", "info")
            // 前置建筑在本等级下升得动：补上前置就能继续，用琥珀色和卡片上的「需前置」角标呼应。
            detail.prereqSolvable -> StatusSpec("需先满足前置条件", "#FFF2C48A", "lock")
            // 需要更高本、或前置本身被大本营卡住：这一档现在就是升不了，不给「需前置」的暗示。
            else -> StatusSpec("当前不可升级", "#FFFFC46B", "lock")
        }
    }

    // ---------- 头部：Lv.8 → Lv.9 ----------

    private fun levelChips(detail: UpgradeDetail): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(levelPill(if (detail.isBuild) "未建造" else "Lv.${detail.currentLevel}", highlight = false))
            addView(
                Design.text(activity, "→", 11.5f, Color.parseColor("#B3E2EAFA")).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        leftMargin = Design.dp(activity, 5f)
                        rightMargin = Design.dp(activity, 5f)
                    }
                },
            )
            addView(levelPill("Lv.${maxOf(1, detail.nextLevel)}", highlight = true))
        }

    /** 标题行右侧的等级徽章。字号/内边距偏小，给长名字留够宽度，避免 18sp 标题被省略。 */
    private fun levelPill(text: String, highlight: Boolean): TextView =
        Design.text(
            activity,
            text,
            if (highlight) 11f else 10.5f,
            if (highlight) Color.parseColor("#FF261704") else Color.parseColor("#B9E2EAFA"),
            bold = true,
            letterSpacing = 0.02f,
        ).apply {
            maxLines = 1
            background = if (highlight) {
                Components.goldGradient(activity, 999f)
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = Design.dp(activity, 999f).toFloat()
                    setColor(Color.parseColor("#14FFFFFF"))
                    setStroke(Design.dp(activity, 1f), Color.parseColor("#24FFFFFF"))
                }
            }
            setPadding(
                Design.dp(activity, if (highlight) 9f else 8f),
                Design.dp(activity, if (highlight) 3.5f else 3f),
                Design.dp(activity, if (highlight) 9f else 8f),
                Design.dp(activity, if (highlight) 3.5f else 3f),
            )
        }

    // ---------- 状态条 ----------

    private fun statusBanner(spec: StatusSpec): View {
        val tint = Color.parseColor(spec.color)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LayerDrawable(arrayOf(solidBase(12f), tintedGlass(tint, 12f)))
            setPadding(
                Design.dp(activity, 10f),
                Design.dp(activity, 9f),
                Design.dp(activity, 10f),
                Design.dp(activity, 9f),
            )
            addView(
                FrameLayout(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 26f), Design.dp(activity, 26f))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(argb(0x2E, tint))
                        setStroke(Design.dp(activity, 1f), argb(0x59, tint))
                    }
                    addView(
                        ImageView(activity).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                Design.dp(activity, 14f),
                                Design.dp(activity, 14f),
                                Gravity.CENTER,
                            )
                            setImageResource(Design.icon(activity, spec.icon))
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            runCatching { drawable.setTint(tint) }
                        },
                    )
                },
            )
            addView(
                Design.text(activity, spec.text, 13f, tint, bold = true).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    letterSpacing = 0.01f
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = Design.dp(activity, 9f)
                },
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Design.dp(activity, 2f) }
        }
    }

    // ---------- 条件卡片：一张卡、四行、细分隔线 ----------

    private fun detailCard(rows: List<View>): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = LayerDrawable(arrayOf(solidBase(14f), Components.glass(activity, 14f)))
            setPadding(0, Design.dp(activity, 3f), 0, Design.dp(activity, 3f))
            rows.forEachIndexed { index, row ->
                if (index > 0) addView(hairline())
                addView(row)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Design.dp(activity, 8f) }
        }

    private fun detailRow(label: String, value: View): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                Design.dp(activity, 14f),
                Design.dp(activity, 11f),
                Design.dp(activity, 14f),
                Design.dp(activity, 11f),
            )
            addView(
                Design.text(activity, label, 11f, Color.parseColor("#99E2EAFA")),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(
                value,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = Design.dp(activity, 10f)
                },
            )
        }

    private fun hairline(): View =
        View(activity).apply {
            setBackgroundColor(Color.parseColor("#12FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                leftMargin = Design.dp(activity, 14f)
                rightMargin = Design.dp(activity, 14f)
            }
        }

    /** 前置没满足的那一行用琥珀色点出来，和「需前置」角标同一套语义。 */
    private fun valueText(text: String, highlight: Boolean = false): TextView {
        val muted = text == "—" || text == "未标注"
        val color = when {
            highlight -> "#FFF2C48A"
            muted -> "#8CE2EAFA"
            else -> "#FFEEF2FB"
        }
        return Design.text(
            activity,
            text,
            12.5f,
            Color.parseColor(color),
            bold = !muted,
        ).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.END
            setLineSpacing(Design.dp(activity, 1f).toFloat(), 1f)
        }
    }

    /** 「大本营要求 / 大本营 12 级」里的重复前缀去掉，只留等级。 */
    private fun hallValue(text: String): String = when {
        text.startsWith("建筑大师大本营 ") -> text.removePrefix("建筑大师大本营 ")
        text.startsWith("大本营 ") -> text.removePrefix("大本营 ")
        else -> text
    }

    /** 圣水/金币按资源色做成小胶囊，一眼能看出花的是哪种资源。 */
    private fun resourceValue(costText: String): View {
        val alt = costText.contains("（二选一）")
        val segments = costText
            .replace("（二选一）", "")
            .split(" + ", " 或 ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val parsed = segments.mapNotNull { segment ->
            val space = segment.lastIndexOf(' ')
            if (space <= 0) return@mapNotNull null
            val name = segment.substring(0, space).trim()
            val amount = segment.substring(space + 1).trim()
            val tone = RESOURCE_TONES[name] ?: return@mapNotNull null
            Triple(name, amount, Color.parseColor(tone))
        }
        // 资源种类多或叫不出名字时退回纯文本，避免横向挤爆。
        if (parsed.isEmpty() || parsed.size != segments.size || parsed.size > 2) return valueText(costText)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            parsed.forEachIndexed { index, (name, amount, tone) ->
                if (index > 0) {
                    addView(
                        Design.text(activity, if (alt) "或" else "+", 10f, Color.parseColor("#8CE2EAFA")).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply {
                                leftMargin = Design.dp(activity, 6f)
                                rightMargin = Design.dp(activity, 6f)
                            }
                        },
                    )
                }
                addView(resourceChip("$name $amount", tone))
            }
            if (alt) {
                addView(
                    Design.text(activity, "二选一", 9.5f, Color.parseColor("#8CE2EAFA")).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { leftMargin = Design.dp(activity, 6f) }
                    },
                )
            }
        }
    }

    private fun resourceChip(text: String, tint: Int): TextView =
        Design.text(activity, text, 11f, tint, bold = true).apply {
            maxLines = 1
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(activity, 999f).toFloat()
                setColor(argb(0x1A, tint))
                setStroke(Design.dp(activity, 1f), argb(0x40, tint))
            }
            setPadding(
                Design.dp(activity, 8f),
                Design.dp(activity, 3.5f),
                Design.dp(activity, 8f),
                Design.dp(activity, 3.5f),
            )
        }

    // ---------- 小标题 / 条目 / 分隔线 ----------

    private fun sectionLabel(text: String, topDp: Float, bottomDp: Float): View =
        Components.groupTitle(activity, text).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = Design.dp(activity, topDp)
                bottomMargin = Design.dp(activity, bottomDp)
            }
        }

    /** 项目符号单独占位，长句换行时能对齐到首字，不会顶到最左边。 */
    private fun bulletRow(text: String, color: Int, sizeSp: Float): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                Design.text(activity, "•", sizeSp - 1f, Color.parseColor("#59E2EAFA")).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        Design.dp(activity, 9f),
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                },
            )
            addView(
                Design.text(activity, text, sizeSp, color).apply {
                    setLineSpacing(Design.dp(activity, 3f).toFloat(), 1f)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = Design.dp(activity, 3f)
                    rightMargin = Design.dp(activity, 2f)
                },
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Design.dp(activity, 6f) }
        }

    private fun dashedLine(): View =
        View(activity).apply {
            background = object : Drawable() {
                private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1FFFFFFF")
                    style = Paint.Style.STROKE
                    strokeWidth = Design.dp(activity, 1f).toFloat()
                    pathEffect = DashPathEffect(
                        floatArrayOf(
                            Design.dp(activity, 3f).toFloat(),
                            Design.dp(activity, 4f).toFloat(),
                        ),
                        0f,
                    )
                }

                override fun draw(canvas: Canvas) {
                    val y = bounds.height() / 2f
                    canvas.drawLine(bounds.left.toFloat(), y, bounds.right.toFloat(), y, paint)
                }

                override fun setAlpha(alpha: Int) {}

                override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}

                @Suppress("DEPRECATION")
                override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Design.dp(activity, 7f),
            ).apply { topMargin = Design.dp(activity, 14f) }
        }

    private fun tintedGlass(tint: Int, radius: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(activity, radius).toFloat()
            setColors(intArrayOf(argb(0x33, tint), argb(0x14, tint), argb(0x0A, tint)))
            orientation = GradientDrawable.Orientation.TL_BR
            setStroke(Design.dp(activity, 1f), argb(0x4D, tint))
        }

    /** 弹窗背景本身半透明，卡片再叠一层就会透出后面的列表，这里先垫一层近实色。 */
    private fun solidBase(radius: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(activity, radius).toFloat()
            setColors(intArrayOf(Color.parseColor("#FF131B2B"), Color.parseColor("#FF0B111C")))
            orientation = GradientDrawable.Orientation.TL_BR
            setStroke(Design.dp(activity, 1f), Color.parseColor("#1FFFFFFF"))
        }

    private fun argb(alpha: Int, color: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    private companion object {
        /** 资源 → 游戏里的配色：金币金、圣水紫、重油薄荷、矿石蓝、宝石绿。 */
        val RESOURCE_TONES = mapOf(
            "金币" to "#FFFFC46B",
            "建筑大师金币" to "#FFFFC46B",
            "圣水" to "#FFD58CFF",
            "建筑大师圣水" to "#FFD58CFF",
            "暗黑重油" to "#FF5FE3C0",
            "闪亮矿石" to "#FF7CC7FF",
            "璀璨矿石" to "#FFBDB1FF",
            "星辉矿石" to "#FFFFE0AC",
            "宝石" to "#FF7ED957",
        )
    }
}
