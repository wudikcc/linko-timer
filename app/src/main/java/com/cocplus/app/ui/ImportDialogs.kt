package com.cocplus.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cocplus.app.R
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.VillageJsonImporter

class ImportDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val toast: ToastHost,
) {
    private val importer = VillageJsonImporter()
    private var activeDialog: Dialog? = null

    fun openImport() {
        if (activeDialog?.isShowing == true) return
        val (dialog, root) = createDialog(
            "导入村庄 JSON",
            "在游戏设置页复制村庄 JSON 后，点下方按钮自动解析并替换当前计时。",
        )

        val error = TextView(activity).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#FFFF8C8C"))
            minimumHeight = Design.dp(activity, 16f)
        }
        val infoCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(activity, 14f)
            setPadding(Design.dp(activity, 14f), Design.dp(activity, 12f), Design.dp(activity, 14f), Design.dp(activity, 12f))
            addView(
                Design.text(
                    activity,
                    "导入会清除当前账号已有的全部计时，并重新计算结束时间与提醒。",
                    11f,
                    Color.parseColor("#99E2EAFA"),
                ),
            )
            addView(
                error,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(activity, 8f)
                },
            )
        }
        root.addView(infoCard)

        val importBtn = Components.primaryButton(activity, "读取剪贴板并导入", "check")
        root.addView(importBtn.apply { (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(activity, 18f) })
        importBtn.setOnClickListener {
            val raw = readClipboard()
            if (raw.isNullOrBlank()) {
                error.text = "剪贴板中没有内容，请先在游戏中复制 JSON。"
                return@setOnClickListener
            }
            val result = try {
                importer.parse(raw)
            } catch (e: Exception) {
                error.text = "解析失败：${e.message ?: "格式不正确"}"
                return@setOnClickListener
            }
            if (result.items.isEmpty()) {
                error.text = "未发现包含 timer 的升级项；跳过 ${result.skippedCount} 项"
                return@setOnClickListener
            }

            repo.villageSnapshot = runCatching { importer.parseSnapshot(raw) }.getOrNull()
            repo.currentAccount().tasks.toList().forEach { ReminderSync.cancel(activity, it.id) }
            val tasks = result.items.map { item ->
                repo.createTask(
                    name = item.displayName,
                    group = importer.suggestGroup(item.section, item.dataId),
                    endAtMillis = item.endAtMillis,
                    rawText = item.rawJson,
                    source = "json_import",
                    durationSeconds = item.durationSeconds,
                )
            }
            repo.replaceCurrentTasks(tasks)
            tasks.forEach { ReminderSync.sync(activity, it, repo.state) }
            dialog.dismiss()
            activeDialog = null
            toast.show("已清除旧记录并导入 ${tasks.size} 项升级计时")
        }

        show(dialog)
    }

    private fun readClipboard(): String? = runCatching {
        val manager = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.primaryClip?.getItemAt(0)?.text?.toString()
    }.getOrNull()

    private fun createDialog(title: String, subtitle: String): Pair<Dialog, LinearLayout> {
        val dialog = Dialog(activity, R.style.Theme_LinkoDialog)
        val body = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            setBackgroundResource(R.drawable.bg_dialog)
        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(activity, 24f), Design.dp(activity, 24f), Design.dp(activity, 24f), Design.dp(activity, 24f))
        }
        root.addView(Components.dialogHeader(activity, title, subtitle) { dialog.dismiss() })
        root.addView(
            View(activity).apply { setBackgroundColor(Color.parseColor("#14FFFFFF")) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                topMargin = Design.dp(activity, 18f)
                bottomMargin = Design.dp(activity, 18f)
            },
        )
        body.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.setContentView(body)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                dialog.dismiss()
                true
            } else false
        }
        return dialog to root
    }

    private fun show(dialog: Dialog) {
        val maxWidth = activity.resources.displayMetrics.widthPixels - Design.dp(activity, 32f)
        val width = minOf(Design.dp(activity, 460f), maxWidth)
        dialog.window?.apply {
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        dialog.show()
        activeDialog = dialog
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
        }
    }
}
