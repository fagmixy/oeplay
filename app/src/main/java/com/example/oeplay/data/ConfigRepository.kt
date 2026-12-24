package com.example.oeplay.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Manages the hidden Xtream server pool:
 * 1. Embeds 5 built-in static fallback servers (scheme, host, port).
 * 2. On every launch / refresh, fetches remote servers JSON from GitHub Raw with
 *    strict no-cache headers and a short ~2500ms timeout.
 * 3. Merges or replaces the active in-memory pool depending on JSON "mode".
 * 4. Prioritizes the last working server first to speed up subsequent logins.
 */
class ConfigRepository(
    baseClient: OkHttpClient,
    private val prefs: AppPreferences
) {
    private val configClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(REMOTE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(REMOTE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(REMOTE_TIMEOUT_MS + 400L, TimeUnit.MILLISECONDS)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val payloadAdapter = moshi.adapter(RemoteConfigPayload::class.java)

    @Volatile
    private var inMemoryServers: List<ServerConfig> = DEFAULT_FALLBACK_SERVERS

    /**
     * Fetches the remote GitHub Raw JSON server list. Silently retains the 5 static
     * fallback servers if offline, timed out, or malformed.
     */
    suspend fun refreshServers(): List<ServerConfig> = withContext(Dispatchers.IO) {
        val url = prefs.remoteConfigUrl
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext prioritizedServers()
        }
        if (url.contains("YOUR_USERNAME")) {
            // Skip network wait on unconfigured placeholder URL
            return@withContext prioritizedServers()
        }

        val cacheBusterUrl = if (url.contains("?")) {
            "$url&t=${System.currentTimeMillis()}"
        } else {
            "$url?t=${System.currentTimeMillis()}"
        }

        try {
            val request = Request.Builder()
                .url(cacheBusterUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .header("Expires", "0")
                .header("User-Agent", "OEPlay-AndroidTV")
                .build()

            configClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext prioritizedServers()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext prioritizedServers()

                val parsed = payloadAdapter.fromJson(body) ?: return@withContext prioritizedServers()
                val validRemote = parsed.servers
                    .filter { it.host.isNotBlank() && it.port in 1..65535 }
                    .distinctBy { it.key }

                if (validRemote.isNotEmpty()) {
                    inMemoryServers = if (parsed.mode.equals("merge", ignoreCase = true)) {
                        (validRemote + DEFAULT_FALLBACK_SERVERS).distinctBy { it.key }
                    } else {
                        validRemote
                    }
                }
            }
        } catch (_: Exception) {
            // Silently retain current/fallback servers on timeout or offline state
        }

        prioritizedServers()
    }

    /**
     * Returns the current server pool with the last working server placed first.
     */
    fun prioritizedServers(): List<ServerConfig> {
        val pool = inMemoryServers.ifEmpty { DEFAULT_FALLBACK_SERVERS }
        val lastKey = prefs.lastWorkingServerKey ?: return pool
        val lastGood = pool.firstOrNull { it.key == lastKey } ?: return pool
        return listOf(lastGood) + pool.filterNot { it.key == lastKey }
    }

    fun recordWorkingServer(server: ServerConfig) {
        prefs.lastWorkingServerKey = server.key
    }

    fun getServerCount(): Int = inMemoryServers.size

    companion object {
        const val REMOTE_TIMEOUT_MS = 2500L

        /**
         * 5 built-in static fallback servers (scheme, host, port).
         * Replace these placeholders with your own Xtream backup endpoints.
         */
        val DEFAULT_FALLBACK_SERVERS = listOf(
            ServerConfig(scheme = "http", host = "dns1.oeplay-backup.example", port = 8080),
            ServerConfig(scheme = "http", host = "dns2.oeplay-backup.example", port = 8080),
            ServerConfig(scheme = "http", host = "dns3.oeplay-backup.example", port = 80),
            ServerConfig(scheme = "https", host = "dns4.oeplay-backup.example", port = 443),
            ServerConfig(scheme = "http", host = "dns5.oeplay-backup.example", port = 25461)
        )
    }
}
