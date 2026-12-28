package com.julesmeister.staffless

import com.julesmeister.staffless.audio.NoteEvents
import com.julesmeister.staffless.audio.NoteEvents.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class NoteEventsTest {
    private val n = 120
    private fun grid() = Array(n) { FloatArray(NoteEvents.KEYS) }
    private fun key(midi: Int) = midi - NoteEvents.MIDI_OFFSET

    @Test fun aHeldNoteRunsFromItsOnsetToWhereItFades() {
        val frames = grid(); val onsets = grid()
        for (t in 10..40) frames[t][key(69)] = 0.8f
        onsets[10][key(69)] = 0.9f
        val ev = NoteEvents.polyphonic(frames, onsets)
        assertEquals(listOf(Event(10, 41, 69, 0f)), ev.map { it.copy(amplitude = 0f) })
        assertEquals(0.8f, ev[0].amplitude, 1e-4f)
    }

    @Test fun aStrongStretchWithoutAClearOnsetIsStillANote() {
        val frames = grid(); val onsets = grid()
        for (t in 30..70) frames[t][key(74)] = 0.6f
        assertEquals(listOf(74), NoteEvents.polyphonic(frames, onsets).map { it.midi })
    }

    @Test fun belowTheViolinIsIgnored() {
        val frames = grid(); val onsets = grid()
        for (t in 10..60) frames[t][key(48)] = 0.9f
        onsets[10][key(48)] = 0.9f
        assertTrue(NoteEvents.polyphonic(frames, onsets).isEmpty())
    }

    @Test fun theMelodyKeepsTheStrongerOfTwoNotesAtOnceAndTrimsOverlaps() {
        val events = listOf(
            Event(10, 40, 69, 0.8f),
            Event(12, 38, 81, 0.4f),  // the octave above, fainter: an echo or a harmonic
            Event(35, 70, 71, 0.7f),  // the next note, starting before the first has quite let go
        )
        val mel = NoteEvents.melody(events)
        assertEquals(listOf(69, 71), mel.map { it.midi })
        assertEquals(35, mel[0].end)
        assertEquals(35, mel[1].start)
    }

    @Test fun halvingTheRateKeepsTheViolinAndDropsWhatCantBeKept() {
        fun sine(hz: Double) = ShortArray(44100) { (16000 * sin(2 * PI * hz * it / 44100)).toInt().toShort() }
        fun peak(x: FloatArray) = x.drop(200).dropLast(200).maxOf { abs(it) }
        val a = NoteEvents.downsample(sine(440.0))
        assertEquals(22050, a.size)
        assertEquals(16000 / 32768f, peak(a), 0.01f)
        assertTrue(peak(NoteEvents.downsample(sine(15000.0))) < 0.01f)
    }
}
