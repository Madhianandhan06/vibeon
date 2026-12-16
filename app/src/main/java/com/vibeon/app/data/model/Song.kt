package com.vibeon.app.data.model

import com.squareup.moshi.Json

data class Song(
    @Json(name = "_id") val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Double,
    val genre: String,
    @Json(name = "coverImageUrl") val coverImageUrl: String? = null,
    @Json(name = "audioUrl") val audioUrl: String? = null,
    @Json(name = "coverUrl") val coverUrl: String? = null,
    @Json(name = "playbackUrl") val playbackUrl: String? = null,
    @Json(name = "playback64Url") val playback64Url: String? = null
)

data class SongsPage(
    val items: List<Song>,
    val pagination: Pagination
)

data class Pagination(
    val page: Int,
    val limit: Int,
    val total: Int,
    val totalPages: Int
)
