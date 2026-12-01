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
    fun openUpgradeDetail(detail: UpgradeDetail)
    fun about()
    fun toast(message: String)
}

class AppRootView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val repo = AppStateRepository.get(context)
    private val upgradeCatalog = UpgradeCatalog(context)
    private val handler = Handler(Looper.getMainLooper())
    private var actions: AppActions? = null
    private var phoneScrollTop = 0
    private var tabletScrollTop = 0
    private var worldTab = "home"
    private var phoneScroll: ScrollView? = null
    private var tabletScroll: ScrollView? = null
    private var phoneLayout: LinearLayout? = null
    private var tabletLayout: LinearLayout? = null
    private var phoneHeaderHost: FrameLayout? = null
    private var phonePageHost: FrameLayout? = null
    private var phoneNav: View? = null
    private var tabletPageHost: LinearLayout? = null
    private var tabletTimerNav: View? = null
    private var tabletWorldNav: View? = null
    private var tabletProfileNav: View? = null
    private var observingState = false
    private val remainingViews = mutableMapOf<String, TextView>()
    private var knownPendingTaskIds: Set<String>? = null

    private val iconCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private data class WorldCapacity(val gold: Long, val elixir: Long, val dark: Long = 0)

    private val homeStorageCapacity = longArrayOf(
        1_500, 3_000, 6_000, 12_000, 25_000, 45_000, 100_000, 225_000, 450_000,
        850_000, 1_750_000, 2_000_000, 3_000_000, 4_000_000, 4_500_000, 5_000_000,
        5_250_000, 5_500_000,
    )
    private val darkStorageCapacity = longArrayOf(
        10_000, 17_500, 40_000, 75_000, 140_000, 180_000, 220_000, 280_000, 330_000,
        350_000, 360_000, 370_000,
    )
    private val homeHallGoldCapacity = longArrayOf(
        1_000, 2_500, 10_000, 50_000, 100_000, 300_000, 500_000, 750_000, 1_000_000,
        1_500_000, 2_000_000, 2_000_000, 2_000_000, 2_000_000, 2_000_000, 2_000_000,
        2_000_000, 2_000_000,
    )
    private val homeHallDarkCapacity = longArrayOf(
        0, 0, 0, 0, 0, 0, 2_500, 5_000, 10_000, 20_000, 20_000, 20_000, 20_000,
        20_000, 20_000, 20_000, 20_000, 20_000,
    )
    private val nightStorageCapacity = longArrayOf(
        70_000, 150_000, 250_000, 350_000, 600_000, 800_000, 1_200_000, 1_600_000,
        2_000_000, 2_500_000,
    )
    private val nightHallCapacity = longArrayOf(
        50_000, 75_000, 100_000, 150_000, 900_000, 900_000, 1_100_000, 1_300_000,
        1_500_000, 1_500_000,
    )

    private fun capacityAt(table: LongArray, level: Int): Long =
        if (level in 1..table.size) table[level - 1] else 0L

    private fun storageTotal(items: List<VillageEntity>, dataId: Int, table: LongArray): Long =
        items.filter { it.dataId == dataId }
            .fold(0L) { total, item -> total + capacityAt(table, item.level) * item.count }

    private fun worldCapacity(items: List<VillageEntity>, night: Boolean): WorldCapacity {
        if (night) {
            val hall = capacityAt(nightHallCapacity, items.firstOrNull { it.dataId == 1000034 }?.level ?: 0)
            return WorldCapacity(
                gold = hall + storageTotal(items, 1000038, nightStorageCapacity),
                elixir = hall + storageTotal(items, 1000036, nightStorageCapacity),
            )
        }
        val hallGold = capacityAt(homeHallGoldCapacity, items.firstOrNull { it.dataId == 1000001 }?.level ?: 0)
        val hallDark = capacityAt(homeHallDarkCapacity, items.firstOrNull { it.dataId == 1000001 }?.level ?: 0)
        return WorldCapacity(
            gold = hallGold + storageTotal(items, 1000005, homeStorageCapacity),
            elixir = hallGold + storageTotal(items, 1000003, homeStorageCapacity),
            dark = hallDark + storageTotal(items, 1000024, darkStorageCapacity),
        )
    }

    private fun formatCapacity(value: Long): String {
        if (value < 10_000) return value.toString()
        val wan = value / 10_000.0
        return if (wan % 1.0 == 0.0) "${wan.toLong()}万" else String.format(java.util.Locale.getDefault(), "%.1f万", wan)
    }

    private fun upgradeDetailFor(item: VillageEntity, night: Boolean): UpgradeDetail {
        val world = if (night) repo.villageSnapshot?.night else repo.villageSnapshot?.home
        val allItems = world?.groups.orEmpty().flatMap { it.items }
        val hallId = if (night) 1000034 else 1000001
        val hallLevel = allItems.firstOrNull { it.dataId == hallId }?.level ?: 0
        val capacity = worldCapacity(allItems, night)
        return upgradeCatalog.detailFor(
            item = item,
            allItems = allItems,
            hallLevel = hallLevel,
            night = night,
            goldCapacity = capacity.gold,
            elixirCapacity = capacity.elixir,
            darkCapacity = capacity.dark,
        )
    }

    private fun View.bindUpgradeClick(item: VillageEntity, night: Boolean) {
        isClickable = true
        Design.focusable(this)
        setOnClickListener {
            actions?.openUpgradeDetail(upgradeDetailFor(item, night))
        }
    }

    private class PhonePageViews(val header: View, val scroll: ScrollView)
    private val phonePages = mutableMapOf<String, PhonePageViews>()
    private val dirtyPhonePages = mutableSetOf<String>()
    private var shownPhonePage: String? = null
    private val tabletPages = mutableMapOf<String, View>()
    private val dirtyTabletPages = mutableSetOf<String>()
    private var shownTabletPage: String? = null
    private var profilePanel = "menu"
    private var iconsPrewarmed = false
    private var worldLoading = false
    private var worldTabBarView: View? = null
    private var worldContentHost: FrameLayout? = null
    private val worldTabContentCache = mutableMapOf<String, View>()
    private var knownSnapshot: Any? = repo.villageSnapshot

    private fun cachedIcon(path: String): Bitmap? = iconCache.get(path) ?: runCatching {
        context.assets.open(path).use { BitmapFactory.decodeStream(it) }
    }.getOrNull()?.also { iconCache.put(path, it) }

    private fun prewarmIcons() {
        if (iconsPrewarmed || repo.villageSnapshot == null) return
        iconsPrewarmed = true
        Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            upgradeCatalog.preload()
            runCatching {
                context.assets.list("icons").orEmpty()
                    .filter { it.endsWith(".webp", ignoreCase = true) }
                    .forEach { name ->
                        val path = "icons/$name"
                        if (iconCache.get(path) == null) {
                            runCatching {
                                context.assets.open(path).use { BitmapFactory.decodeStream(it) }
                            }.getOrNull()?.let { iconCache.put(path, it) }
                        }
                    }
            }
        }.apply { isDaemon = true }.start()
    }

    private val stateListener: () -> Unit = {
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
    private val tick = object : Runnable {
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

    /** 逐级返回：设置二级菜单 -> 设置，其它页面 -> 计时页；返回 false 表示已到首页。 */
    fun handleBack(): Boolean {
        val page = if (isTablet) repo.state.tabletPage else repo.state.phonePage
        if (page == "profile" && profilePanel != "menu") {
            profilePanel = "menu"
            refreshPage(page)
            return true
        }
        if (page in setOf("accounts", "notifications")) {
            if (isTablet) repo.setTabletPage("profile") else repo.setPhonePage("profile")
            return true
        }
        if (page != "timer") {
            if (isTablet) repo.setTabletPage("timer") else repo.setPhonePage("timer")
            return true
        }
        return false
    }

    private fun refreshPage(page: String) {
        if (isTablet) dirtyTabletPages.add(page) else dirtyPhonePages.add(page)
        rerender(invalidateOtherPages = false)
    }

    private fun navigatePhone(page: String) {
        val resetPanel = page == "profile" && profilePanel != "menu"
        if (resetPanel) profilePanel = "menu"
        if (repo.state.phonePage == page) {
            if (resetPanel) refreshPage(page)
        } else {
            repo.setPhonePage(page)
        }
    }

    private fun navigateTablet(page: String) {
        val resetPanel = page == "profile" && profilePanel != "menu"
        if (resetPanel) profilePanel = "menu"
        if (repo.state.tabletPage == page) {
            if (resetPanel) refreshPage(page)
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

    private fun updateTicking() {
        handler.removeCallbacks(tick)
        if (isAttachedToWindow && windowVisibility == VISIBLE) handler.post(tick)
    }

    private val isTablet: Boolean
        get() = resources.configuration.smallestScreenWidthDp >= 600

    private fun render(invalidateOtherPages: Boolean = true) {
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

    private fun buildPhone(): LinearLayout = LinearLayout(context).apply {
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

    private fun attachWorldLoadingPage(headerHost: FrameLayout, pageHost: FrameLayout) {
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

    private fun buildWorldIfPending() {
        if (!worldLoading || repo.state.phonePage != "world") return
        val headerHost = phoneHeaderHost ?: return
        val pageHost = phonePageHost ?: return
        attachPhonePage("world", headerHost, pageHost)
        worldLoading = false
    }

    private fun updatePhone(invalidateOtherPages: Boolean = true) {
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

    private fun attachPhonePage(page: String, headerHost: FrameLayout, pageHost: FrameLayout) {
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
            else -> buildPhoneProfileHeader()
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
                        else -> addProfileContent(this, "phone")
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

    private fun dropRemainingViews(view: View) {
        if (view is TextView) remainingViews.values.remove(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) dropRemainingViews(view.getChildAt(index))
        }
    }

    private fun buildPhoneTimerHeader(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Design.dp(context, 20f), Design.dp(context, 18f), Design.dp(context, 20f), 0)
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(eyebrow("UPGRADE"))
                        addView(
                            Design.text(context, "升级计时", 27f, Color.parseColor("#FFEEF2FB"), bold = true),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 7f)
                            },
                        )
                        addView(
                            Design.text(context, "建筑与科技升级进度 · 到期自动提醒", 11.5f, Color.parseColor("#99E2EAFA")),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 6f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                addView(
                    iconButton("plus", "导入 JSON") { actions?.openImport() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    private fun buildPhoneWorldHeader(): View = LinearLayout(context).apply {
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

    private fun taskIconBox(task: AppTask, boxDp: Float, iconDp: Float, radiusDp: Float): View {
        val asset = CocIcons.assetPath(task.dataId, task.level)
        if (asset == null) return Components.iconBox(context, task.icon, task.tone, boxDp, iconDp, radiusDp)
        return FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(Design.dp(context, boxDp), Design.dp(context, boxDp))
            background = Design.iconBoxDrawable(context, task.tone, radiusDp)
            addView(ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(Design.dp(context, iconDp), Design.dp(context, iconDp), Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
                cachedIcon(asset)?.let { setImageBitmap(it) }
            })
        }
    }

    private fun addWorldPlaceholder(container: LinearLayout) {
        if (repo.villageSnapshot == null) {
            container.addView(
                worldEmptyCard(),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            return
        }
        val tabBar = worldTabBar()
        worldTabBarView = tabBar
        container.addView(
            tabBar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        FrameLayout(context).apply {
            worldContentHost = this
            container.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            showWorldTabContent(this)
        }
    }

    private fun showWorldTabContent(host: FrameLayout) {
        val view = worldTabContentCache.getOrPut(worldTab) { buildWorldContent(worldTab) }
        host.removeAllViews()
        host.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun switchWorldTab(key: String) {
        if (worldTab == key) return
        worldTab = key
        worldTabBarView?.let { old ->
            val parent = old.parent as? ViewGroup ?: return@let
            val index = parent.indexOfChild(old)
            val params = old.layoutParams
            parent.removeView(old)
            val bar = worldTabBar()
            worldTabBarView = bar
            parent.addView(bar, index, params)
        }
        worldContentHost?.let { showWorldTabContent(it) }
    }

    private fun buildWorldContent(tab: String): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val world = if (tab == "night") repo.villageSnapshot?.night else repo.villageSnapshot?.home
        if (world == null || world.groups.isEmpty()) {
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = worldGlassCard()
                    setPadding(Design.dp(context, 18f), Design.dp(context, 28f), Design.dp(context, 18f), Design.dp(context, 28f))
                    addView(Design.text(context, "该世界暂无数据", 13f, Color.parseColor("#FFEEF2FB"), bold = true))
                    addView(
                        Design.text(
                            context,
                            "导入包含${if (tab == "night") "夜世界" else "主世界"}数据的 JSON 后再来看看",
                            11f,
                            Color.parseColor("#99E2EAFA"),
                        ).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { topMargin = Design.dp(context, 8f) }
                        },
                    )
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 12f)
                },
            )
            return@apply
        }
        val columns = 2
        val night = tab == "night"
        val hallId = if (night) 1000034 else 1000001
        val allItems = world.groups.flatMap { it.items }
        val townHall = allItems.firstOrNull { it.dataId == hallId }
        val capacity = worldCapacity(allItems, night)
        world.groups.forEachIndexed { index, group ->
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(worldGroupHeader(group.title, group.items.size))
                    addView(
                        worldItemGrid(
                            items = group.items,
                            columns = columns,
                            groupKey = group.key,
                            townHall = townHall?.takeIf { group.items.any { item -> item.dataId == hallId } },
                            capacity = capacity,
                            night = night,
                        ),
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(context, 9f)
                        },
                    )
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, if (index == 0) 18f else 20f)
                },
            )
        }
    }

    private fun worldGlassCard(gold: Boolean = false): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = Design.dp(context, 20f).toFloat()
        setColors(
            intArrayOf(
                Color.parseColor(if (gold) "#2AFFC46B" else "#17FFFFFF"),
                Color.parseColor(if (gold) "#10FFFFFF" else "#0AFFFFFF"),
                Color.parseColor("#06FFFFFF"),
            ),
        )
        orientation = GradientDrawable.Orientation.TL_BR
        setStroke(Design.dp(context, 1f), Color.parseColor(if (gold) "#4DFFC46B" else "#20FFFFFF"))
    }

    private fun worldEmptyCard(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = worldGlassCard(gold = true)
        setPadding(Design.dp(context, 18f), Design.dp(context, 34f), Design.dp(context, 18f), Design.dp(context, 32f))
        addView(
            FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(Design.dp(context, 56f), Design.dp(context, 56f))
                background = Components.goldGradient(context, 18f)
                addView(Components.icon(context, "world", 30f, Color.parseColor("#FF261704")).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER,
                    )
                })
            },
        )
        addView(
            Design.text(context, "尚未导入村庄数据", 15f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = Design.dp(context, 14f) }
            },
        )
        addView(
            Design.text(context, "在计时页点右上角导入按钮，复制游戏导出的 JSON", 11.5f, Color.parseColor("#99E2EAFA")).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = Design.dp(context, 8f) }
            },
        )
    }

    private fun worldGroupHeader(title: String, count: Int): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(
            View(context).apply { background = Components.goldGradient(context, 2f) },
            LinearLayout.LayoutParams(Design.dp(context, 3f), Design.dp(context, 15f)),
        )
        addView(
            Design.text(context, title, 13f, Color.parseColor("#FFFFE0AC"), bold = true, letterSpacing = 0.04f),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = Design.dp(context, 8f) },
        )
        addView(
            Components.chip(context, count.toString(), gold = true, small = true),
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

    private fun worldTone(key: String): String = when {
        key.contains("build") || key.contains("deco") || key.contains("obstacle") -> "gold"
        key.contains("trap") || key.contains("unit") || key.contains("siege") -> "sky"
        key.contains("hero") || key.contains("pet") || key.contains("equip") -> "violet"
        key.contains("spell") || key.contains("helper") -> "mint"
        else -> "gold"
    }

    private fun worldItemGrid(
        items: List<VillageEntity>,
        columns: Int,
        groupKey: String,
        townHall: VillageEntity? = null,
        capacity: WorldCapacity? = null,
        night: Boolean = false,
    ): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val tone = worldTone(groupKey)
        if (townHall != null && capacity != null) {
            addView(
                worldTownHallCard(townHall, tone, capacity, night).apply {
                    bindUpgradeClick(townHall, night)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = Design.dp(context, 6f)
                },
            )
        }
        val remaining = if (townHall == null) items else items.filterNot { it.dataId == townHall.dataId }
        remaining.chunked(columns).forEachIndexed { rowIndex, row ->
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    row.forEachIndexed { colIndex, item ->
                        addView(
                            worldItemCard(item, tone).apply {
                                bindUpgradeClick(item, night)
                            },
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (colIndex > 0) leftMargin = Design.dp(context, 8f)
                            },
                        )
                    }
                    repeat(columns - row.size) {
                        addView(
                            View(context),
                            LinearLayout.LayoutParams(0, Design.dp(context, 1f), 1f).apply {
                                if (row.isNotEmpty()) leftMargin = Design.dp(context, 8f)
                            },
                        )
                    }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (rowIndex > 0 || townHall != null) topMargin = Design.dp(context, 6f)
                },
            )
        }
    }

    private fun capacityCell(label: String, value: String, color: String): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(Design.text(context, label, 10f, Color.parseColor("#99E2EAFA")))
            addView(
                Design.text(context, value, 12f, Color.parseColor(color), bold = true).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = Design.dp(context, 2f) }
                },
            )
        }

    private fun worldTownHallCard(
        item: VillageEntity,
        tone: String,
        capacity: WorldCapacity,
        night: Boolean,
    ): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = Design.dp(context, 110f)
        background = worldGlassCard(gold = true)
        setPadding(Design.dp(context, 12f), Design.dp(context, 10f), Design.dp(context, 12f), Design.dp(context, 10f))
        addView(
            FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(Design.dp(context, 64f), Design.dp(context, 64f))
                background = Design.iconBoxDrawable(context, tone, 16f)
                addView(
                    ImageView(context).apply {
                        layoutParams = FrameLayout.LayoutParams(Design.dp(context, 54f), Design.dp(context, 54f), Gravity.CENTER)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        CocIcons.assetPath(item.dataId, item.level)?.let { path ->
                            cachedIcon(path)?.let { setImageBitmap(it) }
                        }
                    },
                )
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    Design.text(
                        context,
                        "${item.level}级大本营",
                        16f,
                        Color.parseColor("#FFEEF2FB"),
                        bold = true,
                    ),
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply {
                leftMargin = Design.dp(context, 12f)
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(context, "最大储量", 10.5f, Color.parseColor("#99E2EAFA"), bold = true),
                )
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        addView(
                            capacityCell(if (night) "建筑大师金币" else "金币", formatCapacity(capacity.gold), "#FFFFC46B"),
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                        )
                        addView(
                            capacityCell(if (night) "建筑大师圣水" else "圣水", formatCapacity(capacity.elixir), "#FFD58CFF"),
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                leftMargin = Design.dp(context, 4f)
                            },
                        )
                        if (!night) {
                            addView(
                                capacityCell("暗黑重油", formatCapacity(capacity.dark), "#FF5FE3C0"),
                                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    leftMargin = Design.dp(context, 4f)
                                },
                            )
                        }
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 4f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f).apply {
                leftMargin = Design.dp(context, 12f)
            },
        )
    }

    private fun worldItemCard(item: VillageEntity, tone: String): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(context, 12f).toFloat()
            setColor(Color.parseColor("#12FFFFFF"))
            setStroke(Design.dp(context, 1f), Color.parseColor("#1FFFFFFF"))
        }
        setPadding(Design.dp(context, 7f), Design.dp(context, 6f), Design.dp(context, 7f), Design.dp(context, 6f))
        addView(
            FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(Design.dp(context, 38f), Design.dp(context, 38f))
                background = Design.iconBoxDrawable(context, tone, 10f)
                addView(
                    ImageView(context).apply {
                        layoutParams = FrameLayout.LayoutParams(Design.dp(context, 30f), Design.dp(context, 30f), Gravity.CENTER)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        CocIcons.assetPath(item.dataId, item.level)?.let { path ->
                            cachedIcon(path)?.let { setImageBitmap(it) }
                        }
                    },
                )
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(context, item.name, 10.5f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                val badge = buildString {
                    if (item.level > 0) append("Lv.${item.level}")
                    if (item.count > 1) append(if (isEmpty()) "×${item.count}" else " · ×${item.count}")
                    if (isEmpty()) append("—")
                }
                addView(
                    Design.text(context, badge, 9.5f, Color.parseColor("#FFFFC46B"), bold = true).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = Design.dp(context, 2f) }
                    },
                )
                if (item.cooldownSeconds > 0) {
                    addView(
                        Design.text(context, "冷却 ${item.cooldownSeconds / 60} 分", 8.5f, Color.parseColor("#FF5FE3C0")).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { topMargin = Design.dp(context, 1f) }
                        },
                    )
                }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = Design.dp(context, 7f)
            },
        )
    }

    private fun worldTabBar(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        background = Components.glass(context, 16f)
        setPadding(Design.dp(context, 4f), Design.dp(context, 4f), Design.dp(context, 4f), Design.dp(context, 4f))
        val tabs = listOf("home" to "主世界", "night" to "夜世界")
        tabs.forEach { (key, label) ->
            val active = worldTab == key
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    minimumHeight = Design.dp(context, 36f)
                    background = if (active) Components.goldGradient(context, 12f) else null
                    isClickable = true
                    Design.focusable(this)
                    addView(Design.text(context, label, 11f, Color.parseColor(if (active) "#FF261704" else "#B8E2EAFA"), bold = true))
                    setOnClickListener { switchWorldTab(key) }
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (key == "night") leftMargin = Design.dp(context, 4f)
                },
            )
        }
    }

    private fun buildPhoneProfileHeader(): View = LinearLayout(context).apply {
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
                    Design.text(context, "账号、通知与授权信息", 11.5f, Color.parseColor("#99E2EAFA")),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 6f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
    }

    private fun addPhoneTimerContent(container: LinearLayout) {
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val account = repo.currentAccount()
        val now = System.currentTimeMillis()
        val ongoingTasks = account.pendingTasks(now)
        var any = false
        list.addView(Components.groupTitle(context, "账号切换"))
        list.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(accountButton(), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(
                    launchCocCard(),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 10f)
            },
        )
        listOf(GROUP_BUILDING, GROUP_ARMY).forEach { group ->
            val items = ongoingTasks.filter { it.group == group }
            if (items.isEmpty()) return@forEach
            any = true
            list.addView(
                Components.groupTitle(context, if (group == GROUP_BUILDING) "建筑和英雄" else "军队升级"),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, if (list.childCount == 0) 0f else 6f)
                },
            )
            items.forEach { task ->
                list.addView(
                    phoneTaskRow(task),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 10f)
                    },
                )
            }
        }
        if (!any) {
            list.addView(
                emptyState("phone"),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 12f)
                },
            )
        }
        container.addView(
            list,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 12f)
            },
        )

        container.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = Components.glass(context, 16f)
                setPadding(Design.dp(context, 14f), Design.dp(context, 12f), Design.dp(context, 14f), Design.dp(context, 12f))
                addView(Components.chip(context, "提示", gold = true, small = true))
                addView(
                    Design.text(
                        context,
                        "在游戏设置导出 JSON，点右上角导入按钮可粘贴或选择文件",
                        10f,
                        Color.parseColor("#80E2EAFA"),
                    ).apply {
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = Design.dp(context, 8f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 12f)
            },
        )
    }

    private data class TaskDisplayParts(
        val name: String,
        val levelRange: String,
        val helperAssigned: Boolean,
    )

    private fun taskDisplayParts(task: AppTask): TaskDisplayParts {
        val helperAssigned = task.name.contains("学徒持续指派") ||
            runCatching { org.json.JSONObject(task.rawText).optBoolean("helper_recurrent", false) }.getOrDefault(false)
        val currentLevel = if (task.level > 0) {
            task.level
        } else {
            Regex("""Lv\.(\d+)""").find(task.name)?.groupValues?.get(1)?.toIntOrNull() ?: -1
        }
        val levelRange = if (currentLevel > 0) "Lv.$currentLevel → Lv.${currentLevel + 1}" else ""
        val displayName = task.name
            .replace(Regex("""\s*·\s*Lv\.\d+"""), "")
            .replace(Regex("""\s*·\s*学徒持续指派"""), "")
            .trim()
        return TaskDisplayParts(displayName, levelRange, helperAssigned)
    }

    private fun phoneTaskRow(task: AppTask): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        setOnClickListener { toggleTask(task.id) }
        addView(taskIconBox(task, 38f, 30f, 12f))
        val parts = taskDisplayParts(task)
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    Design.text(context, parts.name, 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                if (parts.levelRange.isNotEmpty() || parts.helperAssigned) {
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            if (parts.levelRange.isNotEmpty()) {
                                addView(
                                    Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true),
                                )
                            }
                            if (parts.helperAssigned) {
                                addView(
                                    Components.chip(context, "学徒", gold = true, small = true),
                                    LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ).apply { leftMargin = Design.dp(context, 6f) },
                                )
                            }
                        },
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = Design.dp(context, 4f) },
                    )
                }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 8f), 0)
            },
        )
        addView(
            Design.text(
                context,
                Design.formatEnd(task.endAtMillis),
                14f,
                Color.parseColor("#FFE0AC"),
                bold = true,
                monospace = true,
            ).apply { gravity = Gravity.END },
            LinearLayout.LayoutParams(
                Design.dp(context, 114f),
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = Design.dp(context, 10f) },
        )
        addView(taskSwitch(task, "46"))
    }

    private fun buildPhoneNav(): View = LinearLayout(context).apply {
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

    private fun updatePhoneNav(nav: View) {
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

    private fun navSlot(button: View): View = FrameLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        addView(
            button,
            FrameLayout.LayoutParams(Design.dp(context, 66f), Design.dp(context, 52f), Gravity.CENTER),
        )
    }

    private fun tabButton(iconName: String, label: String, page: String, active: Boolean): View =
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

    private fun buildTablet(): LinearLayout = LinearLayout(context).apply {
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

    private fun updateTablet(invalidateOtherPages: Boolean = true) {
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

    private fun attachTabletPage(page: String, host: LinearLayout) {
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

    private fun updateSidebarNav(button: View?, active: Boolean, badge: String?) {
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

    private fun buildSidebar(): View = LinearLayout(context).apply {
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
                        addView(Components.chip(context, "V0.1.0", small = true))
                    },
                )
                addView(
                    Design.text(context, context.getString(R.string.disclaimer_short), 9.5f, Color.parseColor("#47E2EAFA")).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 10f), 0, 0)
                    },
                )
            },
        )
    }

    private fun sidebarNav(iconName: String, label: String, page: String, active: Boolean, badge: String?): View =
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

    private fun addTabletTimerContent(container: LinearLayout) {
        container.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Design.dp(context, 16f), Design.dp(context, 14f), Design.dp(context, 16f), 0)
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(eyebrow("UPGRADE"))
                        addView(
                            Design.text(context, "升级计时", 25f, Color.parseColor("#FFEEF2FB"), bold = true),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 6f)
                            },
                        )
                        addView(
                            Design.text(context, "建筑与科技升级进度 · 到期自动提醒", 11f, Color.parseColor("#99E2EAFA")),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = Design.dp(context, 5f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                addView(
                    iconButton("plus", "导入 JSON") { actions?.openImport() },
                    LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f)).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
            },
        )
        tabletScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 0, Design.dp(context, 4f), 0)
                    addView(
                        tabletTaskGrid(),
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = Design.dp(context, 12f)
                        },
                    )
                },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            post { scrollY = tabletScrollTop }
        }
        container.addView(tabletScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = Design.dp(context, 10f)
        })
    }

    private fun addTabletWorldContent(container: LinearLayout) {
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

    private fun addTabletProfileContent(container: LinearLayout) {
        container.addView(
            LinearLayout(context).apply {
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
                            Design.text(context, "账号、通知与授权信息", 11.5f, Color.parseColor("#99E2EAFA")).apply {
                                (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 5f), 0, 0)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
            },
        )
        tabletScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, Design.dp(context, 18f), 0, 0)
                    addProfileContent(this, "tablet")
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

    private fun tabletTaskGrid(): View {
        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val account = repo.currentAccount()
        val ongoingTasks = account.pendingTasks()
        grid.addView(Components.groupTitle(context, "账号切换", tablet = true))
        grid.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(accountButton(), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(
                    launchCocCard(),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = Design.dp(context, 10f)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 10f)
            },
        )
        listOf(GROUP_BUILDING, GROUP_ARMY).forEach { group ->
            val items = ongoingTasks.filter { it.group == group }
            if (items.isEmpty()) return@forEach
            grid.addView(
                Components.groupTitle(context, if (group == GROUP_BUILDING) "建筑和英雄" else "军队升级", tablet = true).apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, Design.dp(context, 6f), 0, 0)
                },
            )
            var index = 0
            while (index < items.size) {
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                val first = items[index]
                val second = items.getOrNull(index + 1)
                row.addView(
                    tabletTaskCard(first),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                if (second != null) {
                    row.addView(
                        tabletTaskCard(second),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(Design.dp(context, 10f), 0, 0, 0)
                        },
                    )
                } else {
                    row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                }
                grid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, 9f)
                })
                index += 2
            }
        }
        if (ongoingTasks.isEmpty()) {
            grid.addView(emptyState("tablet"), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 10f)
            })
        }
        return grid
    }

    private fun tabletTaskCard(task: AppTask): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = Components.glass(context, 15f)
        setPadding(Design.dp(context, 12f), Design.dp(context, 10f), Design.dp(context, 12f), Design.dp(context, 10f))
        val parts = taskDisplayParts(task)
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(taskIconBox(task, 28f, 24f, 10f))
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(Design.text(context, parts.name, 12f, Color.parseColor("#FFEEF2FB"), bold = true))
                        if (parts.helperAssigned) {
                            addView(
                                Components.chip(context, "学徒", gold = true, small = true),
                                LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                ).apply { topMargin = Design.dp(context, 3f) },
                            )
                        }
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(Design.dp(context, 8f), 0, Design.dp(context, 8f), 0)
                    },
                )
                addView(taskSwitch(task, "38"))
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
                if (parts.levelRange.isNotEmpty()) {
                    addView(
                        Design.text(context, parts.levelRange, 10.5f, Color.parseColor("#FFE0AC"), bold = true).apply {
                            (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, Design.dp(context, 10f), 0)
                        },
                    )
                }
                addView(Design.text(context, Design.formatEnd(task.endAtMillis), 19f, Color.parseColor("#FFE0AC"), bold = true, monospace = true))
                addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                addView(
                    Design.text(context, "剩余 ${Design.formatRemaining(task.endAtMillis)}", 9.5f, Color.parseColor("#7AE2EAFA")).apply {
                        remainingViews[task.id] = this
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 7f)
            },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = Design.dp(context, 999f).toFloat()
                            setColor(Color.parseColor("#12FFFFFF"))
                        }
                        addView(
                            View(context).apply {
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.RECTANGLE
                                    cornerRadius = Design.dp(context, 999f).toFloat()
                                    setColor(Color.parseColor("#FFFF9F43"))
                                }
                            },
                            LinearLayout.LayoutParams(0, Design.dp(context, 3f), task.progress.toFloat()),
                        )
                        addView(View(context), LinearLayout.LayoutParams(0, Design.dp(context, 3f), (100 - task.progress).toFloat()))
                    },
                    LinearLayout.LayoutParams(0, Design.dp(context, 3f), 1f),
                )
                addView(
                    Design.text(context, "${task.progress}%", 9f, Color.parseColor("#CCE0AC"), bold = true, monospace = true).apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Design.dp(context, 8f), 0, 0, 0)
                    },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Design.dp(context, 7f)
            },
        )
    }

    // ---------- 通用组件 ----------

    private fun eyebrow(text: String): TextView = Design.text(
        context, text, 9.5f, Color.parseColor("#C7FFC46B"), bold = true, letterSpacing = 0.24f,
    )

    private fun buildSubPageHeader(eyebrowText: String, title: String, subtitle: String, onBack: () -> Unit): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Design.dp(context, 20f), Design.dp(context, 16f), Design.dp(context, 20f), Design.dp(context, 16f))
            addView(
                FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(Design.dp(context, 42f), Design.dp(context, 42f))
                    background = Components.glass(context, 12f)
                    isClickable = true
                    Design.focusable(this)
                    contentDescription = "返回设置"
                    addView(
                        Components.icon(context, "chev", 20f, Color.parseColor("#FFFFC46B")).apply {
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

    private fun cocPackage(): String? {
        val pm = context.packageManager
        return listOf("com.tencent.tmgp.supercell.clashofclans", "com.supercell.clashofclans")
            .firstOrNull { runCatching { pm.getApplicationInfo(it, 0) }.isSuccess }
    }

    private fun cocIconBox(): View {
        val box = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(Design.dp(context, 38f), Design.dp(context, 38f))
            background = Design.iconBoxDrawable(context, "gold", 12f)
        }
        val image = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(Design.dp(context, 30f), Design.dp(context, 30f), Gravity.CENTER)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val pkg = cocPackage()
        val appIcon = pkg?.let { runCatching { context.packageManager.getApplicationIcon(it) }.getOrNull() }
        if (appIcon != null) {
            image.setImageDrawable(appIcon)
        } else {
            image.setImageResource(Design.icon(context, "spark"))
            runCatching { image.drawable.setTint(Color.parseColor("#FFFFC46B")) }
        }
        box.addView(image)
        return box
    }

    private fun launchCoc() {
        val pkg = cocPackage() ?: return
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(pkg) ?: Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkg)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun launchCocCard(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        addView(cocIconBox())
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(context, "启动COC", 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    Design.text(context, "打开部落冲突", 10.5f, Color.parseColor("#57E2EAFA")).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }.apply {
                        (layoutParams as? LinearLayout.LayoutParams)?.topMargin = Design.dp(context, 4f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 12f), 0)
            },
        )
        setOnClickListener { launchCoc() }
    }

    private fun accountButton(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Components.glass(context, 19f)
        setPadding(Design.dp(context, 15f), Design.dp(context, 13f), Design.dp(context, 15f), Design.dp(context, 13f))
        isClickable = true
        Design.focusable(this)
        setOnClickListener { actions?.openAccounts() }
        addView(Components.iconBox(context, "user", "gold", 38f, 30f, 12f))
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    Design.text(context, repo.currentAccount().name, 13f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
                addView(
                    Design.text(
                        context,
                        repo.villageSnapshot?.tag?.takeIf { it.isNotBlank() } ?: "未导入村庄",
                        10.5f,
                        Color.parseColor("#57E2EAFA"),
                    ).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 4f)
                    },
                )
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(Design.dp(context, 12f), 0, Design.dp(context, 4f), 0)
            },
        )
        addView(
            Components.icon(context, "chev", 12f, Color.parseColor("#FFFFC46B")).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.leftMargin = Design.dp(context, 4f)
            },
        )
    }

    private fun iconButton(iconName: String, label: String, radiusDp: Float = 14f, click: () -> Unit): View =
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

    private fun taskSwitch(task: AppTask, variant: String): PillSwitch {
        val compact = variant == "38"
        return PillSwitch(
            context,
            widthDp = if (compact) 38f else 46f,
            heightDp = if (compact) 23f else 28f,
            thumbDp = if (compact) 17f else 20f,
        ).apply {
            setCheckedSilently(task.enabled)
            contentDescription = "${if (task.enabled) "关闭" else "开启"}${task.name}提醒"
            addOnCheckedChangeListener { toggleTask(task.id) }
        }
    }

    private fun toggleTask(id: String) {
        val found = repo.findTask(id) ?: return
        val task = found.second
        val enabled = !task.enabled
        repo.update {
            accounts.forEach { account ->
                val index = account.tasks.indexOfFirst { it.id == id }
                if (index >= 0) account.tasks[index] = account.tasks[index].copy(enabled = enabled)
            }
        }
        ReminderSync.sync(context, task.copy(enabled = enabled), repo.state)
        actions?.toast("${task.name}：${if (enabled) "提醒已开启" else "提醒已关闭"}")
    }

    private fun addProfileContent(container: LinearLayout, device: String) {
        var cardView: View? = null

        fun backRow(title: String, hint: String, onBack: () -> Unit): View = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Components.glass(context, 16f)
            setPadding(Design.dp(context, 12f), Design.dp(context, 12f), Design.dp(context, 12f), Design.dp(context, 12f))
            isClickable = true
            Design.focusable(this)
            addView(
                FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(Design.dp(context, 38f), Design.dp(context, 38f))
                    background = Components.glass(context, 12f)
                    addView(Components.icon(context, "chev", 18f, Color.parseColor("#FFFFC46B")).apply {
                        rotation = 180f
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER,
                        )
                    })
                },
            )
            addView(
                Design.text(context, title, 13f, Color.parseColor("#FFEEF2FB"), bold = true),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = Design.dp(context, 12f)
                },
            )
            addView(Design.text(context, hint, 10f, Color.parseColor("#57E2EAFA")))
            setOnClickListener { onBack() }
        }

        fun renderCard() {
            cardView?.let { container.removeView(it) }
            val built: View = when (profilePanel) {
                "accounts" -> LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(
                        backRow("账号管理", "点击账号切换") { profilePanel = "menu"; renderCard() },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            bottomMargin = Design.dp(context, 10f)
                        },
                    )
                    actions?.accountsPage { profilePanel = "menu"; renderCard() }?.let { addView(it) }
                }
                "notifications" -> LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(
                        backRow("通知与提醒", "提醒设置") { profilePanel = "menu"; renderCard() },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            bottomMargin = Design.dp(context, 10f)
                        },
                    )
                    actions?.notificationsPage()?.let { addView(it) }
                }
                else -> LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = Components.glass(context, 22f)
                    setPadding(Design.dp(context, 4f), Design.dp(context, 4f), Design.dp(context, 4f), Design.dp(context, 4f))
                    addView(menuRow("user", "账号管理", "t-gold") {
                        profilePanel = "accounts"
                        renderCard()
                    })
                    addView(menuRow("bell", "通知与提醒", "t-gold") {
                        profilePanel = "notifications"
                        renderCard()
                    })
                    addView(menuRow("window", "桌面组件管理", "t-gold") {})
                    addView(menuRow("spark", "主题切换", "t-gold") {})
                    addView(menuRow("info", "关于 / 免责声明", "t-gold") { actions?.about() })
                    addView(
                        Design.text(context, context.getString(R.string.disclaimer_short), 9.5f, Color.parseColor("#80E2EAFA")).apply {
                            setPadding(Design.dp(context, 12f), 0, Design.dp(context, 12f), Design.dp(context, 10f))
                        },
                    )
                }
            }
            container.addView(
                built,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Design.dp(context, if (profilePanel == "menu") 12f else 4f)
                },
            )
            cardView = built
        }
        renderCard()
    }

    private fun decoratedTitle(title: String, textSize: Float, textColor: Int): View =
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

    private fun menuRow(iconName: String, title: String, tone: String?, click: () -> Unit): View =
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
            addView(Components.icon(context, "chev", 15f, Color.parseColor("#4DE2EAFA")))
            setOnClickListener { click() }
        }

    private fun emptyState(device: String): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = Components.glass(context, 22f)
        setPadding(Design.dp(context, 18f), Design.dp(context, 30f), Design.dp(context, 18f), Design.dp(context, 30f))
        addView(
            Design.text(context, "当前账号还没有数据", 17f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = Design.dp(context, 20f)
            },
        )
        addView(
            Components.primaryButton(context, "导入 JSON").apply {
                minimumWidth = Design.dp(context, 176f)
                (getChildAt(0) as? TextView)?.textSize = 13f
                setOnClickListener { actions?.openImport() }
            },
        )
    }
}
