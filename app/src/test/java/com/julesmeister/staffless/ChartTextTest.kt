package com.julesmeister.staffless

import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.ChartText
import com.julesmeister.staffless.chart.PNote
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
}
