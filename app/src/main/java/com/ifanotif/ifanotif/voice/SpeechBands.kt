package com.ifanotif.ifanotif.voice

import org.jtransforms.fft.FloatFFT_1D
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * The spectrum of Ifa's voice, every 20 ms, so the avatar's mouth can follow it.
 *
 * Mirrors what a browser's AnalyserNode gives Aikeya's lip-sync (FFT of 256, smoothing 0.8,
 * -100..-30 dB mapped to 0..1), reduced to the five numbers it uses: overall volume and the
 * low, low-mid, mid and high bands. Windows are kept per track and looked up by playback
 * position, so the mouth moves with what is heard, not with audio still queued.
 */
class SpeechBands {
    private val fft = FloatFFT_1D(FFT_SIZE.toLong())
    private val window = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2 * PI * it / (FFT_SIZE - 1))).toFloat() }
    private val smoothed = FloatArray(BINS)
    private val history = FloatArray(FFT_SIZE) // ring buffer of the latest samples
    private var head = 0
    private val frames = ArrayList<FloatArray>()
    private var hop = 480
    private var filled = 0

    @Synchronized
    fun reset(sampleRate: Int) {
        hop = sampleRate / 50
        filled = 0
        frames.clear()
        smoothed.fill(0f)
        history.fill(0f)
        head = 0
    }

    /** Adds 16-bit little-endian mono PCM, in the order it is written to the track. */
    @Synchronized
    fun add(pcm16: ByteArray) {
        var i = 0
        while (i + 1 < pcm16.size) {
            val sample = ((pcm16[i + 1].toInt() shl 8) or (pcm16[i].toInt() and 0xFF)).toShort() / 32768f
            history[head] = sample
            head = (head + 1) % FFT_SIZE
            if (++filled == hop) {
                frames.add(analyse())
                filled = 0
            }
            i += 2
        }
    }

    /** "volume,low,lowMid,mid,high" at this playback frame, or null if nothing is known there. */
    @Synchronized
    fun at(frame: Long): FloatArray? = frames.getOrNull((frame / hop).toInt())

    private fun analyse(): FloatArray {
        val data = FloatArray(FFT_SIZE) { history[(head + it) % FFT_SIZE] * window[it] }
        fft.realForward(data)
        val level = FloatArray(BINS)
        for (k in 0 until BINS) {
            val re = data[2 * k]
            val im = if (k == 0) 0f else data[2 * k + 1]
            val magnitude = sqrt(re * re + im * im) / FFT_SIZE
            smoothed[k] = SMOOTHING * smoothed[k] + (1 - SMOOTHING) * magnitude
            val db = 20 * log10(smoothed[k].coerceAtLeast(1e-9f))
            level[k] = ((db - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
        }
        // Aikeya's bands, as fractions of the bins: 0-10%, 10-25%, 25-50%, 50-75%.
        return floatArrayOf(
            level.average(0, BINS),
            level.average(0, BINS / 10),
            level.average(BINS / 10, BINS / 4),
            level.average(BINS / 4, BINS / 2),
            level.average(BINS / 2, BINS * 3 / 4),
        )
    }

    private fun FloatArray.average(from: Int, to: Int): Float {
        var sum = 0f
        for (i in from until to) sum += this[i]
        return sum / (to - from)
    }

    private companion object {
        const val FFT_SIZE = 256
        const val BINS = FFT_SIZE / 2
        const val SMOOTHING = 0.8f
        const val MIN_DB = -100f
        const val MAX_DB = -30f
    }
}
