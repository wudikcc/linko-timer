package com.cocplus.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.cocplus.app.design.Design

class PillSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    private val widthDp: Float = 46f,
    private val heightDp: Float = 28f,
    private val thumbDp: Float = 20f,
) : View(context, attrs) {

    private var checkedValue = false

    var isChecked: Boolean
        get() = checkedValue
        set(value) = setChecked(value, true)

    private val listeners = mutableListOf<(Boolean) -> Unit>()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#99FFC46B")
        strokeWidth = Design.dp(context, 2f).toFloat()
    }
    private val trackRect = RectF()
    private val strokeWidth = Design.dp(context, 1f).toFloat()
    private var thumbOffset = 0f
    private var animator: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
        isFocusableInTouchMode = true
        contentDescription = "开关"
    }

    private fun thumbSize(): Float = Design.dp(context, thumbDp).toFloat()

    private fun thumbInset(): Float = (height - thumbSize()) / 2f

    private fun travelDistance(): Float = (width - thumbSize() - 2f * thumbInset()).coerceAtLeast(0f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(Design.dp(context, widthDp), Design.dp(context, heightDp))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        trackRect.set(0f, 0f, w.toFloat(), h.toFloat())
        thumbOffset = if (isChecked) travelDistance() else 0f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = height / 2f
        val active = isChecked || animator?.isRunning == true
        val strokeInset = strokeWidth / 2f

        trackPaint.shader = null
        trackPaint.style = Paint.Style.FILL
        trackPaint.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        trackPaint.color = if (active) Color.parseColor("#FFFFB454") else Color.parseColor("#1C253347")
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint)

        trackPaint.style = Paint.Style.STROKE
        trackPaint.strokeWidth = strokeWidth
        trackPaint.color = if (active) Color.parseColor("#66FFD696") else Color.parseColor("#3F4C5F78")
        canvas.drawRoundRect(
            RectF(strokeInset, strokeInset, width - strokeInset, height - strokeInset),
            radius - strokeInset, radius - strokeInset, trackPaint,
        )
        trackPaint.style = Paint.Style.FILL

        val thumb = thumbSize()
        val inset = thumbInset()
        val left = inset + thumbOffset
        val top = inset
        thumbPaint.color = Color.WHITE
        thumbPaint.shader = if (isChecked) null else LinearGradient(
            left, top, left, top + thumb,
            intArrayOf(Color.WHITE, Color.parseColor("#C8D2E4")),
            null, Shader.TileMode.CLAMP,
        )
        thumbPaint.setShadowLayer(
            Design.dp(context, 2f).toFloat(), 0f, Design.dp(context, 1f).toFloat(), Color.parseColor("#66000000"),
        )
        canvas.drawRoundRect(RectF(left, top, left + thumb, top + thumb), thumb / 2f, thumb / 2f, thumbPaint)
        thumbPaint.shader = null
        thumbPaint.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)

        if (isFocused) {
            val focusInset = focusPaint.strokeWidth / 2f + 1f
            canvas.drawRoundRect(
                RectF(focusInset, focusInset, width - focusInset, height - focusInset),
                radius - focusInset, radius - focusInset, focusPaint,
            )
        }
    }

    override fun performClick(): Boolean {
        toggle()
        return super.performClick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isPressed = true
                return true
            }
            MotionEvent.ACTION_UP -> {
                isPressed = false
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> isPressed = false
        }
        return super.onTouchEvent(event)
    }

    fun setCheckedSilently(value: Boolean) = setChecked(value, notify = false, animate = false)

    private fun setChecked(value: Boolean, notify: Boolean, animate: Boolean = true) {
        if (checkedValue == value) return
        checkedValue = value
        if (animate) {
            animateThumb()
        } else {
            animator?.cancel()
            thumbOffset = if (value) travelDistance() else 0f
        }
        if (notify) listeners.toList().forEach { it(value) }
        invalidate()
    }

    fun toggle() {
        isChecked = !isChecked
    }

    fun addOnCheckedChangeListener(listener: (Boolean) -> Unit) {
        listeners.add(listener)
    }

    private fun animateThumb() {
        animator?.cancel()
        val target = if (isChecked) travelDistance() else 0f
        ValueAnimator.ofFloat(thumbOffset, target).apply {
            duration = 250
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                thumbOffset = it.animatedValue as Float
                invalidate()
            }
            animator = this
            start()
        }
    }
}
