package com.vibeon.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.vibeon.app.BuildConfig
import com.vibeon.app.data.api.ApiClient
import com.vibeon.app.data.local.FavoritesStore
import com.vibeon.app.data.model.Song
import com.vibeon.app.data.repository.SongRepository
import com.vibeon.app.data.repository.cleanMetadata
import com.vibeon.app.playback.AudioCache
import com.vibeon.app.playback.AudioMode
import com.vibeon.app.playback.AudioModeEngine
import com.vibeon.app.playback.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AppScreen { Home, Search, Favorites, Library }

enum class RepeatMode { Off, All, One }

enum class SearchSort { Relevance, Title, Artist, Duration }

data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

data class PlayerUiState(
    val isLoading: Boolean = true,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val coverUrl: String = "",
    val currentSongId: String? = null,
    val songs: List<Song> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val genres: List<String> = listOf("All"),
    val catalogSongs: List<Song> = emptyList(),
    val featuredSong: Song? = null,
    val selectedGenre: String = "All",
    val searchGenre: String = "All",
    val searchSort: SearchSort = SearchSort.Relevance,
    val query: String = "",
    val selectedScreen: AppScreen = AppScreen.Home,
    val nowPlayingOpen: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val audioMode: AudioMode = AudioMode.Normal,
    val sleepTimerRemainingMs: Long? = null,
    val libraries: Map<String, Set<String>> = emptyMap(),
    val selectedLibrary: String? = null,
    val error: String? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SongRepository(ApiClient.songApi, BuildConfig.API_BASE_URL, application)
    private val favoritesStore = FavoritesStore(application)
    private val playerController = PlayerController(application)
    private val savedPlayback = favoritesStore.playbackState()
    private val _uiState = MutableStateFlow(
        PlayerUiState(
            favoriteIds = favoritesStore.ids(),
            libraries = favoritesStore.libraries(),
            title = cleanMetadata(savedPlayback.title),
            artist = cleanMetadata(savedPlayback.artist),
            coverUrl = savedPlayback.coverUrl,
            currentSongId = savedPlayback.songId,
            shuffleEnabled = savedPlayback.shuffleEnabled,
            repeatMode = when (savedPlayback.repeatMode) {
                Player.REPEAT_MODE_ONE -> RepeatMode.One
                Player.REPEAT_MODE_ALL -> RepeatMode.All
                else -> RepeatMode.Off
            },
            audioMode = favoritesStore.audioMode()
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _progressState = MutableStateFlow(
        PlaybackProgress(positionMs = savedPlayback.positionMs)
    )
    val progressState: StateFlow<PlaybackProgress> = _progressState.asStateFlow()

    private var controller: MediaController? = null
    private var lastPersistedPositionMs = savedPlayback.positionMs
    private var sleepTimerJob: Job? = null
    private var prefetchJob: Job? = null
    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
            savePlaybackState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val mediaId = mediaItem?.mediaId ?: return
            _uiState.value = _uiState.value.copy(currentSongId = mediaId)
            prefetchNextTrack(mediaId)
        }

        override fun onMediaMetadataChanged(metadata: androidx.media3.common.MediaMetadata) {
            _uiState.value = _uiState.value.copy(
                title = metadata.title?.toString().orEmpty(),
                artist = metadata.artist?.toString().orEmpty(),
                coverUrl = metadata.artworkUri?.toString().orEmpty(),
                currentSongId = controller?.currentMediaItem?.mediaId ?: _uiState.value.currentSongId
            )
            savePlaybackState()
        }
    }

    init {
        // Fetch cached + remote songs immediately in parallel with MediaController binding.
        loadSongs()
        playerController.bind(
            onReady = { readyController ->
                controller = readyController
                readyController.addListener(playerListener)
                readyController.shuffleModeEnabled = savedPlayback.shuffleEnabled
                readyController.repeatMode = savedPlayback.repeatMode
                syncControllerState(readyController)
                val currentCatalog = _uiState.value.catalogSongs
                if (currentCatalog.isNotEmpty()) {
                    val savedIndex = currentCatalog.indexOfFirst { it.id == savedPlayback.songId }
                    playerController.playQueue(
                        readyController,
                        currentCatalog,
                        startIndex = savedIndex.coerceAtLeast(0),
                        startPositionMs = savedPlayback.positionMs
                    )
                }
                startProgressUpdates()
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
        applyLocalFilters()
    }

    fun setQuery(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
        applyLocalFilters()
    }

    fun selectGenre(genre: String) {
        _uiState.value = _uiState.value.copy(selectedGenre = genre)
        applyLocalFilters()
    }

    fun selectSearchGenre(genre: String) {
        _uiState.value = _uiState.value.copy(searchGenre = genre)
        applyLocalFilters()
    }

    fun selectSearchSort(sort: SearchSort) {
        _uiState.value = _uiState.value.copy(searchSort = sort)
        applyLocalFilters()
    }

    fun toggleFavorite(song: Song) {
        val favorites = favoritesStore.toggle(song.id)
        _uiState.value = _uiState.value.copy(favoriteIds = favorites)
    }

    fun setAudioMode(mode: AudioMode) {
        val selectedMode = if (_uiState.value.audioMode == mode) AudioMode.Normal else mode
        favoritesStore.saveAudioMode(selectedMode)
        AudioModeEngine.setMode(selectedMode)
        _uiState.value = _uiState.value.copy(audioMode = selectedMode)
    }

    fun play(song: Song) {
        val songs = _uiState.value.catalogSongs
        val index = songs.indexOfFirst { it.id == song.id }
        val readyController = controller ?: return
        if (index >= 0) {
            _uiState.value = _uiState.value.copy(
                title = song.title,
                artist = song.artist,
                coverUrl = song.coverImageUrl.orEmpty(),
                currentSongId = song.id,
                nowPlayingOpen = true
            )
            if (readyController.mediaItemCount == 0) {
                playerController.playQueue(
                    readyController,
                    songs,
                    startIndex = index,
                    playImmediately = true
                )
            } else {
                playerController.playAt(readyController, index)
            }
            prefetchNextTrack(song.id)
        }
    }

    fun togglePlayback() {
        controller?.let {
            val shouldPlay = !it.isPlaying
            _uiState.value = _uiState.value.copy(isPlaying = shouldPlay)
            if (shouldPlay) it.play() else it.pause()
            savePlaybackState()
        }
    }

    fun openNowPlaying(open: Boolean) {
        _uiState.value = _uiState.value.copy(nowPlayingOpen = open)
        if (open) {
            controller?.let {
                _progressState.value = PlaybackProgress(
                    positionMs = it.currentPosition.coerceAtLeast(0L),
                    durationMs = it.duration.takeIf { duration -> duration > 0L } ?: 0L
                )
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        controller?.seekTo(target)
        _progressState.value = _progressState.value.copy(positionMs = target)
        savePlaybackState()
    }

    fun seekBy(deltaMs: Long) {
        val duration = _progressState.value.durationMs.coerceAtLeast(0L)
        val target = ((controller?.currentPosition ?: _progressState.value.positionMs) + deltaMs)
            .coerceIn(0L, duration)
        controller?.seekTo(target)
        _progressState.value = _progressState.value.copy(positionMs = target)
        savePlaybackState()
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null) {
            _uiState.value = _uiState.value.copy(sleepTimerRemainingMs = null)
            return
        }

        val endAt = System.currentTimeMillis() + minutes * 60_000L
        sleepTimerJob = viewModelScope.launch {
            while (isActive) {
                val remaining = (endAt - System.currentTimeMillis()).coerceAtLeast(0L)
                _uiState.value = _uiState.value.copy(sleepTimerRemainingMs = remaining)
                if (remaining == 0L) {
                    controller?.pause()
                    _uiState.value = _uiState.value.copy(sleepTimerRemainingMs = null)
                    break
                }
                delay(1_000)
            }
        }
    }

    fun toggleShuffle() {
        val enabled = !_uiState.value.shuffleEnabled
        _uiState.value = _uiState.value.copy(shuffleEnabled = enabled)
        controller?.let {
            playerController.setShuffle(it, _uiState.value.catalogSongs, enabled)
        }
        savePlaybackState()
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.Off -> RepeatMode.All
            RepeatMode.All -> RepeatMode.One
            RepeatMode.One -> RepeatMode.Off
        }
        controller?.repeatMode = when (next) {
            RepeatMode.Off -> Player.REPEAT_MODE_OFF
            RepeatMode.All -> Player.REPEAT_MODE_ALL
            RepeatMode.One -> Player.REPEAT_MODE_ONE
        }
        _uiState.value = _uiState.value.copy(repeatMode = next)
        savePlaybackState()
    }

    fun createLibrary(name: String) {
        val normalized = name.trim()
        if (normalized.isBlank()) return
        val libraries = favoritesStore.createLibrary(normalized)
        _uiState.value = _uiState.value.copy(
            libraries = libraries,
            selectedLibrary = normalized
        )
    }

    fun selectLibrary(name: String?) {
        _uiState.value = _uiState.value.copy(selectedLibrary = name)
    }

    fun toggleLibrarySong(library: String, song: Song) {
        val libraries = favoritesStore.toggleLibrarySong(library, song.id)
        _uiState.value = _uiState.value.copy(libraries = libraries)
    }

    fun next() {
        controller?.seekToNextMediaItem()
        syncControllerState(controller)
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
        syncControllerState(controller)
    }

    fun retry() {
        loadSongs()
    }

    private fun loadSongs() {
        viewModelScope.launch {
            val cachedSongs = repository.loadCachedSongs()
            if (cachedSongs.isNotEmpty() && _uiState.value.catalogSongs.isEmpty()) {
                applyLoadedSongs(cachedSongs)
            } else if (_uiState.value.catalogSongs.isEmpty()) {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            }

            try {
                val songs = repository.loadSongs()
                if (songs != _uiState.value.catalogSongs || _uiState.value.isLoading) {
                    applyLoadedSongs(songs)
                    repository.saveCachedSongs(songs)
                }
            } catch (error: Throwable) {
                if (_uiState.value.catalogSongs.isEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = error.message ?: "Unable to load songs"
                    )
                }
            }
        }
    }

    private fun applyLoadedSongs(songs: List<Song>) {
        val readyController = controller
        if (readyController != null) {
            val savedIndex = songs.indexOfFirst { it.id == savedPlayback.songId }
            playerController.playQueue(
                readyController,
                songs,
                startIndex = savedIndex.coerceAtLeast(0),
                startPositionMs = savedPlayback.positionMs
            )
        }
        val existingFeaturedId = _uiState.value.featuredSong?.id
        val featured = songs.firstOrNull { it.id == existingFeaturedId } ?: songs.randomOrNull()
        val genres = (listOf("All") + songs.map { it.genre }.distinct()).sorted()
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            error = null,
            catalogSongs = songs,
            featuredSong = featured,
            genres = genres
        )
        applyLocalFilters()

        val activeId = readyController?.currentMediaItem?.mediaId ?: featured?.id
        if (activeId != null) {
            prefetchNextTrack(activeId)
        }
    }

    private fun prefetchNextTrack(currentSongId: String) {
        val catalog = _uiState.value.catalogSongs
        if (catalog.isEmpty()) return
        val currentIndex = catalog.indexOfFirst { it.id == currentSongId }
        val nextSong = if (currentIndex >= 0) {
            catalog[(currentIndex + 1) % catalog.size]
        } else {
            catalog.first()
        }
        val url = nextSong.audioUrl ?: return
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            AudioCache.prefetch(getApplication(), url)
        }
    }

    private fun applyLocalFilters() {
        val state = _uiState.value
        val query = state.query.trim()
        val filtered = state.catalogSongs
            .asSequence()
            .filter {
                state.selectedScreen != AppScreen.Home ||
                    state.selectedGenre == "All" ||
                    it.genre == state.selectedGenre
            }
            .filter {
                state.selectedScreen != AppScreen.Search ||
                    state.searchGenre == "All" ||
                    it.genre == state.searchGenre
            }
            .filter {
                state.selectedScreen != AppScreen.Search ||
                    query.isBlank() ||
                    "${it.title} ${it.artist} ${it.album} ${it.genre}"
                        .contains(query, ignoreCase = true)
            }
            .let { sequence ->
                when (state.searchSort) {
                    SearchSort.Relevance -> sequence
                    SearchSort.Title -> sequence.sortedBy { it.title.lowercase() }
                    SearchSort.Artist -> sequence.sortedBy { it.artist.lowercase() }
                    SearchSort.Duration -> sequence.sortedByDescending { it.duration }
                }
            }
            .toList()

        _uiState.value = state.copy(songs = filtered)
    }

    private fun startProgressUpdates() {
        viewModelScope.launch {
            while (isActive) {
                val activeController = controller
                if (activeController != null) {
                    val isPlaying = activeController.isPlaying
                    if (isPlaying || _uiState.value.nowPlayingOpen) {
                        val pos = activeController.currentPosition.coerceAtLeast(0L)
                        val dur = activeController.duration.takeIf { duration -> duration > 0L } ?: 0L
                        val prev = _progressState.value
                        if (pos != prev.positionMs || dur != prev.durationMs) {
                            _progressState.value = PlaybackProgress(positionMs = pos, durationMs = dur)
                        }
                        if (isPlaying && kotlin.math.abs(pos - lastPersistedPositionMs) >= 5_000L) {
                            lastPersistedPositionMs = pos
                            savePlaybackState()
                        }
                    }
                    delay(if (isPlaying) 250L else 500L)
                } else {
                    delay(250L)
                }
            }
        }
    }

    private fun syncControllerState(controller: MediaController?) {
        controller ?: return
        val metadata = controller.mediaMetadata
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it > 0L } ?: _progressState.value.durationMs
        _progressState.value = PlaybackProgress(positionMs = pos, durationMs = dur)
        _uiState.value = _uiState.value.copy(
            isPlaying = controller.isPlaying,
            title = metadata.title?.toString().orEmpty().ifBlank { _uiState.value.title },
            artist = metadata.artist?.toString().orEmpty().ifBlank { _uiState.value.artist },
            coverUrl = metadata.artworkUri?.toString().orEmpty().ifBlank { _uiState.value.coverUrl },
            currentSongId = controller.currentMediaItem?.mediaId ?: _uiState.value.currentSongId,
            shuffleEnabled = controller.shuffleModeEnabled,
            repeatMode = when (controller.repeatMode) {
                Player.REPEAT_MODE_ONE -> RepeatMode.One
                Player.REPEAT_MODE_ALL -> RepeatMode.All
                else -> RepeatMode.Off
            }
        )
    }

    private fun savePlaybackState() {
        val state = _uiState.value
        favoritesStore.savePlaybackState(
            songId = controller?.currentMediaItem?.mediaId,
            title = state.title,
            artist = state.artist,
            coverUrl = state.coverUrl,
            positionMs = _progressState.value.positionMs,
            shuffleEnabled = state.shuffleEnabled,
            repeatMode = when (state.repeatMode) {
                RepeatMode.One -> Player.REPEAT_MODE_ONE
                RepeatMode.All -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
        )
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        prefetchJob?.cancel()
        controller?.removeListener(playerListener)
        playerController.release()
        super.onCleared()
    }
}
