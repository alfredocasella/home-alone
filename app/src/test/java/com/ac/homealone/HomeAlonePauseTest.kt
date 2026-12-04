package com.ac.homealone

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAlonePauseTest {
    @Test
    fun recognizesTheFiveLinePanelAtBothDosResolutions() {
        for ((width, height) in listOf(320 to 200, 640 to 400)) {
            val pixels = IntArray(width * height)
            for (y in (height * .25f).toInt() until (height * .79f).toInt()) {
                for (x in (width * .31f).toInt() until (width * .72f).toInt()) {
                    pixels[y * width + x] = 0xffffff
                }
            }
            assertFalse(HomeAlonePause.matches(pixels, width, height))
            for (index in HomeAlonePause.symbols.indices) {
                val y = (height * HomeAlonePause.row(index)).toInt()
                pixels[y * width + (width * .35f).toInt()] = 0x228889
                pixels[y * width + (width * .44f).toInt()] = 0xe12222
            }
            assertTrue(HomeAlonePause.matches(pixels, width, height))
            pixels[(height * .503f).toInt() * width + (width * .44f).toInt()] = 0xffffff
            assertFalse(HomeAlonePause.matches(pixels, width, height))
        }
    }
}
