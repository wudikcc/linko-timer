package com.cocplus.app.design

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import com.cocplus.app.R
import com.cocplus.app.data.AppState
import com.cocplus.model.ReminderLeads
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

object Design {

    /** 从安装包读取 versionName，打包时注入的版本号会自动显示，无需手改字符串。 */
    fun versionName(context: Context): String = runCatching {
        val manager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(context.packageName, 0)
        }
        info.versionName.orEmpty()
    }.getOrDefault("")

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).roundToInt()

    fun dp(context: Context, value: Int): Int = dp(context, value.toFloat())

    fun statusBarHeight(context: Context): Int {
        val resourceId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) context.resources.getDimensionPixelSize(resourceId) else 0
    }

    fun icon(context: Context, name: String): Int = when (name) {
        "clock" -> R.drawable.ic_nav_timer
        "list" -> R.drawable.ic_list
        "bell" -> R.drawable.ic_bell
        "user" -> R.drawable.ic_nav_user
        "crown" -> R.drawable.ic_crown
        "sword" -> R.drawable.ic_sword
        "flask" -> R.drawable.ic_flask
        "bolt" -> R.drawable.ic_bolt
        "shield" -> R.drawable.ic_shield
        "check" -> R.drawable.ic_check
        "plus" -> R.drawable.ic_plus
        "chev" -> R.drawable.ic_chev
        "chevron" -> R.drawable.ic_chevron
        "left" -> R.drawable.ic_left
        "window" -> R.drawable.ic_window
        "info" -> R.drawable.ic_info
        "settings" -> R.drawable.ic_settings
        "edit" -> R.drawable.ic_edit
        "delete" -> R.drawable.ic_delete
        "more" -> R.drawable.ic_more
        "share" -> R.drawable.ic_share
        "theme" -> R.drawable.ic_theme
        "download" -> R.drawable.ic_download
        "world" -> R.drawable.ic_world
        "lock" -> R.drawable.ic_lock
        "close" -> R.drawable.ic_close
        else -> R.drawable.ic_clock
    }

    fun toneColors(context: Context, tone: String): Triple<Int, Int, Int> {
        val res = context.resources
        return when (tone) {
            "violet" -> Triple(
                res.getColor(R.color.violet, null),
                res.getColor(R.color.violet_hi, null),
                res.getColor(R.color.violet, null),
            )
            "mint" -> Triple(
                res.getColor(R.color.mint, null),
                res.getColor(R.color.mint, null),
                res.getColor(R.color.mint, null),
            )
            "sky" -> Triple(
                res.getColor(R.color.sky, null),
                res.getColor(R.color.sky, null),
                res.getColor(R.color.sky, null),
            )
            else -> Triple(
                res.getColor(R.color.gold, null),
                res.getColor(R.color.gold, null),
                res.getColor(R.color.gold, null),
            )
        }
    }

    fun iconBoxDrawable(context: Context, tone: String, radiusDp: Float): GradientDrawable {
        val res = context.resources
        val (solid, stroke, _) = toneColors(context, tone)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, radiusDp).toFloat()
            setColor(
                when (tone) {
                    "violet" -> res.getColor(R.color.violet, null) and 0x00FFFFFF or 0x24FFFFFF.toInt()
                    "mint" -> 0x1F5FE3C0
                    "sky" -> 0x1F7CC7FF
                    else -> 0x21FFC46B.toInt()
                }
            )
            setStroke(dp(context, 1f), stroke and 0x00FFFFFF or 0x38000000.toInt())
        }
    }

    fun text(
        context: Context,
        content: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
        monospace: Boolean = false,
        letterSpacing: Float = 0f,
    ): TextView = TextView(context).apply {
        text = content
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        if (monospace) this.typeface = Typeface.MONOSPACE
        this.letterSpacing = letterSpacing
        includeFontPadding = false
    }

    fun focusable(view: View) {
        view.isFocusable = true
        view.isFocusableInTouchMode = false
    }

    fun formatEnd(timestamp: Long): String {
        val date = Calendar.getInstance().apply { timeInMillis = timestamp }
        val today = Calendar.getInstance()
        val dayStart = Calendar.getInstance().apply {
            set(today.get(Calendar.YEAR), today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetStart = Calendar.getInstance().apply {
            set(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayDiff = Math.round((targetStart.timeInMillis - dayStart.timeInMillis) / 86_400_000.0).toInt()
        val time = String.format(Locale.getDefault(), "%02d:%02d", date.get(Calendar.HOUR_OF_DAY), date.get(Calendar.MINUTE))
        return when (dayDiff) {
            0 -> "今天 $time"
            1 -> "明天 $time"
            2 -> "后天 $time"
            else -> "${date.get(Calendar.MONTH) + 1}月${date.get(Calendar.DAY_OF_MONTH)}日 $time"
        }
    }

    fun formatRemaining(timestamp: Long): String {
        val seconds = ((timestamp - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        if (seconds == 0L) return "已完成"
        val days = seconds / 86_400
        val hours = (seconds % 86_400) / 3_600
        val minutes = (seconds % 3_600) / 60
        val rest = seconds % 60
        return if (days > 0) {
            "$days 天 ${pad(hours)}:${pad(minutes)}:${pad(rest)}"
        } else {
            "$hours:${pad(minutes)}:${pad(rest)}"
        }
    }

    fun leadText(state: AppState): String =
        if (state.reminderLead == 0) "完成时提醒" else "统一提前 ${state.reminderLead} 分钟提醒"

    fun leadOptions(): Array<String> = ReminderLeads.minutes
        .map { if (it == 0) "完成时提醒" else "提前 $it 分钟提醒" }
        .toTypedArray()

    fun leadValues(): Array<String> = ReminderLeads.minutes.map(Int::toString).toTypedArray()

    fun dateTimeField(timestamp: Long): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
        return String.format(
            Locale.getDefault(),
            "%04d-%02d-%02d %02d:%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
        )
    }

    private fun pad(value: Long): String = value.toString().padStart(2, '0')
}
