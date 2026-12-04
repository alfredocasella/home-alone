package com.ac.homealone

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeAloneStartupTest {
    private val width = 320
    private val height = 200

    @Test
    fun identifiesTextSplashOnlyBeforeCodeCard() {
        val frame = IntArray(width * height)
        for (y in 25..75 step 2) {
            for (x in 20..50 step 2) frame[(height * y / 100) * width + width * x / 100] = 0xaaaaaa
        }
        assertEquals(StartupScreen.INTRO, HomeAloneStartup.detect(frame, width, height, false))
        assertEquals(StartupScreen.NONE, HomeAloneStartup.detect(frame, width, height, true))
    }

    @Test
    fun codeCardRequiresItsMagentaFrame() {
        val frame = IntArray(width * height) { 0x0000aa }
        assertEquals(StartupScreen.NONE, HomeAloneStartup.detect(frame, width, height, false))
        val row = (height * 45 / 100) * width
        frame[row + 5] = 0xff55ff
        frame[row + width - 6] = 0xff55ff
        assertEquals(StartupScreen.CODE_CARD, HomeAloneStartup.detect(frame, width, height, false))
    }
}
