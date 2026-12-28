package com.julesmeister.staffless.audio

import java.io.File

/**
 * Notes set by hand (a note stretched or shortened), kept apart from the ones the model finds. When the
 * recording itself is edited, these follow it: silenced notes go, a cut closes up the notes after it.
 */
object NoteEdits {
    /** A piece shorter than this (20 ms) isn't worth keeping as a note. */
    private const val SHORTEST = CLIP_RATE / 50
    /** A stretched note can't be made shorter than this (50 ms). */
    const val MIN_NOTE = CLIP_RATE / 20

    /** What's left of the notes outside [a, b). A note across an edge is trimmed to it. */
    fun silence(notes: List<HeardNote>, a: Int, b: Int): List<HeardNote> = notes.flatMap { n ->
        listOfNotNull(
            n.copy(end = minOf(n.end, a)).takeIf { it.end - it.start >= SHORTEST },
            n.copy(start = maxOf(n.start, b)).takeIf { it.end - it.start >= SHORTEST },
        )
    }

    /** [a, b) taken out: what was after it moves back by its length. */
    fun cut(notes: List<HeardNote>, a: Int, b: Int): List<HeardNote> {
        val len = b - a
        return silence(notes, a, b).map { if (it.start >= b) it.copy(start = it.start - len, end = it.end - len) else it }
    }

    /** Only [a, b) kept: it becomes the whole recording. */
    fun keep(notes: List<HeardNote>, a: Int, b: Int): List<HeardNote> = notes.mapNotNull { n ->
        val s = maxOf(n.start, a); val e = minOf(n.end, b)
        if (e - s >= SHORTEST) HeardNote(s - a, e - a, n.midi) else null
    }

    /**
     * One edge of [note] moved by [delta] samples. Stretching over a neighbour shortens it, or drops it when
     * little would be left; the note itself never gets shorter than [MIN_NOTE] or runs off the recording.
     */
    fun stretch(notes: List<HeardNote>, note: HeardNote, left: Boolean, delta: Int, total: Int): List<HeardNote> {
        if (note !in notes) return notes
        val moved = if (left) note.copy(start = (note.start + delta).coerceIn(0, note.end - MIN_NOTE))
        else note.copy(end = (note.end + delta).coerceIn(note.start + MIN_NOTE, total))
        val others = notes.filter { it != note }
        return (silence(others, moved.start, moved.end) + moved).sortedBy { it.start }
    }

    /** The hand-set notes kept beside a recording, so they survive closing it. */
    fun fileFor(recording: File) = File(recording.parentFile, recording.nameWithoutExtension + ".notes")

    fun write(recording: File, notes: List<HeardNote>?) {
        val f = fileFor(recording)
        if (notes == null) f.delete() else f.writeText(notes.joinToString("\n") { "${it.start} ${it.end} ${it.midi}" })
    }

    fun read(recording: File): List<HeardNote>? = runCatching {
        fileFor(recording).takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.map { line ->
            val (s, e, m) = line.trim().split(' ').map { it.toInt() }
            HeardNote(s, e, m)
        }
    }.getOrNull()
}
