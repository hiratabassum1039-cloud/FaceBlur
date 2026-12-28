package com.example.faceblur.ui.adapter

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.faceblur.R
import com.example.faceblur.core.MediaThumbnailLoader
import com.example.faceblur.databinding.ItemRecentEditBinding
import com.example.faceblur.model.RecentEditItem
import kotlinx.coroutines.Job
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class RecentEditsAdapter(
    private var items: List<RecentEditItem>,
    private val onItemClick: (RecentEditItem) -> Unit,
    private val onOptionsClick: (RecentEditItem, View) -> Unit
) : RecyclerView.Adapter<RecentEditsAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemRecentEditBinding) : RecyclerView.ViewHolder(binding.root) {
        var thumbnailJob: Job? = null
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(ItemRecentEditBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val binding = holder.binding
        val group = dateGroup(item.timestamp)
        val first = position == 0 || dateGroup(items[position - 1].timestamp) != group
        val last = position == items.lastIndex || dateGroup(items[position + 1].timestamp) != group
        binding.tvDateHeader.visibility = if (first) View.VISIBLE else View.GONE
        binding.tvDateHeader.text = group
        binding.tvTitle.text = item.title
        binding.tvDetails.text = binding.root.context.getString(
            if (isBackgroundBlur(item)) R.string.recents_filter_background else R.string.recents_filter_faces
        )
        val context = binding.root.context
        val time = android.text.format.DateFormat.getTimeFormat(context).format(Date(item.timestamp))
        val size = if (item.fileSize > 0) " · " + android.text.format.Formatter.formatFileSize(context, item.fileSize) else ""
        binding.tvDate.text = "$group, $time$size"
        binding.rowContent.background = groupBackground(context.resources.displayMetrics.density, first, last)
        binding.rowDivider.visibility = if (last) View.INVISIBLE else View.VISIBLE

        holder.thumbnailJob?.cancel()
        holder.thumbnailJob = MediaThumbnailLoader.bind(binding.imgThumbnail, item)
        // A missing thumbnail stays neutral while the actual media is loaded.
        binding.imgThumbnail.setImageDrawable(null)
        binding.rowContent.setOnClickListener { onItemClick(item) }
        binding.btnOptions.setOnClickListener { onOptionsClick(item, it) }
    }

    override fun onViewRecycled(holder: ViewHolder) {
        holder.thumbnailJob?.cancel()
        holder.thumbnailJob = null
        holder.binding.imgThumbnail.setImageDrawable(null)
        super.onViewRecycled(holder)
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<RecentEditItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    private fun groupBackground(density: Float, first: Boolean, last: Boolean) = GradientDrawable().apply {
        val r = 14f * density
        val top = if (first) r else 0f
        val bottom = if (last) r else 0f
        setColor(Color.rgb(250, 250, 250))
        cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
    }

    companion object {
        fun isBackgroundBlur(item: RecentEditItem): Boolean =
            item.blurType.uppercase(Locale.ROOT) in setOf("BACKGROUND_BLUR", "BLUR_BACKGROUND", "BACKGROUND BLUR")

        fun dateGroup(timestamp: Long): String {
            val day = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
            val today = Calendar.getInstance()
            val value = day.format(Date(timestamp))
            if (value == day.format(today.time)) return "Today"
            today.add(Calendar.DAY_OF_YEAR, -1)
            if (value == day.format(today.time)) return "Yesterday"
            return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
        }
    }
}
