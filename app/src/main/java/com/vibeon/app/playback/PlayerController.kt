package com.vibeon.app.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.vibeon.app.data.model.Song

class PlayerController(context: Context) {
    private var released = false
    private val controllerFuture: ListenableFuture<MediaController> =
        MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        ).buildAsync()

    fun bind(onReady: (MediaController) -> Unit, onError: (Throwable) -> Unit) {
        controllerFuture.addListener(
            {
                try {
                    if (!released) {
                        onReady(controllerFuture.get())
                    }
                } catch (error: Throwable) {
                    if (!released) {
                        onError(error)
                    }
                }
            },
            Runnable::run
        )
    }

    fun playQueue(
        controller: MediaController,
        songs: List<Song>,
        startIndex: Int = 0,
        playImmediately: Boolean = false
    ) {
        if (songs.isEmpty()) {
            return
        }

        val items = songs.map(::toMediaItem)
        val currentItemId = controller.currentMediaItem?.mediaId
        val currentIndex = items.indexOfFirst { it.mediaId == currentItemId }
        val shouldPreservePlayback =
            currentItemId != null &&
                controller.mediaItemCount > 0 &&
                currentIndex >= 0
        val targetIndex =
            if (shouldPreservePlayback) currentIndex
            else startIndex.coerceIn(0, items.lastIndex)
        val targetPosition =
            if (shouldPreservePlayback) controller.currentPosition else 0L
        val wasPlaying = controller.isPlaying

        val currentIds = List(controller.mediaItemCount) { index ->
            controller.getMediaItemAt(index).mediaId
        }
        if (currentIds == items.map { it.mediaId }) {
            return
        }

        controller.setMediaItems(items, targetIndex, targetPosition)
        controller.prepare()
        if (playImmediately || wasPlaying) {
            controller.play()
        }
    }

    fun playAt(controller: MediaController, index: Int) {
        controller.seekToDefaultPosition(index)
        controller.prepare()
        controller.play()
    }

    fun setShuffle(controller: MediaController, enabled: Boolean) {
        controller.shuffleModeEnabled = enabled
    }

    fun setRepeatMode(controller: MediaController, mode: Int) {
        controller.repeatMode = mode
    }

    fun release() {
        released = true
        MediaController.releaseFuture(controllerFuture)
    }

    private fun toMediaItem(song: Song): MediaItem =
        MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(song.audioUrl ?: "")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setGenre(song.genre)
                    .setArtworkUri(
                        song.coverImageUrl?.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) }
                    )
                    .build()
            )
            .build()
}
