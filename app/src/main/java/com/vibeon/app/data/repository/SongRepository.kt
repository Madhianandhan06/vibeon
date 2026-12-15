package com.vibeon.app.data.repository

import com.vibeon.app.data.api.SongApi
import com.vibeon.app.data.model.Song
import java.net.URI

class SongRepository(
    private val api: SongApi,
    private val apiBaseUrl: String
) {
    suspend fun loadSongs(page: Int = 1, limit: Int = 50): List<Song> =
        api.getSongs(page = page, limit = limit).items.map(::resolveMediaUrls)

    suspend fun search(query: String, page: Int = 1, limit: Int = 50): List<Song> =
        api.searchSongs(query = query, page = page, limit = limit).items.map(::resolveMediaUrls)

    private fun resolveMediaUrls(song: Song): Song =
        song.copy(
            audioUrl = resolveUrl(song.audioUrl ?: song.playbackUrl),
            coverImageUrl = resolveUrl(song.coverImageUrl ?: song.coverUrl)
        )

    private fun resolveUrl(url: String?): String {
        require(!url.isNullOrBlank()) { "Song is missing a media URL" }
        return URI(apiBaseUrl).resolve(url).toString()
    }
}
