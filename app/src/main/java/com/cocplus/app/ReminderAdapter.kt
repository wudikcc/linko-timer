package com.cocplus.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.cocplus.app.R
import com.cocplus.model.TimerCategory
import com.cocplus.model.TimerRecord
import com.google.android.material.materialswitch.MaterialSwitch
import java.text.SimpleDateFormat
import java.util.Locale

class ReminderAdapter(
    private val onToggle: (TimerRecord, Boolean) -> Unit,
) : RecyclerView.Adapter<ReminderAdapter.ViewHolder>() {

    private val items = mutableListOf<TimerRecord>()
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    fun submit(list: List<TimerRecord>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_reminder, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val record = items[position]
        holder.name.text = record.name
        holder.end.text = "结束于 ${timeFormat.format(record.endAtMillis)}"
        val leads = record.leadTimesMinutes.filter { it > 0 }
        holder.lead.text = if (leads.isEmpty()) {
            "结束时提醒"
        } else {
            "提前 ${leads.joinToString("、")} 分钟提醒"
        }
        val iconColor = when (record.category) {
            TimerCategory.BUILDING -> R.color.gold
            TimerCategory.HERO -> R.color.violet_hi
            TimerCategory.ARMY -> R.color.mint
            TimerCategory.SPELL -> R.color.sky
            TimerCategory.EQUIPMENT -> R.color.gold_hi
            TimerCategory.OTHER -> R.color.muted
        }
        holder.iconView.setImageResource(when (record.category) {
            TimerCategory.BUILDING -> R.drawable.ic_crown
            TimerCategory.HERO -> R.drawable.ic_sword
            TimerCategory.ARMY -> R.drawable.ic_flask
            TimerCategory.SPELL -> R.drawable.ic_bolt
            else -> R.drawable.ic_shield
        })
        holder.iconView.setColorFilter(
            androidx.core.content.ContextCompat.getColor(holder.iconView.context, iconColor)
        )
        holder.iconBox.setBackgroundResource(when (record.category) {
            TimerCategory.BUILDING -> R.drawable.bg_icon_gold
            TimerCategory.HERO -> R.drawable.bg_icon_violet
            TimerCategory.ARMY -> R.drawable.bg_icon_mint
            TimerCategory.SPELL -> R.drawable.bg_icon_sky
            else -> R.drawable.bg_icon_neutral
        })
        holder.switch.setOnCheckedChangeListener(null)
        holder.switch.isChecked = record.reminderEnabled
        holder.switch.contentDescription = record.name
        holder.switch.setOnCheckedChangeListener { _, checked -> onToggle(record, checked) }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.reminderName)
        val end: TextView = view.findViewById(R.id.reminderEnd)
        val lead: TextView = view.findViewById(R.id.reminderLead)
        val switch: MaterialSwitch = view.findViewById(R.id.switchReminder)
        val iconView: ImageView = view.findViewById(R.id.reminderIcon)
        val iconBox: FrameLayout = view.findViewById(R.id.reminderIconBox)
    }
}
