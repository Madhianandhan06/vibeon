package com.vibeon.app.data.repository

import android.content.Context
import com.squareup.moshi.Types
import com.vibeon.app.data.api.ApiClient
import com.vibeon.app.data.api.SongApi
import com.vibeon.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI

class SongRepository(
    private val api: SongApi,
    private val apiBaseUrl: String,
    context: Context? = null
) {
    private val cacheFile: File? = context?.filesDir?.let { File(it, "songs_cache.json") }
    private val songListAdapter by lazy {
        val listType = Types.newParameterizedType(List::class.java, Song::class.java)
        ApiClient.moshi.adapter<List<Song>>(listType)
    }

    suspend fun loadCachedSongs(): List<Song> = withContext(Dispatchers.IO) {
        val file = cacheFile ?: return@withContext emptyList()
        if (!file.exists()) return@withContext emptyList()
        try {
            songListAdapter.fromJson(file.readText()).orEmpty().map(::resolveMediaUrls)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveCachedSongs(songs: List<Song>) = withContext(Dispatchers.IO) {
        val file = cacheFile ?: return@withContext
        try {
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(songListAdapter.toJson(songs))
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText())
                temp.delete()
            }
        } catch (_: Exception) {
        }
    }

    suspend fun loadSongs(
        page: Int = 1,
        limit: Int = 100,
        query: String? = null,
        genre: String? = null
    ): List<Song> = withContext(Dispatchers.IO) {
        val firstPage = api.getSongs(page, limit, query, genre)
        val totalPages = firstPage.pagination.totalPages.coerceAtLeast(page)
        val remaining = if (totalPages > page) {
            coroutineScope {
                ((page + 1)..totalPages).map { nextPage ->
                    async { api.getSongs(nextPage, limit, query, genre).items }
                }.awaitAll().flatten()
            }
        } else {
            emptyList()
        }
        (firstPage.items + remaining).map(::resolveMediaUrls)
    }

    suspend fun search(query: String, page: Int = 1, limit: Int = 50): List<Song> =
        withContext(Dispatchers.IO) {
            api.searchSongs(query = query, page = page, limit = limit).items.map(::resolveMediaUrls)
        }

    private fun resolveMediaUrls(song: Song): Song =
        song.copy(
            title = cleanMetadata(song.title),
            artist = cleanMetadata(song.artist),
            album = cleanMetadata(song.album),
            audioUrl = resolveUrl(
                song.playback64Url ?: "/api/songs/${song.id}/stream/64"
            ),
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

private val TRAILING_SITE_TAG_REGEX = Regex(
    """\s*(?:-|–|—|\|)\s*[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+(?:/[^\s]*)?\s*$""",
    RegexOption.IGNORE_CASE
)
private val KNOWN_SITE_DOMAIN_REGEX = Regex(
    """(?i)\b(?:masstamilan|tamilrockers|isasaimini|kuttyweb)\.com\b"""
)

internal fun cleanMetadata(value: String): String =
    value
        .replace(TRAILING_SITE_TAG_REGEX, "")
        .replace(KNOWN_SITE_DOMAIN_REGEX, "")
        .trim()
