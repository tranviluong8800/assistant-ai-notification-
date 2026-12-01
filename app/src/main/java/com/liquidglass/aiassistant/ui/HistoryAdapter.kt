package com.liquidglass.aiassistant.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.liquidglass.aiassistant.R
import com.liquidglass.aiassistant.logic.StoredHistoryItem

class HistoryAdapter(
    private val onReplayClick: (StoredHistoryItem) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    private val items = mutableListOf<StoredHistoryItem>()

    fun submitList(newItems: List<StoredHistoryItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history_card, parent, false)
        return HistoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvModeBadge: TextView = itemView.findViewById(R.id.tvHistoryModeBadge)
        private val tvSource: TextView = itemView.findViewById(R.id.tvHistorySource)
        private val tvTime: TextView = itemView.findViewById(R.id.tvHistoryTime)
        private val tvUserQuery: TextView = itemView.findViewById(R.id.tvHistoryUserQuery)
        private val tvAiReply: TextView = itemView.findViewById(R.id.tvHistoryAiReply)
        private val btnReplayHistory: TextView = itemView.findViewById(R.id.btnReplayHistory)

        fun bind(item: StoredHistoryItem) {
            tvModeBadge.text = item.modeName
            tvSource.text = item.sourceLabel
            tvTime.text = item.timeText
            tvUserQuery.text = item.userQuery
            tvAiReply.text = item.aiReply

            btnReplayHistory.setOnClickListener {
                onReplayClick(item)
            }
        }
    }
}
