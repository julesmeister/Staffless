package com.julesmeister.staffless.audio

import kotlin.math.roundToInt

/** A note heard in a recording, from sample [start] to [end]. */
data class HeardNote(val start: Int, val end: Int, val midi: Int)

/** Finds the notes in a recording with the tuner's pitch detector. */
object NoteTrack {
    private const val SIZE = 2048
    private const val HOP = 1024
    /** Shorter than this is a slide or a scratch, not a note. */
    private const val MIN_SAMPLES = CLIP_RATE / 16

    fun detect(s: ShortArray, isActive: () -> Boolean = { true }): List<HeardNote> {
        val det = PitchDetector(CLIP_RATE, SIZE)
        val window = FloatArray(SIZE)
        val frames = ArrayList<Int?>()
        var pos = 0
        while (pos + SIZE <= s.size) {
            if (frames.size % 64 == 0 && !isActive()) return emptyList()
            for (i in 0 until SIZE) window[i] = s[pos + i] / 32768f
            frames += det.detect(window)?.let { Pitch.midiOf(it).roundToInt() }
            pos += HOP
        }
        // A single dropped or wobbling frame inside a note doesn't split it.
        for (i in 1 until frames.size - 1) {
            if (frames[i] != frames[i - 1] && frames[i - 1] == frames[i + 1]) frames[i] = frames[i - 1]
        }
        val out = ArrayList<HeardNote>()
        var i = 0
        while (i < frames.size) {
            val m = frames[i]
            var j = i
            while (j < frames.size && frames[j] == m) j++
            // Each frame stands for the middle of its window.
            val start = i * HOP + (SIZE - HOP) / 2
            val end = j * HOP + (SIZE - HOP) / 2
            if (m != null && end - start >= MIN_SAMPLES) out += HeardNote(start, end, m)
            i = j
        }
        return out
    }
}
