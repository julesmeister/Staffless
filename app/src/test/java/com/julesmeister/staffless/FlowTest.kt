package com.julesmeister.staffless

import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.Flow
import com.julesmeister.staffless.chart.row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowTest {
    private val h = row("BAR", "1", "2", "3", "4")

    @Test fun findsTheDullStretchesInPlayingOrder() {
        val text = listOf(
            h,
            "1-2  wait 2 bars",
            row("3", "A1", "A2", "A3", "E0"), // moves: fine
            row("4", "D1", "-", "-", "-"), // held into the next bar
            row("5", "-", "-", "D3", "D2"),
            row("6", "D1", "D1", "D1", "D1"), // one note, struck four times
            row("7", ".", ".", ".", "."), // nothing to play
            row("8", "A1", "A2", "A3", "E0"),
        ).joinToString("\n")
        val spots = Flow.spots(ChartParser.parse(text))
        assertEquals(
            listOf(
                "Bars 1–2: rests (\"1-2  wait 2 bars\").",
                "Bars 4–5: D1 held for 6 beats.",
                "Bar 6: D1 over and over.",
                "Bar 7: no notes, only rests.",
            ),
            spots,
        )
    }

    @Test fun requestCarriesTheSpotsAndTheWholeChart() {
        val text = "$h\n" + row("1", "A1", "A2", "A3", "E0") + "\n" + row("2", "D1", "D1", "D1", "D1")
        val req = Flow.request(text, ChartParser.parse(text))
        assertTrue(req.contains("- Bar 2: D1 over and over."))
        assertTrue(req.contains("NOTE:"))
        assertTrue(req.trimEnd().endsWith("```"))
        assertTrue(req.contains(row("2", "D1", "D1", "D1", "D1")))
    }

    @Test fun findsBarsThatRepeatTooMuch() {
        val text = listOf(
            h,
            // Hedwig bar 91: open E seven times out of eight.
            row("1", "E0 E0", "E0 E0", "E0 E0", "A3 E0"),
            row("2", "A1 A2", "A1 A2", "A1 A2", "A1 A2"), // two notes back and forth
            row("3", "A1", "A2", "A3", "E0"),
            row("4", "A1", "A2", "A3", "E0"),
            row("5", "A1", "A2", "A3", "E0"),
        ).joinToString("\n")
        assertEquals(
            listOf(
                "Bar 1: E0 struck 7 times out of 8.",
                "Bar 2: A1 and A2 back and forth.",
                "Bars 3–5: the same bar 3 times in a row.",
            ),
            Flow.spots(ChartParser.parse(text)),
        )
    }
}
