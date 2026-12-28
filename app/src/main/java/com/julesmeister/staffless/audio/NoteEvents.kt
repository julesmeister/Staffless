package com.julesmeister.staffless.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Turns Basic Pitch's output into notes. A port of `output_to_notes_polyphonic` from Spotify's basic-pitch
 * (Apache 2.0, github.com/spotify/basic-pitch), plus a last step that keeps one melody line for a violin.
 *
 * The model gives, for every frame (256 samples at 22,050 Hz) and every piano key, how likely that key is
 * sounding ([frames]) and how likely it starts there ([onsets]). Rows are frames, columns are keys 21 (A0) up.
 */
object NoteEvents {
    /** A note in model frames: [start, end) and its MIDI number, with how strongly the model heard it. */
    data class Event(val start: Int, val end: Int, val midi: Int, val amplitude: Float)

    const val KEYS = 88
    const val MIDI_OFFSET = 21
    /** A model frame, in milliseconds (256 samples at 22,050 Hz). */
    const val FRAME_MS = 256 * 1000f / 22050

    /**
     * How the notes are drawn out of the model's output; Basic Pitch's own defaults unless changed.
     * [onset]: how sure a note's start must be, lower splits repeated notes more readily.
     * [frame]: how sure a sounding note must be, higher drops faint and doubtful notes.
     * [minFrames]: the shortest note kept (11 frames is 127.7 ms).
     */
    data class Tuning(val onset: Float = 0.5f, val frame: Float = 0.3f, val minFrames: Int = 11)
    /** A note carries on through this many weak frames before it's taken to have ended. */
    private const val ENERGY_TOLERANCE = 11
    /** The violin: open G up to about E7. */
    const val LOWEST = 55
    const val HIGHEST = 100

    fun polyphonic(frames: Array<FloatArray>, onsets: Array<FloatArray>, tuning: Tuning = Tuning()): List<Event> {
        val onsetThreshold = tuning.onset
        val frameThreshold = tuning.frame
        val minNoteFrames = tuning.minFrames
        val n = frames.size
        if (n < 3) return emptyList()
        val lo = LOWEST - MIDI_OFFSET
        val hi = HIGHEST - MIDI_OFFSET
        val fr = Array(n) { t -> FloatArray(KEYS) { f -> if (f in lo..hi) frames[t][f] else 0f } }
        val on = Array(n) { t -> FloatArray(KEYS) { f -> if (f in lo..hi) onsets[t][f] else 0f } }

        // Onsets also inferred from sudden rises in the frames, scaled to the predicted onsets' peak.
        val diff = Array(n) { FloatArray(KEYS) }
        var diffMax = 0f
        var onMax = 0f
        for (t in 0 until n) for (f in 0 until KEYS) {
            onMax = maxOf(onMax, on[t][f])
            if (t < 2) continue
            val d = min(fr[t][f] - fr[t - 1][f], fr[t][f] - fr[t - 2][f]).coerceAtLeast(0f)
            diff[t][f] = d
            diffMax = maxOf(diffMax, d)
        }
        if (diffMax > 0f) for (t in 0 until n) for (f in 0 until KEYS) {
            on[t][f] = maxOf(on[t][f], onMax * diff[t][f] / diffMax)
        }

        // Onsets are peaks in time above the threshold, taken latest first (as numpy's reversed order).
        val starts = ArrayList<Long>()
        for (t in 1 until n - 1) for (f in 0 until KEYS) {
            val v = on[t][f]
            if (v >= onsetThreshold && v > on[t - 1][f] && v > on[t + 1][f]) starts += t.toLong() * KEYS + f
        }
        starts.reverse()

        val rem = Array(n) { fr[it].copyOf() }
        val out = ArrayList<Event>()
        for (code in starts) {
            val s = (code / KEYS).toInt()
            val f = (code % KEYS).toInt()
            if (s >= n - 1) continue
            var i = s + 1
            var k = 0
            while (i < n - 1 && k < ENERGY_TOLERANCE) {
                k = if (rem[i][f] < frameThreshold) k + 1 else 0
                i++
            }
            i -= k
            if (i - s <= minNoteFrames) continue
            for (t in s until i) {
                rem[t][f] = 0f
                if (f < KEYS - 1) rem[t][f + 1] = 0f
                if (f > 0) rem[t][f - 1] = 0f
            }
            out += Event(s, i, f + MIDI_OFFSET, mean(fr, s, i, f))
        }

        // The "melodia trick": strong stretches with no clear onset are notes too, loudest first.
        // Each row's peak is cached so finding the loudest frame doesn't rescan the whole matrix.
        val rowMax = FloatArray(n) { t -> rem[t].max() }
        fun refresh(t: Int) { rowMax[t] = rem[t].max() }
        fun clear(t: Int, f: Int) {
            rem[t][f] = 0f
            if (f < KEYS - 1) rem[t][f + 1] = 0f
            if (f > 0) rem[t][f - 1] = 0f
            refresh(t)
        }
        while (true) {
            var tm = 0
            for (t in 1 until n) if (rowMax[t] > rowMax[tm]) tm = t
            if (rowMax[tm] <= frameThreshold) break
            var f = 0
            for (j in 1 until KEYS) if (rem[tm][j] > rem[tm][f]) f = j
            rem[tm][f] = 0f
            refresh(tm)

            var i = tm + 1
            var k = 0
            while (i < n - 1 && k < ENERGY_TOLERANCE) {
                k = if (rem[i][f] < frameThreshold) k + 1 else 0
                clear(i, f)
                i++
            }
            val end = i - 1 - k
            i = tm - 1
            k = 0
            while (i > 0 && k < ENERGY_TOLERANCE) {
                k = if (rem[i][f] < frameThreshold) k + 1 else 0
                clear(i, f)
                i--
            }
            val start = i + 1 + k
            if (end - start <= minNoteFrames) continue
            out += Event(start, end, f + MIDI_OFFSET, mean(fr, start, end, f))
        }
        return out
    }

    /**
     * One line of melody: the strongest notes win, a note mostly under a stronger one (an echo, a harmonic,
     * an accompanying note) is dropped, and what's left is trimmed so no two notes overlap.
     */
    fun melody(events: List<Event>, tuning: Tuning = Tuning()): List<Event> {
        val kept = ArrayList<Event>()
        for (e in events.sortedByDescending { it.amplitude }) {
            val covered = kept.sumOf { maxOf(0, min(e.end, it.end) - maxOf(e.start, it.start)) }
            if (covered < (e.end - e.start) / 2.0) kept += e
        }
        kept.sortWith(compareBy({ it.start }, { it.end }))
        val out = ArrayList<Event>()
        for ((j, e) in kept.withIndex()) {
            var s = e.start
            var end = e.end
            if (j + 1 < kept.size) end = min(end, kept[j + 1].start)
            out.lastOrNull()?.let { if (s < it.end) s = it.end }
            if (end - s > tuning.minFrames / 2) out += e.copy(start = s, end = end)
        }
        return out
    }

    private fun mean(fr: Array<FloatArray>, s: Int, e: Int, f: Int): Float {
        var sum = 0f
        for (t in s until e) sum += fr[t][f]
        return if (e > s) sum / (e - s) else 0f
    }

    private const val TAPS = 63

    /** Low-pass taps (Blackman-windowed sinc) for halving the sample rate without aliasing: cut at 9.9 kHz. */
    private val halfBand = FloatArray(TAPS) { i ->
        val m = i - TAPS / 2
        val fc = 0.225 // of the input rate; the new Nyquist is 0.25
        val x = if (m == 0) 2 * fc else sin(2 * PI * fc * m) / (PI * m)
        val w = 0.42 - 0.5 * cos(2 * PI * i / (TAPS - 1)) + 0.08 * cos(4 * PI * i / (TAPS - 1))
        (x * w).toFloat()
    }.let { t -> val sum = t.sum(); FloatArray(t.size) { t[it] / sum } }

    /** 44,100 Hz to the model's 22,050 Hz, as floats in -1..1. */
    fun downsample(s: ShortArray): FloatArray {
        val out = FloatArray((s.size + 1) / 2)
        val half = TAPS / 2
        for (o in out.indices) {
            val c = o * 2
            var acc = 0f
            for (j in 0 until TAPS) {
                val idx = c + j - half
                if (idx in s.indices) acc += halfBand[j] * s[idx]
            }
            out[o] = acc / 32768f
        }
        return out
    }
}
