package com.example.oeplay

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.oeplay.data.AppPreferences
import com.example.oeplay.data.ConfigRepository
import com.example.oeplay.data.UpdateChecker
import com.example.oeplay.data.XtreamApiClient
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class OEPlayApp : Application(), ImageLoaderFactory {

    lateinit var prefs: AppPreferences
        private set

    lateinit var okHttpClient: OkHttpClient
        private set

    lateinit var configRepository: ConfigRepository
        private set

    lateinit var xtreamApiClient: XtreamApiClient
        private set

    lateinit var updateChecker: UpdateChecker
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        prefs = AppPreferences(this)
        applySavedLocale(prefs.languageCode)

        okHttpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()

        configRepository = ConfigRepository(okHttpClient, prefs)
        xtreamApiClient = XtreamApiClient(this, okHttpClient, prefs, configRepository)
        updateChecker = UpdateChecker(this, okHttpClient, prefs)
    }

    /**
     * Bounded Coil cache tuned for Android TV boxes with limited RAM (12-18% memory, 32MB disk).
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .crossfade(160)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    fun applySavedLocale(code: String) {
        val locales = LocaleListCompat.forLanguageTags(code)
        AppCompatDelegate.setApplicationLocales(locales)
    }

    companion object {
        private lateinit var instance: OEPlayApp

        fun from(context: Context): OEPlayApp {
            return context.applicationContext as? OEPlayApp ?: instance
        }
    }
}
