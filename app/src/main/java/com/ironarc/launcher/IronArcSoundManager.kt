package com.ironarc.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.*
import kotlin.random.Random

class IronArcSoundManager(context: Context) {

    var sfxEnabled: Boolean = true
    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor()

    fun playDialTick(isInk: Boolean) {
        if (isInk) playTone(260.0, 140.0, 28, 0.35) // Deep Bamboo Ink thump
        else playTone(1650.0, 900.0, 18, 0.28)      // Crisp Cockpit tick
    }

    fun playMarkDeploy() = playTone(180.0, 52.0, 260, 0.55)
    fun playAiActivate() = playTone(320.0, 1180.0, 320, 0.45)
    fun playPowerDown() = playTone(880.0, 160.0, 280, 0.40)
    fun playAiListen() = playTone(740.0, 1120.0, 110, 0.35)
    fun playConfirm() = playTone(620.0, 940.0, 85, 0.30)
    fun playKeyClick() = playTone(1200.0, 600.0, 22, 0.25)
    fun playAlert() = playTone(240.0, 190.0, 180, 0.45)
    fun playWhoosh() = playNoise(190, 0.25)

    private fun playTone(startHz: Double, endHz: Double, durationMs: Int, volume: Double) {
        if (!sfxEnabled) return
        executor.execute {
            val count = (sampleRate * durationMs) / 1000
            val samples = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val freq = startHz + (endHz - startHz) * t
                val env = (1.0 - t).pow(1.4)
                phase += 2.0 * PI * freq / sampleRate
                samples[i] = (sin(phase) * env * volume * Short.MAX_VALUE).toInt().toShort()
            }
            playPcm(samples)
        }
    }

    private fun playNoise(durationMs: Int, volume: Double) {
        if (!sfxEnabled) return
        executor.execute {
            val count = (sampleRate * durationMs) / 1000
            val samples = ShortArray(count)
            var last = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val env = sin(t * PI)
                val white = Random.nextDouble(-1.0, 1.0)
                last = last * 0.78 + white * 0.22 // Soft low-pass whoosh
                samples[i] = (last * env * volume * Short.MAX_VALUE).toInt().toShort()
            }
            playPcm(samples)
        }
    }

    private fun playPcm(samples: ShortArray) {
        try {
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
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((samples.size * 1000L / sampleRate) + 20L)
            track.stop()
            track.release()
        } catch (_: Exception) {
        }
    }

    fun release() {
        executor.shutdownNow()
    }
}
