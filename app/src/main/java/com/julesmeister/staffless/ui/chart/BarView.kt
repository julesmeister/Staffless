package com.julesmeister.staffless.ui.chart

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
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

/** The note sounding right now during playback (compared by identity), or null. */
val LocalPlayingSpan = androidx.compose.runtime.compositionLocalOf<Span?> { null }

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
    /** One finger-number size shared by the whole chart (see [chartFingerSp]); null = fit this bar alone. */
    fingerSp: Float? = null,
) {
    val rowH = noteRowH(compact)
    val metrics = rememberGlyphMetrics()
    val density = LocalDensity.current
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
        val minW = remember(metrics, compact) { minNoteWidth(metrics, compact, density) }
        val widths = remember(bar.spans, maxWidth, minW) { spanWidths(bar.spans, maxWidth, minW) }
        val barSp = fingerSp ?: remember(widths, metrics) { barFingerSp(bar.spans, widths, metrics, compact, density) }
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
                bar.spans.forEachIndexed { i, s -> SpanView(s, compact, Modifier.width(widths[i]), onExplain, barSp) }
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
private fun SpanView(s: Span, compact: Boolean, modifier: Modifier, onExplain: ((Explanation) -> Unit)?, fingerSp: Float?) {
    when (s.kind) {
        Kind.GAP -> Box(modifier.fillMaxHeight())
        // A hole in the chart: a soft rose pill with a question mark, the colour of the double-check card.
        Kind.MISSING -> Box(modifier.fillMaxHeight().padding(PillInset), contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(18.dp)
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f), shape)
                    .explainOnTap(onExplain, shape) { explain(s) }
                    .semantics { contentDescription = "missing note" },
                contentAlignment = Alignment.Center,
            ) {
                Text("?", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.6f))
            }
        }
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
        Kind.NOTE -> NoteCapsule(s, s.note!!, compact, modifier.fillMaxHeight().padding(PillInset), onExplain, fingerSp)
    }
}

@Composable
private fun NoteCapsule(s: Span, n: PNote, compact: Boolean, modifier: Modifier, onExplain: ((Explanation) -> Unit)?, fingerSp: Float? = null) {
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
        if (com.julesmeister.staffless.audio.Pitch.accidental(n) == '♯') append(", sharp")
        append(", ${formatBeats(s.len)} beats")
        if (s.contFromPrev) append(", held from previous bar")
    }
    // While playing: a soft halo in the string's colour around the sounding note, and a slight lift.
    val sharp = !s.contFromPrev && com.julesmeister.staffless.audio.Pitch.accidental(n) == '♯'
    val playing = LocalPlayingSpan.current === s
    val lift by androidx.compose.animation.core.animateFloatAsState(if (playing) 1f else 0f, label = "playing")
    BoxWithConstraints(
        modifier
            .graphicsLayer { val k = 1f + 0.06f * lift; scaleX = k; scaleY = k }
            .drawBehind {
                if (lift > 0f) {
                    // Stacked, fading layers read as a soft glow, not an outline.
                    for ((dp, a) in listOf(7f to 0.07f, 5f to 0.09f, 3f to 0.12f, 1.5f to 0.14f)) {
                        val grow = dp.dp.toPx()
                        drawRoundRect(
                            tone.copy(alpha = a * lift),
                            topLeft = androidx.compose.ui.geometry.Offset(-grow, -grow),
                            size = androidx.compose.ui.geometry.Size(size.width + 2 * grow, size.height + 2 * grow),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(big.toPx() + grow),
                        )
                    }
                }
            }
            // Sharps: a ♯ tile in a notch on the note's top-left corner, outside the pill and above
            // its neighbours. Drawn before the clip below, so nothing cuts it off. Once per note.
            .drawWithContent {
                drawContent()
                if (sharp) drawSharpDot(Offset(SharpCenter.toPx(), SharpCenter.toPx()))
            }
            .background(fill, if (sharp) SharpNotch(shape) else shape)
            .explainOnTap(onExplain, shape) { explain(s) }
            .semantics(mergeDescendants = true) { contentDescription = desc },
    ) {
        val metrics = rememberGlyphMetrics()
        val density = LocalDensity.current
        val fit = with(density) { fitPill(maxWidth.toPx(), maxHeight.toPx(), fingerSp, metrics, compact) }
        val f = fit.fingerSp
        val l = f * LetterRatio
        val letter: @Composable () -> Unit = {
            Text(
                n.string.toString(), fontSize = l.sp, lineHeight = l.sp, fontWeight = FontWeight.Bold,
                color = onFill.copy(alpha = 0.78f), maxLines = 1, softWrap = false,
            )
        }
        val finger: @Composable () -> Unit = {
            // Low / high is a short line under / over the number: it costs no width, and "low sits low".
            val line = onFill
            Text(
                n.finger.toString(), fontSize = f.sp, lineHeight = f.sp, fontWeight = FontWeight.Bold,
                color = onFill, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                modifier = Modifier.drawBehind {
                    val shift = n.shift ?: return@drawBehind
                    val half = size.width * 0.42f
                    val t = maxOf(2.dp.toPx(), f.sp.toPx() * 0.09f)
                    val y = if (shift == 'L') size.height * 0.98f else size.height * 0.04f
                    drawLine(line, Offset(size.width / 2 - half, y), Offset(size.width / 2 + half, y), t, StrokeCap.Round)
                },
            )
        }
        if (fit.stacked) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) { letter(); finger() }
        } else {
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((f * GapRatio).dp, Alignment.CenterHorizontally),
            ) { letter(); finger() }
        }
        if (s.fermata) Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) { FermataGlyph(onFill, 14.dp) }
    }
}

/**
 * The note's own shape with a rounded bite out of its top-left corner, a little larger than the
 * sharp tile, so the tile sits in a notch with a clear gap around it instead of on top of the pill.
 */
private class SharpNotch(private val base: androidx.compose.ui.graphics.Shape) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val pill = androidx.compose.ui.graphics.Path().apply {
            addOutline(base.createOutline(size, layoutDirection, density))
        }
        val bite = with(density) {
            val half = (SharpTile / 2 + SharpGap).toPx()
            val c = SharpCenter.toPx()
            androidx.compose.ui.graphics.Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        c - half, c - half, c + half, c + half,
                        androidx.compose.ui.geometry.CornerRadius((SharpRadius + SharpGap).toPx()),
                    ),
                )
            }
        }
        return androidx.compose.ui.graphics.Outline.Generic(
            androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, pill, bite),
        )
    }
}

private val SharpTile = 15.dp
private val SharpRadius = 4.dp
private val SharpGap = 2.5.dp
private val SharpCenter = 4.dp

/** A small orange tile with a white, slightly raised sharp sign, centred on [c]. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSharpDot(c: Offset) {
    val side = SharpTile.toPx()
    val r = androidx.compose.ui.geometry.CornerRadius(SharpRadius.toPx())
    val tl = Offset(c.x - side / 2, c.y - side / 2)
    val size = androidx.compose.ui.geometry.Size(side, side)
    // Soft drop under the tile so it sits on the pill.
    drawRoundRect(Color.Black.copy(alpha = 0.22f), tl + Offset(0f, 1.dp.toPx()), size, r)
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(Color(0xFFF59A4E), Color(0xFFD9611F)), startY = tl.y, endY = tl.y + side,
        ),
        tl, size, r,
    )
    val w = 1.7.dp.toPx(); val a = side * 0.27f; val lean = side * 0.06f
    fun sign(o: Offset, col: Color) {
        for (dx in listOf(-a / 2.4f, a / 2.4f)) // two leaning uprights
            drawLine(col, c + o + Offset(dx + lean, -a), c + o + Offset(dx - lean, a), w)
        for (dy in listOf(-a / 2.6f, a / 2.6f)) // two crossbars
            drawLine(col, c + o + Offset(-a, dy), c + o + Offset(a, dy), w)
    }
    sign(Offset(0.5.dp.toPx(), 0.7.dp.toPx()), Color(0xFFB9744A)) // the raised edge
    sign(Offset.Zero, Color.White)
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
fun NotePill(s: Span, modifier: Modifier = Modifier, compact: Boolean = true, fingerSp: Float? = null) {
    NoteCapsule(s, s.note!!, compact, modifier, null, fingerSp)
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

// ---- Pill type sizing -------------------------------------------------------------------
// Everything is in proportion to the finger number's size f (in sp):
//   letter = LetterRatio·f, gap = GapRatio·f, side padding = PadRatio·f each side.
// A pill of inner width W fits one line when  f · kInline ≤ W, where
//   kInline = LetterRatio·letterAdvance + digitAdvance + (GapRatio + 2·PadRatio)·pxPerSp
// and advances are measured per sp. Height allows f ≤ H / (HeightRatio·pxPerSp).
// The chart uses ONE f: the largest that every note can take, clamped to [min, max].
// Notes too short for even the minimum stack the letter over the number instead.

internal const val LetterRatio = 0.68f
internal const val GapRatio = 0.14f
internal const val PadRatio = 0.28f
private const val HeightRatio = 1.25f
private const val StackHeightRatio = 1.8f
internal val PillInset = 3.dp

fun noteRowH(compact: Boolean) = if (compact) 40.dp else 52.dp
private fun minFinger(compact: Boolean) = if (compact) 12f else 15f
private fun maxFinger(compact: Boolean) = if (compact) 20f else 26f

/** Bold glyph advances per sp (widest of G D A E, and of 0–4), measured once. */
data class GlyphMetrics(val letterPerSp: Float, val digitPerSp: Float, val pxPerSp: Float) {
    val kInline get() = LetterRatio * letterPerSp + digitPerSp + (GapRatio + 2 * PadRatio) * pxPerSp
    val kStack get() = digitPerSp + 2 * 0.12f * pxPerSp
}

@Composable
fun rememberGlyphMetrics(): GlyphMetrics {
    val measurer = rememberTextMeasurer()
    val d = LocalDensity.current
    return remember(measurer, d.density, d.fontScale) {
        val style = TextStyle(fontSize = 100.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif)
        fun adv(t: Char) = measurer.measure(t.toString(), style).size.width / 100f
        GlyphMetrics("GDAE".maxOf(::adv), "01234".maxOf(::adv), with(d) { 1.sp.toPx() })
    }
}

data class PillFit(val fingerSp: Float, val stacked: Boolean)

/** Chooses the type for one pill of inner size [w]×[h] px, preferring the shared [shared] size. */
fun fitPill(w: Float, h: Float, shared: Float?, m: GlyphMetrics, compact: Boolean): PillFit {
    val byHeight = h / (HeightRatio * m.pxPerSp)
    val own = minOf(w / m.kInline, byHeight, maxFinger(compact))
    val target = shared?.let { minOf(it, byHeight) } ?: own
    if (target * m.kInline <= w + 0.5f && target >= minFinger(compact) * 0.98f) return PillFit(target, false)
    if (own >= minFinger(compact)) return PillFit(own, false)
    // Too short for one line: stack, as large as the width and height allow.
    val stack = minOf(w / m.kStack, h / (StackHeightRatio * m.pxPerSp), target)
    return PillFit(stack.coerceAtLeast(6f), true)
}

/** Narrowest a note may get: room for one line at the minimum size, plus the pill's inset. */
fun minNoteWidth(m: GlyphMetrics, compact: Boolean, density: androidx.compose.ui.unit.Density): Dp =
    with(density) { (minFinger(compact) * m.kInline).toDp() } + PillInset * 2

/** The largest finger size every note in this bar can share. */
fun barFingerSp(spans: List<Span>, widths: List<Dp>, m: GlyphMetrics, compact: Boolean, density: androidx.compose.ui.unit.Density): Float {
    val hPx = with(density) { (noteRowH(compact) - PillInset * 2).toPx() }
    var f = minOf(maxFinger(compact), hPx / (HeightRatio * m.pxPerSp))
    spans.forEachIndexed { i, s ->
        if (s.kind != Kind.NOTE) return@forEachIndexed
        val wPx = with(density) { (widths[i] - PillInset * 2).toPx() }
        val own = wPx / m.kInline
        if (own >= minFinger(compact)) f = minOf(f, own) // stacked outliers don't drag everyone down
    }
    return f.coerceAtLeast(minFinger(compact))
}

/** One finger size for the whole chart, so every line reads at the same scale. */
fun chartFingerSp(bars: List<Bar>, barWidth: Dp, m: GlyphMetrics, compact: Boolean, density: androidx.compose.ui.unit.Density): Float {
    val minW = minNoteWidth(m, compact, density)
    return bars.minOfOrNull { b -> barFingerSp(b.spans, spanWidths(b.spans, barWidth, minW), m, compact, density) }
        ?: maxFinger(compact)
}
