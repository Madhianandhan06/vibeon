package com.vibeon.app.data.local

import android.content.Context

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

    companion object {
        private const val KEY_FAVORITES = "favorite_song_ids"
        private const val LIBRARY_PREFIX = "library:"
    }
}
