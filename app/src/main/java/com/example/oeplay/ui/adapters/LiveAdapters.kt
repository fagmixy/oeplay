package com.example.oeplay.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.R
import com.example.databinding.ItemLiveChannelBinding
import com.example.databinding.ItemLiveGroupBinding
import com.example.oeplay.data.LiveCategory
import com.example.oeplay.data.LiveChannel
import com.example.oeplay.ui.applyTvFocusScale

class LiveGroupAdapter(
    private val onSelect: (LiveCategory) -> Unit
) : ListAdapter<LiveCategory, LiveGroupAdapter.GroupVH>(DiffCallback) {

    var selectedCategoryId: String = SPECIAL_ALL
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    inner class GroupVH(private val b: ItemLiveGroupBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: LiveCategory) {
            b.tvGroupName.text = item.categoryName
            b.tvGroupCount.text = item.channelCount.toString()
            b.ivGroupIcon.setImageResource(
                if (item.categoryId == SPECIAL_FAV) R.drawable.ic_star_filled else R.drawable.ic_tv
            )
            b.root.isSelected = item.categoryId == selectedCategoryId
            b.root.applyTvFocusScale(1.03f)
            b.root.setOnClickListener { onSelect(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GroupVH {
        val binding = ItemLiveGroupBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return GroupVH(binding)
    }

    override fun onBindViewHolder(holder: GroupVH, position: Int) {
        holder.bind(getItem(position))
    }

    companion object {
        const val SPECIAL_FAV = "__favorites__"
        const val SPECIAL_ALL = "__all__"

        private val DiffCallback = object : DiffUtil.ItemCallback<LiveCategory>() {
            override fun areItemsTheSame(oldItem: LiveCategory, newItem: LiveCategory) =
                oldItem.categoryId == newItem.categoryId

            override fun areContentsTheSame(oldItem: LiveCategory, newItem: LiveCategory) =
                oldItem == newItem
        }
    }
}

class LiveChannelAdapter(
    private val isFavorite: (String) -> Boolean,
    private val onChannelClick: (LiveChannel, Int) -> Unit,
    private val onFavoriteToggle: (LiveChannel) -> Unit
) : ListAdapter<LiveChannel, LiveChannelAdapter.ChannelVH>(DiffCallback) {

    var playingChannelId: String? = null
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    inner class ChannelVH(private val b: ItemLiveChannelBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: LiveChannel, position: Int) {
            val num = if (item.number > 0) item.number else position + 1
            b.tvChannelNumber.text = "%02d".format(num)
            b.tvChannelName.text = item.name
            b.tvChannelQuality.text = item.qualityTag
            b.root.isSelected = item.streamId == playingChannelId

            val fav = isFavorite(item.streamId)
            b.btnChannelFavorite.setImageResource(
                if (fav) R.drawable.ic_star_filled else R.drawable.ic_star_outline
            )
            b.btnChannelFavorite.setOnClickListener {
                onFavoriteToggle(item)
                val nowFav = isFavorite(item.streamId)
                b.btnChannelFavorite.setImageResource(
                    if (nowFav) R.drawable.ic_star_filled else R.drawable.ic_star_outline
                )
            }

            if (!item.iconUrl.isNullOrBlank()) {
                b.ivChannelLogo.load(item.iconUrl) {
                    placeholder(R.drawable.img_oeplay_icon)
                    error(R.drawable.img_oeplay_icon)
                    size(76, 76)
                }
            } else {
                b.ivChannelLogo.setImageResource(R.drawable.img_oeplay_icon)
            }

            b.root.applyTvFocusScale(1.03f)
            b.root.setOnClickListener { onChannelClick(item, position) }
            b.root.setOnLongClickListener {
                onFavoriteToggle(item)
                val nowFav = isFavorite(item.streamId)
                b.btnChannelFavorite.setImageResource(
                    if (nowFav) R.drawable.ic_star_filled else R.drawable.ic_star_outline
                )
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelVH {
        val binding = ItemLiveChannelBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ChannelVH(binding)
    }

    override fun onBindViewHolder(holder: ChannelVH, position: Int) {
        holder.bind(getItem(position), position)
    }

    companion object {
        private val DiffCallback = object : DiffUtil.ItemCallback<LiveChannel>() {
            override fun areItemsTheSame(oldItem: LiveChannel, newItem: LiveChannel) =
                oldItem.streamId == newItem.streamId

            override fun areContentsTheSame(oldItem: LiveChannel, newItem: LiveChannel) =
                oldItem == newItem
        }
    }
}
