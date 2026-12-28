package com.julesmeister.staffless

import com.julesmeister.staffless.audio.CLIP_RATE
import com.julesmeister.staffless.audio.HeardNote
import com.julesmeister.staffless.audio.NoteSynth
import com.julesmeister.staffless.audio.NoteTrack
import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.chart.PNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class NoteTrackTest {
    @Test fun firstPositionIsTheReverseOfMidi() {
        for (m in 55..84) {
            val n = Pitch.firstPosition(m) ?: continue
            assertEquals("midi $m -> ${n.label}", m, Pitch.midi(n))
        }
        assertEquals(PNote('A', 0, null), Pitch.firstPosition(69))
        assertEquals(PNote('D', 3, null), Pitch.firstPosition(67)) // G4: third finger on D, not the open G an octave down
        assertEquals(PNote('E', 4, null), Pitch.firstPosition(83))
        assertNull(Pitch.firstPosition(54))
        assertNull(Pitch.firstPosition(90))
    }

    @Test fun findsATuneOfThreeNotes() {
        fun tone(midi: Int, secs: Double) = ShortArray((secs * CLIP_RATE).toInt()) { (8000 * sin(2 * PI * Pitch.hz(midi) * it / CLIP_RATE)).toInt().toShort() }
        val silence = ShortArray(CLIP_RATE / 4)
        val clip = silence + tone(69, 0.5) + tone(71, 0.5) + silence + tone(74, 0.4)
        val notes = NoteTrack.detect(clip)
        assertEquals(listOf(69, 71, 74), notes.map { it.midi })
        // The first note starts near 0.25 s.
        assertTrue("${notes[0].start}", abs(notes[0].start - CLIP_RATE / 4) < CLIP_RATE / 20)
    }

    @Test fun theMelodyPlaysBackTheNotesItWasMadeFrom() {
        val third = CLIP_RATE / 3
        val notes = listOf(HeardNote(third, 2 * third, 70), HeardNote(2 * third, 3 * third, 74), HeardNote(4 * third, 5 * third, 77))
        val melody = NoteSynth.render(notes, 6 * third)
        assertEquals(6 * third, melody.size)
        assertEquals(listOf(70, 74, 77), NoteTrack.detect(melody).map { it.midi })
    }

    @Test fun hearsATuneThroughNoise() {
        // A recording off a speaker: the tune with hiss over it, which the tuner's strict reading turns away.
        val rnd = java.util.Random(7)
        fun tone(midi: Int, secs: Double) = ShortArray((secs * CLIP_RATE).toInt()) {
            (6000 * sin(2 * PI * Pitch.hz(midi) * it / CLIP_RATE) + 2500 * rnd.nextGaussian()).toInt().toShort()
        }
        val notes = NoteTrack.detect(tone(70, 0.5) + tone(74, 0.5) + tone(77, 0.5))
        assertEquals(listOf(70, 74, 77), notes.map { it.midi })
    }

    @Test fun aWeakFundamentalIsNotReadAnOctaveUp() {
        // Off a small speaker the played note is faint and its octave strong.
        fun tone(midi: Int, secs: Double) = ShortArray((secs * CLIP_RATE).toInt()) {
            val w = 2 * PI * Pitch.hz(midi) * it / CLIP_RATE
            (2000 * sin(w) + 7000 * sin(2 * w) + 2500 * sin(3 * w)).toInt().toShort()
        }
        assertEquals(listOf(74, 75), NoteTrack.detect(tone(74, 0.5) + tone(75, 0.5)).map { it.midi })
    }
}
