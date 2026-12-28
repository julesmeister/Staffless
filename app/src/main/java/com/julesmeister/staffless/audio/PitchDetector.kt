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

    fun detect(x: FloatArray): Double? = read(x, 0.12f)?.first

    /**
     * A looser read for recordings, where echo and accompaniment blur the pitch: also accepts a less clear pitch
     * (up to [threshold]) and says how clear it was, 0 being a pure tone.
     */
    fun detectWithClarity(x: FloatArray, threshold: Float = 0.4f): Pair<Double, Float>? = read(x, threshold)

    private fun read(x: FloatArray, threshold: Float): Pair<Double, Float>? {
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
            if (diff[t] < threshold) {
                // The lowest point of the whole dip, not the first wiggle on the way down: noise puts bumps in it.
                var best = t
                var k = t
                while (k + 1 <= maxLag && diff[k + 1] < threshold) {
                    k++
                    if (diff[k] < diff[best]) best = k
                }
                tau = best
                break
            }
        }
        if (tau < 0) return null
        // Read loosely, the first dip is often the second harmonic: the note an octave higher than played.
        // When that reading is hazy and the dip an octave lower is clearly better, that's the note.
        // (A clean tone has an equally deep dip an octave down too, so a near tie stays as it is.)
        if (threshold > 0.12f && diff[tau] > 0.1f && 2 * tau + 2 <= maxLag) {
            var low = 2 * tau - 2
            for (t in 2 * tau - 1..2 * tau + 2) if (diff[t] < diff[low]) low = t
            if (diff[low] < diff[tau] * 0.7f) tau = low
        }
        // Parabolic interpolation for sub-sample accuracy.
        val better = if (tau in 1 until maxLag) {
            val s0 = diff[tau - 1]; val s1 = diff[tau]; val s2 = diff[tau + 1]
            val denom = 2 * (2 * s1 - s2 - s0)
            if (denom != 0f) tau + (s2 - s0) / denom else tau.toFloat()
        } else tau.toFloat()
        return sampleRate / better.toDouble() to diff[tau]
    }
}
