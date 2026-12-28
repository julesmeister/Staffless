package com.julesmeister.staffless.ui.violin

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.chart.Explanation
import com.julesmeister.staffless.chart.PNote
import com.julesmeister.staffless.ui.chart.NotePill
import com.julesmeister.staffless.ui.chart.stringColor
import com.julesmeister.staffless.ui.glass.liquidGlass
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.pow

private val Strings = listOf('G', 'D', 'A', 'E')
/** Where each string sits across the fingerboard, from -1 (left edge) to 1 (right edge). G is on the left. */
private val StringPlace = listOf(-0.72f, -0.24f, 0.24f, 0.72f)
/** Plain first-position fingers, in semitones above the open string. */
private val PlainFingers = listOf(1 to 2, 2 to 4, 3 to 5, 4 to 7)

/**
 * The tapped note on a drawing of the violin's neck: scroll and pegs at the top, the four strings
 * down the fingerboard, and a glowing dot where the finger goes. Beside it, what the note is.
 */
@Composable
fun FingerboardDialog(e: Explanation, haze: dev.chrisbanes.haze.HazeState, onHear: () -> Unit, onDismiss: () -> Unit) {
    val s = e.span ?: return
    val n = s.note ?: return
    // Fade the scrim and card in, so it opens like the other glass.
    val shown = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown.animateTo(1f, tween(180)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
        // Dim the page a little; the card itself blurs the chart behind it.
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        )
        BoxWithConstraints(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            val wide = maxWidth >= 640.dp
            val shape = RoundedCornerShape(28.dp)
            val boardH = minOf(maxHeight - 48.dp, 620.dp)
            Box(
                Modifier.widthIn(max = if (wide) 880.dp else 520.dp)
                    .graphicsLayer { val k = 0.96f + 0.04f * shown.value; scaleX = k; scaleY = k }
                    .liquidGlass(haze, shape, floating = true, sheen = false).clip(shape)
                    .clickable(interactionSource = null, indication = null) {}
                    .padding(24.dp),
            ) {
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        Fingerboard(n, Modifier.width(300.dp).height(boardH))
                        Info(e, n, haze, onHear, onDismiss, Modifier.weight(1f).height(boardH).verticalScroll(rememberScrollState()))
                    }
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Info(e, n, haze, onHear, onDismiss, Modifier.fillMaxWidth())
                        Fingerboard(n, Modifier.fillMaxWidth().height(440.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Info(e: Explanation, n: PNote, haze: dev.chrisbanes.haze.HazeState, onHear: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val midi = Pitch.midi(n)
    // The caller scrolls it: on its own beside the board, or with the board on narrow screens
    // (two scrolls in the same direction, one inside the other, would crash).
    Column(modifier) {
        // Room above and left: the scroll clips there, and a sharp's ♯ tile pokes out of the pill's corner.
        Row(Modifier.padding(top = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            NotePill(e.span!!, Modifier.size(width = 76.dp, height = 48.dp))
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(e.summary, style = MaterialTheme.typography.bodyMedium, color = muted)
            }
            IconButton(onClose) { Icon(Icons.Default.Close, "Close") }
        }
        if (midi != null) {
            Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    "${Pitch.spell(n)}${Pitch.octave(midi)}",
                    style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold,
                    color = lerp(stringColor(n.string), Color.Black, 0.25f),
                )
                val kind = when (Pitch.accidental(n)) { '♯' -> "sharp"; '♭' -> "flat"; else -> "natural" }
                Text(kind, style = MaterialTheme.typography.titleMedium, color = muted, modifier = Modifier.padding(start = 10.dp, bottom = 6.dp))
            }
            Text(where(n), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            compareOf(n)?.let { c ->
                Text(c.text, style = MaterialTheme.typography.bodyMedium, color = muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            e.facts.filter { it.label != "Note" && it.label != "String" }.forEach { f ->
                Row {
                    Text(f.label, Modifier.width(96.dp), style = MaterialTheme.typography.labelLarge, color = muted)
                    Text(f.value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (midi != null) {
            // A clear glass button, like the + button: it blurs the chart too, with a soft lift.
            val pill = RoundedCornerShape(50)
            val ink = lerp(stringColor(n.string), Color.Black, 0.3f)
            Row(
                Modifier.padding(top = 20.dp).height(48.dp)
                    .liquidGlass(haze, pill, carriesText = false, floating = true).clip(pill)
                    .clickable(onClickLabel = "Hear the note", onClick = onHear)
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.PlayArrow, null, Modifier.size(20.dp), tint = ink)
                Text("Hear it", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = ink)
            }
        }
    }
}

/** One sentence on where the finger lands, in the drawing's terms. */
private fun where(n: PNote): String {
    if (n.isOpen) return "Play the ${n.string} string with no finger down. The whole string rings."
    val near = when (n.shift) {
        'L' -> " Low: slide it a little toward the scroll."
        'H' -> " High: slide it a little toward the bridge."
        else -> ""
    }
    val ord = when (n.finger) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "4th" }
    return "Put your $ord finger on the ${n.string} string at the glowing dot.$near"
}

/** Semitones above the open string for [n] in first position. */
private fun semis(n: PNote): Int = (Pitch.midi(n) ?: 0) - Pitch.openStrings.getValue(n.string)

/** The plain spot to compare with: the natural note for a sharp or flat, the normal finger for a low or high one. */
private data class Compare(val semi: Int, val label: String, val text: String)

private fun compareOf(n: PNote): Compare? {
    if (n.isOpen) return null
    val m = Pitch.midi(n) ?: return null
    val t = semis(n)
    val name = Pitch.spell(n)
    return when (Pitch.accidental(n)) {
        '♯' -> Pitch.name(m - 1).let {
            Compare(t - 1, it, "$name is a half step above $it. The ring shows where $it would be; for $name your finger sits a little closer to the bridge.")
        }
        '♭' -> Pitch.name(m + 1).let {
            Compare(t + 1, it, "$name is a half step below $it. The ring shows where $it would be; for $name your finger sits a little closer to the scroll.")
        }
        else -> {
            val plain = PlainFingers.firstOrNull { it.first == n.finger }?.second
            if (n.shift == null || plain == null || plain == t) null
            else Compare(plain, "normal ${n.finger}", "The ring shows the normal ${n.finger} spot, for comparison.")
        }
    }
}

@Composable
fun Fingerboard(n: PNote, modifier: Modifier) {
    val target = semis(n)
    val measurer = rememberTextMeasurer()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = muted)
    val accent = stringColor(n.string)
    val pulse by rememberInfiniteTransition(label = "dot").animateFloat(
        0.75f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "glow",
    )
    val desc = if (n.isOpen) "Open ${n.string} string" else "${n.string} string, finger ${n.finger}, ${target} half steps above the nut"
    Canvas(modifier.semantics { contentDescription = desc }) {
        val w = size.width
        val h = size.height
        val cx = w * 0.56f
        val nutY = h * 0.18f
        val shoulderY = h * 0.84f
        // Real spacing: a half step is 1/18 of what's left of the string, so positions close up toward the bridge.
        val span = (shoulderY - h * 0.03f - nutY) / (1f - 2f.pow(-9f / 12f))
        fun yOf(semi: Int) = nutY + span * (1f - 2f.pow(-semi / 12f))
        val topHalf = w * 0.135f
        val bottomHalf = w * 0.2f
        fun half(y: Float) = topHalf + (bottomHalf - topHalf) * ((y - nutY) / (h - nutY)).coerceIn(0f, 1f)
        fun xOf(string: Int, y: Float) = cx + half(y) * StringPlace[string]

        val woodLight = Color(0xFFD48A45)
        val woodMid = Color(0xFFB0662A)
        val woodDark = Color(0xFF7A3F17)

        // Body: the upper bouts, widening out from the neck at the bottom of the plate.
        val bodyHalf = minOf(cx, w - cx) - 4.dp.toPx()
        val neckHalf = half(shoulderY) + 5.dp.toPx()
        val body = Path().apply {
            moveTo(cx - neckHalf, shoulderY - 6.dp.toPx())
            cubicTo(cx - neckHalf, shoulderY + h * 0.04f, cx - bodyHalf, shoulderY + h * 0.02f, cx - bodyHalf, h)
            lineTo(cx + bodyHalf, h)
            cubicTo(cx + bodyHalf, shoulderY + h * 0.02f, cx + neckHalf, shoulderY + h * 0.04f, cx + neckHalf, shoulderY - 6.dp.toPx())
            close()
        }
        drawPath(body, Brush.verticalGradient(listOf(woodLight, woodMid), startY = shoulderY, endY = h))
        // A soft varnish highlight on the shoulder.
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), center = Offset(cx - bodyHalf * 0.55f, h * 0.93f), radius = bodyHalf * 0.6f),
            bodyHalf * 0.6f, Offset(cx - bodyHalf * 0.55f, h * 0.93f),
        )

        // Neck wood, a little wider than the fingerboard.
        val neck = Path().apply {
            moveTo(cx - topHalf - 4.dp.toPx(), nutY)
            lineTo(cx + topHalf + 4.dp.toPx(), nutY)
            lineTo(cx + neckHalf, shoulderY)
            lineTo(cx - neckHalf, shoulderY)
            close()
        }
        drawPath(neck, Brush.horizontalGradient(listOf(woodDark, woodMid, woodDark), startX = cx - neckHalf, endX = cx + neckHalf))

        // Pegbox, pegs and scroll above the nut.
        drawHead(cx, nutY, topHalf, h, woodLight, woodMid, woodDark)

        // Fingerboard: ebony, slightly wider toward the bridge.
        val board = Path().apply {
            moveTo(cx - topHalf, nutY)
            lineTo(cx + topHalf, nutY)
            lineTo(cx + bottomHalf, h)
            lineTo(cx - bottomHalf, h)
            close()
        }
        drawPath(board, Brush.horizontalGradient(listOf(Color(0xFF1B1714), Color(0xFF38312B), Color(0xFF1B1714)), startX = cx - bottomHalf, endX = cx + bottomHalf))

        // Nut: a light strip of bone where the strings leave the pegbox.
        drawRoundRect(
            Color(0xFFF1E6D2), Offset(cx - topHalf - 2.dp.toPx(), nutY - 4.dp.toPx()),
            Size((topHalf + 2.dp.toPx()) * 2, 5.dp.toPx()), CornerRadius(2.dp.toPx()),
        )

        // Half-step places, faint, like invisible frets; the plain finger places a little stronger, with labels.
        for (semi in 1..9) {
            val y = yOf(semi)
            val plain = PlainFingers.any { it.second == semi }
            drawLine(
                Color.White.copy(alpha = if (plain) 0.22f else 0.08f),
                Offset(cx - half(y) + 3.dp.toPx(), y), Offset(cx + half(y) - 3.dp.toPx(), y),
                if (plain) 1.5.dp.toPx() else 1.dp.toPx(),
            )
        }
        PlainFingers.forEach { (finger, semi) ->
            val y = yOf(semi)
            val hit = !n.isOpen && target == semi
            drawLabel(
                measurer, finger.toString(), Offset(cx - half(y) - 10.dp.toPx(), y),
                if (hit) labelStyle.copy(color = lerp(accent, Color.Black, 0.2f), fontWeight = FontWeight.Bold, fontSize = 15.sp) else labelStyle,
            )
        }
        // A low or high place that isn't a plain one gets its own label, in the string's colour.
        if (!n.isOpen && PlainFingers.none { it.second == target }) {
            val word = when (n.shift) { 'L' -> "low ${n.finger}"; 'H' -> "high ${n.finger}"; else -> n.finger.toString() }
            drawLabel(
                measurer, word, Offset(cx - half(yOf(target)) - 10.dp.toPx(), yOf(target)),
                labelStyle.copy(color = lerp(accent, Color.Black, 0.2f), fontWeight = FontWeight.Bold),
            )
        }
        drawLabel(measurer, "nut", Offset(cx - topHalf - 10.dp.toPx(), nutY), labelStyle.copy(fontSize = 11.sp))
        drawLabel(measurer, "to the bridge ↓", Offset(cx + bodyHalf, h - 10.dp.toPx()), labelStyle.copy(fontSize = 11.sp), rightAlign = true, onDark = true)

        // Strings: G thickest. The played one glows in its chart colour; the rest stay metal.
        val active = Strings.indexOf(n.string)
        Strings.forEachIndexed { i, c ->
            val thick = listOf(3.2f, 2.6f, 2.1f, 1.6f)[i].dp.toPx()
            val top = Offset(xOf(i, nutY), nutY - 2.dp.toPx())
            val bottom = Offset(xOf(i, h), h)
            if (i == active) {
                val tone = stringColor(c)
                drawLine(tone.copy(alpha = 0.22f * pulse), top, bottom, thick * 4.5f, StrokeCap.Round)
                drawLine(lerp(tone, Color.White, 0.35f), top, bottom, thick, StrokeCap.Round)
            } else {
                drawLine(Color(0xFFCFC8BE), top, bottom, thick, StrokeCap.Round)
            }
            // String names just above the nut.
            drawLabel(
                measurer, c.toString(), Offset(xOf(i, nutY), nutY - 14.dp.toPx()),
                labelStyle.copy(color = if (i == active) Color.White else Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = 12.sp),
                center = true,
            )
        }

        // Where the other fingers sit on this string: faint rings, for the shape of the hand.
        val r = minOf(14.dp.toPx(), w * 0.05f)
        val compare = compareOf(n)
        if (!n.isOpen) PlainFingers.forEach { (_, semi) ->
            if (semi != target && semi != compare?.semi) drawCircle(Color.White.copy(alpha = 0.28f), r * 0.55f, Offset(xOf(active, yOf(semi)), yOf(semi)), style = Stroke(1.5.dp.toPx()))
        }

        val tone = stringColor(n.string)
        val bright = lerp(tone, Color.White, 0.45f)
        // The plain spot (natural note, or the normal finger): a hollow ring with its name, and an arrow
        // from it to where the finger really goes, so the difference is plain to see.
        if (compare != null) {
            val cy = yOf(compare.semi)
            val ty = yOf(target)
            val x = xOf(active, cy)
            drawCircle(bright, r * 0.9f, Offset(x, cy), style = Stroke(2.5.dp.toPx()))
            val dir = if (ty > cy) 1f else -1f
            val from = cy + dir * (r * 0.9f + 3.dp.toPx())
            val to = ty - dir * (r + 4.dp.toPx())
            if ((to - from) * dir > 4.dp.toPx()) {
                val ax = x + r * 1.5f
                drawLine(bright, Offset(ax, from), Offset(ax, to), 2.dp.toPx(), StrokeCap.Round)
                val head = 5.dp.toPx()
                drawLine(bright, Offset(ax, to), Offset(ax - head, to - dir * head), 2.dp.toPx(), StrokeCap.Round)
                drawLine(bright, Offset(ax, to), Offset(ax + head, to - dir * head), 2.dp.toPx(), StrokeCap.Round)
            }
            drawLabel(
                measurer, compare.label, Offset(cx + half(cy) + 10.dp.toPx(), cy),
                labelStyle.copy(fontSize = 14.sp), rightAlign = false,
            )
        }
        if (!n.isOpen) Pitch.spell(n)?.let { name ->
            drawLabel(
                measurer, name, Offset(cx + half(yOf(target)) + 10.dp.toPx(), yOf(target)),
                labelStyle.copy(color = lerp(tone, Color.Black, 0.25f), fontWeight = FontWeight.Bold, fontSize = 16.sp), rightAlign = false,
            )
        }

        // The note: a glowing dot with the finger number (open strings: a ring on the nut, "0").
        val at = if (n.isOpen) Offset(xOf(active, nutY), nutY + r * 1.3f) else Offset(xOf(active, yOf(target)), yOf(target))
        drawCircle(
            Brush.radialGradient(listOf(tone.copy(alpha = 0.55f * pulse), tone.copy(alpha = 0f)), center = at, radius = r * 2.6f),
            r * 2.6f, at,
        )
        if (n.isOpen) {
            drawCircle(Color.White, r, at, style = Stroke(2.5.dp.toPx()))
        } else {
            drawCircle(Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.25f), lerp(tone, Color.Black, 0.1f)), startY = at.y - r, endY = at.y + r), r, at)
            drawCircle(Color.White.copy(alpha = 0.9f), r, at, style = Stroke(1.5.dp.toPx()))
        }
        drawLabel(
            measurer, n.finger.toString(), at,
            TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp), center = true,
        )
    }
}

/** Scroll, pegbox and four pegs, drawn above the nut. */
private fun DrawScope.drawHead(cx: Float, nutY: Float, boardHalf: Float, h: Float, light: Color, mid: Color, dark: Color) {
    val boxHalf = boardHalf * 0.8f
    val boxTop = h * 0.055f
    // Pegs: two each side, staggered, with round heads.
    val pegYs = listOf(0.30f to -1f, 0.52f to 1f, 0.66f to -1f, 0.86f to 1f)
    pegYs.forEach { (f, side) ->
        val y = boxTop + (nutY - boxTop) * f
        val x0 = cx + side * boxHalf
        val x1 = cx + side * (boxHalf + boardHalf * 1.2f)
        drawLine(dark, Offset(x0, y), Offset(x1, y), 5.dp.toPx(), StrokeCap.Round)
        drawOval(
            Brush.verticalGradient(listOf(mid, dark), startY = y - 9.dp.toPx(), endY = y + 9.dp.toPx()),
            Offset(x1 - 7.dp.toPx() + side * 4.dp.toPx(), y - 9.dp.toPx()), Size(14.dp.toPx(), 18.dp.toPx()),
        )
    }
    // Pegbox.
    drawRoundRect(
        Brush.horizontalGradient(listOf(dark, light, dark), startX = cx - boxHalf, endX = cx + boxHalf),
        Offset(cx - boxHalf, boxTop), Size(boxHalf * 2, nutY - boxTop), CornerRadius(boxHalf * 0.6f),
    )
    drawRoundRect(
        Color(0xFF2A1A0E), Offset(cx - boxHalf * 0.45f, boxTop + 8.dp.toPx()),
        Size(boxHalf * 0.9f, nutY - boxTop - 12.dp.toPx()), CornerRadius(boxHalf * 0.4f),
    )
    // Scroll: a spiral on top.
    val sc = Offset(cx, boxTop)
    val sr = boxHalf * 1.15f
    drawCircle(Brush.radialGradient(listOf(light, mid, dark), center = sc, radius = sr), sr, sc)
    val spiral = Path()
    var a = 0.0
    var rr = sr * 0.85f
    spiral.moveTo(sc.x + rr, sc.y)
    while (rr > sr * 0.12f) {
        a += 0.25
        rr *= 0.965f
        spiral.lineTo(sc.x + rr * kotlin.math.cos(a).toFloat(), sc.y + rr * kotlin.math.sin(a).toFloat())
    }
    drawPath(spiral, dark, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawLabel(
    measurer: TextMeasurer, text: String, at: Offset, style: TextStyle,
    center: Boolean = false, rightAlign: Boolean = true, onDark: Boolean = false,
) {
    val m = measurer.measure(text, if (onDark) style.copy(color = Color.White.copy(alpha = 0.85f)) else style)
    val x = when {
        center -> at.x - m.size.width / 2f
        rightAlign -> at.x - m.size.width
        else -> at.x
    }
    drawText(m, topLeft = Offset(x, at.y - m.size.height / 2f))
}
