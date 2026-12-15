package com.cocplus.app.ui

import android.app.Activity
import android.view.View
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.UpgradeCatalog
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.data.UpgradeOffer
import com.cocplus.app.update.UpdateController

class AppDialogs(
    activity: Activity,
    repo: AppStateRepository,
    toast: ToastHost,
    onStateChanged: () -> Unit = {},
) {
    private val host = DialogHost(activity)
    private val catalog = UpgradeCatalog(activity)
    private val accounts = AccountDialogs(activity, repo, toast, onStateChanged, host)
    private val tasks = TaskDialogs(activity, repo, toast, host)
    private val settings = NotificationDialogs(activity, repo, toast, host)
    private val upgrade = UpgradeDetailDialogs(activity, host)
    private val editor = TaskEditorDialogs(activity, repo, catalog, toast, host)
    private val share = ShareDialogs(activity, repo, catalog, toast, host)
    private val widgets = WidgetManagerDialogs(activity, repo, toast, host)
    private val updateController = UpdateController(activity)
    private val update = UpdateDialog(activity, host, updateController) { onStateChanged() }
    private val about = AboutDialog(activity, host) { update.open() }

    fun openAccounts() = accounts.openAccounts()
    fun openAbout() = about.openAbout()
    fun openUpgradeDetail(detail: UpgradeDetail, ongoingEndAtMillis: Long = 0L) =
        upgrade.openUpgradeDetail(detail, ongoingEndAtMillis)
    fun buildAccountsView(onSwitched: () -> Unit): View = accounts.buildAccountsView(onSwitched)
    fun openTask() = tasks.openTask()
    fun openSettings() = settings.openSettings()
    fun buildNotificationsView(): View = settings.buildNotificationsView()
    fun openManualTask(prefill: UpgradeOffer? = null) = editor.openManualTask(prefill)
    fun openTaskDetail(taskId: String) = editor.openTaskDetail(taskId)
    fun openOfferPicker(title: String, onPick: (UpgradeOffer) -> Unit) = editor.openOfferPicker(title, onPick)
    fun openShare() = share.openShare()
    fun openWidgetManager() = widgets.openManager()
    fun openUpdate() = update.open()
    fun autoCheckUpdate(onAvailable: () -> Unit) = updateController.autoCheck { onAvailable() }
    fun resumeUpdateInstall() = update.resumePendingInstall()
    fun cancelUpdates() = updateController.cancel()
}
