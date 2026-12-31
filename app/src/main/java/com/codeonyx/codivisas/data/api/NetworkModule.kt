package com.codeonyx.codivisas.data.api

import android.content.Context
import com.codeonyx.codivisas.BuildConfig
import com.codeonyx.codivisas.data.ApiConfig
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

object NetworkModule {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Volatile
    private var httpCache: Cache? = null

    fun init(context: Context) {
        if (httpCache != null) return
        synchronized(this) {
            if (httpCache == null) {
                httpCache = Cache(context.cacheDir.resolve("http_cache"), ApiConfig.HTTP_DISK_CACHE_BYTES)
            }
        }
    }

    private fun baseClientBuilder(): OkHttpClient.Builder =
        OkHttpClient.Builder()
            .connectTimeout(ApiConfig.HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(ApiConfig.HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(ApiConfig.HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .apply {
                httpCache?.let { cache(it) }
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                        }
                    )
                }
            }

    private val okHttpClient: OkHttpClient by lazy {
        baseClientBuilder()
            .addInterceptor { chain ->
                val force = NetworkPolicy.isForceFresh
                val builder = chain.request().newBuilder()
                    .header("User-Agent", "Codivisas/1.0 Android")
                    .header("Accept", "application/json")
                if (force) {
                    builder.header("Cache-Control", "no-cache")
                }
                chain.proceed(builder.build())
            }
            .build()
    }

    /** Binance suele rechazar clientes sin headers de navegador. */
    private val binanceOkHttpClient: OkHttpClient by lazy {
        baseClientBuilder()
            .addInterceptor { chain ->
                val builder = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .header("clienttype", "android")
                    .header("lang", "es")
                if (NetworkPolicy.isForceFresh) {
                    builder.header("Cache-Control", "no-cache")
                }
                chain.proceed(builder.build())
            }
            .build()
    }

    val bcvTodayApi: BcvTodayApi by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.BCV_RATE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(BcvTodayApi::class.java)
    }

    val openErApi: OpenErApi by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.WORLD_FX_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenErApi::class.java)
    }

    val binanceP2pApi: BinanceP2pApi by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.BINANCE_P2P_URL)
            .client(binanceOkHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(BinanceP2pApi::class.java)
    }

    val dolarApi: DolarApi by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.DOLAR_API_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(DolarApi::class.java)
    }
}