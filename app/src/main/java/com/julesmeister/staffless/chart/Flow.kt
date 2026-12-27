package com.julesmeister.staffless.chart

/**
 * Finds the stretches of a chart that are right but dull to play alone (a note held for bars, the
 * same note over and over, bars of rest while another instrument has the tune) and builds a message
 * asking the other AI to turn just those into melody, lightly, in the same style.
 */
object Flow {

    /** One line per stretch, in bar order, e.g. "Bars 47–48: D1 over and over." */
    fun spots(chart: Chart): List<String> {
        val bars = chart.bars
        val out = mutableListOf<Pair<Int, String>>() // (bar index, text) so they sort in playing order

        // Long holds: a note (with its ties across barlines) lasting a whole bar or more.
        var i = 0
        val flat = bars.map { b -> b.spans.filter { it.kind == Kind.NOTE } }
        while (i < bars.size) {
            val start = bars[i].spans.firstOrNull { it.kind == Kind.NOTE && !it.contFromPrev && it.contToNext || it.kind == Kind.NOTE && !it.contFromPrev && it.len >= chart.beats - 0.02f }
            if (start == null) { i++; continue }
            var beats = start.len
            var end = i
            var cur: Span = start
            while (cur.contToNext && end + 1 < bars.size) {
                val next = bars[end + 1].spans.firstOrNull { it.kind == Kind.NOTE && it.contFromPrev } ?: break
                beats += next.len; end++; cur = next
            }
            if (beats >= chart.beats - 0.02f) out += i to "${range(bars, i, end)}: ${start.note!!.label} held for ${formatBeats(beats)} beats."
            i = end + 1
        }

        // The same note over and over: every note in the bar is one pitch, struck three times or more,
        // or one pitch filling two bars in a row.
        fun samePitch(k: Int): String? {
            val notes = flat[k]
            val labels = notes.map { it.note!!.label }.distinct()
            return labels.singleOrNull()
        }
        val reported = mutableSetOf<Int>()
        var k = 0
        while (k < bars.size) {
            val p = samePitch(k)
            val struck = flat[k].count { !it.contFromPrev }
            if (p == null || struck < 2) { k++; continue }
            var end = k
            while (end + 1 < bars.size && samePitch(end + 1) == p && flat[end + 1].count { !it.contFromPrev } >= 2) end++
            if (struck >= 3 || end > k) { out += k to "${range(bars, k, end)}: $p over and over."; reported += k..end }
            k = end + 1
        }

        // Too repetitive to mean much: one note is most of the bar (E0 seven times out of eight), or two
        // notes swap back and forth for a whole busy bar.
        for (b in bars.indices) {
            if (b in reported) continue
            val struck = flat[b].filter { !it.contFromPrev }.map { it.note!!.label }
            if (struck.size < 5) continue
            val (top, count) = struck.groupingBy { it }.eachCount().maxBy { it.value }
            val two = struck.distinct()
            when {
                count >= struck.size * 0.7f -> { out += b to "${range(bars, b, b)}: $top struck $count times out of ${struck.size}."; reported += b }
                two.size == 2 && struck.size >= 6 && struck.zipWithNext().all { (x, y) -> x != y } -> {
                    out += b to "${range(bars, b, b)}: ${two[0]} and ${two[1]} back and forth."; reported += b
                }
            }
        }

        // The same bar three or more times in a row.
        fun shape(b: Bar) = b.spans.map { Triple(it.kind, it.note?.label, kotlin.math.round(it.len * 100)) }
        var q = 0
        while (q < bars.size) {
            var end = q
            while (end + 1 < bars.size && flat[q].isNotEmpty() && shape(bars[end + 1]) == shape(bars[q])) end++
            if (end - q >= 2 && (q..end).none { it in reported }) out += q to "${range(bars, q, end)}: the same bar ${end - q + 1} times in a row."
            q = end + 1
        }

        // Bars with nothing to play, written out or as one rest line ("1-15 wait 15 bars").
        var r = 0
        while (r < bars.size) {
            if (bars[r].pickup || flat[r].isNotEmpty()) { r++; continue }
            var end = r
            while (end + 1 < bars.size && !bars[end + 1].pickup && flat[end + 1].isEmpty()) end++
            out += r to "${range(bars, r, end)}: no notes, only rests."
            r = end + 1
        }
        val restLines = chart.intro.map { -1 to it } + bars.flatMapIndexed { idx, b -> b.before.map { idx to it } }
        val rested = mutableSetOf<Int>()
        for ((idx, line) in restLines) {
            val m = ChartParser.multiRest.find(line.trim()) ?: continue
            val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toInt()
            if (b in a..a + 500) rested += a..b
            out += idx to "Bars $a–$b: rests (\"${line.trim()}\")."
        }
        ChartParser.missingBars(bars.map { it.label }, rested).forEach { out += Int.MAX_VALUE to it }

        return out.sortedBy { it.first }.map { it.second }.distinct()
    }

    /** The message for the AI: what to do, the spots, then the chart. */
    fun request(source: String, chart: Chart): String {
        val spots = spots(chart)
        return buildString {
            appendLine("This violin chart, made from the sheet photo I sent, is right but dull to play on its own in places:")
            appendLine("long held notes, the same note or figure over and over, and empty bars where another instrument has the tune.")
            appendLine("Rewrite only those spots so they sound like a melody. Keep every other bar exactly as it is.")
            appendLine()
            appendLine("HOW")
            appendLine("- Same format, same bar numbers, same number of beats in every bar.")
            appendLine("- Long held notes: keep the first note, then move gently around it (a step up or down and back, or an echo of the phrase before) instead of holding.")
            appendLine("- The same note over and over: give it a shape that fits the harmony and the tune, using notes near it.")
            appendLine("- Too repetitive (one note or a small figure again and again, or the same bar many times): keep the rhythm, but let the notes move. Follow the tune, or walk a short scale or arpeggio and come back.")
            appendLine("- Empty or rest bars: if you know this piece, play its melody there. If not, write a short, simple phrase in the same key that leads into the next bar.")
            appendLine("- Keep it light and singable: mostly quarter and half notes, first position, no fast runs. It must still sound like the same piece.")
            appendLine("- After each changed bar, add a line like: NOTE: bars 47-48 changed, the held D now moves.")
            appendLine("- Send the whole chart in one code block.")
            appendLine()
            appendLine("SPOTS")
            if (spots.isEmpty()) appendLine("- Any place that drags or stays on one note too long.") else spots.forEach { appendLine("- $it") }
            appendLine()
            appendLine("CHART")
            appendLine("```")
            appendLine(source.trim('\n'))
            append("```")
        }
    }

    private fun range(bars: List<Bar>, from: Int, to: Int): String =
        if (from == to) "Bar ${bars[from].label}" else "Bars ${bars[from].label}–${bars[to].label}"
}
