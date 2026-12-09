package com.cocplus.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.GROUP_BUILDING
import com.cocplus.app.data.IdleAdvisor
import com.cocplus.app.data.UpgradeCatalog
import com.cocplus.app.data.completedTasks
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.design.Design
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ShareDialogs(
    private val activity: Activity,
    private val repo: AppStateRepository,
    private val catalog: UpgradeCatalog,
    private val toast: ToastHost,
    private val host: DialogHost,
) {

    fun openShare() {
        if (host.isShowing()) return
        val (dialog, root) = host.createDialog("分享进度", "生成一张进度卡片，直接发到部落群。")
        val account = repo.currentAccount()
        val snapshot = repo.villageSnapshot
        val now = System.currentTimeMillis()
        val pending = account.pendingTasks(now).sortedBy { it.endAtMillis }
        val completed = account.completedTasks(now)
        val idle = IdleAdvisor.idleBuilders(account, repo.state)
        val hallLevel = snapshot?.home?.let { catalog.hallLevelOf(it) } ?: 0

        val card = buildCard(
            accountName = account.name,
            tag = snapshot?.tag.orEmpty(),
            hallLevel = hallLevel,
            pendingCount = pending.size,
            completedCount = completed.size,
            nextText = pending.firstOrNull()?.let { "${it.name} · ${Design.formatEnd(it.endAtMillis)}" }
                ?: "暂无进行中的升级",
            idleCount = idle,
            exportText = snapshot?.let {
                "村庄数据导出于 " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(it.exportedAtMillis)
            } ?: "尚未导入村庄数据",
        )
        root.addView(
            card,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 4f)
            },
        )

        val tip = Design.text(activity, "卡片会以图片形式分享，不含账号密码等隐私信息。", 10f, Color.parseColor("#57E2EAFA")).apply {
            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 12f), 0, 0)
        }
        root.addView(tip)

        val share = Components.primaryButton(activity, "分享图片", "spark")
        share.setOnClickListener {
            val uri = runCatching { renderAndSave(card) }.getOrNull()
            if (uri == null) {
                toast.show("生成图片失败，请重试")
                return@setOnClickListener
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                activity.startActivity(Intent.createChooser(intent, "分享进度卡片"))
            }.onFailure { toast.show("没有可用的分享应用") }
            dialog.dismiss()
        }
        root.addView(
            share,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(activity, 16f)
            },
        )
        host.show(dialog, 420f)
    }

    private fun buildCard(
        accountName: String,
        tag: String,
        hallLevel: Int,
        pendingCount: Int,
        completedCount: Int,
        nextText: String,
        idleCount: Int,
        exportText: String,
    ): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(activity, 20f).toFloat()
            setColors(intArrayOf(Color.parseColor("#FF131A26"), Color.parseColor("#FF080C14")))
            setStroke(Design.dp(activity, 1f), Color.parseColor("#33FFC46B"))
        }
        setPadding(Design.dp(activity, 22f), Design.dp(activity, 22f), Design.dp(activity, 22f), Design.dp(activity, 22f))

        addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    FrameLayout(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(Design.dp(activity, 34f), Design.dp(activity, 34f))
                        background = Components.goldGradient(activity, 11f)
                        addView(Components.icon(activity, "crown", 17f, Color.parseColor("#FF2A1A06")).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER,
                            )
                        })
                    },
                )
                addView(
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(Design.text(activity, "临刻 COC TIMER", 12f, Color.parseColor("#FFEEF2FB"), bold = true, letterSpacing = 0.08f))
                        addView(
                            Design.text(activity, "$accountName${if (tag.isNotBlank()) " · $tag" else ""}", 9.5f, Color.parseColor("#99E2EAFA")).apply {
                                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 3f), 0, 0)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = Design.dp(activity, 10f)
                    },
                )
                if (hallLevel > 0) {
                    addView(Components.chip(activity, "$hallLevel 本", gold = true))
                }
            },
        )

        addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, Design.dp(activity, 18f), 0, 0)
                addView(statBlock("进行中", "$pendingCount", "项升级"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(statBlock("已完成", "$completedCount", "项"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(
                    statBlock("工人空闲", "$idleCount", if (idleCount > 0) "名空闲" else "全在忙"),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
            },
        )

        addView(
            Design.text(activity, "下一次完工", 9f, Color.parseColor("#57E2EAFA"), bold = true, letterSpacing = 0.16f).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 18f), 0, 0)
            },
        )
        addView(
            Design.text(activity, nextText, 12.5f, Color.parseColor("#FFFFE0AC"), bold = true).apply {
                maxLines = 2
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 5f), 0, 0)
            },
        )
        addView(
            Design.text(activity, exportText, 9.5f, Color.parseColor("#57E2EAFA")).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 8f), 0, 0)
            },
        )
        addView(
            Design.text(activity, "由「临刻」生成 · 非官方粉丝工具", 8.5f, Color.parseColor("#3DE2EAFA")).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 16f), 0, 0)
            },
        )
    }

    private fun statBlock(label: String, value: String, unit: String): View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        addView(Design.text(activity, label, 8.5f, Color.parseColor("#57E2EAFA"), bold = true, letterSpacing = 0.12f))
        addView(
            Design.text(activity, value, 19f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 3f), 0, 0)
            },
        )
        addView(
            Design.text(activity, unit, 8.5f, Color.parseColor("#99E2EAFA")).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(activity, 2f), 0, 0)
            },
        )
    }

    private fun renderAndSave(card: View): Uri {
        val width = Design.dp(activity, 360f)
        card.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val height = card.measuredHeight.coerceAtLeast(Design.dp(activity, 240f))
        card.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#FF05070D"))
        card.draw(canvas)

        val dir = File(activity.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "linko-progress-${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
    }
}
