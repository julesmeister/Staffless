package com.julesmeister.staffless

import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first chart the user pasted from the AI ("Close To You"), kept as a regression test. */
class RealChartTest {
    private val source = """
Key: F major (1 flat: Bb)
Low fingers: D2L, A1L, A2L, E1L, E2L
(Marked plain below; apply L to all)

BAR 1     2     3     4
P   .     .     A0*   A0*
2   A3    -     A2A2  A2A3
3   A0    -     -     A1A2
4   A3    -     A2    A1A0

5   E0    -     .     D2D3
6   A0    -     A0    A1A2
7   A3    -     -     -
8   -     .     A0    A0

9   A3    -     A2A2  A2A3
10  A0    -     -     A1A2
11  A3    -     A2    A1A0
12  E0    -     .     D2D3

13  A0    -     A0    A1A2
14  A3    -     -     -
15  .     .     .     .
16  .     .     .     .

17  A0A0  A1A1  A2A2  A2A3
18  A3A3  E0E0  E1E1  E0A3
19  A3A2  A1A0  A1A2  A3A2
20  A3    -     A0A0  A1A1
""".trimIndent()

    private val chart = ChartParser.parse(source)

    @Test fun parsesCleanly() {
        assertEquals(emptyList<String>(), chart.warnings)
        assertEquals(emptyList<String>(), chart.melodyIssues)
        assertEquals(listOf("P") + (2..20).map { it.toString() }, chart.bars.map { it.label })
        assertEquals(4, chart.beats)
    }

    @Test fun pairedNotesSplitTheBeat() {
        val bar2 = chart.bars.first { it.label == "2" }
        assertEquals(listOf("A3", "A2L", "A2L", "A2L", "A3"), bar2.spans.map { it.note?.label })
        assertEquals(listOf(2f, .5f, .5f, .5f, .5f), bar2.spans.map { it.len })
        assertEquals(8, chart.bars.first { it.label == "17" }.spans.size)
    }

    @Test fun pickupFermatasAndRests() {
        val p = chart.bars.first()
        assertTrue(p.pickup)
        assertTrue(p.spans.filter { it.kind == Kind.NOTE }.all { it.fermata })
        assertTrue(chart.bars.first { it.label == "15" }.spans.all { it.kind == Kind.REST })
    }

    @Test fun holdCarriesIntoNextBar() {
        val bar7 = chart.bars.first { it.label == "7" }
        assertTrue(bar7.spans.last().contToNext)
        assertTrue(chart.bars.first { it.label == "8" }.spans.first().contFromPrev)
    }

    @Test fun lowFingerHeaderMarksPlainNotes() {
        val notes = chart.bars.flatMap { it.spans }.mapNotNull { it.note }
        // A1, A2, D2, E1 are listed as low; A3 and D3 are not, and open strings never shift.
        assertTrue(notes.filter { it.string == 'A' && it.finger in 1..2 }.all { it.shift == 'L' })
        assertTrue(notes.filter { it.string == 'E' && it.finger == 1 }.all { it.shift == 'L' })
        assertTrue(notes.filter { it.finger == 3 || it.finger == 0 }.all { it.shift == null })
    }

    @Test fun explicitMarkBeatsHeader() {
        val c = ChartParser.parse("Low fingers: A2L\n\nBAR 1     2     3     4\n1   A2H   -     A2    -")
        assertEquals(listOf('H', 'L'), c.bars.single().spans.map { it.note?.shift })
    }
}
