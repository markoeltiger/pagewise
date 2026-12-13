package com.pagewise.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * "Hide the sidebar and the reading chrome" (PW-059), persisted per install so a
 * reload or a relaunch comes back the way the reader left it.
 *
 * One flag, not two: the sidebar is the app's navigation, and inside the reader
 * it is part of the same chrome. Hiding it is what full-screen reading means, so
 * there is a single control and a single state behind it.
 */
object ChromePrefs {
    private const val KEY = "chrome_hidden"

    private val _hidden = MutableStateFlow(uiFlag(KEY))
    val hidden: StateFlow<Boolean> = _hidden

    fun set(hidden: Boolean) {
        _hidden.value = hidden
        setUiFlag(KEY, hidden)
    }

    fun toggle() = set(!_hidden.value)
}
