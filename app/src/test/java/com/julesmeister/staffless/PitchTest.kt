package com.julesmeister.staffless

import com.julesmeister.staffless.audio.Adjust
import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.audio.timeline
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.PNote
import org.junit.Assert.assertEquals
import org.junit.Test

class PitchTest {
    private fun m(s: String) = Pitch.midi(PNote(s[0], s[1].digitToInt(), s.getOrNull(2)))!!
    private fun name(s: String) = Pitch.name(m(s)) + Pitch.octave(m(s))

    @Test fun openStrings() {
        assertEquals(listOf("G3", "D4", "A4", "E5"), listOf("G0", "D0", "A0", "E0").map(::name))
        assertEquals(440.0, Pitch.hz(m("A0")), 1e-9)
    }

    @Test fun fMajorLowFingers() {
        // Key of F: A1L = B♭, A2L = C, D2L = F, E1L = F, E2L = G.
        assertEquals(listOf("B♭4", "C5", "F4", "F5", "G5"), listOf("A1L", "A2L", "D2L", "E1L", "E2L").map(::name))
        assertEquals(listOf("B4", "C♯5", "D5", "E5"), listOf("A1", "A2", "A3", "A4").map(::name))
    }

    @Test fun nearestNoteAndCents() {
        assertEquals(69 to 0, Pitch.nearest(440.0))
        assertEquals(69 to 20, Pitch.nearest(445.1))
    }

    @Test fun tuningAdvice() {
        val t = com.julesmeister.staffless.audio.Tuning
        assertEquals(Adjust.IN_TUNE, t.advise(196.2, 'G').adjust)
        assertEquals(Adjust.FINE_TUNER, t.advise(436.0, 'A').adjust) // ~16 cents low
        assertEquals(Adjust.PEG, t.advise(420.0, 'A').adjust) // ~80 cents low
        assertEquals(Adjust.WRONG_STRING, t.advise(659.3, 'G').adjust) // that's the E string
        assertEquals('D', t.advise(290.0, null).string) // auto picks the nearest string
        assertEquals(true, t.advise(290.0, null).low)
    }

    @Test fun detectorHearsViolinStrings() {
        val det = com.julesmeister.staffless.audio.PitchDetector(44100)
        listOf(196.0, 293.66, 440.0, 659.26, 1046.5).forEach { f ->
            // A rich, saw-like tone like a bowed string, not a pure sine.
            val x = FloatArray(4096) { i -> (1..8).sumOf { h -> kotlin.math.sin(2 * Math.PI * f * h * i / 44100) / h }.toFloat() * 0.3f }
            assertEquals(f, det.detect(x)!!, f * 0.003)
        }
        assertEquals(null, det.detect(FloatArray(4096)))
    }

    @Test fun heldNotesBecomeOneTone() {
        val chart = ChartParser.parse("BAR 1     2     3     4\n1   A3    -     -     A0\n2   .     .     .     .")
        val tl = timeline(chart)
        val notes = tl.events.filter { it.midi != null }
        assertEquals(listOf(3.0, 1.0), notes.map { it.beats })
        assertEquals(8.0, tl.totalBeats, 1e-9)
    }
}
