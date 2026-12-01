package com.cocplus.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.cocplus.app.R
import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerCategory
import com.cocplus.model.TimerRecord
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Locale

class TimerRecordAdapter(
    private val onDelete: (TimerRecord) -> Unit,
) : RecyclerView.Adapter<TimerRecordAdapter.ViewHolder>() {

    private val items = mutableListOf<TimerRecord>()
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())

    fun submit(list: List<TimerRecord>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun refresh() = notifyDataSetChanged()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_record, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val record = items[position]
        holder.name.text = record.name
        holder.remaining.text = when (record.status) {
            RecordStatus.COMPLETED -> "已完成"
            else -> "剩余 ${formatDuration(record.remainingSeconds)}"
        }
        holder.end.text = "结束时间：${timeFormat.format(record.endAtMillis)}"
        holder.meta.text = "手动 · ${record.rawText}"
        holder.progress.progress = when {
            record.status == RecordStatus.COMPLETED -> 100
            record.durationSeconds <= 0 -> 0
            else -> (record.remainingSeconds * 100 / record.durationSeconds).toInt().coerceIn(0, 100)
        }
        val icon = when (record.category) {
            TimerCategory.BUILDING -> R.drawable.ic_crown to R.color.gold
            TimerCategory.HERO -> R.drawable.ic_sword to R.color.violet_hi
            TimerCategory.ARMY -> R.drawable.ic_flask to R.color.mint
            TimerCategory.SPELL -> R.drawable.ic_bolt to R.color.sky
            TimerCategory.EQUIPMENT -> R.drawable.ic_shield to R.color.gold_hi
            TimerCategory.OTHER -> R.drawable.ic_shield to R.color.muted
        }
        holder.iconView.setImageResource(icon.first)
        holder.iconView.setColorFilter(
            androidx.core.content.ContextCompat.getColor(holder.iconView.context, icon.second)
        )
        holder.iconBox.setBackgroundResource(when (record.category) {
            TimerCategory.BUILDING -> R.drawable.bg_icon_gold
            TimerCategory.HERO -> R.drawable.bg_icon_violet
            TimerCategory.ARMY -> R.drawable.bg_icon_mint
            TimerCategory.SPELL -> R.drawable.bg_icon_sky
            else -> R.drawable.bg_icon_neutral
        })
        holder.progress.progressDrawable = androidx.core.content.ContextCompat.getDrawable(
            holder.progress.context,
            if (record.status == RecordStatus.COMPLETED) R.drawable.bg_progress_green else R.drawable.bg_progress
        )
        holder.delete.setOnClickListener { onDelete(record) }
    }

    override fun getItemCount(): Int = items.size

    private fun formatDuration(seconds: Long): String = buildString {
        val days = seconds / 86_400
        val hours = (seconds % 86_400) / 3_600
        val minutes = (seconds % 3_600) / 60
        val rest = seconds % 60
        if (days > 0) append("${days}天")
        if (hours > 0) append("${hours}小时")
        if (minutes > 0) append("${minutes}分钟")
        if (rest > 0 || (days == 0L && hours == 0L && minutes == 0L)) append("${rest}秒")
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.recordName)
        val remaining: TextView = view.findViewById(R.id.recordRemaining)
        val end: TextView = view.findViewById(R.id.recordEnd)
        val meta: TextView = view.findViewById(R.id.recordMeta)
        val progress: ProgressBar = view.findViewById(R.id.recordProgress)
        val delete: MaterialButton = view.findViewById(R.id.btnDeleteRecord)
        val iconView: ImageView = view.findViewById(R.id.recordIcon)
        val iconBox: FrameLayout = view.findViewById(R.id.recordIconBox)
    }
}
