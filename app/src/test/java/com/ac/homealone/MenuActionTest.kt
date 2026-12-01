package com.ac.homealone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MenuActionTest {
    @Test
    fun gameplayReportsItsAvailability() {
        assertEquals(R.string.game_unavailable, MenuAction.START_GAME.availabilityMessage)
    }

    @Test
    fun settingsReportsItsAvailability() {
        assertEquals(R.string.settings_unavailable, MenuAction.SETTINGS.availabilityMessage)
    }

    @Test
    fun exitIsAvailable() {
        assertNull(MenuAction.EXIT.availabilityMessage)
    }
}
