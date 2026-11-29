package com.trialfetch.app.core

import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * ImageLoader aplikasi: memakai OkHttp dengan DoH yang sama seperti klien
 * scraping. Tanpa ini Coil memakai DNS sistem, sehingga saat DoH aktif dan
 * DNS ISP diblokir semua cover (Rumanhua, Manhuahao, dll.) gagal dimuat.
 */
object AppImageLoader {
    @Volatile
    private var dns: okhttp3.Dns? = null

    fun setDns(value: okhttp3.Dns?) {
        dns = value
    }

    fun build(context: Context): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .apply { dns?.let { dns(it) } }
            .build()

        return ImageLoader.Builder(context)
            .okHttpClient(client)
            .memoryCache { MemoryCache.Builder(context).maxSizePercent(0.25).build() }
            .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("image_cache")).build() }
            .respectCacheHeaders(false)
            .build()
    }
}
