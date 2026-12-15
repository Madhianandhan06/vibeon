package com.vibeon.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.vibeon.app.BuildConfig
import com.vibeon.app.data.api.ApiClient
import com.vibeon.app.data.local.FavoritesStore
import com.vibeon.app.data.model.Song
import com.vibeon.app.data.repository.SongRepository
import com.vibeon.app.playback.PlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class AppScreen { Home, Search, Favorites, Admin }

data class PlayerUiState(
    val isLoading: Boolean = true,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val coverUrl: String = "",
    val songs: List<Song> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val genres: List<String> = listOf("All"),
    val catalogSongs: List<Song> = emptyList(),
    val selectedGenre: String = "All",
    val query: String = "",
    val selectedScreen: AppScreen = AppScreen.Home,
    val error: String? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SongRepository(ApiClient.songApi, BuildConfig.API_BASE_URL)
    private val favoritesStore = FavoritesStore(application)
    private val playerController = PlayerController(application)
    private val _uiState = MutableStateFlow(
        PlayerUiState(favoriteIds = favoritesStore.ids())
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var controller: MediaController? = null
    private var searchJob: Job? = null
    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
        }

        override fun onMediaMetadataChanged(metadata: androidx.media3.common.MediaMetadata) {
            _uiState.value = _uiState.value.copy(
                title = metadata.title?.toString().orEmpty(),
                artist = metadata.artist?.toString().orEmpty(),
                coverUrl = metadata.artworkUri?.toString().orEmpty()
            )
        }
    }

    init {
        ApiClient.setAuthToken(favoritesStore.token())
        playerController.bind(
            onReady = { readyController ->
                controller = readyController
                readyController.addListener(playerListener)
                loadSongs()
            },
            onError = { error ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.message ?: "Unable to connect to the player"
                )
            }
        )
    }

    fun selectScreen(screen: AppScreen) {
        _uiState.value = _uiState.value.copy(selectedScreen = screen)
    }

    fun setQuery(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            loadSongs()
        }
    }

    fun selectGenre(genre: String) {
        _uiState.value = _uiState.value.copy(selectedGenre = genre)
        loadSongs()
    }

    fun toggleFavorite(song: Song) {
        val favorites = favoritesStore.toggle(song.id)
        _uiState.value = _uiState.value.copy(favoriteIds = favorites)
    }

    fun play(song: Song) {
        val songs = _uiState.value.songs
        val index = songs.indexOfFirst { it.id == song.id }
        val readyController = controller ?: return
        if (index >= 0) {
            _uiState.value = _uiState.value.copy(
                title = song.title,
                artist = song.artist,
                coverUrl = song.coverImageUrl.orEmpty()
            )
            playerController.playAt(readyController, index)
        }
    }

    fun togglePlayback() {
        controller?.let {
            if (it.isPlaying) it.pause() else it.play()
        }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    fun retry() {
        loadSongs()
    }

    fun refreshAfterAdminChange() {
        loadSongs()
    }

    private fun loadSongs() {
        viewModelScope.launch {
            val state = _uiState.value
            _uiState.value = state.copy(isLoading = true, error = null)
            try {
                val songs = repository.loadSongs(
                    query = state.query.trim().ifBlank { null },
                    genre = state.selectedGenre
                )
                val readyController = controller
                if (readyController != null) {
                    playerController.playQueue(readyController, songs)
                }
                val genres = (listOf("All") + songs.map { it.genre }.distinct()).sorted()
                val currentCatalog = state.catalogSongs
                val catalogSongs = if (state.query.isBlank() && state.selectedGenre == "All") {
                    songs
                } else if (currentCatalog.isEmpty()) {
                    songs
                } else {
                    currentCatalog
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    songs = songs,
                    catalogSongs = catalogSongs,
                    genres = genres
                )
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.message ?: "Unable to load songs"
                )
            }
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        playerController.release()
        super.onCleared()
    }
}
