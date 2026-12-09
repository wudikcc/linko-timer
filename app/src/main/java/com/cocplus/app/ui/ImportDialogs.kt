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
import java.text.SimpleDateFormat
import java.util.Locale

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
            "在游戏设置页复制村庄 JSON 后，这里会自动识别剪贴板内容。",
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
                    "合并导入只更新升级进度，保留你写的备注、收藏和导出后补录的计时；清空重建会丢弃这些内容。",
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

        val summaryHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(
            summaryHost,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 14f)
            },
        )
        val actionsHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(
            actionsHost,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )

        fun close() {
            dialog.dismiss()
            activeDialog = null
        }

        fun applyImport(raw: String, merge: Boolean, imported: List<com.cocplus.app.data.AppTask>) {
            repo.villageSnapshot = runCatching { importer.parseSnapshot(raw) }.getOrNull()
            repo.currentAccount().tasks.toList().forEach { ReminderSync.cancel(activity, it.id) }
            if (merge) {
                val result = repo.mergeTasks(imported)
                repo.markImported(raw)
                ReminderSync.rescheduleAll(activity, repo.state)
                close()
                toast.show("合并完成：新增 ${result.added} 项 · 更新 ${result.updated} 项 · 保留 ${result.kept} 项")
            } else {
                repo.replaceCurrentTasks(imported)
                repo.markImported(raw)
                imported.forEach { ReminderSync.sync(activity, it, repo.state) }
                close()
                toast.show("已清除旧记录并导入 ${imported.size} 项升级计时")
            }
        }

        fun buildActions(raw: String, computed: VillageImportResultUi) {
            actionsHost.removeAllViews()
            val merge = Components.primaryButton(activity, "合并导入（保留备注）", "check")
            merge.setOnClickListener { applyImport(raw, merge = true, imported = computed.tasks) }
            val rebuild = Components.secondaryButton(activity, "清空重建")
            rebuild.setOnClickListener {
                applyImport(raw, merge = false, imported = computed.tasks)
            }
            actionsHost.addView(merge)
            actionsHost.addView(
                rebuild,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(activity, 10f)
                },
            )
            actionsHost.addView(
                Design.text(
                    activity,
                    "本次解析出 ${computed.tasks.size} 项升级计时" +
                        if (computed.skipped > 0) "，跳过 ${computed.skipped} 项已结束或无效条目。" else "。",
                    10f,
                    Color.parseColor("#57E2EAFA"),
                ),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(activity, 10f)
                },
            )
        }

        fun showSummary(raw: String, silent: Boolean) {
            val result = try {
                importer.parse(raw)
            } catch (e: Exception) {
                if (!silent) error.text = "解析失败：${e.message ?: "格式不正确"}"
                actionsHost.removeAllViews()
                return
            }
            if (result.items.isEmpty()) {
                if (!silent) error.text = "未发现包含 timer 的升级项；跳过 ${result.skippedCount} 项"
                actionsHost.removeAllViews()
                return
            }
            error.text = ""
            val tasks = result.items.map { item ->
                repo.createTask(
                    name = item.displayName,
                    group = importer.suggestGroup(item.section, item.dataId),
                    endAtMillis = item.endAtMillis,
                    rawText = item.rawJson,
                    source = "json_import",
                    durationSeconds = item.durationSeconds,
                ).copy(section = item.section, sourceKey = item.key)
            }
            summaryHost.removeAllViews()
            summaryHost.addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = Components.glass(activity, 14f)
                    setPadding(Design.dp(activity, 14f), Design.dp(activity, 12f), Design.dp(activity, 14f), Design.dp(activity, 12f))
                    addView(
                        LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            addView(Components.iconBox(activity, "check", "mint", 28f, 15f, 9f))
                            addView(
                                Design.text(activity, "已识别村庄导出", 12f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(activity, 9f), 0, 0, 0)
                                },
                                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                            )
                        },
                    )
                    addView(
                        Design.text(
                            activity,
                            "编号 ${result.tag} · 导出于 " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                                .format(result.exportedAtMillis),
                            10f,
                            Color.parseColor("#99E2EAFA"),
                        ).apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 8f), 0, 0) },
                    )
                    addView(
                        Design.text(
                            activity,
                            "${tasks.size} 项正在升级" + (if (result.skippedCount > 0) " · 跳过 ${result.skippedCount} 项" else ""),
                            11.5f,
                            Color.parseColor("#FFE0AC"),
                            bold = true,
                        ).apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 6f), 0, 0) },
                    )
                    val boostDetected = runCatching {
                        val boosts = org.json.JSONObject(raw).optJSONObject("boosts")
                        boosts != null && boosts.length() > 0
                    }.getOrDefault(false)
                    if (boostDetected) {
                        addView(
                            Design.text(
                                activity,
                                "导出时存在加速效果。导出 JSON 不含加速结束时间，导入后可在计时详情里用「加速」按钮把结束时间往前收。",
                                9.5f,
                                Color.parseColor("#FF9B9B"),
                            ).apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 6f), 0, 0) },
                        )
                    }
                },
            )
            buildActions(raw, VillageImportResultUi(tasks = tasks, skipped = result.skippedCount))
        }

        fun readClipboard(): String? = runCatching {
            (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        }.getOrNull()

        fun parseClipboard(silent: Boolean) {
            val raw = readClipboard()
            val looksLikeVillage = raw != null && raw.trimStart().startsWith("{") &&
                (raw.contains("\"buildings\"") || raw.contains("\"buildings2\""))
            if (raw.isNullOrBlank() || !looksLikeVillage) {
                if (!silent) error.text = "剪贴板中没有村庄 JSON，请先在游戏中复制。"
                return
            }
            showSummary(raw, silent)
        }

        // 打开弹窗时先自动认一次剪贴板：有新的导出就直接给合并/重建两个选项。
        parseClipboard(silent = true)

        val readAgain = Components.primaryButton(activity, "读取剪贴板并解析", "plus")
        readAgain.setOnClickListener { parseClipboard(silent = false) }
        root.addView(
            readAgain,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 12f)
            },
        )

        show(dialog)
    }

    private data class VillageImportResultUi(
        val tasks: List<com.cocplus.app.data.AppTask>,
        val skipped: Int,
    )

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
