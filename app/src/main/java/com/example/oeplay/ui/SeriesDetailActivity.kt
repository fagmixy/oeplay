package com.example.oeplay.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.example.R
import com.example.databinding.ActivitySeriesDetailBinding
import com.example.oeplay.OEPlayApp
import com.example.oeplay.data.Season
import com.example.oeplay.data.VodItem
import com.example.oeplay.data.VodType
import com.example.oeplay.ui.adapters.EpisodeAdapter
import com.example.oeplay.ui.adapters.SeasonAdapter
import kotlinx.coroutines.launch

/**
 * Displays rich Movie or Series details including backdrop, synopsis, cast,
 * season selector tabs, and clickable episode list with plot previews.
 */
class SeriesDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySeriesDetailBinding
    private lateinit var app: OEPlayApp
    private lateinit var item: VodItem

    private lateinit var seasonAdapter: SeasonAdapter
    private lateinit var episodeAdapter: EpisodeAdapter
    private var allSeasons: List<Season> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = OEPlayApp.from(this)
        binding = ActivitySeriesDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        item = extractItemFromIntent()
        bindHeader()
        setupLists()

        if (item.type == VodType.SERIES) {
            loadSeriesEpisodes()
        } else {
            binding.sectionSeasons.visibility = View.GONE
        }
    }

    private fun extractItemFromIntent(): VodItem {
        val typeName = intent.getStringExtra(EXTRA_TYPE) ?: VodType.MOVIE.name
        return VodItem(
            id = intent.getStringExtra(EXTRA_ID).orEmpty(),
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            categoryId = intent.getStringExtra(EXTRA_CAT).orEmpty(),
            type = if (typeName == VodType.SERIES.name) VodType.SERIES else VodType.MOVIE,
            year = intent.getStringExtra(EXTRA_YEAR).orEmpty(),
            genre = intent.getStringExtra(EXTRA_GENRE).orEmpty(),
            rating = intent.getStringExtra(EXTRA_RATING).orEmpty(),
            plot = intent.getStringExtra(EXTRA_PLOT).orEmpty(),
            posterUrl = intent.getStringExtra(EXTRA_POSTER_URL),
            backdropUrl = intent.getStringExtra(EXTRA_BACKDROP_URL),
            streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty(),
            localPosterRes = intent.getIntExtra(EXTRA_LOCAL_POSTER, 0),
            localBackdropRes = intent.getIntExtra(EXTRA_LOCAL_BACKDROP, 0)
        )
    }

    private fun bindHeader() {
        binding.tvDetailHeader.text = item.title
        binding.tvDetailTitle.text = item.title
        binding.tvDetailYear.text = item.year
        binding.tvDetailRating.text = "★ ${item.rating}"
        binding.tvDetailGenre.text = item.genre
        binding.tvDetailPlot.text = item.plot.ifBlank { item.genre }

        when {
            item.localPosterRes != 0 -> binding.ivDetailPoster.load(item.localPosterRes)
            !item.posterUrl.isNullOrBlank() -> binding.ivDetailPoster.load(item.posterUrl) {
                placeholder(R.drawable.img_poster_scifi)
                error(R.drawable.img_poster_scifi)
            }
        }
        when {
            item.localBackdropRes != 0 -> binding.ivDetailBackdrop.load(item.localBackdropRes)
            !item.backdropUrl.isNullOrBlank() -> binding.ivDetailBackdrop.load(item.backdropUrl) {
                placeholder(R.drawable.img_vod_hero)
                error(R.drawable.img_vod_hero)
            }
        }

        val updateFavIcon = {
            val isFav = app.prefs.getFavoriteVodIds().contains(item.id)
            binding.btnDetailFavorite.setImageResource(
                if (isFav) R.drawable.ic_star_filled else R.drawable.ic_star_outline
            )
        }
        updateFavIcon()

        binding.btnDetailBack.applyTvFocusScale(1.06f)
        binding.btnDetailFavorite.applyTvFocusScale(1.06f)
        binding.btnDetailPlay.applyTvFocusScale(1.04f)

        binding.btnDetailBack.setOnClickListener { finish() }
        binding.btnDetailFavorite.setOnClickListener {
            app.prefs.toggleFavoriteVod(item.id)
            updateFavIcon()
        }
        binding.btnDetailPlay.setOnClickListener {
            if (item.type == VodType.SERIES && allSeasons.isNotEmpty()) {
                val firstEp = allSeasons.firstOrNull()?.episodes?.firstOrNull()
                if (firstEp != null) {
                    PlayerActivity.launch(this, "${item.title} - ${firstEp.title}", firstEp.streamUrl)
                }
            } else {
                PlayerActivity.launch(this, item.title, item.streamUrl)
            }
        }
    }

    private fun setupLists() {
        seasonAdapter = SeasonAdapter { season ->
            seasonAdapter.selectedSeasonNumber = season.seasonNumber
            episodeAdapter.submitList(season.episodes)
        }
        binding.rvSeasons.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.rvSeasons.adapter = seasonAdapter

        episodeAdapter = EpisodeAdapter { ep ->
            PlayerActivity.launch(
                this,
                "${item.title} • S${ep.seasonNum}E${ep.episodeNum} - ${ep.title}",
                ep.streamUrl
            )
        }
        binding.rvEpisodes.layoutManager = LinearLayoutManager(this)
        binding.rvEpisodes.adapter = episodeAdapter
    }

    private fun loadSeriesEpisodes() {
        binding.progressEpisodes.visibility = View.VISIBLE
        lifecycleScope.launch {
            val detail = app.xtreamApiClient.fetchSeriesDetail(item)
            binding.progressEpisodes.visibility = View.GONE
            binding.tvDetailPlot.text = detail.item.plot.ifBlank { item.plot }
            if (detail.cast.isNotBlank()) {
                binding.tvDetailCast.text = getString(R.string.series_cast, detail.cast)
                binding.tvDetailCast.visibility = View.VISIBLE
            } else {
                binding.tvDetailCast.visibility = View.GONE
            }

            allSeasons = detail.seasons
            seasonAdapter.submitList(allSeasons)
            allSeasons.firstOrNull()?.let { first ->
                seasonAdapter.selectedSeasonNumber = first.seasonNumber
                episodeAdapter.submitList(first.episodes)
            }
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_CAT = "cat"
        private const val EXTRA_TYPE = "type"
        private const val EXTRA_YEAR = "year"
        private const val EXTRA_GENRE = "genre"
        private const val EXTRA_RATING = "rating"
        private const val EXTRA_PLOT = "plot"
        private const val EXTRA_POSTER_URL = "poster_url"
        private const val EXTRA_BACKDROP_URL = "backdrop_url"
        private const val EXTRA_STREAM_URL = "stream_url"
        private const val EXTRA_LOCAL_POSTER = "local_poster"
        private const val EXTRA_LOCAL_BACKDROP = "local_backdrop"

        fun launch(context: Context, item: VodItem) {
            val intent = Intent(context, SeriesDetailActivity::class.java).apply {
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_TITLE, item.title)
                putExtra(EXTRA_CAT, item.categoryId)
                putExtra(EXTRA_TYPE, item.type.name)
                putExtra(EXTRA_YEAR, item.year)
                putExtra(EXTRA_GENRE, item.genre)
                putExtra(EXTRA_RATING, item.rating)
                putExtra(EXTRA_PLOT, item.plot)
                putExtra(EXTRA_POSTER_URL, item.posterUrl)
                putExtra(EXTRA_BACKDROP_URL, item.backdropUrl)
                putExtra(EXTRA_STREAM_URL, item.streamUrl)
                putExtra(EXTRA_LOCAL_POSTER, item.localPosterRes)
                putExtra(EXTRA_LOCAL_BACKDROP, item.localBackdropRes)
            }
            context.startActivity(intent)
        }
    }
}
