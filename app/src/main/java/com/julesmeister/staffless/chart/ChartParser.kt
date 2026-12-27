package com.julesmeister.staffless.chart

/**
 * Parses the beginner text chart: header notes, `BAR 1 2 3 4`, one bar per row, 4-char bar label,
 * 6-char beat columns, symbols `G1 D0 A2L`, `-` hold, `.` rest, `*` fermata, `( )` slur,
 * `[G0¾ G1¼]` explicit lengths, and a bow-mark line (↓ ↑) above the notes.
 *
 * It is forgiving about alignment (AI output drifts) and reports anything suspicious as warnings
 * instead of throwing.
 */
object ChartParser {
    private const val LABEL_W = 4
    private const val COL_W = 6

    private val labelRe = Regex("""^\s*(P|\d{1,3}[A-Za-z]?)(?=\s|$)""")
    private val token = Regex("""\[[^\]]*]|[()]|[GDAE][0-4][LH]?|[-–—.*]|\S""")
    private val multiRest = Regex(
        """^(?:bars?\s+)?(\d{1,3})\s*[-–—]\s*(\d{1,3})\b.*\b(wait|rest|rests|tacet|silent|silence|count)\b""", RegexOption.IGNORE_CASE,
    )
    private val aiNote = Regex("""^\**\s*NOTES?\s*\**\s*:\s*\**\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val noteRe = Regex("""^([GDAE])([0-4])([LH])?$""")
    private val groupItem = Regex("""([GDAE][0-4][LH]?|[-–—.*?])\s*((?:\d+)?(?:[¼½¾⅓⅔⅙⅛]|\.\d+|\d*\.\d+|/\d+)?)""")

    private enum class SK { NOTE, REST, FERMATA, HOLD, MISSING }
    private class Slot(val kind: SK, val note: PNote?, val start: Float, val len: Float) {
        var open = false
        var close = false
        var fermata = false
    }
    private class Item(val text: String, val pos: Int, val end: Int)
    private class SB(
        var kind: Kind, var len: Float, var note: PNote? = null, var contFromPrev: Boolean = false,
        var contToNext: Boolean = false, var slurStart: Boolean = false, var slurEnd: Boolean = false,
        var inSlur: Boolean = false, var fermata: Boolean = false, var bow: Char? = null,
    ) {
        fun freeze() = Span(kind, len, note, contFromPrev, contToNext, bow, slurStart, slurEnd, inSlur, fermata)
    }

    fun parse(text: String): Chart {
        val warnings = mutableListOf<String>()
        val intro = mutableListOf<String>()
        val bars = mutableListOf<Bar>()
        var beats = 4
        var pendingBefore = mutableListOf<String>()
        var pendingBows = listOf<Pair<Float, Char>>()
        var inSlur = false
        var lastSpan: SB? = null
        val allBuilders = mutableListOf<List<SB>>()
        val melodyIssues = mutableListOf<String>()
        val restBars = mutableSetOf<Int>()
        var lastLabel: String? = null
        fun isHeader(t: String) = t.startsWith("BAR", ignoreCase = true) && t.drop(3).isNotBlank() &&
            t.drop(3).all { it.isDigit() || it.isWhitespace() }
        // Without a BAR header, any line starting with a bar label counts. With one, bars start after it,
        // so notes like "1 = low finger" above the chart stay in the intro.
        var sawHeader = text.lines().none { isHeader(it.trim()) }

        for (raw in text.lines()) {
            val line = raw.trimEnd()
            if (line.isBlank() || line.trim().startsWith("```") || ChartText.isTitleLine(line)) continue
            val t = line.trim()
            // The AI's own remarks ("NOTE: bar 30 onward may be on another page") go on the double-check list.
            // "1-15  wait 15 bars": bars of rest in a row, written as one line. They're not missing.
            multiRest.find(t)?.let { r ->
                val a = r.groupValues[1].toInt(); val b = r.groupValues[2].toInt()
                if (b in a..a + 500) restBars += a..b
            }
            val remark = aiNote.find(t)
            if (remark != null) { warnings += "AI note: ${remark.groupValues[1].trim()}"; continue }
            if (isHeader(t)) {
                sawHeader = true
                val n = Regex("""\d+""").findAll(t).count()
                if (n > 0) beats = n
                continue
            }
            if (t.all { it == '↓' || it == '↑' || it.isWhitespace() }) {
                pendingBows = line.mapIndexedNotNull { i, c ->
                    if (c != '↓' && c != '↑') null else {
                        val rel = (i - LABEL_W).coerceAtLeast(0)
                        (rel / COL_W + if (rel % COL_W >= COL_W / 2) 0.5f else 0f) to c
                    }
                }
                continue
            }
            val m = if (sawHeader) labelRe.find(line) else null
            if (m == null) {
                if (bars.isEmpty()) intro += t else {
                    pendingBefore += t
                    notMelodyReason(t)?.let { melodyIssues += "After bar ${bars.last().label}: \"${t.take(40)}\" $it" }
                }
                continue
            }
            val label = m.groupValues[1].uppercase()
            // Repeats legitimately reuse bar numbers, but never twice in a row: that's a second part.
            if (label == lastLabel) melodyIssues += "Bar $label is written twice in a row, which looks like a second part (harmony)."
            lastLabel = label
            val pickup = label == "P"
            val offset = if (line.length >= LABEL_W && labelRe.matchEntire(line.substring(0, LABEL_W).trimEnd()) != null) LABEL_W
            else m.range.last + 2
            val body = if (line.length > offset) line.substring(offset) else ""

            val slots = parseBody(body, label, warnings)
            // Build spans in order, filling gaps.
            val spans = mutableListOf<SB>()
            var cursor = 0f
            var total = 0f
            for (s in slots.sortedBy { it.start }) {
                if (s.start - cursor > 0.02f) spans += SB(Kind.GAP, s.start - cursor)
                cursor = s.start + s.len
                total += s.len
                when (s.kind) {
                    SK.HOLD -> {
                        val last = spans.lastOrNull()
                        when {
                            last != null && last.kind != Kind.GAP -> {
                                last.len += s.len
                                if (s.close) { last.slurEnd = true; inSlur = false }
                            }
                            last == null && lastSpan != null && lastSpan.kind == Kind.NOTE -> {
                                lastSpan.contToNext = true
                                spans += SB(Kind.NOTE, s.len, lastSpan.note, contFromPrev = true, inSlur = inSlur)
                                if (s.close) { spans.last().slurEnd = true; inSlur = false }
                            }
                            else -> {
                                warnings += "Bar $label: a hold (-) has no note before it."
                                spans += SB(Kind.REST, s.len)
                            }
                        }
                    }
                    SK.REST -> spans += SB(Kind.REST, s.len).also { if (s.close) inSlur = false }
                    SK.FERMATA -> spans += SB(Kind.FERMATA, s.len)
                    SK.MISSING -> spans += SB(Kind.MISSING, s.len)
                    SK.NOTE -> {
                        val sb = SB(Kind.NOTE, s.len, s.note, fermata = s.fermata)
                        if (s.open) { inSlur = true; sb.slurStart = true }
                        sb.inSlur = inSlur
                        if (s.close) { sb.slurEnd = true; inSlur = false }
                        spans += sb
                    }
                }
                spans.lastOrNull { it.kind == Kind.NOTE }?.let { lastSpan = it }
                if (spans.lastOrNull()?.kind in setOf(Kind.REST, Kind.FERMATA, Kind.MISSING)) lastSpan = null
            }
            if (!pickup && beats - cursor > 0.02f) spans += SB(Kind.GAP, beats - cursor)

            // Bow marks: attach each arrow to the note that is sounding at that beat.
            var start = 0f
            val starts = spans.map { sb -> start.also { start += sb.len } }
            for ((beat, c) in pendingBows) {
                val i = spans.indices.firstOrNull { spans[it].kind == Kind.NOTE && starts[it] - 0.02f <= beat && beat < starts[it] + spans[it].len - 0.02f }
                if (i != null && !spans[i].contFromPrev) spans[i].bow = c
                else warnings += "Bar $label: bow mark ${c} has no note under it."
            }
            pendingBows = emptyList()

            if (!pickup && kotlin.math.abs(total - beats) > 0.02f) {
                warnings += "Bar $label adds up to ${formatBeats(total)} beats, expected $beats."
            } else if (pickup && total > beats + 0.02f) {
                warnings += "Pickup bar has ${formatBeats(total)} beats, more than $beats."
            }
            if (!pickup && total == 0f) warnings += "Bar $label is empty."
            // A short bar has holes: show them as missing, not as plain space, so they're easy to spot.
            if (!pickup && total < beats - 0.02f) spans.forEach { if (it.kind == Kind.GAP) it.kind = Kind.MISSING }
            if (slots.any { it.kind == SK.MISSING }) warnings += "Bar $label has a note marked ? (couldn't be read)."

            allBuilders += spans
            bars += Bar(label, pickup, emptyList(), pendingBefore, total) // spans filled in below
            pendingBefore = mutableListOf()
        }
        if (inSlur) warnings += "A slur ( was opened but never closed )."
        warnings += missingBars(bars.map { it.label }, restBars)
        if (bars.isEmpty()) warnings += "No bars found. Each bar needs a label like 1, 2 or P at the start of its line."
        // Freeze after all cross-bar flags (contToNext) are known.
        val defaults = defaultShifts(intro)
        val frozen = bars.mapIndexed { i, b -> b.copy(spans = allBuilders[i].map { applyShift(it.freeze(), defaults) }) }
        return Chart(beats, intro, frozen, warnings, melodyIssues.distinct())
    }

    private val chordLine = Regex("""^(\s*[A-G][#b♯♭]?(m|maj|min|dim|aug|sus|add)?\d*(/[A-G][#b♯♭]?)?)+\s*$""")
    private val notationWords = setOf(
        "repeat", "coda", "d.s.", "d.c.", "ds", "dc", "fine", "ending", "segno", "section", "bar", "bars",
        "unreadable", "cut", "page", "tempo", "slow", "fast", "rit", "fermata", "pause", "first", "second", "al",
    )

    /** Why a non-bar line inside the chart looks like it isn't part of a melody, or null if it's fine. */
    private fun notMelodyReason(t: String): String? {
        if (chordLine.matches(t) && t.any { it.isUpperCase() } && t.trim().length > 1) return "looks like chord names."
        val words = Regex("""[A-Za-z][A-Za-z'’-]*""").findAll(t).map { it.value.lowercase().trim('-') }.toList()
        if (words.size >= 3 && words.none { w -> notationWords.any { w.startsWith(it.trimEnd('.')) } }) return "looks like lyrics."
        return null
    }

    private fun parseBody(body: String, label: String, warnings: MutableList<String>): List<Slot> {
        // Place tokens into beat columns by position, then nudge any that landed in a full column.
        class Cell { val items = mutableListOf<Item>(); var group: Item? = null }
        val cols = mutableListOf<Cell>()
        var coveredUntil = 0
        var lastItem: Item? = null
        val markers = mutableMapOf<Item, Pair<Boolean, Boolean>>() // item -> (open, close)
        val fermataOn = mutableSetOf<Item>()
        var pendingOpen = false
        val order = mutableListOf<Item>()

        // AIs sometimes tack an accent or bow mark on a note ("E4^ 1½"). The chart has no symbol for it, so
        // drop it; a space keeps every column where it was.
        for (m in token.findAll(body.replace('^', ' ').replace('>', ' '))) {
            val txt = m.value
            when {
                txt == "(" -> pendingOpen = true
                txt == ")" -> {
                    val li = lastItem
                    if (li == null) warnings += "Bar $label: ) with nothing before it."
                    else markers[li] = (markers[li]?.first ?: false) to true
                }
                txt == "*" && lastItem != null && lastItem.end == m.range.first && noteRe.matches(lastItem.text) -> fermataOn += lastItem
                else -> {
                    val valid = txt.startsWith("[") || noteRe.matches(txt) || txt in setOf("-", "–", "—", ".", "*", "?")
                    if (!valid) { warnings += "Bar $label: couldn't read \"$txt\"."; continue }
                    val item = Item(txt, m.range.first, m.range.last + 1)
                    var c = (item.pos / COL_W).coerceAtLeast(coveredUntil)
                    while (true) {
                        while (cols.size <= c) cols += Cell()
                        val cell = cols[c]
                        if (cell.group != null || cell.items.size >= 2) c++ else break
                    }
                    val cell = cols[c]
                    if (txt.startsWith("[")) {
                        if (cell.items.isNotEmpty()) { c++; while (cols.size <= c) cols += Cell() }
                        cols[c].group = item
                    } else cols[c].items += item
                    if (pendingOpen) { markers[item] = true to (markers[item]?.second ?: false); pendingOpen = false }
                    lastItem = item
                    order += item
                    if (txt.startsWith("[")) {
                        val total = groupSlots(txt, c.toFloat(), label, mutableListOf()).sumOf { it.len.toDouble() }.toFloat()
                        coveredUntil = c + kotlin.math.ceil(total - 0.02f).toInt().coerceAtLeast(1)
                    }
                }
            }
        }

        val slots = mutableListOf<Slot>()
        val itemSlot = mutableMapOf<Item, Slot>()
        cols.forEachIndexed { c, cell ->
            val g = cell.group
            if (g != null) {
                val gs = groupSlots(g.text, c.toFloat(), label, warnings)
                slots += gs
                gs.firstOrNull()?.let { itemSlot[g] = it }
                if (gs.isNotEmpty()) itemSlot[g] = gs.last() // closers attach to the last slot
                markers[g]?.let { (o, _) -> if (o) gs.firstOrNull()?.open = true }
                markers[g]?.let { (_, cl) -> if (cl) gs.lastOrNull()?.close = true }
            } else {
                val n = cell.items.size
                cell.items.forEachIndexed { i, it ->
                    val s = slotFor(it.text, c + i.toFloat() / n, 1f / n) ?: return@forEachIndexed
                    markers[it]?.let { (o, cl) -> s.open = o; s.close = cl }
                    if (it in fermataOn) s.fermata = true
                    slots += s
                }
            }
        }
        return slots
    }

    private fun slotFor(sym: String, start: Float, len: Float): Slot? {
        val n = noteRe.matchEntire(sym)
        return when {
            n != null -> Slot(SK.NOTE, PNote(n.groupValues[1][0], n.groupValues[2].toInt(), n.groupValues[3].firstOrNull()), start, len)
            sym == "." -> Slot(SK.REST, null, start, len)
            sym == "*" -> Slot(SK.FERMATA, null, start, len)
            sym == "?" -> Slot(SK.MISSING, null, start, len)
            sym in setOf("-", "–", "—") -> Slot(SK.HOLD, null, start, len)
            else -> null
        }
    }

    /** `[G0¾ G1¼]` -> slots with explicit lengths in beats, starting at [start]. */
    private fun groupSlots(text: String, start: Float, label: String, warnings: MutableList<String>): List<Slot> {
        val inner = text.removePrefix("[").removeSuffix("]").replace("(", "").replace(")", "")
        val out = mutableListOf<Slot>()
        var at = start
        val found = groupItem.findAll(inner).toList()
        if (found.isEmpty()) warnings += "Bar $label: empty or unreadable group $text."
        for (m in found) {
            val len = parseLength(m.groupValues[2])
            if (len == null || len <= 0f) { warnings += "Bar $label: group $text needs a length after each symbol, like G0¾."; return emptyList() }
            slotFor(m.groupValues[1], at, len)?.let { out += it; at += len }
        }
        return out
    }

    /**
     * Bar numbers that never appear between the first and the last one, e.g. "Bars 14–16 are missing."
     * Repeats and endings jump around, but every printed bar is still written somewhere.
     */
    internal fun missingBars(labels: List<String>, rests: Set<Int> = emptySet()): List<String> {
        val nums = labels.mapNotNull { Regex("""^\d+""").find(it)?.value?.toInt() }.toSet() + rests
        if (nums.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        val first = nums.min()
        // Most sheets number from 1; some count the pickup (P) as bar 1. A later start means bars before
        // it are missing, or rests.
        val expected = if (labels.any { it == "P" }) 2 else 1
        if (first > expected) out += if (first == 2) "The chart starts at bar 2. Bar 1 is missing, or is a rest."
            else "The chart starts at bar $first. Bars 1–${first - 1} are missing, or are rests."
        val gone = (first..nums.max()).filter { it !in nums }
        if (gone.isEmpty()) return out
        val runs = mutableListOf<IntRange>()
        for (n in gone) if (runs.isNotEmpty() && runs.last().last == n - 1) runs[runs.lastIndex] = runs.last().first..n else runs += n..n
        val text = runs.joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" }
        out += if (gone.size == 1) "Bar $text is missing." else "Bars $text are missing."
        return out
    }

    private fun parseLength(s: String): Float? {
        if (s.isBlank()) return null
        val frac = mapOf('¼' to 0.25f, '½' to 0.5f, '¾' to 0.75f, '⅓' to 1f / 3, '⅔' to 2f / 3, '⅙' to 1f / 6, '⅛' to 0.125f)
        var rest = s
        var sum = 0f
        frac[rest.last()]?.let { sum += it; rest = rest.dropLast(1) }
        if (rest.isNotEmpty()) {
            val slash = rest.indexOf('/')
            sum += if (slash > 0) (rest.substring(0, slash).toFloatOrNull() ?: return null) / (rest.substring(slash + 1).toFloatOrNull() ?: return null)
            else rest.toFloatOrNull() ?: return null
        }
        return sum
    }

    /**
     * Header lines like "Low fingers: D2L, A1L, A2L" (or "High fingers: ...") say how a finger is
     * placed wherever the chart writes it plain. Returns (string, finger) -> 'L' or 'H'.
     */
    internal fun defaultShifts(intro: List<String>): Map<Pair<Char, Int>, Char> {
        val out = mutableMapOf<Pair<Char, Int>, Char>()
        val line = Regex("""^\s*(low|high)\s+fingers?\s*:(.*)$""", RegexOption.IGNORE_CASE)
        val token = Regex("""\b([GDAE])([1-4])([LH])?\b""")
        val spoken = mutableMapOf<Pair<Char, Int>, Char>()
        intro.forEach { l ->
            val m = line.find(l)
            if (m == null) { spoken.putAll(sentenceShifts(l)); return@forEach }
            val fallback = if (m.groupValues[1].equals("low", true)) 'L' else 'H'
            token.findAll(m.groupValues[2]).forEach { t ->
                out[t.groupValues[1][0] to t.groupValues[2].toInt()] = t.groupValues[3].firstOrNull() ?: fallback
            }
        }
        // A "Low fingers:" list is more exact than a sentence, so it wins.
        spoken.forEach { (k, v) -> out.putIfAbsent(k, v) }
        return out
    }

    private val ordinal = mapOf("first" to 1, "second" to 2, "third" to 3, "fourth" to 4)

    /**
     * Plain-English finger notes: "All 1st and 2nd fingers are low", "Low 2nd finger on the A and E strings",
     * "3rd finger is high on D". Lines about one bar are left alone; so is a clause that says both low and high.
     */
    internal fun sentenceShifts(line: String): Map<Pair<Char, Int>, Char> {
        val out = mutableMapOf<Pair<Char, Int>, Char>()
        if (Regex("""\bbars?\b|\bmeasures?\b""", RegexOption.IGNORE_CASE).containsMatchIn(line)) return out
        line.split(Regex("""[.;]|,\s*but\b|\bexcept\b""", RegexOption.IGNORE_CASE)).forEach { clause ->
            if (!Regex("""\bfingers?\b""", RegexOption.IGNORE_CASE).containsMatchIn(clause)) return@forEach
            val low = Regex("""\blow\b""", RegexOption.IGNORE_CASE).containsMatchIn(clause)
            val high = Regex("""\bhigh\b""", RegexOption.IGNORE_CASE).containsMatchIn(clause)
            if (low == high) return@forEach
            val shift = if (low) 'L' else 'H'
            val notes = Regex("""\b([GDAE])([1-4])\b""").findAll(clause).toList()
            if (notes.isNotEmpty()) {
                notes.forEach { out[it.groupValues[1][0] to it.groupValues[2].toInt()] = shift }
                return@forEach
            }
            val fingers = Regex("""\b([1-4])(?:st|nd|rd|th)?\b|\b(first|second|third|fourth)\b""", RegexOption.IGNORE_CASE)
                .findAll(clause).map { it.groupValues[1].toIntOrNull() ?: ordinal.getValue(it.groupValues[2].lowercase()) }.toSet()
            if (fingers.isEmpty()) return@forEach
            // "on the A and E strings": capital letters that lead up to the word "string".
            val named = Regex("""\b([GDAE])(?=(?:\s*(?:,|and|&|or)\s*[GDAE])*\s*strings?\b)""").findAll(clause).map { it.groupValues[1][0] } +
                Regex("""\bon\s+(?:the\s+)?([GDAE])\b""").findAll(clause).map { it.groupValues[1][0] }
            val strings = named.toSet().ifEmpty { setOf('G', 'D', 'A', 'E') }
            strings.forEach { s -> fingers.forEach { f -> out[s to f] = shift } }
        }
        return out
    }

    /** Marks a plain note with the header's L/H; a mark written on the note itself always wins. */
    private fun applyShift(s: Span, defaults: Map<Pair<Char, Int>, Char>): Span {
        val n = s.note ?: return s
        if (n.shift != null || defaults.isEmpty()) return s
        val shift = defaults[n.string to n.finger] ?: return s
        return s.copy(note = n.copy(shift = shift))
    }
}
