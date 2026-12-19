package com.lightclicker.app.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lightclicker.app.R
import com.lightclicker.app.data.ClickPreset
import com.lightclicker.app.data.StopMode

class PresetAdapter(
    private val onSelect: (ClickPreset) -> Unit,
    private val onRename: (ClickPreset) -> Unit,
    private val onDelete: (ClickPreset) -> Unit
) : RecyclerView.Adapter<PresetAdapter.ViewHolder>() {

    private var items: List<ClickPreset> = emptyList()
    private var activeId: String = ""

    fun submit(presets: List<ClickPreset>, activePresetId: String) {
        items = presets
        activeId = activePresetId
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_preset, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val preset = items[position]
        val isActive = preset.id == activeId
        holder.bind(preset, isActive, items.size > 1)
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val container = itemView.findViewById<LinearLayout>(R.id.presetContainer)
        private val tvName = itemView.findViewById<TextView>(R.id.tvPresetName)
        private val tvActive = itemView.findViewById<TextView>(R.id.tvPresetActive)
        private val tvSummary = itemView.findViewById<TextView>(R.id.tvPresetSummary)
        private val btnRename = itemView.findViewById<ImageButton>(R.id.btnRenamePreset)
        private val btnDelete = itemView.findViewById<ImageButton>(R.id.btnDeletePreset)

        fun bind(preset: ClickPreset, isActive: Boolean, allowDelete: Boolean) {
            tvName.text = preset.name
            tvActive.visibility = if (isActive) View.VISIBLE else View.GONE
            container.setBackgroundResource(
                if (isActive) R.drawable.bg_card_active else R.drawable.bg_input_field
            )

            val firstInterval = preset.points.firstOrNull()?.intervalMs ?: 500L
            val stopLabel = when (preset.stopMode) {
                StopMode.INFINITE -> "无限循环"
                StopMode.MAX_CYCLES -> "${preset.maxCycles} 轮"
                StopMode.DURATION_SECONDS -> "${preset.durationSeconds} 秒"
            }
            val jitterLabel = if (preset.jitter.enabled) " · 随机偏移" else ""
            tvSummary.text = "${preset.points.size} 个点位 · 间隔 ${firstInterval}ms · $stopLabel$jitterLabel"

            container.setOnClickListener { onSelect(preset) }
            btnRename.setOnClickListener { onRename(preset) }
            btnDelete.isEnabled = allowDelete
            btnDelete.alpha = if (allowDelete) 1f else 0.35f
            btnDelete.setOnClickListener {
                if (allowDelete) onDelete(preset)
            }
        }
    }
}
