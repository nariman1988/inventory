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
import kotlin.math.sin
import kotlin.random.Random

/** Minecraft-style UI sound effects generated in code, so no sound files are needed. */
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
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        // Classic Minecraft UI button click: dry, snappy woody/stone "tick"
        clickId = p.load(wav(context, "mc_click_v2", 0.032) { t ->
            val env = exp(-t * 210.0) * (1.0 - exp(-t * 4500.0))
            val low = sin(2 * PI * 420.0 * t) * 0.40
            val mid = sin(2 * PI * 980.0 * t) * 0.50
            val snap = (Random.nextDouble() - 0.5) * 0.55 * exp(-t * 600.0)
            (low + mid + snap) * env
        }, 1)
        // Classic hollow rising "pop" for picking up / saving an item
        pickupId = p.load(wav(context, "mc_pickup", 0.10) { t ->
            val freq = 380.0 + 4800.0 * t
            val env = exp(-t * 28.0) * (1.0 - exp(-t * 900.0))
            sin(2 * PI * freq * t) * 0.65 * env
        }, 1)
        // Soft woody thud for removing / deleting an item
        removeId = p.load(wav(context, "mc_remove", 0.12) { t ->
            val freq = (240.0 - 950.0 * t).coerceAtLeast(80.0)
            val env = exp(-t * 26.0) * (1.0 - exp(-t * 1200.0))
            val body = sin(2 * PI * freq * t) * 0.65
            val knock = (Random.nextDouble() - 0.5) * 0.2 * exp(-t * 220.0)
            (body + knock) * env
        }, 1)
        pool = p
    }

    fun toggle() {
        enabled = !enabled
        appContext?.getSharedPreferences("sound", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("effects", enabled)?.apply()
    }

    // Subtle pitch variation gives repeated taps the natural Minecraft feel
    fun click() = play(clickId, rate = 0.96f + Random.nextFloat() * 0.08f, volume = 0.75f)
    fun pickup() = play(pickupId, rate = 0.95f + Random.nextFloat() * 0.1f, volume = 0.8f)
    fun remove() = play(removeId, rate = 0.94f + Random.nextFloat() * 0.08f, volume = 0.8f)

    private fun play(id: Int, rate: Float = 1f, volume: Float = 0.8f) {
        if (enabled) pool?.play(id, volume, volume, 1, 0, rate)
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
