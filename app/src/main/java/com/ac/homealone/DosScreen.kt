package com.ac.homealone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View

internal class DosScreen(context: Context, private val showStartupGuide: Boolean) : View(context) {
    private val lock = Any()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val destination = RectF()
    private var frame: Bitmap? = null
    private var aspect = 0f
    private var seenCard = false
    var onControlsChanged: (() -> Unit)? = null
    private val sourcePrompt = Rect()
    private val placedPrompt = RectF()
    private val promptPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private var letter = 'A'
    var codeDetails = false
        private set

    fun toggleCodeDetails() {
        codeDetails = !codeDetails
        onControlsChanged?.invoke()
        invalidate()
    }
    @Volatile var startup = StartupScreen.NONE
        private set

    fun cycleLetter(step: Int) {
        letter = 'A' + (letter - 'A' + step + 26) % 26
        invalidate()
    }

    fun selectedLetter(): Int = letter.lowercaseChar().code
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
            val previousStartup = startup
            val previousPause = pauseMenuVisible
            if (showStartupGuide) {
                val detected = HomeAloneStartup.detect(pixels, width, height, seenCard)
                if (detected == StartupScreen.CODE_CARD) seenCard = true
                startup = detected
            }
            pauseMenuVisible = HomeAlonePause.matches(pixels, width, height)
            if (previousStartup != startup || previousPause != pauseMenuVisible) {
                post { onControlsChanged?.invoke() }
            }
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
            if (startup != StartupScreen.NONE) {
                drawStartup(canvas, bitmap, left, top, imageWidth, imageHeight)
                return
            }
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
    private fun drawStartup(canvas: Canvas, bitmap: Bitmap, left: Float, top: Float, w: Float, h: Float) {
        val center = left + w / 2
        promptPaint.textSize = h * .09f
        canvas.drawText(context.getString(R.string.app_name), center, top + h * .31f, promptPaint)
        promptPaint.textSize = h * .052f
        if (startup == StartupScreen.INTRO) {
            canvas.drawText(context.getString(R.string.startup_continue), center, top + h * .56f, promptPaint)
            return
        }
        if (!codeDetails) {
            canvas.drawText(context.getString(R.string.startup_continue), center, top + h * .53f, promptPaint)
            promptPaint.textSize = h * .042f
            canvas.drawText(context.getString(R.string.startup_show_code), center, top + h * .66f, promptPaint)
            return
        }
        sourcePrompt.set(bitmap.width * 12 / 100, bitmap.height * 51 / 100,
            bitmap.width * 88 / 100, bitmap.height * 57 / 100)
        placedPrompt.set(left + w * .12f, top + h * .41f, left + w * .88f, top + h * .47f)
        canvas.drawBitmap(bitmap, sourcePrompt, placedPrompt, paint)
        promptPaint.textSize = h * .11f
        canvas.drawText(letter.toString(), center, top + h * .63f, promptPaint)
        promptPaint.textSize = h * .042f
        canvas.drawText(context.getString(R.string.startup_choose_letter), center, top + h * .76f, promptPaint)
        canvas.drawText(context.getString(R.string.startup_confirm_letter), center, top + h * .84f, promptPaint)
    }

}
