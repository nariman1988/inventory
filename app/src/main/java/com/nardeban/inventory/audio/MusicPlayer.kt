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
    private const val KEY_LOOP_ONE = "loop_one"
    private const val KEY_CURRENT = "current"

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

    /** When true, only the currently selected track repeats instead of advancing. */
    var loopOne by mutableStateOf(false)
        private set

    private fun ensurePrefs(context: Context) {
        if (!prefsLoaded) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            shuffle = prefs.getBoolean(KEY_SHUFFLE, false)
            loopOne = prefs.getBoolean(KEY_LOOP_ONE, false)
            // Loop one and shuffle are alternative playback modes.
            if (loopOne) shuffle = false
            prefsLoaded = true
        }
    }

    private fun saveModes(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHUFFLE, shuffle)
            .putBoolean(KEY_LOOP_ONE, loopOne)
            .apply()
    }

    fun setLoopAll(context: Context) {
        ensurePrefs(context)
        shuffle = false
        loopOne = false
        player?.isLooping = false
        saveModes(context)
    }

    fun toggleShuffle(context: Context) {
        ensurePrefs(context)
        val newValue = !shuffle
        shuffle = newValue
        if (newValue) {
            loopOne = false
            player?.isLooping = false
        }
        saveModes(context)
    }

    fun toggleLoopOne(context: Context) {
        ensurePrefs(context)
        val newValue = !loopOne
        loopOne = newValue
        if (newValue) shuffle = false
        // Apply immediately when a song is already playing; the next play() uses the same flag.
        player?.isLooping = newValue
        saveModes(context)
    }

    private fun folder(context: Context) = File(context.filesDir, "music").apply { mkdirs() }

    private fun isAudio(name: String) = name.substringAfterLast('.', "").lowercase() in EXTENSIONS

    fun tracks(context: Context): List<Track> {
        val bundled = try {
            context.assets.list("music").orEmpty()
                .filter { isAudio(it) }
                .map { Track(it.substringBeforeLast('.'), "music/$it", null) }
        } catch (_: Exception) {
            // The no-music APK does not contain this asset directory.
            emptyList()
        }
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
        // In Loop one mode, resume the last selected song when it is still available.
        val savedKey = if (loopOne) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_CURRENT, null)
        } else {
            null
        }
        val selected = savedKey?.let { key -> list.firstOrNull { it.key == key } }
        val first = selected ?: if (shuffle) list[Random.nextInt(list.size)] else list.first()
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
            p.isLooping = loopOne
            p.setOnCompletionListener {
                if (!loopOne) playNext(appContext, track.key)
            }
            p.prepare()
            p.start()
            player = p
            current = track.key
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CURRENT, track.key)
                .apply()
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
        if (loopOne) {
            val repeated = list.firstOrNull { it.key == finishedKey }
            if (repeated != null) play(context, repeated) else stop()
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
