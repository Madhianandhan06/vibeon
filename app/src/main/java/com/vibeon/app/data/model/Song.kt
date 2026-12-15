package com.vibeon.app.data.model

import com.squareup.moshi.Json

data class Song(
    @Json(name = "_id") val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Double,
    val coverImageUrl: String,
    val audioUrl: String,
    val genre: String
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
