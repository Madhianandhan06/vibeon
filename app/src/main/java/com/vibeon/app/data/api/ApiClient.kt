package com.vibeon.app.data.api

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.vibeon.app.BuildConfig
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val dispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 12
    }

    private val connectionPool = ConnectionPool(8, 5, TimeUnit.MINUTES)

    private fun createHttpClient(readTimeoutSeconds: Long): OkHttpClient =
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(connectionPool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

    val httpClient: OkHttpClient = createHttpClient(20)
    val streamingHttpClient: OkHttpClient = createHttpClient(5 * 60)

    val songApi: SongApi = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(SongApi::class.java)
}
