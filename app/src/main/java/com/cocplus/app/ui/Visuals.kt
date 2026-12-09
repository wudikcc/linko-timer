package com.cocplus.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.cocplus.app.design.Design

/**
 * P0/P1 新增界面的视觉零件：进度环、细进度条、统计块、图标胶囊、警示条。
 * 目的：别再让卡片变成一串灰字，尽量用形状、颜色和留白表达层级。
 */
internal object Visuals {

    /** 语气色：与 iconBox / chip 的 tone 保持一致。 */
    fun accent(tone: String): Int = when (tone) {
        "mint" -> Color.parseColor("#FF5FE3C0")
        "sky" -> Color.parseColor("#FF7CC7FF")
        "violet" -> Color.parseColor("#FFC79BFF")
        "danger" -> Color.parseColor("#FFFF8F8F")
        else -> Color.parseColor("#FFFFC46B")
    }

    fun accentSoft(tone: String): Int = when (tone) {
        "mint" -> Color.parseColor("#1F5FE3C0")
        "sky" -> Color.parseColor("#1F7CC7FF")
        "violet" -> Color.parseColor("#1FC79BFF")
        "danger" -> Color.parseColor("#24FF8F8F")
        else -> Color.parseColor("#1FFFC46B")
    }

    /** 细进度条：轨道 + 金色渐变填充，用于「剩余进度」。percent 为动态取值，便于刷新。 */
    fun progressBar(
        context: Context,
        percent: Float,
        heightDp: Float = 5f,
        tone: String = "gold",
    ): View = progressBar(context, heightDp, tone) { percent }

    fun progressBar(
        context: Context,
        heightDp: Float,
        tone: String = "gold",
        percent: () -> Float,
    ): View =
        object : View(context) {
            private val radius = Design.dp(context, heightDp).toFloat() / 2f
            private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1FFFFFFF")
            }
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f) return
                canvas.drawRoundRect(0f, 0f, w, h, radius, radius, trackPaint)
                val filled = w * percent().coerceIn(0f, 1f)
                if (filled <= 0f) return
                fillPaint.shader = LinearGradient(
                    0f, 0f, w, 0f,
                    if (tone == "mint") Color.parseColor("#FF8FF2DC") else Color.parseColor("#FFFFE0AC"),
                    if (tone == "mint") Color.parseColor("#FF3CCFAE") else Color.parseColor("#FFFFB454"),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(0f, 0f, filled, h, radius, radius, fillPaint)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Design.dp(context, heightDp))
        }

    /**
     * 环形进度：给「进行中的活动」用，比一行文字更直观。
     * percent 0..1，中心可留空或塞一个短文本（例如剩余天数）。
     */
    fun ring(
        context: Context,
        percent: Float,
        sizeDp: Float,
        strokeDp: Float = 3.5f,
        tone: String = "gold",
    ): View = object : View(context) {
        private val stroke = Design.dp(context, strokeDp).toFloat()
        private val bounds = RectF()
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#1FFFFFFF")
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }

        override fun onDraw(canvas: Canvas) {
            val inset = stroke / 2f
            bounds.set(inset, inset, width - inset, height - inset)
            canvas.drawArc(bounds, -90f, 360f, false, trackPaint)
            val sweep = percent.coerceIn(0f, 1f) * 360f
            if (sweep <= 0f) return
            arcPaint.shader = LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.bottom,
                accent("gold").let { if (tone == "mint") Color.parseColor("#FF8FF2DC") else Color.parseColor("#FFFFE0AC") },
                if (tone == "mint") Color.parseColor("#FF3CCFAE") else Color.parseColor("#FFFFB454"),
                Shader.TileMode.CLAMP,
            )
            canvas.drawArc(bounds, -90f, sweep, false, arcPaint)
        }
    }.apply {
        layoutParams = LinearLayout.LayoutParams(Design.dp(context, sizeDp), Design.dp(context, sizeDp))
    }

    /** 统计块：上面小标签，下面大数字，用来替代「一行灰字」。 */
    fun statTile(context: Context, label: String, value: String, unit: String, tone: String = "gold"): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 13f).toFloat()
                setColor(Color.parseColor("#0DFFFFFF"))
                setStroke(Design.dp(context, 1f), Color.parseColor("#14FFFFFF"))
            }
            setPadding(Design.dp(context, 11f), Design.dp(context, 9f), Design.dp(context, 11f), Design.dp(context, 9f))
            addView(Design.text(context, label, 8.5f, Color.parseColor("#80E2EAFA"), letterSpacing = 0.06f))
            addView(
                Design.text(context, value, 15f, accent(tone), bold = true).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 4f), 0, 0)
                },
            )
            addView(
                Design.text(context, unit, 8.5f, Color.parseColor("#57E2EAFA")).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 3f), 0, 0)
                },
            )
        }

    /** 图标胶囊：小图标 + 短文本，比纯文字有力。 */
    fun iconPill(context: Context, icon: String, text: String, tone: String = "gold", sizeSp: Float = 9.5f): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 999f).toFloat()
                setColor(accentSoft(tone))
                setStroke(Design.dp(context, 1f), accent(tone).let { (it and 0x00FFFFFF) or 0x40000000 })
            }
            setPadding(Design.dp(context, 7f), Design.dp(context, 3f), Design.dp(context, 9f), Design.dp(context, 3f))
            addView(Components.icon(context, icon, 10f, accent(tone)))
            addView(
                Design.text(context, text, sizeSp, accent(tone), bold = true).apply {
                    maxLines = 1
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(context, 4f), 0, 0, 0)
                },
            )
        }

    /** 费用胶囊：按资源类型上色，比一串「· 圣水 310万」更好扫。 */
    fun costPill(context: Context, costText: String): View {
        val tone = when {
            costText.startsWith("金币") -> "gold"
            costText.startsWith("圣水") -> "violet"
            else -> "mint"
        }
        return iconPill(context, "bolt", costText, tone, 8.5f)
    }

    /** 嵌套卡片：比 glass 更轻，用在卡片内部再分层。 */
    fun innerCard(context: Context, radius: Float = 13f, gold: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(context, radius).toFloat()
            if (gold) {
                setColor(Color.parseColor("#12FFC46B"))
                setStroke(Design.dp(context, 1f), Color.parseColor("#33FFC46B"))
            } else {
                setColor(Color.parseColor("#0DFFFFFF"))
                setStroke(Design.dp(context, 1f), Color.parseColor("#14FFFFFF"))
            }
        }

    /** 小圆点：列表前的时间/状态标记。 */
    fun dot(context: Context, tone: String, sizeDp: Float = 6f): View = View(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent(tone))
        }
        layoutParams = LinearLayout.LayoutParams(Design.dp(context, sizeDp), Design.dp(context, sizeDp))
    }

    /** 警示条：红调卡片，替代一行裸红字。 */
    fun warningStrip(context: Context, title: String, detail: String? = null): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 13f).toFloat()
                setColor(Color.parseColor("#1AFF6B6B"))
                setStroke(Design.dp(context, 1f), Color.parseColor("#38FF8F8F"))
            }
            setPadding(Design.dp(context, 11f), Design.dp(context, 9f), Design.dp(context, 11f), Design.dp(context, 9f))
            addView(Components.icon(context, "bell", 12f, Color.parseColor("#FFFF8F8F")).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 1f), Design.dp(context, 8f), 0)
            })
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(Design.text(context, title, 10.5f, Color.parseColor("#FFFFC9C9"), bold = true))
                    if (!detail.isNullOrBlank()) {
                        addView(
                            Design.text(context, detail, 9f, Color.parseColor("#B3FFB4B4")).apply {
                                maxLines = 2
                                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 3f), 0, 0)
                            },
                        )
                    }
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
        }
}
