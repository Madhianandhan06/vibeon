package com.vibeon.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.vibeon.app.data.api.ApiClient
import com.vibeon.app.data.repository.SongRepository
import com.vibeon.app.playback.PlayerController
import com.vibeon.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlayerUiState(
    val isLoaded: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = ""
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SongRepository(ApiClient.songApi, BuildConfig.API_BASE_URL)
    private val playerController = PlayerController(application)
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var controller: MediaController? = null
    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
        }

        override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
            _uiState.value = _uiState.value.copy(
                title = mediaMetadata.title?.toString().orEmpty(),
                artist = mediaMetadata.artist?.toString().orEmpty()
            )
        }
    }

    init {
        playerController.bind(
            onReady = { readyController ->
                controller = readyController
                readyController.addListener(playerListener)
                loadAndPlay()
            },
            onError = { error ->
                _error.value = error.message ?: "Unable to connect to the player"
            }
        )
    }

    fun retry() {
        loadAndPlay()
    }

    fun togglePlayback() {
        controller?.let {
            if (it.isPlaying) {
                it.pause()
            } else {
                it.play()
            }
        }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    private fun loadAndPlay() {
        viewModelScope.launch {
            try {
                val songs = repository.loadSongs()
                val readyController = controller
                    ?: throw IllegalStateException("Player is not ready")
                playerController.playQueue(readyController, songs)
                _uiState.value = _uiState.value.copy(isLoaded = true)
                _error.value = null
            } catch (error: Throwable) {
                _error.value = error.message ?: "Unable to load songs"
            }
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        playerController.release()
        super.onCleared()
    }
}
