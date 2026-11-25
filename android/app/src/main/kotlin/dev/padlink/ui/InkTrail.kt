// InkTrail.kt: low-latency local S Pen annotations drawn with a front-buffered renderer and motion prediction.
package dev.padlink.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.os.Build
import android.view.MotionEvent
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.graphics.lowlatency.CanvasFrontBufferedRenderer
import androidx.input.motionprediction.MotionEventPredictor
import dev.padlink.input.StylusInput
import dev.padlink.settings.PenSettings

/**
 * Draws the user's S Pen strokes so they can see them while watching the computer. The stroke in
 * progress goes to the front-buffered layer; finished strokes are committed to the multi-buffered layer
 * and stay at full strength until [timeoutMs] passes without pen contact, when all of them clear at once.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class InkTrail(private val surface: SurfaceView, inkColor: Int) : CanvasFrontBufferedRenderer.Callback<InkTrail.Frame> {

    /** One stroke point in view pixels with normalized pressure. */
    data class Point(val x: Float, val y: Float, val pressure: Float)

    /** Immutable snapshot rendered on the renderer thread. */
    class Frame(val strokes: List<List<Point>>, val current: List<Point>, val predicted: List<Point>, val color: Int)

    /** Ink color; finished strokes are redrawn when it changes. */
    var inkColor: Int = inkColor
        set(value) {
            if (field == value) return
            field = value
            if (!released && strokes.isNotEmpty()) renderer.renderMultiBufferedLayer(listOf(frame(emptyList())))
        }

    /** Idle time after the pen lifts before every stroke clears. */
    var timeoutMs: Long = PenSettings().inkTimeoutMs
        set(value) {
            if (field == value) return
            field = value
            if (!touching && strokes.isNotEmpty()) scheduleClear()
        }

    private val density = surface.resources.displayMetrics.density
    private val renderer = CanvasFrontBufferedRenderer(surface, this)
    private val predictor = MotionEventPredictor.newInstance(surface)
    private val strokes = ArrayList<List<Point>>()
    private val current = ArrayList<Point>()
    private var touching = false
    private var released = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val clearTask = Runnable { clear() }

    /** Feeds a touch event; only stylus pointers are drawn. */
    fun onTouchEvent(e: MotionEvent) {
        if (released) return
        val i = (0 until e.pointerCount).firstOrNull { StylusInput.isPen(e, it) } ?: return
        predictor.record(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.actionIndex != i) return
                touching = true
                surface.removeCallbacks(clearTask)
                current.clear()
                add(Point(e.getX(i), e.getY(i), e.getPressure(i)))
            }
            MotionEvent.ACTION_MOVE -> {
                if (!touching) return
                for (h in 0 until e.historySize) {
                    add(Point(e.getHistoricalX(i, h), e.getHistoricalY(i, h), e.getHistoricalPressure(i, h)))
                }
                add(Point(e.getX(i), e.getY(i), e.getPressure(i)))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (!touching || (e.actionMasked != MotionEvent.ACTION_CANCEL && e.actionIndex != i)) return
                touching = false
                finishStroke()
                return
            }
            else -> return
        }
        renderer.renderFrontBufferedLayer(frame(predicted()))
    }

    /** Removes every stroke immediately and cancels the pending idle clear. */
    fun clear() {
        surface.removeCallbacks(clearTask)
        strokes.clear()
        current.clear()
        if (!released) renderer.clear()
    }

    /** Stops rendering and releases the renderer. */
    fun release() {
        surface.removeCallbacks(clearTask)
        released = true
        renderer.release(true)
    }

    /** Moves the finished stroke into the persistent layer and restarts the idle timer. */
    private fun finishStroke() {
        if (current.isNotEmpty()) strokes += current.toList()
        current.clear()
        renderer.renderFrontBufferedLayer(frame(emptyList()))
        renderer.commit()
        scheduleClear()
    }

    /** Restarts the idle timer that clears every stroke. */
    private fun scheduleClear() {
        surface.removeCallbacks(clearTask)
        surface.postDelayed(clearTask, timeoutMs)
    }

    /** Appends a point unless it duplicates the previous position. */
    private fun add(p: Point) {
        val last = current.lastOrNull()
        if (last != null && last.x == p.x && last.y == p.y) return
        current += p
    }

    /** Snapshot of the strokes for the renderer thread. */
    private fun frame(predicted: List<Point>) = Frame(strokes.toList(), current.toList(), predicted, inkColor)

    /** Predicted continuation of the stroke, at most a few points. */
    private fun predicted(): List<Point> {
        if (!touching) return emptyList()
        val event = predictor.predict() ?: return emptyList()
        return try {
            val i = (0 until event.pointerCount).firstOrNull { StylusInput.isPen(event, it) } ?: 0
            val out = ArrayList<Point>(event.historySize + 1)
            for (h in 0 until event.historySize) {
                out += Point(event.getHistoricalX(i, h), event.getHistoricalY(i, h), event.getHistoricalPressure(i, h))
            }
            out += Point(event.getX(i), event.getY(i), event.getPressure(i))
            out
        } finally {
            event.recycle()
        }
    }

    /** Draws the stroke in progress and its predicted tail into the front buffer. */
    override fun onDrawFrontBufferedLayer(canvas: Canvas, bufferWidth: Int, bufferHeight: Int, param: Frame) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        paint.color = param.color
        drawPolyline(canvas, param.current, 1f)
        val tail = param.current.lastOrNull()
        if (tail != null && param.predicted.isNotEmpty()) {
            drawPolyline(canvas, listOf(tail) + param.predicted, PREDICTED_ALPHA)
        }
    }

    /** Redraws every finished stroke; the multi-buffered layer keeps no content between frames. */
    override fun onDrawMultiBufferedLayer(canvas: Canvas, bufferWidth: Int, bufferHeight: Int, params: Collection<Frame>) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val latest = params.lastOrNull() ?: return
        paint.color = latest.color
        for (stroke in latest.strokes) drawPolyline(canvas, stroke, 1f)
    }

    /** Draws consecutive segments with pressure-based width. */
    private fun drawPolyline(canvas: Canvas, pts: List<Point>, alpha: Float) {
        paint.alpha = (alpha * 255).toInt()
        if (pts.size == 1) {
            val p = pts[0]
            paint.strokeWidth = width(p.pressure)
            canvas.drawPoint(p.x, p.y, paint)
            return
        }
        for (k in 1 until pts.size) {
            val a = pts[k - 1]
            val b = pts[k]
            paint.strokeWidth = width(b.pressure)
            canvas.drawLine(a.x, a.y, b.x, b.y, paint)
        }
    }

    /** Stroke width in pixels for a normalized pressure. */
    private fun width(pressure: Float): Float =
        density * (MIN_WIDTH_DP + (MAX_WIDTH_DP - MIN_WIDTH_DP) * pressure.coerceIn(0f, 1f))

    private companion object {
        const val PREDICTED_ALPHA = 0.5f
        const val MIN_WIDTH_DP = 1.5f
        const val MAX_WIDTH_DP = 6f
    }
}
