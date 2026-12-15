package com.cocplus.app

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.IdleAdvisor
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.UpgradeCatalog
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.data.UpgradeOffer
import com.cocplus.app.ui.AppActions
import com.cocplus.app.ui.AppDialogs
import com.cocplus.app.ui.AppRootView
import com.cocplus.app.ui.ImportDialogs
import com.cocplus.app.ui.ToastHost
import com.cocplus.app.widget.NextCompletionWidget
import com.cocplus.reminder.ReminderScheduler

class MainActivity : AppCompatActivity(), AppActions {

    private lateinit var rootView: AppRootView
    private val repo by lazy { AppStateRepository.get(this) }
    private val upgradeCatalog by lazy { UpgradeCatalog(this) }
    private lateinit var dialogs: AppDialogs
    private lateinit var importDialogs: ImportDialogs
    private lateinit var toastHost: ToastHost
    private var resumedOnce = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        ReminderScheduler.ensureChannel(this)
        requestNotificationPermission()

        toastHost = ToastHost(this)
        dialogs = AppDialogs(this, repo, toastHost) { rootView.rerender(invalidateOtherPages = true) }
        importDialogs = ImportDialogs(this, repo, toastHost)
        rootView = AppRootView(this)
        setContentView(rootView)
        rootView.bind(this)
        rootView.post {
            ReminderSync.rescheduleAll(this, repo.state)
            dialogs.autoCheckUpdate { rootView.refreshPage("profile") }
        }
        handleWidgetIntent(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!rootView.handleBack()) finish()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (resumedOnce) rootView.rerender()
        resumedOnce = true
        NextCompletionWidget.requestRefresh(this)
        IdleAdvisor.notifyIfNeeded(this, repo, upgradeCatalog)
        if (::dialogs.isInitialized) dialogs.resumeUpdateInstall()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        rootView.rerender(invalidateOtherPages = true)
    }

    override fun openImport() = importDialogs.openImport()

    override fun openAccounts() = dialogs.openAccounts()

    override fun accountsPage(onSwitched: () -> Unit): View = dialogs.buildAccountsView(onSwitched)

    override fun openTask() = dialogs.openTask()

    override fun openSettings() = dialogs.openSettings()

    override fun notificationsPage(): View = dialogs.buildNotificationsView()

    override fun openUpgradeDetail(detail: UpgradeDetail, ongoingEndAtMillis: Long) =
        dialogs.openUpgradeDetail(detail, ongoingEndAtMillis)

    override fun about() = dialogs.openAbout()

    override fun checkUpdate() = dialogs.openUpdate()

    override fun toast(message: String) = toastHost.show(message)

    override fun manualTask(prefill: UpgradeOffer?) = dialogs.openManualTask(prefill)

    override fun taskDetail(taskId: String) = dialogs.openTaskDetail(taskId)

    override fun shareProgress() = dialogs.openShare()

    override fun widgetManager() = dialogs.openWidgetManager()

    private fun handleWidgetIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(NextCompletionWidget.EXTRA_OPEN_IMPORT, false) != true) return
        intent.removeExtra(NextCompletionWidget.EXTRA_OPEN_IMPORT)
        rootView.post { importDialogs.openImport() }
    }

    override fun onDestroy() {
        if (::dialogs.isInitialized) dialogs.cancelUpdates()
        super.onDestroy()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
    }
}
