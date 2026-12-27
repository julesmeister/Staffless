package com.julesmeister.staffless.chart

/** A violin note: string letter (G D A E), finger 0-4 (0 = open) and an optional L/H shift marker. */
data class PNote(val string: Char, val finger: Int, val shift: Char?) {
    val isOpen: Boolean get() = finger == 0
    val label: String get() = "$string$finger${shift ?: ""}"
}

/** GAP: silence before a pickup. MISSING: a beat the chart should fill but doesn't, or a note marked ? as unreadable. */
enum class Kind { NOTE, REST, FERMATA, GAP, MISSING }

/** One visual block in a bar: a note (holds already merged in), rest, fermata or empty gap. */
data class Span(
    val kind: Kind,
    val len: Float,
    val note: PNote? = null,
    val contFromPrev: Boolean = false,
    val contToNext: Boolean = false,
    val bow: Char? = null,
    val slurStart: Boolean = false,
    val slurEnd: Boolean = false,
    val inSlur: Boolean = false,
    val fermata: Boolean = false,
)

data class Bar(
    val label: String,
    val pickup: Boolean,
    val spans: List<Span>,
    /** Free-text lines that sat just above this bar (e.g. "Repeat", "Coda"). */
    val before: List<String>,
    /** Beats actually written (rests, holds and notes; gaps excluded). */
    val total: Float,
)

data class Chart(
    val beats: Int,
    /** Lines before the first bar: finger notes and so on. */
    val intro: List<String>,
    val bars: List<Bar>,
    val warnings: List<String>,
    /** Signs the text holds more than one melody line: lyrics, chord names, a bar written twice in a row. */
    val melodyIssues: List<String> = emptyList(),
)

/** Builds one fixed-width chart line: 4-char label, then 6-char beat columns. */
fun row(label: String, vararg cells: String): String =
    (label.padEnd(4) + cells.joinToString("") { it.padEnd(6) }).trimEnd()

fun formatBeats(x: Float): String {
    val whole = x.toInt()
    val frac = x - whole
    val f = when {
        kotlin.math.abs(frac) < 0.02f -> ""
        kotlin.math.abs(frac - 0.25f) < 0.02f -> "¼"
        kotlin.math.abs(frac - 0.5f) < 0.02f -> "½"
        kotlin.math.abs(frac - 0.75f) < 0.02f -> "¾"
        else -> return "%.2f".format(x)
    }
    return if (whole == 0 && f.isNotEmpty()) f else "$whole$f"
}
