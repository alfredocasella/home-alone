package com.ac.homealone

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class DosKeysTest {
    @Test
    fun usesTheKeyboardModeRecordedByHomeAlone() {
        assertEquals(DosKeys.ActionKeys.ZERO_ENTER, DosKeys.homeAloneActionKeys(1))
        assertEquals(DosKeys.ActionKeys.TAB_SPACE, DosKeys.homeAloneActionKeys(2))
        assertEquals(DosKeys.ActionKeys.ZERO_PLUS, DosKeys.homeAloneActionKeys(3))
        assertEquals(DosKeys.ActionKeys.Z_X, DosKeys.homeAloneActionKeys(4))
        assertEquals(DosKeys.ActionKeys.TAB_SPACE, DosKeys.homeAloneActionKeys(0))
    }

    @Test
    fun trapButtonsUseFunctionKeys() {
        assertEquals(DosKeys.F1, DosKeys.fromAndroid(KeyEvent.KEYCODE_F1))
        assertEquals(DosKeys.F2, DosKeys.fromAndroid(KeyEvent.KEYCODE_F2))
        assertEquals(DosKeys.F3, DosKeys.fromAndroid(KeyEvent.KEYCODE_F3))
    }

    @Test
    fun numericKeypadBindingsMatchPhysicalKeys() {
        assertEquals(DosKeys.ActionKeys.ZERO_ENTER.jump, DosKeys.fromAndroid(KeyEvent.KEYCODE_NUMPAD_0))
        assertEquals(DosKeys.ActionKeys.ZERO_ENTER.fire, DosKeys.fromAndroid(KeyEvent.KEYCODE_ENTER))
        assertEquals(DosKeys.ActionKeys.ZERO_PLUS.fire, DosKeys.fromAndroid(KeyEvent.KEYCODE_NUMPAD_ADD))
    }
}
