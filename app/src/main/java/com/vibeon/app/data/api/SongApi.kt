package com.vibeon.app.data.api

import com.vibeon.app.data.model.Song
import com.vibeon.app.data.model.SongsPage
import retrofit2.http.GET
import retrofit2.http.Query

interface SongApi {
    @GET("api/songs")
    suspend fun getSongs(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50,
        @Query("q") query: String? = null
    ): SongsPage

    @GET("api/songs")
    suspend fun searchSongs(
        @Query("q") query: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): SongsPage
}
