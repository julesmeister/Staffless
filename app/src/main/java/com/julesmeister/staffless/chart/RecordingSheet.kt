package com.julesmeister.staffless.chart

import com.julesmeister.staffless.audio.CLIP_RATE
import com.julesmeister.staffless.audio.HeardNote
import com.julesmeister.staffless.audio.Pitch

/** One block of a recording's sheet and the samples it stands for. [heard] is null for silence. */
data class RecItem(val span: Span, val start: Int, val end: Int, val heard: HeardNote?)

/** A recording laid out like a chart: bars of [RecordingSheet.BEATS] beats, each [RecordingSheet.BAR_SECONDS] long. */
class RecSheet(val bars: List<Bar>, val items: List<List<RecItem>>)

/**
 * Turns the notes heard in a recording into bars, so it reads like a chart: each note a pill as long as
 * it sounds, a note held over a bar line joined across it, silence as rests (or blank, when brief).
 */
object RecordingSheet {
    const val BEATS = 4
    const val BAR_SECONDS = 2.0
    const val BAR_SAMPLES = (BAR_SECONDS * CLIP_RATE).toInt()
    private const val BEAT_SAMPLES = BAR_SAMPLES / BEATS
    /** Silence shorter than this is a breath between notes, drawn blank instead of as a rest. */
    private const val REST_SAMPLES = CLIP_RATE * 3 / 10

    fun build(notes: List<HeardNote>, total: Int): RecSheet {
        // Notes and the silences between them, covering the whole recording.
        val segs = ArrayList<Pair<IntRange, HeardNote?>>()
        var at = 0
        notes.sortedBy { it.start }.forEach { n ->
            val s = n.start.coerceIn(at, total); val e = n.end.coerceIn(s, total)
            if (s > at) segs += (at until s) to null
            if (e > s) segs += (s until e) to n
            at = e
        }
        if (at < total) segs += (at until total) to null

        val count = maxOf(1, (total + BAR_SAMPLES - 1) / BAR_SAMPLES)
        val bars = ArrayList<Bar>(count)
        val items = ArrayList<List<RecItem>>(count)
        var si = 0
        for (b in 0 until count) {
            val b0 = b * BAR_SAMPLES
            val b1 = b0 + BAR_SAMPLES
            val row = ArrayList<RecItem>()
            while (si < segs.size && segs[si].first.first < b1) {
                val (r, n) = segs[si]
                val s = maxOf(r.first, b0); val e = minOf(r.last + 1, b1)
                if (e - s > BEAT_SAMPLES / 50) {
                    val len = (e - s).toFloat() / BEAT_SAMPLES
                    val pn = n?.let { Pitch.firstPosition(it.midi) }
                    val span = when {
                        n == null -> Span(if (r.last + 1 - r.first >= REST_SAMPLES) Kind.REST else Kind.GAP, len)
                        // Out of first position: still a note, marked as one the chart can't finger.
                        pn == null -> Span(Kind.MISSING, len)
                        else -> Span(Kind.NOTE, len, pn, contFromPrev = r.first < b0, contToNext = r.last + 1 > b1)
                    }
                    row += RecItem(span, s, e, n)
                }
                if (r.last + 1 > b1) break // carries on into the next bar
                si++
            }
            // The last bar runs past the end of the recording: leave the rest of it blank.
            val filled = row.sumOf { (it.end - it.start).toDouble() }.toFloat() / BEAT_SAMPLES
            if (filled < BEATS - 0.02f) row += RecItem(Span(Kind.GAP, BEATS - filled), minOf(total, b1), minOf(total, b1), null)
            bars += Bar((b + 1).toString(), false, row.map { it.span }, emptyList(), BEATS.toFloat())
            items += row
        }
        return RecSheet(bars, items)
    }
}
