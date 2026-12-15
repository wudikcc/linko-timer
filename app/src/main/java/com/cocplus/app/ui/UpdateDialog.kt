package com.cocplus.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.cocplus.app.design.Design
import com.cocplus.app.update.ApkInstaller
import com.cocplus.app.update.UpdateCheckResult
import com.cocplus.app.update.UpdateConfig
import com.cocplus.app.update.UpdateController
import com.cocplus.app.update.UpdateInfo
import java.io.File
import java.util.Locale

class UpdateDialog(
    private val activity: Activity,
    private val host: DialogHost,
    private val controller: UpdateController,
    private val onStoreChanged: () -> Unit = {},
) {

    private var dialog: Dialog? = null
    private var body: LinearLayout? = null
    private var generation = 0
    private var pendingFile: File? = null
    private var awaitingPermission = false
    private var progressBar: ProgressBar? = null
    private var progressText: TextView? = null

    fun open() {
        if (host.isShowing()) return
        val token = ++generation
        val (created, root) = host.createDialog("检查更新", "从 GitHub 获取最新版本", 440f)
        dialog = created
        body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(
            body,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        host.show(created, 440f, onDismiss = {
            generation++
            controller.cancelCheck()
            controller.cancelDownload()
            dialog = null
            body = null
            progressBar = null
            progressText = null
            pendingFile = null
            awaitingPermission = false
        })
        startCheck(token)
    }

    /** 从「安装未知应用」页返回后继续未完成的安装。 */
    fun resumePendingInstall() {
        if (!awaitingPermission || dialog?.isShowing != true) return
        val file = pendingFile ?: return
        if (ApkInstaller.canInstall(activity)) {
            awaitingPermission = false
            install(file)
        } else {
            showInstallReady(file)
        }
    }

    private fun startCheck(token: Int) {
        showChecking()
        controller.check { result ->
            if (token != generation || dialog?.isShowing != true) return@check
            when (result) {
                is UpdateCheckResult.Available -> {
                    onStoreChanged()
                    showAvailable(result)
                }
                is UpdateCheckResult.UpToDate -> {
                    onStoreChanged()
                    showUpToDate(result)
                }
                is UpdateCheckResult.Failed -> showFailure(result.message)
            }
        }
    }

    private fun showChecking() {
        render {
            addView(
                ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    isIndeterminate = true
                    indeterminateTintList = ColorStateList.valueOf(GOLD)
                },
                matchWidth(top = 18f),
            )
            addView(
                Design.text(activity, "正在连接 GitHub…", 12f, MUTED),
                matchWidth(top = 12f),
            )
        }
    }

    private fun showUpToDate(result: UpdateCheckResult.UpToDate) {
        render {
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(Components.iconBox(activity, "check", "mint", 42f, 20f, 13f))
                    addView(
                        Design.text(activity, "已是最新版本", 16f, TEXT, bold = true),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            leftMargin = Design.dp(activity, 12f)
                        },
                    )
                },
                matchWidth(),
            )
            addView(
                Design.text(
                    activity,
                    "当前版本 V${result.currentVersionName.ifBlank { "?" }}，GitHub 最新版本 V${result.latestVersionName}。",
                    11.5f,
                    MUTED,
                ),
                matchWidth(top = 12f),
            )
            addView(primaryButton("关闭") { dialog?.dismiss() }, matchWidth(top = 18f))
        }
    }

    private fun showAvailable(result: UpdateCheckResult.Available) {
        val info = result.info
        render {
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(Components.iconBox(activity, "download", "gold", 44f, 21f, 13f))
                    addView(
                        LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(
                                Design.text(activity, "发现新版本 V${info.versionName}", 16f, TEXT, bold = true),
                            )
                            addView(
                                Design.text(
                                    activity,
                                    "当前 V${result.currentVersionName.ifBlank { "?" }} · ${formatSize(info.apkSize)}",
                                    10.5f,
                                    MUTED,
                                ),
                                LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                ).apply { topMargin = Design.dp(activity, 5f) },
                            )
                        },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            leftMargin = Design.dp(activity, 12f)
                        },
                    )
                },
                matchWidth(),
            )

            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = Components.glass(activity, 16f)
                    setPadding(Design.dp(activity, 14f), Design.dp(activity, 13f), Design.dp(activity, 14f), Design.dp(activity, 13f))
                    addView(Design.text(activity, "更新内容", 11f, GOLD_TEXT, bold = true))
                    addView(
                        Design.text(
                            activity,
                            info.releaseNotes.ifBlank { "这个版本没有填写更新说明。" }.take(4_000),
                            11.5f,
                            MUTED,
                        ),
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = Design.dp(activity, 8f) },
                    )
                },
                matchWidth(top = 16f),
            )

            addView(
                primaryButton("立即更新", "download") { startDownload(info) },
                matchWidth(top = 16f),
            )
            addView(
                Components.secondaryButton(activity, "查看发布页", "world").apply {
                    setOnClickListener { openReleasePage(info.pageUrl) }
                },
                matchWidth(top = 10f),
            )
            addView(
                Design.text(activity, "稍后更新", 11f, MUTED).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, Design.dp(activity, 11f), 0, Design.dp(activity, 3f))
                    isClickable = true
                    Design.focusable(this)
                    setOnClickListener { dialog?.dismiss() }
                },
                matchWidth(),
            )
        }
    }

    private fun startDownload(info: UpdateInfo) {
        val token = generation
        showDownloading(info)
        controller.download(
            info = info,
            onProgress = { downloaded, total ->
                if (token == generation) updateProgress(downloaded, total)
            },
            onSuccess = { file ->
                if (token == generation && dialog?.isShowing == true) {
                    pendingFile = file
                    showInstallReady(file)
                }
            },
            onError = { message ->
                if (token == generation && dialog?.isShowing == true) {
                    // 下载失败重试时直接重下，不用再走一次版本检查。
                    showFailure(message) { startDownload(info) }
                }
            },
        )
    }

    private fun showDownloading(info: UpdateInfo) {
        render {
            addView(
                Design.text(activity, "正在下载 V${info.versionName}", 16f, TEXT, bold = true),
                matchWidth(),
            )
            addView(
                Design.text(activity, "下载完成后会校验安装包，再交给系统安装器。", 11.5f, MUTED),
                matchWidth(top = 7f),
            )
            progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                isIndeterminate = false
                max = 100
                progress = 0
                progressTintList = ColorStateList.valueOf(GOLD)
                progressBackgroundTintList = ColorStateList.valueOf(TRACK)
            }
            addView(progressBar, matchWidth(top = 18f))
            progressText = Design.text(activity, "准备下载…", 11f, MUTED)
            addView(progressText, matchWidth(top = 9f))
            addView(
                Components.secondaryButton(activity, "取消下载").apply {
                    setOnClickListener {
                        controller.cancelDownload()
                        dialog?.dismiss()
                    }
                },
                matchWidth(top = 16f),
            )
        }
        updateProgress(0L, info.apkSize)
    }

    private fun updateProgress(downloaded: Long, total: Long) {
        val percent = if (total > 0L) ((downloaded * 100L / total).coerceIn(0L, 100L)).toInt() else 0
        progressBar?.progress = percent
        progressText?.text = if (total > 0L) {
            "已下载 $percent% · ${formatSize(downloaded)} / ${formatSize(total)}"
        } else {
            "已下载 ${formatSize(downloaded)}"
        }
    }

    private fun showInstallReady(file: File) {
        val canInstall = ApkInstaller.canInstall(activity)
        awaitingPermission = !canInstall
        render {
            addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(Components.iconBox(activity, "check", "mint", 42f, 20f, 13f))
                    addView(
                        Design.text(activity, "下载完成，校验通过", 16f, TEXT, bold = true),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            leftMargin = Design.dp(activity, 12f)
                        },
                    )
                },
                matchWidth(),
            )
            addView(
                Design.text(activity, "点击安装后由系统安装器完成覆盖安装，你的账号和计时数据会保留。", 11.5f, MUTED),
                matchWidth(top = 12f),
            )
            if (canInstall) {
                addView(
                    primaryButton("安装更新", "download") { install(file) },
                    matchWidth(top = 18f),
                )
            } else {
                addView(
                    primaryButton("去允许安装") {
                        if (!ApkInstaller.openPermissionSettings(activity)) {
                            showFailure("没有找到「安装未知应用」设置页，请手动在系统设置中允许。")
                        }
                    },
                    matchWidth(top = 18f),
                )
                addView(
                    Design.text(activity, "系统需要你允许临刻安装应用；授权后会自动继续安装。", 10.5f, MUTED),
                    matchWidth(top = 9f),
                )
            }
        }
    }

    private fun showFailure(message: String, onRetry: (() -> Unit)? = null) {
        val retryAction = onRetry ?: { startCheck(generation) }
        render {
            addView(
                Design.text(activity, "更新没有完成", 16f, TEXT, bold = true),
                matchWidth(),
            )
            addView(
                Design.text(activity, message, 11.5f, MUTED),
                matchWidth(top = 8f),
            )
            addView(
                primaryButton("重试", "download") { retryAction() },
                matchWidth(top = 18f),
            )
            addView(
                Components.secondaryButton(activity, "前往发布页", "world").apply {
                    setOnClickListener { openReleasePage(UpdateConfig.RELEASE_PAGE_URL) }
                },
                matchWidth(top = 10f),
            )
        }
    }

    private fun install(file: File) {
        runCatching { ApkInstaller.install(activity, file) }
            .onFailure { showFailure("无法打开系统安装器，请稍后重试。") }
    }

    private fun openReleasePage(url: String) {
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            showFailure("无法打开浏览器，请手动访问 GitHub Releases。")
        }
    }

    private fun render(block: LinearLayout.() -> Unit) {
        progressBar = null
        progressText = null
        val container = body ?: return
        container.removeAllViews()
        container.block()
    }

    private fun matchWidth(top: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            if (top > 0f) topMargin = Design.dp(activity, top)
        }

    private fun primaryButton(label: String, icon: String? = null, onClick: () -> Unit): View =
        Components.primaryButton(activity, label, icon).apply { setOnClickListener { onClick() } }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "大小未知"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.CHINA, "%.1f MB", mb) else "${bytes / 1024} KB"
    }

    private companion object {
        val TEXT = 0xFFFFEEF2FB.toInt()
        val MUTED = 0x99E2EAFA.toInt()
        val GOLD = 0xFFFFC46B.toInt()
        val GOLD_TEXT = 0xFFFFC46B.toInt()
        val TRACK = 0x1FFFFFFF
    }
}
