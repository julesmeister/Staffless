package com.julesmeister.staffless.chart

/**
 * Tidies what comes back from the other AI before it reaches the parser, and builds the text that
 * goes back to it. Chat answers wrap the chart in a code block with chatter around it, and copying
 * from a chat app can bring Windows line endings, non-breaking spaces and invisible characters.
 */
object ChartText {
    private val fence = Regex("```[^\n]*\n(.*?)```", RegexOption.DOT_MATCHES_ALL)
    private val remark = Regex(
        """\bbars?\s+\d|\bpages?\b|barline|cut off|unreadable|can'?t read|couldn'?t read|missing|continue from""",
        RegexOption.IGNORE_CASE,
    )
    private val titleLine = Regex("""^\s*\**\s*title\s*\**\s*[:=]\s*(.+)$""", RegexOption.IGNORE_CASE)

    /** True for a "TITLE: …" line, which the parser skips. */
    fun isTitleLine(line: String): Boolean = titleLine.containsMatchIn(line)

    /** The title the AI wrote on a "TITLE:" line, if any. */
    fun title(text: String): String? = text.lines().firstNotNullOfOrNull { l ->
        titleLine.find(l)?.groupValues?.get(1)?.trim()?.trim('*', '"', '“', '”', '`')?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Keeps the chart and drops the chat. With a code block, the longest block is the chart; finger
     * notes and the title said outside it are kept above it, the rest ("Here is your chart") goes.
     */
    fun clean(raw: String): String {
        val t = raw.replace("\r\n", "\n").replace('\r', '\n')
            .replace('\u00A0', ' ').replace('\u2007', ' ').replace('\u202F', ' ')
            .replace("\u200B", "").replace("\u200C", "").replace("\u200D", "").replace("\uFEFF", "")
        val blocks = fence.findAll(t).toList()
        // An answer cut off mid-chart has an opening ``` and no closing one: the chart is everything after it.
        if (blocks.isEmpty()) return (if (t.contains("```")) t.substringAfter("```").substringAfter('\n') else t).trim('\n')
        val chart = blocks.maxBy { it.groupValues[1].length }.groupValues[1].trimEnd()
        val outside = fence.replace(t, "\n").lines()
            .map { it.trim().trimStart('-', '*', '•', ' ').replace("**", "").trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { l ->
                when {
                    l.contains("finger", ignoreCase = true) || isTitleLine(l) -> l
                    // A remark about the sheet itself (a missing page, a bar it couldn't read) is kept as a NOTE.
                    remark.containsMatchIn(l) && !l.trimStart().startsWith("NOTE", ignoreCase = true) -> "NOTE: $l"
                    remark.containsMatchIn(l) -> l
                    else -> null
                }
            }
            .filter { it !in chart }
        return (outside + chart).joinToString("\n").trim('\n')
    }

    /**
     * The AI's answer stopped before the end: a code block that never closes, or a last bar line that
     * breaks off mid-symbol. Chat apps cut long answers; the user should ask the AI to continue.
     */
    fun looksCutOff(raw: String): Boolean {
        val t = raw.replace("\r\n", "\n")
        if (Regex("```").findAll(t).count() % 2 == 1) return true
        if (Regex("""continue from bar""", RegexOption.IGNORE_CASE).containsMatchIn(t)) return true
        val last = t.lines().lastOrNull { it.isNotBlank() && !it.trim().startsWith("```") }?.trimEnd() ?: return false
        return Regex("""(\[[^\]]*|\b[GDAE])$""").containsMatchIn(last) // "[E4 1½ E" or a lone string letter
    }

    /**
     * When [more] picks up where [existing] stopped (its first bar is the next one, or the same bar
     * written again because it was cut), returns the two joined; otherwise null. A cut last bar is
     * replaced by its complete copy.
     */
    fun continueWith(existing: String, more: String): String? {
        fun num(l: String) = Regex("""^\d+""").find(l)?.value?.toInt()
        val had = ChartParser.parse(existing).bars
        val next = ChartParser.parse(more).bars
        val last = had.lastOrNull()?.label ?: return null
        val lastNum = num(last) ?: return null
        val firstNum = next.firstOrNull()?.label?.let(::num) ?: return null
        if (firstNum != lastNum && firstNum != lastNum + 1) return null
        var lines = existing.trimEnd('\n').lines()
        if (firstNum == lastNum) {
            val i = lines.indexOfLast { Regex("""^\s*${Regex.escape(last)}(\s|$)""").containsMatchIn(it) }
            if (i >= 0) lines = lines.take(i)
        }
        // The continuation's own title and finger notes were already said; keep only its bars.
        val body = more.lines().dropWhile { l -> num(l.trim()) == null && !l.trim().startsWith("BAR", ignoreCase = true) }
        return (lines + body).joinToString("\n").trimEnd('\n')
    }

    /** The user pasted our own prompt instead of the AI's answer. */
    fun isPrompt(text: String): Boolean = text.contains("Convert the attached violin sheet")

    /** A message for the other AI: what's wrong, then the chart, so it can send a corrected one. */
    fun fixRequest(source: String, chart: Chart): String {
        val problems = (chart.warnings + chart.melodyIssues).distinct()
        return buildString {
            appendLine("This violin chart, made from the sheet photo I sent, has mistakes.")
            appendLine("Look at the photo again and fix them. Keep the same format and send the whole corrected chart in one code block.")
            appendLine()
            appendLine("PROBLEMS")
            if (problems.isEmpty()) appendLine("- Check every bar against the photo.") else problems.forEach { appendLine("- $it") }
            appendLine()
            appendLine("CHART")
            appendLine("```")
            appendLine(source.trim('\n'))
            append("```")
        }
    }
}
