package com.example.oeplay.data

import android.content.Context
import com.example.R

/**
 * Built-in Demo Mode catalog using local generated cinema artwork and open public HLS test streams
 * so users can experience OEPlay immediately without live Xtream credentials.
 */
object DemoCatalog {

    private const val STREAM_MUX_HLS = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val STREAM_APPLE_HLS =
        "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"
    private const val STREAM_BIG_BUCK =
        "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4"

    fun emptySnapshot(): CatalogSnapshot = CatalogSnapshot()

    fun buildSnapshot(context: Context): CatalogSnapshot {
        val liveChannels = listOf(
            LiveChannel("101", "OE Sport 1 4K", "sport", null, 1, STREAM_MUX_HLS, STREAM_BIG_BUCK, "4K"),
            LiveChannel("102", "OE Sport 2 FHD", "sport", null, 2, STREAM_APPLE_HLS, STREAM_MUX_HLS, "FHD"),
            LiveChannel("103", "Match Arena HD", "sport", null, 3, STREAM_MUX_HLS, STREAM_APPLE_HLS, "HD"),
            LiveChannel("104", "Goal Pulse TV", "sport", null, 4, STREAM_APPLE_HLS, STREAM_BIG_BUCK, "FHD"),
            LiveChannel("201", "Al-Noor Cinema FHD", "arabic", null, 5, STREAM_MUX_HLS, STREAM_APPLE_HLS, "FHD"),
            LiveChannel("202", "Rotana Classic HD", "arabic", null, 6, STREAM_APPLE_HLS, STREAM_MUX_HLS, "HD"),
            LiveChannel("203", "Sharq Drama 4K", "arabic", null, 7, STREAM_MUX_HLS, STREAM_BIG_BUCK, "4K"),
            LiveChannel("204", "Atlas News HD", "news", null, 8, STREAM_APPLE_HLS, STREAM_MUX_HLS, "HD"),
            LiveChannel("301", "Ciné Premium FR", "french", null, 9, STREAM_MUX_HLS, STREAM_APPLE_HLS, "FHD"),
            LiveChannel("302", "Action Plus FR", "french", null, 10, STREAM_APPLE_HLS, STREAM_BIG_BUCK, "FHD"),
            LiveChannel("303", "Planète Doc 4K", "doc", null, 11, STREAM_MUX_HLS, STREAM_APPLE_HLS, "4K"),
            LiveChannel("304", "World News 24", "news", null, 12, STREAM_APPLE_HLS, STREAM_MUX_HLS, "HD"),
            LiveChannel("401", "Kids Galaxy HD", "kids", null, 13, STREAM_BIG_BUCK, STREAM_MUX_HLS, "HD"),
            LiveChannel("402", "Toon Star FR", "kids", null, 14, STREAM_MUX_HLS, STREAM_APPLE_HLS, "FHD"),
            LiveChannel("501", "Horizon Doc HD", "doc", null, 15, STREAM_APPLE_HLS, STREAM_MUX_HLS, "HD"),
            LiveChannel("502", "Midnight Music 4K", "music", null, 16, STREAM_MUX_HLS, STREAM_BIG_BUCK, "4K")
        )

        val countMap = liveChannels.groupingBy { it.categoryId }.eachCount()
        val liveCategories = listOf(
            LiveCategory("sport", context.getString(R.string.cat_sport), countMap["sport"] ?: 0),
            LiveCategory("arabic", context.getString(R.string.cat_arabic), countMap["arabic"] ?: 0),
            LiveCategory("french", context.getString(R.string.cat_french), countMap["french"] ?: 0),
            LiveCategory("news", context.getString(R.string.cat_news), countMap["news"] ?: 0),
            LiveCategory("doc", context.getString(R.string.cat_docs), countMap["doc"] ?: 0),
            LiveCategory("kids", context.getString(R.string.cat_kids), countMap["kids"] ?: 0),
            LiveCategory("music", context.getString(R.string.cat_music), countMap["music"] ?: 0)
        )

        val vodCategories = listOf(
            VodCategory("m_foreign", context.getString(R.string.vod_cat_foreign), isSeriesCategory = false),
            VodCategory("m_arabic", context.getString(R.string.vod_cat_arabic), isSeriesCategory = false),
            VodCategory("m_action", context.getString(R.string.vod_cat_action), isSeriesCategory = false),
            VodCategory("s_series", context.getString(R.string.vod_cat_series), isSeriesCategory = true),
            VodCategory("s_scifi", context.getString(R.string.vod_cat_scifi), isSeriesCategory = true)
        )

        val vodItems = listOf(
            VodItem(
                id = "m1",
                title = "Nightfall Protocol",
                categoryId = "m_foreign",
                type = VodType.MOVIE,
                year = "2026",
                genre = "Action • Thriller",
                rating = "8.7",
                plot = "Across a rain-soaked coastal metropolis, a former intelligence analyst intercepts an encrypted broadcast pointing to a global blackout.",
                duration = "2h 08m",
                streamUrl = STREAM_MUX_HLS,
                localPosterRes = R.drawable.img_poster_action,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "m2",
                title = "Citadel of Dunes",
                categoryId = "m_arabic",
                type = VodType.MOVIE,
                year = "2025",
                genre = "Drama • History",
                rating = "8.9",
                plot = "في قلب الصحراء الذهبية، تنهض قلعة عريقة لتحمي طريق القوافل بينما تتقاطع أسرار الماضي مع مصير الأجيال الجديدة.",
                duration = "2h 19m",
                streamUrl = STREAM_APPLE_HLS,
                localPosterRes = R.drawable.img_poster_arab,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "m3",
                title = "Red Horizon",
                categoryId = "m_foreign",
                type = VodType.MOVIE,
                year = "2026",
                genre = "Sci-Fi • Adventure",
                rating = "8.4",
                plot = "A lone orbital engineer discovers an ancient signal orbiting a crimson exoplanet — forcing humanity to rewrite its return course.",
                duration = "1h 58m",
                streamUrl = STREAM_MUX_HLS,
                localPosterRes = R.drawable.img_poster_scifi,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "m4",
                title = "Shadow Courier",
                categoryId = "m_action",
                type = VodType.MOVIE,
                year = "2025",
                genre = "Action • Spy",
                rating = "8.1",
                plot = "Un agent discret dispose de douze heures pour traverser la ville et livrer la clé capable d'arrêter une opération clandestine.",
                duration = "1h 49m",
                streamUrl = STREAM_BIG_BUCK,
                localPosterRes = R.drawable.img_poster_action,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "m5",
                title = "Mirage Lanterns",
                categoryId = "m_arabic",
                type = VodType.MOVIE,
                year = "2024",
                genre = "Adventure • Drama",
                rating = "8.3",
                plot = "رحلة ملحمية بين الواحات والمدن الحجرية تكشف خريطة ضائعة منذ قرون.",
                duration = "2h 04m",
                streamUrl = STREAM_APPLE_HLS,
                localPosterRes = R.drawable.img_poster_arab,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "m6",
                title = "Zero Meridian",
                categoryId = "m_action",
                type = VodType.MOVIE,
                year = "2026",
                genre = "Thriller • Sci-Fi",
                rating = "8.0",
                plot = "When satellite relays drop simultaneously over three continents, an emergency crew races against dawn to restore signal.",
                duration = "1h 52m",
                streamUrl = STREAM_MUX_HLS,
                localPosterRes = R.drawable.img_poster_scifi,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "s1",
                title = "Orbital Watch",
                categoryId = "s_scifi",
                type = VodType.SERIES,
                year = "2026",
                genre = "Sci-Fi • Mystery",
                rating = "9.1",
                plot = "Aboard the last deep-space ring station, three generations of specialists uncover why Earth stopped answering transmissions.",
                duration = "2 Seasons",
                streamUrl = STREAM_MUX_HLS,
                localPosterRes = R.drawable.img_poster_scifi,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "s2",
                title = "Al-Mada Chronicles",
                categoryId = "s_series",
                type = VodType.SERIES,
                year = "2025",
                genre = "Drama • History",
                rating = "8.8",
                plot = "مسلسل درامي مشوق يروي حكاية تجار ومخطوطات نادرة عبر ليالي الصحراء والأسواق القديمة.",
                duration = "2 Seasons",
                streamUrl = STREAM_APPLE_HLS,
                localPosterRes = R.drawable.img_poster_arab,
                localBackdropRes = R.drawable.img_vod_hero
            ),
            VodItem(
                id = "s3",
                title = "Noir Boulevard",
                categoryId = "s_series",
                type = VodType.SERIES,
                year = "2026",
                genre = "Crime • Thriller",
                rating = "8.6",
                plot = "Une enquête nocturne mène deux détectives au cœur d'un réseau d'infiltration à travers l'Europe.",
                duration = "1 Season",
                streamUrl = STREAM_MUX_HLS,
                localPosterRes = R.drawable.img_poster_action,
                localBackdropRes = R.drawable.img_vod_hero
            )
        )

        return CatalogSnapshot(
            liveCategories = liveCategories,
            liveChannels = liveChannels,
            vodCategories = vodCategories,
            vodItems = vodItems,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    fun buildSeriesDetail(item: VodItem): SeriesDetail {
        val season1 = Season(
            seasonNumber = 1,
            title = "Season 1",
            episodes = listOf(
                Episode("e101", 1, 1, "Signal in the Rain", "The first encrypted burst breaks through station silence at midnight.", "48m", STREAM_MUX_HLS),
                Episode("e102", 2, 1, "Broken Relay", "An emergency repair forces two rivals to trust each other outside the hull.", "51m", STREAM_APPLE_HLS),
                Episode("e103", 3, 1, "Glass Corridor", "Footsteps echo through the sealed archive sector after lockdown.", "46m", STREAM_BIG_BUCK),
                Episode("e104", 4, 1, "Crimson Horizon", "A forgotten beacon illuminates the ridge beyond the dunes.", "54m", STREAM_MUX_HLS)
            )
        )
        val season2 = Season(
            seasonNumber = 2,
            title = "Season 2",
            episodes = listOf(
                Episode("e201", 1, 2, "Return Frequency", "Six months later, a second transmission reveals a hidden coordinate.", "50m", STREAM_APPLE_HLS),
                Episode("e202", 2, 2, "Night Watch", "Security tightens across the harbor as the convoy nears dawn.", "49m", STREAM_MUX_HLS),
                Episode("e203", 3, 2, "Zero Hour", "Every relay converges for one final broadcast before blackout.", "56m", STREAM_BIG_BUCK)
            )
        )
        return SeriesDetail(
            item = item,
            cast = "Nadia Mansour, Karim Haddad, Claire Laurent, David Cole",
            director = "Tarek Benali",
            seasons = if (item.id == "s3") listOf(season1) else listOf(season1, season2)
        )
    }
}
