package com.julesmeister.staffless

import com.julesmeister.staffless.audio.CLIP_RATE
import com.julesmeister.staffless.audio.HeardNote
import com.julesmeister.staffless.chart.Kind
import com.julesmeister.staffless.chart.RecordingSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingSheetTest {
    private val bar = RecordingSheet.BAR_SAMPLES

    @Test fun aNoteHeldOverTheBarLineIsJoinedAcrossIt() {
        val total = bar * 2
        val notes = listOf(HeardNote(bar / 2, bar + bar / 4, 69))
        val sheet = RecordingSheet.build(notes, total)
        assertEquals(2, sheet.bars.size)
        val first = sheet.bars[0].spans
        val second = sheet.bars[1].spans
        assertEquals(Kind.REST, first[0].kind) // a full second of silence first
        assertTrue(first.last().kind == Kind.NOTE && first.last().contToNext)
        assertTrue(second.first().kind == Kind.NOTE && second.first().contFromPrev)
        // Every bar adds up to four beats.
        sheet.bars.forEach { b -> assertEquals(4f, b.spans.sumOf { it.len.toDouble() }.toFloat(), 0.01f) }
    }

    @Test fun briefSilenceIsBlankAndItemsCoverTheirSamples() {
        val n1 = HeardNote(0, CLIP_RATE / 2, 69)
        val n2 = HeardNote(CLIP_RATE / 2 + CLIP_RATE / 10, CLIP_RATE, 71)
        val sheet = RecordingSheet.build(listOf(n1, n2), bar)
        val kinds = sheet.bars[0].spans.map { it.kind }
        assertEquals(listOf(Kind.NOTE, Kind.GAP, Kind.NOTE, Kind.REST), kinds)
        val items = sheet.items[0]
        assertEquals(n2, items[2].heard)
        assertEquals(n2.start, items[2].start)
    }

    @Test fun theLastBarIsPaddedToFullLength() {
        val sheet = RecordingSheet.build(emptyList(), bar + bar / 2)
        assertEquals(2, sheet.bars.size)
        assertEquals(4f, sheet.bars[1].spans.sumOf { it.len.toDouble() }.toFloat(), 0.01f)
    }
}
