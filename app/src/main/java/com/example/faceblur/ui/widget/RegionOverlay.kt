package com.example.faceblur.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import com.example.faceblur.model.EditRegion
import kotlin.math.hypot
import kotlin.math.min

class RegionOverlay(context: Context) : View(context) {
    var mediaWidth = 1
    var mediaHeight = 1
    var faces: List<EditRegion> = emptyList()
    var manual: List<EditRegion> = emptyList()
    var selected: Set<String> = emptySet()
    var drawing = false
    var previewSelections = false
    var samplingColor = false
    var brush = 30
    var targetImageView: ImageView? = null

    var onToggle: ((String) -> Unit)? = null
    var onSampleColor: ((Float, Float) -> Unit)? = null
    var onStroke: ((EditRegion) -> Unit)? = null
    var onStrokeStart: (() -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun bounds(): RectF {
        val target = targetImageView
        if (target != null && target.drawable != null) {
            val drawable = target.drawable
            val dW = drawable.intrinsicWidth.toFloat()
            val dH = drawable.intrinsicHeight.toFloat()
            val vW = target.width.toFloat()
            val vH = target.height.toFloat()
            if (dW > 0f && dH > 0f && vW > 0f && vH > 0f) {
                val scale = min(vW / dW, vH / dH)
                val w = dW * scale
                val h = dH * scale

                val locOverlay = IntArray(2)
                val locTarget = IntArray(2)
                this.getLocationOnScreen(locOverlay)
                target.getLocationOnScreen(locTarget)

                val dx = (locTarget[0] - locOverlay[0]).toFloat() + (vW - w) / 2f
                val dy = (locTarget[1] - locOverlay[1]).toFloat() + (vH - h) / 2f
                return RectF(dx, dy, dx + w, dy + h)
            }
        }

        val scale = min(width.toFloat() / mediaWidth.coerceAtLeast(1), height.toFloat() / mediaHeight.coerceAtLeast(1))
        val w = mediaWidth * scale
        val h = mediaHeight * scale
        return RectF((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
    }

    private fun screen(r: EditRegion, b: RectF) = RectF(
        b.left + r.left * b.width(),
        b.top + r.top * b.height(),
        b.left + r.right * b.width(),
        b.top + r.bottom * b.height()
    )

    // Manual Selection places this view and the preview at the same origin.
    // Use the drawable's actual transformation for both drawing and hit testing.
    private fun brushBounds(): RectF {
        val image = targetImageView ?: return bounds()
        val drawable = image.drawable ?: return RectF()
        return RectF(drawable.bounds).apply {
            image.imageMatrix.mapRect(this)
            offset(image.paddingLeft.toFloat(), image.paddingTop.toFloat())
        }
    }

    var onStrokeEnd: ((List<EditRegion>) -> Unit)? = null
    var brushStrokes: List<List<EditRegion>> = emptyList()
    var rectangularMask = false
    var remainingMarks = 500
    private val pending = mutableListOf<EditRegion>()
    private val density = resources.displayMetrics.density
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = 2f * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    }

    private fun outlineBox(canvas: Canvas, region: EditRegion, bounds: RectF) {
        val box = screen(region, bounds)
        if (box.intersect(bounds)) canvas.drawRoundRect(box, 4f * density, 4f * density, outline)
    }

    // A drag consists of overlapping brush marks in the export pipeline.
    // Trace their outer contour, leaving the pixels inside visible.
    private fun drawStroke(canvas: Canvas, stroke: List<EditRegion>, bounds: RectF) {
        if (stroke.isEmpty()) return
        if (stroke.size == 1) return outlineBox(canvas, stroke.first(), bounds)
        val contour = Path()
        for (region in stroke) {
            val rect = screen(region, bounds)
            if (rectangularMask) contour.addRect(rect, Path.Direction.CW)
            else contour.addOval(rect, Path.Direction.CW)
        }
        contour.op(Path(), Path.Op.UNION)
        canvas.drawPath(contour, outline)
    }

    override fun onDraw(canvas: Canvas) {
        val showSelection = drawing || previewSelections
        val b = if (showSelection) brushBounds() else bounds()
        if (b.isEmpty) return
        if (showSelection) {
            canvas.save()
            canvas.clipRect(b)
            for (face in faces) if (face.id in selected) outlineBox(canvas, face, b)
            for (stroke in brushStrokes) drawStroke(canvas, stroke, b)
            drawStroke(canvas, pending, b)
            canvas.restore()
            return
        }
        for (face in faces) outlineBox(canvas, face, b)

        for (m in manual) {
            val rect = screen(m, b)
            fillPaint.style = Paint.Style.FILL
            fillPaint.color = 0x55842CFF.toInt()
            canvas.drawOval(rect, fillPaint)

            paint.style = Paint.Style.STROKE
            paint.color = 0xFF842CFF.toInt()
            paint.strokeWidth = 2f * resources.displayMetrics.density
            canvas.drawOval(rect, paint)
        }
    }

    private var lastX = 0f
    private var lastY = 0f
    private var samplingTouch = false

    private fun mark(x: Float, y: Float, b: RectF) {
        if (pending.size >= remainingMarks) return
        if (!b.contains(x, y) || b.width() <= 0 || b.height() <= 0) return
        val radius = (brush.coerceIn(5, 100) * resources.displayMetrics.density) / 2f
        val region = EditRegion(
            left = ((x - radius - b.left) / b.width()).coerceIn(0f, 1f),
            top = ((y - radius - b.top) / b.height()).coerceIn(0f, 1f),
            right = ((x + radius - b.left) / b.width()).coerceIn(0f, 1f),
            bottom = ((y + radius - b.top) / b.height()).coerceIn(0f, 1f)
        )
        pending.add(region)
        onStroke?.invoke(region)
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (samplingColor && !drawing) {
            val imageBounds = brushBounds()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!imageBounds.contains(e.x, e.y)) return false
                    samplingTouch = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                MotionEvent.ACTION_MOVE -> return samplingTouch
                MotionEvent.ACTION_UP -> {
                    if (!samplingTouch) return false
                    if (imageBounds.contains(e.x, e.y) && imageBounds.width() > 0f && imageBounds.height() > 0f) {
                        onSampleColor?.invoke(
                            ((e.x - imageBounds.left) / imageBounds.width()).coerceIn(0f, 1f),
                            ((e.y - imageBounds.top) / imageBounds.height()).coerceIn(0f, 1f)
                        )
                    }
                    samplingTouch = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    samplingTouch = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
        }
        if (drawing) {
            val b = brushBounds()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!b.contains(e.x, e.y)) return false
                    pending.clear()
                    onStrokeStart?.invoke()
                    parent?.requestDisallowInterceptTouchEvent(true)
                    lastX = e.x
                    lastY = e.y
                    mark(e.x, e.y, b)
                }
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                    val distance = hypot(e.x - lastX, e.y - lastY)
                    val spacing = brush.coerceAtLeast(5) * density / 3f
                    if (distance >= spacing || (e.actionMasked == MotionEvent.ACTION_UP && distance > 1f)) {
                        val steps = kotlin.math.ceil(distance / spacing).toInt().coerceIn(1, 200)
                        for (i in 1..steps) {
                            mark(lastX + (e.x - lastX) * i / steps, lastY + (e.y - lastY) * i / steps, b)
                        }
                        lastX = e.x
                        lastY = e.y
                    }
                    if (e.actionMasked == MotionEvent.ACTION_UP) {
                        parent?.requestDisallowInterceptTouchEvent(false)
                        onStrokeEnd?.invoke(pending.toList())
                        pending.clear()
                        invalidate()
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    pending.clear()
                    invalidate()
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
        } else if (e.actionMasked == MotionEvent.ACTION_UP) {
            val b = bounds()
            faces.lastOrNull { screen(it, b).contains(e.x, e.y) }?.let { onToggle?.invoke(it.id) }
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
