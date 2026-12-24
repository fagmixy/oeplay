package com.example.oeplay.data

import android.content.Context
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Handles Xtream Codes player_api.php authentication with hidden sequential failover,
 * Live/VOD/Series catalog fetching, HLS/MPEG-TS stream URL construction, and
 * lightweight local JSON caching so startup rendering is instant.
 */
class XtreamApiClient(
    private val context: Context,
    baseClient: OkHttpClient,
    private val prefs: AppPreferences,
    private val configRepository: ConfigRepository
) {
    private val authClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    private val apiClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val cacheFile: File
        get() = File(prefs.cacheDir, "catalog_snapshot.json")

    @Volatile
    var currentSession: AuthSession? = null
        private set

    /**
     * Sequentially tests Xtream servers via player_api.php?username=...&password=...
     * starting with the last known good server. Never exposes server hosts in UI errors.
     */
    suspend fun authenticateWithFailover(
        username: String,
        password: String,
        onStatus: (String) -> Unit = {}
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        if (cleanUser.isEmpty() || cleanPass.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException(context.getString(R.string.error_empty_credentials))
            )
        }

        val servers = configRepository.refreshServers()
        val encUser = URLEncoder.encode(cleanUser, "UTF-8")
        val encPass = URLEncoder.encode(cleanPass, "UTF-8")

        for ((index, server) in servers.withIndex()) {
            onStatus(context.getString(R.string.login_checking_endpoint, index + 1, servers.size))
            val url = "${server.baseUrl}/player_api.php?username=$encUser&password=$encPass"
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "OEPlay/1.0")
                    .build()

                authClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    if (!body.trimStart().startsWith("{")) return@use

                    val root = JSONObject(body)
                    val userInfo = root.optJSONObject("user_info") ?: return@use
                    val authFlag = userInfo.optInt("auth", 0)
                    val status = userInfo.optString("status", "")
                    if (authFlag == 1 && !status.equals("Disabled", ignoreCase = true) &&
                        !status.equals("Banned", ignoreCase = true)
                    ) {
                        configRepository.recordWorkingServer(server)
                        val expUnix = userInfo.optString("exp_date", "")
                        val expiryText = formatExpiry(expUnix)
                        val session = AuthSession(
                            username = cleanUser,
                            password = cleanPass,
                            activeServer = server,
                            status = status.ifBlank { "Active" },
                            expiryFormatted = expiryText,
                            maxConnections = userInfo.optString("max_connections", "1"),
                            isDemoMode = false
                        )
                        currentSession = session
                        prefs.username = cleanUser
                        prefs.password = cleanPass
                        prefs.isDemoMode = false
                        prefs.accountExpiry = expiryText
                        return@withContext Result.success(session)
                    }
                }
            } catch (_: Exception) {
                // Silent failover to next server in pool
            }
        }

        Result.failure(Exception(context.getString(R.string.error_login_failed)))
    }

    fun enterDemoMode(): AuthSession {
        val demoSession = AuthSession(
            username = "demo",
            password = "demo",
            activeServer = ServerConfig("https", "demo.oeplay.local", 443),
            status = "Active (Demo)",
            expiryFormatted = "Demo",
            maxConnections = "2",
            isDemoMode = true
        )
        currentSession = demoSession
        prefs.isDemoMode = true
        prefs.accountExpiry = "Demo"
        return demoSession
    }

    fun restoreSavedSession(): AuthSession? {
        if (prefs.isDemoMode) {
            return enterDemoMode()
        }
        val user = prefs.username
        val pass = prefs.password
        if (user.isBlank() || pass.isBlank()) return null
        val server = configRepository.prioritizedServers().firstOrNull() ?: return null
        return AuthSession(
            username = user,
            password = pass,
            activeServer = server,
            expiryFormatted = prefs.accountExpiry.ifBlank { "Active" },
            isDemoMode = false
        ).also { currentSession = it }
    }

    fun logout() {
        currentSession = null
        prefs.clearSession()
    }

    /**
     * Loads the catalog instantly from local cache (or built-in demo data in Demo Mode).
     */
    fun loadCachedCatalog(): CatalogSnapshot {
        if (currentSession?.isDemoMode == true || prefs.isDemoMode) {
            return DemoCatalog.buildSnapshot(context)
        }
        return readSnapshotFromDisk() ?: DemoCatalog.emptySnapshot()
    }

    /**
     * Refreshes Live TV & VOD/Series catalogs in the background without freezing UI.
     */
    suspend fun syncCatalog(): Result<CatalogSnapshot> = withContext(Dispatchers.IO) {
        val session = currentSession ?: restoreSavedSession()
            ?: return@withContext Result.failure(IllegalStateException("Not signed in"))

        if (session.isDemoMode) {
            prefs.lastSyncMillis = System.currentTimeMillis()
            return@withContext Result.success(DemoCatalog.buildSnapshot(context))
        }

        try {
            val liveCatsJson = fetchApiArray(session, "get_live_categories")
            val liveStreamsJson = fetchApiArray(session, "get_live_streams")
            val vodCatsJson = fetchApiArray(session, "get_vod_categories")
            val vodStreamsJson = fetchApiArray(session, "get_vod_streams")
            val seriesCatsJson = fetchApiArray(session, "get_series_categories")
            val seriesJson = fetchApiArray(session, "get_series")

            val liveChannels = parseLiveChannels(session, liveStreamsJson)
            val countByCat = liveChannels.groupingBy { it.categoryId }.eachCount()
            val liveCategories = parseLiveCategories(liveCatsJson, countByCat)

            val vodCategories = buildList {
                addAll(parseVodCategories(vodCatsJson, isSeries = false))
                addAll(parseVodCategories(seriesCatsJson, isSeries = true))
            }

            val vodItems = buildList {
                addAll(parseVodStreams(session, vodStreamsJson))
                addAll(parseSeriesItems(seriesJson))
            }

            val snapshot = CatalogSnapshot(
                liveCategories = liveCategories,
                liveChannels = liveChannels,
                vodCategories = vodCategories,
                vodItems = vodItems,
                syncedAtMillis = System.currentTimeMillis()
            )
            writeSnapshotToDisk(snapshot)
            prefs.lastSyncMillis = snapshot.syncedAtMillis
            Result.success(snapshot)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchSeriesDetail(item: VodItem): SeriesDetail = withContext(Dispatchers.IO) {
        val session = currentSession ?: restoreSavedSession()
        if (session == null || session.isDemoMode) {
            return@withContext DemoCatalog.buildSeriesDetail(item)
        }

        try {
            val encUser = URLEncoder.encode(session.username, "UTF-8")
            val encPass = URLEncoder.encode(session.password, "UTF-8")
            val url = "${session.activeServer.baseUrl}/player_api.php" +
                "?username=$encUser&password=$encPass&action=get_series_info&series_id=${item.id}"
            val req = Request.Builder().url(url).build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext SeriesDetail(item = item)
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                val info = root.optJSONObject("info")
                val episodesObj = root.optJSONObject("episodes") ?: JSONObject()
                val seasons = mutableListOf<Season>()
                val keys = episodesObj.keys()
                val seasonNums = mutableListOf<Int>()
                while (keys.hasNext()) {
                    keys.next().toIntOrNull()?.let { seasonNums.add(it) }
                }
                seasonNums.sort()

                for (sNum in seasonNums) {
                    val arr = episodesObj.optJSONArray(sNum.toString()) ?: continue
                    val eps = mutableListOf<Episode>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val epId = obj.optString("id", "")
                        val ext = obj.optString("container_extension", "mp4").ifBlank { "mp4" }
                        val epInfo = obj.optJSONObject("info")
                        eps.add(
                            Episode(
                                id = epId,
                                episodeNum = obj.optInt("episode_num", i + 1),
                                seasonNum = sNum,
                                title = obj.optString("title", "Episode ${i + 1}"),
                                plot = epInfo?.optString("plot", "") ?: "",
                                duration = epInfo?.optString("duration", "") ?: "",
                                streamUrl = buildSeriesStreamUrl(session, epId, ext),
                                containerExtension = ext
                            )
                        )
                    }
                    if (eps.isNotEmpty()) {
                        seasons.add(Season(sNum, "Season $sNum", eps))
                    }
                }
                SeriesDetail(
                    item = item.copy(
                        plot = info?.optString("plot", item.plot).orEmpty().ifBlank { item.plot },
                        genre = info?.optString("genre", item.genre).orEmpty().ifBlank { item.genre }
                    ),
                    cast = info?.optString("cast", "").orEmpty(),
                    director = info?.optString("director", "").orEmpty(),
                    seasons = seasons
                )
            }
        } catch (_: Exception) {
            SeriesDetail(item = item)
        }
    }

    private fun fetchApiArray(session: AuthSession, action: String): JSONArray {
        val encUser = URLEncoder.encode(session.username, "UTF-8")
        val encPass = URLEncoder.encode(session.password, "UTF-8")
        val url = "${session.activeServer.baseUrl}/player_api.php" +
            "?username=$encUser&password=$encPass&action=$action"
        val req = Request.Builder().url(url).build()
        apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return JSONArray()
            val text = resp.body?.string().orEmpty()
            return if (text.trimStart().startsWith("[")) JSONArray(text) else JSONArray()
        }
    }

    private fun parseLiveCategories(arr: JSONArray, counts: Map<String, Int>): List<LiveCategory> {
        val list = mutableListOf<LiveCategory>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("category_id")
            val name = obj.optString("category_name")
            if (id.isNotBlank() && name.isNotBlank()) {
                list.add(LiveCategory(id, name, counts[id] ?: 0))
            }
        }
        return list
    }

    private fun parseLiveChannels(session: AuthSession, arr: JSONArray): List<LiveChannel> {
        val list = mutableListOf<LiveChannel>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("stream_id")
            if (id.isBlank()) continue
            val hls = buildLiveUrl(session, id, "m3u8")
            val ts = buildLiveUrl(session, id, "ts")
            val preferred = if (prefs.preferMpegTs) ts else hls
            val fallback = if (prefs.preferMpegTs) hls else ts
            list.add(
                LiveChannel(
                    streamId = id,
                    name = obj.optString("name", "Channel ${i + 1}"),
                    categoryId = obj.optString("category_id", ""),
                    iconUrl = obj.optString("stream_icon", "").takeIf { it.isNotBlank() },
                    number = obj.optInt("num", i + 1),
                    streamUrl = preferred,
                    fallbackTsUrl = fallback,
                    qualityTag = detectQuality(obj.optString("name", ""))
                )
            )
        }
        return list
    }

    private fun parseVodCategories(arr: JSONArray, isSeries: Boolean): List<VodCategory> {
        val list = mutableListOf<VodCategory>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawId = obj.optString("category_id")
            val name = obj.optString("category_name")
            if (rawId.isNotBlank() && name.isNotBlank()) {
                val id = if (isSeries) "s_$rawId" else "m_$rawId"
                list.add(VodCategory(id, name, isSeriesCategory = isSeries))
            }
        }
        return list
    }

    private fun parseVodStreams(session: AuthSession, arr: JSONArray): List<VodItem> {
        val list = mutableListOf<VodItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("stream_id")
            if (id.isBlank()) continue
            val ext = obj.optString("container_extension", "mp4").ifBlank { "mp4" }
            list.add(
                VodItem(
                    id = id,
                    title = obj.optString("name", "Movie"),
                    categoryId = "m_${obj.optString("category_id", "")}",
                    type = VodType.MOVIE,
                    year = obj.optString("year", "").ifBlank { extractYear(obj.optString("name", "")) },
                    genre = obj.optString("genre", "Movie"),
                    rating = obj.optString("rating", "7.5").take(4),
                    plot = obj.optString("plot", ""),
                    posterUrl = obj.optString("stream_icon", "").takeIf { it.isNotBlank() },
                    backdropUrl = obj.optString("stream_icon", "").takeIf { it.isNotBlank() },
                    containerExtension = ext,
                    streamUrl = buildMovieStreamUrl(session, id, ext)
                )
            )
        }
        return list
    }

    private fun parseSeriesItems(arr: JSONArray): List<VodItem> {
        val list = mutableListOf<VodItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("series_id")
            if (id.isBlank()) continue
            val backdropArr = obj.optJSONArray("backdrop_path")
            val backdrop = if (backdropArr != null && backdropArr.length() > 0) {
                backdropArr.optString(0)
            } else {
                obj.optString("cover", "")
            }
            list.add(
                VodItem(
                    id = id,
                    title = obj.optString("name", "Series"),
                    categoryId = "s_${obj.optString("category_id", "")}",
                    type = VodType.SERIES,
                    year = obj.optString("releaseDate", "").take(4).ifBlank { "2025" },
                    genre = obj.optString("genre", "Series"),
                    rating = obj.optString("rating", "8.0").take(4),
                    plot = obj.optString("plot", ""),
                    posterUrl = obj.optString("cover", "").takeIf { it.isNotBlank() },
                    backdropUrl = backdrop.takeIf { it.isNotBlank() }
                )
            )
        }
        return list
    }

    fun buildLiveUrl(session: AuthSession, streamId: String, ext: String): String =
        "${session.activeServer.baseUrl}/live/${session.username}/${session.password}/$streamId.$ext"

    fun buildMovieStreamUrl(session: AuthSession, streamId: String, ext: String): String =
        "${session.activeServer.baseUrl}/movie/${session.username}/${session.password}/$streamId.$ext"

    fun buildSeriesStreamUrl(session: AuthSession, episodeId: String, ext: String): String =
        "${session.activeServer.baseUrl}/series/${session.username}/${session.password}/$episodeId.$ext"

    private fun detectQuality(name: String): String {
        val upper = name.uppercase(Locale.ROOT)
        return when {
            "4K" in upper || "UHD" in upper -> "4K"
            "FHD" in upper || "1080" in upper -> "FHD"
            "HD" in upper || "720" in upper -> "HD"
            else -> "SD"
        }
    }

    private fun extractYear(name: String): String {
        val match = Regex("\\b(19|20)\\d{2}\\b").find(name)
        return match?.value ?: "2025"
    }

    private fun formatExpiry(unixSeconds: String): String {
        val sec = unixSeconds.toLongOrNull() ?: return "Unlimited"
        if (sec <= 0L) return "Unlimited"
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(sec * 1000L))
        } catch (_: Exception) {
            "Active"
        }
    }

    private fun writeSnapshotToDisk(snapshot: CatalogSnapshot) {
        try {
            val root = JSONObject()
            root.put("synced_at", snapshot.syncedAtMillis)

            val lcArr = JSONArray()
            snapshot.liveCategories.forEach {
                lcArr.put(
                    JSONObject()
                        .put("id", it.categoryId)
                        .put("name", it.categoryName)
                        .put("count", it.channelCount)
                )
            }
            root.put("live_categories", lcArr)

            val chArr = JSONArray()
            snapshot.liveChannels.forEach {
                chArr.put(
                    JSONObject()
                        .put("id", it.streamId)
                        .put("name", it.name)
                        .put("cat", it.categoryId)
                        .put("icon", it.iconUrl ?: "")
                        .put("num", it.number)
                        .put("url", it.streamUrl)
                        .put("ts", it.fallbackTsUrl)
                        .put("q", it.qualityTag)
                )
            }
            root.put("live_channels", chArr)

            val vcArr = JSONArray()
            snapshot.vodCategories.forEach {
                vcArr.put(
                    JSONObject()
                        .put("id", it.categoryId)
                        .put("name", it.categoryName)
                        .put("s", it.isSeriesCategory)
                )
            }
            root.put("vod_categories", vcArr)

            val viArr = JSONArray()
            snapshot.vodItems.forEach {
                viArr.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("title", it.title)
                        .put("cat", it.categoryId)
                        .put("type", it.type.name)
                        .put("year", it.year)
                        .put("genre", it.genre)
                        .put("rating", it.rating)
                        .put("plot", it.plot)
                        .put("poster", it.posterUrl ?: "")
                        .put("backdrop", it.backdropUrl ?: "")
                        .put("ext", it.containerExtension)
                        .put("url", it.streamUrl)
                )
            }
            root.put("vod_items", viArr)
            cacheFile.writeText(root.toString())
        } catch (_: Exception) {
            // Non-fatal cache write error
        }
    }

    private fun readSnapshotFromDisk(): CatalogSnapshot? {
        if (!cacheFile.exists()) return null
        return try {
            val root = JSONObject(cacheFile.readText())
            val lc = mutableListOf<LiveCategory>()
            val lcArr = root.optJSONArray("live_categories") ?: JSONArray()
            for (i in 0 until lcArr.length()) {
                val o = lcArr.optJSONObject(i) ?: continue
                lc.add(LiveCategory(o.optString("id"), o.optString("name"), o.optInt("count")))
            }

            val ch = mutableListOf<LiveChannel>()
            val chArr = root.optJSONArray("live_channels") ?: JSONArray()
            for (i in 0 until chArr.length()) {
                val o = chArr.optJSONObject(i) ?: continue
                ch.add(
                    LiveChannel(
                        streamId = o.optString("id"),
                        name = o.optString("name"),
                        categoryId = o.optString("cat"),
                        iconUrl = o.optString("icon").takeIf { it.isNotBlank() },
                        number = o.optInt("num", i + 1),
                        streamUrl = o.optString("url"),
                        fallbackTsUrl = o.optString("ts"),
                        qualityTag = o.optString("q", "FHD")
                    )
                )
            }

            val vc = mutableListOf<VodCategory>()
            val vcArr = root.optJSONArray("vod_categories") ?: JSONArray()
            for (i in 0 until vcArr.length()) {
                val o = vcArr.optJSONObject(i) ?: continue
                vc.add(VodCategory(o.optString("id"), o.optString("name"), o.optBoolean("s")))
            }

            val vi = mutableListOf<VodItem>()
            val viArr = root.optJSONArray("vod_items") ?: JSONArray()
            for (i in 0 until viArr.length()) {
                val o = viArr.optJSONObject(i) ?: continue
                val type = if (o.optString("type") == VodType.SERIES.name) VodType.SERIES else VodType.MOVIE
                vi.add(
                    VodItem(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        categoryId = o.optString("cat"),
                        type = type,
                        year = o.optString("year"),
                        genre = o.optString("genre"),
                        rating = o.optString("rating"),
                        plot = o.optString("plot"),
                        posterUrl = o.optString("poster").takeIf { it.isNotBlank() },
                        backdropUrl = o.optString("backdrop").takeIf { it.isNotBlank() },
                        containerExtension = o.optString("ext", "mp4"),
                        streamUrl = o.optString("url")
                    )
                )
            }
            CatalogSnapshot(lc, ch, vc, vi, root.optLong("synced_at"))
        } catch (_: Exception) {
            null
        }
    }
}
