package com.example.oeplay.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.example.R
import com.example.databinding.ActivityLiveTvBinding
import com.example.oeplay.OEPlayApp
import com.example.oeplay.data.CatalogSnapshot
import com.example.oeplay.data.LiveCategory
import com.example.oeplay.data.LiveChannel
import com.example.oeplay.ui.adapters.LiveChannelAdapter
import com.example.oeplay.ui.adapters.LiveGroupAdapter
import kotlinx.coroutines.launch

/**
 * Fullscreen Live TV experience:
 * - Translucent dark-glass Groups panel (Favoris, Toutes les chaînes, Bouquets + instant search)
 * - Translucent numbered Channels panel with favorite star toggle + right-aligned logo
 * - Media3 ExoPlayer with OkHttp DataSource supporting HLS & MPEG-TS auto-fallback
 * - Fast D-Pad Up/Down channel zapping when overlay browser is dismissed
 * - Auto-hiding bottom glass OSD bar
 */
@OptIn(UnstableApi::class)
class LiveTvActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLiveTvBinding
    private lateinit var app: OEPlayApp
    private var player: ExoPlayer? = null

    private lateinit var groupAdapter: LiveGroupAdapter
    private lateinit var channelAdapter: LiveChannelAdapter

    private var catalog: CatalogSnapshot = CatalogSnapshot()
    private var filteredChannels: List<LiveChannel> = emptyList()
    private var activeGroupId: String = LiveGroupAdapter.SPECIAL_ALL
    private var currentSearch: String = ""
    private var currentChannelIndex: Int = 0
    private var triedFallbackFormat: Boolean = false

    private val uiHandler = Handler(Looper.getMainLooper())
    private val hideOsdRunnable = Runnable {
        binding.osdContainer.animate().alpha(0f).setDuration(220L).withEndAction {
            binding.osdContainer.visibility = View.GONE
            binding.osdContainer.alpha = 1f
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = OEPlayApp.from(this)
        binding = ActivityLiveTvBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLiveTv) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        setupAdapters()
        setupControls()
        setupBackNavigation()

        // 1. Instant local cache display so UI never freezes
        catalog = app.xtreamApiClient.loadCachedCatalog()
        renderLists()

        // Start playing last channel (or first available) immediately
        if (filteredChannels.isNotEmpty()) {
            val savedId = app.prefs.lastChannelId
            val startIdx = filteredChannels.indexOfFirst { it.streamId == savedId }.coerceAtLeast(0)
            initPlayerAndPlay(startIdx)
        }

        // 2. Non-blocking background sync of Xtream bouquets & channels
        refreshCatalogInBackground(showToast = false)

        // 3. Check GitHub Releases (fagmixy/oeplay) for newer signed APK version
        lifecycleScope.launch {
            val release = app.updateChecker.checkLatestRelease(force = false)
            if (release != null) {
                UpdateDialogHelper.show(this@LiveTvActivity, release)
            }
        }
    }

    private fun setupAdapters() {
        groupAdapter = LiveGroupAdapter { category ->
            activeGroupId = category.categoryId
            groupAdapter.selectedCategoryId = activeGroupId
            binding.tvActiveGroupTitle.text = category.categoryName
            filterChannels()
        }
        binding.rvGroups.layoutManager = LinearLayoutManager(this)
        binding.rvGroups.adapter = groupAdapter

        channelAdapter = LiveChannelAdapter(
            isFavorite = { id -> app.prefs.getFavoriteLiveIds().contains(id) },
            onChannelClick = { channel, index ->
                currentChannelIndex = index
                playChannel(channel)
                hideOverlayBrowser()
            },
            onFavoriteToggle = { channel ->
                app.prefs.toggleFavoriteLive(channel.streamId)
                renderGroupsOnly()
                if (activeGroupId == LiveGroupAdapter.SPECIAL_FAV) {
                    filterChannels()
                }
            }
        )
        binding.rvChannels.layoutManager = LinearLayoutManager(this)
        binding.rvChannels.adapter = channelAdapter
    }

    private fun setupControls() {
        binding.btnLiveRefresh.applyTvFocusScale(1.06f)
        binding.btnGoVod.applyTvFocusScale(1.04f)
        binding.btnLiveSettings.applyTvFocusScale(1.06f)
        binding.btnOsdPlayPause.applyTvFocusScale(1.06f)
        binding.btnOsdShowGroups.applyTvFocusScale(1.04f)

        binding.btnLiveRefresh.setOnClickListener {
            refreshCatalogInBackground(showToast = true)
        }
        binding.btnGoVod.setOnClickListener {
            startActivity(Intent(this, VodActivity::class.java))
        }
        binding.btnLiveSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.touchDismissOverlay.setOnClickListener {
            hideOverlayBrowser()
        }
        binding.btnOsdShowGroups.setOnClickListener {
            showOverlayBrowser()
        }
        binding.btnOsdPlayPause.setOnClickListener {
            val p = player ?: return@setOnClickListener
            if (p.isPlaying) {
                p.pause()
                binding.btnOsdPlayPause.setImageResource(R.drawable.ic_play)
            } else {
                p.play()
                binding.btnOsdPlayPause.setImageResource(R.drawable.ic_pause)
            }
            scheduleOsdHide()
        }

        binding.etLiveSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentSearch = s?.toString().orEmpty().trim()
                renderGroupsOnly()
                filterChannels()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.overlayBrowser.visibility != View.VISIBLE) {
                    showOverlayBrowser()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun refreshCatalogInBackground(showToast: Boolean) {
        binding.tvSyncBadge.visibility = View.VISIBLE
        binding.tvSyncBadge.text = getString(R.string.live_syncing)

        lifecycleScope.launch {
            app.configRepository.refreshServers()
            val result = app.xtreamApiClient.syncCatalog()
            binding.tvSyncBadge.visibility = View.GONE
            result.onSuccess { fresh ->
                catalog = fresh
                renderLists()
                if (showToast) {
                    Toast.makeText(this@LiveTvActivity, R.string.live_synced, Toast.LENGTH_SHORT).show()
                }
                if (player == null && filteredChannels.isNotEmpty()) {
                    initPlayerAndPlay(0)
                }
            }.onFailure {
                if (showToast) {
                    Toast.makeText(
                        this@LiveTvActivity,
                        R.string.error_login_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun renderLists() {
        renderGroupsOnly()
        filterChannels()
    }

    private fun renderGroupsOnly() {
        val favCount = app.prefs.getFavoriteLiveIds().size
        val query = currentSearch.lowercase()

        val special = listOf(
            LiveCategory(
                LiveGroupAdapter.SPECIAL_FAV,
                getString(R.string.live_favorites),
                favCount,
                isSpecial = true
            ),
            LiveCategory(
                LiveGroupAdapter.SPECIAL_ALL,
                getString(R.string.live_all_channels),
                catalog.liveChannels.size,
                isSpecial = true
            )
        )
        val regular = if (query.isEmpty()) {
            catalog.liveCategories
        } else {
            catalog.liveCategories.filter { it.categoryName.lowercase().contains(query) }
        }
        groupAdapter.submitList(special + regular)
    }

    private fun filterChannels() {
        val favIds = app.prefs.getFavoriteLiveIds()
        val byGroup = when (activeGroupId) {
            LiveGroupAdapter.SPECIAL_FAV -> catalog.liveChannels.filter { favIds.contains(it.streamId) }
            LiveGroupAdapter.SPECIAL_ALL -> catalog.liveChannels
            else -> catalog.liveChannels.filter { it.categoryId == activeGroupId }
        }
        val query = currentSearch.lowercase()
        filteredChannels = if (query.isEmpty()) {
            byGroup
        } else {
            byGroup.filter { it.name.lowercase().contains(query) }
        }

        channelAdapter.submitList(filteredChannels)
        binding.tvChannelCountBadge.text = filteredChannels.size.toString()
        binding.tvEmptyChannels.visibility = if (filteredChannels.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun initPlayerAndPlay(index: Int) {
        if (player == null) {
            val dataSourceFactory = OkHttpDataSource.Factory(app.okHttpClient)
                .setUserAgent("OEPlay/1.0 ExoPlayer")
            player = ExoPlayer.Builder(this)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .also { exo ->
                    binding.livePlayerView.player = exo
                    exo.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) {
                            binding.progressLiveStream.visibility =
                                if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                            if (state == Player.STATE_READY) {
                                binding.tvLiveStreamError.visibility = View.GONE
                                binding.btnOsdPlayPause.setImageResource(
                                    if (exo.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                                )
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            handleStreamError()
                        }
                    })
                }
        }
        filteredChannels.getOrNull(index)?.let {
            currentChannelIndex = index
            playChannel(it)
        }
    }

    private fun playChannel(channel: LiveChannel) {
        triedFallbackFormat = false
        app.prefs.lastChannelId = channel.streamId
        channelAdapter.playingChannelId = channel.streamId
        binding.tvLiveStreamError.visibility = View.GONE

        player?.apply {
            setMediaItem(MediaItem.fromUri(channel.streamUrl))
            prepare()
            playWhenReady = true
        }
        updateOsd(channel)
    }

    private fun handleStreamError() {
        val channel = filteredChannels.getOrNull(currentChannelIndex) ?: return
        if (!triedFallbackFormat && channel.fallbackTsUrl.isNotBlank() &&
            channel.fallbackTsUrl != channel.streamUrl
        ) {
            triedFallbackFormat = true
            binding.tvLiveStreamError.visibility = View.VISIBLE
            player?.apply {
                setMediaItem(MediaItem.fromUri(channel.fallbackTsUrl))
                prepare()
                playWhenReady = true
            }
        } else {
            binding.tvLiveStreamError.visibility = View.VISIBLE
        }
    }

    private fun updateOsd(channel: LiveChannel) {
        val num = if (channel.number > 0) channel.number else currentChannelIndex + 1
        binding.tvOsdNumber.text = "#%03d".format(num)
        binding.tvOsdChannelName.text = channel.name
        binding.tvOsdQuality.text = channel.qualityTag
        if (!channel.iconUrl.isNullOrBlank()) {
            binding.ivOsdLogo.load(channel.iconUrl) {
                placeholder(R.drawable.img_oeplay_icon)
                error(R.drawable.img_oeplay_icon)
                size(104, 104)
            }
        } else {
            binding.ivOsdLogo.setImageResource(R.drawable.img_oeplay_icon)
        }
        showOsd()
    }

    private fun showOverlayBrowser() {
        binding.overlayBrowser.visibility = View.VISIBLE
        binding.rvChannels.requestFocus()
        uiHandler.removeCallbacks(hideOsdRunnable)
        binding.osdContainer.visibility = View.GONE
    }

    private fun hideOverlayBrowser() {
        binding.overlayBrowser.visibility = View.GONE
        showOsd()
    }

    private fun showOsd() {
        binding.osdContainer.visibility = View.VISIBLE
        binding.osdContainer.alpha = 1f
        scheduleOsdHide()
    }

    private fun scheduleOsdHide() {
        uiHandler.removeCallbacks(hideOsdRunnable)
        uiHandler.postDelayed(hideOsdRunnable, OSD_AUTO_HIDE_MS)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val overlayHidden = binding.overlayBrowser.visibility != View.VISIBLE
        if (overlayHidden && filteredChannels.isNotEmpty()) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                    currentChannelIndex = (currentChannelIndex - 1 + filteredChannels.size) % filteredChannels.size
                    playChannel(filteredChannels[currentChannelIndex])
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    currentChannelIndex = (currentChannelIndex + 1) % filteredChannels.size
                    playChannel(filteredChannels[currentChannelIndex])
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    if (binding.osdContainer.visibility == View.VISIBLE) {
                        showOverlayBrowser()
                    } else {
                        showOsd()
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    showOverlayBrowser()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStart() {
        super.onStart()
        player?.playWhenReady = true
    }

    override fun onStop() {
        super.onStop()
        player?.playWhenReady = false
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        private const val OSD_AUTO_HIDE_MS = 4000L
    }
}
