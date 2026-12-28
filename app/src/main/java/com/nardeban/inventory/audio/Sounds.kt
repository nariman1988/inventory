package com.nardeban.inventory.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** Blocky sound effects generated in code, so no sound files are needed. */
object Sounds {
    private const val RATE = 22050
    private var pool: SoundPool? = null
    private var clickId = 0
    private var pickupId = 0
    private var removeId = 0
    private var appContext: Context? = null

    var enabled by mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (pool != null) return
        appContext = context.applicationContext
        enabled = context.getSharedPreferences("sound", Context.MODE_PRIVATE).getBoolean("effects", true)
        val p = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        // short woody click
        clickId = p.load(wav(context, "click", 0.06) { t ->
            (sign(sin(2 * PI * 900 * t)) * 0.3 + (Random.nextDouble() - 0.5) * 0.6) * exp(-t * 90)
        }, 1)
        // rising "pop" for saving an item
        pickupId = p.load(wav(context, "pickup", 0.12) { t ->
            sin(2 * PI * (450 + 2500 * t) * t) * 0.6 * exp(-t * 20)
        }, 1)
        // low thud for deleting
        removeId = p.load(wav(context, "remove", 0.18) { t ->
            (sin(2 * PI * (180 - 350 * t) * t) * 0.7 + (Random.nextDouble() - 0.5) * 0.3) * exp(-t * 18)
        }, 1)
        pool = p
    }

    fun toggle() {
        enabled = !enabled
        appContext?.getSharedPreferences("sound", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("effects", enabled)?.apply()
    }

    fun click() = play(clickId)
    fun pickup() = play(pickupId)
    fun remove() = play(removeId)

    private fun play(id: Int) {
        if (enabled) pool?.play(id, 0.8f, 0.8f, 1, 0, 1f)
    }

    private fun wav(context: Context, name: String, seconds: Double, wave: (Double) -> Double): String {
        val samples = (RATE * seconds).toInt()
        val data = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVE".toByteArray())
        data.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        data.putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        data.put("data".toByteArray()).putInt(samples * 2)
        for (i in 0 until samples) {
            val v = wave(i.toDouble() / RATE).coerceIn(-1.0, 1.0)
            data.putShort((v * Short.MAX_VALUE).toInt().toShort())
        }
        val file = File(context.cacheDir, "$name.wav")
        file.writeBytes(data.array())
        return file.path
    }
}
