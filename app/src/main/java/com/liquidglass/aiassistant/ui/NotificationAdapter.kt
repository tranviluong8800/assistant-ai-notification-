package com.liquidglass.aiassistant.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.liquidglass.aiassistant.R
import com.liquidglass.aiassistant.logic.StoredNotificationItem

class NotificationAdapter(
    private val onSpeakClick: (StoredNotificationItem) -> Unit,
    private val onOpenUrlClick: (String, String) -> Unit
) : RecyclerView.Adapter<NotificationAdapter.NotificationViewHolder>() {

    private val items = mutableListOf<StoredNotificationItem>()

    fun submitList(newItems: List<StoredNotificationItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotificationViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_notification_card, parent, false)
        return NotificationViewHolder(view)
    }

    override fun onBindViewHolder(holder: NotificationViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class NotificationViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvAppName: TextView = itemView.findViewById(R.id.tvNotifAppName)
        private val tvCategoryPill: TextView = itemView.findViewById(R.id.tvNotifCategoryPill)
        private val tvTime: TextView = itemView.findViewById(R.id.tvNotifTime)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvNotifTitle)
        private val tvBody: TextView = itemView.findViewById(R.id.tvNotifBody)
        private val tvExtractedInfo: TextView = itemView.findViewById(R.id.tvNotifExtractedInfo)
        private val btnSpeakNotif: TextView = itemView.findViewById(R.id.btnSpeakNotif)
        private val btnOpenNotifLink: TextView = itemView.findViewById(R.id.btnOpenNotifLink)

        fun bind(item: StoredNotificationItem) {
            tvAppName.text = item.appName
            tvCategoryPill.text = item.category
            tvTime.text = item.timeText
            tvTitle.text = item.title
            tvBody.text = item.body

            if (!item.extractedSummary.isNullOrBlank()) {
                tvExtractedInfo.visibility = View.VISIBLE
                tvExtractedInfo.text = item.extractedSummary
            } else {
                tvExtractedInfo.visibility = View.GONE
            }

            btnSpeakNotif.setOnClickListener {
                onSpeakClick(item)
            }

            val url = item.firstUrl
            if (!url.isNullOrBlank()) {
                btnOpenNotifLink.visibility = View.VISIBLE
                btnOpenNotifLink.setOnClickListener {
                    onOpenUrlClick(url, "${item.appName}: ${item.title}")
                }
            } else {
                btnOpenNotifLink.visibility = View.GONE
                btnOpenNotifLink.setOnClickListener(null)
            }
        }
    }
}
