package com.nardeban.inventory.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** A track is either bundled in assets/music or imported from the phone. */
data class Track(val title: String, val asset: String?, val file: File?) {
    val key: String get() = asset ?: file!!.path
}

object MusicPlayer {
    private val EXTENSIONS = setOf("mp3", "ogg", "m4a", "wav")
    private var player: MediaPlayer? = null

    var current by mutableStateOf<String?>(null)
        private set

    private fun folder(context: Context) = File(context.filesDir, "music").apply { mkdirs() }

    private fun isAudio(name: String) = name.substringAfterLast('.', "").lowercase() in EXTENSIONS

    fun tracks(context: Context): List<Track> {
        val bundled = context.assets.list("music").orEmpty()
            .filter { isAudio(it) }
            .map { Track(it.substringBeforeLast('.'), "music/$it", null) }
        val added = folder(context).listFiles().orEmpty()
            .filter { isAudio(it.name) }
            .map { Track(it.nameWithoutExtension, null, it) }
        return (bundled + added).sortedBy { it.title.lowercase() }
    }

    fun play(context: Context, track: Track) {
        stop()
        val p = MediaPlayer()
        try {
            if (track.asset != null) {
                context.assets.openFd(track.asset).use {
                    p.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            } else {
                p.setDataSource(track.file!!.path)
            }
            p.isLooping = true
            p.prepare()
            p.start()
            player = p
            current = track.key
        } catch (_: Exception) {
            p.release()
        }
    }

    fun stop() {
        player?.release()
        player = null
        current = null
    }

    fun pause() {
        player?.let { if (it.isPlaying) it.pause() }
    }

    fun resume() {
        player?.start()
    }

    /** Copies a song picked from the phone into the app. Returns false if it could not be added. */
    fun import(context: Context, uri: Uri): Boolean {
        return try {
            val name = context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
                ?.let { File(it).name }
            if (name == null || !isAudio(name)) return false
            val input = context.contentResolver.openInputStream(uri) ?: return false
            input.use { source ->
                File(folder(context), name).outputStream().use { source.copyTo(it) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
