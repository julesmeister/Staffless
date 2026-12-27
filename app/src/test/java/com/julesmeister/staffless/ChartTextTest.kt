package com.julesmeister.staffless

import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.ChartText
import com.julesmeister.staffless.chart.PNote
import com.julesmeister.staffless.chart.row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartTextTest {
    @Test fun sharpsAndFlatsFollowTheFinger() {
        assertEquals("C♯", Pitch.spell(PNote('A', 2, null)))
        assertEquals('♯', Pitch.accidental(PNote('A', 2, null)))
        assertEquals("F♯", Pitch.spell(PNote('D', 2, null)))
        assertEquals("B♭", Pitch.spell(PNote('A', 1, 'L')))
        assertEquals('♭', Pitch.accidental(PNote('A', 1, 'L')))
        assertEquals("A♯", Pitch.spell(PNote('G', 1, 'H')))
        assertNull(Pitch.accidental(PNote('A', 1, null))) // B
        assertNull(Pitch.accidental(PNote('D', 2, 'L'))) // F
        assertNull(Pitch.accidental(PNote('E', 0, null)))
    }

    @Test fun cleanKeepsTheChartAndFingerNotesButDropsChatter() {
        val raw = "Here is your chart!\r\n\r\n**All 1st and 2nd fingers are low.**\r\n\r\n```text\r\nTITLE: Close To You\r\nBAR 1     2     3     4\r\n1   A2    -     A2 A1 A2 A3\r\n```\r\nLet me know if you need changes."
        val clean = ChartText.clean(raw)
        assertFalse(clean.contains("Here is"))
        assertFalse(clean.contains("Let me know"))
        assertFalse(clean.contains('\r'))
        assertTrue(clean.startsWith("All 1st and 2nd fingers are low."))
        assertEquals("Close To You", ChartText.title(clean))
        val chart = ChartParser.parse(clean)
        assertEquals(1, chart.bars.size)
        assertTrue(chart.intro.none { it.contains("TITLE", ignoreCase = true) })
    }

    @Test fun promptIsNotAChart() {
        assertTrue(ChartText.isPrompt(com.julesmeister.staffless.chart.conversionPrompt()))
        assertFalse(ChartText.isPrompt("BAR 1 2 3 4\n1 A2 - - -"))
    }

    @Test fun cutOffAnswerIsSpottedAndTheRestJoinsOn() {
        val h = row("BAR", "1", "2", "3", "4")
        val first = "Here is your chart:\n```\nTITLE: Song\n$h\n" + row("1", "E1", "E1", "E1", "E1") + "\n2   E1    [E4 1½ E"
        assertTrue(ChartText.looksCutOff(first))
        val had = ChartText.clean(first)
        assertTrue(had.startsWith("TITLE: Song")) // no chatter, even without a closing ```
        assertFalse(ChartText.looksCutOff("```\n$h\n" + row("1", "E1", "E1", "E1", "E1") + "\n```"))
        // The AI starts again at the cut bar: it replaces the broken line.
        val rest = "```\n$h\n" + row("2", "E1", "E2", "E3", "E4") + "\n" + row("3", "A1", "A1", "A1", "A1") + "\n```"
        val joined = ChartText.continueWith(had, ChartText.clean(rest))!!
        val bars = ChartParser.parse(joined)
        assertEquals(listOf("1", "2", "3"), bars.bars.map { it.label })
        assertEquals(emptyList<String>(), bars.warnings)
        // A whole new chart from bar 1 is not a continuation.
        assertNull(ChartText.continueWith(joined, ChartText.clean(rest.replace("\n2 ", "\n1 ").replace("\n3 ", "\n2 "))))
    }

    @Test fun theAiRemarksReachTheDoubleCheckList() {
        val h = row("BAR", "1", "2", "3", "4")
        val bar = row("1", "E1", "E1", "E1", "E1")
        // Said only in the reply, outside the code block: kept as a NOTE.
        val reply = "Here is your chart.\n```\n$h\n$bar\n```\nBar 29 has no final double barline, so bar 30 onward may be on another page."
        val clean = ChartText.clean(reply)
        assertTrue(clean.contains("NOTE: Bar 29 has no final double barline"))
        assertFalse(clean.contains("Here is your chart"))
        val c = ChartParser.parse(clean)
        assertEquals(listOf("AI note: Bar 29 has no final double barline, so bar 30 onward may be on another page."), c.warnings)
        // Written inside the chart, between bars, it doesn't read as lyrics.
        val inside = ChartParser.parse("$h\n$bar\nNOTE: continue from bar 30\n" + row("2", "E1", "E1", "E1", "E1"))
        assertEquals(listOf("AI note: continue from bar 30"), inside.warnings)
        assertEquals(emptyList<String>(), inside.melodyIssues)
    }
}
