package com.julesmeister.staffless.ui

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.julesmeister.staffless.chart.Part
import com.julesmeister.staffless.chart.conversionPrompt
import com.julesmeister.staffless.data.Sheet
import com.julesmeister.staffless.data.SheetsViewModel
import com.julesmeister.staffless.ui.screens.EditScreen
import com.julesmeister.staffless.ui.screens.LibraryScreen
import com.julesmeister.staffless.ui.glass.liquidGlass
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import com.julesmeister.staffless.ui.screens.ViewerScreen
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

private enum class Where { Library, Viewer, Edit, Record }
private data class Dest(val where: Where, val id: String? = null, val prefill: String? = null)

private val DestSaver = listSaver<Dest, Any?>(
    save = { listOf(it.where.name, it.id, it.prefill) },
    restore = { Dest(Where.valueOf(it[0] as String), it[1] as String?, it[2] as String?) },
)

/** Width from which the library sits beside the open chart (tablets in landscape). */
private val TwoPaneWidth = 840.dp
private val TwoPaneHeight = 560.dp

@Composable
fun StaffApp(vm: SheetsViewModel = viewModel()) {
    val sheets by vm.sheets.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("staffless", android.content.Context.MODE_PRIVATE) }
    var uiSize by remember {
        mutableStateOf(runCatching { UiSize.valueOf(prefs.getString("uiSize", null) ?: "") }.getOrDefault(UiSize.Medium))
    }
    val sizeState = UiSizeState(uiSize) { uiSize = it; prefs.edit().putString("uiSize", it.name).apply() }
    // The size setting scales everything at once by drawing with a smaller density.
    val base = androidx.compose.ui.platform.LocalDensity.current
    val phone = isPhone(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp)
    val factor = if (phone) uiSize.phoneFactor else uiSize.factor
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density * factor, base.fontScale),
        LocalUiSize provides sizeState,
    ) { AppContent(vm, sheets, clipboard, context, scope) }
}

@Composable
private fun AppContent(
    vm: SheetsViewModel,
    sheets: List<Sheet>,
    clipboard: androidx.compose.ui.platform.Clipboard,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    var dest by rememberSaveable(stateSaver = DestSaver) { mutableStateOf(Dest(Where.Library)) }
    var sidebarOpen by rememberSaveable { mutableStateOf(true) }

    val copyPrompt: (Part) -> Unit = { part ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Staffless prompt", conversionPrompt(part))))
            // Android 13+ shows its own "copied" confirmation.
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Prompt copied. Paste it into the AI with your sheet photo.", Toast.LENGTH_LONG).show()
        }
    }
    val pasteChart: () -> Unit = {
        scope.launch {
            val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(context)?.toString()
            when {
                text.isNullOrBlank() -> Toast.makeText(context, "The clipboard is empty. Copy the AI's chart first.", Toast.LENGTH_LONG).show()
                com.julesmeister.staffless.chart.ChartText.isPrompt(text) ->
                    Toast.makeText(context, "That's the prompt, not the chart. Copy the AI's answer, then paste.", Toast.LENGTH_LONG).show()
                com.julesmeister.staffless.chart.ChartText.looksCutOff(text) ->
                    Toast.makeText(context, "The AI's answer looks cut off. Ask it to continue, then paste the rest at the end.", Toast.LENGTH_LONG).show()
            }
            val chart = text?.takeUnless { com.julesmeister.staffless.chart.ChartText.isPrompt(it) }
            dest = Dest(Where.Edit, null, chart?.let(com.julesmeister.staffless.chart.ChartText::clean))
        }
    }
    val library: @Composable (pane: Boolean, selected: String?) -> Unit = { pane, selected ->
        LibraryScreen(
            sheets,
            onOpen = { dest = Dest(Where.Viewer, it) },
            onImport = { dest = Dest(Where.Edit) },
            onRecord = { dest = Dest(Where.Record) },
            onCopyPrompt = copyPrompt,
            onPasteChart = pasteChart,
            onDelete = vm::delete,
            pane = pane,
            selectedId = selected,
        )
    }
    val edit: @Composable (Dest, Sheet?) -> Unit = { d, sheet ->
        EditScreen(
            existing = sheet,
            prefill = d.prefill,
            onBack = { dest = if (sheet != null) Dest(Where.Viewer, sheet.id) else Dest(Where.Library) },
            onSave = { t, s -> dest = Dest(Where.Viewer, vm.save(sheet?.id, t, s)) },
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // A phone on its side is wide but short: the floating library would cover most of the chart.
        val twoPane = maxWidth >= TwoPaneWidth && maxHeight >= TwoPaneHeight

        BackHandler(enabled = dest.where == Where.Edit || dest.where == Where.Record || (!twoPane && dest.where != Where.Library)) {
            dest = if (dest.where == Where.Edit && dest.id != null) Dest(Where.Viewer, dest.id) else Dest(Where.Library)
        }

        AnimatedContent(
            // Editing and recording take the whole window, even beside the library.
            targetState = if (twoPane && dest.where != Where.Edit && dest.where != Where.Record) Dest(Where.Library) else dest,
            transitionSpec = {
                val deeper = targetState.where.ordinal > initialState.where.ordinal
                (slideInHorizontally { if (deeper) it / 8 else -it / 8 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (deeper) -it / 8 else it / 8 } + fadeOut())
            },
            label = "screen",
        ) { target ->
            val sheet = dest.id?.let { id -> sheets.firstOrNull { it.id == id } }
            when {
                target.where == Where.Edit -> edit(dest, sheet)
                target.where == Where.Record -> com.julesmeister.staffless.ui.recorder.RecorderScreen(onBack = { dest = Dest(Where.Library) })
                twoPane -> {
                    // Tablet landscape: library list on the left, the open chart on the right.
                    val open = sheet ?: sheets.firstOrNull()
                    val showSide = sidebarOpen || open == null
                    // Back closes the floating library first, before leaving the app.
                    BackHandler(enabled = showSide && open != null) { sidebarOpen = false }
                    // The library floats over the chart as a glass panel. The chart keeps its full width,
                    // so opening and closing never makes it re-fit (that took one long, visible frame).
                    val sideHaze = dev.chrisbanes.haze.rememberHazeState()
                    val overlay = androidx.compose.runtime.remember { OverlayHost() }
                    androidx.compose.runtime.CompositionLocalProvider(LocalOverlayHost provides overlay) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().hazeSource(sideHaze).closeOnTap(showSide && open != null) { sidebarOpen = false }) {
                            AnimatedContent(open?.id, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "detail") { id ->
                                val s = sheets.firstOrNull { it.id == id }
                                if (s != null) ViewerScreen(
                                    s, onBack = null, onEdit = { dest = Dest(Where.Edit, s.id) },
                                    sidebarOpen = sidebarOpen, onToggleSidebar = { sidebarOpen = !sidebarOpen },
                                )
                                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Import a chart to begin.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showSide,
                            enter = androidx.compose.animation.slideInHorizontally { -it } + fadeIn(),
                            exit = androidx.compose.animation.slideOutHorizontally { -it } + fadeOut(),
                        ) {
                            val panel = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                            Box(
                                Modifier.statusBarsPadding().navigationBarsPadding()
                                    .padding(start = 12.dp, top = 8.dp, bottom = 12.dp)
                                    .width(340.dp).fillMaxHeight()
                                    .liquidGlass(sideHaze, panel, floating = true)
                                    .clip(panel),
                            ) {
                                LibraryScreen(
                                    sheets,
                                    onOpen = { dest = Dest(Where.Viewer, it) },
                                    onImport = { dest = Dest(Where.Edit) },
                                    onRecord = { dest = Dest(Where.Record) },
                                    onCopyPrompt = copyPrompt,
                                    onPasteChart = pasteChart,
                                    onDelete = vm::delete,
                                    pane = true,
                                    selectedId = open?.id,
                                    onClose = if (open != null) ({ sidebarOpen = false }) else null,
                                )
                            }
                        }
                        // Frosted dialogs from the chart, above the library panel.
                        overlay.content?.invoke(sideHaze)
                    }
                    }
                }
                target.where == Where.Viewer && sheet != null ->
                    ViewerScreen(sheet, onBack = { dest = Dest(Where.Library) }, onEdit = { dest = Dest(Where.Edit, sheet.id) })
                else -> library(false, null)
            }
        }
    }
}

/**
 * While [active], a tap here (not a scroll) runs [onTap] and is swallowed, so it only closes the
 * floating library and doesn't also press whatever is under the finger. Drags pass through untouched.
 */
internal fun Modifier.closeOnTap(active: Boolean, onTap: () -> Unit): Modifier =
    if (!active) this else pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                if (!change.pressed) {
                    change.consume()
                    onTap()
                    return@awaitEachGesture
                }
            }
        }
    }
