package com.ac.homealone

import android.view.KeyEvent

internal object DosKeys {
    const val UP = 273
    const val DOWN = 274
    const val RIGHT = 275
    const val LEFT = 276
    const val ENTER = 13
    const val ESCAPE = 27
    const val SPACE = 32
    const val TAB = 9
    const val NUMPAD_ZERO = 256
    const val NUMPAD_PLUS = 270
    const val F1 = 282
    const val F2 = 283
    const val F3 = 284

    enum class ActionKeys(val label: String, val jump: Int, val fire: Int) {
        ZERO_ENTER("Num 0 / Enter", NUMPAD_ZERO, ENTER),
        ZERO_PLUS("Num 0 / Num +", NUMPAD_ZERO, NUMPAD_PLUS),
        TAB_SPACE("Tab / Space", TAB, SPACE),
        Z_X("Z / X", 'z'.code, 'x'.code),
    }
    fun homeAloneActionKeys(controlMode: Int): ActionKeys = when (controlMode) {
        1 -> ActionKeys.ZERO_ENTER
        3 -> ActionKeys.ZERO_PLUS
        4 -> ActionKeys.Z_X
        else -> ActionKeys.TAB_SPACE
    }

    const val CONTROL = 306
    const val ALT = 308

    fun fromAndroid(code: Int): Int? = when (code) {
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> 'a'.code + code - KeyEvent.KEYCODE_A
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0'.code + code - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> F1 + code - KeyEvent.KEYCODE_F1
        KeyEvent.KEYCODE_DPAD_UP -> UP
        KeyEvent.KEYCODE_DPAD_DOWN -> DOWN
        KeyEvent.KEYCODE_DPAD_LEFT -> LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> RIGHT
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> ENTER
        KeyEvent.KEYCODE_ESCAPE -> ESCAPE
        KeyEvent.KEYCODE_SPACE -> SPACE
        KeyEvent.KEYCODE_DEL -> 8
        KeyEvent.KEYCODE_TAB -> TAB
        KeyEvent.KEYCODE_NUMPAD_0 -> NUMPAD_ZERO
        KeyEvent.KEYCODE_NUMPAD_ADD -> NUMPAD_PLUS
        KeyEvent.KEYCODE_SHIFT_LEFT -> 304
        KeyEvent.KEYCODE_SHIFT_RIGHT -> 303
        KeyEvent.KEYCODE_CTRL_LEFT -> CONTROL
        KeyEvent.KEYCODE_CTRL_RIGHT -> 305
        KeyEvent.KEYCODE_ALT_LEFT -> ALT
        KeyEvent.KEYCODE_ALT_RIGHT -> 307
        else -> null
    }
}
