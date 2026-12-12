package com.a41probe.monitor.ui.mochi

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.a41probe.monitor.ui.theme.Ink
import com.a41probe.monitor.ui.theme.ThemeConfig
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

private const val TAG = "MioMochi"

/**
 * 由 Mio 当前明暗 + 强调色派生一份 mochi 配色（按两者缓存）。
 *
 * 生成一次要做 HCT 运算，失败返回 null（调用方决定回退方式）。
 * 下拉/选择列表的选中高亮取 tertiary 系，materialkolor 由蓝种子派生的是紫粉色，
 * 这里覆盖成强调色系，与 Mio 主题一致。
 */
@Composable
internal fun mioMochiSchemeOrNull(): MochiColorScheme? {
    val isDark = ThemeConfig.isDark()
    val accent = Ink.accent
    val accentSoft = Ink.accentSoft
    val textColor = Ink.tx
    return remember(isDark, accent, accentSoft, textColor) {
        runCatching {
            val base = if (isDark) darkColorScheme(accent) else lightColorScheme(accent)
            base.copy(
                tertiary = accent,
                tertiaryContainer = accentSoft,
                onTertiaryContainer = textColor,
            )
        }.getOrNull()
    }
}

/**
 * mochi-compose 局部主题挂载点（v4.1.3）。
 *
 * 约定：
 *  - **只包 mochi 控件那一小块**，不要挂在页面或 MioTheme 根部：mochi 会提供自己的
 *    `LocalContentColor` / `LocalTextStyle`，挂太高会污染玻璃页面的文字默认样式。
 *  - 材质固定 `MochiMaterials()`（全部纯色、不开玻璃）。
 *  - `systemBarAppearance = false`：系统栏明暗仍由 Mio 自己管。
 *  - 窗口 HDR 由 [MioHdrHost] 里那个最外层主题负责，这里不再重建子树（v4.1.3-r18）。
 */
@Composable
fun MioMochiScope(
    fallback: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val scheme = mioMochiSchemeOrNull()
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(scheme) {
        if (scheme == null && !failed) {
            failed = true
            Log.w(TAG, "mochi 配色派生失败，回退到 Mio 原控件")
        }
    }
    if (scheme == null || failed) {
        fallback()
        return
    }
    MochiTheme(
        colors = scheme,
        systemBarAppearance = false,
        materials = MochiMaterials(),
    ) {
        content()
    }
}
