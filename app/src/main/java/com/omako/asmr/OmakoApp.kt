package com.omako.asmr

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.omako.asmr.core.security.AppLockManager
import com.omako.asmr.data.repository.OfflineScannerRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import javax.inject.Inject
import javax.inject.Named

@HiltAndroidApp
class OmakoApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    @Named("kikoeruOkHttp")
    lateinit var kikoeruOkHttpClient: OkHttpClient

    @Inject
    lateinit var appLockManager: AppLockManager

    @Inject
    lateinit var offlineScannerRepository: OfflineScannerRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        appLockManager.init()
        appScope.launch {
            offlineScannerRepository.rescan()
        }
    }

    override fun newImageLoader(context: Context): ImageLoader {
        val cacheDir = File(context.cacheDir, "image_cache").apply { mkdirs() }
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { kikoeruOkHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.toOkioPath())
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
