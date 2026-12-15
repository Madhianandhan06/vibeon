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

    fun playQueue(controller: MediaController, songs: List<Song>) {
        if (songs.isEmpty()) {
            return
        }

        val items = songs.map(::toMediaItem)
        controller.setMediaItems(items, true)
        controller.prepare()
        controller.play()
    }

    fun release() {
        released = true
        MediaController.releaseFuture(controllerFuture)
    }

    private fun toMediaItem(song: Song): MediaItem =
        MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(requireNotNull(song.audioUrl) { "Song ${song.id} is missing an audio URL" })
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setGenre(song.genre)
                    .setArtworkUri(android.net.Uri.parse(requireNotNull(song.coverImageUrl)))
                    .build()
            )
            .build()
}
