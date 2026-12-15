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
import com.cocplus.app.R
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
import com.cocplus.app.data.UpgradeOffer
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.CocIcons
import com.cocplus.jsonimport.VillageEntity

interface AppActions {
    fun openImport()
    fun openAccounts()
    fun accountsPage(onSwitched: () -> Unit): View
    fun openTask()
    fun openSettings()
    fun notificationsPage(): View
    /** ongoingEndAtMillis 非 0 表示这一项正在升级，详情里优先显示进度而不是「可升级」。 */
    fun openUpgradeDetail(detail: UpgradeDetail, ongoingEndAtMillis: Long = 0L)
    fun about()
    fun checkUpdate()
    fun toast(message: String)

    /** 手动补录计时；prefill 非空时直接带入选中升级的名称与时长。 */
    fun manualTask(prefill: UpgradeOffer? = null)

    /** 升级详情：备注、收藏、加速、删除。 */
    fun taskDetail(taskId: String)

    /** 生成进度分享卡片。 */
    fun shareProgress()

    /** 桌面组件管理。 */
    fun widgetManager()
}

class AppRootView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    internal val repo = AppStateRepository.get(context)
    internal val upgradeCatalog = UpgradeCatalog(context)
    internal val handler = Handler(Looper.getMainLooper())
    internal var actions: AppActions? = null
    internal var phoneScrollTop = 0
    internal var tabletScrollTop = 0
    internal var worldTab = "home"
    internal var phoneScroll: ScrollView? = null
    internal var tabletScroll: ScrollView? = null
    internal var phoneLayout: LinearLayout? = null
    internal var tabletLayout: LinearLayout? = null
    internal var phoneHeaderHost: FrameLayout? = null
    internal var phonePageHost: FrameLayout? = null
    internal var phoneNav: View? = null
    internal var tabletPageHost: LinearLayout? = null
    internal var tabletTimerNav: View? = null
    internal var tabletWorldNav: View? = null
    internal var tabletProfileNav: View? = null
    internal var observingState = false
    internal val remainingViews = mutableMapOf<String, TextView>()
    internal var knownPendingTaskIds: Set<String>? = null

    internal val iconCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    internal class PhonePageViews(val header: View, val scroll: ScrollView)
    internal val phonePages = mutableMapOf<String, PhonePageViews>()
    internal val dirtyPhonePages = mutableSetOf<String>()
    internal var shownPhonePage: String? = null
    internal val tabletPages = mutableMapOf<String, View>()
    internal val dirtyTabletPages = mutableSetOf<String>()
    internal var shownTabletPage: String? = null
    internal var profilePanel = "menu"
    internal var iconsPrewarmed = false
    internal var worldLoading = false
    internal var worldTabBarView: View? = null
    internal var worldContentHost: FrameLayout? = null
    internal val worldTabContentCache = mutableMapOf<String, View>()
    /**
     * 本轮构建世界页时已经「分配」出去的计时任务 id。
     * 同 dataId、同等级的多座建筑在界面上完全一样，分不出哪一座在升，
     * 所以只把「正在升级」给按顺序排在第一名的那张卡。
     */
    internal val ongoingClaimedTaskIds = mutableSetOf<String>()
    internal var knownSnapshot: Any? = repo.villageSnapshot
    /** 剪贴板只在短时间内读一次：频繁读取会触发系统的「已粘贴」提示。 */
    internal var clipboardCachedRaw: String? = null
    internal var clipboardCheckedAt = 0L

    internal val stateListener: () -> Unit = {
        val snapshot = repo.villageSnapshot
        if (snapshot !== knownSnapshot) {
            knownSnapshot = snapshot
            worldTabContentCache.clear()
            worldTabBarView = null
            worldContentHost = null
            dirtyPhonePages.add("world")
            dirtyTabletPages.add("world")
            prewarmIcons()
        }
        val phonePage = repo.state.phonePage
        if (phonePage == shownPhonePage) dirtyPhonePages.add(phonePage)
        val tabletPage = repo.state.tabletPage
        if (tabletPage == shownTabletPage) dirtyTabletPages.add(tabletPage)
        render(invalidateOtherPages = false)
    }
    internal val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val tasksById = repo.state.accounts.flatMap { it.tasks }.associateBy { it.id }
            remainingViews.forEach { (id, view) ->
                tasksById[id]?.let { task ->
                    view.text = "剩余 ${Design.formatRemaining(task.endAtMillis)}"
                }
            }
            val pendingIds = tasksById.values.filter { it.isPending(now) }.map { it.id }.toSet()
            if (knownPendingTaskIds != null && knownPendingTaskIds != pendingIds) {
                dirtyPhonePages.add("timer")
                dirtyTabletPages.add("timer")
                // 世界页的「正在升级」角标依赖任务状态：任务开始/结束都要重建，
                // 否则停止计时的条目会一直挂着「正在升级」。
                worldTabContentCache.clear()
                worldTabBarView = null
                worldContentHost = null
                dirtyPhonePages.add("world")
                dirtyTabletPages.add("world")
                render(invalidateOtherPages = false)
            }
            knownPendingTaskIds = pendingIds
            handler.postDelayed(this, 1_000L)
        }
    }

    init {
        background = context.resources.getDrawable(R.drawable.bg_space, null)
        ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        // 兼容旧版本持久化的二级页面：一律回到设置主页，避免启动后直接显示二级菜单
        if (repo.state.phonePage in setOf("accounts", "notifications")) repo.setPhonePage("profile")
        if (repo.state.tabletPage in setOf("accounts", "notifications")) repo.setTabletPage("profile")
        repo.addListener(stateListener)
        observingState = true
        knownPendingTaskIds = repo.state.accounts.flatMap { it.tasks }
            .filter { it.isPending() }.map { it.id }.toSet()
        post { prewarmIcons() }
    }

    fun bind(actions: AppActions) {
        this.actions = actions
        render()
    }

    fun rerender(invalidateOtherPages: Boolean = false) = render(invalidateOtherPages)

    /** 二级菜单属于设置页内部状态；离开或重新进入设置页都要复位，并重建缓存视图，避免再次进入时残留二级菜单。 */
    internal fun resetProfilePanel() {
        profilePanel = "menu"
        dirtyPhonePages.add("profile")
        dirtyTabletPages.add("profile")
    }

    /** 逐级返回：设置二级菜单 -> 设置，其它页面 -> 计时页；返回 false 表示已到首页。 */
    fun handleBack(): Boolean {
        val page = if (isTablet) repo.state.tabletPage else repo.state.phonePage
        if (page == "profile" && profilePanel != "menu") {
            closeProfilePanel()
            return true
        }
        if (page in setOf("accounts", "notifications")) {
            resetProfilePanel()
            if (isTablet) repo.setTabletPage("profile") else repo.setPhonePage("profile")
            return true
        }
        if (page != "timer") {
            resetProfilePanel()
            if (isTablet) repo.setTabletPage("timer") else repo.setPhonePage("timer")
            return true
        }
        return false
    }

    internal fun refreshPage(page: String) {
        if (isTablet) dirtyTabletPages.add(page) else dirtyPhonePages.add(page)
        rerender(invalidateOtherPages = false)
    }

    internal fun navigatePhone(page: String) {
        if (page == "profile" || repo.state.phonePage == "profile") resetProfilePanel()
        if (repo.state.phonePage == page) {
            if (page == "profile") refreshPage(page)
        } else {
            repo.setPhonePage(page)
        }
    }

    internal fun navigateTablet(page: String) {
        if (page == "profile" || repo.state.tabletPage == "profile") resetProfilePanel()
        if (repo.state.tabletPage == page) {
            if (page == "profile") refreshPage(page)
        } else {
            repo.setTabletPage(page)
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        if (observingState) {
            repo.removeListener(stateListener)
            observingState = false
        }
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!observingState) {
            repo.addListener(stateListener)
            observingState = true
            render()
        }
        updateTicking()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (isAttachedToWindow) updateTicking()
    }

    internal fun updateTicking() {
        handler.removeCallbacks(tick)
        if (isAttachedToWindow && windowVisibility == VISIBLE) handler.post(tick)
    }

    internal val isTablet: Boolean
        get() = resources.configuration.smallestScreenWidthDp >= 600

    internal fun render(invalidateOtherPages: Boolean = true) {
        phoneScrollTop = phoneScroll?.scrollY ?: phoneScrollTop
        tabletScrollTop = tabletScroll?.scrollY ?: tabletScrollTop
        val tablet = isTablet
        val layout = if (tablet) {
            tabletLayout ?: buildTablet().also { tabletLayout = it }
        } else {
            phoneLayout ?: buildPhone().also { phoneLayout = it }
        }
        if (childCount != 1 || getChildAt(0) !== layout) {
            removeAllViews()
            addView(layout, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        if (tablet) updateTablet(invalidateOtherPages) else updatePhone(invalidateOtherPages)
    }

    // ---------- 手机布局 ----------

    internal fun buildPhone(): LinearLayout = LinearLayout(context).apply {
        phonePages.clear()
        dirtyPhonePages.clear()
        shownPhonePage = null
        worldTabContentCache.clear()
        worldTabBarView = null
        worldContentHost = null
        orientation = LinearLayout.VERTICAL
        phoneHeaderHost = FrameLayout(context)
        phonePageHost = FrameLayout(context)
        phoneNav = buildPhoneNav()
        addView(phoneHeaderHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(phonePageHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(phoneNav)
    }

    internal fun attachWorldLoadingPage(headerHost: FrameLayout, pageHost: FrameLayout) {
        phonePages["world"]?.let { old ->
            headerHost.removeView(old.header)
            pageHost.removeView(old.scroll)
            dropRemainingViews(old.header)
            dropRemainingViews(old.scroll)
        }
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    addView(ProgressBar(context).apply {
                        isIndeterminate = true
                        indeterminateTintList = ColorStateList.valueOf(Color.parseColor("#FFFFC46B"))
                    })
                    addView(
                        Design.text(context, "正在加载我的世界…", 12f, Color.parseColor("#99E2EAFA")).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { topMargin = Design.dp(context, 12f) }
                        },
                    )
                },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        val page = PhonePageViews(buildPhoneWorldHeader(), scroll)
        phonePages["world"] = page
        headerHost.addView(page.header, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        pageHost.addView(page.scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        worldLoading = true
    }

    internal fun buildWorldIfPending() {
        if (!worldLoading || repo.state.phonePage != "world") return
        val headerHost = phoneHeaderHost ?: return
        val pageHost = phonePageHost ?: return
        attachPhonePage("world", headerHost, pageHost)
        worldLoading = false
    }

    internal fun updatePhone(invalidateOtherPages: Boolean = true) {
        val headerHost = phoneHeaderHost ?: return
        val pageHost = phonePageHost ?: return
        val page = repo.state.phonePage
        val pageChanged = shownPhonePage != page

        if (pageChanged) {
            phoneScrollTop = 0
            phonePages.forEach { (key, views) ->
                val visible = key == page
                views.header.visibility = if (visible) View.VISIBLE else View.GONE
                views.scroll.visibility = if (visible) View.VISIBLE else View.GONE
            }
            if (page == "world") {
                if (!worldLoading && (page !in phonePages || page in dirtyPhonePages)) {
                    attachWorldLoadingPage(headerHost, pageHost)
                }
                handler.postDelayed({ buildWorldIfPending() }, 50L)
            } else if (page !in phonePages || page in dirtyPhonePages) {
                attachPhonePage(page, headerHost, pageHost)
            }
            shownPhonePage = page
        } else {
            if (invalidateOtherPages) dirtyPhonePages.addAll(phonePages.keys)
            if (page == "world") {
                if (!worldLoading && page in dirtyPhonePages) {
                    attachWorldLoadingPage(headerHost, pageHost)
                }
                if (worldLoading) handler.postDelayed({ buildWorldIfPending() }, 50L)
            } else if (page !in phonePages || page in dirtyPhonePages) {
                attachPhonePage(page, headerHost, pageHost)
            }
        }
        dirtyPhonePages.remove(page)
        phonePages[page]?.let {
            phoneScroll = it.scroll
            it.header.visibility = View.VISIBLE
            it.scroll.visibility = View.VISIBLE
        }
        phoneNav?.let { updatePhoneNav(it) }
    }

    internal fun attachPhonePage(page: String, headerHost: FrameLayout, pageHost: FrameLayout) {
        phonePages[page]?.let { old ->
            headerHost.removeView(old.header)
            pageHost.removeView(old.scroll)
            dropRemainingViews(old.header)
            dropRemainingViews(old.scroll)
        }
        val header = when (page) {
            "timer" -> buildPhoneTimerHeader()
            "world" -> buildPhoneWorldHeader()
            "accounts" -> buildSubPageHeader("ACCOUNT", "账号管理", "点击账号切换，点笔改名") {
                navigatePhone("profile")
            }
            "notifications" -> buildSubPageHeader("NOTICE", "通知与提醒", "控制任务完成时的系统通知") {
                navigatePhone("profile")
            }
            else -> buildProfileHeader()
        }
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(
                        Design.dp(context, 20f), 0,
                        Design.dp(context, 20f), Design.dp(context, 12f),
                    )
                    when (page) {
                        "timer" -> addPhoneTimerContent(this)
                        "world" -> addWorldPlaceholder(this)
                        "accounts" -> actions?.accountsPage { navigatePhone("profile") }?.let { addView(it) }
                        "notifications" -> actions?.notificationsPage()?.let { addView(it) }
                        else -> addProfileContent(this)
                    }
                },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            post { scrollY = phoneScrollTop }
        }
        phonePages[page] = PhonePageViews(header, scroll)
        headerHost.addView(header, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        pageHost.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }


    internal fun buildPhoneWorldHeader(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Design.dp(context, 20f), Design.dp(context, 16f), Design.dp(context, 20f), Design.dp(context, 16f))
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(eyebrow("WORLD"))
                addView(
                    Design.text(context, "我的世界", 27f, Color.parseColor("#FFEEF2FB"), bold = true),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 7f)
                    },
                )
                addView(
                    Design.text(
                        context,
                        repo.villageSnapshot?.let { "${it.tag} · 导出于 ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(it.exportedAtMillis)}" }
                            ?: "尚未导入村庄数据",
                        11.5f,
                        Color.parseColor("#99E2EAFA"),
                    ).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 6f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
    }




    internal fun buildPhoneNav(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 0f)
        minimumHeight = Design.dp(context, 66f)
        setPadding(Design.dp(context, 10f), 0, Design.dp(context, 10f), 0)
        addView(navSlot(tabButton("clock", "升级计时", "timer", repo.state.phonePage == "timer")))
        addView(navSlot(tabButton("world", "我的世界", "world", repo.state.phonePage == "world")))
        addView(navSlot(tabButton("settings", "设置", "profile", repo.state.phonePage == "profile")))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Design.dp(context, 66f))
    }

    internal fun updatePhoneNav(nav: View) {
        val group = nav as ViewGroup
        for (index in 0 until group.childCount) {
            val button = (group.getChildAt(index) as ViewGroup).getChildAt(0) as LinearLayout
            val active = button.tag == repo.state.phonePage ||
                (button.tag == "profile" && repo.state.phonePage in setOf("accounts", "notifications"))
            button.background = if (active) Components.goldGradient(context, 17f) else null
            val tint = Color.parseColor(if (active) "#FF261704" else "#57E2EAFA")
            (button.getChildAt(0) as ImageView).imageTintList = ColorStateList.valueOf(tint)
            (button.getChildAt(1) as TextView).setTextColor(tint)
        }
    }

    internal fun navSlot(button: View): View = FrameLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        addView(
            button,
            FrameLayout.LayoutParams(Design.dp(context, 66f), Design.dp(context, 52f), Gravity.CENTER),
        )
    }

    internal fun tabButton(iconName: String, label: String, page: String, active: Boolean): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            tag = page
            background = if (active) Components.goldGradient(context, 17f) else null
            isClickable = true
            Design.focusable(this)
            addView(
                Components.icon(context, iconName, 19f, Color.parseColor(if (active) "#FF261704" else "#57E2EAFA")),
                LinearLayout.LayoutParams(Design.dp(context, 19f), Design.dp(context, 19f)),
            )
            addView(
                Design.text(context, label, 9.5f, Color.parseColor(if (active) "#FF261704" else "#57E2EAFA"), bold = true, letterSpacing = 0.05f),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 3f)
                },
            )
            setOnClickListener { navigatePhone(page) }
        }

    // ---------- 平板布局 ----------

    internal fun buildTablet(): LinearLayout = LinearLayout(context).apply {
        tabletPages.clear()
        dirtyTabletPages.clear()
        shownTabletPage = null
        worldTabContentCache.clear()
        worldTabBarView = null
        worldContentHost = null
        orientation = LinearLayout.HORIZONTAL
        addView(buildSidebar(), LinearLayout.LayoutParams(Design.dp(context, 238f), ViewGroup.LayoutParams.MATCH_PARENT))
        tabletPageHost = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(context, 26f), Design.dp(context, 26f), Design.dp(context, 30f), Design.dp(context, 24f))
        }
        addView(tabletPageHost, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }

    internal fun updateTablet(invalidateOtherPages: Boolean = true) {
        updateSidebarNav(tabletTimerNav, repo.state.tabletPage == "timer", repo.currentAccount().pendingTasks().size.toString())
        updateSidebarNav(tabletWorldNav, repo.state.tabletPage == "world", null)
        updateSidebarNav(tabletProfileNav, repo.state.tabletPage in setOf("profile", "accounts", "notifications"), null)
        val pageHost = tabletPageHost ?: return
        val page = repo.state.tabletPage
        val pageChanged = shownTabletPage != page

        if (pageChanged) {
            tabletScrollTop = 0
            tabletPages.forEach { (key, view) ->
                view.visibility = if (key == page) View.VISIBLE else View.GONE
            }
            if (page !in tabletPages || page in dirtyTabletPages) {
                attachTabletPage(page, pageHost)
            }
            shownTabletPage = page
        } else {
            if (invalidateOtherPages) dirtyTabletPages.addAll(tabletPages.keys)
            if (page !in tabletPages || page in dirtyTabletPages) {
                attachTabletPage(page, pageHost)
            }
        }
        dirtyTabletPages.remove(page)
        tabletPages[page]?.visibility = View.VISIBLE
    }

    internal fun attachTabletPage(page: String, host: LinearLayout) {
        tabletPages[page]?.let { old ->
            host.removeView(old)
            dropRemainingViews(old)
        }
        val built = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            when (page) {
                "timer" -> addTabletTimerContent(this)
                "world" -> addTabletWorldContent(this)
                "accounts" -> {
                    addView(
                        buildSubPageHeader("ACCOUNT", "账号管理", "点击账号切换，点笔改名") {
                            navigateTablet("profile")
                        },
                    )
                    addView(
                        ScrollView(context).apply {
                            isVerticalScrollBarEnabled = false
                            addView(
                                LinearLayout(context).apply {
                                    orientation = LinearLayout.VERTICAL
                                    setPadding(Design.dp(context, 16f), 0, Design.dp(context, 16f), Design.dp(context, 16f))
                                    actions?.accountsPage { navigateTablet("profile") }?.let { addView(it) }
                                },
                                FrameLayout.LayoutParams(Design.dp(context, 720f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                    gravity = Gravity.CENTER_HORIZONTAL
                                },
                            )
                        },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
                    )
                }
                "notifications" -> {
                    addView(
                        buildSubPageHeader("NOTICE", "通知与提醒", "控制任务完成时的系统通知") {
                            navigateTablet("profile")
                        },
                    )
                    addView(
                        ScrollView(context).apply {
                            isVerticalScrollBarEnabled = false
                            addView(
                                LinearLayout(context).apply {
                                    orientation = LinearLayout.VERTICAL
                                    setPadding(Design.dp(context, 16f), 0, Design.dp(context, 16f), Design.dp(context, 16f))
                                    actions?.notificationsPage()?.let { addView(it) }
                                },
                                FrameLayout.LayoutParams(Design.dp(context, 720f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                    gravity = Gravity.CENTER_HORIZONTAL
                                },
                            )
                        },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
                    )
                }
                else -> addTabletProfileContent(this)
            }
        }
        tabletPages[page] = built
        host.addView(built, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    internal fun updateSidebarNav(button: View?, active: Boolean, badge: String?) {
        val group = button as? ViewGroup ?: return
        val tint = Color.parseColor(if (active) "#FFFFC46B" else "#80E2EAFA")
        group.background = if (active) GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(context, 13f).toFloat()
            setColor(Color.parseColor("#24FFC46B"))
            setStroke(Design.dp(context, 1f), Color.parseColor("#33FFC46B"))
        } else null
        (group.getChildAt(0) as ImageView).imageTintList = ColorStateList.valueOf(tint)
        (group.getChildAt(1) as TextView).apply {
            setTextColor(tint)
            setTypeface(typeface, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
        if (badge != null) (group.getChildAt(2) as? TextView)?.text = badge
    }

    internal fun buildSidebar(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(Design.dp(context, 14f), Design.dp(context, 24f), Design.dp(context, 14f), Design.dp(context, 18f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor("#08FFFFFF"))
        }
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Design.dp(context, 10f), 0, Design.dp(context, 10f), Design.dp(context, 24f))
                addView(
                    FrameLayout(context).apply {
                        layoutParams = LinearLayout.LayoutParams(Design.dp(context, 38f), Design.dp(context, 38f))
                        background = Components.goldGradient(context, 12f)
                        addView(Components.icon(context, "crown", 19f, Color.parseColor("#FF2A1A06")).apply {
                            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
                        })
                    },
                )
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(Design.text(context, "临刻", 13.5f, Color.parseColor("#FFEEF2FB"), bold = true))
                        addView(
                            Design.text(context, "COC TIMER", 9f, Color.parseColor("#59E2EAFA"), bold = true, letterSpacing = 0.2f).apply {
                                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 2f), 0, 0)
                            },
                        )
                    }.apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(context, 11f), 0, 0, 0)
                    },
                )
            },
        )
        addView(Design.text(context, "工作台", 9f, Color.parseColor("#47E2EAFA"), bold = true, letterSpacing = 0.22f).apply {
            setPadding(Design.dp(context, 12f), 0, 0, Design.dp(context, 8f))
        })
        tabletTimerNav = sidebarNav("clock", "升级计时", "timer", repo.state.tabletPage == "timer", repo.currentAccount().pendingTasks().size.toString())
        addView(tabletTimerNav)
        tabletWorldNav = sidebarNav("world", "我的世界", "world", repo.state.tabletPage == "world", null).apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 4f)
        }
        addView(tabletWorldNav)
        tabletProfileNav = sidebarNav("settings", "设置", "profile", repo.state.tabletPage == "profile", null).apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 4f)
        }
        addView(tabletProfileNav)
        addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = Components.glass(context, 16f)
                setPadding(Design.dp(context, 12f), Design.dp(context, 12f), Design.dp(context, 12f), Design.dp(context, 12f))
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(Design.text(context, "非官方粉丝工具", 10.5f, Color.parseColor("#99E2EAFA")))
                        addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                        addView(Components.chip(context, "V" + Design.versionName(context), small = true))
                    },
                )
            },
        )
    }

    internal fun sidebarNav(iconName: String, label: String, page: String, active: Boolean, badge: String?): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Design.dp(context, 12f), Design.dp(context, 11f), Design.dp(context, 12f), Design.dp(context, 11f))
            background = if (active) GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 13f).toFloat()
                setColor(Color.parseColor("#24FFC46B"))
                setStroke(Design.dp(context, 1f), Color.parseColor("#33FFC46B"))
            } else null
            isClickable = true
            Design.focusable(this)
            addView(Components.icon(context, iconName, 18f, Color.parseColor(if (active) "#FFFFC46B" else "#80E2EAFA")))
            addView(
                Design.text(context, label, 12.5f, Color.parseColor(if (active) "#FFFFC46B" else "#80E2EAFA"), bold = active).apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(context, 11f), 0, 0, 0)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            if (badge != null) {
                addView(Components.chip(context, badge, gold = true, small = true).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = Design.dp(context, 6f).toFloat()
                        setColor(Color.parseColor("#24FFC46B"))
                    }
                    setPadding(Design.dp(context, 6f), 1, Design.dp(context, 6f), 1)
                })
            }
            setOnClickListener { navigateTablet(page) }
        }

    internal fun addTabletWorldContent(container: LinearLayout) {
        container.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(eyebrow("WORLD"))
                        addView(
                            Design.text(context, "我的世界", 25f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                                (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 6f)
                            },
                        )
                        addView(
                            Design.text(
                                context,
                                repo.villageSnapshot?.let { "${it.tag} · 导出于 ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(it.exportedAtMillis)}" }
                                    ?: "尚未导入村庄数据",
                                11.5f,
                                Color.parseColor("#99E2EAFA"),
                            ).apply {
                                (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 5f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
            },
        )
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(Design.dp(context, 720f), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        addWorldPlaceholder(inner)
        container.addView(
            ScrollView(context).apply {
                isVerticalScrollBarEnabled = true
                addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                post { scrollY = tabletScrollTop }
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = Design.dp(context, 10f)
            },
        )
    }



    // ---------- 通用组件 ----------

    internal fun iconButton(iconName: String, label: String, radiusDp: Float = 14f, click: () -> Unit): View =
        FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f))
            background = Components.glass(context, radiusDp)
            isClickable = true
            Design.focusable(this)
            contentDescription = label
            addView(Components.icon(context, iconName, 19f, Color.parseColor("#D9EEF2FB")).apply {
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            })
            setOnClickListener { click() }
        }

}
