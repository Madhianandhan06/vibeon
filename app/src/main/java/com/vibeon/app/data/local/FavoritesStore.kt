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

    fun token(): String? = preferences.getString(KEY_TOKEN, null)

    fun saveToken(token: String?) {
        preferences.edit().putString(KEY_TOKEN, token).apply()
        ApiTokenProvider.token = token
    }

    companion object {
        private const val KEY_FAVORITES = "favorite_song_ids"
        private const val KEY_TOKEN = "admin_token"
    }
}

object ApiTokenProvider {
    var token: String? = null
}
