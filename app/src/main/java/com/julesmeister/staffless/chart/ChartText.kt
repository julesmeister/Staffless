package com.julesmeister.staffless.chart

/**
 * Tidies what comes back from the other AI before it reaches the parser, and builds the text that
 * goes back to it. Chat answers wrap the chart in a code block with chatter around it, and copying
 * from a chat app can bring Windows line endings, non-breaking spaces and invisible characters.
 */
object ChartText {
    private val fence = Regex("```[^\n]*\n(.*?)```", RegexOption.DOT_MATCHES_ALL)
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
        if (blocks.isEmpty()) return t.trim('\n')
        val chart = blocks.maxBy { it.groupValues[1].length }.groupValues[1].trimEnd()
        val outside = fence.replace(t, "\n").lines()
            .map { it.trim().trimStart('-', '*', '•', ' ').replace("**", "").trim() }
            .filter { it.isNotEmpty() && (it.contains("finger", ignoreCase = true) || isTitleLine(it)) }
            .filter { it !in chart }
        return (outside + chart).joinToString("\n").trim('\n')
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
