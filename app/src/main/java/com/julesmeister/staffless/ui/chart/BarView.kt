package com.julesmeister.staffless.ui.chart

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.julesmeister.staffless.chart.Bar
import com.julesmeister.staffless.chart.Explanation
import com.julesmeister.staffless.chart.PickupExplanation
import com.julesmeister.staffless.chart.explain
import com.julesmeister.staffless.chart.Kind
import com.julesmeister.staffless.chart.PNote
import com.julesmeister.staffless.chart.Span
import com.julesmeister.staffless.chart.formatBeats

/** One colour per violin string, low to high. */
fun stringColor(s: Char): Color = when (s) {
    'G' -> Color(0xFFE4572E)
    'D' -> Color(0xFFF2A33A)
    'A' -> Color(0xFF3FA796)
    else -> Color(0xFF4F6DB8) // E
}

private val Ink = Color(0xFF1F1B16)

/** Width of the bar-number column; the beat ruler uses it to line up with the bars. */
val BarLabelWidth = 38.dp
val BarLabelWidthCompact = 28.dp

@Composable
fun BarView(
    bar: Bar,
    beats: Int,
    modifier: Modifier = Modifier,
    showBow: Boolean = true,
    showSlurs: Boolean = true,
    compact: Boolean = false,
    /** When set, tapping a note or symbol explains it. */
    onExplain: ((Explanation) -> Unit)? = null,
) {
    val rowH = if (compact) 40.dp else 52.dp
    val grid = MaterialTheme.colorScheme.outlineVariant
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.width(if (compact) BarLabelWidthCompact else BarLabelWidth).height(rowH), contentAlignment = Alignment.CenterStart) {
            if (bar.pickup) {
                Text(
                    "P", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                        .explainOnTap(onExplain, RoundedCornerShape(50)) { PickupExplanation }
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                        .semantics { contentDescription = "Pickup bar" },
                )
            } else {
                Text(
                    bar.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = "Bar ${bar.label}" },
                )
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
        // Short notes get a minimum width so their letter and finger stay readable;
        // the space comes from the longer notes in the same bar.
        val widths = remember(bar.spans, maxWidth, compact) { spanWidths(bar.spans, maxWidth, if (compact) 40.dp else 46.dp) }
        Column(Modifier.fillMaxWidth()) {
            if (!compact) {
                // Bow marks and slur brackets sit in their own lane above the notes.
                Row(Modifier.fillMaxWidth().height(22.dp)) {
                    bar.spans.forEachIndexed { i, s ->
                        val slurColor = MaterialTheme.colorScheme.primary
                        Box(
                            Modifier.width(widths[i]).fillMaxHeight().drawBehind {
                                if (showSlurs && s.inSlur) {
                                    // A bracket that opens downward, hugging the notes it joins.
                                    val y = size.height - 5.dp.toPx()
                                    val tip = size.height - 1.dp.toPx()
                                    val x0 = if (s.slurStart) size.width * 0.12f else 0f
                                    val x1 = if (s.slurEnd) size.width * 0.88f else size.width
                                    val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                                    drawLine(slurColor, Offset(x0, y), Offset(x1, y), stroke.width, StrokeCap.Round)
                                    if (s.slurStart) drawLine(slurColor, Offset(x0, y), Offset(x0, tip), stroke.width, StrokeCap.Round)
                                    if (s.slurEnd) drawLine(slurColor, Offset(x1, y), Offset(x1, tip), stroke.width, StrokeCap.Round)
                                }
                            },
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            // The bow arrow / slur lane is tappable too: it explains the note below.
                            if (s.kind == Kind.NOTE && ((showBow && s.bow != null) || (showSlurs && s.inSlur))) {
                                Box(Modifier.fillMaxSize().explainOnTap(onExplain, RoundedCornerShape(8.dp)) { explain(s) })
                            }
                            if (showBow && s.bow != null) {
                                BowGlyph(
                                    down = s.bow == '↓', color = MaterialTheme.colorScheme.onSurface,
                                    size = 15.dp,
                                    modifier = Modifier.semantics { contentDescription = if (s.bow == '↓') "down bow" else "up bow" },
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(rowH).drawBehind {
                    // Faint beat lines, so the eye can read the pulse.
                    for (i in 1 until beats) {
                        val x = size.width * i / beats
                        drawLine(grid, Offset(x, 4.dp.toPx()), Offset(x, size.height - 4.dp.toPx()), 1.dp.toPx())
                    }
                },
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                bar.spans.forEachIndexed { i, s -> SpanView(s, compact, Modifier.width(widths[i]), onExplain) }
            }
        }
        }
    }
}

/**
 * Widths proportional to note length, except notes narrower than [min] are widened to it,
 * taking the room from the others. Falls back to plain proportions if the bar can't fit them all.
 */
internal fun spanWidths(spans: List<Span>, total: Dp, min: Dp): List<Dp> {
    val lens = spans.map { it.len.coerceAtLeast(0.05f) }
    val sum = lens.sum()
    val plain = lens.map { total * (it / sum) }
    val pinned = BooleanArray(spans.size)
    var w = plain
    repeat(spans.size) {
        var changed = false
        w.forEachIndexed { i, x -> if (!pinned[i] && spans[i].kind == Kind.NOTE && x < min) { pinned[i] = true; changed = true } }
        if (!changed) return w
        val fixed = min * pinned.count { it }
        if (fixed >= total) return plain
        val freeLen = lens.filterIndexed { i, _ -> !pinned[i] }.sum()
        if (freeLen <= 0f) return plain
        w = lens.mapIndexed { i, l -> if (pinned[i]) min else (total - fixed) * (l / freeLen) }
    }
    return w
}

@Composable
private fun SpanView(s: Span, compact: Boolean, modifier: Modifier, onExplain: ((Explanation) -> Unit)?) {
    when (s.kind) {
        Kind.GAP -> Box(modifier.fillMaxHeight())
        Kind.REST -> Box(modifier.fillMaxHeight().padding(3.dp).explainOnTap(onExplain, RoundedCornerShape(18.dp)) { explain(s) }, contentAlignment = Alignment.Center) {
            val c = MaterialTheme.colorScheme.outline
            Box(
                Modifier.width(14.dp).height(5.dp).background(c.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .semantics { contentDescription = "rest" },
            )
        }
        Kind.FERMATA -> Box(modifier.fillMaxHeight().padding(3.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(18.dp))
                    .explainOnTap(onExplain, RoundedCornerShape(18.dp)) { explain(s) }
                    .semantics { contentDescription = "pause" },
                contentAlignment = Alignment.Center,
            ) { FermataGlyph(MaterialTheme.colorScheme.onSurface, 22.dp) }
        }
        Kind.NOTE -> NoteCapsule(s, s.note!!, compact, modifier.fillMaxHeight().padding(3.dp), onExplain)
    }
}

@Composable
private fun NoteCapsule(s: Span, n: PNote, compact: Boolean, modifier: Modifier, onExplain: ((Explanation) -> Unit)?) {
    val tone = stringColor(n.string)
    val open = n.isOpen
    val page = MaterialTheme.colorScheme.background
    // Flat colour with a soft top-to-bottom gradient. Open strings are a light tint of the same colour.
    // Always opaque, so the beat lines behind never show through.
    // Both kinds shade the same way, lighter at the top and deeper at the bottom, so every pill
    // reads with the same depth (open strings must not look like bulges next to fingered notes).
    val top = if (open) tone.copy(alpha = 0.12f).compositeOver(page) else lerp(tone, Color.White, 0.16f)
    val bottom = if (open) tone.copy(alpha = 0.28f).compositeOver(page) else lerp(tone, Color.Black, 0.10f)
    val fill = Brush.verticalGradient(listOf(top, bottom))
    val onFill = if (open) lerp(tone, Ink, 0.55f) else if (tone.luminance() > 0.38f) Ink else Color.White
    val big = 22.dp
    val shape = RoundedCornerShape(
        topStart = if (s.contFromPrev) 4.dp else big, bottomStart = if (s.contFromPrev) 4.dp else big,
        topEnd = if (s.contToNext) 4.dp else big, bottomEnd = if (s.contToNext) 4.dp else big,
    )
    val desc = buildString {
        append(if (open) "open ${n.string} string" else "${n.string} string, finger ${n.finger}")
        when (n.shift) { 'L' -> append(", low"); 'H' -> append(", high") }
        append(", ${formatBeats(s.len)} beats")
        if (s.contFromPrev) append(", held from previous bar")
    }
    BoxWithConstraints(
        modifier
            .background(fill, shape)
            .explainOnTap(onExplain, shape) { explain(s) }
            .semantics(mergeDescendants = true) { contentDescription = desc },
    ) {
        val w: Dp = maxWidth
        // Wide pills read "A 2" on one line. Narrow ones (short notes like ¼ beat) stack the
        // letter above the number, so the string letter never disappears.
        val stacked = w < (if (compact) 28.dp else 32.dp)
        // Medium-width pills keep one line but use the smaller type, so they don't crowd.
        val snug = compact || w < 72.dp
        val letterSize = when { stacked -> if (compact) 10.sp else 12.sp; snug -> 14.sp; else -> 18.sp }
        val fingerSize = when { stacked -> if (compact) 16.sp else 20.sp; snug -> 20.sp; else -> 26.sp }
        val letter: @Composable () -> Unit = {
            Text(
                n.string.toString(), fontSize = letterSize, lineHeight = letterSize, fontWeight = FontWeight.Bold,
                color = onFill.copy(alpha = 0.78f),
            )
        }
        val finger: @Composable () -> Unit = {
            Text(
                n.finger.toString(), fontSize = fingerSize, lineHeight = fingerSize,
                fontWeight = FontWeight.Bold, color = onFill, textAlign = TextAlign.Center,
            )
        }
        val shift: @Composable () -> Unit = {
            if (n.shift != null) Text(
                n.shift.toString(), fontSize = if (stacked) 9.sp else 12.sp, lineHeight = if (stacked) 9.sp else 12.sp,
                fontWeight = FontWeight.Bold, color = onFill,
                modifier = Modifier.background(onFill.copy(alpha = 0.18f), RoundedCornerShape(50))
                    .padding(horizontal = if (stacked) 3.dp else 5.dp, vertical = 1.dp),
            )
        }
        if (stacked) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = if (w < 28.dp) 0.dp else 3.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                letter(); finger()
            }
        } else {
            Row(
                Modifier.fillMaxSize().padding(horizontal = if (snug) 4.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            ) {
                letter(); finger()
                // Wide pills carry the L/H as an inline badge; narrow ones get a corner tag below.
                if (!snug) shift()
            }
        }
        if (n.shift != null && (snug || stacked)) Text(
            n.shift.toString(), fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold,
            color = onFill.copy(alpha = 0.85f),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = if (w < 40.dp) 5.dp else 8.dp),
        )
        if (s.fermata) Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) { FermataGlyph(onFill, 14.dp) }
    }
}

@Composable
fun FermataGlyph(color: Color, size: Dp) {
    Canvas(Modifier.width(size).height(size * 0.75f)) {
        val sw = size.toPx() * 0.1f
        val arcH = this.size.height * 1.6f
        drawArc(color, 180f, 180f, false, Offset(sw, sw), Size(this.size.width - 2 * sw, arcH), style = Stroke(sw, cap = StrokeCap.Round))
        drawCircle(color, sw * 1.3f, Offset(this.size.width / 2, this.size.height * 0.62f))
    }
}

/** Makes a symbol tappable when [onExplain] is set; the ripple is clipped to [shape]. */
private fun Modifier.explainOnTap(onExplain: ((Explanation) -> Unit)?, shape: androidx.compose.ui.graphics.Shape, what: () -> Explanation): Modifier =
    if (onExplain == null) this
    else this.clip(shape).clickable(onClickLabel = "Explain") { onExplain(what()) }

/** A chart note pill on its own (legend, explanation card), not tappable. */
@Composable
fun NotePill(s: Span, modifier: Modifier = Modifier, compact: Boolean = true) {
    NoteCapsule(s, s.note!!, compact, modifier, null)
}

/** Bow direction drawn as an arrow with one consistent stroke: down = pull, up = push. */
@Composable
fun BowGlyph(down: Boolean, color: Color, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Canvas(modifier.width(size * 0.7f).height(size)) {
        val w = this.size.width; val h = this.size.height
        val sw = 2.dp.toPx()
        val tipY = if (down) h - sw else sw
        val tailY = if (down) sw else h - sw
        val head = w * 0.42f
        drawLine(color, Offset(w / 2, tailY), Offset(w / 2, tipY), sw, StrokeCap.Round)
        val dir = if (down) -1f else 1f
        drawLine(color, Offset(w / 2, tipY), Offset(w / 2 - head, tipY + dir * head), sw, StrokeCap.Round)
        drawLine(color, Offset(w / 2, tipY), Offset(w / 2 + head, tipY + dir * head), sw, StrokeCap.Round)
    }
}

/** The slur bracket on its own, for the legend. */
@Composable
fun SlurGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.width(34.dp).height(12.dp)) {
        val sw = 2.dp.toPx(); val y = this.size.height - sw
        drawLine(color, Offset(sw, y), Offset(this.size.width - sw, y), sw, StrokeCap.Round)
        drawLine(color, Offset(sw, y), Offset(sw, sw), sw, StrokeCap.Round)
        drawLine(color, Offset(this.size.width - sw, y), Offset(this.size.width - sw, sw), sw, StrokeCap.Round)
    }
}
