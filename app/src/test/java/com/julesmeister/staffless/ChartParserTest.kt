package com.julesmeister.staffless

import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.Kind
import com.julesmeister.staffless.chart.row
import com.julesmeister.staffless.data.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartParserTest {
    @Test fun fingerSentences() {
        fun s(l: String) = ChartParser.sentenceShifts(l)
        val all = s("All 1st and 2nd fingers are low.")
        assertEquals(8, all.size)
        assertEquals('L', all['A' to 1]); assertEquals('L', all['G' to 2])
        assertEquals(setOf('A' to 2, 'E' to 2), s("Low 2nd finger on the A and E strings").keys)
        assertEquals(mapOf(('D' to 3) to 'H'), s("3rd finger is high on D"))
        assertEquals(emptyMap<Pair<Char, Int>, Char>(), s("Bar 12: 2nd finger is high"))
        assertEquals(emptyMap<Pair<Char, Int>, Char>(), s("Watch the low and high 2nd fingers"))
        // The chart then shows (and plays) plain A2 as low.
        val c = ChartParser.parse("All 1st and 2nd fingers are low.\n\nBAR 1     2     3     4\n1   A2    A1    A3    A2H")
        assertEquals(listOf('L', 'L', null, 'H'), c.bars[0].spans.map { it.note?.shift })
    }

    @Test fun accentMarksAreIgnoredAndGroupsWarnOnce() {
        // As an AI wrote Swan Lake bar 12: a ^ after the note, the length after a space.
        val c = ChartParser.parse(row("BAR", "1", "2", "3", "4") + "\n" + row("1", "E1", "E0", "[E4^ 1½ E4 ½]", ""))
        assertEquals(emptyList<String>(), c.warnings)
        assertEquals(listOf(1f, 1f, 1.5f, 0.5f), c.bars.single().spans.map { it.len })
        val bad = ChartParser.parse(row("BAR", "1", "2", "3", "4") + "\n" + row("1", "[E4 E2]", "", "E1", "E1"))
        assertEquals(1, bad.warnings.count { "needs a length" in it })
    }

    @Test fun incompleteBarsShowWhatIsMissing() {
        val h = row("BAR", "1", "2", "3", "4") + "\n"
        // A short bar: its empty beats become missing-note pills, not blank space.
        val short = ChartParser.parse(h + row("1", "E1", "E2"))
        assertEquals(listOf(Kind.NOTE, Kind.NOTE, Kind.MISSING), short.bars.single().spans.map { it.kind })
        // ? is a note the AI couldn't read: it keeps its beat and is flagged.
        val unread = ChartParser.parse(h + row("1", "E1", "?", "E2", "E3"))
        assertEquals(Kind.MISSING, unread.bars.single().spans[1].kind)
        assertTrue(unread.warnings.any { "marked ?" in it })
        // Bars skipped in the numbering are named, in runs.
        val skipped = ChartParser.parse(h + listOf(1, 2, 5, 6, 8).joinToString("\n") { row("$it", "E1", "E1", "E1", "E1") })
        assertTrue(skipped.warnings.contains("Bars 3–4, 7 are missing."))
        val late = ChartParser.parse(h + row("16", "E1", "E1", "E1", "E1"))
        assertTrue(late.warnings.contains("The chart starts at bar 16. Bars 1–15 are missing, or are rests."))
        // Unless the AI wrote them as one line of rest, as it did for Hedwig.
        val rested = ChartParser.parse(h + "1-15  wait 15 bars\n" + row("16", "E1", "E1", "E1", "E1"))
        assertEquals(emptyList<String>(), rested.warnings)
        // A pickup's empty start stays plain space.
        val p = ChartParser.parse(h + row("P", "", "", "", "D0"))
        assertEquals(Kind.GAP, p.bars.single().spans[0].kind)
    }

    @Test fun exampleParsesWithoutWarnings() {
        val c = ChartParser.parse(Samples.exampleSource)
        assertEquals(emptyList<String>(), c.warnings)
        assertEquals(4, c.beats)
        assertEquals(listOf("P", "1", "2", "3", "4", "5", "6", "7", "8"), c.bars.map { it.label })
        assertEquals(2, c.intro.size)
    }

    @Test fun pickupIsPlacedOnItsBeats() {
        val c = ChartParser.parse(row("BAR", "1", "2", "3", "4") + "\n" + row("P", "", "", "D0", "D0"))
        val p = c.bars.single()
        assertTrue(p.pickup)
        assertEquals(listOf(Kind.GAP, Kind.NOTE, Kind.NOTE), p.spans.map { it.kind })
        assertEquals(2f, p.spans[0].len, 0.01f)
        assertTrue(c.warnings.isEmpty())
    }

    @Test fun holdsMergeAndCarryAcrossBarlines() {
        val c = ChartParser.parse(
            row("BAR", "1", "2", "3", "4") + "\n" + row("1", "G0", "-", "A0", "-") + "\n" + row("2", "-", "D1", "-", "-"),
        )
        assertTrue(c.warnings.isEmpty())
        val a = c.bars[0].spans
        assertEquals(2f, a[0].len, 0.01f)
        assertEquals(2f, a[1].len, 0.01f)
        assertTrue(a[1].contToNext)
        val b = c.bars[1].spans
        assertTrue(b[0].contFromPrev)
        assertEquals("A0", b[0].note?.label)
    }

    @Test fun halvesBracketsAndShift() {
        val c = ChartParser.parse(row("BAR", "1", "2", "3", "4") + "\n" + row("1", "G0 A0", "[A2¾ A1¼]", "A2L", "-"))
        assertTrue(c.warnings.toString(), c.warnings.isEmpty())
        val s = c.bars[0].spans
        assertEquals(listOf(0.5f, 0.5f, 0.75f, 0.25f, 2f), s.map { it.len })
        assertEquals('L', s[4].note?.shift)
    }

    @Test fun slursAndBowsAttach() {
        val c = ChartParser.parse(
            row("BAR", "1", "2", "3", "4") + "\n" + row("", "↓", "", "↑", "") + "\n" + row("1", "(D1", "-", "D1)", "D0"),
        )
        val s = c.bars[0].spans
        assertTrue(s[0].slurStart && s[0].inSlur)
        assertTrue(s[1].slurEnd)
        assertEquals('↓', s[0].bow)
        assertEquals('↑', s[1].bow)
        assertNull(s[2].bow)
    }

    @Test fun exampleIsMelodyOnly() {
        assertTrue(ChartParser.parse(Samples.exampleSource).melodyIssues.isEmpty())
    }

    @Test fun harmonyLyricsAndChordsAreFlagged() {
        val text = listOf(
            row("BAR", "1", "2", "3", "4"),
            row("1", "G0", "-", "A0", "-"),
            row("1", "D0", "-", "D1", "-"),
            "Twin-kle twin-kle lit-tle star",
            "G   C   D7   G",
            "Repeat from bar 1",
            row("2", "G0", "-", "A0", "-"),
        ).joinToString("\n")
        val issues = ChartParser.parse(text).melodyIssues
        assertEquals(issues.toString(), 3, issues.size)
        assertTrue(issues[0].contains("twice"))
        assertTrue(issues[1].contains("lyrics"))
        assertTrue(issues[2].contains("chord"))
    }

    @Test fun shortBarWarns() {
        val c = ChartParser.parse(row("BAR", "1", "2", "3", "4") + "\n" + row("1", "G0", "A0", "D1"))
        assertTrue(c.warnings.single().contains("3 beats"))
    }
}
