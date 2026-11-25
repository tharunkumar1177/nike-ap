// PenLayoutEditor.kt: pen canvas layout mode (zoom and pan over a computer-screen grid) and the viewport minimap.
package dev.padlink.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.padlink.R
import dev.padlink.input.PenViewport
import dev.padlink.input.TabletArea
import dev.padlink.input.TabletMapping
import dev.padlink.ui.theme.PenCanvasPalette

/**
 * Layout mode overlay for the pen canvas. The tablet area shows the part of a computer-screen grid the pen
 * will cover, like a map: pinch zooms about the fingers and dragging pans. Each step goes to [onChange];
 * [onGestureEnd] fires when the last finger lifts after a change. Consumes every touch it handles.
 */
@Composable
fun PenLayoutEditor(
    viewport: PenViewport,
    tabletAspect: Float?,
    tabletAreaPercent: Int,
    palette: PenCanvasPalette,
    onChange: (PenViewport) -> Unit,
    onGestureEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestViewport by rememberUpdatedState(viewport)
    val aspect by rememberUpdatedState(tabletAspect)
    val percent by rememberUpdatedState(tabletAreaPercent)
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onGestureEnd)

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var v = latestViewport
                    var moved = false
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (zoom != 1f || pan != Offset.Zero) {
                            val area = TabletMapping.area(size.width.toFloat(), size.height.toFloat(), aspect, percent)
                            val c = event.calculateCentroid(useCurrent = true)
                            if (area.width > 0f && area.height > 0f && c.isSpecified) {
                                val u = ((c.x - area.left) / area.width).coerceIn(0f, 1f)
                                val w = ((c.y - area.top) / area.height).coerceIn(0f, 1f)
                                v = v.transformed(zoom, u, w, pan.x / area.width, pan.y / area.height)
                                change(v)
                                moved = true
                            }
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    if (moved) end()
                }
            }
            .drawBehind {
                val area = TabletMapping.area(size.width, size.height, tabletAspect, tabletAreaPercent)
                drawScreenGrid(area, viewport, palette)
            },
    ) {
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 16.dp).widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.pen_layout_zoom, viewport.zoom),
                color = palette.content,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .background(palette.backdrop.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
            Text(
                stringResource(R.string.pen_layout_hint),
                color = palette.content.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** Draws the visible part of the screen grid inside [area]: 1/24 lines, stronger thirds, and 1/96 lines when zoomed in. */
private fun DrawScope.drawScreenGrid(area: TabletArea, viewport: PenViewport, palette: PenCanvasPalette) {
    if (area.width <= 0f || area.height <= 0f) return
    clipRect(area.left, area.top, area.right, area.bottom) {
        drawRect(palette.content.copy(alpha = 0.06f), Offset(area.left, area.top), Size(area.width, area.height))
        val zoomBoost = (viewport.zoom - 1f) / (PenViewport.MAX_ZOOM - 1f)
        if (viewport.zoom >= DENSE_GRID_ZOOM) {
            gridLines(area, viewport, FINE_DIVISIONS * 4, palette.content.copy(alpha = 0.07f), 1.dp.toPx())
        }
        gridLines(area, viewport, FINE_DIVISIONS, palette.content.copy(alpha = 0.16f), 1.dp.toPx())
        gridLines(area, viewport, 3, palette.content.copy(alpha = 0.45f), (1.5f + zoomBoost * 1.5f).dp.toPx())
    }
}

/** Draws vertical and horizontal lines at every 1/[divisions] of the screen that fall inside the viewport. */
private fun DrawScope.gridLines(
    area: TabletArea,
    viewport: PenViewport,
    divisions: Int,
    color: Color,
    width: Float,
) {
    val s = viewport.size
    for (k in 0..divisions) {
        val n = k.toFloat() / divisions
        if (n >= viewport.left && n <= viewport.left + s) {
            val x = area.left + (n - viewport.left) / s * area.width
            drawLine(color, Offset(x, area.top), Offset(x, area.bottom), width)
        }
        if (n >= viewport.top && n <= viewport.top + s) {
            val y = area.top + (n - viewport.top) / s * area.height
            drawLine(color, Offset(area.left, y), Offset(area.right, y), width)
        }
    }
}

/** Small map of the whole computer screen at [screenAspect] with the region the pen covers filled. Ignores touches. */
@Composable
fun PenViewportMinimap(viewport: PenViewport, screenAspect: Float, palette: PenCanvasPalette, modifier: Modifier = Modifier) {
    Canvas(modifier.width(MINIMAP_WIDTH).aspectRatio(screenAspect.coerceAtLeast(0.1f))) {
        val radius = CornerRadius(4.dp.toPx())
        drawRoundRect(palette.backdrop.copy(alpha = 0.75f), cornerRadius = radius)
        drawRoundRect(palette.content.copy(alpha = 0.5f), cornerRadius = radius, style = Stroke(1.dp.toPx()))
        val topLeft = Offset(viewport.left * size.width, viewport.top * size.height)
        val region = Size(viewport.size * size.width, viewport.size * size.height)
        drawRect(palette.content.copy(alpha = 0.3f), topLeft, region)
        drawRect(palette.content, topLeft, region, style = Stroke(1.5f.dp.toPx()))
    }
}

private val MINIMAP_WIDTH = 112.dp
private const val FINE_DIVISIONS = 24
private const val DENSE_GRID_ZOOM = 4f
