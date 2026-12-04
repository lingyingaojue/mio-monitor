package com.a41probe.monitor.ui.mochi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.ThemeController

/**
 * Phase 0 compatibility probe: compiles against the Mochi AAR using the app's
 * Kotlin 2.4 / Compose BOM 2026.09 toolchain. Removed after migration is stable.
 */
@Composable
internal fun MochiCompatProbe() {
    MochiTheme(controller = remember { ThemeController(ColorSchemeMode.MonetSystem) }) {
        MochiListCard {
            MochiListRow("Mochi compatibility probe")
        }
    }
}
