package com.vibeon.app.ui

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vibeon.app.data.api.ApiClient
import com.vibeon.app.data.api.LoginRequest
import com.vibeon.app.data.local.FavoritesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

data class AdminUiState(
    val isLoggedIn: Boolean = false,
    val isBusy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val audioName: String = "",
    val coverName: String = ""
)

class AdminViewModel(application: Application) : AndroidViewModel(application) {
    private val store = FavoritesStore(application)
    private val _uiState = MutableStateFlow(
        AdminUiState(isLoggedIn = !store.token().isNullOrBlank())
    )
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    private var audioUri: Uri? = null
    private var coverUri: Uri? = null

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, error = null)
            try {
                val response = ApiClient.authApi.login(LoginRequest(email, password))
                store.saveToken(response.token)
                ApiClient.setAuthToken(response.token)
                _uiState.value = _uiState.value.copy(
                    isBusy = false,
                    isLoggedIn = true,
                    message = "Admin signed in"
                )
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isBusy = false,
                    error = error.message ?: "Login failed"
                )
            }
        }
    }

    fun logout() {
        store.saveToken(null)
        ApiClient.setAuthToken(null)
        _uiState.value = AdminUiState()
    }

    fun selectAudio(uri: Uri?) {
        audioUri = uri
        _uiState.value = _uiState.value.copy(audioName = uri?.let(::fileName).orEmpty())
    }

    fun selectCover(uri: Uri?) {
        coverUri = uri
        _uiState.value = _uiState.value.copy(coverName = uri?.let(::fileName).orEmpty())
    }

    fun upload(
        title: String,
        artist: String,
        album: String,
        genre: String,
        onUploaded: () -> Unit
    ) {
        val audio = audioUri
        val cover = coverUri
        if (audio == null || cover == null) {
            _uiState.value = _uiState.value.copy(error = "Select audio and cover files")
            return
        }
        if (title.isBlank() || artist.isBlank() || album.isBlank() || genre.isBlank()) {
            _uiState.value = _uiState.value.copy(error = "Complete all song details")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, error = null)
            try {
                val duration = durationFor(audio)
                val audioFile = copyUri(audio, "audio")
                val coverFile = copyUri(cover, "cover")
                val audioPart = MultipartBody.Part.createFormData(
                    "audio",
                    audioFile.name,
                    audioFile.asRequestBody(contentType(audio).toMediaType())
                )
                val coverPart = MultipartBody.Part.createFormData(
                    "cover",
                    coverFile.name,
                    coverFile.asRequestBody(contentType(cover).toMediaType())
                )
                val textType = "text/plain".toMediaType()
                ApiClient.songApi.uploadSong(
                    title.toRequestBody(textType),
                    artist.toRequestBody(textType),
                    album.toRequestBody(textType),
                    genre.toRequestBody(textType),
                    duration.toString().toRequestBody(textType),
                    audioPart,
                    coverPart
                )
                audioFile.delete()
                coverFile.delete()
                _uiState.value = _uiState.value.copy(
                    isBusy = false,
                    message = "Song uploaded successfully",
                    audioName = "",
                    coverName = ""
                )
                audioUri = null
                coverUri = null
                onUploaded()
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isBusy = false,
                    error = error.message ?: "Upload failed"
                )
            }
        }
    }

    private fun fileName(uri: Uri): String =
        getApplication<Application>().contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else uri.lastPathSegment
        }.orEmpty()

    private fun contentType(uri: Uri): String =
        getApplication<Application>().contentResolver.getType(uri) ?: "application/octet-stream"

    private suspend fun durationFor(uri: Uri): Double =
        withContext(Dispatchers.IO) {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(getApplication(), uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.div(1000.0)
                    ?: 0.0
            }
        }

    private suspend fun copyUri(uri: Uri, prefix: String): File =
        withContext(Dispatchers.IO) {
            val file = File.createTempFile(prefix, ".upload", getApplication<Application>().cacheDir)
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use(input::copyTo)
            } ?: throw IllegalArgumentException("Cannot read selected file")
            file
        }
}
