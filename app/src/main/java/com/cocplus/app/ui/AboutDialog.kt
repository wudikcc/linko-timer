package com.cocplus.app.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cocplus.app.R
import com.cocplus.app.data.AppAccount
import com.cocplus.app.data.AppStateRepository
import com.cocplus.app.data.GROUP_BUILDING
import com.cocplus.app.data.ReminderSync
import com.cocplus.app.data.pendingTasks
import com.cocplus.app.data.UpgradeDetail
import com.cocplus.app.design.Design
import com.cocplus.jsonimport.VillageSnapshotCodec
import java.util.Calendar

class AboutDialog(
    private val activity: Activity,
    private val host: DialogHost,
) {
    fun openAbout() {
        if (host.isShowing()) return
        val (dialog, root) = host.createDialog(
            activity.getString(R.string.about_title),
            activity.getString(R.string.about_subtitle, Design.versionName(activity)),
            440f,
        )
        root.addView(
            Design.text(activity, activity.getString(R.string.disclaimer_full), 11.5f, Color.parseColor("#DCE8F7")).apply {
                setLineSpacing(Design.dp(activity, 5f).toFloat(), 1f)
            },
        )
        host.show(dialog, 440f)
    }

}
