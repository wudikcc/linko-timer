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
import com.cocplus.app.data.AppTask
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
            "在游戏设置页复制村庄 JSON，打开这里会自动识别。",
        )

        // 错误提示单独成行、默认不占位，避免空着一段高度。
        val error = TextView(activity).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#FFFF8C8C"))
            visibility = View.GONE
        }
        fun setError(message: String?) {
            if (message.isNullOrBlank()) {
                error.text = ""
                error.visibility = View.GONE
            } else {
                error.text = message
                error.visibility = View.VISIBLE
            }
        }
        fun matchWidth(top: Float = 0f): LinearLayout.LayoutParams =
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (top > 0f) topMargin = Design.dp(activity, top)
            }

        val summaryHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(summaryHost, matchWidth(top = 14f))
        root.addView(error, matchWidth(top = 10f))

        val actionsHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(actionsHost, matchWidth(top = 16f))

        fun close() {
            dialog.dismiss()
            activeDialog = null
        }

        fun applyImport(raw: String, merge: Boolean, imported: List<AppTask>) {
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

        lateinit var parseClipboard: (Boolean) -> Unit

        /** 未识别到可用剪贴板时的唯一主操作：读取并解析。 */
        fun showEmpty(message: String?) {
            summaryHost.removeAllViews()
            setError(message)
            actionsHost.removeAllViews()
            val read = Components.primaryButton(activity, "读取剪贴板并解析", "plus")
            read.setOnClickListener { parseClipboard(false) }
            actionsHost.addView(read, matchWidth())
        }

        fun buildActions(raw: String, computed: VillageImportResultUi) {
            actionsHost.removeAllViews()
            val merge = Components.primaryButton(activity, "合并导入（保留备注）", "check")
            merge.setOnClickListener { applyImport(raw, merge = true, imported = computed.tasks) }
            val rebuild = Components.secondaryButton(activity, "清空重建")
            rebuild.setOnClickListener {
                applyImport(raw, merge = false, imported = computed.tasks)
            }
            actionsHost.addView(merge, matchWidth())
            actionsHost.addView(rebuild, matchWidth(top = 10f))
            actionsHost.addView(
                Design.text(
                    activity,
                    "清空重建会丢弃备注、收藏和导出后补录的计时。",
                    9.5f,
                    Color.parseColor("#80E2EAFA"),
                ).apply { setLineSpacing(0f, 1.15f) },
                matchWidth(top = 8f),
            )
        }

        fun showSummary(raw: String, silent: Boolean): Boolean {
            val result = try {
                importer.parse(raw)
            } catch (e: Exception) {
                if (!silent) showEmpty("解析失败：${e.message ?: "格式不正确"}")
                return false
            }
            if (result.items.isEmpty()) {
                if (!silent) showEmpty("未发现包含 timer 的升级项；跳过 ${result.skippedCount} 项")
                return false
            }
            setError(null)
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
                                    maxLines = 1
                                },
                                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    leftMargin = Design.dp(activity, 9f)
                                },
                            )
                            // 已识别后不再放一个常驻大按钮，「重新读取剪贴板」收成卡片右上角的小胶囊。
                            addView(
                                Components.chip(activity, "重新读取", small = true).apply {
                                    isClickable = true
                                    Design.focusable(this)
                                    setOnClickListener { parseClipboard(false) }
                                },
                            )
                        },
                        matchWidth(),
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
                matchWidth(),
            )
            buildActions(raw, VillageImportResultUi(tasks = tasks, skipped = result.skippedCount))
            return true
        }

        fun readClipboard(): String? = runCatching {
            (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        }.getOrNull()

        parseClipboard = { silent ->
            val raw = readClipboard()
            val looksLikeVillage = raw != null && raw.trimStart().startsWith("{") &&
                (raw.contains("\"buildings\"") || raw.contains("\"buildings2\""))
            if (raw.isNullOrBlank() || !looksLikeVillage) {
                if (silent) showEmpty(null) else showEmpty("剪贴板中没有村庄 JSON，请先在游戏中复制。")
            } else if (!showSummary(raw, silent)) {
                // 解析失败/没有有效条目时兜底回读取按钮；非静默场景已由 showSummary 显示具体错误。
                if (silent) showEmpty(null)
            }
        }

        // 打开弹窗时先自动认一次剪贴板：有新的导出就直接给合并/重建两个选项。
        parseClipboard(true)

        show(dialog)
    }

    private data class VillageImportResultUi(
        val tasks: List<AppTask>,
        val skipped: Int,
    )

    private fun createDialog(title: String, subtitle: String): Pair<Dialog, LinearLayout> {
        val dialog = Dialog(activity, R.style.Theme_LinkoDialog)
        val body = BoundedScrollView(activity).apply {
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
