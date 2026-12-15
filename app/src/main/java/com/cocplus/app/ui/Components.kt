package com.cocplus.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.cocplus.app.R
import com.cocplus.app.design.Design

object Components {

    fun glass(context: Context, radius: Float = 22f, gold: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(context, radius).toFloat()
            if (gold) {
                setColors(intArrayOf(Color.parseColor("#33FFBE64"), Color.parseColor("#0EFFFFFF"), Color.parseColor("#05FFFFFF")))
                orientation = GradientDrawable.Orientation.TL_BR
                setStroke(Design.dp(context, 1f), Color.parseColor("#42FFCB82"))
            } else {
                setColors(intArrayOf(Color.parseColor("#1DFFFFFF"), Color.parseColor("#0BFFFFFF"), Color.parseColor("#06FFFFFF")))
                orientation = GradientDrawable.Orientation.TL_BR
                setStroke(Design.dp(context, 1f), Color.parseColor("#21FFFFFF"))
            }
        }

    fun icon(context: Context, name: String, sizeDp: Float, color: Int): ImageView =
        ImageView(context).apply {
            setImageResource(Design.icon(context, name))
            layoutParams = LinearLayout.LayoutParams(Design.dp(context, sizeDp), Design.dp(context, sizeDp))
            runCatching { drawable.setTint(color) }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

    fun iconBox(context: Context, name: String, tone: String, boxDp: Float, iconDp: Float, radiusDp: Float): FrameLayout =
        FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(Design.dp(context, boxDp), Design.dp(context, boxDp))
            background = Design.iconBoxDrawable(context, tone, radiusDp)
            val image = icon(
                context,
                name,
                iconDp,
                ContextCompat.getColor(context, when (tone) {
                    "violet" -> R.color.violet_hi
                    "mint" -> R.color.mint
                    "sky" -> R.color.sky
                    else -> R.color.gold
                }),
            )
            image.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
            addView(image)
        }

    fun chip(context: Context, label: String, gold: Boolean = false, mint: Boolean = false, small: Boolean = false): TextView =
        Design.text(
            context,
            label,
            if (small) 8.5f else 10f,
            when {
                gold -> Color.parseColor("#FFFFC46B")
                mint -> Color.parseColor("#FF5FE3C0")
                else -> Color.parseColor("#FFE2EAFA")
            },
            bold = true,
        ).apply {
            // 行内空间被挤时宁可省略，也不要竖着折成两行。
            maxLines = 1
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 999f).toFloat()
                setColor(
                    when {
                        gold -> Color.parseColor("#1AFFC46B")
                        mint -> Color.parseColor("#175FE3C0")
                        else -> Color.parseColor("#0FFFFFFF")
                    }
                )
                setStroke(
                    Design.dp(context, 1f),
                    when {
                        gold -> Color.parseColor("#47FFC46B")
                        mint -> Color.parseColor("#425FE3C0")
                        else -> Color.parseColor("#1FFFFFFF")
                    },
                )
            }
            setPadding(
                Design.dp(context, if (small) 7f else 9f),
                Design.dp(context, if (small) 2f else 4f),
                Design.dp(context, if (small) 7f else 9f),
                Design.dp(context, if (small) 2f else 4f),
            )
        }

    fun primaryButton(context: Context, label: String, withIcon: String? = null): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = Design.dp(context, 41f)
            setPadding(Design.dp(context, 16f), Design.dp(context, 10f), Design.dp(context, 16f), Design.dp(context, 10f))
            background = goldGradient(context, 13f)
            isClickable = true
            Design.focusable(this)
            if (withIcon != null) {
                addView(icon(context, withIcon, 14f, Color.parseColor("#FF261704")).apply {
                    (layoutParams as LinearLayout.LayoutParams).setMargins(0, 0, Design.dp(context, 5f), 0)
                })
            }
            addView(Design.text(context, label, 11f, Color.parseColor("#FF261704"), bold = true))
        }

    fun secondaryButton(context: Context, label: String, withIcon: String? = null): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = Design.dp(context, 41f)
            setPadding(Design.dp(context, 14f), Design.dp(context, 10f), Design.dp(context, 14f), Design.dp(context, 10f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 13f).toFloat()
                setColor(Color.parseColor("#0EFFFFFF"))
                setStroke(Design.dp(context, 1f), Color.parseColor("#21FFFFFF"))
            }
            isClickable = true
            Design.focusable(this)
            if (withIcon != null) {
                addView(icon(context, withIcon, 14f, Color.parseColor("#FFEEF2FB")).apply {
                    (layoutParams as LinearLayout.LayoutParams).setMargins(0, 0, Design.dp(context, 5f), 0)
                })
            }
            addView(Design.text(context, label, 11f, Color.parseColor("#FFEEF2FB"), bold = true))
        }

    fun goldGradient(context: Context, radius: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(context, radius).toFloat()
            setColors(intArrayOf(Color.parseColor("#FFFFE0AC"), Color.parseColor("#FFFFB454")))
            orientation = GradientDrawable.Orientation.TL_BR
        }

    /**
     * 弹窗头部：标题 + 紧跟标题的附加内容（等级徽章等）+ 关闭按钮，下面可跟一行副标题。
     * extra 与标题同处一行、垂直居中，不再单独占一行，避免标题区留出一大片空白。
     * extra 宽度不可知，所以用 titleMaxWidthDp 限制标题自身宽度：长名字省略，不会把关闭按钮挤出屏幕。
     */
    fun dialogHeader(
        context: Context,
        title: String,
        subtitle: String,
        extra: View? = null,
        titleMaxWidthDp: Float? = null,
        compact: Boolean = false,
        onClose: () -> Unit,
    ): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(
                        Design.text(
                            context,
                            title,
                            if (compact) 16f else 18f,
                            Color.parseColor("#FFEEF2FB"),
                            bold = true,
                            letterSpacing = 0.04f,
                        ).apply {
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            if (titleMaxWidthDp != null) maxWidth = Design.dp(context, titleMaxWidthDp)
                        },
                        // 没有附加内容时标题自己吃掉剩余宽度（长标题省略），有徽章时靠 maxWidth 收窄。
                        LinearLayout.LayoutParams(
                            if (extra == null) 0 else ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            if (extra == null) 1f else 0f,
                        ),
                    )
                    if (extra != null) {
                        addView(
                            extra,
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { leftMargin = Design.dp(context, 10f) },
                        )
                        // 徽章之后吃掉剩余空间，关闭按钮贴右；没有徽章时标题本身已占满，再放 spacer 会把标题挤窄。
                        addView(
                            View(context),
                            LinearLayout.LayoutParams(0, 1, 1f),
                        )
                    }
                    val closeSize = if (compact) 28f else 34f
                    addView(
                        FrameLayout(context).apply {
                            background = glass(context, if (compact) 11f else 14f, gold = true)
                            isClickable = true
                            Design.focusable(this)
                            contentDescription = "关闭$title"
                            addView(icon(context, "close", if (compact) 14f else 17f, Color.parseColor("#FFEEF2FB")).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    Gravity.CENTER,
                                )
                            })
                            setOnClickListener { onClose() }
                        },
                        LinearLayout.LayoutParams(Design.dp(context, closeSize), Design.dp(context, closeSize)).apply {
                            leftMargin = Design.dp(context, 12f)
                        },
                    )
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            if (subtitle.isNotBlank()) {
                addView(
                    Design.text(context, subtitle, if (compact) 10.5f else 11.5f, Color.parseColor("#99E2EAFA")),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, if (compact) 3f else 7f)
                    },
                )
            }
        }

    fun groupTitle(context: Context, label: String, tablet: Boolean = false): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(
                View(context).apply { background = goldGradient(context, 2f) },
                LinearLayout.LayoutParams(Design.dp(context, 3f), Design.dp(context, 15f)),
            )
            addView(
                Design.text(
                    context,
                    label,
                    12f,
                    Color.argb(199, 255, 224, 172),
                    bold = true,
                    letterSpacing = 0.04f,
                ),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { leftMargin = Design.dp(context, 8f) },
            )
            addView(
                View(context).apply {
                    background = GradientDrawable().apply { setColor(Color.parseColor("#14FFFFFF")) }
                },
                LinearLayout.LayoutParams(0, Design.dp(context, 1f), 1f).apply {
                    leftMargin = Design.dp(context, 10f)
                },
            )
        }

    fun formField(context: Context, label: String, control: View): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(Design.text(context, label, 11f, Color.parseColor("#FFE2EAFA"), bold = true))
            addView(control.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = Design.dp(context, 7f) }
            })
        }

    fun inputBackground(context: Context): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = Design.dp(context, 12f).toFloat()
        setColor(Color.parseColor("#8C050C17"))
        setStroke(Design.dp(context, 1f), Color.parseColor("#21FFFFFF"))
    }

    fun dashedCard(context: Context): Drawable = DashedBorderDrawable(context)
}

class DashedBorderDrawable(context: Context) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1AFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = Design.dp(context, 1f).toFloat()
        pathEffect = DashPathEffect(floatArrayOf(Design.dp(context, 4f).toFloat(), Design.dp(context, 4f).toFloat()), 0f)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#09FFFFFF") }
    private val path = Path()
    private val radius = Design.dp(context, 16f).toFloat()

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        path.reset()
        path.addRoundRect(
            bounds.left.toFloat() + 1, bounds.top.toFloat() + 1,
            bounds.right.toFloat() - 1, bounds.bottom.toFloat() - 1,
            radius, radius, Path.Direction.CW,
        )
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
    }

    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}
