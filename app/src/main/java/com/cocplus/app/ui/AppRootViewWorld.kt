package com.cocplus.app.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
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
import com.cocplus.app.data.isNightWorld
import com.cocplus.app.data.isPending
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.CocIcons
import com.cocplus.jsonimport.VillageEntity
import com.cocplus.jsonimport.VillageSnapshotCodec
import com.cocplus.jsonimport.VillageWorld

    internal data class WorldCapacity(val gold: Long, val elixir: Long, val dark: Long = 0)

    /**
     * 名称右侧的小角标。只分两态：
     * 「可升级」实心薄荷＝现在就能动手；「需前置」描边琥珀＝差前置，点开看详情。
     */
    internal data class UpgradeBadgeSpec(
        val label: String,
        val textColor: Int,
        val fillColor: Int,
        val strokeColor: Int,
    )

    private val READY_BADGE = UpgradeBadgeSpec(
        label = "可升级",
        textColor = 0xFF0C2B25.toInt(),
        fillColor = 0xFF5FE3C0.toInt(),
        strokeColor = 0xBFFFF1DC.toInt(),
    )

    private val PREREQUISITE_BADGE = UpgradeBadgeSpec(
        label = "需前置",
        textColor = 0xFFF2C48A.toInt(),
        fillColor = 0x33F2C48A,
        strokeColor = 0x59F2C48A,
    )

    /** 正在跑的这一级：蓝色，别让它看着像「还能再升一级」。 */
    private val UPGRADING_BADGE = UpgradeBadgeSpec(
        label = "正在升级",
        textColor = 0xFF7CC7FF.toInt(),
        fillColor = 0x337CC7FF,
        strokeColor = 0x597CC7FF,
    )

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

    internal fun AppRootView.capacityAt(table: LongArray, level: Int): Long =
        if (level in 1..table.size) table[level - 1] else 0L

    internal fun AppRootView.storageTotal(items: List<VillageEntity>, dataId: Int, table: LongArray): Long =
        items.filter { it.dataId == dataId }
            .fold(0L) { total, item -> total + capacityAt(table, item.level) * item.count }

    internal fun AppRootView.worldCapacity(items: List<VillageEntity>, night: Boolean): WorldCapacity {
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

    internal fun AppRootView.formatCapacity(value: Long): String {
        if (value < 10_000) return value.toString()
        val wan = value / 10_000.0
        return if (wan % 1.0 == 0.0) "${wan.toLong()}万" else String.format(java.util.Locale.getDefault(), "%.1f万", wan)
    }

    internal fun AppRootView.upgradeDetailFor(item: VillageEntity, night: Boolean): UpgradeDetail {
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

    internal fun AppRootView.bindUpgradeClick(view: View, item: VillageEntity, night: Boolean, ongoingEnd: Long) {
        view.isClickable = true
        Design.focusable(view)
        view.setOnClickListener {
            actions?.openUpgradeDetail(upgradeDetailFor(item, night), ongoingEnd)
        }
    }
    /** 装备走矿石升级、不占工人/实验室，按需求不显示「可升」标签。 */
    private val EQUIPMENT_ID_RANGE = 106_000_000..106_999_999

    /**
     * 与升级详情弹窗使用同一套判定：
     * 正在跑的这一级给「正在升级」；能升给「可升级」；前置建筑在当前本等级下升得动才给「需前置」；
     * 要更高本、或前置本身被大本营卡住，就是现在升不了，不给角标。
     * ongoingEnd 由 [claimOngoingUpgrade] 在构建这张卡时算好，避免同一张卡既显示进度又能升。
     */
    internal fun AppRootView.upgradeBadgeSpec(item: VillageEntity, night: Boolean, ongoingEnd: Long): UpgradeBadgeSpec? {
        // 计时里的优先级最高：同一格既满足升级条件又正在升，应该显示「正在升级」。
        if (ongoingEnd > 0L) return UPGRADING_BADGE
        if (item.dataId in EQUIPMENT_ID_RANGE) return null
        val detail = upgradeDetailFor(item, night)
        if (detail.isBuild) return null
        return when {
            detail.canUpgrade -> READY_BADGE
            detail.prereqSolvable -> PREREQUISITE_BADGE
            else -> null
        }
    }

    /**
     * 这一格现在有没有正在跑的升级，返回结束时刻（没有则 0）。
     * 任务里的 level 记的是「升级前的等级」，必须连等级一起比，
     * 否则刚升完的那一级会被当成还在升。
     *
     * 同一级的多座建筑（导出里各占一条）在界面上名字、等级一模一样，没法分辨是哪一座，
     * 因此任务只能一次性「发」给排在最前面的那张卡：领过的任务 id 记账，
     * 后面同款卡就当作没在升，正常回落成「可升级」。
     */
    internal fun AppRootView.claimOngoingUpgrade(item: VillageEntity, night: Boolean): Long {
        val now = System.currentTimeMillis()
        val match = repo.currentAccount().pendingTasks(now).firstOrNull {
            it.dataId == item.dataId &&
                it.level == item.level &&
                it.isNightWorld() == night &&
                it.id !in ongoingClaimedTaskIds
        } ?: return 0L
        ongoingClaimedTaskIds += match.id
        return match.endAtMillis
    }

    internal fun AppRootView.upgradeBadgeView(spec: UpgradeBadgeSpec): View =
        Design.text(context, spec.label, 8f, spec.textColor, bold = true).apply {
            maxLines = 1
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 999f).toFloat()
                setColor(spec.fillColor)
                setStroke(Design.dp(context, 1f), spec.strokeColor)
            }
            setPadding(
                Design.dp(context, 5f),
                Design.dp(context, 2f),
                Design.dp(context, 5f),
                Design.dp(context, 2f),
            )
        }

    internal fun AppRootView.cachedIcon(path: String): Bitmap? = iconCache.get(path) ?: runCatching {
        context.assets.open(path).use { BitmapFactory.decodeStream(it) }
    }.getOrNull()?.also { iconCache.put(path, it) }

    internal fun AppRootView.prewarmIcons() {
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

    internal fun AppRootView.taskIconBox(task: AppTask, boxDp: Float, iconDp: Float, radiusDp: Float): View {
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
    internal fun AppRootView.addWorldPlaceholder(container: LinearLayout) {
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

    internal fun AppRootView.showWorldTabContent(host: FrameLayout) {
        val view = worldTabContentCache.getOrPut(worldTab) { buildWorldContent(worldTab) }
        // 缓存的 View 可能仍挂在重建前的旧 worldContentHost 上，直接 addView 会抛
        // "The specified child already has a parent"。先从旧父容器摘下再复用。
        (view.parent as? ViewGroup)?.removeView(view)
        host.removeAllViews()
        host.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    internal fun AppRootView.switchWorldTab(key: String) {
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

    internal fun AppRootView.buildWorldContent(tab: String): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        // 每次重建整页都重新分配计时任务，否则「正在升级」会一直挂在重建前的第一张卡上。
        ongoingClaimedTaskIds.clear()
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

    internal fun AppRootView.worldGlassCard(gold: Boolean = false): GradientDrawable = GradientDrawable().apply {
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
        setStroke(Design.dp(context, 1f), Color.parseColor(if (gold) "#59FFC46B" else "#20FFFFFF"))
    }

    internal fun AppRootView.worldEmptyCard(): View = LinearLayout(context).apply {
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

    internal fun AppRootView.worldGroupHeader(title: String, count: Int): View = LinearLayout(context).apply {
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

    internal fun AppRootView.worldTone(key: String): String = when {
        key.contains("build") || key.contains("deco") || key.contains("obstacle") -> "gold"
        key.contains("trap") || key.contains("unit") || key.contains("siege") -> "sky"
        key.contains("hero") || key.contains("pet") || key.contains("equip") || key.contains("guardian") -> "violet"
        key.contains("spell") || key.contains("helper") -> "mint"
        else -> "gold"
    }

    internal fun AppRootView.worldItemGrid(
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
            val hallOngoing = claimOngoingUpgrade(townHall, night)
            addView(
                worldTownHallCard(townHall, tone, capacity, night, hallOngoing).apply {
                    bindUpgradeClick(this, townHall, night, hallOngoing)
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
                        // 任务按卡片顺序发放：领到的那张显示「正在升级」，同款的其他卡回落成常规角标。
                        val ongoing = claimOngoingUpgrade(item, night)
                        addView(
                            worldItemCard(item, tone, night, ongoing).apply {
                                bindUpgradeClick(this, item, night, ongoing)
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

    /**
     * 卡片按压反馈：背景是可绘制对象时没有 ripple，点上去毫无反应。
     * 把卡片底作为 ripple 的内容层，mask 用同圆角矩形，按压光晕不会溢出圆角。
     */
    internal fun AppRootView.cardSurface(content: Drawable, radiusDp: Float): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(Color.parseColor("#26FFFFFF")),
        content,
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Design.dp(context, radiusDp).toFloat()
            setColor(Color.WHITE)
        },
    )

    /**
     * 单格储量：[色点 + 字段名] 一行，数值一行。
     * 数值走等宽数字，「万」是单位、降一档字号与不透明度，避免「1400万」四个字符等权。
     */
    internal fun AppRootView.capacityCell(label: String, value: String, color: String): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(
                        View(context).apply {
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(Color.parseColor(color))
                            }
                        },
                        LinearLayout.LayoutParams(Design.dp(context, 5f), Design.dp(context, 5f)),
                    )
                    addView(
                        Design.text(context, label, 10f, Color.parseColor("#8CE2EAFA")).apply { maxLines = 1 },
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { leftMargin = Design.dp(context, 5f) },
                    )
                },
            )
            addView(
                Design.text(context, value, 12.5f, Color.parseColor(color), bold = true).apply {
                    fontFeatureSettings = "tnum"
                    if (value.endsWith("万")) {
                        val unit = SpannableString(value)
                        unit.setSpan(
                            RelativeSizeSpan(0.82f),
                            value.length - 1,
                            value.length,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                        unit.setSpan(
                            ForegroundColorSpan(Color.parseColor(color) and 0x00FFFFFF or 0x99000000.toInt()),
                            value.length - 1,
                            value.length,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                        text = unit
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = Design.dp(context, 3f) }
                },
            )
        }

    /** 当前账号快照里的世界编号（形如 #L8RUYLGCG）；未导入村庄时返回 null。 */
    internal fun AppRootView.worldTagOfCurrentAccount(): String? = runCatching {
        repo.currentAccount().villageSnapshotRaw
            ?.takeIf { it.isNotEmpty() }
            ?.let { VillageSnapshotCodec.decode(it)?.tag }
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /**
     * 大本营主卡：三段式骨架 —— 头部（图标 + 名称，角标紧跟名称）/ 储量分组标签 / 等分数据带。
     * 内边距跟着 20dp 圆角放大，避免内容贴边。
     */
    internal fun AppRootView.worldTownHallCard(
        item: VillageEntity,
        tone: String,
        capacity: WorldCapacity,
        night: Boolean,
        ongoingEnd: Long,
    ): View = FrameLayout(context).apply {
        background = cardSurface(worldGlassCard(gold = true), 20f)
        // 主卡不显示「可升级」：大本营能升是常态，胶囊跟在标题旁只是噪音。
        // 「正在升级」「需前置」仍带信息量，保留。
        val badgeSpec = upgradeBadgeSpec(item, night, ongoingEnd)?.takeIf { it != READY_BADGE }
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    Design.dp(context, 16f),
                    Design.dp(context, 14f),
                    Design.dp(context, 16f),
                    Design.dp(context, 14f),
                )
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(
                            FrameLayout(context).apply {
                                layoutParams = LinearLayout.LayoutParams(Design.dp(context, 64f), Design.dp(context, 64f))
                                // 主卡底本身就是金色渐变，图标盒再用 tone 的 13% 金会叠成浑浊土黄，
                                // 外加 22% 黑描边像凹陷 —— 这里换中性底 + 淡金描边，让盒子浮在卡面上。
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.RECTANGLE
                                    cornerRadius = Design.dp(context, 18f).toFloat()
                                    setColor(Color.parseColor("#14FFFFFF"))
                                    setStroke(Design.dp(context, 1f), Color.parseColor("#45FFC46B"))
                                }
                                addView(
                                    ImageView(context).apply {
                                        layoutParams = FrameLayout.LayoutParams(
                                            Design.dp(context, 58f),
                                            Design.dp(context, 58f),
                                            Gravity.CENTER,
                                        )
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
                                    LinearLayout(context).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER_VERTICAL
                                        addView(
                                            Design.text(
                                                context,
                                                // 夜世界大本营在国服叫「建筑大师大本营」，不能和家乡的「大本营」混用。
                                                if (night) "${item.level}级建筑大师大本营" else "${item.level}级大本营",
                                                16f,
                                                Color.parseColor("#FFEEF2FB"),
                                                bold = true,
                                            ).apply {
                                                maxLines = 1
                                                ellipsize = TextUtils.TruncateAt.END
                                                gravity = Gravity.CENTER_VERTICAL
                                            },
                                            LinearLayout.LayoutParams(
                                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                            ),
                                        )
                                        if (badgeSpec != null) {
                                            addView(
                                                upgradeBadgeView(badgeSpec),
                                                LinearLayout.LayoutParams(
                                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                                ).apply { leftMargin = Design.dp(context, 8f) },
                                            )
                                        }
                                        addView(
                                            View(context),
                                            LinearLayout.LayoutParams(0, 1, 1f),
                                        )
                                    },
                                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                                )
                                // 第二行：世界编号。原来这块位置空着（角标去掉后更明显），
                                // 补一条静态弱色信息，既不抢标题，也让这一行不再是一个洞。
                                worldTagOfCurrentAccount()?.let { tag ->
                                    addView(
                                        Design.text(context, "世界编号 $tag", 9.5f, Color.parseColor("#66E2EAFA")).apply {
                                            letterSpacing = 0.02f
                                            maxLines = 1
                                            ellipsize = TextUtils.TruncateAt.END
                                        },
                                        LinearLayout.LayoutParams(
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                        ).apply { topMargin = Design.dp(context, 4f) },
                                    )
                                }
                            },
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                leftMargin = Design.dp(context, 14f)
                            },
                        )
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
                addView(
                    Design.text(context, "最大储量", 9.5f, Color.parseColor("#66E2EAFA")).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply {
                            // 和数据带内容的左边缘对齐（带内 12dp 内边距），否则两处会错开 12dp。
                            leftMargin = Design.dp(context, 12f)
                            topMargin = Design.dp(context, 10f)
                        }
                    },
                )
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = Design.dp(context, 12f).toFloat()
                            setColor(Color.parseColor("#0FFFFFFF"))
                        }
                        setPadding(
                            Design.dp(context, 12f),
                            Design.dp(context, 10f),
                            Design.dp(context, 12f),
                            Design.dp(context, 10f),
                        )
                        addView(
                            capacityCell(if (night) "建筑大师金币" else "金币", formatCapacity(capacity.gold), "#FFFFC46B"),
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                        )
                        addView(
                            capacityCell(if (night) "建筑大师圣水" else "圣水", formatCapacity(capacity.elixir), "#FFD58CFF"),
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                leftMargin = Design.dp(context, 6f)
                            },
                        )
                        if (!night) {
                            addView(
                                capacityCell("暗黑重油", formatCapacity(capacity.dark), "#FF5FE3C0"),
                                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    leftMargin = Design.dp(context, 6f)
                                },
                            )
                        }
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = Design.dp(context, 6f)
                    },
                )
            },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    internal fun AppRootView.worldItemCard(
        item: VillageEntity,
        tone: String,
        night: Boolean,
        ongoingEnd: Long,
    ): View = FrameLayout(context).apply {
        background = cardSurface(
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = Design.dp(context, 12f).toFloat()
                setColor(Color.parseColor("#0EFFFFFF"))
                setStroke(Design.dp(context, 1f), Color.parseColor("#1FFFFFFF"))
            },
            12f,
        )
        val badgeSpec = upgradeBadgeSpec(item, night, ongoingEnd)
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    Design.dp(context, 7f),
                    Design.dp(context, 6f),
                    Design.dp(context, 7f),
                    Design.dp(context, 6f),
                )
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
                        // 名称行：「可升级」角标跟名称同一行、垂直居中对齐，不再悬浮到卡片右上角。
                        addView(
                            LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                addView(
                                    Design.text(context, item.name, 10.5f, Color.parseColor("#FFEEF2FB"), bold = true).apply {
                                        maxLines = 1
                                        ellipsize = TextUtils.TruncateAt.END
                                        gravity = Gravity.CENTER_VERTICAL
                                    },
                                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                                )
                                if (badgeSpec != null) {
                                    addView(
                                        upgradeBadgeView(badgeSpec),
                                        LinearLayout.LayoutParams(
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                        ).apply { leftMargin = Design.dp(context, 4f) },
                                    )
                                }
                            },
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ),
                        )
                        val badge = buildString {
                            if (item.level > 0) append("Lv.${item.level}")
                            if (item.count > 1) append(if (isEmpty()) "×${item.count}" else " · ×${item.count}")
                            if (isEmpty()) append("×${item.count}")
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
            },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    internal fun AppRootView.worldTabBar(): View = LinearLayout(context).apply {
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
