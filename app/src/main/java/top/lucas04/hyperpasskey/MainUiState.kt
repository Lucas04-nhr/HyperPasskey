// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** State of the main screen (MainScreen.kt). [MainActivity] writes it on the UI thread. */
class MainUiState(
    /** Page id ([MainActivity.PAGE_HOME] and so on) of the selected tab, for onSaveInstanceState (not observed). */
    var currentPage: Int,
) {
    /** Null until it has been read for the first time. */
    var status by mutableStateOf<ModuleStatus?>(null)
    var busy by mutableStateOf(false)

    /** Whether the framework is connected. Without it the switches cannot be changed. */
    var connected by mutableStateOf(false)

    /** The stored value of each key in [Prefs.ALL]. */
    val switches = mutableStateMapOf<String, Boolean>()
}
