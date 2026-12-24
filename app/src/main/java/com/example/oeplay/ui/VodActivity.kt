package com.example.oeplay.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.example.R
import com.example.databinding.ActivityVodBinding
import com.example.oeplay.OEPlayApp
import com.example.oeplay.data.CatalogSnapshot
import com.example.oeplay.data.VodCategory
import com.example.oeplay.data.VodItem
import com.example.oeplay.data.VodType
import com.example.oeplay.ui.adapters.VodCategoryAdapter
import com.example.oeplay.ui.adapters.VodRow
import com.example.oeplay.ui.adapters.VodRowAdapter
import kotlinx.coroutines.launch

/**
 * VOD & Series Hub:
 * - Top navigation bar (Home, Search, Favorites, Refresh, Settings + Live TV switch)
 * - Right/End vertical category list (Foreign Movies, Arabic Movies, Series, etc.)
 * - Large glass Hero card (backdrop/poster, title, year, genre, rating, plot, Play Now, Details)
 * - Horizontal poster carousels with D-Pad focus rings that live-update the hero card
 */
class VodActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVodBinding
    private lateinit var app: OEPlayApp

    private lateinit var categoryAdapter: VodCategoryAdapter
    private lateinit var rowAdapter: VodRowAdapter

    private var catalog: CatalogSnapshot = CatalogSnapshot()
    private var selectedCategoryId: String = VodCategoryAdapter.ALL_ID
    private var activeTab: VodTab = VodTab.HOME
    private var searchQuery: String = ""
    private var heroItem: VodItem? = null

    private enum class VodTab { HOME, SEARCH, FAVORITES }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = OEPlayApp.from(this)
        binding = ActivityVodBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootVod) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        setupAdapters()
        setupTopBar()
        setupHeroActions()

        // Instant cached/demo load
        catalog = app.xtreamApiClient.loadCachedCatalog()
        renderCategories()
        renderContent()
    }

    private fun setupAdapters() {
        categoryAdapter = VodCategoryAdapter { cat ->
            selectedCategoryId = cat.categoryId
            categoryAdapter.selectedId = selectedCategoryId
            activeTab = VodTab.HOME
            updateTopTabSelection()
            binding.etVodSearch.visibility = View.GONE
            renderContent()
        }
        binding.rvVodCategories.layoutManager = LinearLayoutManager(this)
        binding.rvVodCategories.adapter = categoryAdapter

        rowAdapter = VodRowAdapter(
            onPosterFocus = { item -> updateHero(item) },
            onPosterClick = { item -> openDetails(item) }
        )
        binding.rvVodRows.layoutManager = LinearLayoutManager(this)
        binding.rvVodRows.adapter = rowAdapter
    }

    private fun setupTopBar() {
        listOf(
            binding.navHome, binding.navSearch, binding.navFavorites,
            binding.navRefresh, binding.navSettings, binding.btnBackToLive
        ).forEach { it.applyTvFocusScale(1.04f) }

        binding.navHome.setOnClickListener {
            activeTab = VodTab.HOME
            selectedCategoryId = VodCategoryAdapter.ALL_ID
            categoryAdapter.selectedId = selectedCategoryId
            binding.etVodSearch.visibility = View.GONE
            updateTopTabSelection()
            renderContent()
        }
        binding.navSearch.setOnClickListener {
            activeTab = VodTab.SEARCH
            binding.etVodSearch.visibility = View.VISIBLE
            binding.etVodSearch.requestFocus()
            updateTopTabSelection()
            renderContent()
        }
        binding.navFavorites.setOnClickListener {
            activeTab = VodTab.FAVORITES
            binding.etVodSearch.visibility = View.GONE
            updateTopTabSelection()
            renderContent()
        }
        binding.navRefresh.setOnClickListener {
            lifecycleScope.launch {
                Toast.makeText(this@VodActivity, R.string.live_syncing, Toast.LENGTH_SHORT).show()
                val res = app.xtreamApiClient.syncCatalog()
                res.onSuccess {
                    catalog = it
                    renderCategories()
                    renderContent()
                    Toast.makeText(this@VodActivity, R.string.live_synced, Toast.LENGTH_SHORT).show()
                }
            }
        }
        binding.navSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.btnBackToLive.setOnClickListener { finish() }

        binding.etVodSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString().orEmpty().trim()
                renderContent()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        updateTopTabSelection()
    }

    private fun updateTopTabSelection() {
        binding.navHome.isSelected = activeTab == VodTab.HOME
        binding.navSearch.isSelected = activeTab == VodTab.SEARCH
        binding.navFavorites.isSelected = activeTab == VodTab.FAVORITES
    }

    private fun setupHeroActions() {
        binding.btnHeroPlay.applyTvFocusScale(1.04f)
        binding.btnHeroDetails.applyTvFocusScale(1.04f)
        binding.btnHeroFavorite.applyTvFocusScale(1.06f)

        binding.btnHeroPlay.setOnClickListener {
            val item = heroItem ?: return@setOnClickListener
            if (item.type == VodType.SERIES) {
                openDetails(item)
            } else {
                PlayerActivity.launch(this, item.title, item.streamUrl)
            }
        }
        binding.btnHeroDetails.setOnClickListener {
            heroItem?.let { openDetails(it) }
        }
        binding.btnHeroFavorite.setOnClickListener {
            val item = heroItem ?: return@setOnClickListener
            val added = app.prefs.toggleFavoriteVod(item.id)
            binding.btnHeroFavorite.setImageResource(
                if (added) R.drawable.ic_star_filled else R.drawable.ic_star_outline
            )
            if (activeTab == VodTab.FAVORITES) renderContent()
        }
    }

    private fun renderCategories() {
        val all = listOf(VodCategory(VodCategoryAdapter.ALL_ID, getString(R.string.vod_cat_all)))
        categoryAdapter.submitList(all + catalog.vodCategories)
    }

    private fun renderContent() {
        val favIds = app.prefs.getFavoriteVodIds()
        val items = when (activeTab) {
            VodTab.FAVORITES -> catalog.vodItems.filter { favIds.contains(it.id) }
            VodTab.SEARCH -> {
                val q = searchQuery.lowercase()
                if (q.isEmpty()) catalog.vodItems
                else catalog.vodItems.filter {
                    it.title.lowercase().contains(q) || it.genre.lowercase().contains(q)
                }
            }
            VodTab.HOME -> {
                if (selectedCategoryId == VodCategoryAdapter.ALL_ID) catalog.vodItems
                else catalog.vodItems.filter { it.categoryId == selectedCategoryId }
            }
        }

        if (items.isEmpty()) {
            binding.cardHero.visibility = View.GONE
            binding.tvVodEmpty.visibility = View.VISIBLE
            rowAdapter.submitList(emptyList())
            return
        }

        binding.cardHero.visibility = View.VISIBLE
        binding.tvVodEmpty.visibility = View.GONE
        updateHero(items.first())

        val rows = mutableListOf<VodRow>()
        val featured = items.take(8)
        rows.add(VodRow("featured", getString(R.string.vod_row_featured), featured))

        val movies = items.filter { it.type == VodType.MOVIE }
        if (movies.isNotEmpty()) {
            rows.add(VodRow("movies", getString(R.string.vod_row_movies), movies))
        }
        val series = items.filter { it.type == VodType.SERIES }
        if (series.isNotEmpty()) {
            rows.add(VodRow("series", getString(R.string.vod_row_series), series))
        }
        rowAdapter.submitList(rows)
    }

    private fun updateHero(item: VodItem) {
        heroItem = item
        binding.tvHeroTitle.text = item.title
        binding.tvHeroYear.text = item.year
        binding.tvHeroRating.text = "★ ${item.rating}"
        binding.tvHeroGenre.text = item.genre
        binding.tvHeroPlot.text = item.plot.ifBlank { item.genre }

        val fav = app.prefs.getFavoriteVodIds().contains(item.id)
        binding.btnHeroFavorite.setImageResource(
            if (fav) R.drawable.ic_star_filled else R.drawable.ic_star_outline
        )

        when {
            item.localPosterRes != 0 -> binding.ivHeroPoster.load(item.localPosterRes) {
                size(232, 336)
            }
            !item.posterUrl.isNullOrBlank() -> binding.ivHeroPoster.load(item.posterUrl) {
                placeholder(R.drawable.img_poster_action)
                error(R.drawable.img_poster_action)
                size(232, 336)
            }
            else -> binding.ivHeroPoster.setImageResource(R.drawable.img_poster_action)
        }

        when {
            item.localBackdropRes != 0 -> binding.ivVodBackdrop.load(item.localBackdropRes)
            !item.backdropUrl.isNullOrBlank() -> binding.ivVodBackdrop.load(item.backdropUrl) {
                placeholder(R.drawable.img_vod_hero)
                error(R.drawable.img_vod_hero)
            }
            else -> binding.ivVodBackdrop.setImageResource(R.drawable.img_vod_hero)
        }
    }

    private fun openDetails(item: VodItem) {
        SeriesDetailActivity.launch(this, item)
    }

    override fun onResume() {
        super.onResume()
        heroItem?.let {
            val fav = app.prefs.getFavoriteVodIds().contains(it.id)
            binding.btnHeroFavorite.setImageResource(
                if (fav) R.drawable.ic_star_filled else R.drawable.ic_star_outline
            )
        }
    }
}
