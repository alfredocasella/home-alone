package com.ac.homealone

/** Locate the five-line pause panel in the DOS video, before Android scales it. */
internal object HomeAlonePause {
    const val LETTER_X = 0.35f
    private val rows = floatArrayOf(0.303f, 0.403f, 0.503f, 0.602f, 0.702f)
    val symbols = listOf("L1", "L2", "△", "×", "R1")

    fun row(index: Int): Float = rows[index]

    fun matches(pixels: IntArray, width: Int, height: Int): Boolean {
        fun pixel(x: Float, y: Float) = pixels[(y * height).toInt() * width + (x * width).toInt()]
        fun white(color: Int) = (color and 0xffffff) >= 0xe8e8e8 &&
            ((color shr 8) and 255) >= 232 && (color and 255) >= 232
        for (y in rows) {
            if (!white(pixel(.322f, y)) || !white(pixel(.705f, y))) return false
            var teal = false
            var red = false
            for (py in ((y - .018f) * height).toInt()..((y + .018f) * height).toInt()) {
                for (px in (.33f * width).toInt()..(.61f * width).toInt()) {
                    val color = pixels[py * width + px]
                    val r = (color shr 16) and 255
                    val g = (color shr 8) and 255
                    val b = color and 255
                    if (px < .37f * width && g > r + 24 && b > r + 18) teal = true
                    if (px > .38f * width && r > g + 55 && r > b + 55) red = true
                }
            }
            if (!teal || !red) return false
        }
        return true
    }
}
