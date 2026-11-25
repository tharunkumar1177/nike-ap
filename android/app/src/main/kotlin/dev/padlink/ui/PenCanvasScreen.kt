// PenCanvasScreen.kt: full-screen landscape S Pen tablet surface with a side rail, layout mode, minimap, and Samsung hint.
package dev.padlink.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.padlink.R
import dev.padlink.input.PenController
import dev.padlink.input.PenViewport
import dev.padlink.settings.PenMode
import dev.padlink.settings.SettingsStore
import dev.padlink.ui.theme.PenCanvasPalette

/**
 * Pen canvas: the whole screen is the tablet; fingers still work as the trackpad. In tablet mode the
 * Layout button switches to layout mode, where fingers zoom and pan the region of the computer screen
 * the pen covers.
 */
@Composable
fun PenCanvasScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val link by viewModel.link.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val session = remember { PadSession(context, viewModel.router) }
    var trackpad by remember { mutableStateOf<TrackpadView?>(null) }
    var layoutMode by rememberSaveable { mutableStateOf(false) }
    var draft by remember { mutableStateOf<PenViewport?>(null) }

    val pen = settings.pen
    val tablet = pen.mode == PenMode.TABLET
    val editing = layoutMode && tablet
    val palette = PenCanvasPalette.of(pen.canvasColor)
    val viewport = draft ?: pen.viewport
    val aspect = PenController.aspectFor(pen.aspect, link.hostSize)

    LaunchedEffect(settings, link.hostSize) { session.apply(settings, link.hostSize) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { session.release() }
    KeepScreenOn(true)

    /** Lifts the pen, clears the annotations, and starts editing the current viewport. */
    fun enterLayout() {
        session.release()
        trackpad?.clearInk()
        draft = pen.viewport
        layoutMode = true
    }

    /** Persists the viewport being edited. */
    fun saveDraft() {
        draft?.let(viewModel.store::putViewport)
    }

    /** Saves the viewport and returns to drawing. */
    fun exitLayout() {
        saveDraft()
        layoutMode = false
        draft = null
    }

    BackHandler(enabled = editing) { exitLayout() }

    Box(Modifier.fillMaxSize().background(palette.backdrop)) {
        TrackpadSurface(
            session = session,
            hint = stringResource(R.string.pen_canvas_hint),
            showTabletArea = showsTabletFrame(pen.mode),
            tabletAspect = aspect,
            tabletAreaPercent = pen.areaPercent,
            excludeAllGestures = true,
            modifier = Modifier.fillMaxSize().padding(8.dp),
            cornerHint = true,
            surfaceColor = palette.surface,
            contentColor = palette.content,
            inkTimeoutMs = pen.inkTimeoutMs,
            inputEnabled = !editing,
            onViewReady = { trackpad = it },
        ) {
            if (editing) {
                PenLayoutEditor(
                    viewport = viewport,
                    tabletAspect = aspect,
                    tabletAreaPercent = pen.areaPercent,
                    palette = palette,
                    onChange = { draft = it },
                    onGestureEnd = { saveDraft() },
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .background(palette.backdrop.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
        ) {
            if (editing) {
                RailButton(Icons.Filled.Check, R.string.pen_layout_done, palette) { exitLayout() }
                RailButton(Icons.Outlined.ZoomOutMap, R.string.pen_layout_reset, palette) {
                    draft = PenViewport.FULL
                    saveDraft()
                }
            } else {
                RailButton(Icons.Filled.Close, R.string.close_pen_canvas, palette, onClose)
                if (tablet) RailButton(Icons.Outlined.GridView, R.string.pen_layout, palette) { enterLayout() }
                RailButton(Icons.Outlined.LayersClear, R.string.pen_clear_ink, palette) { trackpad?.clearInk() }
            }
        }
        if (tablet && (editing || viewport.zoom > PenViewport.MIN_ZOOM)) {
            PenViewportMinimap(
                viewport = viewport,
                screenAspect = aspect ?: PenController.DEFAULT_ASPECT,
                palette = palette,
                modifier = Modifier.align(Alignment.TopEnd).padding(20.dp),
            )
        }
        if (!editing && DisplayTuning.isSamsung() && !settings.samsungHintDismissed) {
            Column(Modifier.align(Alignment.BottomCenter).padding(16.dp).widthIn(max = 560.dp)) {
                SamsungHintCard(onDismiss = { viewModel.store.putBoolean(SettingsStore.KEY_SAMSUNG_HINT_DISMISSED, true) })
            }
        }
    }

    link.pairing?.let { request -> PairingDialog(request, viewModel::respondToPairing) }
}

/** One icon button on the pen canvas side rail. */
@Composable
private fun RailButton(icon: ImageVector, @StringRes label: Int, palette: PenCanvasPalette, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, stringResource(label), tint = palette.content)
    }
}
