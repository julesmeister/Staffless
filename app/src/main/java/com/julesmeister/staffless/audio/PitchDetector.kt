package com.julesmeister.staffless.audio

import kotlin.math.sqrt

/**
 * YIN pitch detection (de Cheveigné & Kawahara, 2002) tuned for a violin: 150 Hz (well below G3) to 2 kHz.
 * Returns the frequency in Hz, or null for silence or noise.
 */
class PitchDetector(private val sampleRate: Int, private val size: Int = 4096) {
    private val diff = FloatArray(size / 2)
    private val minLag = sampleRate / 2000
    // Down to 150 Hz so a badly flat G string still registers.
    private val maxLag = minOf(size / 2 - 1, sampleRate / 150)

    fun detect(x: FloatArray): Double? {
        if (x.size < size) return null
        var energy = 0.0
        for (i in 0 until size) energy += x[i] * x[i]
        if (sqrt(energy / size) < 0.012) return null // too quiet

        val half = size / 2
        for (tau in 1..maxLag) {
            var sum = 0f
            for (i in 0 until half) {
                val d = x[i] - x[i + tau]
                sum += d * d
            }
            diff[tau] = sum
        }
        // Cumulative mean normalised difference.
        diff[0] = 1f
        var running = 0f
        for (tau in 1..maxLag) {
            running += diff[tau]
            diff[tau] = if (running == 0f) 1f else diff[tau] * tau / running
        }
        var tau = -1
        for (t in maxOf(2, minLag)..maxLag) {
            if (diff[t] < 0.12f) {
                var best = t
                while (best + 1 <= maxLag && diff[best + 1] < diff[best]) best++
                tau = best
                break
            }
        }
        if (tau < 0) return null
        // Parabolic interpolation for sub-sample accuracy.
        val better = if (tau in 1 until maxLag) {
            val s0 = diff[tau - 1]; val s1 = diff[tau]; val s2 = diff[tau + 1]
            val denom = 2 * (2 * s1 - s2 - s0)
            if (denom != 0f) tau + (s2 - s0) / denom else tau.toFloat()
        } else tau.toFloat()
        return sampleRate / better.toDouble()
    }
}
