package com.nardeban.inventory.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlin.random.Random

/** A track is either bundled in assets/music or imported from the phone. */
data class Track(val title: String, val asset: String?, val file: File?) {
    val key: String get() = asset ?: file!!.path
}

object MusicPlayer {
    private val EXTENSIONS = setOf("mp3", "ogg", "m4a", "wav")
    private const val PREFS_NAME = "music"
    private const val KEY_SHUFFLE = "shuffle"

    private var player: MediaPlayer? = null
    private var prefsLoaded = false
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private fun requestFocus(context: Context): Boolean {
        val am = audioManager ?: (context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
            .also { audioManager = it }
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    player?.let { if (it.isPlaying) it.pause() }
                }
            }
            .build()
            .also { focusRequest = it }
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
    }

    var current by mutableStateOf<String?>(null)
        private set

    var shuffle by mutableStateOf(false)
        private set

    private fun ensurePrefs(context: Context) {
        if (!prefsLoaded) {
            shuffle = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_SHUFFLE, false)
            prefsLoaded = true
        }
    }

    fun toggleShuffle(context: Context) {
        ensurePrefs(context)
        shuffle = !shuffle
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHUFFLE, shuffle)
            .apply()
    }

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

    fun startAutoPlay(context: Context) {
        if (player != null) return
        val appContext = context.applicationContext
        ensurePrefs(appContext)
        val list = tracks(appContext)
        if (list.isEmpty()) return
        val first = if (shuffle) list[Random.nextInt(list.size)] else list.first()
        play(appContext, first)
    }

    fun play(context: Context, track: Track) {
        val appContext = context.applicationContext
        ensurePrefs(appContext)
        stop()
        val p = MediaPlayer()
        try {
            if (track.asset != null) {
                appContext.assets.openFd(track.asset).use {
                    p.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            } else {
                p.setDataSource(track.file!!.path)
            }
            p.isLooping = false
            p.setOnCompletionListener { playNext(appContext, track.key) }
            p.prepare()
            p.start()
            player = p
            current = track.key
        } catch (_: Exception) {
            p.release()
        }
    }

    private fun playNext(context: Context, finishedKey: String) {
        val list = tracks(context)
        if (list.isEmpty()) {
            stop()
            return
        }
        val next = if (shuffle && list.size > 1) {
            val candidates = list.filter { it.key != finishedKey }
            candidates[Random.nextInt(candidates.size)]
        } else {
            val idx = list.indexOfFirst { it.key == finishedKey }
            if (idx < 0) list.first() else list[(idx + 1) % list.size]
        }
        play(context, next)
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
