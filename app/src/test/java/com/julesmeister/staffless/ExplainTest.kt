package com.julesmeister.staffless

import com.julesmeister.staffless.chart.Kind
import com.julesmeister.staffless.chart.PNote
import com.julesmeister.staffless.chart.Span
import com.julesmeister.staffless.chart.explain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplainTest {
    private fun fact(e: com.julesmeister.staffless.chart.Explanation, label: String) =
        e.facts.single { it.label == label }.value

    @Test fun lowSecondFingerWithBowAndSlur() {
        val e = explain(Span(Kind.NOTE, 2f, PNote('A', 2, 'L'), bow = '↓', slurStart = true, inSlur = true))
        assertEquals("A string, finger 2", e.title)
        assertEquals("Low 2 · 2 beats", e.summary)
        assertEquals(listOf("String", "Finger", "Note", "Placement", "Length", "Bow", "Slur"), e.facts.map { it.label })
        assertTrue(fact(e, "Note").startsWith("C5")) // low 2 on A is C natural
        assertTrue(fact(e, "Placement").contains("Touch finger 1"))
        assertTrue(fact(e, "Bow").startsWith("Down"))
        assertTrue(fact(e, "Slur").startsWith("Starts"))
    }

    @Test fun openStringHeldFromPreviousBar() {
        val e = explain(Span(Kind.NOTE, 1f, PNote('G', 0, null), contFromPrev = true))
        assertEquals("Open G", e.title)
        assertTrue(fact(e, "Length").contains("Don't replay"))
        assertTrue(fact(e, "Finger").startsWith("None"))
    }

    @Test fun restAndPause() {
        assertEquals("½ beats", fact(explain(Span(Kind.REST, 0.5f)), "Length"))
        assertEquals("Pause", explain(Span(Kind.FERMATA, 1f)).title)
    }
}
