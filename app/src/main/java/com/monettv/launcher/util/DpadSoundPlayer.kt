package com.monettv.launcher.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates crisp, soft UI click/tick sounds directly in PCM memory so D-Pad navigation
 * feedback works on every Android TV / STB even when Android system Touch Sounds are Off.
 */
object DpadSoundPlayer {

    private const val SAMPLE_RATE = 44100

    private val navPcm: ShortArray by lazy { synthesizeClick(freqHz = 760.0, durationMs = 18, gain = 0.24) }
    private val selectPcm: ShortArray by lazy { synthesizeClick(freqHz = 980.0, durationMs = 22, gain = 0.28) }

    @Volatile
    private var lastPlayMs = 0L

    fun play(isSelect: Boolean = false) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastPlayMs < 35L) return
        lastPlayMs = now

        val samples = if (isSelect) selectPcm else navPcm
        Thread {
            runCatching {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(samples.size * 2)

                val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(minBuf)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                } else {
                    @Suppress("DEPRECATION")
                    AudioTrack(
                        AudioManager.STREAM_SYSTEM,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        samples.size * 2,
                        AudioTrack.MODE_STATIC
                    )
                }

                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(45L)
                track.stop()
                track.release()
            }
        }.start()
    }

    private fun synthesizeClick(freqHz: Double, durationMs: Int, gain: Double): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 240.0)
            val tone = sin(2.0 * PI * freqHz * t) * 0.72 + sin(2.0 * PI * (freqHz * 1.5) * t) * 0.28
            val sample = (tone * env * gain * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }
}
