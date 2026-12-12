package com.a41probe.monitor.ui.mochi

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ui.feice.mochi.theme.MochiHdr
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiTheme

/**
 * mochi「HDR 高光」宿主（v4.1.3-r18）。
 *
 * 按库源码（`MochiHdr.kt`，v0.3.0）的约定：**窗口 HDR 只由最外层那一个 `MochiTheme` 负责**
 * ——它挂载时把窗口切到 `COLOR_MODE_HDR`，离开时恢复；里层主题只跳过不管。
 *
 * 之前我们是“每个控件各挂一个主题”，谁先出现谁管窗口；一旦那个实例因换质感/换明暗被重组掉，
 * 窗口就退回 SDR，所有控件的 HDR 光一起失效（这正好对应「全透下没光、深色下没光、切几次就没光」）。
 *
 * 现在：开启 HDR 时在根内容前面常驻挂一个**空的 0dp MochiTheme** 专门管窗口，内容本身不受它的
 * 字色/字阶影响；关闭时整块不挂，窗口自动回到 SDR。
 *
 * `strength` 是 0..1 的比例（用掉多少亮度余量），不是倍率；取 1.0 表示吃满系统给的余量。
 */
@Composable
fun MioHdrHost(enabled: Boolean, content: @Composable () -> Unit) {
    MochiHdr.enabled = enabled
    if (enabled) {
        MochiHdr.strength = 1.0f
        val scheme = mioMochiSchemeOrNull()
        if (scheme != null) {
            // 空内容：只为让库的窗口 HDR 效果有一个“最外层主题”长期挂载
            MochiTheme(
                colors = scheme,
                systemBarAppearance = false,
                materials = MochiMaterials(),
            ) {
                Box(Modifier.size(0.dp))
            }
        }
    }
    content()
}
