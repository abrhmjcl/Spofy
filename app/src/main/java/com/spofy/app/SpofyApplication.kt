package com.spofy.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.spofy.app.audio.dsp.SpofyAudioProcessor
import com.spofy.app.audio.service.AudioDeviceRouteMonitor
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.data.cache.OfflineDownloadManager
import com.spofy.app.data.db.SpofyDatabase
import com.spofy.app.data.local.LocalMediaScanner
import com.spofy.app.data.preferences.PreferencesRepository
import com.spofy.app.data.remote.LrclibClient
import com.spofy.app.data.remote.YouTubeMusicClient
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class SpofyContainer(context: Context) {
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val database: SpofyDatabase = Room.databaseBuilder(
        context.applicationContext,
        SpofyDatabase::class.java,
        "spofy.db"
    )
        .fallbackToDestructiveMigration()
        .build()

    val dao = database.dao()
    val preferences = PreferencesRepository(context.applicationContext)
    val ytMusicClient = YouTubeMusicClient(okHttpClient)
    val lrclibClient = LrclibClient(okHttpClient)
    val localScanner = LocalMediaScanner(context.applicationContext, dao)
    val offlineDownloads = OfflineDownloadManager(
        context.applicationContext,
        okHttpClient,
        dao,
        ytMusicClient
    )
    val audioProcessor = SpofyAudioProcessor()
    val routeMonitor = AudioDeviceRouteMonitor(context.applicationContext)
    val studioEngine = DualDeckStudioEngine(
        context.applicationContext,
        dao,
        okHttpClient,
        ytMusicClient
    )
}

class SpofyApplication : Application(), ImageLoaderFactory {
    lateinit var container: SpofyContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = SpofyContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(container.okHttpClient)
        .allowHardware(true)
        .crossfade(140)
        .respectCacheHeaders(false)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("coil_img_cache"))
                .maxSizeBytes(80L * 1024L * 1024L)
                .build()
        }
        .build()
}
