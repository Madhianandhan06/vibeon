package com.vibeon.app.data.api

import com.vibeon.app.data.model.Song
import com.vibeon.app.data.model.SongsPage
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface SongApi {
    @GET("api/songs")
    suspend fun getSongs(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50,
        @Query("q") query: String? = null,
        @Query("genre") genre: String? = null
    ): SongsPage

    @GET("api/songs")
    suspend fun searchSongs(
        @Query("q") query: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): SongsPage

    @Multipart
    @POST("api/songs")
    suspend fun uploadSong(
        @Part("title") title: RequestBody,
        @Part("artist") artist: RequestBody,
        @Part("album") album: RequestBody,
        @Part("genre") genre: RequestBody,
        @Part("duration") duration: RequestBody,
        @Part audio: MultipartBody.Part,
        @Part cover: MultipartBody.Part
    ): Song

    @DELETE("api/songs/{id}")
    suspend fun deleteSong(@Path("id") id: String)
}
