package com.cocplus.app.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.VillageSnapshotCodec
import java.util.Calendar

class UpgradeDetailDialogs(
    private val activity: Activity,
    private val host: DialogHost,
) {
    fun openUpgradeDetail(detail: UpgradeDetail) {
        if (host.isShowing()) return
        val subtitle = when {
            detail.noUpgrade -> "无需升级"
            detail.notAvailable -> "尚未开放升级"
            detail.isBuild -> "尚未建造"
            else -> "Lv.${detail.currentLevel} → Lv.${detail.nextLevel}"
        }
        val (dialog, root) = host.createDialog(detail.name, subtitle, 360f)
        val status = when {
            detail.noUpgrade -> "无需升级"
            detail.notAvailable -> "尚未开放升级"
            detail.maxLevelReached -> "已达到最高等级 Lv.${detail.currentLevel}"
            detail.canUpgrade -> if (detail.isBuild) "按已校验条件可建造" else "按已校验条件可升级"
            detail.isBuild -> "尚未建造"
            detail.dataMissing -> "升级数据待补充"
            else -> "当前不可升级"
        }
        val statusColor = when {
            detail.canUpgrade -> "#FF5FE3C0"
            detail.noUpgrade || detail.maxLevelReached || detail.notAvailable -> "#99E2EAFA"
            else -> "#FFFFC46B"
        }
        val sectionTitle = when {
            detail.noUpgrade || detail.maxLevelReached || detail.notAvailable -> "说明"
            detail.isBuild -> "建造条件"
            else -> "升级条件"
        }
        root.addView(upgradeSectionLabel(sectionTitle))
        root.addView(upgradeStatusValue(status, statusColor))
        if (!detail.noUpgrade && !detail.maxLevelReached) {
            root.addView(upgradeRow(if (detail.isBuild) "建造资源" else "升级资源", detail.costText))
            root.addView(upgradeRow(if (detail.isBuild) "建造时间" else "升级时间", detail.durationText))
            root.addView(upgradeRow("大本营要求", detail.requiredHallText))
            root.addView(upgradeRow("功能建筑要求", detail.requiredBuildingsText))
        }
        if (detail.reasons.isNotEmpty()) {
            root.addView(upgradeSectionLabel(if (detail.canUpgrade) "说明" else "原因"))
            val reasonColor = if (detail.canUpgrade || detail.noUpgrade || detail.maxLevelReached || detail.notAvailable) {
                "#99E2EAFA"
            } else {
                "#FFFF9E9E"
            }
            detail.reasons.forEach {
                root.addView(upgradeBullet(it, reasonColor))
            }
        }
        if (detail.notes.isNotEmpty()) {
            root.addView(upgradeSectionLabel("校验范围"))
            detail.notes.forEach {
                root.addView(upgradeBullet(it, "#99E2EAFA"))
            }
        }
        host.show(dialog, 360f)
    }

    private fun upgradeStatusValue(status: String, color: String): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 10f, gold = true)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 10f), Design.dp(activity, 12f), Design.dp(activity, 10f))
            addView(Design.text(activity, status, 14f, Color.parseColor(color), bold = true))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Design.dp(activity, 10f) }
        }

    private fun upgradeRow(label: String, value: String): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(activity, 10f)
            setPadding(Design.dp(activity, 12f), Design.dp(activity, 10f), Design.dp(activity, 12f), Design.dp(activity, 10f))
            addView(
                Design.text(activity, label, 11f, Color.parseColor("#99E2EAFA")),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(Design.text(activity, value, 12f, Color.parseColor("#FFEEF2FB"), bold = true))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Design.dp(activity, 6f) }
        }

    private fun upgradeSectionLabel(text: String): View =
        Components.groupTitle(activity, text).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = Design.dp(activity, 10f)
                bottomMargin = Design.dp(activity, 6f)
            }
        }

    private fun upgradeBullet(text: String, color: String): View =
        Design.text(activity, "· $text", 11f, Color.parseColor(color)).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Design.dp(activity, 4f) }
        }

}
