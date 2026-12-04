package com.ac.homealone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max

@SuppressLint("ClickableViewAccessibility")
internal class FloatingStick(context: Context, private val send: (Int, Boolean) -> Unit) : View(context) {
    private val density = resources.displayMetrics.density
    private val radius = 44 * density
    private val deadZone = 12 * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pointer = -1
    private var originX = 0f
    private var originY = 0f
    private var knobX = 0f
    private var knobY = 0f
    private var horizontal = 0
    private var vertical = 0

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointer != -1) return true
                val x = event.getX(index)
                val y = event.getY(index)
                if (x >= width / 2f || y < 62 * density) return false
                pointer = event.getPointerId(index)
                originX = x
                originY = y
                knobX = x
                knobY = y
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val active = event.findPointerIndex(pointer)
                if (active >= 0) move(event.getX(active) - originX, event.getY(active) - originY)
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP ->
                if (event.getPointerId(index) == pointer) reset()
            MotionEvent.ACTION_CANCEL -> reset()
        }
        return true
    }

    private fun move(x: Float, y: Float) {
        val distance = hypot(x, y)
        val scale = if (distance > radius) radius / distance else 1f
        knobX = originX + x * scale
        knobY = originY + y * scale
        if (distance < deadZone) setDirection(0, 0) else {
            // Use an eight-way stick, with a wider band for straight movement.
            val threshold = max(kotlin.math.abs(x), kotlin.math.abs(y)) * 0.55f
            val h = if (x < -threshold) DosKeys.LEFT else if (x > threshold) DosKeys.RIGHT else 0
            val v = if (y < -threshold) DosKeys.UP else if (y > threshold) DosKeys.DOWN else 0
            setDirection(h, v)
        }
        invalidate()
    }

    private fun setDirection(h: Int, v: Int) {
        if (horizontal != h) {
            if (horizontal != 0) send(horizontal, false)
            if (h != 0) send(h, true)
            horizontal = h
        }
        if (vertical != v) {
            if (vertical != 0) send(vertical, false)
            if (v != 0) send(v, true)
            vertical = v
        }
    }

    fun reset() {
        pointer = -1
        setDirection(0, 0)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (pointer == -1) return
        paint.color = 0xb3193040.toInt()
        canvas.drawCircle(originX, originY, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * density
        paint.color = 0xff9ad4e5.toInt()
        canvas.drawCircle(originX, originY, radius - density, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xe6a8e0f0.toInt()
        canvas.drawCircle(knobX, knobY, 20 * density, paint)
    }
}
