package com.cocplus.app.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.TextUtils
import android.util.AttributeSet
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.cocplus.app.data.AppAccount
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.AppTask
import com.cocplus.app.data.GROUP_ARMY
import com.cocplus.app.data.GROUP_BUILDING
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.UpgradeCatalog
import com.cocplus.app.data.isPending
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design
import com.cocplus.app.update.UpdateStore
import com.cocplus.jsonimport.CocIcons
import com.cocplus.jsonimport.VillageEntity

    internal fun AppRootView.buildPhoneProfileHeader(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Design.dp(context, 20f), Design.dp(context, 16f), Design.dp(context, 20f), Design.dp(context, 16f))
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(eyebrow("SETTINGS"))
                addView(
                    Design.text(context, "设置", 27f, Color.parseColor("#FFEEF2FB"), bold = true),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 7f)
                    },
                )
                addView(
                    Design.text(context, "账号、通知与偏好设置", 11.5f, Color.parseColor("#99E2EAFA")),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 6f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
    }
    internal fun AppRootView.addTabletProfileContent(container: LinearLayout) {
        container.addView(
            when (profilePanel) {
                "accounts" -> buildSubPageHeader("ACCOUNT", "账号管理", "点击账号切换，右侧更多可重命名或删除") {
                    closeProfilePanel()
                }
                "notifications" -> buildSubPageHeader("NOTICE", "通知与提醒", "控制任务完成时的系统通知") {
                    closeProfilePanel()
                }
                else -> LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(eyebrow("SETTINGS"))
                            addView(
                                Design.text(context, "设置", 25f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 6f), 0, 0)
                                },
                            )
                            addView(
                                Design.text(context, "账号、通知与偏好设置", 11.5f, Color.parseColor("#99E2EAFA")).apply {
                                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 5f), 0, 0)
                                },
                            )
                        },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                    )
                }
            },
        )
        tabletScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, Design.dp(context, 18f), 0, 0)
                    addProfileContent(this)
                    layoutParams = FrameLayout.LayoutParams(Design.dp(context, 720f), ViewGroup.LayoutParams.WRAP_CONTENT)
                },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                },
            )
            post { scrollY = tabletScrollTop }
        }
        container.addView(tabletScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = Design.dp(context, 10f)
        })
    }
    internal fun AppRootView.eyebrow(text: String): TextView = Design.text(
        context, text, 9.5f, Color.parseColor("#C7FFC46B"), bold = true, letterSpacing = 0.24f,
    )

    internal fun AppRootView.buildSubPageHeader(eyebrowText: String, title: String, subtitle: String, onBack: () -> Unit): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Design.dp(context, 20f), Design.dp(context, 16f), Design.dp(context, 20f), Design.dp(context, 16f))
            addView(
                FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(Design.dp(context, 36f), Design.dp(context, 36f))
                    // 返回是导航而不是条目：只留一层极淡的触摸底，不做描边卡片。
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#0DFFFFFF"))
                    }
                    isClickable = true
                    Design.focusable(this)
                    contentDescription = "返回设置"
                    addView(
                        Components.icon(context, "chev", 19f, Color.parseColor("#FFFFC46B")).apply {
                            rotation = 180f
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER,
                            )
                        },
                    )
                    setOnClickListener { onBack() }
                },
            )
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(eyebrow(eyebrowText))
                    addView(
                        Design.text(context, title, 22f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 5f)
                        },
                    )
                    addView(
                        Design.text(context, subtitle, 10.5f, Color.parseColor("#99E2EAFA")).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 4f)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = Design.dp(context, 12f)
                },
            )
        }

    /** 设置主页：一组菜单行共用一张玻璃卡。 */
    internal fun AppRootView.buildProfileMenuCard(): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = Components.glass(context, 22f)
            setPadding(Design.dp(context, 4f), Design.dp(context, 4f), Design.dp(context, 4f), Design.dp(context, 4f))
            addView(menuRow("user", "账号管理", "t-gold") { openProfilePanel("accounts") })
            addView(menuRow("bell", "通知与提醒", "t-gold") { openProfilePanel("notifications") })
            addView(menuRow("window", "桌面组件", "t-gold") { actions?.widgetManager() })
            addView(menuRow("share", "分享进度卡片", "t-gold") { actions?.shareProgress() })
            addView(menuRow("theme", "主题切换", "t-gold", pendingTag = "未开发") {
                actions?.toast("「主题切换」功能尚未开发，敬请期待")
            })
            addView(
                menuRow(
                    "download",
                    "检查更新",
                    "t-gold",
                    badge = if (UpdateStore.hasUpdate(context)) "有新版本" else null,
                ) { actions?.checkUpdate() },
            )
            addView(menuRow("info", "关于", "t-gold") { actions?.about() })
        }

    /**
     * 二级面板的 header：返回键裸放在标题左侧，标题换成当前面板名。
     * 导航属于页面骨架，不再单独占一张卡片，避免和内容抢层级。
     */
    internal fun AppRootView.buildProfileHeader(): View = when (profilePanel) {
        "accounts" -> buildSubPageHeader("ACCOUNT", "账号管理", "点击账号切换，右侧更多可重命名或删除") {
            closeProfilePanel()
        }
        "notifications" -> buildSubPageHeader("NOTICE", "通知与提醒", "控制任务完成时的系统通知") {
            closeProfilePanel()
        }
        else -> buildPhoneProfileHeader()
    }

    /** 切换设置页内的二级面板：整页重建以同步 header 与内容，并回到顶部。 */
    internal fun AppRootView.openProfilePanel(panel: String) {
        if (profilePanel == panel) return
        profilePanel = panel
        phoneScroll?.scrollTo(0, 0)
        tabletScroll?.scrollTo(0, 0)
        phoneScrollTop = 0
        tabletScrollTop = 0
        refreshPage("profile")
    }

    internal fun AppRootView.closeProfilePanel() = openProfilePanel("menu")

    internal fun AppRootView.addProfileContent(container: LinearLayout) {
        val area: View = when (profilePanel) {
            "accounts" -> actions?.accountsPage { closeProfilePanel() } ?: buildProfileMenuCard()
            "notifications" -> actions?.notificationsPage() ?: buildProfileMenuCard()
            else -> buildProfileMenuCard()
        }
        container.addView(
            area,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, if (profilePanel == "menu") 12f else 8f)
            },
        )
    }

    internal fun AppRootView.decoratedTitle(title: String, textSize: Float, textColor: Int): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(
                View(context).apply { background = Components.goldGradient(context, 2f) },
                LinearLayout.LayoutParams(Design.dp(context, 3f), Design.dp(context, 15f)),
            )
            addView(
                Design.text(context, title, textSize, textColor, bold = true),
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

    /**
     * 设置菜单的一行。[pendingTag] 不为空表示该功能还没做出来：
     * 右侧显示「未开发」标签代替箭头，避免看起来能点却没反应。
     */
    internal fun AppRootView.menuRow(
        iconName: String,
        title: String,
        tone: String?,
        pendingTag: String? = null,
        badge: String? = null,
        click: () -> Unit,
    ): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Design.dp(context, 15f), Design.dp(context, 16f), Design.dp(context, 15f), Design.dp(context, 16f))
            isClickable = true
            Design.focusable(this)
            addView(
                if (tone == null) FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(Design.dp(context, 32f), Design.dp(context, 32f))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = Design.dp(context, 10f).toFloat()
                        setColor(Color.parseColor("#0DFFFFFF"))
                        setStroke(Design.dp(context, 1f), Color.parseColor("#17FFFFFF"))
                    }
                    addView(Components.icon(context, iconName, 16f, Color.parseColor("#BFEEF2FB")).apply {
                        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
                    })
                } else Components.iconBox(context, iconName, "gold", 32f, 16f, 10f),
            )
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(decoratedTitle(title, 15f, Color.parseColor("#FFEEF2FB")))
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(Design.dp(context, 12f), 0, Design.dp(context, 12f), 0)
                },
            )
            when {
                pendingTag != null -> addView(
                    TextView(context).apply {
                        text = pendingTag
                        textSize = 10f
                        setTextColor(Color.parseColor("#80E2EAFA"))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = Design.dp(context, 8f).toFloat()
                            setColor(Color.parseColor("#0FFFFFFF"))
                            setStroke(Design.dp(context, 1f), Color.parseColor("#1FFFFFFF"))
                        }
                        setPadding(
                            Design.dp(context, 8f),
                            Design.dp(context, 4f),
                            Design.dp(context, 8f),
                            Design.dp(context, 4f),
                        )
                    },
                )

                badge != null -> addView(Components.chip(context, badge, gold = true, small = true))

                else -> addView(Components.icon(context, "chev", 15f, Color.parseColor("#4DE2EAFA")))
            }
            setOnClickListener { click() }
        }

