package com.julesmeister.staffless

import com.julesmeister.staffless.audio.CLIP_RATE
import com.julesmeister.staffless.audio.HeardNote
import com.julesmeister.staffless.audio.NoteEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class NoteEditsTest {
    private val s = CLIP_RATE // one second
    private val a = HeardNote(0, s, 69)
    private val b = HeardNote(s, 2 * s, 71)
    private val c = HeardNote(3 * s, 4 * s, 74)

    @Test fun stretchingANoteShortensTheNextOne() {
        val out = NoteEdits.stretch(listOf(a, b, c), a, left = false, delta = s / 2, total = 5 * s)
        assertEquals(listOf(HeardNote(0, s + s / 2, 69), HeardNote(s + s / 2, 2 * s, 71), c), out)
    }

    @Test fun stretchingRightOverANeighbourDropsIt() {
        val out = NoteEdits.stretch(listOf(a, b, c), a, left = false, delta = 2 * s, total = 5 * s)
        assertEquals(listOf(HeardNote(0, 3 * s, 69), c), out)
    }

    @Test fun shorteningStopsAtTheShortestNoteAndTheRecordingsEdges() {
        val short = NoteEdits.stretch(listOf(c), c, left = true, delta = 5 * s, total = 5 * s)
        assertEquals(c.end - NoteEdits.MIN_NOTE, short.single().start)
        val long = NoteEdits.stretch(listOf(c), c, left = false, delta = 9 * s, total = 5 * s)
        assertEquals(5 * s, long.single().end)
    }

    @Test fun handSetNotesFollowEditsToTheRecording() {
        val notes = listOf(a, b, c)
        // Silencing the middle of b trims it into two pieces.
        assertEquals(listOf(a, HeardNote(s, s + s / 4, 71), HeardNote(s + s * 3 / 4, 2 * s, 71), c), NoteEdits.silence(notes, s + s / 4, s + s * 3 / 4))
        // Cutting b out closes the gap: c moves back a second.
        assertEquals(listOf(a, HeardNote(2 * s, 3 * s, 74)), NoteEdits.cut(notes, s, 2 * s))
        // Keeping only b makes it the start.
        assertEquals(listOf(HeardNote(0, s, 71)), NoteEdits.keep(notes, s, 2 * s))
    }

    @Test fun theyAreSavedBesideTheRecording() {
        val dir = kotlin.io.path.createTempDirectory("notes").toFile()
        try {
            val rec = File(dir, "Take.wav")
            assertNull(NoteEdits.read(rec))
            NoteEdits.write(rec, listOf(a, c))
            assertEquals(listOf(a, c), NoteEdits.read(rec))
            NoteEdits.write(rec, null)
            assertNull(NoteEdits.read(rec))
        } finally {
            dir.deleteRecursively()
        }
    }
}
