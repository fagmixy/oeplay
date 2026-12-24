package com.example.oeplay.data

import android.content.Context
import android.content.SharedPreferences
import java.io.File

class AppPreferences(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val cacheDir: File
        get() = File(context.filesDir, "oeplay_cache").apply { mkdirs() }

    var languageCode: String
        get() = prefs.getString(KEY_LANGUAGE, "ar") ?: "ar"
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    var lastWorkingServerKey: String?
        get() = prefs.getString(KEY_LAST_SERVER, null)
        set(value) = prefs.edit().putString(KEY_LAST_SERVER, value).apply()

    var username: String
        get() = prefs.getString(KEY_USERNAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USERNAME, value).apply()

    var password: String
        get() = prefs.getString(KEY_PASSWORD, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PASSWORD, value).apply()

    var isDemoMode: Boolean
        get() = prefs.getBoolean(KEY_DEMO_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_DEMO_MODE, value).apply()

    var accountExpiry: String
        get() = prefs.getString(KEY_ACCOUNT_EXPIRY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ACCOUNT_EXPIRY, value).apply()

    var lastSyncMillis: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC, value).apply()

    var lastChannelId: String?
        get() = prefs.getString(KEY_LAST_CHANNEL, null)
        set(value) = prefs.edit().putString(KEY_LAST_CHANNEL, value).apply()

    /**
     * Editable placeholder GitHub Raw config URL. Users can override this in Settings.
     */
    var remoteConfigUrl: String
        get() = prefs.getString(KEY_CONFIG_URL, DEFAULT_REMOTE_CONFIG_URL)
            ?.takeIf { it.isNotBlank() } ?: DEFAULT_REMOTE_CONFIG_URL
        set(value) = prefs.edit().putString(KEY_CONFIG_URL, value.trim()).apply()

    /**
     * Editable placeholder GitHub Releases repo ("owner/repo").
     */
    var githubReleasesRepo: String
        get() = prefs.getString(KEY_RELEASES_REPO, DEFAULT_GITHUB_REPO)
            ?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_REPO
        set(value) = prefs.edit().putString(KEY_RELEASES_REPO, value.trim()).apply()

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_UPDATE, value).apply()

    var preferMpegTs: Boolean
        get() = prefs.getBoolean(KEY_PREFER_TS, false)
        set(value) = prefs.edit().putBoolean(KEY_PREFER_TS, value).apply()

    fun getFavoriteLiveIds(): Set<String> =
        prefs.getStringSet(KEY_FAV_LIVE, emptySet())?.toSet() ?: emptySet()

    fun toggleFavoriteLive(streamId: String): Boolean {
        val set = getFavoriteLiveIds().toMutableSet()
        val added = if (set.contains(streamId)) {
            set.remove(streamId)
            false
        } else {
            set.add(streamId)
            true
        }
        prefs.edit().putStringSet(KEY_FAV_LIVE, set).apply()
        return added
    }

    fun getFavoriteVodIds(): Set<String> =
        prefs.getStringSet(KEY_FAV_VOD, emptySet())?.toSet() ?: emptySet()

    fun toggleFavoriteVod(vodId: String): Boolean {
        val set = getFavoriteVodIds().toMutableSet()
        val added = if (set.contains(vodId)) {
            set.remove(vodId)
            false
        } else {
            set.add(vodId)
            true
        }
        prefs.edit().putStringSet(KEY_FAV_VOD, set).apply()
        return added
    }

    fun hasSavedCredentials(): Boolean =
        isDemoMode || (username.isNotBlank() && password.isNotBlank())

    fun clearSession() {
        prefs.edit()
            .remove(KEY_USERNAME)
            .remove(KEY_PASSWORD)
            .putBoolean(KEY_DEMO_MODE, false)
            .remove(KEY_ACCOUNT_EXPIRY)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "oeplay_prefs"
        private const val KEY_LANGUAGE = "language_code"
        private const val KEY_LAST_SERVER = "last_working_server"
        private const val KEY_USERNAME = "xtream_username"
        private const val KEY_PASSWORD = "xtream_password"
        private const val KEY_DEMO_MODE = "demo_mode"
        private const val KEY_ACCOUNT_EXPIRY = "account_expiry"
        private const val KEY_LAST_SYNC = "last_sync_ms"
        private const val KEY_LAST_CHANNEL = "last_channel_id"
        private const val KEY_CONFIG_URL = "remote_config_url"
        private const val KEY_RELEASES_REPO = "github_releases_repo"
        private const val KEY_AUTO_UPDATE = "auto_check_updates"
        private const val KEY_PREFER_TS = "prefer_mpeg_ts"
        private const val KEY_FAV_LIVE = "fav_live_ids"
        private const val KEY_FAV_VOD = "fav_vod_ids"

        // Replace with your real GitHub Raw JSON URL and GitHub repository slug:
        const val DEFAULT_REMOTE_CONFIG_URL =
            "https://raw.githubusercontent.com/YOUR_USERNAME/oeplay-config/main/servers.json"
        const val DEFAULT_GITHUB_REPO = "YOUR_USERNAME/oeplay-releases"
    }
}
