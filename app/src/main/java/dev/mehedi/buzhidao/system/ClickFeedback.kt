package dev.mehedi.buzhidao.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates authentic iPod Click Wheel tactile feedback:
 *  - Short crisp hardware haptic tick
 *  - Synthesized 2.8 ms piezo clicker impulse via low-latency static AudioTrack
 */
class ClickFeedback(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var clickTrack: AudioTrack? = null
    private var buttonTrack: AudioTrack? = null

    init {
        clickTrack = buildStaticTrack(generateClickPcm(freqHz = 3600.0, decayMs = 0.85, gain = 0.28))
        buttonTrack = buildStaticTrack(generateClickPcm(freqHz = 2100.0, decayMs = 1.4, gain = 0.34))
    }

    fun wheelTick(hapticsEnabled: Boolean, soundEnabled: Boolean) {
        if (hapticsEnabled) {
            vibrateShort(durationMs = 6L, amplitude = 95)
        }
        if (soundEnabled) {
            replayTrack(clickTrack)
        }
    }

    fun buttonClick(hapticsEnabled: Boolean, soundEnabled: Boolean) {
        if (hapticsEnabled) {
            vibrateShort(durationMs = 12L, amplitude = 175)
        }
        if (soundEnabled) {
            replayTrack(buttonTrack)
        }
    }

    fun release() {
        runCatching { clickTrack?.release() }
        runCatching { buttonTrack?.release() }
        clickTrack = null
        buttonTrack = null
    }

    private fun vibrateShort(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        }
    }

    private fun replayTrack(track: AudioTrack?) {
        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.reloadStaticData()
            track.play()
        }
    }

    private fun buildStaticTrack(pcm: ShortArray): AudioTrack? {
        return runCatching {
            val byteSize = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(44100)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build()
            track.write(pcm, 0, pcm.size)
            track
        }.getOrNull()
    }

    private fun generateClickPcm(freqHz: Double, decayMs: Double, gain: Double): ShortArray {
        val sampleRate = 44100
        val count = (sampleRate * 0.006).toInt() // 6 ms total buffer
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / sampleRate
            val env = exp(-tMs / decayMs)
            // Classic iPod piezo click: crisp damped dual-harmonic transient
            val s = sin(2.0 * PI * freqHz * i / sampleRate) * 0.7 +
                sin(2.0 * PI * (freqHz * 1.83) * i / sampleRate) * 0.3
            val v = (s * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i] = v.toShort()
        }
        return pcm
    }
}
