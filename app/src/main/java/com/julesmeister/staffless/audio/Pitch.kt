package com.julesmeister.staffless.audio

import com.julesmeister.staffless.chart.Chart
import com.julesmeister.staffless.chart.Kind
import com.julesmeister.staffless.chart.PNote
import com.julesmeister.staffless.chart.Span
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/** Notes as pitches, in first position. MIDI numbers: A4 = 69 = 440 Hz. */
object Pitch {
    /** Open strings: G3 D4 A4 E5. */
    val openStrings = linkedMapOf('G' to 55, 'D' to 62, 'A' to 69, 'E' to 76)

    /**
     * Semitones above the open string. Plain fingers follow the usual first-position pattern
     * (1 = whole step, 2 = major third, 3 = fourth, 4 = fifth); L lowers and H raises by a half step
     * where that finger has two common places.
     */
    fun midi(n: PNote): Int? {
        val base = openStrings[n.string] ?: return null
        val up = when (n.finger) {
            0 -> 0
            1 -> when (n.shift) { 'L' -> 1; 'H' -> 3; else -> 2 }
            2 -> when (n.shift) { 'L' -> 3; else -> 4 }
            3 -> when (n.shift) { 'L' -> 4; 'H' -> 6; else -> 5 }
            4 -> when (n.shift) { 'L' -> 6; 'H' -> 8; else -> 7 }
            else -> return null
        }
        return base + up
    }

    fun hz(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    /** Fractional MIDI number for a frequency, e.g. 441 Hz -> 69.04. */
    fun midiOf(hz: Double): Double = 69 + 12 * log2(hz / 440.0)

    private val names = listOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")
    fun name(midi: Int): String = names[((midi % 12) + 12) % 12]
    fun octave(midi: Int): Int = midi / 12 - 1

    private val sharpNames = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
    private val flatNames = listOf("C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B")
    private val blackKeys = setOf(1, 3, 6, 8, 10)

    /**
     * '♯' or '♭' when the note is a black key: a low finger lowers a note, so it reads as a flat;
     * a plain or high finger reaching a black key reads as a sharp. Null for natural notes.
     */
    fun accidental(n: PNote): Char? {
        val m = midi(n) ?: return null
        if (((m % 12) + 12) % 12 !in blackKeys) return null
        return if (n.shift == 'L') '♭' else '♯'
    }

    /** The note's name spelled the way the finger reaches it, e.g. C♯ for A2, B♭ for low A1. */
    fun spell(n: PNote): String? {
        val m = midi(n) ?: return null
        val pc = ((m % 12) + 12) % 12
        return if (accidental(n) == '♭') flatNames[pc] else sharpNames[pc]
    }

    /**
     * Where a pitch sits in first position: the highest open string at or below it, and the finger,
     * the reverse of [midi]. A fifth above an open string is the next open string, except above E.
     * Null below the G string or above E with the fourth finger.
     */
    fun firstPosition(midi: Int): PNote? {
        val (string, base) = openStrings.entries.lastOrNull { midi >= it.value }?.toPair() ?: return null
        return when (midi - base) {
            0 -> PNote(string, 0, null)
            1 -> PNote(string, 1, 'L')
            2 -> PNote(string, 1, null)
            3 -> PNote(string, 2, 'L')
            4 -> PNote(string, 2, null)
            5 -> PNote(string, 3, null)
            6 -> PNote(string, 3, 'H')
            7 -> PNote(string, 4, null)
            8 -> PNote(string, 4, 'H')
            else -> null
        }
    }

    /** Nearest note and how far off it is, in cents (-50..50). */
    fun nearest(hz: Double): Pair<Int, Int> {
        val m = midiOf(hz)
        val n = m.roundToInt()
        return n to ((m - n) * 100).roundToInt()
    }
}

/** One sounding note (or silence) in beats. [tieNext] means the next event continues it without a new bow stroke. */
data class ToneEvent(val start: Double, val beats: Double, val midi: Int?, val tieNext: Boolean)

/** Which pill is sounding between [start] and [end] beats, for highlighting. */
class Segment(val start: Double, val end: Double, val span: Span)

class Timeline(val events: List<ToneEvent>, val segments: List<Segment>, val totalBeats: Double) {
    fun spanAt(beat: Double): Span? = segments.firstOrNull { beat >= it.start && beat < it.end }?.span
}

/** Turns a chart into sound events. Silence before the pickup is skipped; fermatas hold half as long again. */
fun timeline(chart: Chart): Timeline {
    val events = mutableListOf<ToneEvent>()
    val segments = mutableListOf<Segment>()
    var t = 0.0
    var started = false
    chart.bars.forEach { bar ->
        bar.spans.forEach { s ->
            if (!started && s.kind == Kind.GAP) return@forEach
            started = true
            val len = s.len.toDouble() * if (s.fermata || s.kind == Kind.FERMATA) 1.5 else 1.0
            val midi = if (s.kind == Kind.NOTE) s.note?.let(Pitch::midi) else null
            val last = events.lastOrNull()
            if (s.contFromPrev && last != null && last.tieNext && last.midi == midi) {
                // A held note carries on: one longer tone, no new bow stroke.
                events[events.lastIndex] = last.copy(beats = last.beats + len, tieNext = s.contToNext)
            } else {
                events += ToneEvent(t, len, midi, tieNext = s.kind == Kind.NOTE && s.contToNext)
            }
            if (s.kind != Kind.GAP) segments += Segment(t, t + len, s)
            t += len
        }
    }
    return Timeline(events, segments, t)
}
