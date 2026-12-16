package com.vibeon.app.data.local

import android.content.Context
import com.vibeon.app.playback.AudioMode

class FavoritesStore(context: Context) {
    private val preferences = context.getSharedPreferences("vibeon", Context.MODE_PRIVATE)

    fun ids(): Set<String> =
        preferences.getStringSet(KEY_FAVORITES, emptySet()).orEmpty().toSet()

    fun toggle(id: String): Set<String> {
        val updated = ids().toMutableSet()
        if (!updated.add(id)) {
            updated.remove(id)
        }
        preferences.edit().putStringSet(KEY_FAVORITES, updated).apply()
        return updated
    }

    fun libraries(): Map<String, Set<String>> =
        preferences.all
            .filterKeys { it.startsWith(LIBRARY_PREFIX) }
            .mapValues { (_, value) ->
                (value as? Set<*>)?.filterIsInstance<String>()?.toSet().orEmpty()
            }
            .mapKeys { (key, _) -> key.removePrefix(LIBRARY_PREFIX) }

    fun createLibrary(name: String): Map<String, Set<String>> {
        val updated = libraries().toMutableMap()
        updated.putIfAbsent(name, emptySet())
        preferences.edit()
            .putStringSet("$LIBRARY_PREFIX$name", updated.getValue(name))
            .apply()
        return updated
    }

    fun toggleLibrarySong(library: String, songId: String): Map<String, Set<String>> {
        val updated = libraries().toMutableMap()
        val ids = updated.getOrDefault(library, emptySet()).toMutableSet()
        if (!ids.add(songId)) ids.remove(songId)
        updated[library] = ids
        preferences.edit().putStringSet("$LIBRARY_PREFIX$library", ids).apply()
        return updated
    }

    fun playbackState(): PlaybackState =
        PlaybackState(
            songId = preferences.getString(KEY_PLAYBACK_SONG_ID, null),
            title = preferences.getString(KEY_PLAYBACK_TITLE, null).orEmpty(),
            artist = preferences.getString(KEY_PLAYBACK_ARTIST, null).orEmpty(),
            coverUrl = preferences.getString(KEY_PLAYBACK_COVER_URL, null).orEmpty(),
            positionMs = preferences.getLong(KEY_PLAYBACK_POSITION, 0L),
            shuffleEnabled = preferences.getBoolean(KEY_SHUFFLE_ENABLED, false),
            repeatMode = preferences.getInt(KEY_REPEAT_MODE, 0)
        )

    fun audioMode(): AudioMode =
        AudioMode.entries.firstOrNull {
            it.name == preferences.getString(KEY_AUDIO_MODE, AudioMode.Normal.name)
        } ?: AudioMode.Normal

    fun saveAudioMode(mode: AudioMode) {
        preferences.edit().putString(KEY_AUDIO_MODE, mode.name).apply()
    }

    fun savePlaybackState(
        songId: String?,
        title: String,
        artist: String,
        coverUrl: String,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ) {
        preferences.edit()
            .putString(KEY_PLAYBACK_SONG_ID, songId)
            .putString(KEY_PLAYBACK_TITLE, title)
            .putString(KEY_PLAYBACK_ARTIST, artist)
            .putString(KEY_PLAYBACK_COVER_URL, coverUrl)
            .putLong(KEY_PLAYBACK_POSITION, positionMs)
            .putBoolean(KEY_SHUFFLE_ENABLED, shuffleEnabled)
            .putInt(KEY_REPEAT_MODE, repeatMode)
            .apply()
    }

    companion object {
        private const val KEY_FAVORITES = "favorite_song_ids"
        private const val LIBRARY_PREFIX = "library:"
        private const val KEY_PLAYBACK_SONG_ID = "playback_song_id"
        private const val KEY_PLAYBACK_TITLE = "playback_title"
        private const val KEY_PLAYBACK_ARTIST = "playback_artist"
        private const val KEY_PLAYBACK_COVER_URL = "playback_cover_url"
        private const val KEY_PLAYBACK_POSITION = "playback_position"
        private const val KEY_SHUFFLE_ENABLED = "playback_shuffle"
        private const val KEY_REPEAT_MODE = "playback_repeat"
        private const val KEY_AUDIO_MODE = "playback_audio_mode"
    }
}

data class PlaybackState(
    val songId: String?,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int
)
