package com.ac.homealone

internal enum class MenuAction(val label: Int, val availabilityMessage: Int?) {
    START_GAME(R.string.start_game, R.string.game_unavailable),
    SETTINGS(R.string.settings, R.string.settings_unavailable),
    EXIT(R.string.exit, null),
}
