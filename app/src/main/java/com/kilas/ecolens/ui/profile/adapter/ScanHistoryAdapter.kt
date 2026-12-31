package com.kilas.ecolens.ui.profile.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.kilas.ecolens.data.model.ScanRecord
import com.kilas.ecolens.data.model.WasteCategory
import com.kilas.ecolens.databinding.ItemScanHistoryBinding
import com.kilas.ecolens.util.formatDateTime
import com.kilas.ecolens.util.formatPercent

/**
 * RecyclerView adapter for the scan history list on the Profile screen.
 * Now backed by [ScanRecord] from Firestore instead of Room's ScanHistoryEntity.
 */
class ScanHistoryAdapter(
    private var items: List<ScanRecord> = emptyList()
) : RecyclerView.Adapter<ScanHistoryAdapter.ViewHolder>() {

    fun submitList(newItems: List<ScanRecord>) {
        items = newItems
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemScanHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemScanHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        val category = WasteCategory.fromLabel(item.category)

        holder.binding.tvHistoryCategoryName.setText(category.nameResId)
        holder.binding.tvHistoryCategoryName.setTextColor(ContextCompat.getColor(context, category.colorResId))

        holder.binding.tvHistoryCategoryBadge.text = category.emoji
        holder.binding.tvHistoryCategoryBadge.backgroundTintList =
            ContextCompat.getColorStateList(context, category.lightBgResId)

        holder.binding.tvHistoryConfidence.text = context.formatPercent(item.confidence, 1)

        // Convert Firestore Timestamp to millis for date formatting
        val timestampMillis = item.timestamp?.toDate()?.time ?: 0L
        holder.binding.tvHistoryTimestamp.text = if (timestampMillis > 0) {
            context.formatDateTime(timestampMillis)
        } else {
            "-"
        }
    }

    override fun getItemCount(): Int = items.size
}
