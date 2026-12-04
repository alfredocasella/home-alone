package com.ac.homealone

internal enum class StartupScreen { NONE, INTRO, CODE_CARD }

internal object HomeAloneStartup {
    fun detect(pixels: IntArray, width: Int, height: Int, seenCard: Boolean): StartupScreen {
        fun sample(x: Int, y: Int) = pixels[(height * y / 100) * width + width * x / 100] and 0xffffff
        var blue = 0
        var black = 0
        var gray = 0
        for (y in 5..95 step 2) {
            for (x in 2..98 step 2) {
                val color = sample(x, y)
                if (color == 0x0000aa) blue++
                if (color == 0) black++
                val level = color and 255
                if (level in 85..255 && color == level * 0x010101) gray++
            }
        }
        // The DOS code-card prompt has a solid VGA blue background and a magenta outer frame.
        fun border(from: Int, to: Int): Boolean {
            val row = (height * 45 / 100) * width
            return (width * from / 100..width * to / 100).any { (pixels[row + it] and 0xffffff) in BORDER }
        }
        if (blue > 1800 && border(1, 5) && border(95, 99)) {
            return StartupScreen.CODE_CARD
        }
        if (!seenCard && black > 1950 && gray >= 20 && black + gray > 2220) {
            return StartupScreen.INTRO
        }
        return StartupScreen.NONE
    }

    private val BORDER = setOf(0xff55ff, 0xaa00aa)
}
