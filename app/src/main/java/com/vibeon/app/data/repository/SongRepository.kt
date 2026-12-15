package com.vibeon.app.data.repository

import com.vibeon.app.data.api.SongApi
import com.vibeon.app.data.model.Song
import java.net.URI

class SongRepository(
    private val api: SongApi,
    private val apiBaseUrl: String
) {
    suspend fun loadSongs(
        page: Int = 1,
        limit: Int = 50,
        query: String? = null,
        genre: String? = null
    ): List<Song> =
        api.getSongs(page, limit, query, genre).items.map(::resolveMediaUrls)

    suspend fun search(query: String, page: Int = 1, limit: Int = 50): List<Song> =
        api.searchSongs(query = query, page = page, limit = limit).items.map(::resolveMediaUrls)

    private fun resolveMediaUrls(song: Song): Song =
        song.copy(
            title = cleanMetadata(song.title),
            artist = cleanMetadata(song.artist),
            album = cleanMetadata(song.album),
            audioUrl = resolveUrl(song.audioUrl ?: song.playbackUrl),
            coverImageUrl = resolveUrl(song.coverImageUrl ?: song.coverUrl)
        )

    private fun resolveUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            val uri = URI(url)
            if (uri.isAbsolute) {
                url
            } else {
                URI(apiBaseUrl).resolve(url).toString()
            }
        } catch (e: Exception) {
            url
        }
    }
}

internal fun cleanMetadata(value: String): String =
    value
        .replace(
            Regex("""\s*(?:-|–|—|\|)\s*[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+(?:/[^\s]*)?\s*$""", RegexOption.IGNORE_CASE),
            ""
        )
        .replace(Regex("""(?i)\b(?:masstamilan|tamilrockers|isasaimini|kuttyweb)\.com\b"""), "")
        .trim()
