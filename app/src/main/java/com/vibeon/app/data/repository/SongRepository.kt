package com.vibeon.app.data.repository

import com.vibeon.app.data.api.SongApi
import com.vibeon.app.data.model.Song

class SongRepository(
    private val api: SongApi
) {
    suspend fun loadSongs(page: Int = 1, limit: Int = 50): List<Song> =
        api.getSongs(page = page, limit = limit).items

    suspend fun search(query: String, page: Int = 1, limit: Int = 50): List<Song> =
        api.searchSongs(query = query, page = page, limit = limit).items
}
