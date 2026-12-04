package com.ac.homealone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

internal class DosScreen(context: Context) : View(context) {
    private val lock = Any()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val destination = RectF()
    private var frame: Bitmap? = null
    private var aspect = 0f
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    @Volatile var pauseMenuVisible = false
        private set

    init {
        // The worker updates the bitmap while a software canvas draws under the same lock.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun publish(pixels: IntArray, width: Int, height: Int, ratio: Float) {
        synchronized(lock) {
            val current = frame
            val bitmap = if (current?.width == width && current.height == height) current else {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { frame = it }
            }
            pauseMenuVisible = HomeAlonePause.matches(pixels, width, height)
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            aspect = ratio.takeIf { it.isFinite() && it > 0 } ?: (width.toFloat() / height)
        }
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        synchronized(lock) {
            val bitmap = frame ?: return
            val imageWidth = minOf(width.toFloat(), height * aspect)
            val imageHeight = imageWidth / aspect
            val left = (width - imageWidth) / 2
            val top = (height - imageHeight) / 2
            destination.set(left, top, left + imageWidth, top + imageHeight)
            canvas.drawBitmap(bitmap, null, destination, paint)
            if (pauseMenuVisible) {
                val x = left + imageWidth * HomeAlonePause.LETTER_X
                val radius = imageHeight * .024f
                badge.textSize = radius
                for ((index, symbol) in HomeAlonePause.symbols.withIndex()) {
                    val y = top + imageHeight * HomeAlonePause.row(index)
                    badge.color = Color.WHITE
                    canvas.drawRect(x - radius, y - radius, x + radius, y + radius, badge)
                    badge.color = 0xff244254.toInt()
                    canvas.drawCircle(x, y, radius, badge)
                    badge.color = Color.WHITE
                    canvas.drawText(symbol, x, y - (badge.ascent() + badge.descent()) / 2, badge)
                }
            }
        }
    }
}
