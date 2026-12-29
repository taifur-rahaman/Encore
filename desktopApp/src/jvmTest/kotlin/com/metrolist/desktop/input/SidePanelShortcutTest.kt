/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.desktop.input

import androidx.compose.ui.input.key.Key
import com.metrolist.desktop.state.content.LibraryState
import com.metrolist.shared.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Changes a saved setting, so it only runs with a settings folder of its own in `XDG_CONFIG_HOME`. */
class SidePanelShortcutTest {
    private fun press(
        ctrl: Boolean = true,
        shift: Boolean = false,
    ) = handleShortcut(ctrl, false, shift, ShortcutKeyCode.Compose(Key.B), false, {}, {}, modalActive = false)

    @Test fun ctrlBHidesThePanelAndBringsItBack() {
        if (System.getenv("XDG_CONFIG_HOME").isNullOrBlank()) return
        LibraryState.hasSidePanel = true
        val before = Settings.shared.encoreSidePanel
        assertTrue(press())
        assertEquals(!before, Settings.shared.encoreSidePanel)
        assertTrue(press())
        assertEquals(before, Settings.shared.encoreSidePanel)
        assertFalse(press(ctrl = false))
        assertEquals(before, Settings.shared.encoreSidePanel)
    }
}
