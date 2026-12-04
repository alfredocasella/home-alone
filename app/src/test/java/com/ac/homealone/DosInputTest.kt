package com.ac.homealone

import org.junit.Assert.assertEquals
import org.junit.Test

class DosInputTest {
    @Test
    fun shortTapSurvivesThreeFramesWithoutBlockingOtherKeys() {
        val input = DosInput()
        val events = mutableListOf<Pair<Int, Boolean>>()
        val send = { key: Int, down: Boolean, _: Int ->
            events.add(key to down)
            Unit
        }
        input.enqueue(DosKeys.F1, true, 0)
        input.enqueue(DosKeys.F1, false, 0)
        input.enqueue(DosKeys.RIGHT, true, 0)
        input.advance(send)
        assertEquals(listOf(DosKeys.F1 to true, DosKeys.RIGHT to true), events)
        repeat(2) { input.advance(send) }
        assertEquals(2, events.size)
        input.advance(send)
        assertEquals(DosKeys.F1 to false, events.last())
    }

    @Test
    fun repeatedTapsLeaveAFrameBetweenReleasesAndPresses() {
        val input = DosInput()
        repeat(2) {
            input.enqueue(DosKeys.F1, true, 0)
            input.enqueue(DosKeys.F1, false, 0)
        }
        val frames = mutableListOf<Pair<Int, Boolean>>()
        repeat(8) { tick ->
            input.advance { _, down, _ -> frames.add(tick to down) }
        }
        assertEquals(listOf(0 to true, 3 to false, 4 to true, 7 to false), frames)
    }
}
