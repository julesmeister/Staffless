package com.julesmeister.staffless.audio

import kotlin.math.roundToInt

/** A note heard in a recording, from sample [start] to [end]. */
data class HeardNote(val start: Int, val end: Int, val midi: Int)

/**
 * Finds the notes in a recording with the tuner's pitch detector, read more loosely than the tuner does:
 * a recording off a speaker or in a room has echo and other sound in it, so the pitch is rarely crisp.
 */
object NoteTrack {
    private const val SIZE = 2048
    private const val HOP = 1024
    /** Shorter than this is a slide or a scratch, not a note. */
    private const val MIN_SAMPLES = CLIP_RATE / 16
    /** Clear enough to trust on its own. */
    private const val CLEAR = 0.25f
    /** Up to this, a pitch counts only when a neighbouring frame hears the same note. */
    private const val HAZY = 0.4f
    /** The violin's open G. Anything lower is the detector slipping an octave. */
    private const val LOWEST = 55
    /** A dropout this many frames long (about 70 ms) inside one note doesn't split it. */
    private const val BRIDGE = 3

    fun detect(s: ShortArray, isActive: () -> Boolean = { true }): List<HeardNote> {
        val det = PitchDetector(CLIP_RATE, SIZE)
        val window = FloatArray(SIZE)
        val midi = ArrayList<Int?>()
        val clarity = ArrayList<Float>()
        var pos = 0
        while (pos + SIZE <= s.size) {
            if (midi.size % 64 == 0 && !isActive()) return emptyList()
            for (i in 0 until SIZE) window[i] = s[pos + i] / 32768f
            val r = det.detectWithClarity(window, HAZY)
            var m = r?.let { Pitch.midiOf(it.first).roundToInt() }
            if (m != null) while (m < LOWEST) m += 12
            midi += m
            clarity += r?.second ?: 1f
            pos += HOP
        }
        val frames = MutableList(midi.size) { i -> midi[i].takeIf { clarity[i] < CLEAR } }
        // A hazy frame counts when a frame next to it clearly hears the same note.
        for (i in frames.indices) {
            val m = midi[i] ?: continue
            if (frames[i] != null) continue
            if ((maxOf(0, i - 2)..minOf(frames.lastIndex, i + 2)).any { it != i && frames[it] == m }) frames[i] = m
        }
        // A single wobbling frame inside a note doesn't split it.
        for (i in 1 until frames.size - 1) {
            if (frames[i] != frames[i - 1] && frames[i - 1] == frames[i + 1]) frames[i] = frames[i - 1]
        }
        // Nor does a short dropout between two stretches of the same note.
        var i = 0
        while (i < frames.size) {
            if (frames[i] != null) { i++; continue }
            var j = i
            while (j < frames.size && frames[j] == null) j++
            if (i > 0 && j < frames.size && j - i <= BRIDGE && frames[i - 1] == frames[j]) {
                for (k in i until j) frames[k] = frames[j]
            }
            i = j
        }
        val out = ArrayList<HeardNote>()
        i = 0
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
