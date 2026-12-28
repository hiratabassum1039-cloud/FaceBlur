package com.example.faceblur.ui.adapter

import com.example.faceblur.core.MediaThumbnailLoader
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.faceblur.R
import com.example.faceblur.databinding.ItemRecentEditHorizontalBinding
import com.example.faceblur.model.RecentEditItem

class RecentEditsHorizontalAdapter(
    private var items: List<RecentEditItem>,
    private val onItemClick: (RecentEditItem) -> Unit
) : RecyclerView.Adapter<RecentEditsHorizontalAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemRecentEditHorizontalBinding) :
        RecyclerView.ViewHolder(binding.root) {
        var thumbnailJob: kotlinx.coroutines.Job? = null
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRecentEditHorizontalBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.binding.tvTitle.text = item.title
        val subtitleText = "${item.mediaType.name} • ${item.faceCount} Faces"
        holder.binding.tvSubtitle.text = subtitleText

        holder.thumbnailJob?.cancel()
        holder.thumbnailJob = MediaThumbnailLoader.bind(holder.binding.imgThumbnail, item)

        holder.itemView.setOnClickListener {
            onItemClick(item)
        }
    }

    override fun onViewRecycled(holder: ViewHolder) {
        holder.thumbnailJob?.cancel()
        holder.thumbnailJob = null
        super.onViewRecycled(holder)
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<RecentEditItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}