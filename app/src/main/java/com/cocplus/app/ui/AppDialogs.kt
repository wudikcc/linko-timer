package com.cocplus.app.ui

import android.app.Activity
import android.view.View
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.UpgradeDetail

class AppDialogs(
    activity: Activity,
    repo: AppStateRepository,
    toast: ToastHost,
    onStateChanged: () -> Unit = {},
) {
    private val host = DialogHost(activity)
    private val accounts = AccountDialogs(activity, repo, toast, onStateChanged, host)
    private val tasks = TaskDialogs(activity, repo, toast, host)
    private val settings = NotificationDialogs(activity, repo, toast, host)
    private val upgrade = UpgradeDetailDialogs(activity, host)
    private val about = AboutDialog(activity, host)

    fun openAccounts() = accounts.openAccounts()
    fun openAbout() = about.openAbout()
    fun openUpgradeDetail(detail: UpgradeDetail) = upgrade.openUpgradeDetail(detail)
    fun buildAccountsView(onSwitched: () -> Unit): View = accounts.buildAccountsView(onSwitched)
    fun openTask() = tasks.openTask()
    fun openSettings() = settings.openSettings()
    fun buildNotificationsView(): View = settings.buildNotificationsView()
}
