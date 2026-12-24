package com.example.oeplay.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.R
import com.example.databinding.ItemEpisodeBinding
import com.example.databinding.ItemSeasonChipBinding
import com.example.databinding.ItemVodCategoryBinding
import com.example.databinding.ItemVodPosterBinding
import com.example.databinding.ItemVodRowBinding
import com.example.oeplay.data.Episode
import com.example.oeplay.data.Season
import com.example.oeplay.data.VodCategory
import com.example.oeplay.data.VodItem
import com.example.oeplay.ui.applyTvFocusScale

data class VodRow(
    val id: String,
    val title: String,
    val items: List<VodItem>
)

class VodCategoryAdapter(
    private val onSelect: (VodCategory) -> Unit
) : ListAdapter<VodCategory, VodCategoryAdapter.CatVH>(Diff) {

    var selectedId: String = ALL_ID
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    inner class CatVH(private val b: ItemVodCategoryBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: VodCategory) {
            b.tvVodCategoryName.text = item.categoryName
            b.tvVodCategoryName.isSelected = item.categoryId == selectedId
            b.tvVodCategoryName.applyTvFocusScale(1.03f)
            b.tvVodCategoryName.setOnClickListener { onSelect(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = CatVH(
        ItemVodCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: CatVH, position: Int) = holder.bind(getItem(position))

    companion object {
        const val ALL_ID = "__vod_all__"
        private val Diff = object : DiffUtil.ItemCallback<VodCategory>() {
            override fun areItemsTheSame(a: VodCategory, b: VodCategory) = a.categoryId == b.categoryId
            override fun areContentsTheSame(a: VodCategory, b: VodCategory) = a == b
        }
    }
}

class VodPosterAdapter(
    private val onPosterFocus: (VodItem) -> Unit,
    private val onPosterClick: (VodItem) -> Unit
) : ListAdapter<VodItem, VodPosterAdapter.PosterVH>(Diff) {

    inner class PosterVH(private val b: ItemVodPosterBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: VodItem) {
            b.tvPosterTitle.text = item.title
            b.tvPosterRating.text = "★ ${item.rating}"

            when {
                item.localPosterRes != 0 -> b.ivPoster.load(item.localPosterRes) {
                    size(272, 364)
                }
                !item.posterUrl.isNullOrBlank() -> b.ivPoster.load(item.posterUrl) {
                    placeholder(R.drawable.img_poster_action)
                    error(R.drawable.img_poster_action)
                    size(272, 364)
                }
                else -> b.ivPoster.setImageResource(R.drawable.img_poster_action)
            }

            b.root.applyTvFocusScale(1.06f) { focused ->
                if (focused) onPosterFocus(item)
            }
            b.root.setOnClickListener { onPosterClick(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = PosterVH(
        ItemVodPosterBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: PosterVH, position: Int) = holder.bind(getItem(position))

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<VodItem>() {
            override fun areItemsTheSame(a: VodItem, b: VodItem) = a.id == b.id && a.type == b.type
            override fun areContentsTheSame(a: VodItem, b: VodItem) = a == b
        }
    }
}

class VodRowAdapter(
    private val onPosterFocus: (VodItem) -> Unit,
    private val onPosterClick: (VodItem) -> Unit
) : ListAdapter<VodRow, VodRowAdapter.RowVH>(Diff) {

    private val sharedPool = RecyclerView.RecycledViewPool()

    inner class RowVH(private val b: ItemVodRowBinding) : RecyclerView.ViewHolder(b.root) {
        private val posterAdapter = VodPosterAdapter(onPosterFocus, onPosterClick)

        init {
            b.rvRowPosters.layoutManager =
                LinearLayoutManager(b.root.context, RecyclerView.HORIZONTAL, false)
            b.rvRowPosters.setRecycledViewPool(sharedPool)
            b.rvRowPosters.adapter = posterAdapter
        }

        fun bind(row: VodRow) {
            b.tvRowTitle.text = row.title
            posterAdapter.submitList(row.items)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = RowVH(
        ItemVodRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: RowVH, position: Int) = holder.bind(getItem(position))

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<VodRow>() {
            override fun areItemsTheSame(a: VodRow, b: VodRow) = a.id == b.id
            override fun areContentsTheSame(a: VodRow, b: VodRow) = a == b
        }
    }
}

class SeasonAdapter(
    private val onSelect: (Season) -> Unit
) : ListAdapter<Season, SeasonAdapter.SeasonVH>(Diff) {

    var selectedSeasonNumber: Int = 1
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    inner class SeasonVH(private val b: ItemSeasonChipBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: Season) {
            b.tvSeasonChip.text = b.root.context.getString(R.string.series_season_label, item.seasonNumber)
            b.tvSeasonChip.isSelected = item.seasonNumber == selectedSeasonNumber
            b.tvSeasonChip.applyTvFocusScale(1.05f)
            b.tvSeasonChip.setOnClickListener { onSelect(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = SeasonVH(
        ItemSeasonChipBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: SeasonVH, position: Int) = holder.bind(getItem(position))

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<Season>() {
            override fun areItemsTheSame(a: Season, b: Season) = a.seasonNumber == b.seasonNumber
            override fun areContentsTheSame(a: Season, b: Season) = a == b
        }
    }
}

class EpisodeAdapter(
    private val onEpisodeClick: (Episode) -> Unit
) : ListAdapter<Episode, EpisodeAdapter.EpVH>(Diff) {

    inner class EpVH(private val b: ItemEpisodeBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: Episode) {
            b.tvEpisodeNum.text = b.root.context.getString(R.string.series_episode_prefix, item.episodeNum)
            b.tvEpisodeTitle.text = item.title
            b.tvEpisodePlot.text = item.plot
            b.tvEpisodeDuration.text = item.duration
            b.root.applyTvFocusScale(1.02f)
            b.root.setOnClickListener { onEpisodeClick(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = EpVH(
        ItemEpisodeBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: EpVH, position: Int) = holder.bind(getItem(position))

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<Episode>() {
            override fun areItemsTheSame(a: Episode, b: Episode) = a.id == b.id
            override fun areContentsTheSame(a: Episode, b: Episode) = a == b
        }
    }
}
