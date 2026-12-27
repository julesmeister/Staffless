package com.julesmeister.staffless.chart

/**
 * The prompt the user gives another AI together with a photo of a violin sheet. Its output is the
 * text chart [ChartParser] reads. Keep the two in step: when the parser learns something new, say it here.
 */
/** What to capture from the sheet. Every choice still produces ONE line of notes; the app shows one line. */
enum class Part(val label: String, val hint: String, val promptText: String) {
    Melody(
        "Melody only", "The tune. Best for most sheets.",
        "- Melody only (Violin 1 if several). No harmony or lyrics.",
    ),
    Violin2(
        "Violin 2 part", "Only if you play second violin.",
        "- Violin 2 only. If there is no Violin 2, say so and stop. No other parts or lyrics.",
    ),
    Simplified(
        "Simplified melody", "The tune smoothed out, with no long drags or dull repeats.",
        "- Melody only (Violin 1 if several). No harmony or lyrics.\n" +
            "- Simplify for a beginner: drop grace notes and trills, and turn fast runs into their main beats.\n" +
            "- Keep it flowing. Never hold one note longer than a bar: keep the first note, then move gently around it (a step up or down and back).\n" +
            "- The same note or small figure again and again, or the same bar many times in a row: keep the rhythm, but let the notes follow the tune or walk a short scale and come back.\n" +
            "- Bars where the melody rests or is missing: if you know this piece, play its melody there. If not, a short simple phrase in the same key that leads into the next bar. Don't use 1-15 rest lines.\n" +
            "- Mostly quarter and half notes, first position. It must still sound like the same piece.\n" +
            "- Every bar you changed or simplified gets a NOTE: line, like NOTE: bars 47-48 changed, the held D now moves.",
    ),
}

/** The full prompt for [part]. Only the PART section changes. */
fun conversionPrompt(part: Part = Part.Melody): String =
    CONVERSION_PROMPT.replace(Part.Melody.promptText, part.promptText)

const val CONVERSION_PROMPT = """Convert the attached violin sheet into a beginner chart, as text in one code block.

PART
- Melody only (Violin 1 if several). No harmony or lyrics.

LAYOUT
- First line: TITLE: and the title printed on the sheet.
- One bar per row, read left to right.
- Header: BAR 1 2 3 4 (the numbers are beats, in 4/4). For other time signatures, use that many beat columns.
- Bar number column: 4 characters. Each beat column: 6 characters.
- Max 35 characters per line.
- Blank line every 4 bars.
- Label a pickup bar P and put its notes on the correct beats.

SYMBOLS
- String + finger: G1, D0, A2, E3. 0 = open.
- One symbol in a column = 1 beat.
- Two symbols = half a beat each.
- - keep holding (also over ties and barlines)
- . wait (rest)
- Several whole bars of rest in a row: one line, like 1-15 rest
- * pause (fermata)
- ? a note you can't read. Never guess.
- ( ) slur, only where printed. A curve joining the SAME note is a tie: use - instead.
- ↓ ↑ on a line above the note, only where printed.
- For 16ths, dotted notes and triplets, use [ ] with each length in beats, written right after the note: [G0¾ G1¼], [E4 1½ E4½]
- No other marks: no accents, ^, >, dynamics or bowing letters.

FINGERS
- Apply key signature and accidentals. An accidental lasts to the barline.
- Above the chart, say which fingers are low or high. If one finger on a string changes, mark that note L or H (A2L, A2H).

ORDER
- Write every bar in playing order, including repeats, endings, D.S. and Coda. Keep the printed bar numbers. Never write "same as".

CHECK BEFORE ANSWERING
- Zoom in on the image if you can.
- Every bar adds up to the time signature.
- No bar is skipped.
- Anything you're unsure of goes INSIDE the code block on its own line starting NOTE:, never only in your reply.
  NOTE: no final barline after bar 29, the piece may go on to another page
  NOTE: bar 12 beat 3 is smudged
- If the answer gets too long, stop at the end of a bar and add NOTE: continue from bar N. Never stop mid-bar."""
