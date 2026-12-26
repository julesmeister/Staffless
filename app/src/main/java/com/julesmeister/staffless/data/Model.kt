package com.julesmeister.staffless.data

import com.julesmeister.staffless.chart.row
import java.util.UUID

/** A saved chart. [source] is the pasted text exactly as the other AI produced it. */
data class Sheet(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val source: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

object Samples {
    val exampleSource: String = listOf(
        "Fingers: 1 and 2 are low. 3 is high.",
        "A2 is high in bar 2 only (A2H), low elsewhere.",
        "",
        row("BAR", "1", "2", "3", "4"),
        row("", "", "", "↓", "↑"),
        row("P", "", "", "D0", "D0"),
        row("", "↓", "", "↑", ""),
        row("1", "G0", "-", "A0", "-"),
        row("", "↓", "↑", "↓", ""),
        row("2", "A1", "A2L", "[A2¾ A1¼]", "A0"),
        row("3", "(D1", "-", "D1)", "D0"),
        row("4", "D0", "A0", "*", "."),
        "",
        row("5", "G0 A0", "D1", "-", "G0"),
        row("6", "D1", "-", "-", "-"),
        row("7", "A2H", "-", "A1", "-"),
        row("8", "G0", "-", "-", "*"),
    ).joinToString("\n")

    fun example() = Sheet(title = "Example chart", source = exampleSource)
}
