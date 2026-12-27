package com.julesmeister.staffless.chart

/** One labelled fact in an explanation, e.g. "Length" -> "2 beats". */
data class Fact(val label: String, val value: String)

/**
 * What a tapped symbol means: a title, a one-line summary, and short labelled facts.
 * [span] is the tapped note, so the card can show the same pill the chart does.
 */
data class Explanation(val title: String, val summary: String, val facts: List<Fact>, val span: Span? = null)

private val stringNames = mapOf('G' to "G, the lowest string", 'D' to "D string", 'A' to "A string", 'E' to "E, the highest string")

fun beatsText(len: Float): String {
    val f = formatBeats(len)
    return if (f == "1") "1 beat" else "$f beats"
}

/** Explains one note, rest or pause, including its bow mark and slur. */
fun explain(s: Span): Explanation = when (s.kind) {
    Kind.NOTE -> explainNote(s, s.note!!)
    Kind.REST -> Explanation(
        "Rest", "Stay silent and keep counting.",
        listOf(Fact("Length", beatsText(s.len))), s,
    )
    Kind.FERMATA -> Explanation(
        "Pause", "Wait longer than one beat before going on.",
        listOf(Fact("How long", "Up to you or your teacher. A recording helps.")), s,
    )
    Kind.GAP -> Explanation("Empty beat", "Nothing to play here yet.", emptyList(), s)
    Kind.MISSING -> Explanation(
        "Missing note", "The chart doesn't say what to play here. Check the sheet, or send the AI the fix-up request from the settings menu.",
        listOf(Fact("Length", beatsText(s.len))), s,
    )
}

private fun explainNote(s: Span, n: PNote): Explanation {
    val facts = mutableListOf<Fact>()
    facts += Fact("String", stringNames[n.string] ?: n.string.toString())
    facts += Fact(
        "Finger",
        if (n.isOpen) "None. Let the string ring open."
        else "${n.finger}, " + when (n.finger) { 1 -> "pointer"; 2 -> "middle"; 3 -> "ring"; else -> "pinky" },
    )
    val pitch = com.julesmeister.staffless.audio.Pitch
    pitch.midi(n)?.let { m ->
        val name = pitch.spell(n) + pitch.octave(m)
        facts += Fact(
            "Note",
            when (pitch.accidental(n)) {
                '♯' -> "$name, a sharp. The orange ♯ tile on the corner of the pill marks it."
                '♭' -> "$name, a flat"
                else -> name
            },
        )
    }
    when (n.shift) {
        'L' -> facts += Fact("Placement", "Low: a half step closer to the scroll." + if (n.finger == 2) " Touch finger 1." else "")
        'H' -> facts += Fact("Placement", "High: a half step closer to the bridge." + if (n.finger == 2) " Touch finger 3." else "")
    }
    facts += Fact(
        "Length",
        if (s.contFromPrev) "${beatsText(s.len)} more, held from the last bar. Don't replay it."
        else beatsText(s.len) + if (s.contToNext) ", and it carries into the next bar" else "",
    )
    when (s.bow) {
        '↓' -> facts += Fact("Bow", "Down: start near the frog and pull.")
        '↑' -> facts += Fact("Bow", "Up: start near the tip and push.")
    }
    when {
        s.slurStart -> facts += Fact("Slur", "Starts here. Play the bracketed notes in one bow.")
        s.slurEnd -> facts += Fact("Slur", "Ends here. Last note in the same bow.")
        s.inSlur -> facts += Fact("Slur", "Keep the same bow going.")
    }
    if (s.fermata) facts += Fact("Pause", "Hold this note longer than written.")

    val title = if (n.isOpen) "Open ${n.string}" else "${n.string} string, finger ${n.finger}"
    val summary = when (n.shift) {
        'L' -> "Low ${n.finger}"
        'H' -> "High ${n.finger}"
        else -> if (n.isOpen) "No finger down" else "Normal placement"
    } + " · " + beatsText(s.len)
    return Explanation(title, summary, facts, s)
}

val PickupExplanation = Explanation(
    "Pickup bar",
    "The tune starts before bar 1.",
    listOf(
        Fact("What to do", "Count the empty beats silently, then come in on the first note."),
    ),
)
