package com.example.oeplay.data

import androidx.annotation.DrawableRes
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ServerConfig(
    @Json(name = "scheme") val scheme: String = "http",
    @Json(name = "host") val host: String,
    @Json(name = "port") val port: Int = 80
) {
    val baseUrl: String
        get() {
            val cleanScheme = scheme.trim().lowercase().ifEmpty { "http" }
            val cleanHost = host.trim().trimEnd('/')
            val defaultPort = (cleanScheme == "http" && port == 80) ||
                (cleanScheme == "https" && port == 443)
            return if (port <= 0 || defaultPort) {
                "$cleanScheme://$cleanHost"
            } else {
                "$cleanScheme://$cleanHost:$port"
            }
        }

    val key: String get() = "$scheme://$host:$port".lowercase()
}

@JsonClass(generateAdapter = true)
data class RemoteConfigPayload(
    @Json(name = "servers") val servers: List<ServerConfig> = emptyList(),
    @Json(name = "mode") val mode: String = "replace"
)

data class AuthSession(
    val username: String,
    val password: String,
    val activeServer: ServerConfig,
    val status: String = "Active",
    val expiryFormatted: String = "Unlimited",
    val maxConnections: String = "1",
    val isDemoMode: Boolean = false
)

@JsonClass(generateAdapter = true)
data class LiveCategory(
    @Json(name = "category_id") val categoryId: String,
    @Json(name = "category_name") val categoryName: String,
    var channelCount: Int = 0,
    val isSpecial: Boolean = false
)

@JsonClass(generateAdapter = true)
data class LiveChannel(
    @Json(name = "stream_id") val streamId: String,
    @Json(name = "name") val name: String,
    @Json(name = "category_id") val categoryId: String = "",
    @Json(name = "stream_icon") val iconUrl: String? = null,
    @Json(name = "num") val number: Int = 0,
    val streamUrl: String = "",
    val fallbackTsUrl: String = "",
    val qualityTag: String = "FHD"
)

@JsonClass(generateAdapter = true)
data class VodCategory(
    @Json(name = "category_id") val categoryId: String,
    @Json(name = "category_name") val categoryName: String,
    val isSeriesCategory: Boolean = false
)

enum class VodType { MOVIE, SERIES }

@JsonClass(generateAdapter = true)
data class VodItem(
    @Json(name = "id") val id: String,
    @Json(name = "title") val title: String,
    @Json(name = "category_id") val categoryId: String,
    @Json(name = "type") val type: VodType = VodType.MOVIE,
    @Json(name = "year") val year: String = "2025",
    @Json(name = "genre") val genre: String = "",
    @Json(name = "rating") val rating: String = "8.0",
    @Json(name = "plot") val plot: String = "",
    @Json(name = "duration") val duration: String = "1h 54m",
    @Json(name = "poster_url") val posterUrl: String? = null,
    @Json(name = "backdrop_url") val backdropUrl: String? = null,
    @Json(name = "container_extension") val containerExtension: String = "mp4",
    @Json(name = "stream_url") val streamUrl: String = "",
    @DrawableRes val localPosterRes: Int = 0,
    @DrawableRes val localBackdropRes: Int = 0
)

@JsonClass(generateAdapter = true)
data class Episode(
    val id: String,
    val episodeNum: Int,
    val seasonNum: Int,
    val title: String,
    val plot: String,
    val duration: String,
    val streamUrl: String,
    val containerExtension: String = "mp4"
)

@JsonClass(generateAdapter = true)
data class Season(
    val seasonNumber: Int,
    val title: String,
    val episodes: List<Episode>
)

data class SeriesDetail(
    val item: VodItem,
    val cast: String = "",
    val director: String = "",
    val seasons: List<Season> = emptyList()
)

data class UpdateRelease(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long = 0L,
    val htmlUrl: String = ""
)

data class CatalogSnapshot(
    val liveCategories: List<LiveCategory> = emptyList(),
    val liveChannels: List<LiveChannel> = emptyList(),
    val vodCategories: List<VodCategory> = emptyList(),
    val vodItems: List<VodItem> = emptyList(),
    val syncedAtMillis: Long = 0L
)
