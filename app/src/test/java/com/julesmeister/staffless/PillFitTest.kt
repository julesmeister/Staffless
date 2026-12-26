package com.julesmeister.staffless

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.ui.chart.GlyphMetrics
import com.julesmeister.staffless.ui.chart.PillInset
import com.julesmeister.staffless.ui.chart.chartFingerSp
import com.julesmeister.staffless.ui.chart.fitPill
import com.julesmeister.staffless.ui.chart.minNoteWidth
import com.julesmeister.staffless.ui.chart.spanWidths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PillFitTest {
    // Roughly a bold sans at 2.5 px/dp: letters ~0.68 em wide, digits ~0.56 em.
    private val density = Density(2.5f, 1f)
    private val m = GlyphMetrics(letterPerSp = 1.7f, digitPerSp = 1.4f, pxPerSp = 2.5f)

    @Test fun wideNoteUsesMaxSize() {
        val fit = fitPill(400f, 115f, null, m, compact = false)
        assertFalse(fit.stacked)
        assertEquals(26f, fit.fingerSp, 0.01f)
    }

    @Test fun narrowNoteShrinksThenStacks() {
        val atMin = 15f * m.kInline
        assertFalse(fitPill(atMin, 115f, null, m, false).stacked)
        assertTrue(fitPill(atMin * 0.6f, 115f, null, m, false).stacked)
    }

    @Test fun sharedSizeFitsEveryNoteOfARealChart() {
        val chart = ChartParser.parse(javaClass.classLoader!!.getResource("close_to_you.txt")!!.readText())
        val barWidth = 330.dp
        val f = chartFingerSp(chart.bars, barWidth, m, false, density)
        val minW = minNoteWidth(m, false, density)
        chart.bars.forEach { b ->
            val widths = spanWidths(b.spans, barWidth, minW)
            b.spans.forEachIndexed { i, s ->
                if (s.note == null) return@forEachIndexed
                val inner = with(density) { (widths[i] - PillInset * 2).toPx() }
                assertTrue("bar ${b.label} note $i: ${f * m.kInline} > $inner", f * m.kInline <= inner + 0.5f)
            }
        }
    }
}
